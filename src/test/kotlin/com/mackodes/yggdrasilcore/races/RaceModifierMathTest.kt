package com.mackodes.yggdrasilcore.races

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RaceModifierMathTest {
    @Test
    fun `scales outgoing weapon damage accurately across melee, axe, spear, and projectile kinds`() {
        val valkyrie = RaceCombatConfig(
            projectileDamageMultiplier = 0.10,
            spearTridentDamageMultiplier = 0.10,
        )
        assertEquals(10.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, valkyrie, AttackWeaponKind.MELEE_OTHER), 1e-6)
        assertEquals(11.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, valkyrie, AttackWeaponKind.SPEAR_OR_TRIDENT_MELEE), 1e-6)
        assertEquals(11.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, valkyrie, AttackWeaponKind.PROJECTILE_GENERIC), 1e-6)
        assertEquals(12.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, valkyrie, AttackWeaponKind.PROJECTILE_SPEAR_OR_TRIDENT), 1e-6)

        val einjar = RaceCombatConfig(
            meleeDamageMultiplier = 0.10,
            axeMaceDamageMultiplier = 0.10,
        )
        assertEquals(11.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, einjar, AttackWeaponKind.MELEE_OTHER), 1e-6)
        assertEquals(12.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, einjar, AttackWeaponKind.AXE_OR_MACE), 1e-6)

        val seer = RaceCombatConfig(meleeDamageMultiplier = -0.05)
        assertEquals(9.5, RaceDamageCalculator.scaleOutgoingDamage(10.0, seer, AttackWeaponKind.MELEE_OTHER), 1e-6)

        val fjordMaster = RaceCombatConfig(wetDamageMultiplier = 0.10)
        assertEquals(10.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, fjordMaster, AttackWeaponKind.MELEE_OTHER, inWaterOrRain = false), 1e-6)
        assertEquals(11.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, fjordMaster, AttackWeaponKind.MELEE_OTHER, inWaterOrRain = true), 1e-6)
        assertEquals(11.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, fjordMaster, AttackWeaponKind.SPEAR_OR_TRIDENT_MELEE, inWaterOrRain = true), 1e-6)
        assertEquals(10.0, RaceDamageCalculator.scaleOutgoingDamage(10.0, fjordMaster, AttackWeaponKind.PROJECTILE_GENERIC, inWaterOrRain = true), 1e-6)
    }

    @Test
    fun `scales environmental damage for fall, forest biome, fire, storm ward, and helheim immunity`() {
        val verdant = RaceCombatConfig(
            fallDamageMultiplier = 1.0,
            forestFallDamageMultiplier = 0.75,
            fireDamageMultiplier = 1.10,
        )
        assertEquals(10.0, RaceDamageCalculator.scaleIncomingDamage(10.0, verdant, EnvironmentalDamageKind.FALL, inForestBiome = false), 1e-6)
        assertEquals(7.5, RaceDamageCalculator.scaleIncomingDamage(10.0, verdant, EnvironmentalDamageKind.FALL, inForestBiome = true), 1e-6)
        assertEquals(11.0, RaceDamageCalculator.scaleIncomingDamage(10.0, verdant, EnvironmentalDamageKind.FIRE_OR_LAVA), 1e-6)

        val allfather = RaceCombatConfig(lightningDamageMultiplier = 0.70)
        assertEquals(7.0, RaceDamageCalculator.scaleIncomingDamage(10.0, allfather, EnvironmentalDamageKind.LIGHTNING, stormWardActive = false), 1e-6)
        assertEquals(1.75, RaceDamageCalculator.scaleIncomingDamage(10.0, allfather, EnvironmentalDamageKind.LIGHTNING, stormWardActive = true), 1e-6)

        val helheim = RaceCombatConfig(
            immuneFreezeWitherPoison = true,
            immuneFire = true,
            allDamageReduction = 0.15,
        )
        assertEquals(0.0, RaceDamageCalculator.scaleIncomingDamage(6.0, helheim, EnvironmentalDamageKind.FREEZE_WITHER_POISON), 1e-6)
        assertEquals(0.0, RaceDamageCalculator.scaleIncomingDamage(6.0, helheim, EnvironmentalDamageKind.FIRE_OR_LAVA), 1e-6)
        assertEquals(8.5, RaceDamageCalculator.scaleIncomingDamage(10.0, helheim, EnvironmentalDamageKind.OTHER), 1e-6)
    }

    @Test
    fun `scales positive potion duration while leaving infinite and instant effects unchanged`() {
        assertEquals(4140, RaceDamageCalculator.scalePotionDuration(3600, 0.15))
        assertEquals(4392, RaceDamageCalculator.scalePotionDuration(3600, 0.22))
        assertEquals(4680, RaceDamageCalculator.scalePotionDuration(3600, 0.30))
        assertEquals(4860, RaceDamageCalculator.scalePotionDuration(3600, 0.35))
        assertEquals(3600, RaceDamageCalculator.scalePotionDuration(3600, 0.0))
        assertEquals(-1, RaceDamageCalculator.scalePotionDuration(-1, 0.30))
        assertEquals(1, RaceDamageCalculator.scalePotionDuration(1, 0.30))
        assertEquals(20, RaceDamageCalculator.scalePotionDuration(20, 0.30))
    }
}
