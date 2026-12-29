package com.mackodes.yggdrasilcore.races

enum class AttackWeaponKind {
    MELEE_OTHER,
    AXE_OR_MACE,
    SPEAR_OR_TRIDENT_MELEE,
    PROJECTILE_GENERIC,
    PROJECTILE_SPEAR_OR_TRIDENT,
}

enum class EnvironmentalDamageKind {
    FALL,
    FIRE_OR_LAVA,
    LIGHTNING,
    FREEZE_WITHER_POISON,
    OTHER,
}

object RaceDamageCalculator {
    fun scaleOutgoingDamage(
        baseDamage: Double,
        combat: RaceCombatConfig,
        weaponKind: AttackWeaponKind,
        inWaterOrRain: Boolean = false,
    ): Double {
        if (baseDamage <= 0.0) return 0.0
        var bonus = when (weaponKind) {
            AttackWeaponKind.MELEE_OTHER -> combat.meleeDamageMultiplier
            AttackWeaponKind.AXE_OR_MACE -> combat.meleeDamageMultiplier + combat.axeMaceDamageMultiplier
            AttackWeaponKind.SPEAR_OR_TRIDENT_MELEE ->
                combat.meleeDamageMultiplier + combat.spearTridentDamageMultiplier
            AttackWeaponKind.PROJECTILE_GENERIC -> combat.projectileDamageMultiplier
            AttackWeaponKind.PROJECTILE_SPEAR_OR_TRIDENT ->
                combat.projectileDamageMultiplier + combat.spearTridentDamageMultiplier
        }
        if (inWaterOrRain && combat.wetDamageMultiplier != 0.0 &&
            (weaponKind == AttackWeaponKind.MELEE_OTHER || weaponKind == AttackWeaponKind.SPEAR_OR_TRIDENT_MELEE || weaponKind == AttackWeaponKind.PROJECTILE_SPEAR_OR_TRIDENT)
        ) {
            bonus += combat.wetDamageMultiplier
        }
        return (baseDamage * (1.0 + bonus)).coerceAtLeast(0.0)
    }

    fun scaleIncomingDamage(
        baseDamage: Double,
        combat: RaceCombatConfig,
        kind: EnvironmentalDamageKind,
        inForestBiome: Boolean = false,
        stormWardActive: Boolean = false,
    ): Double {
        if (baseDamage <= 0.0) return 0.0
        val afterKind = when (kind) {
            EnvironmentalDamageKind.FALL -> {
                val multiplier = if (inForestBiome && combat.forestFallDamageMultiplier != null) {
                    minOf(combat.fallDamageMultiplier, combat.forestFallDamageMultiplier)
                } else {
                    combat.fallDamageMultiplier
                }
                (baseDamage * multiplier).coerceAtLeast(0.0)
            }
            EnvironmentalDamageKind.FIRE_OR_LAVA ->
                if (combat.immuneFire) 0.0 else (baseDamage * combat.fireDamageMultiplier).coerceAtLeast(0.0)
            EnvironmentalDamageKind.LIGHTNING -> {
                val wardFactor = if (stormWardActive) 0.25 else 1.0
                (baseDamage * combat.lightningDamageMultiplier * wardFactor).coerceAtLeast(0.0)
            }
            EnvironmentalDamageKind.FREEZE_WITHER_POISON ->
                if (combat.immuneFreezeWitherPoison) 0.0 else baseDamage
            EnvironmentalDamageKind.OTHER -> baseDamage
        }
        if (afterKind <= 0.0) return 0.0
        val dr = combat.allDamageReduction.coerceIn(0.0, 0.85)
        return (afterKind * (1.0 - dr)).coerceAtLeast(0.0)
    }

    /** Leaves infinite (-1) and instant/short effects (<= 20 ticks) untouched. */
    fun scalePotionDuration(baseDurationTicks: Int, bonusFraction: Double): Int {
        if (baseDurationTicks <= 20 || bonusFraction <= 0.0) return baseDurationTicks
        return kotlin.math.round(baseDurationTicks * (1.0 + bonusFraction)).toInt().coerceAtLeast(baseDurationTicks)
    }
}
