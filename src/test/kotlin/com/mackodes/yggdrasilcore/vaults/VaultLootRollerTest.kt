package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import org.bukkit.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class VaultLootRollerTest {
    private val sampleVault = VaultDefinition(
        id = "jarls_runic",
        enabled = true,
        physicalVaultEnabled = true,
        portableKeyOpen = true,
        recommendedStage = "Mid-Late Game",
        displayName = "Jarl's Runic Vault",
        subtitle = "Mid-Late Game",
        pityThreshold = 16,
        pityRarity = VaultRarity.EPIC,
        broadcastMythic = false,
        auraColorHex = "#38BDF8",
        key = VaultKeySpec(
            material = Material.TRIAL_KEY,
            displayName = "Jarl's Runic Key",
            lore = emptyList(),
            visual = ItemVisualSpec(itemModel = "vault_key_jarls_runic", customModelData = 1402, glint = true),
        ),
        rewards = listOf(
            VaultRewardEntry("diamonds", VaultRarity.COMMON, 500, "Diamonds", "vanilla:diamond:8"),
            VaultRewardEntry("rune_einjar", VaultRarity.RARE, 100, "Einjar Rune", "race_upgrade_rune_einjar_born"),
            VaultRewardEntry("rune_valkyrie", VaultRarity.RARE, 100, "Valkyrie Rune", "race_upgrade_rune_valkyrie_sworn"),
            VaultRewardEntry("hofund", VaultRarity.EPIC, 50, "Hofund", "artifact_hofund"),
        ),
    )

    @Test
    fun `luck scales Rare+ weights and smart rune multiplier boosts matching race rune`() {
        val einjarRune = sampleVault.rewards[1]
        val valkyrieRune = sampleVault.rewards[2]
        val commonDiamonds = sampleVault.rewards[0]

        val baseChances = VaultLootRoller.computeDropChances(
            vault = sampleVault,
            vaultLuck = 0.0,
            activeRaceId = null,
            smartRuneMultiplier = 1.75,
        )
        assertEquals(baseChances["rune_einjar"]!!, baseChances["rune_valkyrie"]!!, 1e-6)

        val boostedChances = VaultLootRoller.computeDropChances(
            vault = sampleVault,
            vaultLuck = 0.20,
            activeRaceId = "einjar_born",
            smartRuneMultiplier = 1.75,
        )
        assertTrue(boostedChances["rune_einjar"]!! > boostedChances["rune_valkyrie"]!!)
        assertTrue(boostedChances["hofund"]!! > baseChances["hofund"]!!)
        assertEquals(
            500.0,
            VaultLootRoller.effectiveWeight(commonDiamonds, vaultLuck = 0.20, activeRaceId = "einjar_born", smartRuneMultiplier = 1.75),
            1e-6,
        )
        assertEquals(
            100.0 * 1.20 * 1.75,
            VaultLootRoller.effectiveWeight(einjarRune, vaultLuck = 0.20, activeRaceId = "einjar_born", smartRuneMultiplier = 1.75),
            1e-6,
        )
        assertEquals(
            100.0 * 1.20,
            VaultLootRoller.effectiveWeight(valkyrieRune, vaultLuck = 0.20, activeRaceId = "einjar_born", smartRuneMultiplier = 1.75),
            1e-6,
        )
    }

    @Test
    fun `pity triggers guarantee at threshold and resets pity counter`() {
        val resultAtThreshold = VaultLootRoller.roll(
            vault = sampleVault,
            currentPity = 15,
            rng = Random(7),
        )
        assertTrue(resultAtThreshold.triggeredPity)
        assertEquals(VaultRarity.EPIC, resultAtThreshold.entry.rarity)
        assertEquals(0, resultAtThreshold.nextPityCount)

        val nonPityRoll = VaultLootRoller.roll(
            vault = sampleVault,
            currentPity = 0,
            rng = Random(1),
        )
        if (nonPityRoll.entry.rarity.rank >= VaultRarity.EPIC.rank) {
            assertEquals(0, nonPityRoll.nextPityCount)
        } else {
            assertFalse(nonPityRoll.triggeredPity)
            assertEquals(1, nonPityRoll.nextPityCount)
        }
    }
}
