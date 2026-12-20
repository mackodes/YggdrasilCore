package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import com.mackodes.yggdrasilcore.core.ui.MenuView
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.ItemLore
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

class VaultRollMenu(
    private val vault: VaultDefinition,
    private val rollResult: VaultRollResult,
    private val wonStack: ItemStack,
    private val totalAnimationTicks: Int,
    private val itemGrantRegistry: ItemGrantRegistry,
    private val messages: MessageService,
    private val isBedrock: Boolean = false,
) : MenuView(
    title = if (isBedrock) {
        messages.parse("${vault.displayName} <gold>▼</gold>")
    } else {
        messages.parse(vault.displayName)
    },
    rows = 3,
) {
    override val tickable: Boolean = true
    override val inventoryType: InventoryType? = if (isBedrock) InventoryType.HOPPER else null

    private val strip: List<ItemStack>
    private val targetOffset: Int
    private var currentOffset: Int = 0
    private var elapsedTicks: Int = 0
    private var finished: Boolean = false
    private val claimed = AtomicBoolean(false)

    init {
        val poolStacks = vault.rewards.map { entry ->
            val resolved = itemGrantRegistry.resolve(entry.reward, 1) ?: ItemStack.of(Material.CHEST)
            annotateReward(resolved, entry)
        }
        val winningVisual = annotateReward(wonStack.clone(), rollResult.entry)
        val built = MutableList(36) { poolStacks[Random.nextInt(poolStacks.size)].clone() }
        targetOffset = 28
        built[targetOffset] = winningVisual
        strip = built
    }

    override fun render(player: Player, inventory: Inventory) {
        if (!isBedrock) {
            val frame = DataItemBuilder(Material.GRAY_STAINED_GLASS_PANE)
                .displayName(Component.empty())
                .build()
            val marker = DataItemBuilder(Material.GOLD_NUGGET)
                .displayName(messages.parseItemText("<gold><bold>▼ Reward ▼</bold></gold>"))
                .build()

            for (slot in 0 until 27) {
                if (slot !in 10..16) {
                    setSlot(inventory, slot, frame)
                }
            }
            setSlot(inventory, 4, marker)
            setSlot(inventory, 22, marker)
        }
        drawStrip(inventory)
    }

    override fun onTick(player: Player, inventory: Inventory) {
        if (finished) return
        elapsedTicks += 2

        val progress = (elapsedTicks.toDouble() / totalAnimationTicks.coerceAtLeast(10)).coerceIn(0.0, 1.0)
        val eased = 1.0 - (1.0 - progress) * (1.0 - progress)
        val desiredOffset = (eased * targetOffset).toInt().coerceIn(0, targetOffset)

        if (desiredOffset > currentOffset) {
            currentOffset = desiredOffset
            drawStrip(inventory)
            val pitch = 0.7f + (progress.toFloat() * 0.8f)
            player.playSound(player.location, Sound.BLOCK_NOTE_BLOCK_HAT, 0.55f, pitch)
        }

        if (progress >= 1.0) {
            finished = true
            currentOffset = targetOffset
            drawStrip(inventory)
            val winPane = DataItemBuilder(Material.YELLOW_STAINED_GLASS_PANE)
                .displayName(Component.empty())
                .build()
            val highlightSlots = if (isBedrock) listOf(0, 1, 3, 4) else listOf(10, 11, 12, 14, 15, 16)
            for (slot in highlightSlots) {
                setSlot(inventory, slot, winPane)
            }
            claimOnce(player)
        }
    }

    override fun onClose(event: InventoryCloseEvent) {
        val player = event.player as? Player ?: return
        claimOnce(player)
    }

    private fun drawStrip(inventory: Inventory) {
        val range = if (isBedrock) -2..2 else -3..3
        val centerSlot = if (isBedrock) 2 else 13
        for (offset in range) {
            val slot = centerSlot + offset
            val idx = currentOffset + offset
            val icon = if (idx in strip.indices) {
                strip[idx]
            } else {
                ItemStack.of(Material.BLACK_STAINED_GLASS_PANE)
            }
            setSlot(inventory, slot, icon)
        }
    }

    private fun claimOnce(player: Player) {
        if (!claimed.compareAndSet(false, true)) return
        VaultManager.deliverReward(player, vault, rollResult, wonStack, messages)
    }

    private fun annotateReward(base: ItemStack, entry: VaultRewardEntry): ItemStack {
        val clone = base.clone()
        val rarityLine = messages.parseItemText("${entry.rarity.colorTag}${entry.rarity.displayName}")
        val existing = clone.getData(DataComponentTypes.LORE)?.lines().orEmpty()
        clone.setData(DataComponentTypes.LORE, ItemLore.lore(existing + listOf(rarityLine)))
        return clone
    }
}
