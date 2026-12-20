package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.races.RaceRegistry
import com.mackodes.yggdrasilcore.vaults.VaultRegistry
import org.bukkit.World
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.logging.Logger

class MobConfigTest {
    private val logger = Logger.getLogger("MobConfigTest")

    @Test
    fun `loads 8 Norse elites, all-mob level settings, and valid reward descriptors`(@TempDir tempDir: File) {
        val configManager = ConfigManager(
            dataFolder = tempDir,
            resourceProvider = { path -> javaClass.classLoader.getResourceAsStream(path) },
            logger = logger,
        )
        val mobs = MobRegistry(configManager, logger).apply { reload() }
        val vaults = VaultRegistry(configManager, null, null, null, logger).apply { reload() }
        val races = RaceRegistry(configManager, logger).apply { reload() }

        assertTrue(mobs.settings.scalingEnabled)
        assertEquals(1, mobs.settings.minLevel)
        assertEquals(10, mobs.settings.maxLevel)
        assertEquals(1.0, mobs.settings.levelChance, 1e-6)
        assertFalse(mobs.settings.scaleSpawnerMobs)
        assertTrue(mobs.settings.announceRangeChange)
        assertEquals(40, mobs.settings.maxActiveNorseMobs)
        assertEquals(2, mobs.settings.maxNorsePerChunk)
        assertEquals(20L, mobs.settings.skillTickIntervalTicks)

        val all = mobs.all()
        assertEquals(8, all.size)
        assertEquals(
            listOf(
                "draugr_marauder",
                "frost_jotunn_raider",
                "fjord_reaver",
                "seidr_witch",
                "einherjar_revenant",
                "helheim_stalker",
                "muspel_pyromancer",
                "fallen_valkyrie",
            ),
            all.map { it.id },
        )

        val validVaultKeys = vaults.all().map { "vault_key_${it.id}" }.toSet()
        val validVaultMaterials = vaults.allMaterials().map { "vault_material_${it.id}" }.toSet()
        val validRaceShards = races.settings.runeShards.all().map { "race_shard_${it.id}" }.toSet()
        val validDescriptors = validVaultKeys + validVaultMaterials + validRaceShards

        all.forEach { mob ->
            assertTrue(mob.enabled)
            assertTrue(mob.drops.isNotEmpty(), "Mob '${mob.id}' must define drops")
            mob.drops.forEach { drop ->
                assertTrue(
                    drop.item in validDescriptors,
                    "Mob '${mob.id}' drop '${drop.item}' must reference an existing registered item",
                )
            }
        }

        val draugr = requireNotNull(mobs.get("draugr_marauder"))
        assertTrue(draugr.matchesSpawnContext(World.Environment.NORMAL, "plains", 64.0, 10))
        assertFalse(draugr.matchesSpawnContext(World.Environment.NETHER, "nether_wastes", 64.0, 10))

        val valkyrie = requireNotNull(mobs.get("fallen_valkyrie"))
        assertFalse(valkyrie.matchesSpawnContext(World.Environment.THE_END, "end_highlands", 64.0, 10))
        assertTrue(valkyrie.matchesSpawnContext(World.Environment.THE_END, "end_highlands", 64.0, 30))

        mobs.updateRange(15, 30)
        assertEquals(15, mobs.settings.minLevel)
        assertEquals(30, mobs.settings.maxLevel)
        val reloaded = MobRegistry(configManager, logger).apply { reload() }
        assertEquals(15, reloaded.settings.minLevel)
        assertEquals(30, reloaded.settings.maxLevel)
    }
}
