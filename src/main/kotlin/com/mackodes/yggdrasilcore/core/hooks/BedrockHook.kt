package com.mackodes.yggdrasilcore.core.hooks

import org.bukkit.entity.Player
import org.geysermc.floodgate.api.FloodgateApi
import java.util.UUID

interface BedrockHook {
    val available: Boolean
    fun isBedrockPlayer(uuid: UUID): Boolean
    fun isBedrockPlayer(player: Player): Boolean = isBedrockPlayer(player.uniqueId)
}

object NoOpBedrockHook : BedrockHook {
    override val available: Boolean = false
    override fun isBedrockPlayer(uuid: UUID): Boolean = false
}

class FloodgateBedrockHook : BedrockHook {
    override val available: Boolean = true

    override fun isBedrockPlayer(uuid: UUID): Boolean =
        runCatching { FloodgateApi.getInstance().isFloodgatePlayer(uuid) }.getOrDefault(false)
}
