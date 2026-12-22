package com.mackodes.yggdrasilcore.armors

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent
import com.mackodes.yggdrasilcore.core.config.MessageService
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockDispenseArmorEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

class ArmorListener(
    private val plugin: Plugin,
    private val registry: ArmorRegistry,
    private val manager: ArmorManager,
    private val messages: MessageService,
) : Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                if (player.isOnline) {
                    manager.enforceEquipmentRequirements(player)
                }
            },
            10L,
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onRespawn(event: PlayerRespawnEvent) {
        val player = event.player
        plugin.server.scheduler.runTask(
            plugin,
            Runnable {
                if (player.isOnline) {
                    manager.enforceEquipmentRequirements(player)
                }
            },
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        manager.clearPlayer(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onArmorChange(event: PlayerArmorChangeEvent) {
        val player = event.player
        val newPiece = registry.resolvePiece(event.newItem)
        if (newPiece != null && !manager.canWear(player.uniqueId, newPiece)) {
            plugin.server.scheduler.runTask(
                plugin,
                Runnable {
                    if (player.isOnline) {
                        manager.enforceEquipmentRequirements(player)
                    }
                },
            )
            return
        }
        manager.refreshPlayer(player)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onInventoryClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return

        val candidate: ItemStack? = when {
            event.slotType == InventoryType.SlotType.ARMOR -> when (event.click) {
                ClickType.NUMBER_KEY -> {
                    val hotbar = event.hotbarButton
                    if (hotbar in 0..8) player.inventory.getItem(hotbar) else null
                }
                ClickType.SWAP_OFFHAND -> player.inventory.itemInOffHand
                else -> event.cursor
            }
            event.isShiftClick -> event.currentItem
            else -> null
        }

        val piece = registry.resolvePiece(candidate) ?: return
        if (!manager.canWear(player.uniqueId, piece)) {
            if (event.slotType == InventoryType.SlotType.ARMOR || isEmptyArmorSlotFor(player, piece)) {
                event.isCancelled = true
                notifyMasterRequired(player, piece)
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onRightClickEquip(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
        val piece = registry.resolvePiece(event.item) ?: return
        val player = event.player
        if (!manager.canWear(player.uniqueId, piece)) {
            event.isCancelled = true
            notifyMasterRequired(player, piece)
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDispenseArmor(event: BlockDispenseArmorEvent) {
        val player = event.targetEntity as? Player ?: return
        val piece = registry.resolvePiece(event.item) ?: return
        if (!manager.canWear(player.uniqueId, piece)) {
            event.isCancelled = true
            notifyMasterRequired(player, piece)
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPlayerDamaged(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        val state = manager.getState(player.uniqueId)
        if (state == EquippedArmorState.EMPTY) return

        val reduction = when (event.cause) {
            EntityDamageEvent.DamageCause.PROJECTILE,
            EntityDamageEvent.DamageCause.BLOCK_EXPLOSION,
            EntityDamageEvent.DamageCause.ENTITY_EXPLOSION,
            -> state.projectileExplosionReduction

            EntityDamageEvent.DamageCause.MAGIC,
            EntityDamageEvent.DamageCause.POISON,
            EntityDamageEvent.DamageCause.WITHER,
            -> state.magicReduction

            else -> 0.0
        }

        if (reduction > 0.0) {
            event.damage = (event.damage * (1.0 - reduction)).coerceAtLeast(0.0)
        }

        if (state.hasEmergencyPulse) {
            val projectedHealth = player.health - event.finalDamage
            manager.tryTriggerEmergencyPulse(player, projectedHealth)
        }
    }

    private fun isEmptyArmorSlotFor(player: Player, piece: ArmorPieceDefinition): Boolean =
        player.inventory.getItem(piece.slot.equipmentSlot).type.isAir

    private fun notifyMasterRequired(player: Player, piece: ArmorPieceDefinition) {
        messages.send(
            player,
            "armors.master-required",
            MessageService.placeholder("armor", piece.plainName),
        )
        player.playSound(player.location, Sound.BLOCK_ANVIL_LAND, 0.5f, 0.65f)
    }
}
