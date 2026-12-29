package com.mackodes.yggdrasilcore.armors

import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

class ArmorConfigTest {
    private fun loadBundledConfig(): ArmorConfiguration {
        val stream = requireNotNull(javaClass.classLoader.getResourceAsStream("armors.yml")) {
            "armors.yml resource missing from classpath"
        }
        val yaml = YamlConfiguration.loadConfiguration(InputStreamReader(stream, StandardCharsets.UTF_8))
        return ArmorConfigLoader.parse(yaml)
    }

    @Test
    fun `parses Tier A Runic and Tier B Odin sets with 8 unique pieces`() {
        val config = loadBundledConfig()
        assertEquals(2, config.sets.size)
        assertEquals(8, config.pieces.size)

        val cmds = config.pieces.values.mapNotNull { it.customModelData }
        assertEquals(8, cmds.size)
        assertEquals(8, cmds.toSet().size)

        val models = config.pieces.values.mapNotNull { it.itemModel }
        assertEquals(8, models.size)
        assertEquals(8, models.toSet().size)
    }

    @Test
    fun `runic set upgrades from vanilla netherite with runic_smithing_template and beats netherite stats`() {
        val config = loadBundledConfig()
        val runicPieces = config.pieces.values.filter { it.setId == "runic" }
        assertEquals(4, runicPieces.size)

        runicPieces.forEach { piece ->
            assertFalse(piece.requiresMasterTier)
            assertEquals("runic_smithing_template", piece.smithingTemplateRune)
            assertEquals(Material.IRON_BLOCK, piece.smithingAdditionMaterial)
            assertTrue(piece.smithingFrom is SmithingBaseRequirement.VanillaMaterial)
            assertEquals("runic", piece.equipmentAsset)
        }

        assertEquals(22.0, runicPieces.sumOf { it.attributes.armor }, 1e-6)
        assertEquals(16.0, runicPieces.sumOf { it.attributes.armorToughness }, 1e-6)
        assertEquals(0.50, runicPieces.sumOf { it.attributes.knockbackResistance }, 1e-6)
        assertEquals(2.0, runicPieces.sumOf { it.attributes.maxHealth }, 1e-6)
    }

    @Test
    fun `odin set upgrades from runic with asgardian_smithing_template, requires master tier, and beats runic stats`() {
        val config = loadBundledConfig()
        val odinPieces = config.pieces.values.filter { it.setId == "odin" }
        assertEquals(4, odinPieces.size)

        odinPieces.forEach { piece ->
            assertTrue(piece.requiresMasterTier)
            assertTrue(piece.unbreakable)
            assertEquals("asgardian_smithing_template", piece.smithingTemplateRune)
            assertEquals(Material.GOLD_BLOCK, piece.smithingAdditionMaterial)
            val from = piece.smithingFrom as? SmithingBaseRequirement.CustomArmor
            assertNotNull(from)
            assertTrue(from!!.armorId.startsWith("runic_"))
            assertNotNull(config.pieces[from.armorId])
            if (piece.slot == ArmorSlot.HEAD) {
                assertEquals(null, piece.equipmentAsset)
            } else {
                assertEquals("odin", piece.equipmentAsset)
            }
        }

        assertEquals(24.0, odinPieces.sumOf { it.attributes.armor }, 1e-6)
        assertEquals(20.0, odinPieces.sumOf { it.attributes.armorToughness }, 1e-6)
        assertEquals(0.60, odinPieces.sumOf { it.attributes.knockbackResistance }, 1e-6)
        assertEquals(4.0, odinPieces.sumOf { it.attributes.maxHealth }, 1e-6)
    }
}
