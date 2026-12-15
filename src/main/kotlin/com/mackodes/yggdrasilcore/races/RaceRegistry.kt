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
            runePotencyBonus = doubleOr(section, "rune-potency-bonus", fallback.runePotencyBonus),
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
