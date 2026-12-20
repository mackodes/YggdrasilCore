package com.mackodes.yggdrasilcore.mobs

import java.util.Random

object MobScalingFormula {
    fun rollLevel(settings: MobSettings, random: Random): Int {
        val min = settings.minLevel.coerceIn(1, 100)
        val max = settings.maxLevel.coerceIn(min, 100)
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
}
