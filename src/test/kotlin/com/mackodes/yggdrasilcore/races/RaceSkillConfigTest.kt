package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.logging.Logger

class RaceSkillConfigTest {
    private fun loadRegistry(tempDir: Path): RaceRegistry {
        val manager = ConfigManager(
            dataFolder = tempDir.toFile(),
            resourceProvider = { path -> javaClass.classLoader.getResourceAsStream(path) },
            logger = Logger.getLogger("RaceSkillConfigTest"),
        )
        return RaceRegistry(manager, Logger.getLogger("RaceSkillConfigTest")).also { it.reload() }
    }

    @Test
    fun `mythic active skills load uncapped config-driven mechanics`(@TempDir tempDir: Path) {
        val registry = loadRegistry(tempDir)

        val odin = assertNotNullAndGet(registry, "allfathers_chosen")
        assertEquals(0.35, odin.skill.markDamageBonus, 1e-6)
        assertTrue(odin.skill.markSuppressCrits)

        val thor = assertNotNullAndGet(registry, "thunder_sworn")
        assertEquals(3, thor.skill.chainTargets)
        assertEquals(7.0, thor.skill.chainRange, 1e-6)
        assertEquals(0.40, thor.skill.chainDamageRatio, 1e-6)

        val loki = assertNotNullAndGet(registry, "tricksters_shadow")
        assertEquals(2.5, loki.skill.ambushMultiplier, 1e-6)
        assertEquals(0.50, loki.skill.ambushArmorPierce, 1e-6)
        assertEquals(8.0, loki.skill.decoyExplosionDamage, 1e-6)
        assertEquals(5.0, loki.skill.decoyExplosionRadius, 1e-6)

        val hel = assertNotNullAndGet(registry, "helheim_sovereign")
        assertEquals(0.25, hel.skill.hpDrainPercent, 1e-6)
        assertEquals(3, hel.skill.summonCount)
        assertEquals(240, hel.skill.summonDurationTicks)
        assertEquals(6.0, hel.skill.activeKillHeal, 1e-6)

        val heimdall = assertNotNullAndGet(registry, "bifrost_warden")
        assertEquals(1.5, heimdall.skill.reflectDamageMultiplier, 1e-6)
        assertEquals(0.25, heimdall.skill.radiantBonusDamageFraction, 1e-6)
        assertEquals(30, heimdall.skill.radiantBlindTicks)
        assertEquals(10.0, heimdall.skill.allyBuffRadius, 1e-6)
    }

    @Test
    fun `standard active skills load balanced cooldowns and tactical mechanics`(@TempDir tempDir: Path) {
        val registry = loadRegistry(tempDir)

        val valkyrie = assertNotNullAndGet(registry, "valkyrie_sworn")
        assertEquals(32L, valkyrie.skill.cooldownSeconds)
        assertEquals(2.5, valkyrie.skill.slamBonusDamage, 1e-6)
        assertEquals(0.45, valkyrie.skill.slamKnockback, 1e-6)

        val einjar = assertNotNullAndGet(registry, "einjar_born")
        assertEquals(38L, einjar.skill.cooldownSeconds)
        assertEquals(50, einjar.skill.killExtendTicks)
        assertEquals(200, einjar.skill.maxExtendTicks)

        val skald = assertNotNullAndGet(registry, "skald_weaver")
        assertEquals(35L, skald.skill.cooldownSeconds)
        assertEquals(0.15, skald.skill.allyDamageReduction, 1e-6)
        assertEquals(100, skald.skill.allyDamageReductionTicks)

        val fjord = assertNotNullAndGet(registry, "fjord_voyager")
        assertEquals(32L, fjord.skill.cooldownSeconds)
        assertEquals(0.65, fjord.skill.dashVelocity, 1e-6)
        assertEquals(50, fjord.skill.firstHitSlowTicks)
        assertEquals(1, fjord.skill.firstHitSlowAmplifier)

        val verdant = assertNotNullAndGet(registry, "yggdrasil_verdant")
        assertEquals(38L, verdant.skill.cooldownSeconds)
        assertEquals(60, verdant.skill.rootTicks)
        assertEquals(3, verdant.skill.rootAmplifier)
        assertEquals(5.0, verdant.skill.rootRadius, 1e-6)

        val seer = assertNotNullAndGet(registry, "vanaheim_seer")
        assertEquals(32L, seer.skill.cooldownSeconds)
        assertEquals(0.20, seer.skill.markDamageBonus, 1e-6)
        assertEquals(0.0, seer.forTier(RaceTier.MIN).skill.dashVelocity, 1e-6)
        assertEquals(0.55, seer.forTier(RaceTier.TIER_II).skill.dashVelocity, 1e-6)
        assertEquals(0.75, seer.forTier(RaceTier.MASTER).skill.dashVelocity, 1e-6)
    }

    @Test
    fun `overhead indicator settings load from races yml`(@TempDir tempDir: Path) {
        val registry = loadRegistry(tempDir)
        val overhead = registry.settings.overheadIndicator
        assertTrue(overhead.enabled)
        assertEquals(28.0, overhead.viewRangeBlocks, 1e-6)
        assertEquals(0.28f, overhead.yOffset, 1e-6f)
        assertEquals(0.80f, overhead.scale, 1e-6f)
        assertEquals(230, overhead.textOpacity)
        assertTrue(overhead.hideWhenSneaking)
        assertTrue(overhead.showToSelf)
        assertTrue("[" in overhead.format && "]" in overhead.format)
    }

    private fun assertNotNullAndGet(registry: RaceRegistry, id: String): RaceDefinition {
        val def = registry.get(id)
        assertNotNull(def, "Race '$id' missing from races.yml")
        return def!!
    }
}
