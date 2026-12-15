package com.mackodes.yggdrasilcore.vaults

import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot

class VaultListener(
    private val registry: VaultRegistry,
    private val manager: VaultManager,
    private val locations: VaultLocationStore,
) : Listener {

    @EventHandler(priority = EventPriority.HIGH)
    fun onInteract(event: PlayerInteractEvent) {
        val player = event.player
        val action = event.action

        if (action == Action.LEFT_CLICK_BLOCK || action == Action.RIGHT_CLICK_BLOCK) {
            val block = event.clickedBlock
            val boundId = block?.let { locations.getVaultId(it) }
            if (boundId != null) {
                val vault = registry.get(boundId)
                if (vault != null && vault.isPhysicalEnabled(registry.settings)) {
                    event.isCancelled = true
                    if (event.hand == EquipmentSlot.OFF_HAND) return
                    if (action == Action.LEFT_CLICK_BLOCK) {
                        manager.openPreview(player, vault)
                    } else {
                        manager.openVault(player, vault, fromPhysicalBlock = true, preferredHand = event.hand)
                    }
                    return
                }
            }
        }

        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return
        val item = event.item ?: return
        val keyVaultId = registry.resolveKeyVaultId(item) ?: return
        event.isCancelled = true
        val vault = registry.get(keyVaultId) ?: return
        manager.openVault(player, vault, fromPhysicalBlock = false, preferredHand = event.hand)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBlockBreak(event: BlockBreakEvent) {
        val vaultId = locations.getVaultId(event.block) ?: return
        val vault = registry.get(vaultId) ?: return
        if (vault.isPhysicalEnabled(registry.settings)) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onEntityExplode(event: EntityExplodeEvent) {
        event.blockList().removeIf { block ->
            val vaultId = locations.getVaultId(block) ?: return@removeIf false
            registry.get(vaultId)?.isPhysicalEnabled(registry.settings) == true
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBlockExplode(event: BlockExplodeEvent) {
        event.blockList().removeIf { block ->
            val vaultId = locations.getVaultId(block) ?: return@removeIf false
            registry.get(vaultId)?.isPhysicalEnabled(registry.settings) == true
        }
    }
}
