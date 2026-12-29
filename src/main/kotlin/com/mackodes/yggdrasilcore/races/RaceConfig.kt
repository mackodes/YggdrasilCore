package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import org.bukkit.Material

enum class RaceActiveSkillType(val displayName: String) {
    NONE("None"),
    VALKYRIE_ASCENT("Valkyrie's Ascent"),
    BERSERKER_FURY("Berserker's Fury"),
    HYMN_OF_RENEWAL("Hymn of Renewal"),
    TEMPEST_SURGE("Tempest Surge"),
    WORLD_TREE_EMBRACE("World-Tree's Embrace"),
    SEER_REFLEX("Seer's Reflex"),
    ALLFATHER_SIGHT_WARD("Allfather's Decree"),
    WRATH_OF_MIDGARD("Wrath of Midgard"),
    TRICKSTER_DECOY("Shadow of Jotunheim"),
    GRASP_OF_HELHEIM("Grasp of Helheim"),
    BIFROST_VIGILANCE("Bifrost Overdrive"),
}

object RaceTier {
    const val MIN = 1
    const val TIER_II = 2
    const val TIER_III = 3
    const val MASTER = 4

    fun clamp(tier: Int): Int = tier.coerceIn(MIN, MASTER)

    fun displayName(tier: Int): String = when (clamp(tier)) {
        MIN -> "Tier I"
        TIER_II -> "Tier II"
        TIER_III -> "Tier III"
        else -> "Master"
    }

    fun shortName(tier: Int): String = when (clamp(tier)) {
        MIN -> "I"
        TIER_II -> "II"
        TIER_III -> "III"
        else -> "Master"
    }

    fun parse(raw: String): Int? = when (raw.trim().lowercase()) {
        "1", "i", "tier1", "tier_1" -> MIN
        "2", "ii", "tier2", "tier_2" -> TIER_II
        "3", "iii", "tier3", "tier_3" -> TIER_III
        "4", "iv", "tier4", "tier_4", "master" -> MASTER
        else -> null
    }
}

data class RebirthItemSpec(
    val material: Material,
    val displayName: String,
    val lore: List<String>,
    val visual: ItemVisualSpec,
)

data class RebirthSettings(
    val cooldownSeconds: Long,
    val allowChangeFromLegendary: Boolean,
    val nauseaTicks: Int = 20,
    val visionEffect: String = "DARKNESS",
    val visionTicks: Int = 20,
    val resetTierOnRebirth: Boolean = true,
    val item: RebirthItemSpec,
)

data class UpgradeRuneSettings(
    val material: Material = Material.AMETHYST_SHARD,
    val displayName: String = "<gold><bold>Bloodline Rune (Tier II):</bold></gold> <race>",
    val lore: List<String> = listOf(
        "<gray>An etched fragment of the World-Tree attuned to <white><race_plain></white>.</gray>",
        "<yellow>Right-click</yellow> <gray>at <white>Tier I</white> to ascend to <aqua>Tier II</aqua>.</gray>",
        "<gray>Also forged in the center of <aqua>Niflheim Frost Shards</aqua> to craft Tier III.</gray>",
    ),
    val glint: Boolean = true,
    val maxStackSize: Int = 16,
)

data class Tier3RuneSettings(
    val material: Material = Material.AMETHYST_SHARD,
    val displayName: String = "<aqua><bold>Ascended Bloodline Rune (Tier III):</bold></aqua> <race>",
    val lore: List<String> = listOf(
        "<gray>A deepened World-Tree seal attuned to <white><race_plain></white>.</gray>",
        "<yellow>Right-click</yellow> <gray>at <aqua>Tier II</aqua> to ascend to <light_purple>Tier III</light_purple>.</gray>",
        "<gray>Also forged with <gold>Valhalla Aether Shards</gold> + Nether Star to awaken Master.</gray>",
    ),
    val glint: Boolean = true,
    val maxStackSize: Int = 16,
)

