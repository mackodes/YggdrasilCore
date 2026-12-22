package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.model.RigPartRole
import com.mackodes.yggdrasilcore.core.model.RigPartSpec
import com.mackodes.yggdrasilcore.races.RaceRegistry
import com.mackodes.yggdrasilcore.vaults.VaultRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.logging.Logger

class BossConfigTest {
    private val logger = Logger.getLogger("BossConfigTest")

    @Test
    fun `loads 4 buffed cross-play bosses with Bedrock visibility, raid scaling, and ranged kits`(@TempDir tempDir: File) {
        val configManager = ConfigManager(
            dataFolder = tempDir,
            resourceProvider = { path -> javaClass.classLoader.getResourceAsStream(path) },
            logger = logger,
        )
        val bosses = BossRegistry(configManager, logger).apply { reload() }
        val vaults = VaultRegistry(configManager, null, null, null, logger).apply { reload() }
        val races = RaceRegistry(configManager, logger).apply { reload() }

        assertEquals(3, bosses.settings.maxActiveBosses)
        assertEquals(2L, bosses.settings.rigSyncIntervalTicks)
        assertEquals(0.05, bosses.settings.minContributionPercent, 1e-6)
        assertTrue(bosses.settings.hideDisplayRigFromBedrock)
        assertTrue(bosses.settings.ambientAuraParticles)
        assertTrue(bosses.settings.scaling.enabled)
        assertEquals(0.35, bosses.settings.scaling.healthPerExtraPlayer, 1e-6)
        assertEquals(4.5, bosses.settings.scaling.maxHealthMultiplier, 1e-6)

        val all = bosses.all()
        assertEquals(4, all.size)
        assertEquals(listOf("hrungnir", "fafnir", "thrym", "hraesvelgr"), all.map { it.id })

        val fafnir = requireNotNull(bosses.get("fafnir"))
        assertTrue(fafnir.rig.segmentedSpine)
        assertTrue(fafnir.rig.trailStartOffset > 1.0)
        assertEquals(6, fafnir.rig.parts.size)

        val hraesvelgr = requireNotNull(bosses.get("hraesvelgr"))
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.LEFT_WING })
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.RIGHT_WING })

        val thrym = requireNotNull(bosses.get("thrym"))
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.CROWN })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.ORBIT })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.WEAPON })

        val hrungnir = requireNotNull(bosses.get("hrungnir"))
        assertFalse(hrungnir.rig.segmentedSpine)
        assertTrue(hrungnir.invisibleCarrier, "Hrungnir should hide the vanilla Iron Golem carrier")
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.HEAD })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.BODY })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.LEFT_ARM })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.RIGHT_ARM })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.LEFT_LEG })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.RIGHT_LEG })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.WEAPON })

        val validVaultKeys = vaults.all().map { "vault_key_${it.id}" }.toSet()
        val validVaultMaterials = vaults.allMaterials().map { "vault_material_${it.id}" }.toSet()
        val validRaceShards = races.settings.runeShards.all().map { "race_shard_${it.id}" }.toSet()
        val validDescriptors = validVaultKeys + validVaultMaterials + validRaceShards

        all.forEach { boss ->
            assertTrue(boss.enabled)
            if (boss.id != "hrungnir") {
                assertFalse(boss.invisibleCarrier, "Boss '${boss.id}' carrier must remain visible until full-body models are added")
            }
            assertTrue(boss.maxHealth >= 1100.0, "Boss '${boss.id}' should be buffed for multiplayer fights")
            assertTrue(boss.armor >= 8.0, "Boss '${boss.id}' should have raid armor")
            assertTrue(boss.rig.parts.isNotEmpty(), "Boss '${boss.id}' must define rig parts")
            boss.rig.parts.forEach { part ->
                val itemPart = part as? RigPartSpec.ItemPart
                assertTrue(itemPart != null, "Boss '${boss.id}' rig parts must use ItemDisplay for Java+Bedrock custom models")
                assertTrue(!itemPart?.visual?.itemModel.isNullOrBlank(), "Boss '${boss.id}' rig part missing item-model")
                assertTrue((itemPart?.visual?.customModelData ?: 0) >= 1500, "Boss '${boss.id}' rig part missing custom-model-data >= 1500")
            }
            assertTrue(boss.phaseOneAbilities.size >= 3, "Boss '${boss.id}' must define at least 3 Phase 1 abilities")
            assertTrue(boss.phaseTwoAbilities.size >= 6, "Boss '${boss.id}' must define at least 6 Phase 2 abilities")
            assertTrue(
                boss.phaseOneAbilities.count { it.isRanged } >= 2,
                "Boss '${boss.id}' must have at least 2 ranged abilities in Phase 1",
            )
            assertTrue(
                boss.phaseTwoAbilities.count { it.isRanged } >= 3,
                "Boss '${boss.id}' must have at least 3 ranged abilities in Phase 2",
            )
            assertTrue(boss.topRewards.isNotEmpty(), "Boss '${boss.id}' must define champion rewards")
            assertTrue(boss.participantRewards.isNotEmpty(), "Boss '${boss.id}' must define participant rewards")
            (boss.topRewards + boss.participantRewards).forEach { drop ->
                assertTrue(
                    drop.item in validDescriptors,
                    "Boss '${boss.id}' reward '${drop.item}' must reference an existing registered item",
                )
            }
        }
    }
}
