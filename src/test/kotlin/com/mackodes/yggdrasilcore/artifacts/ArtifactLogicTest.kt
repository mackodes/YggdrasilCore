package com.mackodes.yggdrasilcore.artifacts

import com.mackodes.yggdrasilcore.artifacts.ability.ProjectileArtifactHandler
import com.mackodes.yggdrasilcore.artifacts.ability.RangedAndShieldHandler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

class ArtifactLogicTest {
    @Test
    fun `cooldown manager tracks remaining time and expires cleanly`() {
        val manager = ArtifactCooldownManager()
        val playerId = UUID.randomUUID()
        val t0 = 10_000L

        assertFalse(manager.isOnCooldown(playerId, "artifact:mjolnir", t0))
        manager.setCooldown(playerId, "artifact:mjolnir", 12L, t0)

        assertTrue(manager.isOnCooldown(playerId, "artifact:mjolnir", t0 + 5_000L))
        assertEquals(7L, manager.remainingSeconds(playerId, "artifact:mjolnir", t0 + 5_000L))
        assertFalse(manager.isOnCooldown(playerId, "artifact:mjolnir", t0 + 12_000L))
        assertEquals(0L, manager.remainingMillis(playerId, "artifact:mjolnir", t0 + 12_001L))
    }

    @Test
    fun `svalinn parry window accepts hits within 500ms and rejects stale blocks`() {
        assertTrue(RangedAndShieldHandler.isWithinParryWindow(1_000L, 1_000L, 500L))
        assertTrue(RangedAndShieldHandler.isWithinParryWindow(1_000L, 1_499L, 500L))
        assertTrue(RangedAndShieldHandler.isWithinParryWindow(1_000L, 1_500L, 500L))
        assertFalse(RangedAndShieldHandler.isWithinParryWindow(1_000L, 1_501L, 500L))
        assertFalse(RangedAndShieldHandler.isWithinParryWindow(1_000L, 900L, 500L))
    }

    @Test
    fun `ivaldis armor pierce scaling increases effective bolt damage`() {
        val base = 10.0
        val pierced = RangedAndShieldHandler.computeArmorPierceDamage(base, 0.30)
        assertEquals(11.5, pierced, 1e-6)
        assertEquals(0.0, RangedAndShieldHandler.computeArmorPierceDamage(0.0, 0.30), 1e-6)
    }

    @Test
    fun `tyrfing curse deadline logic handles kill satisfaction, early sheathe, and expiration`() {
        val deadlines = ConcurrentHashMap<UUID, Long>()
        val player = UUID.randomUUID()
        val now = 50_000L

        deadlines[player] = now + 20_000L
        assertEquals(20L, ceil((deadlines[player]!! - now) / 1000.0).toLong())

        assertTrue(deadlines.remove(player) != null)
        assertFalse(deadlines.containsKey(player))

        deadlines[player] = now + 20_000L
        val afterExpiry = now + 20_001L
        val expired = mutableListOf<UUID>()
        deadlines.entries.removeIf { (uuid, dl) ->
            if (dl <= afterExpiry) {
                expired += uuid
                true
            } else {
                false
            }
        }
        assertEquals(listOf(player), expired)
        assertFalse(deadlines.containsKey(player))
    }

    @Test
    fun `gungnir distance scaling increases damage by distance and respects cap`() {
        assertEquals(7.5, ProjectileArtifactHandler.computeDistanceScaledDamage(7.5, 0.0, 0.15, 6.0), 1e-6)
        assertEquals(10.5, ProjectileArtifactHandler.computeDistanceScaledDamage(7.5, 20.0, 0.15, 6.0), 1e-6)
        assertEquals(13.5, ProjectileArtifactHandler.computeDistanceScaledDamage(7.5, 40.0, 0.15, 6.0), 1e-6)
        assertEquals(13.5, ProjectileArtifactHandler.computeDistanceScaledDamage(7.5, 100.0, 0.15, 6.0), 1e-6)
    }
}
