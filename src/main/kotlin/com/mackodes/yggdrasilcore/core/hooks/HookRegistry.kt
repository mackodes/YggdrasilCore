package com.mackodes.yggdrasilcore.core.hooks

import net.milkbowl.vault.economy.Economy
import org.bukkit.plugin.Plugin

class HookRegistry(
    private val plugin: Plugin,
) {
    val placeholders = PlaceholderRegistry()
    var bedrock: BedrockHook = NoOpBedrockHook
        private set
    var economy: EconomyHook = FallbackEconomyHook
        private set

    private var placeholderExpansion: YggdrasilPlaceholderExpansion? = null

    fun initialize() {
        val pm = plugin.server.pluginManager

        if (pm.isPluginEnabled("floodgate")) {
            runCatching { FloodgateBedrockHook() }
                .onSuccess { bedrock = it }
                .onFailure { plugin.logger.warning("Floodgate detected but hook failed: ${it.message}") }
        }

        if (pm.isPluginEnabled("Vault")) {
            val registration = plugin.server.servicesManager.getRegistration(Economy::class.java)
            if (registration != null) {
                economy = VaultEconomyHook(registration.provider)
            }
        }

        if (pm.isPluginEnabled("PlaceholderAPI")) {
            runCatching {
                val expansion = YggdrasilPlaceholderExpansion(plugin, placeholders)
                if (expansion.register()) {
                    placeholderExpansion = expansion
                }
            }.onFailure {
                plugin.logger.warning("PlaceholderAPI detected but expansion failed: ${it.message}")
            }
        }
    }

    fun shutdown() {
        placeholderExpansion?.let { expansion ->
            try {
                expansion.unregister()
            } catch (_: Throwable) {
            }
        }
        placeholderExpansion = null
    }

    fun activeHookNames(): List<String> = buildList {
        if (bedrock.available) add("Floodgate")
        if (economy.available) add("Vault")
        if (placeholderExpansion != null) add("PlaceholderAPI")
    }
}
