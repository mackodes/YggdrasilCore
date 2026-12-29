package com.mackodes.yggdrasilcore.talismans

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import org.bukkit.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.logging.Logger

class TalismanConfigTest {
    private val logger = Logger.getLogger("TalismanConfigTest")

    @Test
    fun `loads all 12 talismans from bundled talismans yml with unique item models`(@TempDir tempDir: File) {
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
        assertEquals(12, all.size)

        val expectedIds = setOf(
            "yggdrasil_root",
            "sleipnir",
            "kvasir_mead",
            "muspel_ember",
            "aegir_tide",
            "hlidskjalf",
            "naglfar_fang",
            "brokkr_chisel",
            "freyr_sickle",
            "gullinbursti",
            "idunn_apple",
            "sindri_grasp",
        )
        assertEquals(expectedIds, all.map { it.id }.toSet())

        val itemModels = all.mapNotNull { it.visual.itemModel }.toSet()
        assertEquals(12, itemModels.size, "Each talisman should define a unique item-model key")

        val cmds = all.mapNotNull { it.visual.customModelData }.toSet()
        assertEquals((1201..1212).toSet(), cmds)

        val allowedInertMaterials = setOf(
            Material.EMERALD,
            Material.FEATHER,
            Material.BOOK,
            Material.BLAZE_POWDER,
            Material.HEART_OF_THE_SEA,
            Material.ECHO_SHARD,
            Material.PRISMARINE_SHARD,
            Material.FLINT,
            Material.COPPER_INGOT,
            Material.GOLD_NUGGET,
            Material.GLISTERING_MELON_SLICE,
            Material.IRON_NUGGET,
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

        val brokkr = registry.get("brokkr_chisel")!!.effects
        assertEquals(1.0, brokkr.blockInteractionRangeBonus, 1e-6)
        assertEquals(0.15, brokkr.blockBreakSpeedMultiplier, 1e-6)

        val freyr = registry.get("freyr_sickle")!!.effects
        assertTrue(freyr.autoReplantCrops)
        assertEquals(0.30, freyr.bonemealSaveChance, 1e-6)

        val gullinbursti = registry.get("gullinbursti")!!.effects
        assertEquals(0.10, gullinbursti.movementSpeedMultiplier, 1e-6)
        assertEquals(1.0, gullinbursti.stepHeightBonus, 1e-6)
        assertEquals(0.20, gullinbursti.boatSpeedMultiplier, 1e-6)
        assertEquals(0.20, gullinbursti.mountSpeedMultiplier, 1e-6)

        val idunn = registry.get("idunn_apple")!!.effects
        assertEquals(0.25, idunn.hungerDrainSaveChance, 1e-6)
        assertEquals(2.0f, idunn.foodBonusSaturation, 1e-6f)

        val sindri = registry.get("sindri_grasp")!!.effects
        assertEquals(0.15, sindri.toolDurabilitySaveChance, 1e-6)
        assertTrue(sindri.directBlockPickup)
    }

    @Test
    fun `talisman helpers classify crops, tools, wholesome foods, and saturation clamping`() {
        assertEquals(Material.WHEAT_SEEDS, TalismanHelpers.cropSeedMaterial(Material.WHEAT))
        assertEquals(Material.CARROT, TalismanHelpers.cropSeedMaterial(Material.CARROTS))
        assertEquals(Material.POTATO, TalismanHelpers.cropSeedMaterial(Material.POTATOES))
        assertEquals(Material.BEETROOT_SEEDS, TalismanHelpers.cropSeedMaterial(Material.BEETROOTS))
        assertEquals(Material.NETHER_WART, TalismanHelpers.cropSeedMaterial(Material.NETHER_WART))
        assertNull(TalismanHelpers.cropSeedMaterial(Material.STONE))

        assertTrue(TalismanHelpers.isGatheringTool(Material.NETHERITE_PICKAXE))
        assertTrue(TalismanHelpers.isGatheringTool(Material.IRON_AXE))
        assertTrue(TalismanHelpers.isGatheringTool(Material.DIAMOND_SHOVEL))
        assertTrue(TalismanHelpers.isGatheringTool(Material.GOLDEN_HOE))
        assertTrue(TalismanHelpers.isGatheringTool(Material.SHEARS))
        assertTrue(TalismanHelpers.isGatheringTool(Material.BRUSH))
        assertFalse(TalismanHelpers.isGatheringTool(Material.NETHERITE_SWORD))
        assertFalse(TalismanHelpers.isGatheringTool(Material.BOW))

        assertTrue(TalismanHelpers.isWholesomeFood(Material.APPLE))
        assertTrue(TalismanHelpers.isWholesomeFood(Material.COOKED_BEEF))
        assertTrue(TalismanHelpers.isWholesomeFood(Material.GOLDEN_CARROT))
        assertFalse(TalismanHelpers.isWholesomeFood(Material.ROTTEN_FLESH))

        assertEquals(18.0f, TalismanHelpers.clampBonusSaturation(16.0f, 2.0f, 20), 1e-6f)
        assertEquals(17.0f, TalismanHelpers.clampBonusSaturation(16.0f, 2.0f, 17), 1e-6f)
        assertEquals(10.0f, TalismanHelpers.clampBonusSaturation(10.0f, 0.0f, 20), 1e-6f)
    }
}
