package com.mackodes.yggdrasilcore.vaults

import kotlin.random.Random

data class VaultRollResult(
    val entry: VaultRewardEntry,
    val triggeredPity: Boolean,
    val nextPityCount: Int,
)

object VaultLootRoller {
    private const val UPGRADE_RUNE_PREFIX = "race_upgrade_rune_"
    private const val TIER3_RUNE_PREFIX = "race_tier3_rune_"
    private const val MASTER_RUNE_PREFIX = "race_master_rune_"

    fun isMatchingRaceRune(rewardDescriptor: String, activeRaceId: String?): Boolean {
        if (activeRaceId.isNullOrBlank()) return false
        val normalized = rewardDescriptor.trim().lowercase()
        val race = activeRaceId.trim().lowercase()
        return normalized == "$UPGRADE_RUNE_PREFIX$race" ||
            normalized == "$TIER3_RUNE_PREFIX$race" ||
            normalized == "$MASTER_RUNE_PREFIX$race"
    }

    fun effectiveWeight(
        entry: VaultRewardEntry,
        vaultLuck: Double,
        activeRaceId: String?,
        smartRuneMultiplier: Double,
    ): Double {
        var weight = entry.weight.toDouble().coerceAtLeast(0.0)
        if (entry.rarity.rank >= VaultRarity.RARE.rank && vaultLuck > 0.0) {
            weight *= (1.0 + vaultLuck)
        }
        if (smartRuneMultiplier > 1.0 && isMatchingRaceRune(entry.reward, activeRaceId)) {
            weight *= smartRuneMultiplier
        }
        return weight
    }

    fun roll(
        vault: VaultDefinition,
        currentPity: Int,
        vaultLuck: Double = 0.0,
        activeRaceId: String? = null,
        smartRuneMultiplier: Double = 1.75,
        rng: Random = Random.Default,
    ): VaultRollResult {
        val nextRollNumber = currentPity + 1
        val pityTriggered = nextRollNumber >= vault.pityThreshold
        val pool = if (pityTriggered) {
            vault.rewards.filter { it.rarity.rank >= vault.pityRarity.rank }
                .ifEmpty { vault.rewards }
        } else {
            vault.rewards
        }

        val picked = pickWeighted(pool, vaultLuck, activeRaceId, smartRuneMultiplier, rng)
        val resetsPity = pityTriggered || picked.rarity.rank >= vault.pityRarity.rank
        val nextPity = if (resetsPity) 0 else nextRollNumber

        return VaultRollResult(
            entry = picked,
            triggeredPity = pityTriggered,
            nextPityCount = nextPity,
        )
    }

    fun computeDropChances(
        vault: VaultDefinition,
        vaultLuck: Double = 0.0,
        activeRaceId: String? = null,
        smartRuneMultiplier: Double = 1.75,
    ): Map<String, Double> {
        val weights = vault.rewards.associate { it.id to effectiveWeight(it, vaultLuck, activeRaceId, smartRuneMultiplier) }
        val total = weights.values.sum()
        if (total <= 0.0) return emptyMap()
        return weights.mapValues { (_, w) -> (w / total) * 100.0 }
    }

    private fun pickWeighted(
        pool: List<VaultRewardEntry>,
        vaultLuck: Double,
        activeRaceId: String?,
        smartRuneMultiplier: Double,
        rng: Random,
    ): VaultRewardEntry {
        var total = 0.0
        val cumulative = DoubleArray(pool.size)
        for (i in pool.indices) {
            total += effectiveWeight(pool[i], vaultLuck, activeRaceId, smartRuneMultiplier)
            cumulative[i] = total
        }
        if (total <= 0.0) return pool.first()
        val pick = rng.nextDouble(total)
        for (i in pool.indices) {
            if (pick < cumulative[i]) return pool[i]
        }
        return pool.last()
    }
}
