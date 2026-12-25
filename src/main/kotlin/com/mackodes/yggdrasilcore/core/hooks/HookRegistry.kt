package com.mackodes.yggdrasilcore.core.hooks

import net.milkbowl.vault.chat.Chat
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
    var chatMeta: ChatMetaHook = NoOpChatMetaHook
        private set
    var auth: AuthHook = NoOpAuthHook
        private set

    private var placeholderExpansion: YggdrasilPlaceholderExpansion? = null

    fun initialize() {
        val pm = plugin.server.pluginManager

        if (pm.isPluginEnabled("floodgate")) {
            try {
                bedrock = FloodgateBedrockHook(plugin)
            } catch (ex: Throwable) {
                plugin.logger.warning("Floodgate detected but hook failed: ${ex.message}")
            }
        }

        if (pm.isPluginEnabled("Vault")) {
            val registration = plugin.server.servicesManager.getRegistration(Economy::class.java)
            if (registration != null) {
                economy = VaultEconomyHook(registration.provider)
            }
            val chatRegistration = plugin.server.servicesManager.getRegistration(Chat::class.java)
            if (chatRegistration != null) {
                chatMeta = VaultChatMetaHook(chatRegistration.provider)
            }
        }

        if (!chatMeta.available) {
            LuckPermsReflectionChatMetaHook.tryCreate(plugin)?.let { lpHook ->
                chatMeta = lpHook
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

        val authMePlugin = pm.getPlugin("AuthMe")
        if (authMePlugin != null && authMePlugin.isEnabled) {
            try {
                auth = AuthMeAuthHook(plugin, authMePlugin)
            } catch (ex: Throwable) {
                plugin.logger.warning("AuthMe detected but hook failed: ${ex.message}")
            }
        } else {
            val fallbackAuth = listOf("nLogin", "LoginSecurity", "OpeNLogin")
                .firstOrNull { pm.isPluginEnabled(it) }
            if (fallbackAuth != null) {
                auth = CommandAuthHook(plugin, fallbackAuth)
            }
        }
    }

    fun shutdown() {
        auth.unregister()
        auth = NoOpAuthHook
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
        chatMeta.sourceName?.let { add(it) }
        if (placeholderExpansion != null) add("PlaceholderAPI")
        auth.pluginName?.let { add(it) }
    }
}
