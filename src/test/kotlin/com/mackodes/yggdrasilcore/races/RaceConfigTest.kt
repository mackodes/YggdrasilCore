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
        assertEquals(43200L, registry.settings.rebirth.cooldownSeconds)
        assertFalse(registry.settings.rebirth.allowChangeFromLegendary)
        assertEquals(20, registry.settings.rebirth.nauseaTicks)
        assertEquals("DARKNESS", registry.settings.rebirth.visionEffect)
        assertEquals(20, registry.settings.rebirth.visionTicks)
        assertTrue(registry.settings.rebirth.resetTierOnRebirth)
        assertEquals(RaceUiMode.NATIVE, registry.settings.ui.mode)
        assertEquals(2, registry.settings.ui.columns)
        assertTrue(registry.settings.activeSkill.doubleSneakTrigger)
        assertEquals(400L, registry.settings.activeSkill.doubleSneakWindowMs)
        assertFalse(registry.settings.activeSkill.sneakSwapTrigger)
        assertTrue(registry.settings.firstJoin.assignRandomOnDismiss)

        val hexPattern = Regex("^#[0-9A-Fa-f]{6}$")
        legendaryIds.forEach { id ->
            val def = registry.get(id)!!
            assertEquals(RaceTier.MASTER, def.tier, "Legendary race '$id' must start at Master tier")
            assertEquals(def, def.forTier(RaceTier.MIN), "Legendary race '$id' must remain at Master power")
            assertTrue(def.skill.type != RaceActiveSkillType.NONE, "Legendary race '$id' must have an active skill")
            assertTrue(def.combat.undyingCooldownSeconds in 45L..60L, "Legendary race '$id' undying cooldown should be 45-60s")
            assertNotNull(def.passiveAuraColorHex, "Legendary race '$id' must define passive-aura-color")
            assertTrue(hexPattern.matches(def.passiveAuraColorHex!!), "Legendary race '$id' needs valid #RRGGBB passive-aura-color")
        }
        val thunderSworn = registry.get("thunder_sworn")!!
        assertTrue(thunderSworn.utility.doubleJumpVelocity > 0.0)
        assertEquals(1000L, thunderSworn.utility.doubleJumpCooldownMs)

        val skald = registry.get("skald_weaver")!!
        assertEquals(0.15, skald.forTier(RaceTier.MIN).utility.potionDurationBonus, 1e-6)
        assertEquals(0.22, skald.forTier(RaceTier.TIER_II).utility.potionDurationBonus, 1e-6)
        assertEquals(0.30, skald.forTier(RaceTier.TIER_III).utility.potionDurationBonus, 1e-6)
        assertEquals(0.30, skald.forTier(RaceTier.MASTER).utility.potionDurationBonus, 1e-6)
        assertEquals(0.35, registry.get("allfathers_chosen")!!.utility.potionDurationBonus, 1e-6)

        val shards = registry.settings.runeShards.all()
        assertEquals(3, shards.size)
        assertEquals(setOf(1181, 1182, 1183), shards.mapNotNull { it.visual.customModelData }.toSet())
        assertEquals(3, shards.mapNotNull { it.visual.itemModel }.toSet().size)

        val catalysts = selectable.mapNotNull { it.catalystMaterial }.toSet()
        assertEquals(selectable.size, catalysts.size, "Each standard race needs a unique Tier II catalyst material")
        assertEquals(org.bukkit.Material.PHANTOM_MEMBRANE, registry.get("valkyrie_sworn")?.catalystMaterial)
        assertEquals(org.bukkit.Material.AMETHYST_BLOCK, registry.get("skald_weaver")?.catalystMaterial)
        assertEquals(org.bukkit.Material.ENDER_EYE, registry.get("vanaheim_seer")?.catalystMaterial)

        selectable.forEach { race ->
            assertNotNull(race.bedrockIcon, "Standard race '${race.id}' should define bedrock-icon")
            assertNotNull(race.upgradeRuneModel, "Standard race '${race.id}' should define upgrade-rune-model")
            assertNotNull(race.upgradeRuneCustomModelData, "Standard race '${race.id}' should define upgrade-rune-custom-model-data")
            assertNotNull(race.tier3RuneModel, "Standard race '${race.id}' should define tier3-rune-model")
            assertNotNull(race.tier3RuneCustomModelData, "Standard race '${race.id}' should define tier3-rune-custom-model-data")
            assertNotNull(race.catalystMaterial, "Standard race '${race.id}' should define catalyst")
            assertNotNull(race.masterRuneName, "Standard race '${race.id}' should define master-rune-name")
            assertNotNull(race.masterRuneModel, "Standard race '${race.id}' should define master-rune-model")
            assertNotNull(race.masterRuneCustomModelData, "Standard race '${race.id}' should define master-rune-custom-model-data")
            assertTrue(race.skill.description.isNotBlank(), "Standard race '${race.id}' should define skill.description")
            assertTrue(race.tradeOffs.isNotEmpty(), "Standard race '${race.id}' should define trade-off")
            assertTrue(race.skill.type != RaceActiveSkillType.NONE, "Standard race '${race.id}' must have an active skill")
            assertTrue(race.skill.durationTicks >= 160, "Standard race '${race.id}' Tier I duration should be >= 8s")
            assertTrue(race.skill.cooldownSeconds >= 30L, "Standard race '${race.id}' cooldown should be >= 30s")
            assertTrue(hexPattern.matches(race.skill.auraColorHex), "Standard race '${race.id}' needs valid #RRGGBB aura-color")

            val t1 = race.forTier(RaceTier.MIN)
            val t2 = race.forTier(RaceTier.TIER_II)
            val t3 = race.forTier(RaceTier.TIER_III)
            val master = race.forTier(RaceTier.MASTER)
            assertEquals(setOf(1, 2, 3, 4), race.tierSummaries.keys, "Standard race '${race.id}' needs summaries for tiers 1..4")
            assertTrue(t2.skill.durationTicks > t1.skill.durationTicks, "Tier II duration must exceed Tier I for '${race.id}'")
            assertTrue(t3.skill.durationTicks > t2.skill.durationTicks, "Tier III duration must exceed Tier II for '${race.id}'")
            assertTrue(master.skill.durationTicks > t3.skill.durationTicks, "Master duration must exceed Tier III for '${race.id}'")
            assertTrue(master.skill.durationTicks <= 300, "Master duration for standard race '${race.id}' should stay <= 15s")
            assertTrue(master.skill.cooldownSeconds < t1.skill.cooldownSeconds, "Master cooldown must be lower than Tier I for '${race.id}'")
        }

        val rng = kotlin.random.Random(42)
        repeat(50) {
            val picked = registry.randomSelectable(rng)
            assertNotNull(picked)
            assertTrue(picked!!.selectable && !picked.legendary)
        }
    }
}