data class RuneShardSpec(
    val id: String,
    val material: Material,
    val displayName: String,
    val lore: List<String>,
    val maxStackSize: Int,
    val visual: ItemVisualSpec,
)

data class RuneShardSettings(
    val tier2: RuneShardSpec = RuneShardSpec(
        id = "tier2",
        material = Material.BLAZE_POWDER,
        displayName = "<gold><bold>Asgardian Ember Shard</bold></gold>",
        lore = emptyList(),
        maxStackSize = 64,
        visual = ItemVisualSpec(itemModel = "rune_shard_tier2", customModelData = 1181, glint = true),
    ),
    val tier3: RuneShardSpec = RuneShardSpec(
        id = "tier3",
        material = Material.PRISMARINE_SHARD,
        displayName = "<aqua><bold>Niflheim Frost Shard</bold></aqua>",
        lore = emptyList(),
        maxStackSize = 64,
        visual = ItemVisualSpec(itemModel = "rune_shard_tier3", customModelData = 1182, glint = true),
    ),
    val master: RuneShardSpec = RuneShardSpec(
        id = "master",
        material = Material.ECHO_SHARD,
        displayName = "<light_purple><bold>Valhalla Aether Shard</bold></light_purple>",
        lore = emptyList(),
        maxStackSize = 64,
        visual = ItemVisualSpec(itemModel = "rune_shard_master", customModelData = 1183, glint = true),
    ),
) {
    fun byId(id: String): RuneShardSpec? = when (id.lowercase()) {
        "tier2" -> tier2
        "tier3" -> tier3
        "master" -> master
        else -> null
    }

    fun all(): List<RuneShardSpec> = listOf(tier2, tier3, master)
}

data class MasterRuneSettings(
    val material: Material = Material.NETHER_STAR,
    val displayName: String = "<gold><bold><master_rune></bold></gold>",
    val lore: List<String> = listOf(
        "<gray>Mythic ascension relic attuned to <white><race_plain></white>.</gray>",
        "<yellow>Right-click</yellow> <gray>at <aqua>Tier III</aqua> to awaken <gold>Master</gold> tier.</gray>",
        "<gray>Forged with <light_purple>Valhalla Aether Shards</light_purple> + Nether Star + Tier III Rune.</gray>",
    ),
    val glint: Boolean = true,
    val maxStackSize: Int = 1,
)

enum class RaceUiMode {
    NATIVE,
    CHEST,
}

data class RaceUiSettings(
    val mode: RaceUiMode,
    val columns: Int,
    val randomGlyph: String,
    val randomBedrockIcon: String,
)

data class ActiveSkillTriggerSettings(
    val doubleSneakTrigger: Boolean,
    val doubleSneakWindowMs: Long,
    val sneakSwapTrigger: Boolean,
)

data class OverheadIndicatorSettings(
    val enabled: Boolean = true,
    val viewRangeBlocks: Double = 28.0,
    val yOffset: Float = 0.55f,
    val scale: Float = 0.80f,
    val textOpacity: Int = 230,
    val hideWhenSneaking: Boolean = true,
    val showToSelf: Boolean = true,
    val format: String = "<race_muted> <dark_gray>[</dark_gray><tier_color><tier></tier_color><dark_gray>]</dark_gray>",
)

data class FirstJoinSettings(
    val enabled: Boolean,
    val openDelayTicks: Long,
    val assignRandomOnDismiss: Boolean,
)

data class RaceSettings(
    val firstJoin: FirstJoinSettings,
    val ui: RaceUiSettings,
    val rebirth: RebirthSettings,
    val upgradeRune: UpgradeRuneSettings = UpgradeRuneSettings(),
    val tier3Rune: Tier3RuneSettings = Tier3RuneSettings(),
    val masterRune: MasterRuneSettings = MasterRuneSettings(),
    val runeShards: RuneShardSettings = RuneShardSettings(),
    val activeSkill: ActiveSkillTriggerSettings,
    val overheadIndicator: OverheadIndicatorSettings = OverheadIndicatorSettings(),
)

