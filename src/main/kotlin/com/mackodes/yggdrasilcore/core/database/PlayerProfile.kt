package com.mackodes.yggdrasilcore.core.database

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class PlayerProfile(
    val uuid: UUID,
    @Volatile var raceId: String? = null,
    @Volatile var lastRaceChangeEpochMs: Long = 0L,
    @Volatile var raceSuppressed: Boolean = false,
    val raceTiers: MutableMap<String, Int> = ConcurrentHashMap(),
    val vaultPity: MutableMap<String, Int> = ConcurrentHashMap(),
    val cooldowns: MutableMap<String, Long> = ConcurrentHashMap(),
) {
    fun getRaceTier(raceId: String): Int =
        (raceTiers[raceId.lowercase()] ?: 1).coerceIn(1, 4)

    fun setRaceTier(raceId: String, tier: Int) {
        val clamped = tier.coerceIn(1, 4)
        val key = raceId.lowercase()
        if (clamped <= 1) {
            raceTiers.remove(key)
        } else {
            raceTiers[key] = clamped
        }
    }

    fun clearAllRaceTiers() {
        raceTiers.clear()
    }
    fun getPity(vaultId: String): Int = vaultPity[vaultId] ?: 0

    fun setPity(vaultId: String, value: Int) {
        vaultPity[vaultId] = value.coerceAtLeast(0)
    }

    fun incrementPity(vaultId: String): Int {
        val next = getPity(vaultId) + 1
        vaultPity[vaultId] = next
        return next
    }

    fun resetPity(vaultId: String) {
        vaultPity[vaultId] = 0
    }

    fun getCooldownExpiry(key: String): Long = cooldowns[key] ?: 0L

    fun setCooldownExpiry(key: String, expiresAtMs: Long) {
        if (expiresAtMs <= System.currentTimeMillis()) {
            cooldowns.remove(key)
        } else {
            cooldowns[key] = expiresAtMs
        }
    }

    fun pruneExpiredCooldowns(nowMs: Long = System.currentTimeMillis()) {
        cooldowns.entries.removeIf { it.value <= nowMs }
    }
}
