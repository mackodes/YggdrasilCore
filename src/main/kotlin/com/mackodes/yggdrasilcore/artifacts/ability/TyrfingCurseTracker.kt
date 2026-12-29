package com.mackodes.yggdrasilcore.artifacts.ability

import com.mackodes.yggdrasilcore.artifacts.ArtifactRegistry
import com.mackodes.yggdrasilcore.artifacts.ArtifactType
import com.mackodes.yggdrasilcore.core.config.MessageService
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

class TyrfingCurseTracker(
    private val plugin: Plugin,
    private val registry: ArtifactRegistry,
    private val messages: MessageService,
) {
    private val activeDeadlines = ConcurrentHashMap<UUID, Long>()
    private var bloodPriceAmount: Double = 4.0
    private var task: BukkitTask? = null

    fun start() {
        stop()
        task = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tick() },
            10L,
            10L,
        )
    }

    fun stop() {
        task?.cancel()
        task = null
        activeDeadlines.clear()
    }

    fun onDrawState(playerId: UUID, durationSeconds: Long, bloodPrice: Double, nowMs: Long = System.currentTimeMillis()) {
        bloodPriceAmount = bloodPrice
        activeDeadlines[playerId] = nowMs + (durationSeconds * 1000L)
    }

    fun onKillState(playerId: UUID): Boolean = activeDeadlines.remove(playerId) != null

    fun onSheatheState(playerId: UUID): Boolean = activeDeadlines.remove(playerId) != null

    fun isArmed(playerId: UUID): Boolean = activeDeadlines.containsKey(playerId)

    fun remainingSeconds(playerId: UUID, nowMs: Long = System.currentTimeMillis()): Long {
        val deadline = activeDeadlines[playerId] ?: return 0L
        val remaining = deadline - nowMs
        return if (remaining <= 0L) 0L else ceil(remaining / 1000.0).toLong().coerceAtLeast(1L)
    }

    fun collectExpired(nowMs: Long = System.currentTimeMillis()): List<UUID> {
        val expired = mutableListOf<UUID>()
        activeDeadlines.entries.removeIf { (uuid, deadline) ->
            if (deadline <= nowMs) {
                expired += uuid
                true
            } else {
                false
            }
        }
        return expired
    }

    fun clearPlayer(playerId: UUID) {
        activeDeadlines.remove(playerId)
    }

    fun syncPlayerHand(player: Player) {
        val tyrfing = registry.resolve(player.inventory.itemInMainHand)?.takeIf { it.type == ArtifactType.TYRFING }
        val armed = isArmed(player.uniqueId)

        if (tyrfing != null && !armed) {
            val seconds = tyrfing.stats.curseDurationSeconds
            onDrawState(player.uniqueId, seconds, tyrfing.stats.curseBloodPrice)
            messages.send(
                player,
                "artifacts.tyrfing-drawn",
                MessageService.placeholder("seconds", seconds.toString()),
            )
            player.playSound(player.location, Sound.ITEM_TRIDENT_THUNDER, 0.45f, 0.7f)
        } else if (tyrfing == null && armed) {
            if (onSheatheState(player.uniqueId)) {
                applyBloodPrice(player, bloodPriceAmount)
            }
        }
    }

    fun handleKill(killer: Player) {
        if (onKillState(killer.uniqueId)) {
            messages.actionBar(killer, messages.raw("artifacts.tyrfing-sated"))
            killer.playSound(killer.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f)
        }
    }

    private fun tick() {
        if (activeDeadlines.isEmpty()) return
        val now = System.currentTimeMillis()
        collectExpired(now).forEach { uuid ->
            val player = plugin.server.getPlayer(uuid) ?: return@forEach
            if (player.isOnline && !player.isDead) {
                applyBloodPrice(player, bloodPriceAmount)
            }
        }
        activeDeadlines.keys.forEach { uuid ->
            val player = plugin.server.getPlayer(uuid) ?: return@forEach
            if (!player.isOnline || player.isDead) {
                activeDeadlines.remove(uuid)
                return@forEach
            }
            val sec = remainingSeconds(uuid, now)
            if (sec > 0L) {
                messages.actionBar(player, "<dark_red>✦ Tyrfing hungers: <white>${sec}s</white> ✦</dark_red>")
            }
        }
    }

    private fun applyBloodPrice(player: Player, amount: Double) {
        if (amount <= 0.0 || player.isDead) return
        val maxHp = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        val next = (player.health - amount).coerceIn(1.0, maxHp)
        player.health = next
        player.playHurtAnimation(0f)
        messages.send(player, "artifacts.tyrfing-curse")
        player.playSound(player.location, Sound.ENTITY_WITHER_HURT, 0.75f, 0.85f)
    }
}
