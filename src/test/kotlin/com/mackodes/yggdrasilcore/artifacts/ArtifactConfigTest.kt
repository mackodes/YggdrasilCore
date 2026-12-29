package com.mackodes.yggdrasilcore.artifacts

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import org.bukkit.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.logging.Logger

class ArtifactConfigTest {
    private val logger = Logger.getLogger("ArtifactConfigTest")

    @Test
    fun `loads all 9 curated artifacts from bundled artifacts yml with unique item models and CMDs`(@TempDir tempDir: File) {
        val configManager = ConfigManager(
            dataFolder = tempDir,
            resourceProvider = { path -> javaClass.classLoader.getResourceAsStream(path) },
            logger = logger,
        )
        val registry = ArtifactRegistry(configManager, null, null, null, logger)
        registry.reload()

        val all = registry.all()
        assertEquals(9, all.size)

        val expectedIds = setOf(
            "mjolnir",
            "gungnir",
            "tyrfing",
            "gram",
            "hofund",
            "skofnung",
            "ivaldis_repeater",
            "laevateinn",
            "svalinn",
        )
        assertEquals(expectedIds, all.map { it.id }.toSet())

        val models = all.mapNotNull { it.visual.itemModel }.toSet()
        val cmds = all.mapNotNull { it.visual.customModelData }.toSet()
        assertEquals(9, models.size, "Every artifact must define a unique item_model key")
        assertEquals(9, cmds.size, "Every artifact must define a unique custom_model_data")

        all.forEach { def ->
            assertTrue(def.lore.isNotEmpty(), "Artifact '${def.id}' must define lore")
        }

        assertEquals(Material.MACE, registry.get("mjolnir")!!.material)
        assertEquals(Material.TRIDENT, registry.get("gungnir")!!.material)
        assertTrue(registry.get("hofund")!!.unbreakable)
        assertFalse(registry.get("tyrfing")!!.unbreakable)
        assertEquals(2.5, registry.get("tyrfing")!!.stats.bonusMeleeDamage, 1e-6)
        assertEquals(0.25, registry.get("gram")!!.stats.bossDamageMultiplier, 1e-6)
        assertEquals(0.25, registry.get("ivaldis_repeater")!!.stats.armorPierceFraction, 1e-6)
        assertEquals(0.60, registry.get("ivaldis_repeater")!!.stats.sideBoltDamageMultiplier, 1e-6)
        assertEquals(500L, registry.get("svalinn")!!.stats.parryWindowMs)
        assertEquals(100.0, registry.get("mjolnir")!!.stats.throwRange, 1e-6)
        assertEquals(100.0, registry.get("gungnir")!!.stats.throwRange, 1e-6)
        assertEquals(100.0, registry.get("gungnir")!!.stats.lanceRange, 1e-6)
        assertEquals(100.0, registry.get("laevateinn")!!.stats.boltRange, 1e-6)
        assertEquals(5.5, registry.get("skofnung")!!.stats.summonAttackDamage, 1e-6)
        assertEquals(16.0, registry.get("skofnung")!!.stats.summonMaxHealth, 1e-6)
        assertTrue(registry.get("gungnir")!!.stats.distanceDamagePerBlock > 0.0)
        assertTrue(registry.get("gungnir")!!.stats.maxDistanceDamageBonus > 0.0)
    }
}
