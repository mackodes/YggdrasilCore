package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.core.module.FeatureModule
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.event.HandlerList

class MobsModule(
    private val plugin: YggdrasilCorePlugin,
) : FeatureModule {
    override val id: String = "mobs"
    override val displayName: String = "Levelled Norse Mobs"

    val registry = MobRegistry(plugin.configManager, plugin.logger)
    val manager = MobManager(
        plugin = plugin,
        registry = registry,
        itemGrantRegistry = plugin.itemGrantRegistry,
        keys = plugin.keys,
        messages = plugin.messages,
        itemModelProvider = plugin.itemModelProvider,
    )
    private val listener = MobListener(
        registry = registry,
        manager = manager,
        keys = plugin.keys,
        playerTierLookup = { playerId -> plugin.racesModule?.manager?.getPlayerTier(playerId) ?: 4 },
    )
    private val command = MobCommand(registry, manager, plugin.messages)

    override fun enable() {
        registry.reload()
        manager.start()
        plugin.server.pluginManager.registerEvents(listener, plugin)
    }

    override fun reload() {
        registry.reload()
        manager.reload()
    }

    override fun disable() {
        HandlerList.unregisterAll(listener)
        manager.stop()
    }

    override fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> =
        command.subcommands()
}
