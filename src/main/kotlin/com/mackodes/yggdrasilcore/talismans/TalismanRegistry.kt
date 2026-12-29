package com.mackodes.yggdrasilcore.talismans

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import java.util.logging.Logger

class TalismanRegistry(
    private val configManager: ConfigManager,
    private val logger: Logger,
) {
    private val definitions = linkedMapOf<String, TalismanDefinition>()
    var settings: TalismanSettings = TalismanSettings()
        private set

    fun reload() {
        val yaml = configManager.load(FILE_NAME)
        val rawMode = yaml.getString("settings.activation-mode")?.uppercase() ?: "OFFHAND_OR_HOTBAR"
        val mode = try {
            TalismanActivationMode.valueOf(rawMode)
        } catch (_: IllegalArgumentException) {
            TalismanActivationMode.OFFHAND_OR_HOTBAR
        }
        settings = TalismanSettings(
            activationMode = mode,
            showEffectFeedback = yaml.getBoolean("settings.show-effect-feedback", true),
        )

        val next = linkedMapOf<String, TalismanDefinition>()
        val root = yaml.getConfigurationSection("talismans")
        if (root == null) {
            logger.warning("No 'talismans' section found in $FILE_NAME.")
            definitions.clear()
            return
        }

        root.getKeys(false).forEach { rawId ->
            val section = root.getConfigurationSection(rawId) ?: return@forEach
            val id = rawId.lowercase()
            next[id] = parseTalisman(id, section)
        }

        definitions.clear()
        definitions.putAll(next)
        logger.info("Loaded ${definitions.size} talisman(s) from $FILE_NAME.")
    }

    fun get(id: String): TalismanDefinition? = definitions[id.lowercase()]

    fun all(): List<TalismanDefinition> = definitions.values.toList()

    private fun parseTalisman(id: String, section: ConfigurationSection): TalismanDefinition {
        val matName = section.getString("material") ?: "NETHER_STAR"
        val material = Material.matchMaterial(matName) ?: run {
            logger.warning("Invalid material '$matName' for talisman '$id', defaulting to NETHER_STAR.")
            Material.NETHER_STAR
        }
        val cmd = section.getInt("custom-model-data", 0).takeIf { it > 0 }
        val effects = section.getConfigurationSection("effects")

        return TalismanDefinition(
            id = id,
            displayName = section.getString("display-name") ?: id,
            subtitle = section.getString("subtitle") ?: "",
            material = material,
            visual = ItemVisualSpec(
                itemModel = section.getString("item-model")?.takeIf { it.isNotBlank() } ?: "talisman_$id",
                customModelData = cmd,
                glint = section.getBoolean("glint", true),
            ),
            lore = section.getStringList("lore"),
            effects = TalismanEffectsConfig(
                movementSpeedMultiplier = effects?.getDouble("movement-speed-multiplier", 0.0) ?: 0.0,
                fallDamageMultiplier = effects?.getDouble("fall-damage-multiplier", 1.0) ?: 1.0,
                fireDamageMultiplier = effects?.getDouble("fire-damage-multiplier", 1.0) ?: 1.0,
                projectileDamageMultiplier = effects?.getDouble("projectile-damage-multiplier", 1.0) ?: 1.0,
                outOfCombatRegenAmount = (effects?.getDouble("out-of-combat-regen-amount", 0.0) ?: 0.0).coerceAtLeast(0.0),
                regenIntervalTicks = (effects?.getLong("regen-interval-ticks", 80L) ?: 80L).coerceAtLeast(20L),
                cropGrowthBonus = (effects?.getDouble("crop-growth-bonus", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                xpBonus = (effects?.getDouble("xp-bonus", 0.0) ?: 0.0).coerceAtLeast(0.0),
                enchantLapisSaveChance = (effects?.getDouble("enchant-lapis-save-chance", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                autoSmeltOres = effects?.getBoolean("auto-smelt-ores", false) ?: false,
                waterBreathing = effects?.getBoolean("water-breathing", false) ?: false,
                boatSpeedMultiplier = (effects?.getDouble("boat-speed-multiplier", 0.0) ?: 0.0).coerceAtLeast(0.0),
                fishingBonusChance = (effects?.getDouble("fishing-bonus-chance", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                sneakRevealRadius = (effects?.getDouble("sneak-reveal-radius", 0.0) ?: 0.0).coerceAtLeast(0.0),
                sneakNightVision = effects?.getBoolean("sneak-night-vision", false) ?: false,
                firstStrikeBonus = (effects?.getDouble("first-strike-bonus", 0.0) ?: 0.0).coerceAtLeast(0.0),
                firstStrikeSlowTicks = (effects?.getInt("first-strike-slow-ticks", 0) ?: 0).coerceAtLeast(0),
                firstStrikeCooldownMs = (effects?.getLong("first-strike-cooldown-ms", 12000L) ?: 12000L).coerceAtLeast(0L),
                doubleJumpVelocity = (effects?.getDouble("double-jump-velocity", 0.0) ?: 0.0).coerceIn(0.0, 2.5),
                doubleJumpCooldownMs = (effects?.getLong("double-jump-cooldown-ms", 5000L) ?: 5000L).coerceAtLeast(0L),
                blockInteractionRangeBonus = (effects?.getDouble("block-interaction-range-bonus", 0.0) ?: 0.0).coerceIn(0.0, 4.0),
                blockBreakSpeedMultiplier = (effects?.getDouble("block-break-speed-multiplier", 0.0) ?: 0.0).coerceIn(0.0, 2.0),
                stepHeightBonus = (effects?.getDouble("step-height-bonus", 0.0) ?: 0.0).coerceIn(0.0, 2.0),
                mountSpeedMultiplier = (effects?.getDouble("mount-speed-multiplier", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                autoReplantCrops = effects?.getBoolean("auto-replant-crops", false) ?: false,
                bonemealSaveChance = (effects?.getDouble("bonemeal-save-chance", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                hungerDrainSaveChance = (effects?.getDouble("hunger-drain-save-chance", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                foodBonusSaturation = (effects?.getDouble("food-bonus-saturation", 0.0) ?: 0.0).coerceIn(0.0, 10.0).toFloat(),
                toolDurabilitySaveChance = (effects?.getDouble("tool-durability-save-chance", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                directBlockPickup = effects?.getBoolean("direct-block-pickup", false) ?: false,
            ),
        )
    }

    companion object {
        const val FILE_NAME = "talismans.yml"
    }
}
