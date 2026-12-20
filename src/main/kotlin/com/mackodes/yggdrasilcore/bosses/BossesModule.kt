package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.core.module.FeatureModule
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.event.HandlerList

class BossesModule(
    private val plugin: YggdrasilCorePlugin,
) : FeatureModule {
    override val id: String = "bosses"
    override val displayName: String = "Norse World Bosses"

    val registry = BossRegistry(plugin.configManager, plugin.logger)
    val manager = BossManager(
        plugin = plugin,
        registry = registry,
        rigProvider = plugin.displayRigProvider,
        itemGrantRegistry = plugin.itemGrantRegistry,
        hooks = plugin.hooks,
        keys = plugin.keys,
        messages = plugin.messages,
    )
    private val listener = BossListener(manager)
    private val command = BossCommand(registry, manager, plugin.messages)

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
