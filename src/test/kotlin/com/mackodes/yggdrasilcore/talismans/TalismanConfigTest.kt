package com.mackodes.yggdrasilcore.talismans

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import org.bukkit.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.logging.Logger

class TalismanConfigTest {
    private val logger = Logger.getLogger("TalismanConfigTest")

    @Test
    fun `loads all 7 talismans from bundled talismans yml with unique item models`(@TempDir tempDir: File) {
        val configManager = ConfigManager(
            dataFolder = tempDir,
            resourceProvider = { path -> javaClass.classLoader.getResourceAsStream(path) },
            logger = logger,
        )
        val registry = TalismanRegistry(configManager, logger)
        registry.reload()

        assertEquals(TalismanActivationMode.OFFHAND_OR_HOTBAR, registry.settings.activationMode)
        assertTrue(registry.settings.showEffectFeedback)
        val all = registry.all()
        assertEquals(7, all.size)

        val expectedIds = setOf(
            "yggdrasil_root",
            "sleipnir",
            "kvasir_mead",
            "muspel_ember",
            "aegir_tide",
            "hlidskjalf",
            "naglfar_fang",
        )
        assertEquals(expectedIds, all.map { it.id }.toSet())

        val itemModels = all.mapNotNull { it.visual.itemModel }.toSet()
        assertEquals(7, itemModels.size, "Each talisman should define a unique item-model key")

        val allowedInertMaterials = setOf(
            Material.EMERALD,
            Material.FEATHER,
            Material.BOOK,
            Material.BLAZE_POWDER,
            Material.HEART_OF_THE_SEA,
            Material.ECHO_SHARD,
            Material.PRISMARINE_SHARD,
        )
        all.forEach { talisman ->
            assertNotNull(talisman.visual.customModelData, "Talisman '${talisman.id}' should define custom-model-data")
            assertTrue(talisman.lore.isNotEmpty(), "Talisman '${talisman.id}' should define lore")
            assertTrue(talisman.material in allowedInertMaterials, "Talisman '${talisman.id}' should use an inert non-consumable, non-placeable base item")
        }

        assertTrue(registry.get("muspel_ember")!!.effects.autoSmeltOres)
        assertTrue(registry.get("aegir_tide")!!.effects.waterBreathing)
        assertEquals(0.0, registry.get("aegir_tide")!!.effects.boatSpeedMultiplier, 1e-6)
        assertTrue(registry.get("naglfar_fang")!!.effects.firstStrikeBonus > 0.0)
        assertTrue(registry.get("sleipnir")!!.effects.doubleJumpVelocity > 0.0)
        assertEquals(5000L, registry.get("sleipnir")!!.effects.doubleJumpCooldownMs)
        assertEquals(0.0, registry.get("sleipnir")!!.effects.movementSpeedMultiplier, 1e-6)
        assertTrue(registry.get("hlidskjalf")!!.effects.sneakNightVision)
        assertEquals(1.0, registry.get("hlidskjalf")!!.effects.projectileDamageMultiplier, 1e-6)
    }
}
