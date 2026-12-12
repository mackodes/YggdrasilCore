package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.logging.Logger

class RaceConfigTest {
    private val logger = Logger.getLogger("RaceConfigTest")

    @Test
    fun `loads all 6 standard and 5 legendary races from bundled races yml`(@TempDir tempDir: File) {
        val configManager = ConfigManager(
            dataFolder = tempDir,
            resourceProvider = { path -> javaClass.classLoader.getResourceAsStream(path) },
            logger = logger,
        )
        val registry = RaceRegistry(configManager, logger)
        registry.reload()

        val all = registry.all()
        val selectable = registry.selectable()

        assertEquals(11, all.size)
        assertEquals(6, selectable.size)

        val expectedStandard = setOf(
            "valkyrie_sworn",
            "einjar_born",
            "skald_weaver",
            "fjord_voyager",
            "yggdrasil_verdant",
            "vanaheim_seer",
        )
        assertEquals(expectedStandard, selectable.map { it.id }.toSet())

        val legendaryIds = setOf(
            "allfathers_chosen",
            "thunder_sworn",
            "tricksters_shadow",
            "helheim_sovereign",
            "bifrost_warden",
        )
        legendaryIds.forEach { id ->
            val def = registry.get(id)
            assertNotNull(def, "Expected legendary race '$id'")
            assertFalse(def!!.selectable, "Legendary race '$id' must have selectable=false")
            assertTrue(def.legendary, "Legendary race '$id' must have legendary=true")
        }

        assertEquals(RaceActiveSkillType.SONG_OF_RENEWAL, registry.get("skald_weaver")?.skill?.type)
        assertEquals(RaceActiveSkillType.FORESIGHT_PULSE, registry.get("vanaheim_seer")?.skill?.type)
        assertEquals(RaceActiveSkillType.TRICKSTER_DECOY, registry.get("tricksters_shadow")?.skill?.type)
        assertEquals(86400L, registry.settings.rebirth.cooldownSeconds)
        assertFalse(registry.settings.rebirth.allowChangeFromLegendary)
    }
}
