package com.mackodes.yggdrasilcore.core.database

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class PlayerProfile(
    val uuid: UUID,
    @Volatile var raceId: String? = null,
    @Volatile var lastRaceChangeEpochMs: Long = 0L,
    @Volatile var raceSuppressed: Boolean = false,
    val vaultPity: MutableMap<String, Int> = ConcurrentHashMap(),
    val cooldowns: MutableMap<String, Long> = ConcurrentHashMap(),
) {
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
