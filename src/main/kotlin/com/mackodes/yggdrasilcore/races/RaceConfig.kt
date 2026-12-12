package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import org.bukkit.Material

enum class RaceActiveSkillType(val displayName: String) {
    NONE("None"),
    SONG_OF_RENEWAL("Song of Renewal"),
    FORESIGHT_PULSE("Foresight Pulse"),
    ALLFATHER_SIGHT_WARD("Allfather's Sight & Storm Ward"),
    TRICKSTER_DECOY("Smoke Dash & Decoy"),
    BIFROST_VIGILANCE("Bifrost Vigilance"),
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

data class FirstJoinSettings(
    val enabled: Boolean,
    val openDelayTicks: Long,
    val allowCloseWithoutChoosing: Boolean,
)

data class RaceSettings(
    val firstJoin: FirstJoinSettings,
    val rebirth: RebirthSettings,
    val sneakSwapTrigger: Boolean,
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
)

data class RaceDefinition(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val selectable: Boolean,
    val legendary: Boolean,
    val icon: Material,
    val menuSlot: Int?,
    val lore: List<String>,
    val attributes: RaceAttributeConfig,
    val combat: RaceCombatConfig,
    val utility: RaceUtilityConfig,
    val skill: RaceActiveSkillConfig,
)
