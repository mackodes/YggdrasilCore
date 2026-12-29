package com.mackodes.yggdrasilcore.mobs

import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.World
import java.util.UUID

data class MinibossSpawnLimits(
    val maxUnlockLevel: Int,
    val maxMobLevel: Int,
)

object MobProgressionGate {
    private const val UNCAPPED_TIER = 3

    fun isInOverworldSpawnSafeZone(
        environment: World.Environment,
        x: Double,
        z: Double,
        spawnX: Double,
        spawnZ: Double,
        settings: ProgressionSettings,
    ): Boolean {
        if (environment != World.Environment.NORMAL) return false
        val radius = settings.spawnSafeRadiusBlocks
        if (radius <= 0.0) return false
        val dx = x - spawnX
        val dz = z - spawnZ
        return (dx * dx + dz * dz) < (radius * radius)
    }

    fun clampHostileLevel(
        rolledLevel: Int,
        inSafeZone: Boolean,
        settings: ProgressionSettings,
    ): Int {
        if (!inSafeZone || settings.spawnSafeMaxHostileLevel <= 0) return rolledLevel
        return rolledLevel.coerceAtMost(settings.spawnSafeMaxHostileLevel)
    }

    /** Computes an effective level roll range under a cap so mobs spread across a range instead of pinning to one level. */
    fun resolveCappedRange(
        serverMinLevel: Int,
        serverMaxLevel: Int,
        cap: Int,
    ): Pair<Int, Int> {
        val min = serverMinLevel.coerceIn(1, 100)
        val max = serverMaxLevel.coerceIn(min, 100)
        if (cap <= 0 || cap >= max) return min to max
        val effectiveCap = cap.coerceIn(1, 100)
        val cappedMin = if (min <= effectiveCap) {
            min
        } else {
            (effectiveCap - (max - min)).coerceAtLeast(1)
        }
        return cappedMin to effectiveCap
    }

    fun resolveMinibossLimits(
        environment: World.Environment,
        highestNearbyTier: Int?,
        serverMaxLevel: Int,
        settings: ProgressionSettings,
    ): MinibossSpawnLimits {
        val uncapped = MinibossSpawnLimits(
            maxUnlockLevel = serverMaxLevel,
            maxMobLevel = serverMaxLevel,
        )
        if (!settings.tierAwareSpawning) return uncapped
        if (!settings.applyInNetherAndEnd && environment != World.Environment.NORMAL) return uncapped
        if (highestNearbyTier == null || highestNearbyTier >= UNCAPPED_TIER) return uncapped

        return if (highestNearbyTier <= 1) {
            MinibossSpawnLimits(
                maxUnlockLevel = minOf(serverMaxLevel, settings.tier1MaxUnlockLevel),
                maxMobLevel = minOf(serverMaxLevel, settings.tier1MaxMobLevel),
            )
        } else {
            MinibossSpawnLimits(
                maxUnlockLevel = minOf(serverMaxLevel, settings.tier2MaxUnlockLevel),
                maxMobLevel = minOf(serverMaxLevel, settings.tier2MaxMobLevel),
            )
        }
    }

    fun highestNearbyPlayerTier(
        location: Location,
        settings: ProgressionSettings,
        tierLookup: (UUID) -> Int,
    ): Int? {
        val world = location.world ?: return null
        val scanRadiusSq = settings.tierScanRadiusBlocks * settings.tierScanRadiusBlocks
        var highest: Int? = null
        for (player in world.players) {
            if (!player.isValid || player.isDead) continue
            if (player.gameMode == GameMode.CREATIVE || player.gameMode == GameMode.SPECTATOR) continue
            if (player.location.distanceSquared(location) > scanRadiusSq) continue
            val tier = tierLookup(player.uniqueId)
            if (highest == null || tier > highest) {
                highest = tier
                if (highest >= UNCAPPED_TIER) return highest
            }
        }
        return highest
    }
}
