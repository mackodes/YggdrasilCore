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

    CURSED_FLAME_BREATH(true),
    TAIL_SWEEP(false),
    DRAGONFIRE_VOLLEY(true),
    CURSED_GOLD_RAIN(true),
    GREED_BURST(true),
    VENOM_COIL(false),

    GLACIAL_STOMP(false),
    ICE_LANCE(true),
    HAILSTORM_BARRAGE(true),
    PERMAFROST_NOVA(true),
    BLIZZARD_VORTEX(false),
    FROST_PILLARS(true),

    GALE_DIVE(true),
    RAZOR_FEATHERS(true),
    GALE_TORNADO(true),
    STORM_SNIPE(true),
    TEMPEST_CYCLONE(false),
    SKYFALL(true),
}

data class BossScalingSettings(
    val enabled: Boolean = true,
    val scanRadius: Double = 48.0,
    val healthPerExtraPlayer: Double = 0.35,
    val maxHealthMultiplier: Double = 4.5,
    val damagePerExtraPlayer: Double = 0.04,
    val maxDamageMultiplier: Double = 1.6,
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
    val despawnTimeoutSeconds: Long = 900L,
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
    val abilityCooldownTicks: Long,
    val phaseTwoCooldownTicks: Long,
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
