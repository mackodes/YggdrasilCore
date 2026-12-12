package com.mackodes.yggdrasilcore.core.ui

import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class MenuManager(
    private val plugin: Plugin,
) : Listener {
    private val openMenus = ConcurrentHashMap<UUID, MenuHolder>()
    private var tickTask: BukkitTask? = null

    fun start(tickIntervalTicks: Long) {
        stop()
        val interval = tickIntervalTicks.coerceAtLeast(1L)
        tickTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tickOpenMenus() },
            interval,
            interval,
        )
    }

    fun stop() {
        tickTask?.cancel()
        tickTask = null
        openMenus.values.toList().forEach { holder ->
            if (holder.viewer.isOnline && holder.viewer.openInventory.topInventory.holder === holder) {
                holder.viewer.closeInventory()
            }
        }
        openMenus.clear()
    }

    fun open(player: Player, view: MenuView) {
        val inventory = view.createInventory(player)
        val holder = inventory.holder as MenuHolder
        openMenus[player.uniqueId] = holder
        player.openInventory(inventory)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    fun onInventoryClick(event: InventoryClickEvent) {
        val holder = event.view.topInventory.holder as? MenuHolder ?: return
        val inTopInventory = event.rawSlot in 0 until event.view.topInventory.size
        if (inTopInventory || !holder.view.allowPlayerInventoryClicks || event.isShiftClick) {
            event.isCancelled = true
        }
        if (inTopInventory) {
            holder.view.onClick(event)
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    fun onInventoryDrag(event: InventoryDragEvent) {
        val holder = event.view.topInventory.holder as? MenuHolder ?: return
        val touchesTop = event.rawSlots.any { it < event.view.topInventory.size }
        if (touchesTop || !holder.view.allowPlayerInventoryClicks) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onInventoryClose(event: InventoryCloseEvent) {
        val holder = event.inventory.holder as? MenuHolder ?: return
        val playerId = event.player.uniqueId
        if (openMenus[playerId] === holder) {
            openMenus.remove(playerId)
        }
        holder.view.onClose(event)
    }

    private fun tickOpenMenus() {
        openMenus.entries.toList().forEach { (uuid, holder) ->
            val player = holder.viewer
            if (!player.isOnline || player.openInventory.topInventory.holder !== holder) {
                openMenus.remove(uuid, holder)
                return@forEach
            }
            if (holder.view.tickable) {
                holder.view.onTick(player, holder.inventory)
            }
        }
    }
}
