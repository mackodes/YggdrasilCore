package com.mackodes.yggdrasilcore.armors

import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.EquipmentSlotGroup
import java.util.logging.Logger

enum class ArmorSlot(
    val equipmentSlot: EquipmentSlot,
    val slotGroup: EquipmentSlotGroup,
    val rawArmorIndex: Int,
) {
    HEAD(EquipmentSlot.HEAD, EquipmentSlotGroup.HEAD, 39),
    CHEST(EquipmentSlot.CHEST, EquipmentSlotGroup.CHEST, 38),
    LEGS(EquipmentSlot.LEGS, EquipmentSlotGroup.LEGS, 37),
    FEET(EquipmentSlot.FEET, EquipmentSlotGroup.FEET, 36);

    companion object {
        fun fromConfig(raw: String?): ArmorSlot? = when (raw?.trim()?.uppercase()) {
            "HEAD", "HELMET" -> HEAD
            "CHEST", "CHESTPLATE" -> CHEST
            "LEGS", "LEGGINGS" -> LEGS
            "FEET", "BOOTS" -> FEET
            else -> null
        }

        fun fromEquipmentSlot(slot: EquipmentSlot): ArmorSlot? = entries.firstOrNull { it.equipmentSlot == slot }
    }
}

data class ArmorSettings(
    val smithingEnabled: Boolean = true,
    val preserveEnchantmentsOnUpgrade: Boolean = true,
)

data class ArmorSetDefinition(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val requiresMasterTier: Boolean,
    val twoPieceProjectileExplosionReduction: Double,
    val twoPieceMagicReduction: Double,
    val fourPieceSkillCooldownReduction: Double,
    val fourPieceCastAbsorptionTicks: Int,
    val fourPieceCastAbsorptionAmplifier: Int,
    val fourPieceCastResistanceTicks: Int,
    val fourPieceCastResistanceAmplifier: Int,
    val emergencyPulseHpThreshold: Double,
    val emergencyPulseCooldownSeconds: Long,
    val emergencyPulseDurationTicks: Int,
) {
    val plainName: String
        get() = displayName.replace(Regex("<[^>]+>"), "").ifBlank { id }
}

data class ArmorAttributes(
    val armor: Double,
    val armorToughness: Double,
    val knockbackResistance: Double,
    val maxHealth: Double,
)

sealed interface SmithingBaseRequirement {
    data class VanillaMaterial(val material: Material) : SmithingBaseRequirement
    data class CustomArmor(val armorId: String) : SmithingBaseRequirement
}

data class ArmorPieceDefinition(
    val id: String,
    val setId: String,
    val slot: ArmorSlot,
    val material: Material,
    val displayName: String,
    val itemModel: String?,
    val equipmentAsset: String?,
    val customModelData: Int?,
    val unbreakable: Boolean,
    val glint: Boolean,
    val requiresMasterTier: Boolean,
    val smithingTemplateRune: String?,
    val smithingFrom: SmithingBaseRequirement?,
    val smithingAdditionMaterial: Material?,
    val attributes: ArmorAttributes,
    val lore: List<String>,
) {
    val plainName: String
        get() = displayName.replace(Regex("<[^>]+>"), "").ifBlank { id }
}

data class ArmorConfiguration(
    val settings: ArmorSettings,
    val sets: Map<String, ArmorSetDefinition>,
    val pieces: Map<String, ArmorPieceDefinition>,
)

