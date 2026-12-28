package com.mackodes.yggdrasilcore.mobs

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MobAntiCheeseTest {
    private val defaults = AntiCheeseSettings()

    @Test
    fun `ranged ward applies zero reduction inside range and interpolates falloff beyond it`() {
        assertEquals(1.0, MobAntiCheese.rangedDamageMultiplier(8.0, defaults), 1e-6)
        assertEquals(1.0, MobAntiCheese.rangedDamageMultiplier(16.0, defaults), 1e-6)
        assertEquals(0.525, MobAntiCheese.rangedDamageMultiplier(22.0, defaults), 1e-6)
        assertEquals(0.40, MobAntiCheese.rangedDamageMultiplier(28.0, defaults), 1e-6)
        assertEquals(0.40, MobAntiCheese.rangedDamageMultiplier(45.0, defaults), 1e-6)
        assertEquals(1.0, MobAntiCheese.rangedDamageMultiplier(45.0, defaults.copy(enabled = false)), 1e-6)
    }

    @Test
    fun `detects close vertical pillaring while ignoring normal elevation or distant cliffs`() {
        assertTrue(MobAntiCheese.isPillaring(mobY = 64.0, targetY = 68.0, horizontalDistSq = 4.0, settings = defaults))
        assertFalse(MobAntiCheese.isPillaring(mobY = 64.0, targetY = 66.0, horizontalDistSq = 4.0, settings = defaults))
        assertFalse(MobAntiCheese.isPillaring(mobY = 64.0, targetY = 72.0, horizontalDistSq = 100.0, settings = defaults))
        assertFalse(
            MobAntiCheese.isPillaring(
                mobY = 64.0, targetY = 70.0, horizontalDistSq = 4.0, settings = defaults.copy(enabled = false),
            ),
        )
    }
}
