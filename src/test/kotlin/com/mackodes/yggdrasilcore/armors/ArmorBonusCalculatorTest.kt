package com.mackodes.yggdrasilcore.armors

import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

class ArmorBonusCalculatorTest {
    private val config: ArmorConfiguration by lazy {
        val stream = requireNotNull(javaClass.classLoader.getResourceAsStream("armors.yml"))
        ArmorConfigLoader.parse(YamlConfiguration.loadConfiguration(InputStreamReader(stream, StandardCharsets.UTF_8)))
    }

    @Test
    fun `empty and single piece grant no set bonuses`() {
        assertEquals(EquippedArmorState.EMPTY, ArmorBonusCalculator.compute(emptyList(), config.sets))

        val oneRunic = ArmorBonusCalculator.compute(listOf(config.pieces.getValue("runic_helmet")), config.sets)
        assertNull(oneRunic.primarySetId)
        assertEquals(0.0, oneRunic.projectileExplosionReduction, 1e-6)
        assertEquals(0.0, oneRunic.skillCooldownReduction, 1e-6)
    }

    @Test
    fun `runic 2pc and 4pc bonuses activate at expected thresholds`() {
        val two = ArmorBonusCalculator.compute(
            listOf(config.pieces.getValue("runic_helmet"), config.pieces.getValue("runic_chestplate")),
            config.sets,
        )
        assertEquals("runic", two.primarySetId)
        assertEquals(2, two.primarySetCount)
        assertEquals(0.08, two.projectileExplosionReduction, 1e-6)
        assertEquals(0.0, two.skillCooldownReduction, 1e-6)
        assertFalse(two.hasEmergencyPulse)

        val four = ArmorBonusCalculator.compute(
            config.pieces.values.filter { it.setId == "runic" },
            config.sets,
        )
        assertEquals("runic", four.primarySetId)
        assertEquals(4, four.primarySetCount)
        assertEquals(0.08, four.projectileExplosionReduction, 1e-6)
        assertEquals(0.10, four.skillCooldownReduction, 1e-6)
        assertEquals(60, four.castAbsorptionTicks)
        assertEquals(0, four.castAbsorptionAmplifier)
        assertEquals(0, four.castResistanceTicks)
        assertFalse(four.hasEmergencyPulse)
    }

    @Test
    fun `odin 4pc grants full Allfather Aegis bonuses and emergency pulse`() {
        val four = ArmorBonusCalculator.compute(
            config.pieces.values.filter { it.setId == "odin" },
            config.sets,
        )
        assertEquals("odin", four.primarySetId)
        assertEquals(4, four.primarySetCount)
        assertEquals(0.12, four.projectileExplosionReduction, 1e-6)
        assertEquals(0.12, four.magicReduction, 1e-6)
        assertEquals(0.15, four.skillCooldownReduction, 1e-6)
        assertEquals(60, four.castAbsorptionTicks)
        assertEquals(1, four.castAbsorptionAmplifier)
        assertEquals(60, four.castResistanceTicks)
        assertTrue(four.hasEmergencyPulse)
        assertEquals(0.30, four.emergencyPulseHpThreshold, 1e-6)
        assertEquals(60L, four.emergencyPulseCooldownSeconds)
    }

    @Test
    fun `mixed 2pc runic and 2pc odin uses stronger 2pc reductions without granting 4pc`() {
        val mixed = ArmorBonusCalculator.compute(
            listOf(
                config.pieces.getValue("runic_helmet"),
                config.pieces.getValue("runic_chestplate"),
                config.pieces.getValue("odin_leggings"),
                config.pieces.getValue("odin_boots"),
            ),
            config.sets,
        )
        assertEquals("odin", mixed.primarySetId)
        assertEquals(2, mixed.primarySetCount)
        assertEquals(0.12, mixed.projectileExplosionReduction, 1e-6)
        assertEquals(0.12, mixed.magicReduction, 1e-6)
        assertEquals(0.0, mixed.skillCooldownReduction, 1e-6)
        assertFalse(mixed.hasEmergencyPulse)
    }
}
