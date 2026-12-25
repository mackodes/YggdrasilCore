package com.mackodes.yggdrasilcore.bosses

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

class BossLogicTest {
    @Test
    fun `contribution tracker ranks champion, filters leechers below 5 percent, and breaks ties by slayer`() {
        val tracker = BossContributionTracker()
        val alice = UUID.randomUUID()
        val bob = UUID.randomUUID()
        val charlie = UUID.randomUUID()
        val leecher = UUID.randomUUID()

        tracker.record(alice, "Alice", 200.0)
        tracker.record(bob, "Bob", 200.0)
        tracker.record(charlie, "Charlie", 90.0)
        tracker.record(leecher, "Leecher", 10.0)

        val summary = tracker.resolve(minShare = 0.05, slayerId = bob, slayerName = "Bob", minDamage = 30.0)
        assertEquals(500.0, summary.totalDamage, 1e-6)
        val champion = requireNotNull(summary.champion)
        assertEquals(bob, champion.playerId)
        assertEquals(40, champion.sharePercent)

        assertEquals(listOf(alice, charlie), summary.participants.map { it.playerId })
        assertEquals(listOf(40, 18), summary.participants.map { it.sharePercent })
        assertEquals(4, tracker.contributorCount())
    }

    @Test
    fun `empty contribution falls back to slayer or empty summary`() {
        val tracker = BossContributionTracker()
        val empty = tracker.resolve(minShare = 0.05)
        assertNull(empty.champion)
        assertEquals(0, empty.participants.size)

        val slayerId = UUID.randomUUID()
        val solo = tracker.resolve(minShare = 0.05, slayerId = slayerId, slayerName = "Thor")
        val soloChampion = requireNotNull(solo.champion)
        assertEquals(slayerId, soloChampion.playerId)
        assertEquals(100, soloChampion.sharePercent)
    }

    @Test
    fun `raid scaling multiplies health and damage with upper caps`() {
        val scaling = BossScalingSettings(
            enabled = true,
            healthPerExtraPlayer = 0.35,
            maxHealthMultiplier = 4.5,
            damagePerExtraPlayer = 0.04,
            maxDamageMultiplier = 1.6,
        )

        assertEquals(1.0, scaling.healthMultiplier(1), 1e-6)
        assertEquals(1.0, scaling.damageMultiplier(1), 1e-6)
        assertEquals(2.4, scaling.healthMultiplier(5), 1e-6)
        assertEquals(1.16, scaling.damageMultiplier(5), 1e-6)
        assertEquals(4.5, scaling.healthMultiplier(25), 1e-6)
        assertEquals(1.6, scaling.damageMultiplier(25), 1e-6)

        val disabled = scaling.copy(enabled = false)
        assertEquals(1.0, disabled.healthMultiplier(20), 1e-6)
        assertEquals(1.0, disabled.damageMultiplier(20), 1e-6)
    }
}
