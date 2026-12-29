package com.mackodes.yggdrasilcore.weapons

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.core.module.FeatureModule
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.Material
import org.bukkit.event.HandlerList

class WeaponsModule(
    private val plugin: YggdrasilCorePlugin,
) : FeatureModule {
    override val id: String = "weapons"
    override val displayName: String = "Norse Weapons"

    val registry = WeaponRegistry(
        configManager = plugin.configManager,
        keys = plugin.keys,
        messages = plugin.messages,
        itemModelProvider = plugin.itemModelProvider,
        logger = plugin.logger,
    )

    private val smithingManager = WeaponSmithingManager(
        plugin = plugin,
        registry = registry,
        keys = plugin.keys,
        templateMaterialResolver = { materialId -> resolveTemplateMaterial(materialId) },
    )

    private val listener = WeaponListener(registry, plugin.keys)
    private val command = WeaponCommand(registry, plugin.messages)
    private val registeredItemKeys = mutableListOf<String>()

    override fun enable() {
        registry.reload()
        registerGrants()
        smithingManager.registerRecipes()
        plugin.server.pluginManager.registerEvents(listener, plugin)
        plugin.server.pluginManager.registerEvents(smithingManager, plugin)
    }

    override fun reload() {
        unregisterGrants()
        registry.reload()
        registerGrants()
        smithingManager.registerRecipes()
    }

    override fun disable() {
        HandlerList.unregisterAll(listener)
        HandlerList.unregisterAll(smithingManager)
        smithingManager.unregisterRecipes()
        listener.clearAll()
        unregisterGrants()
    }

    override fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> =
        command.subcommands()

    private fun resolveTemplateMaterial(materialId: String): Material? {
        val fromVaults = plugin.vaultsModule?.registry?.getMaterial(materialId)?.material
        if (fromVaults != null) return fromVaults
        return when (materialId.lowercase()) {
            "runic_smithing_template" -> Material.SPIRE_ARMOR_TRIM_SMITHING_TEMPLATE
            "asgardian_smithing_template" -> Material.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE
            else -> Material.matchMaterial(materialId.uppercase())
        }
    }

    private fun registerGrants() {
        registeredItemKeys.clear()
        registry.all().forEach { def ->
            val key = "$ITEM_GRANT_PREFIX${def.id}"
            registeredItemKeys += key
            plugin.itemGrantRegistry.register(key) { _, amount ->
                registry.createItem(def, amount)
            }
        }
    }

    private fun unregisterGrants() {
        registeredItemKeys.forEach { plugin.itemGrantRegistry.unregister(it) }
        registeredItemKeys.clear()
    }

    companion object {
        const val ITEM_GRANT_PREFIX = "weapon_"
    }
}