data class RaceAttributeConfig(
    val maxHealthDelta: Double = 0.0,
    val movementSpeedMultiplier: Double = 0.0,
    val knockbackResistance: Double = 0.0,
    val waterMovementEfficiency: Double = 0.0,
)

data class RaceCombatConfig(
    val meleeDamageMultiplier: Double = 0.0,
    val axeMaceDamageMultiplier: Double = 0.0,
    val projectileDamageMultiplier: Double = 0.0,
    val spearTridentDamageMultiplier: Double = 0.0,
    val fallDamageMultiplier: Double = 1.0,
    val forestFallDamageMultiplier: Double? = null,
    val fireDamageMultiplier: Double = 1.0,
    val lightningDamageMultiplier: Double = 1.0,
    val landingGustMinFall: Double = 0.0,
    val landingGustVelocity: Double = 0.0,
    val meleeFragilityHealthDelta: Double = 0.0,
    val meleeFragilityDurationTicks: Long = 0L,
    val postKillSpeedTicks: Int = 0,
    val postKillSpeedAmplifier: Int = 0,
    val soloHealthDelta: Double = 0.0,
    val allyCheckRadius: Double = 16.0,
    val lightningDischargeChance: Double = 0.0,
    val lightningDischargeCooldownMs: Long = 5000L,
    val lightningDischargeDamage: Double = 0.0,
    val immuneFreezeWitherPoison: Boolean = false,
    val immuneFire: Boolean = false,
    val allDamageReduction: Double = 0.0,
    val dodgeChance: Double = 0.0,
    val meleeLifesteal: Double = 0.0,
    val undyingCooldownSeconds: Long = 0L,
    val undyingHealAmount: Double = 8.0,
    val undyingInvulnTicks: Int = 100,
    val soulDrainHeal: Double = 0.0,
    val frostAuraSlowTicks: Int = 0,
    val frostAuraFreezeTicks: Int = 0,
    val lowHealthResistThreshold: Double = 0.0,
    val lowHealthResistTicks: Int = 0,
    val lowHealthResistCooldownMs: Long = 20000L,
    val killHealAmount: Double = 0.0,
    val killHealRangedOnly: Boolean = false,
    val killSpeedTicks: Int = 0,
    val killSpeedAmplifier: Int = 0,
    val killSkillCooldownReductionSeconds: Long = 0L,
    val allyAuraDamageReduction: Double = 0.0,
    val allyAuraRadius: Double = 12.0,
    val wetDamageMultiplier: Double = 0.0,
    val floraProjectileReduction: Double = 0.0,
    val projectileDodgeChance: Double = 0.0,
)

data class RaceUtilityConfig(
    val combatXpBonus: Double = 0.0,
    val potionDurationBonus: Double = 0.0,
    val enchantingEfficiencyBonus: Double = 0.0,
    val tradePayoutBonus: Double = 0.0,
    val vaultLuckBonus: Double = 0.0,
    val oreFortuneBonus: Double = 0.0,
    val cropYieldBonus: Double = 0.0,
    val waterDolphinsGrace: Boolean = false,
    val boatSpeedMultiplier: Double = 0.0,
    val fishingBonusChance: Double = 0.0,
    val sandSpeedPenalty: Double = 0.0,
    val daylightFloraRegen: Boolean = false,
    val floraRegenIntervalTicks: Long = 80L,
    val floraRegenAmount: Double = 1.0,
    val xpOrbBonus: Double = 0.0,
    val waterBreathingInWater: Boolean = false,
    val glideNoHungerDrain: Boolean = false,
    val goldenFortuneChance: Double = 0.0,
    val doubleJumpVelocity: Double = 0.0,
    val doubleJumpCooldownMs: Long = 1000L,
)

