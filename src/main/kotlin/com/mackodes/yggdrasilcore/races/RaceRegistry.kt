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
        val runeSection = yaml.getConfigurationSection("settings.upgrade-rune")
        val tier3RuneSection = yaml.getConfigurationSection("settings.tier3-rune")
        val masterRuneSection = yaml.getConfigurationSection("settings.master-rune")
        val shardsSection = yaml.getConfigurationSection("settings.rune-shards")
        val activeSkillSection = yaml.getConfigurationSection("settings.active-skill")
        val overheadSection = yaml.getConfigurationSection("settings.overhead-indicator")
        val defaultOverhead = OverheadIndicatorSettings()
        val itemSection = rebirthSection?.getConfigurationSection("item")

        val itemMaterial = Material.matchMaterial(itemSection?.getString("material") ?: "POTION")
            ?: Material.POTION
        val runeMaterial = Material.matchMaterial(runeSection?.getString("material") ?: "AMETHYST_SHARD")
            ?: Material.AMETHYST_SHARD
        val tier3RuneMaterial = Material.matchMaterial(tier3RuneSection?.getString("material") ?: "AMETHYST_SHARD")
            ?: Material.AMETHYST_SHARD
        val masterRuneMaterial = Material.matchMaterial(masterRuneSection?.getString("material") ?: "NETHER_STAR")
            ?: Material.NETHER_STAR
        val defaultRuneSettings = UpgradeRuneSettings()
        val defaultTier3Settings = Tier3RuneSettings()
        val defaultMasterSettings = MasterRuneSettings()
        val defaultShardSettings = RuneShardSettings()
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
                cooldownSeconds = (rebirthSection?.getLong("cooldown-seconds", 43200L) ?: 43200L).coerceAtLeast(0L),
                allowChangeFromLegendary = rebirthSection?.getBoolean("allow-change-from-legendary", false) ?: false,
                nauseaTicks = (rebirthSection?.getInt("nausea-ticks", 20) ?: 20).coerceAtLeast(0),
                visionEffect = rebirthSection?.getString("vision-effect")?.uppercase() ?: "DARKNESS",
                visionTicks = (rebirthSection?.getInt("vision-ticks", 20) ?: 20).coerceAtLeast(0),
                resetTierOnRebirth = rebirthSection?.getBoolean("reset-tier-on-rebirth", true) ?: true,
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
            upgradeRune = UpgradeRuneSettings(
                material = runeMaterial,
                displayName = runeSection?.getString("display-name") ?: defaultRuneSettings.displayName,
                lore = runeSection?.getStringList("lore")?.takeIf { it.isNotEmpty() } ?: defaultRuneSettings.lore,
                glint = runeSection?.getBoolean("glint", true) ?: true,
                maxStackSize = (runeSection?.getInt("max-stack-size", 16) ?: 16).coerceIn(1, 64),
            ),
            tier3Rune = Tier3RuneSettings(
                material = tier3RuneMaterial,
                displayName = tier3RuneSection?.getString("display-name") ?: defaultTier3Settings.displayName,
                lore = tier3RuneSection?.getStringList("lore")?.takeIf { it.isNotEmpty() } ?: defaultTier3Settings.lore,
                glint = tier3RuneSection?.getBoolean("glint", true) ?: true,
                maxStackSize = (tier3RuneSection?.getInt("max-stack-size", 16) ?: 16).coerceIn(1, 64),
            ),
            masterRune = MasterRuneSettings(
                material = masterRuneMaterial,
                displayName = masterRuneSection?.getString("display-name") ?: defaultMasterSettings.displayName,
                lore = masterRuneSection?.getStringList("lore")?.takeIf { it.isNotEmpty() } ?: defaultMasterSettings.lore,
                glint = masterRuneSection?.getBoolean("glint", true) ?: true,
                maxStackSize = (masterRuneSection?.getInt("max-stack-size", 1) ?: 1).coerceIn(1, 64),
            ),
            runeShards = RuneShardSettings(
                tier2 = parseShardSpec("tier2", shardsSection?.getConfigurationSection("tier2"), defaultShardSettings.tier2),
                tier3 = parseShardSpec("tier3", shardsSection?.getConfigurationSection("tier3"), defaultShardSettings.tier3),
                master = parseShardSpec("master", shardsSection?.getConfigurationSection("master"), defaultShardSettings.master),
            ),
            activeSkill = ActiveSkillTriggerSettings(
                doubleSneakTrigger = activeSkillSection?.getBoolean("double-sneak-trigger", true) ?: true,
                doubleSneakWindowMs = (activeSkillSection?.getLong("double-sneak-window-ms", 400L) ?: 400L)
                    .coerceIn(150L, 1500L),
                sneakSwapTrigger = activeSkillSection?.getBoolean("sneak-swap-trigger", false) ?: false,
            ),
            overheadIndicator = OverheadIndicatorSettings(
                enabled = overheadSection?.getBoolean("enabled", defaultOverhead.enabled) ?: defaultOverhead.enabled,
                viewRangeBlocks = (overheadSection?.getDouble("view-range-blocks", defaultOverhead.viewRangeBlocks)
                    ?: defaultOverhead.viewRangeBlocks).coerceIn(4.0, 128.0),
                yOffset = (overheadSection?.getDouble("y-offset", defaultOverhead.yOffset.toDouble())
                    ?: defaultOverhead.yOffset.toDouble()).toFloat().coerceIn(0.0f, 3.0f),
                scale = (overheadSection?.getDouble("scale", defaultOverhead.scale.toDouble())
                    ?: defaultOverhead.scale.toDouble()).toFloat().coerceIn(0.3f, 2.0f),
                textOpacity = (overheadSection?.getInt("text-opacity", defaultOverhead.textOpacity)
                    ?: defaultOverhead.textOpacity).coerceIn(30, 255),
                hideWhenSneaking = overheadSection?.getBoolean("hide-when-sneaking", defaultOverhead.hideWhenSneaking)
                    ?: defaultOverhead.hideWhenSneaking,
                showToSelf = overheadSection?.getBoolean("show-to-self", defaultOverhead.showToSelf)
                    ?: defaultOverhead.showToSelf,
                format = overheadSection?.getString("format")?.takeIf { it.isNotBlank() } ?: defaultOverhead.format,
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

        val legendary = section.getBoolean("legendary", false)
        val baseAttributes = parseAttributes(attr, RaceAttributeConfig())
        val baseCombat = parseCombat(combat, RaceCombatConfig())
        val baseUtility = parseUtility(utility, RaceUtilityConfig())
        val baseSkill = parseSkill(skill, skillType)

        val masterRuneName = section.getString("master-rune-name")?.takeIf { it.isNotBlank() }
            ?: if (!legendary) "Master Rune ($id)" else null

        val baseRace = RaceDefinition(
            id = id,
            displayName = section.getString("display-name") ?: id,
            subtitle = section.getString("subtitle") ?: "",
            selectable = section.getBoolean("selectable", true),
            legendary = legendary,
            icon = icon,
            iconModel = section.getString("icon-model")?.takeIf { it.isNotBlank() },
            iconGlyph = section.getString("icon-glyph") ?: "",
            bedrockIcon = section.getString("bedrock-icon")?.takeIf { it.isNotBlank() },
            passiveAuraColorHex = section.getString("passive-aura-color")?.takeIf { it.isNotBlank() },
            upgradeRuneModel = section.getString("upgrade-rune-model")?.takeIf { it.isNotBlank() }
                ?: if (!legendary) "rune_$id" else null,
            upgradeRuneCustomModelData = section.getInt("upgrade-rune-custom-model-data", 0).takeIf { it > 0 },
            tier3RuneModel = section.getString("tier3-rune-model")?.takeIf { it.isNotBlank() }
                ?: if (!legendary) "tier3_rune_$id" else null,
            tier3RuneCustomModelData = section.getInt("tier3-rune-custom-model-data", 0).takeIf { it > 0 },
            catalystMaterial = section.getString("catalyst")?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                Material.matchMaterial(raw)
            },
            masterRuneName = masterRuneName,
            masterRuneModel = section.getString("master-rune-model")?.takeIf { it.isNotBlank() }
                ?: if (!legendary) "master_rune_$id" else null,
            masterRuneCustomModelData = section.getInt("master-rune-custom-model-data", 0).takeIf { it > 0 },
            tradeOffs = section.getStringList("trade-off"),
            menuSlot = menuSlot,
            lore = section.getStringList("lore"),
            attributes = baseAttributes,
            combat = baseCombat,
            utility = baseUtility,
            skill = baseSkill,
            tier = if (legendary) RaceTier.MASTER else RaceTier.MIN,
        )

        val tiersSection = section.getConfigurationSection("tiers")
        val summaries = linkedMapOf<Int, RaceTierSummary>()
        findTierSection(tiersSection, RaceTier.MIN)?.let { tierOneSection ->
            val summaryName = tierOneSection.getString("name")?.takeIf { it.isNotBlank() }
                ?: RaceTier.displayName(RaceTier.MIN)
            summaries[RaceTier.MIN] = RaceTierSummary(RaceTier.MIN, summaryName, tierOneSection.getStringList("lore"))
        }
        val snapshots = mutableListOf(baseRace)
        var previous = baseRace

        for (tierLevel in RaceTier.TIER_II..RaceTier.MASTER) {
            val tierSection = findTierSection(tiersSection, tierLevel)
            if (tierSection != null) {
                val summaryName = tierSection.getString("name")?.takeIf { it.isNotBlank() }
                    ?: RaceTier.displayName(tierLevel)
                val summaryLore = tierSection.getStringList("lore")
                summaries[tierLevel] = RaceTierSummary(tierLevel, summaryName, summaryLore)
            }
            val nextSnapshot = if (legendary || tierSection == null) {
                previous.copy(tier = if (legendary) RaceTier.MASTER else tierLevel)
            } else {
                val nextAttr = parseAttributes(tierSection.getConfigurationSection("attributes"), previous.attributes)
                val nextCombat = parseCombat(tierSection.getConfigurationSection("combat"), previous.combat)
                val nextUtility = parseUtility(tierSection.getConfigurationSection("utility"), previous.utility)
                val nextSkill = parseTierSkillOverlay(tierSection.getConfigurationSection("skill"), baseSkill, previous.skill)
                previous.copy(
                    attributes = nextAttr,
                    combat = nextCombat,
                    utility = nextUtility,
                    skill = nextSkill,
                    tier = tierLevel,
                )
            }
            snapshots += nextSnapshot
            previous = nextSnapshot
        }

        val immutableSummaries = summaries.toMap()
        val finalizedSnapshots = snapshots.map { it.copy(tierSummaries = immutableSummaries) }
        val updatedSnapshots = finalizedSnapshots.map { snap -> snap.copy(tierSnapshots = finalizedSnapshots) }
        return updatedSnapshots[if (legendary) RaceTier.MASTER - 1 else 0]
    }

    private fun parseShardSpec(
        id: String,
        section: ConfigurationSection?,
        fallback: RuneShardSpec,
    ): RuneShardSpec {
        if (section == null) return fallback
        val material = section.getString("material")?.let { Material.matchMaterial(it) } ?: fallback.material
        val cmd = section.getInt("custom-model-data", fallback.visual.customModelData ?: 0).takeIf { it > 0 }
        return RuneShardSpec(
            id = id,
            material = material,
            displayName = section.getString("display-name") ?: fallback.displayName,
            lore = section.getStringList("lore").takeIf { it.isNotEmpty() } ?: fallback.lore,
            maxStackSize = section.getInt("max-stack-size", fallback.maxStackSize).coerceIn(1, 64),
            visual = ItemVisualSpec(
                itemModel = section.getString("item-model")?.takeIf { it.isNotBlank() } ?: fallback.visual.itemModel,
                customModelData = cmd,
                glint = section.getBoolean("glint", fallback.visual.glint ?: true),
            ),
        )
    }

    private fun findTierSection(tiersSection: ConfigurationSection?, tier: Int): ConfigurationSection? {
        if (tiersSection == null) return null
        val candidates = when (tier) {
            RaceTier.MIN -> listOf("1", "i", "tier1", "tier_1")
            RaceTier.TIER_II -> listOf("2", "ii", "tier2", "tier_2")
            RaceTier.TIER_III -> listOf("3", "iii", "tier3", "tier_3")
            RaceTier.MASTER -> listOf("4", "master", "iv", "tier4", "tier_4")
            else -> emptyList()
        }
        return candidates.firstNotNullOfOrNull { tiersSection.getConfigurationSection(it) }
    }

    private fun parseAttributes(
        section: ConfigurationSection?,
        fallback: RaceAttributeConfig,
    ): RaceAttributeConfig {
        if (section == null) return fallback
        return RaceAttributeConfig(
            maxHealthDelta = doubleOr(section, "max-health-delta", fallback.maxHealthDelta),
            movementSpeedMultiplier = doubleOr(section, "movement-speed-multiplier", fallback.movementSpeedMultiplier),
            knockbackResistance = doubleOr(section, "knockback-resistance", fallback.knockbackResistance),
            waterMovementEfficiency = doubleOr(section, "water-movement-efficiency", fallback.waterMovementEfficiency),
        )
    }

    private fun parseCombat(
        section: ConfigurationSection?,
        fallback: RaceCombatConfig,
    ): RaceCombatConfig {
        if (section == null) return fallback
        val forestFall = if (section.contains("forest-fall-damage-multiplier")) {
            section.getDouble("forest-fall-damage-multiplier")
        } else {
            fallback.forestFallDamageMultiplier
        }
        return RaceCombatConfig(
            meleeDamageMultiplier = doubleOr(section, "melee-damage-multiplier", fallback.meleeDamageMultiplier),
            axeMaceDamageMultiplier = doubleOr(section, "axe-mace-damage-multiplier", fallback.axeMaceDamageMultiplier),
            projectileDamageMultiplier = doubleOr(section, "projectile-damage-multiplier", fallback.projectileDamageMultiplier),
            spearTridentDamageMultiplier = doubleOr(section, "spear-trident-damage-multiplier", fallback.spearTridentDamageMultiplier),
            fallDamageMultiplier = doubleOr(section, "fall-damage-multiplier", fallback.fallDamageMultiplier),
            forestFallDamageMultiplier = forestFall,
            fireDamageMultiplier = doubleOr(section, "fire-damage-multiplier", fallback.fireDamageMultiplier),
            lightningDamageMultiplier = doubleOr(section, "lightning-damage-multiplier", fallback.lightningDamageMultiplier),
            landingGustMinFall = doubleOr(section, "landing-gust-min-fall", fallback.landingGustMinFall),
            landingGustVelocity = doubleOr(section, "landing-gust-velocity", fallback.landingGustVelocity),
            meleeFragilityHealthDelta = doubleOr(section, "melee-fragility-health-delta", fallback.meleeFragilityHealthDelta),
            meleeFragilityDurationTicks = longOr(section, "melee-fragility-duration-ticks", fallback.meleeFragilityDurationTicks),
            postKillSpeedTicks = intOr(section, "post-kill-speed-ticks", fallback.postKillSpeedTicks),
            postKillSpeedAmplifier = intOr(section, "post-kill-speed-amplifier", fallback.postKillSpeedAmplifier),
            soloHealthDelta = doubleOr(section, "solo-health-delta", fallback.soloHealthDelta),
            allyCheckRadius = doubleOr(section, "ally-check-radius", fallback.allyCheckRadius),
            lightningDischargeChance = doubleOr(section, "lightning-discharge-chance", fallback.lightningDischargeChance),
            lightningDischargeCooldownMs = longOr(section, "lightning-discharge-cooldown-ms", fallback.lightningDischargeCooldownMs),
            lightningDischargeDamage = doubleOr(section, "lightning-discharge-damage", fallback.lightningDischargeDamage),
            immuneFreezeWitherPoison = boolOr(section, "immune-freeze-wither-poison", fallback.immuneFreezeWitherPoison),
            immuneFire = boolOr(section, "immune-fire", fallback.immuneFire),
            allDamageReduction = doubleOr(section, "all-damage-reduction", fallback.allDamageReduction).coerceIn(0.0, 0.85),
            dodgeChance = doubleOr(section, "dodge-chance", fallback.dodgeChance).coerceIn(0.0, 0.75),
            meleeLifesteal = doubleOr(section, "melee-lifesteal", fallback.meleeLifesteal).coerceIn(0.0, 1.0),
            undyingCooldownSeconds = longOr(section, "undying-cooldown-seconds", fallback.undyingCooldownSeconds).coerceAtLeast(0L),
            undyingHealAmount = doubleOr(section, "undying-heal-amount", fallback.undyingHealAmount).coerceAtLeast(1.0),
            undyingInvulnTicks = intOr(section, "undying-invuln-ticks", fallback.undyingInvulnTicks).coerceAtLeast(0),
            soulDrainHeal = doubleOr(section, "soul-drain-heal", fallback.soulDrainHeal),
            frostAuraSlowTicks = intOr(section, "frost-aura-slow-ticks", fallback.frostAuraSlowTicks),
            frostAuraFreezeTicks = intOr(section, "frost-aura-freeze-ticks", fallback.frostAuraFreezeTicks),
            lowHealthResistThreshold = doubleOr(section, "low-health-resist-threshold", fallback.lowHealthResistThreshold).coerceIn(0.0, 1.0),
            lowHealthResistTicks = intOr(section, "low-health-resist-ticks", fallback.lowHealthResistTicks).coerceAtLeast(0),
            lowHealthResistCooldownMs = longOr(section, "low-health-resist-cooldown-ms", fallback.lowHealthResistCooldownMs).coerceAtLeast(0L),
            killHealAmount = doubleOr(section, "kill-heal-amount", fallback.killHealAmount).coerceAtLeast(0.0),
            killHealRangedOnly = boolOr(section, "kill-heal-ranged-only", fallback.killHealRangedOnly),
            killSpeedTicks = intOr(section, "kill-speed-ticks", fallback.killSpeedTicks).coerceAtLeast(0),
            killSpeedAmplifier = intOr(section, "kill-speed-amplifier", fallback.killSpeedAmplifier).coerceAtLeast(0),
            killSkillCooldownReductionSeconds = longOr(section, "kill-skill-cooldown-reduction-seconds", fallback.killSkillCooldownReductionSeconds).coerceAtLeast(0L),
            allyAuraDamageReduction = doubleOr(section, "ally-aura-damage-reduction", fallback.allyAuraDamageReduction).coerceIn(0.0, 0.50),
            allyAuraRadius = doubleOr(section, "ally-aura-radius", fallback.allyAuraRadius).coerceAtLeast(1.0),
            wetDamageMultiplier = doubleOr(section, "wet-damage-multiplier", fallback.wetDamageMultiplier),
            floraProjectileReduction = doubleOr(section, "flora-projectile-reduction", fallback.floraProjectileReduction).coerceIn(0.0, 0.85),
            projectileDodgeChance = doubleOr(section, "projectile-dodge-chance", fallback.projectileDodgeChance).coerceIn(0.0, 0.75),
        )
    }

    private fun parseUtility(
        section: ConfigurationSection?,
        fallback: RaceUtilityConfig,
    ): RaceUtilityConfig {
        if (section == null) return fallback
        return RaceUtilityConfig(
            combatXpBonus = doubleOr(section, "combat-xp-bonus", fallback.combatXpBonus),
            potionDurationBonus = doubleOr(section, "potion-duration-bonus", fallback.potionDurationBonus).coerceAtLeast(0.0),
            enchantingEfficiencyBonus = doubleOr(section, "enchanting-efficiency-bonus", fallback.enchantingEfficiencyBonus),
            tradePayoutBonus = doubleOr(section, "trade-payout-bonus", fallback.tradePayoutBonus),
            vaultLuckBonus = doubleOr(section, "vault-luck-bonus", fallback.vaultLuckBonus),
            oreFortuneBonus = doubleOr(section, "ore-fortune-bonus", fallback.oreFortuneBonus),
            cropYieldBonus = doubleOr(section, "crop-yield-bonus", fallback.cropYieldBonus),
            waterDolphinsGrace = boolOr(section, "water-dolphins-grace", fallback.waterDolphinsGrace),
            boatSpeedMultiplier = doubleOr(section, "boat-speed-multiplier", fallback.boatSpeedMultiplier),
            fishingBonusChance = doubleOr(section, "fishing-bonus-chance", fallback.fishingBonusChance),
            sandSpeedPenalty = doubleOr(section, "sand-speed-penalty", fallback.sandSpeedPenalty),
            daylightFloraRegen = boolOr(section, "daylight-flora-regen", fallback.daylightFloraRegen),
            floraRegenIntervalTicks = longOr(section, "flora-regen-interval-ticks", fallback.floraRegenIntervalTicks).coerceAtLeast(20L),
            floraRegenAmount = doubleOr(section, "flora-regen-amount", fallback.floraRegenAmount),
            xpOrbBonus = doubleOr(section, "xp-orb-bonus", fallback.xpOrbBonus),
            waterBreathingInWater = boolOr(section, "water-breathing-in-water", fallback.waterBreathingInWater),
            glideNoHungerDrain = boolOr(section, "glide-no-hunger-drain", fallback.glideNoHungerDrain),
            goldenFortuneChance = doubleOr(section, "golden-fortune-chance", fallback.goldenFortuneChance).coerceIn(0.0, 1.0),
            doubleJumpVelocity = doubleOr(section, "double-jump-velocity", fallback.doubleJumpVelocity).coerceIn(0.0, 2.5),
            doubleJumpCooldownMs = longOr(section, "double-jump-cooldown-ms", fallback.doubleJumpCooldownMs).coerceAtLeast(0L),
        )
    }

    private fun parseSkill(
        section: ConfigurationSection?,
        skillType: RaceActiveSkillType,
    ): RaceActiveSkillConfig = RaceActiveSkillConfig(
        type = skillType,
        description = section?.getString("description") ?: "",
        cooldownSeconds = (section?.getLong("cooldown-seconds", 30L) ?: 30L).coerceAtLeast(0L),
        radius = (section?.getDouble("radius", 12.0) ?: 12.0).coerceAtLeast(1.0),
        durationTicks = (section?.getInt("duration-ticks", 100) ?: 100).coerceAtLeast(1),
        auraColorHex = section?.getString("aura-color")?.takeIf { it.isNotBlank() } ?: "#FFFFFF",
        instantHeal = (section?.getDouble("instant-heal", 0.0) ?: 0.0).coerceAtLeast(0.0),
        bonusDamage = (section?.getDouble("bonus-damage", 0.0) ?: 0.0).coerceAtLeast(0.0),
        cleanseDebuffs = section?.getBoolean("cleanse-debuffs", false) ?: false,
        cureFireAndPoison = section?.getBoolean("cure-fire-and-poison", false) ?: false,
        markDamageBonus = (section?.getDouble("mark-damage-bonus", 0.0) ?: 0.0).coerceIn(0.0, 2.0),
        markSuppressCrits = section?.getBoolean("mark-suppress-crits", false) ?: false,
        chainTargets = (section?.getInt("chain-targets", 0) ?: 0).coerceIn(0, 12),
        chainRange = (section?.getDouble("chain-range", 7.0) ?: 7.0).coerceAtLeast(1.0),
        chainDamageRatio = (section?.getDouble("chain-damage-ratio", 0.0) ?: 0.0).coerceIn(0.0, 1.5),
        ambushMultiplier = (section?.getDouble("ambush-multiplier", 1.0) ?: 1.0).coerceIn(1.0, 5.0),
        ambushArmorPierce = (section?.getDouble("ambush-armor-pierce", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
        decoyExplosionDamage = (section?.getDouble("decoy-explosion-damage", 0.0) ?: 0.0).coerceAtLeast(0.0),
        decoyExplosionRadius = (section?.getDouble("decoy-explosion-radius", 5.0) ?: 5.0).coerceAtLeast(1.0),
        hpDrainPercent = (section?.getDouble("hp-drain-percent", 0.0) ?: 0.0).coerceIn(0.0, 0.90),
        summonCount = (section?.getInt("summon-count", 0) ?: 0).coerceIn(0, 8),
        summonDurationTicks = (section?.getInt("summon-duration-ticks", 240) ?: 240).coerceAtLeast(20),
        activeKillHeal = (section?.getDouble("active-kill-heal", 0.0) ?: 0.0).coerceAtLeast(0.0),
        reflectDamageMultiplier = (section?.getDouble("reflect-damage-multiplier", 1.0) ?: 1.0).coerceIn(0.5, 4.0),
        radiantBonusDamageFraction = (section?.getDouble("radiant-bonus-damage-fraction", 0.0) ?: 0.0).coerceIn(0.0, 2.0),
        radiantBlindTicks = (section?.getInt("radiant-blind-ticks", 0) ?: 0).coerceAtLeast(0),
        allyBuffRadius = (section?.getDouble("ally-buff-radius", 10.0) ?: 10.0).coerceAtLeast(1.0),
        allyDamageReduction = (section?.getDouble("ally-damage-reduction", 0.0) ?: 0.0).coerceIn(0.0, 0.60),
        allyDamageReductionTicks = (section?.getInt("ally-damage-reduction-ticks", 0) ?: 0).coerceAtLeast(0),
        killExtendTicks = (section?.getInt("kill-extend-ticks", 0) ?: 0).coerceAtLeast(0),
        maxExtendTicks = (section?.getInt("max-extend-ticks", 0) ?: 0).coerceAtLeast(0),
        slamBonusDamage = (section?.getDouble("slam-bonus-damage", 0.0) ?: 0.0).coerceAtLeast(0.0),
        slamKnockback = (section?.getDouble("slam-knockback", 0.0) ?: 0.0).coerceAtLeast(0.0),
        firstHitSlowTicks = (section?.getInt("first-hit-slow-ticks", 0) ?: 0).coerceAtLeast(0),
        firstHitSlowAmplifier = (section?.getInt("first-hit-slow-amplifier", 0) ?: 0).coerceAtLeast(0),
        rootTicks = (section?.getInt("root-ticks", 0) ?: 0).coerceAtLeast(0),
        rootAmplifier = (section?.getInt("root-amplifier", 0) ?: 0).coerceAtLeast(0),
        rootRadius = (section?.getDouble("root-radius", 5.0) ?: 5.0).coerceAtLeast(1.0),
        dashVelocity = (section?.getDouble("dash-velocity", 0.0) ?: 0.0).coerceIn(0.0, 2.0),
        jumpLaunchVelocity = (section?.getDouble("jump-launch-velocity", 0.0) ?: 0.0).coerceIn(0.0, 1.8),
        jumpBoostAmplifier = (section?.getInt("jump-boost-amplifier", 1) ?: 1).coerceIn(0, 4),
        warcryRadius = (section?.getDouble("warcry-radius", 0.0) ?: 0.0).coerceIn(0.0, 10.0),
        warcryWeaknessTicks = (section?.getInt("warcry-weakness-ticks", 0) ?: 0).coerceIn(0, 120),
        pulseCount = (section?.getInt("pulse-count", 0) ?: 0).coerceIn(0, 6),
        pulseIntervalTicks = (section?.getInt("pulse-interval-ticks", 50) ?: 50).coerceIn(20, 120),
        pulseHealAmount = (section?.getDouble("pulse-heal-amount", 0.0) ?: 0.0).coerceIn(0.0, 10.0),
        recoilDamage = (section?.getDouble("recoil-damage", 0.0) ?: 0.0).coerceIn(0.0, 6.0),
        recoilCooldownMs = (section?.getLong("recoil-cooldown-ms", 1500L) ?: 1500L).coerceIn(250L, 10000L),
        foresightDodgeWindowTicks = (section?.getInt("foresight-dodge-window-ticks", 0) ?: 0).coerceIn(0, 200),
    )

    private fun parseTierSkillOverlay(
        section: ConfigurationSection?,
        base: RaceActiveSkillConfig,
        previous: RaceActiveSkillConfig,
    ): RaceActiveSkillConfig {
        if (section == null) return previous
        val durationTicks = when {
            section.contains("duration-ticks") -> section.getInt("duration-ticks")
            section.contains("duration-bonus-ticks") -> base.durationTicks + section.getInt("duration-bonus-ticks")
            else -> previous.durationTicks
        }.coerceAtLeast(1)

        val cooldownSeconds = when {
            section.contains("cooldown-seconds") -> section.getLong("cooldown-seconds")
            section.contains("cooldown-multiplier") ->
                (base.cooldownSeconds * section.getDouble("cooldown-multiplier")).toLong()
            else -> previous.cooldownSeconds
        }.coerceAtLeast(0L)

        val instantHeal = when {
            section.contains("instant-heal") -> section.getDouble("instant-heal")
            section.contains("extra-heal") -> base.instantHeal + section.getDouble("extra-heal")
            else -> previous.instantHeal
        }.coerceAtLeast(0.0)

        return previous.copy(
            cooldownSeconds = cooldownSeconds,
            radius = doubleOr(section, "radius", previous.radius).coerceAtLeast(1.0),
            durationTicks = durationTicks,
            instantHeal = instantHeal,
            bonusDamage = doubleOr(section, "bonus-damage", previous.bonusDamage).coerceAtLeast(0.0),
            cleanseDebuffs = boolOr(section, "cleanse-debuffs", previous.cleanseDebuffs),
            cureFireAndPoison = boolOr(section, "cure-fire-and-poison", previous.cureFireAndPoison),
            markDamageBonus = doubleOr(section, "mark-damage-bonus", previous.markDamageBonus).coerceIn(0.0, 2.0),
            markSuppressCrits = boolOr(section, "mark-suppress-crits", previous.markSuppressCrits),
            chainTargets = intOr(section, "chain-targets", previous.chainTargets).coerceIn(0, 12),
            chainRange = doubleOr(section, "chain-range", previous.chainRange).coerceAtLeast(1.0),
            chainDamageRatio = doubleOr(section, "chain-damage-ratio", previous.chainDamageRatio).coerceIn(0.0, 1.5),
            ambushMultiplier = doubleOr(section, "ambush-multiplier", previous.ambushMultiplier).coerceIn(1.0, 5.0),
            ambushArmorPierce = doubleOr(section, "ambush-armor-pierce", previous.ambushArmorPierce).coerceIn(0.0, 1.0),
            decoyExplosionDamage = doubleOr(section, "decoy-explosion-damage", previous.decoyExplosionDamage).coerceAtLeast(0.0),
            decoyExplosionRadius = doubleOr(section, "decoy-explosion-radius", previous.decoyExplosionRadius).coerceAtLeast(1.0),
            hpDrainPercent = doubleOr(section, "hp-drain-percent", previous.hpDrainPercent).coerceIn(0.0, 0.90),
            summonCount = intOr(section, "summon-count", previous.summonCount).coerceIn(0, 8),
            summonDurationTicks = intOr(section, "summon-duration-ticks", previous.summonDurationTicks).coerceAtLeast(20),
            activeKillHeal = doubleOr(section, "active-kill-heal", previous.activeKillHeal).coerceAtLeast(0.0),
            reflectDamageMultiplier = doubleOr(section, "reflect-damage-multiplier", previous.reflectDamageMultiplier).coerceIn(0.5, 4.0),
            radiantBonusDamageFraction = doubleOr(section, "radiant-bonus-damage-fraction", previous.radiantBonusDamageFraction).coerceIn(0.0, 2.0),
            radiantBlindTicks = intOr(section, "radiant-blind-ticks", previous.radiantBlindTicks).coerceAtLeast(0),
            allyBuffRadius = doubleOr(section, "ally-buff-radius", previous.allyBuffRadius).coerceAtLeast(1.0),
            allyDamageReduction = doubleOr(section, "ally-damage-reduction", previous.allyDamageReduction).coerceIn(0.0, 0.60),
            allyDamageReductionTicks = intOr(section, "ally-damage-reduction-ticks", previous.allyDamageReductionTicks).coerceAtLeast(0),
            killExtendTicks = intOr(section, "kill-extend-ticks", previous.killExtendTicks).coerceAtLeast(0),
            maxExtendTicks = intOr(section, "max-extend-ticks", previous.maxExtendTicks).coerceAtLeast(0),
            slamBonusDamage = doubleOr(section, "slam-bonus-damage", previous.slamBonusDamage).coerceAtLeast(0.0),
            slamKnockback = doubleOr(section, "slam-knockback", previous.slamKnockback).coerceAtLeast(0.0),
            firstHitSlowTicks = intOr(section, "first-hit-slow-ticks", previous.firstHitSlowTicks).coerceAtLeast(0),
            firstHitSlowAmplifier = intOr(section, "first-hit-slow-amplifier", previous.firstHitSlowAmplifier).coerceAtLeast(0),
            rootTicks = intOr(section, "root-ticks", previous.rootTicks).coerceAtLeast(0),
            rootAmplifier = intOr(section, "root-amplifier", previous.rootAmplifier).coerceAtLeast(0),
            rootRadius = doubleOr(section, "root-radius", previous.rootRadius).coerceAtLeast(1.0),
            dashVelocity = doubleOr(section, "dash-velocity", previous.dashVelocity).coerceIn(0.0, 2.0),
            jumpLaunchVelocity = doubleOr(section, "jump-launch-velocity", previous.jumpLaunchVelocity).coerceIn(0.0, 1.8),
            jumpBoostAmplifier = intOr(section, "jump-boost-amplifier", previous.jumpBoostAmplifier).coerceIn(0, 4),
            warcryRadius = doubleOr(section, "warcry-radius", previous.warcryRadius).coerceIn(0.0, 10.0),
            warcryWeaknessTicks = intOr(section, "warcry-weakness-ticks", previous.warcryWeaknessTicks).coerceIn(0, 120),
            pulseCount = intOr(section, "pulse-count", previous.pulseCount).coerceIn(0, 6),
            pulseIntervalTicks = intOr(section, "pulse-interval-ticks", previous.pulseIntervalTicks).coerceIn(20, 120),
            pulseHealAmount = doubleOr(section, "pulse-heal-amount", previous.pulseHealAmount).coerceIn(0.0, 10.0),
            recoilDamage = doubleOr(section, "recoil-damage", previous.recoilDamage).coerceIn(0.0, 6.0),
            recoilCooldownMs = longOr(section, "recoil-cooldown-ms", previous.recoilCooldownMs).coerceIn(250L, 10000L),
            foresightDodgeWindowTicks = intOr(section, "foresight-dodge-window-ticks", previous.foresightDodgeWindowTicks).coerceIn(0, 200),
        )
    }

    private fun doubleOr(section: ConfigurationSection, key: String, fallback: Double): Double =
        if (section.contains(key)) section.getDouble(key) else fallback

    private fun intOr(section: ConfigurationSection, key: String, fallback: Int): Int =
        if (section.contains(key)) section.getInt(key) else fallback

    private fun longOr(section: ConfigurationSection, key: String, fallback: Long): Long =
        if (section.contains(key)) section.getLong(key) else fallback

    private fun boolOr(section: ConfigurationSection, key: String, fallback: Boolean): Boolean =
        if (section.contains(key)) section.getBoolean(key) else fallback

    companion object {
        const val FILE_NAME = "races.yml"
    }
}
