package com.mackodes.yggdrasilcore.core.module

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class BonusType {
    POTION_DURATION,
    VAULT_LUCK,
    COMBAT_XP,
    TRADE_PAYOUT,
    ORE_FORTUNE,
    ENCHANTING_EFFICIENCY,
    RACE_SKILL_COOLDOWN_REDUCTION,
}

fun interface BonusProvider {
    fun bonusFor(playerId: UUID, type: BonusType): Double
}

/**
 * Decoupled cross-module bonus bus. Additive bonuses are expressed as fractions (e.g. 0.15 for +15%).
 */
class BonusModifierService {
    private val providers = ConcurrentHashMap<String, BonusProvider>()

    fun registerProvider(sourceId: String, provider: BonusProvider) {
        providers[sourceId] = provider
    }

    fun unregisterProvider(sourceId: String) {
        providers.remove(sourceId)
    }

    fun totalAdditive(playerId: UUID, type: BonusType): Double =
        providers.values.sumOf { it.bonusFor(playerId, type) }

    fun multiplier(playerId: UUID, type: BonusType): Double =
        (1.0 + totalAdditive(playerId, type)).coerceAtLeast(0.0)
}
