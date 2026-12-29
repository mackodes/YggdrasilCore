package com.mackodes.yggdrasilcore.talismans

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.core.module.FeatureModule
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.event.HandlerList

class TalismansModule(
    private val plugin: YggdrasilCorePlugin,
) : FeatureModule {
    override val id: String = "talismans"
    override val displayName: String = "Norse Talismans"

    val registry = TalismanRegistry(plugin.configManager, plugin.logger)
    val manager = TalismanManager(
        registry = registry,
        keys = plugin.keys,
        messages = plugin.messages,
        itemModelProvider = plugin.itemModelProvider,
        itemGrantRegistry = plugin.itemGrantRegistry,
        profileSections = plugin.profileSections,
        hooks = plugin.hooks,
        doubleJumpService = plugin.doubleJumpService,
    )
    private val listener = TalismanListener(plugin, registry, manager, plugin.messages)
    private val task = TalismanTask(plugin, registry, manager, listener, plugin.hooks)
    private val command = TalismanCommand(registry, manager, plugin.messages)

    override fun enable() {
        registry.reload()
        manager.start()
        plugin.server.pluginManager.registerEvents(listener, plugin)
        task.start()
        plugin.server.onlinePlayers.forEach { manager.refreshActiveTalisman(it) }
    }

    override fun reload() {
        registry.reload()
        manager.reload(plugin.server.onlinePlayers)
    }

    override fun disable() {
        task.stop()
        HandlerList.unregisterAll(listener)
        listener.clearSessionState()
        manager.stop(plugin.server.onlinePlayers)
    }

    override fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> =
        command.subcommands()
}