object ArmorConfigLoader {
    fun parse(config: FileConfiguration, logger: Logger? = null): ArmorConfiguration {
        val settingsSection = config.getConfigurationSection("settings")
        val settings = ArmorSettings(
            smithingEnabled = settingsSection?.getBoolean("smithing-enabled", true) ?: true,
            preserveEnchantmentsOnUpgrade = settingsSection?.getBoolean("preserve-enchantments-on-upgrade", true) ?: true,
        )

        val sets = LinkedHashMap<String, ArmorSetDefinition>()
        val setsRoot = config.getConfigurationSection("sets")
        setsRoot?.getKeys(false)?.forEach { rawId ->
            val sec = setsRoot.getConfigurationSection(rawId) ?: return@forEach
            val id = rawId.lowercase()
            sets[id] = ArmorSetDefinition(
                id = id,
                displayName = sec.getString("display-name") ?: id,
                subtitle = sec.getString("subtitle") ?: "",
                requiresMasterTier = sec.getBoolean("requires-master-tier", false),
                twoPieceProjectileExplosionReduction = sec.getDouble("two-piece-projectile-explosion-reduction", 0.0).coerceIn(0.0, 0.75),
                twoPieceMagicReduction = sec.getDouble("two-piece-magic-reduction", 0.0).coerceIn(0.0, 0.75),
                fourPieceSkillCooldownReduction = sec.getDouble("four-piece-skill-cooldown-reduction", 0.0).coerceIn(0.0, 0.50),
                fourPieceCastAbsorptionTicks = sec.getInt("four-piece-cast-absorption-ticks", 0).coerceAtLeast(0),
                fourPieceCastAbsorptionAmplifier = sec.getInt("four-piece-cast-absorption-amplifier", 0).coerceAtLeast(0),
                fourPieceCastResistanceTicks = sec.getInt("four-piece-cast-resistance-ticks", 0).coerceAtLeast(0),
                fourPieceCastResistanceAmplifier = sec.getInt("four-piece-cast-resistance-amplifier", 0).coerceAtLeast(0),
                emergencyPulseHpThreshold = sec.getDouble("emergency-pulse-hp-threshold", 0.0).coerceIn(0.0, 0.90),
                emergencyPulseCooldownSeconds = sec.getLong("emergency-pulse-cooldown-seconds", 0L).coerceAtLeast(0L),
                emergencyPulseDurationTicks = sec.getInt("emergency-pulse-duration-ticks", 0).coerceAtLeast(0),
            )
        }

        val pieces = LinkedHashMap<String, ArmorPieceDefinition>()
        val armorsRoot = config.getConfigurationSection("armors")
        armorsRoot?.getKeys(false)?.forEach { rawId ->
            val sec = armorsRoot.getConfigurationSection(rawId) ?: return@forEach
            val id = rawId.lowercase()
            val parsed = parsePiece(id, sec, sets, logger) ?: return@forEach
            pieces[id] = parsed
        }

        return ArmorConfiguration(settings = settings, sets = sets, pieces = pieces)
    }

    private fun parsePiece(
        id: String,
        sec: ConfigurationSection,
        sets: Map<String, ArmorSetDefinition>,
        logger: Logger?,
    ): ArmorPieceDefinition? {
        val setId = sec.getString("set")?.lowercase()?.trim().orEmpty()
        val slot = ArmorSlot.fromConfig(sec.getString("slot"))
        if (slot == null) {
            logger?.warning("Skipping armor '$id': invalid slot '${sec.getString("slot")}'.")
            return null
        }
        val materialName = sec.getString("material") ?: "NETHERITE_CHESTPLATE"
        val material = Material.matchMaterial(materialName)
        if (material == null) {
            logger?.warning("Skipping armor '$id': unknown material '$materialName'.")
            return null
        }
        val setDef = sets[setId]
        val attrSec = sec.getConfigurationSection("attributes")
        val attributes = ArmorAttributes(
            armor = attrSec?.getDouble("armor", 0.0) ?: 0.0,
            armorToughness = attrSec?.getDouble("armor-toughness", 0.0) ?: 0.0,
            knockbackResistance = attrSec?.getDouble("knockback-resistance", 0.0) ?: 0.0,
            maxHealth = attrSec?.getDouble("max-health", 0.0) ?: 0.0,
        )
        val cmd = if (sec.contains("custom-model-data")) sec.getInt("custom-model-data").takeIf { it > 0 } else null
        return ArmorPieceDefinition(
            id = id,
            setId = setId,
            slot = slot,
            material = material,
            displayName = sec.getString("display-name") ?: id,
            itemModel = sec.getString("item-model")?.takeIf { it.isNotBlank() },
            equipmentAsset = sec.getString("equipment-asset")?.takeIf { it.isNotBlank() },
            customModelData = cmd,
            unbreakable = sec.getBoolean("unbreakable", false),
            glint = sec.getBoolean("glint", false),
            requiresMasterTier = sec.getBoolean("requires-master-tier", setDef?.requiresMasterTier ?: false),
            smithingTemplateRune = sec.getString("smithing-template-rune")?.lowercase()?.takeIf { it.isNotBlank() },
            smithingFrom = parseSmithingBase(sec.getString("smithing-from")),
            smithingAdditionMaterial = sec.getString("smithing-addition-material")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let { Material.matchMaterial(it) },
            attributes = attributes,
            lore = sec.getStringList("lore"),
        )
    }

    private fun parseSmithingBase(raw: String?): SmithingBaseRequirement? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val parts = trimmed.split(":", limit = 2)
        if (parts.size != 2) return null
        val prefix = parts[0].lowercase()
        val value = parts[1].trim()
        return when (prefix) {
            "vanilla" -> Material.matchMaterial(value)?.let { SmithingBaseRequirement.VanillaMaterial(it) }
            "armor" -> value.lowercase().takeIf { it.isNotBlank() }?.let { SmithingBaseRequirement.CustomArmor(it) }
            else -> null
        }
    }
}