data class RaceActiveSkillConfig(
    val type: RaceActiveSkillType = RaceActiveSkillType.NONE,
    val description: String = "",
    val cooldownSeconds: Long = 30L,
    val radius: Double = 12.0,
    val durationTicks: Int = 100,
    val auraColorHex: String = "#FFFFFF",
    val instantHeal: Double = 0.0,
    val bonusDamage: Double = 0.0,
    val cleanseDebuffs: Boolean = false,
    val cureFireAndPoison: Boolean = false,
    val markDamageBonus: Double = 0.0,
    val markSuppressCrits: Boolean = false,
    val chainTargets: Int = 0,
    val chainRange: Double = 7.0,
    val chainDamageRatio: Double = 0.0,
    val ambushMultiplier: Double = 1.0,
    val ambushArmorPierce: Double = 0.0,
    val decoyExplosionDamage: Double = 0.0,
    val decoyExplosionRadius: Double = 5.0,
    val hpDrainPercent: Double = 0.0,
    val summonCount: Int = 0,
    val summonDurationTicks: Int = 240,
    val activeKillHeal: Double = 0.0,
    val reflectDamageMultiplier: Double = 1.0,
    val radiantBonusDamageFraction: Double = 0.0,
    val radiantBlindTicks: Int = 0,
    val allyBuffRadius: Double = 10.0,
    val allyDamageReduction: Double = 0.0,
    val allyDamageReductionTicks: Int = 0,
    val killExtendTicks: Int = 0,
    val maxExtendTicks: Int = 0,
    val slamBonusDamage: Double = 0.0,
    val slamKnockback: Double = 0.0,
    val firstHitSlowTicks: Int = 0,
    val firstHitSlowAmplifier: Int = 0,
    val rootTicks: Int = 0,
    val rootAmplifier: Int = 0,
    val rootRadius: Double = 5.0,
    val dashVelocity: Double = 0.0,
    val jumpLaunchVelocity: Double = 0.0,
    val jumpBoostAmplifier: Int = 1,
    val warcryRadius: Double = 0.0,
    val warcryWeaknessTicks: Int = 0,
    val pulseCount: Int = 0,
    val pulseIntervalTicks: Int = 50,
    val pulseHealAmount: Double = 0.0,
    val recoilDamage: Double = 0.0,
    val recoilCooldownMs: Long = 1500L,
    val foresightDodgeWindowTicks: Int = 0,
)

data class RaceTierSummary(
    val tier: Int,
    val name: String,
    val lore: List<String>,
)

data class RaceDefinition(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val selectable: Boolean,
    val legendary: Boolean,
    val icon: Material,
    val iconModel: String?,
    val iconGlyph: String,
    val bedrockIcon: String?,
    val passiveAuraColorHex: String?,
    val upgradeRuneModel: String? = null,
    val upgradeRuneCustomModelData: Int? = null,
    val tier3RuneModel: String? = null,
    val tier3RuneCustomModelData: Int? = null,
    val catalystMaterial: Material? = null,
    val masterRuneName: String? = null,
    val masterRuneModel: String? = null,
    val masterRuneCustomModelData: Int? = null,
    val tradeOffs: List<String> = emptyList(),
    val menuSlot: Int?,
    val lore: List<String>,
    val attributes: RaceAttributeConfig,
    val combat: RaceCombatConfig,
    val utility: RaceUtilityConfig,
    val skill: RaceActiveSkillConfig,
    val tier: Int = RaceTier.MIN,
    val tierSummaries: Map<Int, RaceTierSummary> = emptyMap(),
    val tierSnapshots: List<RaceDefinition> = emptyList(),
) {
    fun forTier(targetTier: Int): RaceDefinition {
        if (legendary) return this
        val clamped = RaceTier.clamp(targetTier)
        return if (tierSnapshots.size == RaceTier.MASTER) tierSnapshots[clamped - 1] else this
    }
}
