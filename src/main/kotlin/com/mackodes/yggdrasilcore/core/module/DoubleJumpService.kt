package com.mackodes.yggdrasilcore.core.module

import org.bukkit.GameMode
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerToggleFlightEvent
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class DoubleJumpSpec(
    val velocity: Double,
    val cooldownMs: Long,
    val particle: Particle = Particle.GUST,
    val accentParticle: Particle? = null,
    val sound: Sound = Sound.ENTITY_BREEZE_JUMP,
    val soundPitch: Float = 1.05f,
)

class DoubleJumpService(
    private val plugin: Plugin,
) : Listener {
    private val providers = ConcurrentHashMap<String, (Player) -> DoubleJumpSpec?>()
    private val flightGranted = ConcurrentHashMap.newKeySet<UUID>()
    private val cooldownExpiryMs = ConcurrentHashMap<UUID, Long>()
    private var syncTask: BukkitTask? = null

    fun registerProvider(sourceId: String, provider: (Player) -> DoubleJumpSpec?) {
        providers[sourceId] = provider
        plugin.server.onlinePlayers.forEach { syncPlayer(it) }
    }

    fun unregisterProvider(sourceId: String) {
        providers.remove(sourceId)
        plugin.server.onlinePlayers.forEach { syncPlayer(it) }
    }

    fun start() {
        stop()
        syncTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable {
                plugin.server.onlinePlayers.forEach { syncPlayer(it) }
            },
            10L,
            10L,
        )
    }

    fun stop() {
        syncTask?.cancel()
        syncTask = null
        flightGranted.toList().forEach { uuid ->
            plugin.server.getPlayer(uuid)?.let { revoke(it) }
        }
        flightGranted.clear()
        cooldownExpiryMs.clear()
    }

    fun resolveBestSpec(player: Player): DoubleJumpSpec? =
        providers.values
            .mapNotNull { it(player) }
            .filter { it.velocity > 0.0 }
            .minWithOrNull(compareBy<DoubleJumpSpec> { it.cooldownMs }.thenByDescending { it.velocity })

    fun syncPlayer(player: Player) {
        if (!player.isOnline || player.isDead) {
            flightGranted.remove(player.uniqueId)
            return
        }
        val mode = player.gameMode
        if (mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE) {
            flightGranted.remove(player.uniqueId)
            return
        }
        val spec = resolveBestSpec(player)
        if (spec == null) {
            revoke(player)
            return
        }
        val now = System.currentTimeMillis()
        if (now < (cooldownExpiryMs[player.uniqueId] ?: 0L)) {
            revoke(player)
            return
        }
        if (flightGranted.contains(player.uniqueId)) return

        val feet = player.location.block
        val onGround = feet.type.isSolid || feet.getRelative(BlockFace.DOWN).type.isSolid
        if (onGround && !player.allowFlight) {
            player.allowFlight = true
            flightGranted.add(player.uniqueId)
        }
    }

    fun revoke(player: Player) {
        if (!flightGranted.remove(player.uniqueId)) return
        val mode = player.gameMode
        if (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE) {
            player.isFlying = false
            player.allowFlight = false
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onToggleFlight(event: PlayerToggleFlightEvent) {
        val player = event.player
        val mode = player.gameMode
        if ((mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE) ||
            !flightGranted.remove(player.uniqueId)
        ) {
            return
        }

        event.isCancelled = true
        player.isFlying = false
        player.allowFlight = false

        val spec = resolveBestSpec(player) ?: return
        val now = System.currentTimeMillis()
        if (now < (cooldownExpiryMs[player.uniqueId] ?: 0L)) return

        if (spec.cooldownMs > 0L) {
            cooldownExpiryMs[player.uniqueId] = now + spec.cooldownMs
        }

        val dir = player.location.direction.setY(0.0)
        val horiz = if (dir.lengthSquared() > 0.001) dir.normalize().multiply(0.45) else Vector(0.0, 0.0, 0.0)
        player.velocity = horiz.setY(spec.velocity)

        player.world.spawnParticle(spec.particle, player.location, 3, 0.3, 0.1, 0.3, 0.02)
        spec.accentParticle?.let { accent ->
            player.world.spawnParticle(accent, player.location, 10, 0.35, 0.2, 0.35, 0.04)
        }
        player.world.playSound(player.location, spec.sound, 0.9f, spec.soundPitch)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerMove(event: PlayerMoveEvent) {
        if (!event.hasChangedPosition()) return
        syncPlayer(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        scheduleSync(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onHeldChange(event: PlayerItemHeldEvent) {
        scheduleSync(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onSwapHand(event: PlayerSwapHandItemsEvent) {
        scheduleSync(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onDropItem(event: PlayerDropItemEvent) {
        scheduleSync(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        scheduleSync(player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerDeath(event: PlayerDeathEvent) {
        revoke(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        revoke(event.player)
        cooldownExpiryMs.remove(event.player.uniqueId)
    }

    private fun scheduleSync(player: Player) {
        plugin.server.scheduler.runTask(
            plugin,
            Runnable { syncPlayer(player) },
        )
    }
}
