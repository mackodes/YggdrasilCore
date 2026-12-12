package com.mackodes.yggdrasilcore.core.hooks

import me.clip.placeholderapi.expansion.PlaceholderExpansion
import org.bukkit.OfflinePlayer
import org.bukkit.plugin.Plugin
import java.util.concurrent.ConcurrentHashMap

fun interface PlaceholderProvider {
    fun resolve(player: OfflinePlayer?, params: String): String?
}

class PlaceholderRegistry {
    private val providers = ConcurrentHashMap<String, PlaceholderProvider>()

    fun register(prefix: String, provider: PlaceholderProvider) {
        providers[prefix.lowercase()] = provider
    }

    fun unregister(prefix: String) {
        providers.remove(prefix.lowercase())
    }

    fun resolve(player: OfflinePlayer?, identifier: String): String? {
        val normalized = identifier.lowercase()
        providers[normalized]?.resolve(player, "")?.let { return it }

        val separatorIndex = normalized.indexOf('_')
        if (separatorIndex > 0) {
            val prefix = normalized.substring(0, separatorIndex)
            val tail = normalized.substring(separatorIndex + 1)
            providers[prefix]?.resolve(player, tail)?.let { return it }
        }
        return null
    }
}

class YggdrasilPlaceholderExpansion(
    private val plugin: Plugin,
    private val registry: PlaceholderRegistry,
) : PlaceholderExpansion() {
    override fun getIdentifier(): String = "yggdrasil"

    override fun getAuthor(): String = plugin.pluginMeta.authors.joinToString(", ").ifEmpty { "mackodes" }

    override fun getVersion(): String = plugin.pluginMeta.version

    override fun persist(): Boolean = true

    override fun onRequest(player: OfflinePlayer?, params: String): String? =
        registry.resolve(player, params)
}
