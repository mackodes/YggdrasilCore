package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.model.DisplayRigSpec
import net.kyori.adventure.bossbar.BossBar
import org.bukkit.Particle
import org.bukkit.entity.EntityType

enum class BossAbilityType(val isRanged: Boolean) {
    WHETSTONE_SLAM(false),
    BOULDER_TOSS(true),
    WHETSTONE_BARRAGE(true),
    TECTONIC_FISSURE(true),
    STONEQUAKE(false),
    EARTHEN_WARD(false),
    JOTUNN_LEAP_CRUSH(true),
    GULLFAXI_CHARGE(true),
    RUMBLE_OF_JOTUNHEIM(true),

    CURSED_FLAME_BREATH(true),
    TAIL_SWEEP(false),
    DRAGONFIRE_VOLLEY(true),
    CURSED_GOLD_RAIN(true),
    GREED_BURST(true),
    VENOM_COIL(false),
    WYRM_SLITHER_LUNGE(true),
    MIASMA_LOB(true),
    CURSE_OF_ANDVARI(true),

    GLACIAL_STOMP(false),
    ICE_LANCE(true),
    HAILSTORM_BARRAGE(true),
    PERMAFROST_NOVA(true),
    BLIZZARD_VORTEX(false),
    FROST_PILLARS(true),
    RIME_STEP_BLINK(true),
    GLACIAL_CHARGE(true),
    HEART_OF_NIFLHEIM(true),

    GALE_DIVE(true),
    RAZOR_FEATHERS(true),
    GALE_TORNADO(true),
    STORM_SNIPE(true),
    TEMPEST_CYCLONE(false),
    SKYFALL(true),
    GALE_STRAFE(true),
    FEATHER_TEMPEST(true),
    WRATH_OF_CORPSE_SWALLOWER(true),
}

data class BossScalingSettings(
    val enabled: Boolean = true,
    val dynamicLiveRescaling: Boolean = true,
    val rescaleIntervalTicks: Int = 100,
    val scanRadius: Double = 64.0,
    val healthPerExtraPlayer: Double = 0.90,
    val maxHealthMultiplier: Double = 35.0,
    val minIncomingDamageScale: Double = 0.015,
    val damagePerExtraPlayer: Double = 0.008,
    val maxDamageMultiplier: Double = 1.20,
    val dynamicContributionScaling: Boolean = true,
    val minFlatContributionDamage: Double = 30.0,
) {
    fun healthMultiplier(playerCount: Int): Double {
        if (!enabled) return 1.0
        val extras = (playerCount - 1).coerceAtLeast(0)
        return (1.0 + extras * healthPerExtraPlayer).coerceAtMost(maxHealthMultiplier)
    }

    fun damageMultiplier(playerCount: Int): Double {
        if (!enabled) return 1.0
        val extras = (playerCount - 1).coerceAtLeast(0)
        return (1.0 + extras * damagePerExtraPlayer).coerceAtMost(maxDamageMultiplier)
    }
}

data class BossSettings(
    val maxActiveBosses: Int = 3,
    val rigSyncIntervalTicks: Long = 2L,
    val despawnTimeoutSeconds: Long = 0L,
    val bossBarRange: Double = 72.0,
    val aggroRange: Double = 44.0,
    val minContributionPercent: Double = 0.05,
    val announceSpawn: Boolean = true,
    val announceDefeat: Boolean = true,
    val announcePhaseTwo: Boolean = true,
    val hideDisplayRigFromBedrock: Boolean = true,
    val ambientAuraParticles: Boolean = true,
    val scaling: BossScalingSettings = BossScalingSettings(),
)

data class BossRewardDrop(
    val item: String,
    val min: Int = 1,
    val max: Int = 1,
    val chance: Double = 1.0,
)

data class BossDefinition(
    val id: String,
    val enabled: Boolean,
    val displayName: String,
    val subtitle: String,
    val carrier: EntityType,
    val invisibleCarrier: Boolean,
    val scale: Double,
    val maxHealth: Double,
    val attackDamage: Double,
    val armor: Double,
    val armorToughness: Double,
    val movementSpeed: Double,
    val knockbackResistance: Double,
    val bossBarColor: BossBar.Color,
    val phaseTwoColor: BossBar.Color,
    val phaseTwoThreshold: Double,
    val phaseThreeColor: BossBar.Color = BossBar.Color.RED,
    val phaseThreeThreshold: Double = 0.20,
    val abilityCooldownTicks: Long,
    val phaseTwoCooldownTicks: Long,
    val phaseThreeCooldownTicks: Long = 36L,
    val phaseThreeUltimate: BossAbilityType? = null,
    val abilityDamageMultiplier: Double = 1.0,
    val debuffDurationMultiplier: Double = 1.0,
    val debuffMaxAmplifier: Int = 0,
    val freezeTicksMultiplier: Double = 1.0,
    val wardHealPercent: Double = 0.015,
    val wardResistanceTicks: Int = 60,
    val wardResistanceAmplifier: Int = 0,
    val ambientParticle: Particle,
    val phaseOneAbilities: List<BossAbilityType>,
    val phaseTwoAbilities: List<BossAbilityType>,
    val rig: DisplayRigSpec,
    val topRewards: List<BossRewardDrop>,
    val participantRewards: List<BossRewardDrop>,
) {
    val plainName: String
        get() = displayName.replace(Regex("<[^>]+>"), "").ifBlank { id }
}
