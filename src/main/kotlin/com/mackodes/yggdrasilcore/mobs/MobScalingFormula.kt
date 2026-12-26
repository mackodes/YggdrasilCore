package com.mackodes.yggdrasilcore.mobs

import java.util.Random

object MobScalingFormula {
    fun rollLevel(settings: MobSettings, random: Random): Int =
        rollLevelInRange(settings.minLevel, settings.maxLevel, random)

    fun rollLevelInRange(minLevel: Int, maxLevel: Int, random: Random): Int {
        val min = minLevel.coerceIn(1, 100)
        val max = maxLevel.coerceIn(min, 100)
        if (min == max) return min
        return min + random.nextInt(max - min + 1)
    }

    fun healthMultiplier(level: Int, settings: MobSettings): Double {
        val steps = (level - 1).coerceAtLeast(0)
        return (1.0 + steps * settings.healthPerLevel).coerceAtMost(5.0)
    }

    fun damageMultiplier(level: Int, settings: MobSettings): Double {
        val steps = (level - 1).coerceAtLeast(0)
        return (1.0 + steps * settings.damagePerLevel).coerceAtMost(3.5)
    }

    fun bonusArmor(level: Int, settings: MobSettings): Double {
        val tiers = (level.coerceAtLeast(1) / 10).toDouble()
        return (tiers * settings.armorPer10Levels).coerceAtMost(12.0)
    }

    fun xpMultiplier(level: Int, settings: MobSettings): Double {
        val steps = (level - 1).coerceAtLeast(0)
        return (1.0 + steps * settings.xpBonusPerLevel).coerceAtMost(3.5)
    }

    fun isDifficultyIncrease(oldMin: Int, oldMax: Int, newMin: Int, newMax: Int): Boolean =
        newMax > oldMax || newMin > oldMin

    fun effectiveSkillDamage(
        baseDamage: Double,
        skillMultiplier: Double,
        level: Int,
        enraged: Boolean,
        settings: MobSettings,
    ): Double {
        val enrageMult = if (enraged) settings.enrageDamageMultiplier else 1.0
        val raw = baseDamage * skillMultiplier * damageMultiplier(level, settings) * enrageMult
        return if (settings.maxSkillDamage > 0.0) raw.coerceAtMost(settings.maxSkillDamage) else raw
    }

    fun effectiveCooldownMillis(
        baseSeconds: Int,
        enraged: Boolean,
        settings: MobSettings,
    ): Long {
        val enrageMult = if (enraged) settings.enrageCooldownMultiplier else 1.0
        return (baseSeconds * 1000.0 * enrageMult).toLong().coerceAtLeast(2500L)
    }
}
