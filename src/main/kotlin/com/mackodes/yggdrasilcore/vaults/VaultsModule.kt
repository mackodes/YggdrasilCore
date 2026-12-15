package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.core.module.FeatureModule
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.event.HandlerList

class VaultsModule(
    private val plugin: YggdrasilCorePlugin,
) : FeatureModule {
    override val id: String = "vaults"
    override val displayName: String = "Jarl's Vaults"

    val registry = VaultRegistry(
        configManager = plugin.configManager,
        keys = plugin.keys,
        messages = plugin.messages,
        itemModelProvider = plugin.itemModelProvider,
        logger = plugin.logger,
    )
    val locations = VaultLocationStore(
        plugin = plugin,
        registry = registry,
        messages = plugin.messages,
        logger = plugin.logger,
    )
    val manager = VaultManager(
        registry = registry,
        profileCache = plugin.profileCache,
        bonusService = plugin.bonusService,
        itemGrantRegistry = plugin.itemGrantRegistry,
        profileSections = plugin.profileSections,
        menuManager = plugin.menuManager,
        messages = plugin.messages,
        hooks = plugin.hooks,
    )
    private val listener = VaultListener(registry, manager, locations)
    private val lootDropListener = VaultLootDropListener(registry, plugin.itemGrantRegistry)
    private val recipeManager = VaultRecipeManager(plugin, registry)
    private val command = VaultCommand(registry, manager, locations, plugin.messages)

    override fun enable() {
        registry.reload()
        locations.load()
        manager.start()
        recipeManager.registerRecipes()
        plugin.server.pluginManager.registerEvents(listener, plugin)
        plugin.server.pluginManager.registerEvents(lootDropListener, plugin)
        plugin.server.pluginManager.registerEvents(recipeManager, plugin)
        locations.startVisuals()
    }

    override fun reload() {
        registry.reload()
        locations.load()
        manager.reload()
        recipeManager.registerRecipes()
        locations.refreshHolograms()
    }

    override fun disable() {
        locations.stopVisuals()
        recipeManager.unregisterRecipes()
        HandlerList.unregisterAll(listener)
        HandlerList.unregisterAll(lootDropListener)
        HandlerList.unregisterAll(recipeManager)
        manager.stop()
    }

    override fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> =
        command.subcommands()
}
