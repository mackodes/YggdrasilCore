package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import java.util.logging.Logger
import kotlin.random.Random

class RaceRegistry(
    private val configManager: ConfigManager,
    private val logger: Logger,
) {
    private val definitions = linkedMapOf<String, RaceDefinition>()
    lateinit var settings: RaceSettings
        private set

    fun reload() {
        val yaml = configManager.load(FILE_NAME)
        settings = parseSettings(yaml)

        val next = linkedMapOf<String, RaceDefinition>()
        val racesSection = yaml.getConfigurationSection("races")
        if (racesSection == null) {
            logger.warning("No 'races' section found in $FILE_NAME.")
            definitions.clear()
            return
        }

        racesSection.getKeys(false).forEach { rawId ->
            val section = racesSection.getConfigurationSection(rawId) ?: return@forEach
            val id = rawId.lowercase()
            next[id] = parseRace(id, section)
        }

        definitions.clear()
        definitions.putAll(next)
        logger.info("Loaded ${definitions.size} bloodline(s) from $FILE_NAME.")
    }

    fun get(id: String): RaceDefinition? = definitions[id.lowercase()]

    fun all(): List<RaceDefinition> = definitions.values.toList()

    fun selectable(): List<RaceDefinition> = definitions.values.filter { it.selectable && !it.legendary }

    fun randomSelectable(random: Random = Random.Default): RaceDefinition? {
        val pool = selectable()
        if (pool.isEmpty()) return null
        return pool[random.nextInt(pool.size)]
    }

    private fun parseSettings(yaml: YamlConfiguration): RaceSettings {
        val firstJoinSection = yaml.getConfigurationSection("settings.first-join")
        val uiSection = yaml.getConfigurationSection("settings.ui")
        val rebirthSection = yaml.getConfigurationSection("settings.rebirth")
        val activeSkillSection = yaml.getConfigurationSection("settings.active-skill")
        val itemSection = rebirthSection?.getConfigurationSection("item")

        val itemMaterial = Material.matchMaterial(itemSection?.getString("material") ?: "POTION")
            ?: Material.POTION
        val customModelData = itemSection?.getInt("custom-model-data", 0)?.takeIf { it > 0 }
        val rawUiMode = uiSection?.getString("mode")?.uppercase() ?: "NATIVE"
        val uiMode = runCatching { RaceUiMode.valueOf(rawUiMode) }.getOrElse { RaceUiMode.NATIVE }

        return RaceSettings(
            firstJoin = FirstJoinSettings(
                enabled = firstJoinSection?.getBoolean("enabled", true) ?: true,
                openDelayTicks = (firstJoinSection?.getLong("open-delay-ticks", 40L) ?: 40L).coerceAtLeast(1L),
                assignRandomOnDismiss = firstJoinSection?.getBoolean("assign-random-on-dismiss", true) ?: true,
            ),
            ui = RaceUiSettings(
                mode = uiMode,
                columns = (uiSection?.getInt("columns", 2) ?: 2).coerceIn(1, 3),
                randomGlyph = uiSection?.getString("random-glyph") ?: "",
                randomBedrockIcon = uiSection?.getString("random-bedrock-icon") ?: "textures/items/ender_eye.png",
            ),
            rebirth = RebirthSettings(
                cooldownSeconds = (rebirthSection?.getLong("cooldown-seconds", 86400L) ?: 86400L).coerceAtLeast(0L),
                allowChangeFromLegendary = rebirthSection?.getBoolean("allow-change-from-legendary", false) ?: false,
                item = RebirthItemSpec(
                    material = itemMaterial,
                    displayName = itemSection?.getString("display-name")
                        ?: "<gold><bold>Draught of Yggdrasil Rebirth</bold></gold>",
                    lore = itemSection?.getStringList("lore").orEmpty(),
                    visual = ItemVisualSpec(
                        itemModel = itemSection?.getString("item-model"),
                        customModelData = customModelData,
                        glint = itemSection?.getBoolean("glint", true) ?: true,
                    ),
                ),
            ),
            activeSkill = ActiveSkillTriggerSettings(
                doubleSneakTrigger = activeSkillSection?.getBoolean("double-sneak-trigger", true) ?: true,
                doubleSneakWindowMs = (activeSkillSection?.getLong("double-sneak-window-ms", 400L) ?: 400L)
                    .coerceIn(150L, 1500L),
                sneakSwapTrigger = activeSkillSection?.getBoolean("sneak-swap-trigger", false) ?: false,
            ),
        )
    }

    private fun parseRace(id: String, section: ConfigurationSection): RaceDefinition {
        val iconName = section.getString("icon") ?: "BOOK"
        val icon = Material.matchMaterial(iconName) ?: run {
            logger.warning("Invalid icon material '$iconName' for race '$id', falling back to BOOK.")
            Material.BOOK
        }

        val attr = section.getConfigurationSection("attributes")
        val combat = section.getConfigurationSection("combat")
        val utility = section.getConfigurationSection("utility")
        val skill = section.getConfigurationSection("skill")

        val skillTypeName = skill?.getString("type")?.uppercase() ?: "NONE"
        val skillType = when (skillTypeName) {
            "SONG_OF_RENEWAL" -> RaceActiveSkillType.HYMN_OF_RENEWAL
            "FORESIGHT_PULSE" -> RaceActiveSkillType.SEER_REFLEX
            else -> runCatching { RaceActiveSkillType.valueOf(skillTypeName) }
                .getOrElse {
                    logger.warning("Unknown skill type '$skillTypeName' for race '$id', defaulting to NONE.")
                    RaceActiveSkillType.NONE
                }
        }

        val forestFall = if (combat?.contains("forest-fall-damage-multiplier") == true) {
            combat.getDouble("forest-fall-damage-multiplier")
        } else {
            null
        }

        val menuSlot = if (section.contains("menu-slot")) section.getInt("menu-slot") else null

        return RaceDefinition(
            id = id,
            displayName = section.getString("display-name") ?: id,
            subtitle = section.getString("subtitle") ?: "",
            selectable = section.getBoolean("selectable", true),
            legendary = section.getBoolean("legendary", false),
            icon = icon,
            iconModel = section.getString("icon-model")?.takeIf { it.isNotBlank() },
            iconGlyph = section.getString("icon-glyph") ?: "",
            bedrockIcon = section.getString("bedrock-icon")?.takeIf { it.isNotBlank() },
            passiveAuraColorHex = section.getString("passive-aura-color")?.takeIf { it.isNotBlank() },
            menuSlot = menuSlot,
            lore = section.getStringList("lore"),
            attributes = RaceAttributeConfig(
                maxHealthDelta = attr?.getDouble("max-health-delta", 0.0) ?: 0.0,
                movementSpeedMultiplier = attr?.getDouble("movement-speed-multiplier", 0.0) ?: 0.0,
                knockbackResistance = attr?.getDouble("knockback-resistance", 0.0) ?: 0.0,
                waterMovementEfficiency = attr?.getDouble("water-movement-efficiency", 0.0) ?: 0.0,
            ),
            combat = RaceCombatConfig(
                meleeDamageMultiplier = combat?.getDouble("melee-damage-multiplier", 0.0) ?: 0.0,
                axeMaceDamageMultiplier = combat?.getDouble("axe-mace-damage-multiplier", 0.0) ?: 0.0,
                projectileDamageMultiplier = combat?.getDouble("projectile-damage-multiplier", 0.0) ?: 0.0,
                spearTridentDamageMultiplier = combat?.getDouble("spear-trident-damage-multiplier", 0.0) ?: 0.0,
                fallDamageMultiplier = combat?.getDouble("fall-damage-multiplier", 1.0) ?: 1.0,
                forestFallDamageMultiplier = forestFall,
                fireDamageMultiplier = combat?.getDouble("fire-damage-multiplier", 1.0) ?: 1.0,
                lightningDamageMultiplier = combat?.getDouble("lightning-damage-multiplier", 1.0) ?: 1.0,
                landingGustMinFall = combat?.getDouble("landing-gust-min-fall", 0.0) ?: 0.0,
                landingGustVelocity = combat?.getDouble("landing-gust-velocity", 0.0) ?: 0.0,
                meleeFragilityHealthDelta = combat?.getDouble("melee-fragility-health-delta", 0.0) ?: 0.0,
                meleeFragilityDurationTicks = combat?.getLong("melee-fragility-duration-ticks", 0L) ?: 0L,
                postKillSpeedTicks = combat?.getInt("post-kill-speed-ticks", 0) ?: 0,
                postKillSpeedAmplifier = combat?.getInt("post-kill-speed-amplifier", 0) ?: 0,
                soloHealthDelta = combat?.getDouble("solo-health-delta", 0.0) ?: 0.0,
                allyCheckRadius = combat?.getDouble("ally-check-radius", 16.0) ?: 16.0,
                lightningDischargeChance = combat?.getDouble("lightning-discharge-chance", 0.0) ?: 0.0,
                lightningDischargeCooldownMs = combat?.getLong("lightning-discharge-cooldown-ms", 5000L) ?: 5000L,
                lightningDischargeDamage = combat?.getDouble("lightning-discharge-damage", 0.0) ?: 0.0,
                immuneFreezeWitherPoison = combat?.getBoolean("immune-freeze-wither-poison", false) ?: false,
                immuneFire = combat?.getBoolean("immune-fire", false) ?: false,
                allDamageReduction = (combat?.getDouble("all-damage-reduction", 0.0) ?: 0.0).coerceIn(0.0, 0.85),
                dodgeChance = (combat?.getDouble("dodge-chance", 0.0) ?: 0.0).coerceIn(0.0, 0.75),
                meleeLifesteal = (combat?.getDouble("melee-lifesteal", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                undyingCooldownSeconds = (combat?.getLong("undying-cooldown-seconds", 0L) ?: 0L).coerceAtLeast(0L),
                undyingHealAmount = (combat?.getDouble("undying-heal-amount", 8.0) ?: 8.0).coerceAtLeast(1.0),
                undyingInvulnTicks = (combat?.getInt("undying-invuln-ticks", 100) ?: 100).coerceAtLeast(0),
                soulDrainHeal = combat?.getDouble("soul-drain-heal", 0.0) ?: 0.0,
                frostAuraSlowTicks = combat?.getInt("frost-aura-slow-ticks", 0) ?: 0,
                frostAuraFreezeTicks = combat?.getInt("frost-aura-freeze-ticks", 0) ?: 0,
            ),
            utility = RaceUtilityConfig(
                combatXpBonus = utility?.getDouble("combat-xp-bonus", 0.0) ?: 0.0,
                runePotencyBonus = utility?.getDouble("rune-potency-bonus", 0.0) ?: 0.0,
                enchantingEfficiencyBonus = utility?.getDouble("enchanting-efficiency-bonus", 0.0) ?: 0.0,
                tradePayoutBonus = utility?.getDouble("trade-payout-bonus", 0.0) ?: 0.0,
                vaultLuckBonus = utility?.getDouble("vault-luck-bonus", 0.0) ?: 0.0,
                oreFortuneBonus = utility?.getDouble("ore-fortune-bonus", 0.0) ?: 0.0,
                cropYieldBonus = utility?.getDouble("crop-yield-bonus", 0.0) ?: 0.0,
                waterDolphinsGrace = utility?.getBoolean("water-dolphins-grace", false) ?: false,
                boatSpeedMultiplier = utility?.getDouble("boat-speed-multiplier", 0.0) ?: 0.0,
                fishingBonusChance = utility?.getDouble("fishing-bonus-chance", 0.0) ?: 0.0,
                sandSpeedPenalty = utility?.getDouble("sand-speed-penalty", 0.0) ?: 0.0,
                daylightFloraRegen = utility?.getBoolean("daylight-flora-regen", false) ?: false,
                floraRegenIntervalTicks = utility?.getLong("flora-regen-interval-ticks", 80L) ?: 80L,
                floraRegenAmount = utility?.getDouble("flora-regen-amount", 1.0) ?: 1.0,
            ),
            skill = RaceActiveSkillConfig(
                type = skillType,
                cooldownSeconds = (skill?.getLong("cooldown-seconds", 30L) ?: 30L).coerceAtLeast(0L),
                radius = (skill?.getDouble("radius", 12.0) ?: 12.0).coerceAtLeast(1.0),
                durationTicks = (skill?.getInt("duration-ticks", 100) ?: 100).coerceAtLeast(1),
                auraColorHex = skill?.getString("aura-color")?.takeIf { it.isNotBlank() } ?: "#FFFFFF",
                instantHeal = (skill?.getDouble("instant-heal", 0.0) ?: 0.0).coerceAtLeast(0.0),
                bonusDamage = (skill?.getDouble("bonus-damage", 0.0) ?: 0.0).coerceAtLeast(0.0),
            ),
        )
    }

    companion object {
        const val FILE_NAME = "races.yml"
    }
}
