package com.mackodes.yggdrasilcore.bosses

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BossRaidScalerTest {
    private val defaults = BossScalingSettings()

    @Test
    fun `scales effective hp cleanly for large 30 plus player raids without 0_15 floor`() {
        val hpMult30 = defaults.healthMultiplier(30)
        assertTrue(hpMult30 > 25.0, "Expected 30-player HP multiplier > 25x, got $hpMult30")

        val scale = BossRaidScaler.effectiveIncomingDamageScale(
            desiredMaxHealth = 1200.0 * hpMult30,
            actualMaxHealth = 2048.0,
            minScale = defaults.minIncomingDamageScale,
        )
        assertTrue(scale < 0.10, "Expected incoming damage scale < 0.10 for 30 players, got $scale")
        assertTrue(scale >= defaults.minIncomingDamageScale)
    }

    @Test
    fun `scales multi-target counts dynamically with raid size`() {
        assertEquals(3, BossRaidScaler.scaledTargetCount(3, 1, 10))
        assertEquals(5, BossRaidScaler.scaledTargetCount(3, 8, 10))
        assertEquals(10, BossRaidScaler.scaledTargetCount(3, 32, 10))
    }

    @Test
    fun `lowers minimum reward share for large raids while preserving leecher threshold`() {
        assertEquals(0.05, BossRaidScaler.effectiveMinShare(0.05, 1, dynamicEnabled = true), 1e-6)
        assertEquals(0.05, BossRaidScaler.effectiveMinShare(0.05, 4, dynamicEnabled = true), 1e-6)
        val share30 = BossRaidScaler.effectiveMinShare(0.05, 30, dynamicEnabled = true)
        assertEquals(0.015, share30, 1e-6)
        assertEquals(0.05, BossRaidScaler.effectiveMinShare(0.05, 30, dynamicEnabled = false), 1e-6)
    }

    @Test
    fun `applies ranged ward only beyond configured distance`() {
        assertEquals(1.0, BossRaidScaler.rangedWardMultiplier(20.0, defaults), 1e-6)
        assertEquals(1.0, BossRaidScaler.rangedWardMultiplier(28.0, defaults), 1e-6)
        assertEquals(0.50, BossRaidScaler.rangedWardMultiplier(35.0, defaults), 1e-6)
        assertEquals(1.0, BossRaidScaler.rangedWardMultiplier(35.0, defaults.copy(enabled = false)), 1e-6)
    }
}
