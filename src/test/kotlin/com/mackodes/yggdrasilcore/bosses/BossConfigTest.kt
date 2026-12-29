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
        assertEquals(0L, bosses.settings.despawnTimeoutSeconds)
        assertEquals(0.05, bosses.settings.minContributionPercent, 1e-6)
        assertTrue(bosses.settings.hideDisplayRigFromBedrock)
        assertTrue(bosses.settings.ambientAuraParticles)
        assertTrue(bosses.settings.scaling.enabled)
        assertTrue(bosses.settings.scaling.dynamicLiveRescaling)
        assertEquals(0.90, bosses.settings.scaling.healthPerExtraPlayer, 1e-6)
        assertEquals(35.0, bosses.settings.scaling.maxHealthMultiplier, 1e-6)
        assertEquals(0.015, bosses.settings.scaling.minIncomingDamageScale, 1e-6)
        assertEquals(0.008, bosses.settings.scaling.damagePerExtraPlayer, 1e-6)
        assertEquals(1.20, bosses.settings.scaling.maxDamageMultiplier, 1e-6)

        val all = bosses.all()
        assertEquals(4, all.size)
        assertEquals(listOf("hrungnir", "fafnir", "thrym", "hraesvelgr"), all.map { it.id })

        val fafnir = requireNotNull(bosses.get("fafnir"))
        assertTrue(fafnir.rig.segmentedSpine)
        assertTrue(fafnir.rig.trailStartOffset in 0.1..1.2)
        assertEquals(12, fafnir.rig.parts.size)
        assertTrue(fafnir.rig.parts.any { it.role == RigPartRole.HEAD })
        assertTrue(fafnir.rig.parts.any { it.role == RigPartRole.JAW })
        assertTrue(fafnir.rig.parts.any { it.role == RigPartRole.BODY })
        assertTrue(fafnir.rig.parts.any { it.role == RigPartRole.LEFT_LEG })
        assertTrue(fafnir.rig.parts.any { it.role == RigPartRole.RIGHT_LEG })
        assertTrue(fafnir.rig.parts.any { it.role == RigPartRole.LEFT_WING })
        assertTrue(fafnir.rig.parts.any { it.role == RigPartRole.RIGHT_WING })
        assertTrue(fafnir.invisibleCarrier, "Fafnir should hide the vanilla Ravager carrier")
        assertTrue(fafnir.rig.bedrockAttachable != null, "Fafnir bedrock-model should be enabled")

        val hraesvelgr = requireNotNull(bosses.get("hraesvelgr"))
        assertEquals(10, hraesvelgr.rig.parts.size)
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.HEAD })
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.CROWN })
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.BODY })
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.LEFT_LEG })
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.RIGHT_LEG })
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.LEFT_WING })
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.RIGHT_WING })
        assertTrue(hraesvelgr.rig.parts.any { it.role == RigPartRole.ORBIT })
        assertTrue(hraesvelgr.invisibleCarrier, "Hraesvelgr should hide the vanilla Iron Golem carrier")
        assertTrue(hraesvelgr.rig.bedrockAttachable != null, "Hraesvelgr bedrock-model should be enabled")

        val thrym = requireNotNull(bosses.get("thrym"))
        assertFalse(thrym.rig.segmentedSpine)
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.HEAD })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.CROWN })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.BODY })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.LEFT_ARM })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.RIGHT_ARM })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.LEFT_LEG })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.RIGHT_LEG })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.ORBIT })
        assertTrue(thrym.rig.parts.any { it.role == RigPartRole.WEAPON })
        assertTrue(thrym.invisibleCarrier, "Thrym should hide the vanilla Iron Golem carrier")
        assertTrue(thrym.rig.bedrockAttachable != null, "Thrym bedrock-model should be enabled")

        val hrungnir = requireNotNull(bosses.get("hrungnir"))
        assertFalse(hrungnir.rig.segmentedSpine)
        assertTrue(hrungnir.invisibleCarrier, "Hrungnir should hide the vanilla Iron Golem carrier")
        assertTrue(hrungnir.rig.bedrockAttachable != null, "Hrungnir bedrock-model should be enabled")
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.HEAD })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.BODY })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.LEFT_ARM })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.RIGHT_ARM })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.LEFT_LEG })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.RIGHT_LEG })
        assertTrue(hrungnir.rig.parts.any { it.role == RigPartRole.WEAPON })
        assertEquals(0.65, hrungnir.abilityDamageMultiplier, 1e-6)
        assertEquals(0.015, hrungnir.wardHealPercent, 1e-6)
        assertEquals(60, hrungnir.wardResistanceTicks)
        assertEquals(0, hrungnir.wardResistanceAmplifier)
        assertEquals(0, fafnir.debuffMaxAmplifier)
        assertEquals(0.75, thrym.freezeTicksMultiplier, 1e-6)
        assertEquals(0.85, hraesvelgr.abilityDamageMultiplier, 1e-6)

        val cmdToModels = mutableMapOf<Int, MutableSet<String>>()
        all.forEach { boss ->
            boss.rig.parts.forEach { part ->
                val itemPart = part as? RigPartSpec.ItemPart ?: return@forEach
                val cmd = itemPart.visual.customModelData ?: return@forEach
                val model = itemPart.visual.itemModel ?: return@forEach
                cmdToModels.getOrPut(cmd) { mutableSetOf() }.add(model)
            }
        }
        cmdToModels.forEach { (cmd, models) ->
            assertEquals(1, models.size, "CMD $cmd is shared across distinct models: $models")
        }

        val validVaultKeys = vaults.all().map { "vault_key_${it.id}" }.toSet()
        val validVaultMaterials = vaults.allMaterials().map { "vault_material_${it.id}" }.toSet()
        val validRaceShards = races.settings.runeShards.all().map { "race_shard_${it.id}" }.toSet()
        val validDescriptors = validVaultKeys + validVaultMaterials + validRaceShards

        all.forEach { boss ->
            assertTrue(boss.enabled)
            assertTrue(boss.invisibleCarrier, "Boss '${boss.id}' should hide its vanilla carrier")
            assertTrue(boss.rig.bedrockAttachable != null, "Boss '${boss.id}' bedrock-model should be enabled")
            assertTrue(boss.maxHealth >= 900.0, "Boss '${boss.id}' should be buffed for multiplayer fights")
            assertTrue(boss.armor >= 4.0, "Boss '${boss.id}' should have raid armor")
            assertTrue(boss.rig.parts.isNotEmpty(), "Boss '${boss.id}' must define rig parts")
            boss.rig.parts.forEach { part ->
                val itemPart = part as? RigPartSpec.ItemPart
                assertTrue(itemPart != null, "Boss '${boss.id}' rig parts must use ItemDisplay for Java+Bedrock custom models")
                assertTrue(!itemPart?.visual?.itemModel.isNullOrBlank(), "Boss '${boss.id}' rig part missing item-model")
                assertTrue((itemPart?.visual?.customModelData ?: 0) >= 1500, "Boss '${boss.id}' rig part missing custom-model-data >= 1500")
            }
            assertTrue(boss.phaseOneAbilities.size >= 4, "Boss '${boss.id}' must define at least 4 Phase 1 abilities")
            assertTrue(boss.phaseTwoAbilities.size >= 8, "Boss '${boss.id}' must define at least 8 Phase 2 abilities")
            assertTrue(boss.phaseThreeUltimate != null, "Boss '${boss.id}' must define a Phase 3 ultimate")
            assertEquals(0.20, boss.phaseThreeThreshold, 1e-6)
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
            assertTrue(
                boss.participantRewards.any { it.item == "race_shard_master" },
                "Boss '${boss.id}' participant rewards should include race_shard_master",
            )
            assertTrue(
                boss.participantRewards.any { it.item == "vault_material_asgardian_smithing_template" },
                "Boss '${boss.id}' participant rewards should include vault_material_asgardian_smithing_template",
            )
            (boss.topRewards + boss.participantRewards).forEach { drop ->
                assertTrue(
                    drop.item in validDescriptors,
                    "Boss '${boss.id}' reward '${drop.item}' must reference an existing registered item",
                )
            }
        }
    }

    @Test
    fun `persists and restores boss contribution tracker cleanly`() {
        val original = BossContributionTracker()
        val p1 = java.util.UUID.randomUUID()
        val p2 = java.util.UUID.randomUUID()
        assertFalse(original.dirty)
        original.record(p1, "Sigurd|Slayer", 600.0)
        original.record(p2, "Brynhild", 400.0)
        assertTrue(original.dirty)

        val serialized = original.serialize()
        original.markClean()
        assertFalse(original.dirty)

        val restored = BossContributionTracker()
        restored.restore(serialized + "\nmalformed-line\n")
        assertFalse(restored.dirty)
        assertEquals(2, restored.contributorCount())
        assertEquals(600.0, restored.damageOf(p1), 1e-6)
        assertEquals(400.0, restored.damageOf(p2), 1e-6)

        val summary = restored.resolve(minShare = 0.05)
        assertEquals(p1, summary.champion?.playerId)
        assertEquals("SigurdSlayer", summary.champion?.playerName)
        assertEquals(60, summary.champion?.sharePercent)
        assertEquals(1, summary.participants.size)
        assertEquals(p2, summary.participants.first().playerId)
    }
}
