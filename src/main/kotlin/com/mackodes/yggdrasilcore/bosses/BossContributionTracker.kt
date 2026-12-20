package com.mackodes.yggdrasilcore.bosses

import java.util.UUID
import kotlin.math.roundToInt

data class BossContributor(
    val playerId: UUID,
    val playerName: String,
    val damage: Double,
    val share: Double,
) {
    val sharePercent: Int
        get() = (share * 100.0).roundToInt().coerceIn(0, 100)
}

data class BossContributionSummary(
    val totalDamage: Double,
    val champion: BossContributor?,
    val participants: List<BossContributor>,
)

class BossContributionTracker {
    private val damageByPlayer = linkedMapOf<UUID, Double>()
    private val namesByPlayer = mutableMapOf<UUID, String>()

    fun record(playerId: UUID, playerName: String, damage: Double) {
        if (damage <= 0.0) return
        namesByPlayer[playerId] = playerName
        damageByPlayer[playerId] = (damageByPlayer[playerId] ?: 0.0) + damage
    }

    fun damageOf(playerId: UUID): Double = damageByPlayer[playerId] ?: 0.0

    fun totalDamage(): Double = damageByPlayer.values.sum()

    fun resolve(minShare: Double, slayerId: UUID? = null, slayerName: String? = null): BossContributionSummary {
        val total = totalDamage()
        if (total <= 0.0) {
            if (slayerId != null && slayerName != null) {
                val solo = BossContributor(slayerId, slayerName, 0.0, 1.0)
                return BossContributionSummary(0.0, solo, emptyList())
            }
            return BossContributionSummary(0.0, null, emptyList())
        }

        val ordered = damageByPlayer.entries
            .map { (id, dmg) ->
                BossContributor(
                    playerId = id,
                    playerName = namesByPlayer[id] ?: id.toString().take(8),
                    damage = dmg,
                    share = dmg / total,
                )
            }
            .sortedWith(
                compareByDescending<BossContributor> { it.damage }
                    .thenByDescending { it.playerId == slayerId },
            )

        val champion = ordered.first()
        val threshold = minShare.coerceIn(0.0, 1.0)
        val participants = ordered.drop(1).filter { it.share + 1e-9 >= threshold }
        return BossContributionSummary(
            totalDamage = total,
            champion = champion,
            participants = participants,
        )
    }
}
