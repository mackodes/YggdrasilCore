package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.core.module.FeatureModule
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.event.HandlerList

class RacesModule(
    private val plugin: YggdrasilCorePlugin,
) : FeatureModule {
    override val id: String = "races"
    override val displayName: String = "Bloodlines & Origins"

    val registry = RaceRegistry(plugin.configManager, plugin.logger)
    val manager = RaceManager(
        registry = registry,
        profileCache = plugin.profileCache,
        keys = plugin.keys,
        messages = plugin.messages,
        itemModelProvider = plugin.itemModelProvider,
        bonusService = plugin.bonusService,
        itemGrantRegistry = plugin.itemGrantRegistry,
        hooks = plugin.hooks,
    )
    val skillService = RaceSkillService(
        plugin = plugin,
        raceManager = manager,
        profileCache = plugin.profileCache,
        messages = plugin.messages,
        hooks = plugin.hooks,
    )

    private val auraTask = RaceAuraTask(plugin, manager, skillService)
    private val listener = RaceListener(
        plugin = plugin,
        registry = registry,
        raceManager = manager,
        skillService = skillService,
        menuManager = plugin.menuManager,
        messages = plugin.messages,
        hooks = plugin.hooks,
    )
    private val command = RaceCommand(
        registry = registry,
        raceManager = manager,
        skillService = skillService,
        menuManager = plugin.menuManager,
        messages = plugin.messages,
    )

    override fun enable() {
        registry.reload()
        manager.start()
        plugin.server.pluginManager.registerEvents(listener, plugin)
        auraTask.start()
        plugin.server.onlinePlayers.forEach { manager.applyBaseModifiers(it) }
    }

    override fun reload() {
        registry.reload()
        plugin.server.onlinePlayers.forEach { manager.applyBaseModifiers(it) }
    }

    override fun disable() {
        auraTask.stop()
        HandlerList.unregisterAll(listener)
        skillService.cleanupAll()
        manager.stop(plugin.server.onlinePlayers)
    }

    override fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> =
        command.subcommands()
}
