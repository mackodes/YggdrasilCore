package com.mackodes.yggdrasilcore.bosses

object BossRaidScaler {
    fun effectiveIncomingDamageScale(
        desiredMaxHealth: Double,
        actualMaxHealth: Double,
        minScale: Double,
    ): Double {
        if (desiredMaxHealth <= actualMaxHealth || actualMaxHealth <= 0.0) return 1.0
        val clampedMin = minScale.coerceIn(0.005, 1.0)
        return (actualMaxHealth / desiredMaxHealth).coerceIn(clampedMin, 1.0)
    }

    fun scaledTargetCount(baseCount: Int, activeRaiders: Int, maxCount: Int): Int {
        val safeBase = baseCount.coerceAtLeast(1)
        val safeMax = maxCount.coerceAtLeast(safeBase)
        return (safeBase + activeRaiders.coerceAtLeast(0) / 4).coerceIn(safeBase, safeMax)
    }

    fun effectiveMinShare(
        configuredMinShare: Double,
        activeContributors: Int,
        dynamicEnabled: Boolean,
    ): Double {
        val clampedConfig = configuredMinShare.coerceIn(0.0, 1.0)
        if (!dynamicEnabled || activeContributors <= 1) return clampedConfig
        return minOf(clampedConfig, (0.45 / activeContributors).coerceAtLeast(0.008))
    }

    fun rangedWardMultiplier(distanceBlocks: Double, scaling: BossScalingSettings): Double {
        if (!scaling.enabled || distanceBlocks <= scaling.rangedWardDistanceBlocks) return 1.0
        return scaling.rangedWardDamageMultiplier.coerceIn(0.10, 1.0)
    }
}
