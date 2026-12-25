package com.mackodes.yggdrasilcore.core.hooks

import net.milkbowl.vault.chat.Chat
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.UUID

interface ChatMetaHook {
    val available: Boolean
    val sourceName: String?
    fun prefix(player: Player): String
    fun suffix(player: Player): String
}

object NoOpChatMetaHook : ChatMetaHook {
    override val available: Boolean = false
    override val sourceName: String? = null
    override fun prefix(player: Player): String = ""
    override fun suffix(player: Player): String = ""
}

class VaultChatMetaHook(
    private val chat: Chat,
) : ChatMetaHook {
    override val available: Boolean = true
    override val sourceName: String = "VaultChat"

    override fun prefix(player: Player): String =
        runCatching { chat.getPlayerPrefix(player) }.getOrNull().orEmpty()

    override fun suffix(player: Player): String =
        runCatching { chat.getPlayerSuffix(player) }.getOrNull().orEmpty()
}

class LuckPermsReflectionChatMetaHook : ChatMetaHook {
    override val available: Boolean = true
    override val sourceName: String = "LuckPerms"

    override fun prefix(player: Player): String = readMeta(player.uniqueId, "getPrefix")

    override fun suffix(player: Player): String = readMeta(player.uniqueId, "getSuffix")

    private fun readMeta(playerId: UUID, getterName: String): String =
        runCatching {
            val providerClass = Class.forName("net.luckperms.api.LuckPermsProvider")
            val api = providerClass.getMethod("get").invoke(null) ?: return@runCatching ""
            val userManager = api.javaClass.getMethod("getUserManager").invoke(api) ?: return@runCatching ""
            val user = userManager.javaClass.getMethod("getUser", UUID::class.java).invoke(userManager, playerId)
                ?: return@runCatching ""
            val cachedData = user.javaClass.getMethod("getCachedData").invoke(user) ?: return@runCatching ""
            val metaData = cachedData.javaClass.getMethod("getMetaData").invoke(cachedData) ?: return@runCatching ""
            (metaData.javaClass.getMethod(getterName).invoke(metaData) as? String).orEmpty()
        }.getOrDefault("")

    companion object {
        fun tryCreate(plugin: Plugin): ChatMetaHook? {
            if (!plugin.server.pluginManager.isPluginEnabled("LuckPerms")) return null
            return runCatching {
                Class.forName("net.luckperms.api.LuckPermsProvider").getMethod("get").invoke(null)
                LuckPermsReflectionChatMetaHook()
            }.getOrNull()
        }
    }
}
