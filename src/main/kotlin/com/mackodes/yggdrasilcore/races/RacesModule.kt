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
        configManager = plugin.configManager,
        registry = registry,
        profileCache = plugin.profileCache,
        keys = plugin.keys,
        messages = plugin.messages,
        itemModelProvider = plugin.itemModelProvider,
        bonusService = plugin.bonusService,
        itemGrantRegistry = plugin.itemGrantRegistry,
        hooks = plugin.hooks,
        doubleJumpService = plugin.doubleJumpService,
    )
    val skillService = RaceSkillService(
        plugin = plugin,
        raceManager = manager,
        profileCache = plugin.profileCache,
        messages = plugin.messages,
        hooks = plugin.hooks,
        bonusService = plugin.bonusService,
        keys = plugin.keys,
    )

    val selectionUi = RaceSelectionUi(
        plugin = plugin,
        registry = registry,
        raceManager = manager,
        profileSections = plugin.profileSections,
        itemModelProvider = plugin.itemModelProvider,
        menuManager = plugin.menuManager,
        messages = plugin.messages,
        hooks = plugin.hooks,
    )

    private val auraTask = RaceAuraTask(plugin, manager, skillService)
    private val listener = RaceListener(
        plugin = plugin,
        registry = registry,
        raceManager = manager,
        skillService = skillService,
        selectionUi = selectionUi,
        messages = plugin.messages,
        hooks = plugin.hooks,
        keys = plugin.keys,
    )
    private val overheadIndicator = RaceOverheadIndicator(
        plugin = plugin,
        registry = registry,
        raceManager = manager,
        keys = plugin.keys,
        messages = plugin.messages,
        hooks = plugin.hooks,
    )
    private val command = RaceCommand(
        registry = registry,
        raceManager = manager,
        skillService = skillService,
        selectionUi = selectionUi,
        messages = plugin.messages,
        overheadIndicator = overheadIndicator,
    )
    private val recipeManager = RaceRecipeManager(plugin, registry, manager)

    override fun enable() {
        registry.reload()
        manager.start()
        recipeManager.registerRecipes()
        plugin.hooks.auth.registerAuthCallback { player ->
            listener.onPlayerAuthenticated(player)
        }
        plugin.server.pluginManager.registerEvents(listener, plugin)
        plugin.server.pluginManager.registerEvents(recipeManager, plugin)
        plugin.server.pluginManager.registerEvents(overheadIndicator, plugin)
        skillService.start()
        auraTask.start()
        overheadIndicator.start()
        plugin.server.onlinePlayers.forEach { manager.applyBaseModifiers(it) }
    }

    override fun reload() {
        registry.reload()
        recipeManager.registerRecipes()
        overheadIndicator.refreshAll()
        plugin.server.onlinePlayers.forEach { manager.applyBaseModifiers(it) }
    }

    override fun disable() {
        auraTask.stop()
        skillService.stop()
        overheadIndicator.stop()
        recipeManager.unregisterRecipes()
        HandlerList.unregisterAll(overheadIndicator)
        HandlerList.unregisterAll(listener)
        HandlerList.unregisterAll(recipeManager)
        listener.clearSessionState()
        manager.stop(plugin.server.onlinePlayers)
    }

    override fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> =
        command.subcommands()

    override fun rootCommands(): List<Pair<LiteralArgumentBuilder<CommandSourceStack>, String>> =
        command.rootCommands()
}
