package com.mackodes.yggdrasilcore.core.hooks

import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.EventExecutor
import org.bukkit.plugin.Plugin
import java.lang.reflect.Method
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

interface AuthHook {
    val available: Boolean
    val pluginName: String?

    fun isAuthenticated(player: Player): Boolean
    fun registerAuthCallback(callback: (Player) -> Unit)
    fun unregister()
}

object NoOpAuthHook : AuthHook {
    override val available: Boolean = false
    override val pluginName: String? = null

    override fun isAuthenticated(player: Player): Boolean = true
    override fun registerAuthCallback(callback: (Player) -> Unit) {}
    override fun unregister() {}
}

class AuthMeAuthHook(
    private val plugin: Plugin,
    authPlugin: Plugin,
) : AuthHook {
    override val available: Boolean = true
    override val pluginName: String = "AuthMe"

    private val callbacks = CopyOnWriteArrayList<(Player) -> Unit>()
    private val listener = object : Listener {}
    private val apiInstance: Any
    private val isAuthenticatedMethod: Method

    init {
        val loader = authPlugin.javaClass.classLoader
        val apiClass = Class.forName("fr.xephi.authme.api.v3.AuthMeApi", true, loader)
        apiInstance = apiClass.getMethod("getInstance").invoke(null)
        isAuthenticatedMethod = apiClass.getMethod("isAuthenticated", Player::class.java)

        val eventNames = listOf(
            "fr.xephi.authme.events.LoginEvent",
            "fr.xephi.authme.events.RegisterEvent",
            "fr.xephi.authme.events.RestoreSessionEvent",
        )
        eventNames.forEach { className ->
            @Suppress("UNCHECKED_CAST")
            val eventClass = Class.forName(className, true, loader) as Class<out Event>
            val getPlayerMethod = eventClass.getMethod("getPlayer")
            val executor = EventExecutor { _, event ->
                if (!eventClass.isInstance(event)) return@EventExecutor
                val player = getPlayerMethod.invoke(event) as? Player ?: return@EventExecutor
                dispatchAuthenticated(player)
            }
            plugin.server.pluginManager.registerEvent(
                eventClass,
                listener,
                EventPriority.MONITOR,
                executor,
                plugin,
                true,
            )
        }
    }

    override fun isAuthenticated(player: Player): Boolean = try {
        isAuthenticatedMethod.invoke(apiInstance, player) as? Boolean ?: false
    } catch (_: Throwable) {
        false
    }

    override fun registerAuthCallback(callback: (Player) -> Unit) {
        callbacks.add(callback)
    }

    override fun unregister() {
        HandlerList.unregisterAll(listener)
        callbacks.clear()
    }

    private fun dispatchAuthenticated(player: Player) {
        plugin.server.scheduler.runTask(
            plugin,
            Runnable {
                if (!player.isOnline || !isAuthenticated(player)) return@Runnable
                callbacks.forEach { it.invoke(player) }
            },
        )
    }
}

class CommandAuthHook(
    private val plugin: Plugin,
    override val pluginName: String,
) : AuthHook, Listener {
    override val available: Boolean = true

    private val unauthenticated = ConcurrentHashMap.newKeySet<UUID>()
    private val callbacks = CopyOnWriteArrayList<(Player) -> Unit>()

    init {
        plugin.server.pluginManager.registerEvents(this, plugin)
        plugin.server.onlinePlayers.forEach { unauthenticated.remove(it.uniqueId) }
    }

    override fun isAuthenticated(player: Player): Boolean =
        player.uniqueId !in unauthenticated

    override fun registerAuthCallback(callback: (Player) -> Unit) {
        callbacks.add(callback)
    }

    override fun unregister() {
        HandlerList.unregisterAll(this)
        unauthenticated.clear()
        callbacks.clear()
    }

    @org.bukkit.event.EventHandler(priority = EventPriority.LOWEST)
    fun onJoin(event: PlayerJoinEvent) {
        unauthenticated.add(event.player.uniqueId)
    }

    @org.bukkit.event.EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        unauthenticated.remove(event.player.uniqueId)
    }

    @org.bukkit.event.EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    fun onCommand(event: PlayerCommandPreprocessEvent) {
        val player = event.player
        if (player.uniqueId !in unauthenticated) return
        val cmd = event.message.trim().removePrefix("/").substringBefore(' ').lowercase()
        if (cmd !in AUTH_COMMANDS) return

        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                if (!player.isOnline) return@Runnable
                unauthenticated.remove(player.uniqueId)
                callbacks.forEach { it.invoke(player) }
            },
            20L,
        )
    }

    companion object {
        private val AUTH_COMMANDS = setOf("login", "l", "register", "reg")
    }
}
