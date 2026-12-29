package com.mackodes.yggdrasilcore.weapons

import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import java.util.logging.Logger

enum class WeaponType {
    ULFBERHT_BLADE,
    SKEGGOX,
    SEAX_NIDAVELLIR,
    JOTUNN_LONGBOW,
    ATGEIR,
    RUNIC_SHIELD,
}

data class WeaponSettings(
    val smithingEnabled: Boolean = true,
    val preserveEnchantmentsOnUpgrade: Boolean = true,
)

data class WeaponAttributesConfig(
    val attackDamage: Double? = null,
    val attackSpeed: Double? = null,
    val entityInteractionRange: Double? = null,
) {
    fun hasAny(): Boolean =
        attackDamage != null || attackSpeed != null || entityInteractionRange != null
}

data class WeaponStatsConfig(
    val minibossUndeadBonus: Double = 0.0,
    val weaknessTicks: Int = 50,
    val weaknessCooldownSeconds: Long = 6L,
    val comboHits: Int = 4,
    val comboWindowMs: Long = 4000L,
    val comboBonusDamage: Double = 2.5,
    val velocityMultiplier: Double = 1.15,
    val minDrawForce: Double = 0.90,
    val slowTicks: Int = 50,
    val slowCooldownSeconds: Long = 4L,
    val blockRecoilDamage: Double = 1.5,
    val blockRecoilCooldownSeconds: Long = 4L,
)

data class WeaponDefinition(
    val id: String,
    val type: WeaponType,
    val displayName: String,
    val subtitle: String,
    val material: Material,
    val itemModel: String?,
    val customModelData: Int?,
    val unbreakable: Boolean,
    val glint: Boolean,
    val smithingTemplate: String?,
    val smithingFrom: Material?,
    val smithingAddition: Material?,
    val attributes: WeaponAttributesConfig,
    val stats: WeaponStatsConfig,
    val lore: List<String>,
)

data class WeaponConfiguration(
    val settings: WeaponSettings,
    val weapons: Map<String, WeaponDefinition>,
)

object WeaponConfigLoader {
    fun parse(yaml: YamlConfiguration, logger: Logger? = null): WeaponConfiguration {
        val settingsSec = yaml.getConfigurationSection("settings")
        val settings = WeaponSettings(
            smithingEnabled = settingsSec?.getBoolean("smithing-enabled", true) ?: true,
            preserveEnchantmentsOnUpgrade = settingsSec?.getBoolean("preserve-enchantments-on-upgrade", true) ?: true,
        )

        val weapons = linkedMapOf<String, WeaponDefinition>()
        val root = yaml.getConfigurationSection("weapons")
        if (root == null) {
            logger?.warning("No 'weapons' section found in weapons.yml.")
            return WeaponConfiguration(settings, weapons)
        }

        root.getKeys(false).forEach { rawId ->
            val sec = root.getConfigurationSection(rawId) ?: return@forEach
            val id = rawId.lowercase()
            val rawType = sec.getString("type")?.uppercase() ?: id.uppercase()
            val type = try {
                WeaponType.valueOf(rawType)
            } catch (_: IllegalArgumentException) {
                logger?.warning("Unknown weapon type '$rawType' for '$id'; skipping.")
                return@forEach
            }

            val matName = sec.getString("material") ?: "NETHERITE_SWORD"
            val material = Material.matchMaterial(matName.uppercase()) ?: run {
                logger?.warning("Invalid material '$matName' for weapon '$id', defaulting to NETHERITE_SWORD.")
                Material.NETHERITE_SWORD
            }

            val smithingTemplate = sec.getString("smithing-template")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            val smithingFrom = sec.getString("smithing-from")?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
                ?.let { Material.matchMaterial(it) }
            val smithingAddition = sec.getString("smithing-addition")?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
                ?.let { Material.matchMaterial(it) }

            val attrSec = sec.getConfigurationSection("attributes")
            val attributes = WeaponAttributesConfig(
                attackDamage = if (attrSec != null && attrSec.contains("attack-damage")) attrSec.getDouble("attack-damage") else null,
                attackSpeed = if (attrSec != null && attrSec.contains("attack-speed")) attrSec.getDouble("attack-speed") else null,
                entityInteractionRange = if (attrSec != null && attrSec.contains("entity-interaction-range")) {
                    attrSec.getDouble("entity-interaction-range")
                } else {
                    null
                },
            )

            val statsSec = sec.getConfigurationSection("stats")
            val stats = WeaponStatsConfig(
                minibossUndeadBonus = (statsSec?.getDouble("miniboss-undead-bonus", 0.0) ?: 0.0).coerceAtLeast(0.0),
                weaknessTicks = (statsSec?.getInt("weakness-ticks", 50) ?: 50).coerceAtLeast(0),
                weaknessCooldownSeconds = (statsSec?.getLong("weakness-cooldown-seconds", 6L) ?: 6L).coerceAtLeast(0L),
                comboHits = (statsSec?.getInt("combo-hits", 4) ?: 4).coerceAtLeast(2),
                comboWindowMs = (statsSec?.getLong("combo-window-ms", 4000L) ?: 4000L).coerceAtLeast(500L),
                comboBonusDamage = (statsSec?.getDouble("combo-bonus-damage", 2.5) ?: 2.5).coerceAtLeast(0.0),
                velocityMultiplier = (statsSec?.getDouble("velocity-multiplier", 1.15) ?: 1.15).coerceIn(0.5, 2.5),
                minDrawForce = (statsSec?.getDouble("min-draw-force", 0.90) ?: 0.90).coerceIn(0.1, 1.0),
                slowTicks = (statsSec?.getInt("slow-ticks", 50) ?: 50).coerceAtLeast(0),
                slowCooldownSeconds = (statsSec?.getLong("slow-cooldown-seconds", 4L) ?: 4L).coerceAtLeast(0L),
                blockRecoilDamage = (statsSec?.getDouble("block-recoil-damage", 1.5) ?: 1.5).coerceAtLeast(0.0),
                blockRecoilCooldownSeconds = (statsSec?.getLong("block-recoil-cooldown-seconds", 4L) ?: 4L).coerceAtLeast(0L),
            )

            weapons[id] = WeaponDefinition(
                id = id,
                type = type,
                displayName = sec.getString("display-name") ?: id,
                subtitle = sec.getString("subtitle") ?: "",
                material = material,
                itemModel = sec.getString("item-model")?.trim()?.takeIf { it.isNotEmpty() },
                customModelData = sec.getInt("custom-model-data", 0).takeIf { it > 0 },
                unbreakable = sec.getBoolean("unbreakable", false),
                glint = sec.getBoolean("glint", false),
                smithingTemplate = smithingTemplate,
                smithingFrom = smithingFrom,
                smithingAddition = smithingAddition,
                attributes = attributes,
                stats = stats,
                lore = sec.getStringList("lore"),
            )
        }

        return WeaponConfiguration(settings, weapons)
    }
}
