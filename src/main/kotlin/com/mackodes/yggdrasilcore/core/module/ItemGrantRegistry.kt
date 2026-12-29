package com.mackodes.yggdrasilcore.core.module

import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import java.util.Collections

fun interface ItemGrantProvider {
    fun create(argument: String, amount: Int): ItemStack?
}

/**
 * Cross-module item resolver supporting descriptors such as "vanilla:diamond:2", "artifact_mjolnir",
 * "weapon_ulfberht_blade", "vault_key_jarls_runic", and "rebirth_draught".
 */
class ItemGrantRegistry {
    private val providers: MutableMap<String, ItemGrantProvider> =
        Collections.synchronizedMap(LinkedHashMap())

    init {
        register("vanilla") { argument, amount ->
            val parts = argument.split(':', limit = 2)
            val materialName = parts[0].trim().uppercase()
            val baseCount = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val material = Material.matchMaterial(materialName) ?: return@register null
            if (!material.isItem) return@register null
            val total = (baseCount * amount).coerceIn(1, material.maxStackSize)
            ItemStack.of(material, total)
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

    fun catalogItems(): List<ItemStack> {
        val snapshot = synchronized(providers) {
            providers.entries
                .filter { it.key != "vanilla" }
                .map { it.key to it.value }
        }
        return snapshot
            .sortedBy { (key, _) -> categoryOrder(key) }
            .mapNotNull { (_, provider) -> provider.create("", 1) }
    }

    private fun categoryOrder(key: String): Int = when {
        key == "rebirth_draught" -> 0
        key.startsWith("race_shard_") -> 1
        key.startsWith("race_upgrade_rune_") -> 2
        key.startsWith("race_tier3_rune_") -> 3
        key.startsWith("race_master_rune_") -> 4
        key.startsWith("talisman_") -> 5
        key.startsWith("artifact_") -> 6
        key.startsWith("vault_material_") -> 7
        key.startsWith("vault_key_") -> 8
        else -> 9
    }
}
