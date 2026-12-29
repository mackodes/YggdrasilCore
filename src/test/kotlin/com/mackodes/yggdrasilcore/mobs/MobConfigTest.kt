package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.races.RaceRegistry
import com.mackodes.yggdrasilcore.vaults.VaultRegistry
import org.bukkit.Particle
import org.bukkit.World
import org.bukkit.entity.EntityType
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
        assertEquals("midgard", mobs.settings.activeDifficulty)
        assertEquals(1, mobs.settings.minLevel)
        assertEquals(20, mobs.settings.maxLevel)
        assertEquals(1.0, mobs.settings.levelChance, 1e-6)
        assertFalse(mobs.settings.scaleSpawnerMobs)
        assertTrue(mobs.settings.announceRangeChange)
        assertEquals(0.025, mobs.settings.norseSpawnChance, 1e-6)
        assertEquals(
            listOf("midgard", "jotunheim", "helheim", "fimbulwinter", "ragnarok"),
            mobs.allPresets().map { it.id },
        )
        assertEquals(32, mobs.settings.maxActiveNorseMobs)
        assertEquals(1, mobs.settings.maxNorsePerChunk)
        assertEquals(20L, mobs.settings.skillTickIntervalTicks)
        assertTrue(mobs.settings.showHealthInName)
        assertEquals(3500L, mobs.settings.globalSkillLockMs)
        assertEquals(0.50, mobs.settings.enrageHealthThreshold, 1e-6)
        assertEquals(1.12, mobs.settings.enrageDamageMultiplier, 1e-6)
        assertEquals(0.85, mobs.settings.enrageCooldownMultiplier, 1e-6)
        assertEquals(0.02, mobs.settings.enrageSpeedBonus, 1e-6)
        assertEquals(40, mobs.settings.enrageResistanceTicks)
        assertEquals(0, mobs.settings.enrageResistanceAmplifier)
        assertEquals(70, mobs.settings.warcryBuffDurationTicks)
        assertFalse(mobs.settings.warcryGrantResistance)
        assertEquals(0.06, mobs.settings.seidrWardHealPercent, 1e-6)
        assertEquals(0.05, mobs.settings.soulSiphonHealPercent, 1e-6)
        assertEquals(0.12, mobs.settings.soulSiphonMaxHealPercent, 1e-6)
        assertEquals(6000L, mobs.settings.passiveOnHitCooldownMs)
        assertEquals(0, mobs.settings.skillDebuffMaxAmplifier)

        val prog = mobs.settings.progression
        assertEquals(300.0, prog.spawnSafeRadiusBlocks, 1e-6)
        assertEquals(12, prog.spawnSafeMaxHostileLevel)
        assertTrue(prog.tierAwareSpawning)
        assertEquals(48.0, prog.tierScanRadiusBlocks, 1e-6)
        assertEquals(15, prog.tier1MaxUnlockLevel)
        assertEquals(20, prog.tier1MaxMobLevel)
        assertEquals(35, prog.tier2MaxUnlockLevel)
        assertEquals(40, prog.tier2MaxMobLevel)
        assertEquals(0.014, mobs.settings.healthPerLevel, 1e-6)
        assertEquals(0.009, mobs.settings.damagePerLevel, 1e-6)
        assertEquals(18.0, mobs.settings.maxSkillDamage, 1e-6)
        assertEquals(0.5, mobs.settings.armorPer10Levels, 1e-6)
        assertTrue(mobs.settings.antiCheese.enabled)
        assertEquals(40.0, mobs.settings.antiCheese.followRangeBlocks, 1e-6)
        assertEquals(16.0, mobs.settings.antiCheese.rangedWardStartBlocks, 1e-6)
        assertEquals(28.0, mobs.settings.antiCheese.rangedWardMaxBlocks, 1e-6)
        assertEquals(0.35, mobs.settings.antiCheese.rangedWardMinReduction, 1e-6)
        assertEquals(0.60, mobs.settings.antiCheese.rangedWardMaxReduction, 1e-6)
        assertFalse(prog.applyInNetherAndEnd)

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

        val primarySkills = mutableSetOf<NorseMobSkill>()
        val secondarySkills = mutableSetOf<NorseMobSkill>()
        all.forEach { mob ->
            assertTrue(mob.enabled)
            assertTrue(mob.secondarySkill != NorseMobSkill.NONE, "Mob '${mob.id}' must define a secondary skill")
            assertTrue(mob.secondarySkill != mob.skill, "Mob '${mob.id}' secondary skill must differ from primary")
            assertTrue(mob.baseHealth >= 50.0, "Mob '${mob.id}' health should be miniboss-tier")
            assertTrue(mob.baseArmorToughness >= 1.0, "Mob '${mob.id}' should have armor toughness")
            assertTrue(mob.knockbackResistance in 0.3..1.0, "Mob '${mob.id}' should have knockback resistance")
            primarySkills.add(mob.skill)
            secondarySkills.add(mob.secondarySkill)
            assertTrue(mob.drops.isNotEmpty(), "Mob '${mob.id}' must define drops")
            mob.drops.forEach { drop ->
                assertTrue(
                    drop.item in validDescriptors,
                    "Mob '${mob.id}' drop '${drop.item}' must reference an existing registered item",
                )
            }
        }
        assertEquals(8, primarySkills.size, "All 8 minibosses should have distinct primary skills")
        assertEquals(8, secondarySkills.size, "All 8 minibosses should have distinct secondary skills")

        val draugr = requireNotNull(mobs.get("draugr_marauder"))
        assertEquals("mob_draugr_marauder", draugr.equipmentAsset)
        assertTrue(draugr.matchesSpawnContext(World.Environment.NORMAL, "plains", 64.0, 10))
        assertFalse(draugr.matchesSpawnContext(World.Environment.NETHER, "nether_wastes", 64.0, 10))

        assertEquals("mob_frost_jotunn_raider", requireNotNull(mobs.get("frost_jotunn_raider")).equipmentAsset)
        assertEquals("mob_fjord_reaver", requireNotNull(mobs.get("fjord_reaver")).equipmentAsset)
        val einherjar = requireNotNull(mobs.get("einherjar_revenant"))
        assertEquals(EntityType.HUSK, einherjar.carrier)
        assertEquals("mob_einherjar_revenant", einherjar.equipmentAsset)
        assertEquals("mob_helheim_stalker", requireNotNull(mobs.get("helheim_stalker")).equipmentAsset)
        assertEquals("mob_muspel_pyromancer", requireNotNull(mobs.get("muspel_pyromancer")).equipmentAsset)
        val seidr = requireNotNull(mobs.get("seidr_witch"))
        assertEquals("mob_seidr_staff", seidr.weaponModel)
        assertEquals(1751, seidr.weaponCustomModelData)
        assertEquals(Particle.WITCH, seidr.ambientParticle)

        val valkyrie = requireNotNull(mobs.get("fallen_valkyrie"))
        assertFalse(valkyrie.matchesSpawnContext(World.Environment.THE_END, "end_highlands", 64.0, mobs.settings.maxLevel))
        assertTrue(valkyrie.matchesSpawnContext(World.Environment.THE_END, "end_highlands", 64.0, 60))

        val midgard = requireNotNull(mobs.getPreset("midgard"))
        assertEquals(1.00, midgard.dropChanceMultiplier, 1e-6)
        val ragnarok = requireNotNull(mobs.setDifficulty("ragnarok"))
        assertEquals("ragnarok", ragnarok.id)
        assertEquals("ragnarok", mobs.settings.activeDifficulty)
        assertEquals(75, mobs.settings.minLevel)
        assertEquals(100, mobs.settings.maxLevel)
        assertEquals(0.070, mobs.settings.norseSpawnChance, 1e-6)
        assertEquals(1.50, ragnarok.dropChanceMultiplier, 1e-6)
        assertTrue(valkyrie.matchesSpawnContext(World.Environment.THE_END, "end_highlands", 64.0, mobs.settings.maxLevel))
        assertTrue(valkyrie.drops.any { it.item == "vault_material_asgardian_smithing_template" })
        assertEquals("mob_fallen_valkyrie", valkyrie.equipmentAsset)
        val pyromancer = requireNotNull(mobs.get("muspel_pyromancer"))
        assertTrue(pyromancer.drops.any { it.item == "race_shard_master" })

        val reloaded = MobRegistry(configManager, logger).apply { reload() }
        assertEquals("ragnarok", reloaded.settings.activeDifficulty)
        assertEquals(75, reloaded.settings.minLevel)
        assertEquals(100, reloaded.settings.maxLevel)
        assertEquals(0.070, reloaded.settings.norseSpawnChance, 1e-6)
    }

    @Test
    fun `legacy config without difficulties section honors active-difficulty over stale min and max levels`(@TempDir tempDir: File) {
        val legacyFile = File(tempDir, "mobs.yml")
        legacyFile.writeText(
            """
            settings:
              scaling-enabled: true
              active-difficulty: ragnarok
              min-level: 1
              max-level: 10
            """.trimIndent(),
        )
        val configManager = ConfigManager(
            dataFolder = tempDir,
            resourceProvider = { path -> javaClass.classLoader.getResourceAsStream(path) },
            logger = logger,
        )
        val mobs = MobRegistry(configManager, logger).apply { reload() }
        assertEquals("ragnarok", mobs.settings.activeDifficulty)
        assertEquals(75, mobs.settings.minLevel)
        assertEquals(100, mobs.settings.maxLevel)
    }
}
