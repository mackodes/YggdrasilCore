package com.mackodes.yggdrasilcore.artifacts

import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import org.bukkit.Material

enum class ArtifactType {
    MJOLNIR,
    GUNGNIR,
    TYRFING,
    GRAM,
    HOFUND,
    SKOFNUNG,
    IVALDIS_REPEATER,
    LAEVATEINN,
    SVALINN,
}

data class ArtifactStatsConfig(
    val smashMinFall: Double = 4.0,
    val smashLightningDamage: Double = 6.0,
    val throwCooldownSeconds: Long = 3L,
    val throwDamage: Double = 9.0,
    val throwLightningDamage: Double = 5.0,
    val throwRange: Double = 20.0,
    val lanceDamage: Double = 13.0,
    val lanceRange: Double = 32.0,
    val distanceDamagePerBlock: Double = 0.0,
    val maxDistanceDamageBonus: Double = 0.0,
    val bonusMeleeDamage: Double = 0.0,
    val curseDurationSeconds: Long = 20L,
    val curseBloodPrice: Double = 4.0,
    val bossDamageMultiplier: Double = 0.0,
    val cleaveRange: Double = 4.5,
    val cleaveDamage: Double = 9.0,
    val shieldDisableTicks: Int = 100,
    val flashRadius: Double = 6.0,
    val blindTicks: Int = 50,
    val speedTicks: Int = 80,
    val lowHpThreshold: Double = 0.50,
    val lowHpCritBonus: Double = 0.25,
    val summonCount: Int = 2,
    val summonDurationTicks: Int = 240,
    val summonAttackDamage: Double = 5.5,
    val summonMaxHealth: Double = 16.0,
    val quickChargeLevel: Int = 2,
    val armorPierceFraction: Double = 0.30,
    val spreadDegrees: Double = 4.0,
    val sideBoltDamageMultiplier: Double = 0.60,
    val meleeIgniteTicks: Int = 60,
    val boltDamage: Double = 9.0,
    val boltRange: Double = 26.0,
    val undeadFrostBonus: Double = 0.35,
    val parryWindowMs: Long = 500L,
    val waveRadius: Double = 4.0,
    val waveIgniteTicks: Int = 40,
)

data class ArtifactDefinition(
    val id: String,
    val type: ArtifactType,
    val displayName: String,
    val subtitle: String,
    val material: Material,
    val visual: ItemVisualSpec,
    val unbreakable: Boolean,
    val cooldownSeconds: Long,
    val lore: List<String>,
    val stats: ArtifactStatsConfig,
)
