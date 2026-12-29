package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.artifacts.ArtifactRegistry
import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.races.RaceRegistry
import com.mackodes.yggdrasilcore.talismans.TalismanRegistry
import org.bukkit.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.logging.Logger

class VaultConfigTest {
    private val logger = Logger.getLogger("VaultConfigTest")

    @Test
    fun `loads 3 balanced vaults with valid weights, unique keys, and existing rewards`(@TempDir tempDir: File) {
        val configManager = ConfigManager(
            dataFolder = tempDir,
            resourceProvider = { path -> javaClass.classLoader.getResourceAsStream(path) },
            logger = logger,
        )
        val vaults = VaultRegistry(configManager, null, null, null, logger).apply { reload() }
        val races = RaceRegistry(configManager, logger).apply { reload() }
        val talismans = TalismanRegistry(configManager, logger).apply { reload() }
        val artifacts = ArtifactRegistry(configManager, null, null, null, logger).apply { reload() }

        assertTrue(vaults.settings.physicalVaults.enabled)
        assertTrue(vaults.settings.portableKeyOpen)
        assertTrue(vaults.settings.craftingEnabled)
        assertEquals(1.75, vaults.settings.smartRunePityMultiplier, 1e-6)
        assertEquals(0.20, vaults.settings.acquisition.earlyChestKeyChance, 1e-6)
        assertEquals(0.0, vaults.settings.acquisition.highRiskChestOdinRuneChance, 1e-6)
        assertEquals(0.015, vaults.settings.acquisition.endgameBossMythicKeyChance, 1e-6)
        assertEquals(0.0, vaults.settings.acquisition.endgameBossOdinRuneChance, 1e-6)
        assertEquals(0.05, vaults.settings.acquisition.endgameBossMasterShardChance, 1e-6)
        assertEquals(0.15, vaults.settings.acquisition.highRiskChestRunicTemplateChance, 1e-6)
        assertEquals(0.35, vaults.settings.acquisition.minibossRunicTemplateChance, 1e-6)
        assertEquals(0.02, vaults.settings.acquisition.highRiskChestAsgardianTemplateChance, 1e-6)
        assertEquals(0.04, vaults.settings.acquisition.endgameBossAsgardianTemplateChance, 1e-6)
        val materialIds = vaults.allMaterials().map { it.id }.toSet()
        assertEquals(5, vaults.allMaterials().size)
        assertEquals(
            setOf("runic_key_shard", "jarl_key_rune", "odin_key_rune", "runic_smithing_template", "asgardian_smithing_template"),
            materialIds,
        )
        assertEquals(5, vaults.allMaterials().mapNotNull { it.visual.customModelData }.toSet().size)

        val all = vaults.all()
        assertEquals(3, all.size)
        assertEquals(listOf("karls_wooden", "jarls_runic", "odins_mythic"), all.map { it.id })

        val karls = vaults.get("karls_wooden")!!
        val jarls = vaults.get("jarls_runic")!!
        val odins = vaults.get("odins_mythic")!!

        assertEquals(12, karls.pityThreshold)
        assertEquals(VaultRarity.RARE, karls.pityRarity)
        assertEquals(16, jarls.pityThreshold)
        assertEquals(VaultRarity.EPIC, jarls.pityRarity)
        assertEquals(24, odins.pityThreshold)
        assertEquals(VaultRarity.MYTHIC, odins.pityRarity)

        assertEquals(3, all.mapNotNull { it.key.visual.itemModel }.toSet().size)
        assertEquals(setOf(1401, 1402, 1403), all.mapNotNull { it.key.visual.customModelData }.toSet())

        val standardRaceIds = races.all().filter { !it.legendary }.map { it.id }.toSet()
        val shardIds = races.settings.runeShards.all().map { it.id }.toSet()
        val talismanIds = talismans.all().map { it.id }.toSet()
        val artifactIds = artifacts.all().map { it.id }.toSet()

        assertEquals(
            standardRaceIds.map { "race_tier3_rune_$it" }.toSet(),
            jarls.rewards.map { it.reward }.filter { it.startsWith("race_tier3_rune_") }.toSet(),
            "Jarl's Runic Vault should contain all 6 Tier III bloodline runes",
        )
        assertTrue(
            odins.rewards.none { it.reward.startsWith("race_tier3_rune_") },
            "Odin's Mythic Vault should not contain Tier III bloodline runes",
        )
        assertEquals(
            standardRaceIds.map { "race_master_rune_$it" }.toSet(),
            odins.rewards.map { it.reward }.filter { it.startsWith("race_master_rune_") }.toSet(),
            "Odin's Mythic Vault should contain all 6 Master bloodline runes",
        )

        all.forEach { vault ->
            assertTrue(vault.enabled)
            assertEquals(1000, vault.rewards.sumOf { it.weight }, "Vault '${vault.id}' weights should sum to 1000")
            vault.rewards.forEach { entry ->
                val d = entry.reward
                val valid = when {
                    d == "rebirth_draught" -> true
                    d.startsWith("race_shard_") -> d.removePrefix("race_shard_") in shardIds
                    d.startsWith("race_upgrade_rune_") -> d.removePrefix("race_upgrade_rune_") in standardRaceIds
                    d.startsWith("race_tier3_rune_") -> d.removePrefix("race_tier3_rune_") in standardRaceIds
                    d.startsWith("race_master_rune_") -> d.removePrefix("race_master_rune_") in standardRaceIds
                    d.startsWith("talisman_") -> d.removePrefix("talisman_") in talismanIds
                    d.startsWith("artifact_") -> d.removePrefix("artifact_") in artifactIds
                    d.startsWith("vault_material_") -> d.removePrefix("vault_material_") in materialIds
                    d.startsWith("vanilla:") -> {
                        val parts = d.removePrefix("vanilla:").split(':')
                        val mat = Material.matchMaterial(parts[0].uppercase())
                        assertNotNull(mat, "Invalid vanilla material in reward '$d'")
                        parts.getOrNull(1)?.toIntOrNull()?.let { it > 0 } ?: true
                    }
                    else -> false
                }
                assertTrue(valid, "Vault '${vault.id}' reward '$d' must reference an existing item")
            }
        }

        val disabledGlobal = VaultSettings(
            physicalVaults = VaultPhysicalSettings(enabled = false),
            portableKeyOpen = false,
        )
        assertFalse(karls.isPhysicalEnabled(disabledGlobal))
        assertTrue(karls.isPortableEnabled(disabledGlobal))
        val disabledVault = karls.copy(enabled = false)
        assertFalse(disabledVault.isPhysicalEnabled(vaults.settings))
        assertFalse(disabledVault.isPortableEnabled(vaults.settings))
    }
}
