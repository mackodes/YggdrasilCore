package com.mackodes.yggdrasilcore.core.module

import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import java.util.concurrent.ConcurrentHashMap

fun interface ItemGrantProvider {
    fun create(argument: String, amount: Int): ItemStack?
}

/**
 * Cross-module item resolver supporting descriptors such as "vanilla:diamond", "artifact:mjolnir",
 * "runestone:thurisaz:2", "vault_key:jarls_runic", and "rebirth_draught".
 */
class ItemGrantRegistry {
    private val providers = ConcurrentHashMap<String, ItemGrantProvider>()

    init {
        register("vanilla") { argument, amount ->
            val material = Material.matchMaterial(argument.uppercase()) ?: return@register null
            if (!material.isItem) return@register null
            ItemStack.of(material, amount.coerceIn(1, 64))
        }
    }

    fun register(namespace: String, provider: ItemGrantProvider) {
        providers[namespace.lowercase()] = provider
    }

    fun unregister(namespace: String) {
        providers.remove(namespace.lowercase())
    }

    fun resolve(descriptor: String, amount: Int = 1): ItemStack? {
        val trimmed = descriptor.trim()
        if (trimmed.isEmpty()) return null
        val colon = trimmed.indexOf(':')
        val (namespace, argument) = if (colon > 0) {
            trimmed.substring(0, colon).lowercase() to trimmed.substring(colon + 1)
        } else {
            trimmed.lowercase() to ""
        }
        return providers[namespace]?.create(argument, amount.coerceAtLeast(1))
    }
}
