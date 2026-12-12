package com.mackodes.yggdrasilcore.core.hooks

import net.milkbowl.vault.economy.Economy
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import kotlin.math.floor

interface EconomyHook {
    val available: Boolean
    fun deposit(player: Player, amount: Double): Boolean
    fun grantCurrencyOrGold(player: Player, amount: Double, goldValuePerUnit: Double = 10.0)
}

object FallbackEconomyHook : EconomyHook {
    override val available: Boolean = false

    override fun deposit(player: Player, amount: Double): Boolean = false

    override fun grantCurrencyOrGold(player: Player, amount: Double, goldValuePerUnit: Double) {
        if (amount <= 0.0) return
        val nuggets = floor((amount / goldValuePerUnit.coerceAtLeast(0.1)) * 9.0).toInt().coerceAtLeast(1)
        val ingots = nuggets / 9
        val remainder = nuggets % 9
        val items = buildList {
            if (ingots > 0) add(ItemStack.of(Material.GOLD_INGOT, ingots.coerceAtMost(64)))
            if (remainder > 0) add(ItemStack.of(Material.GOLD_NUGGET, remainder))
        }
        items.forEach { stack ->
            val overflow = player.inventory.addItem(stack)
            overflow.values.forEach { leftover ->
                player.world.dropItemNaturally(player.location, leftover)
            }
        }
    }
}

class VaultEconomyHook(
    private val economy: Economy,
) : EconomyHook {
    override val available: Boolean = true

    override fun deposit(player: Player, amount: Double): Boolean {
        if (amount <= 0.0) return false
        return economy.depositPlayer(player, amount).transactionSuccess()
    }

    override fun grantCurrencyOrGold(player: Player, amount: Double, goldValuePerUnit: Double) {
        if (!deposit(player, amount)) {
            FallbackEconomyHook.grantCurrencyOrGold(player, amount, goldValuePerUnit)
        }
    }
}
