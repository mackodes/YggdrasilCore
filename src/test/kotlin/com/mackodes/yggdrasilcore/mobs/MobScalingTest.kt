package com.mackodes.yggdrasilcore.mobs

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Random

class MobScalingTest {
    @Test
    fun `rolls within active range and computes stat scaling and difficulty increase flags`() {
        val settings = MobSettings(
            minLevel = 10,
            maxLevel = 25,
            healthPerLevel = 0.025,
            damagePerLevel = 0.018,
            armorPer10Levels = 0.8,
            xpBonusPerLevel = 0.02,
            maxSkillDamage = 32.0,
        )
        val rng = Random(42L)
        repeat(200) {
            val rolled = MobScalingFormula.rollLevel(settings, rng)
            assertTrue(rolled in 10..25, "Rolled level $rolled outside [10, 25]")
        }

        assertEquals(1.0, MobScalingFormula.healthMultiplier(1, settings), 1e-6)
        assertEquals(1.0, MobScalingFormula.damageMultiplier(1, settings), 1e-6)
        assertEquals(0.0, MobScalingFormula.bonusArmor(1, settings), 1e-6)

        assertEquals(1.60, MobScalingFormula.healthMultiplier(25, settings), 1e-6)
        assertEquals(1.432, MobScalingFormula.damageMultiplier(25, settings), 1e-6)
        assertEquals(1.6, MobScalingFormula.bonusArmor(25, settings), 1e-6)
        assertEquals(1.48, MobScalingFormula.xpMultiplier(25, settings), 1e-6)

        assertTrue(MobScalingFormula.isDifficultyIncrease(1, 10, 1, 20))
        assertTrue(MobScalingFormula.isDifficultyIncrease(1, 10, 5, 10))
        assertFalse(MobScalingFormula.isDifficultyIncrease(10, 25, 5, 20))
        assertFalse(MobScalingFormula.isDifficultyIncrease(10, 25, 10, 25))

        val baseDmg = MobScalingFormula.effectiveSkillDamage(10.0, 1.15, 25, enraged = false, settings = settings)
        val enragedDmg = MobScalingFormula.effectiveSkillDamage(10.0, 1.15, 25, enraged = true, settings = settings)
        assertEquals(10.0 * 1.15 * 1.432, baseDmg, 1e-6)
        assertEquals(baseDmg * settings.enrageDamageMultiplier, enragedDmg, 1e-6)

        assertEquals(10000L, MobScalingFormula.effectiveCooldownMillis(10, enraged = false, settings = settings))
        assertEquals(8500L, MobScalingFormula.effectiveCooldownMillis(10, enraged = true, settings = settings))
        assertEquals(2550L, MobScalingFormula.effectiveCooldownMillis(3, enraged = true, settings = settings))
        assertEquals(2500L, MobScalingFormula.effectiveCooldownMillis(2, enraged = true, settings = settings))

        val cappedSettings = settings.copy(maxSkillDamage = 25.0)
        assertEquals(
            25.0,
            MobScalingFormula.effectiveSkillDamage(20.0, 1.5, 100, enraged = true, settings = cappedSettings),
            1e-6,
        )
    }
}
