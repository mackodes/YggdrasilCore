package com.mackodes.yggdrasilcore.artifacts

import org.bukkit.Material
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

class ArtifactCooldownManager {
    private val expiries = ConcurrentHashMap<String, Long>()

    fun remainingMillis(playerId: UUID, abilityKey: String, nowMs: Long = System.currentTimeMillis()): Long {
        val key = compositeKey(playerId, abilityKey)
        val expiresAt = expiries[key] ?: return 0L
        val remaining = expiresAt - nowMs
        if (remaining <= 0L) {
            expiries.remove(key, expiresAt)
            return 0L
        }
        return remaining
    }

    fun remainingSeconds(playerId: UUID, abilityKey: String, nowMs: Long = System.currentTimeMillis()): Long {
        val ms = remainingMillis(playerId, abilityKey, nowMs)
        return if (ms <= 0L) 0L else ceil(ms / 1000.0).toLong().coerceAtLeast(1L)
    }

    fun isOnCooldown(playerId: UUID, abilityKey: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        remainingMillis(playerId, abilityKey, nowMs) > 0L

    fun setCooldown(
        playerId: UUID,
        abilityKey: String,
        durationSeconds: Long,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (durationSeconds <= 0L) return
        expiries[compositeKey(playerId, abilityKey)] = nowMs + (durationSeconds * 1000L)
    }

    fun applyWithVisual(
        player: Player,
        abilityKey: String,
        durationSeconds: Long,
        material: Material,
    ) {
        if (durationSeconds <= 0L) return
        setCooldown(player.uniqueId, abilityKey, durationSeconds)
        player.setCooldown(material, (durationSeconds * 20L).toInt())
    }

    fun clear(playerId: UUID) {
        val prefix = "$playerId:"
        expiries.keys.removeIf { it.startsWith(prefix) }
    }

    fun clearAll() {
        expiries.clear()
    }

    private fun compositeKey(playerId: UUID, abilityKey: String): String = "$playerId:$abilityKey"
}
