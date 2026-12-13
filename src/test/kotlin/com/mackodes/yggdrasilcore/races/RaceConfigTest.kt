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

        assertEquals(RaceActiveSkillType.VALKYRIE_ASCENT, registry.get("valkyrie_sworn")?.skill?.type)
        assertEquals(RaceActiveSkillType.BERSERKER_FURY, registry.get("einjar_born")?.skill?.type)
        assertEquals(RaceActiveSkillType.HYMN_OF_RENEWAL, registry.get("skald_weaver")?.skill?.type)
        assertEquals(RaceActiveSkillType.TEMPEST_SURGE, registry.get("fjord_voyager")?.skill?.type)
        assertEquals(RaceActiveSkillType.WORLD_TREE_EMBRACE, registry.get("yggdrasil_verdant")?.skill?.type)
        assertEquals(RaceActiveSkillType.SEER_REFLEX, registry.get("vanaheim_seer")?.skill?.type)
        assertEquals(RaceActiveSkillType.TRICKSTER_DECOY, registry.get("tricksters_shadow")?.skill?.type)
        assertEquals(86400L, registry.settings.rebirth.cooldownSeconds)
        assertFalse(registry.settings.rebirth.allowChangeFromLegendary)
        assertEquals(RaceUiMode.NATIVE, registry.settings.ui.mode)
        assertEquals(2, registry.settings.ui.columns)
        assertTrue(registry.settings.activeSkill.doubleSneakTrigger)
        assertEquals(400L, registry.settings.activeSkill.doubleSneakWindowMs)
        assertFalse(registry.settings.activeSkill.sneakSwapTrigger)
        assertTrue(registry.settings.firstJoin.assignRandomOnDismiss)

        val hexPattern = Regex("^#[0-9A-Fa-f]{6}$")
        legendaryIds.forEach { id ->
            val def = registry.get(id)!!
            assertTrue(def.skill.type != RaceActiveSkillType.NONE, "Legendary race '$id' must have an active skill")
            assertTrue(def.combat.undyingCooldownSeconds in 45L..60L, "Legendary race '$id' undying cooldown should be 45-60s")
            assertNotNull(def.passiveAuraColorHex, "Legendary race '$id' must define passive-aura-color")
            assertTrue(hexPattern.matches(def.passiveAuraColorHex!!), "Legendary race '$id' needs valid #RRGGBB passive-aura-color")
        }

        selectable.forEach { race ->
            assertNotNull(race.bedrockIcon, "Standard race '${race.id}' should define bedrock-icon")
            assertTrue(race.skill.type != RaceActiveSkillType.NONE, "Standard race '${race.id}' must have an active skill")
            assertTrue(race.skill.durationTicks >= 200, "Standard race '${race.id}' duration should be >= 10s")
            assertTrue(race.skill.cooldownSeconds >= 45L, "Standard race '${race.id}' cooldown should be >= 45s")
            assertTrue(hexPattern.matches(race.skill.auraColorHex), "Standard race '${race.id}' needs valid #RRGGBB aura-color")
        }

        val rng = kotlin.random.Random(42)
        repeat(50) {
            val picked = registry.randomSelectable(rng)
            assertNotNull(picked)
            assertTrue(picked!!.selectable && !picked.legendary)
        }
    }
}
