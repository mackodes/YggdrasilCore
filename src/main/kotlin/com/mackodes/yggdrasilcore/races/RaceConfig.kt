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

data class RebirthItemSpec(
    val material: Material,
    val displayName: String,
    val lore: List<String>,
    val visual: ItemVisualSpec,
)

data class RebirthSettings(
    val cooldownSeconds: Long,
    val allowChangeFromLegendary: Boolean,
    val item: RebirthItemSpec,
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

data class FirstJoinSettings(
    val enabled: Boolean,
    val openDelayTicks: Long,
    val assignRandomOnDismiss: Boolean,
)

data class RaceSettings(
    val firstJoin: FirstJoinSettings,
    val ui: RaceUiSettings,
    val rebirth: RebirthSettings,
    val activeSkill: ActiveSkillTriggerSettings,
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
)

data class RaceUtilityConfig(
    val combatXpBonus: Double = 0.0,
    val runePotencyBonus: Double = 0.0,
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
)

data class RaceActiveSkillConfig(
    val type: RaceActiveSkillType = RaceActiveSkillType.NONE,
    val cooldownSeconds: Long = 30L,
    val radius: Double = 12.0,
    val durationTicks: Int = 100,
    val auraColorHex: String = "#FFFFFF",
    val instantHeal: Double = 0.0,
    val bonusDamage: Double = 0.0,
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
    val menuSlot: Int?,
    val lore: List<String>,
    val attributes: RaceAttributeConfig,
    val combat: RaceCombatConfig,
    val utility: RaceUtilityConfig,
    val skill: RaceActiveSkillConfig,
)
