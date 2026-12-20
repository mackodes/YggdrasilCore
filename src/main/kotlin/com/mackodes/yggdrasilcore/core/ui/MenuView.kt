package com.mackodes.yggdrasilcore.core.ui

import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.event.inventory.InventoryType

class MenuHolder(
    val view: MenuView,
    val viewer: Player,
) : InventoryHolder {
    private lateinit var backingInventory: Inventory

    fun bind(inventory: Inventory) {
        backingInventory = inventory
    }

    override fun getInventory(): Inventory = backingInventory
}

/**
 * Bedrock-safe Chest GUI contract. Clicks inside the top inventory are cancelled by default
 * to prevent Java/Bedrock cursor desynchronization unless explicitly allowed by [allowPlayerInventoryClicks].
 */
abstract class MenuView(
    val title: Component,
    val rows: Int,
) {
    init {
        require(rows in 1..6) { "Chest menu rows must be between 1 and 6, got $rows" }
    }

    open val allowPlayerInventoryClicks: Boolean = false
    open val tickable: Boolean = false
    open val inventoryType: InventoryType? = null

    private val slotHandlers = mutableMapOf<Int, (InventoryClickEvent) -> Unit>()

    fun createInventory(player: Player): Inventory {
        val holder = MenuHolder(this, player)
        val type = inventoryType
        val inventory = if (type != null) {
            Bukkit.createInventory(holder, type, title)
        } else {
            Bukkit.createInventory(holder, rows * 9, title)
        }
        holder.bind(inventory)
        slotHandlers.clear()
        render(player, inventory)
        return inventory
    }

    protected fun setSlot(
        inventory: Inventory,
        slot: Int,
        item: ItemStack,
        onClick: ((InventoryClickEvent) -> Unit)? = null,
    ) {
        if (slot !in 0 until inventory.size) return
        inventory.setItem(slot, item)
        if (onClick != null) {
            slotHandlers[slot] = onClick
        } else {
            slotHandlers.remove(slot)
        }
    }

    protected fun fillBorder(inventory: Inventory, filler: ItemStack) {
        val size = inventory.size
        val lastRowStart = size - 9
        for (slot in 0 until size) {
            val isEdge = slot < 9 || slot >= lastRowStart || slot % 9 == 0 || slot % 9 == 8
            if (isEdge && inventory.getItem(slot) == null) {
                inventory.setItem(slot, filler)
            }
        }
    }

    protected fun clearHandlers() {
        slotHandlers.clear()
    }

    abstract fun render(player: Player, inventory: Inventory)

    open fun onClick(event: InventoryClickEvent) {
        val slot = event.rawSlot
        slotHandlers[slot]?.invoke(event)
    }

    open fun onTick(player: Player, inventory: Inventory) {}

    open fun onClose(event: InventoryCloseEvent) {}
}
