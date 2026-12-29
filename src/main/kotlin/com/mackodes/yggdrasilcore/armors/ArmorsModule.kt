package com.mackodes.yggdrasilcore.armors

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.core.module.FeatureModule
import com.mackodes.yggdrasilcore.races.RaceTier
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.Material
import org.bukkit.event.HandlerList

class ArmorsModule(
    private val plugin: YggdrasilCorePlugin,
) : FeatureModule {
    override val id: String = "armors"
    override val displayName: String = "Norse Armors"

    val registry = ArmorRegistry(
        configManager = plugin.configManager,
        keys = plugin.keys,
        messages = plugin.messages,
        itemModelProvider = plugin.itemModelProvider,
        logger = plugin.logger,
    )

    val manager = ArmorManager(
        registry = registry,
        bonusService = plugin.bonusService,
        profileSections = plugin.profileSections,
        messages = plugin.messages,
        isMasterTierCheck = { playerId ->
            val races = plugin.racesModule
            races == null || races.manager.getPlayerTier(playerId) >= RaceTier.MASTER
        },
    )

    private val smithingManager = ArmorSmithingManager(
        plugin = plugin,
        registry = registry,
        keys = plugin.keys,
        templateRuneMaterialResolver = { materialId -> resolveVaultAdditionMaterial(materialId) },
    )

    private val listener = ArmorListener(
        plugin = plugin,
        registry = registry,
        manager = manager,
        messages = plugin.messages,
    )

    private val command = ArmorCommand(registry, plugin.messages)
    private val registeredItemKeys = mutableListOf<String>()

    override fun enable() {
        registry.reload()
        manager.start()
        registerGrants()
        smithingManager.registerRecipes()
        plugin.server.pluginManager.registerEvents(listener, plugin)
        plugin.server.pluginManager.registerEvents(smithingManager, plugin)

        plugin.racesModule?.let { races ->
            races.skillService.registerSkillCastListener(HOOK_KEY) { player ->
                manager.onActiveSkillCast(player)
            }
            races.manager.registerTierChangeListener(HOOK_KEY) { player ->
                manager.enforceEquipmentRequirements(player)
            }
        }

        plugin.server.onlinePlayers.forEach { manager.enforceEquipmentRequirements(it) }
    }

    override fun reload() {
        unregisterGrants()
        registry.reload()
        registerGrants()
        smithingManager.registerRecipes()
        plugin.server.onlinePlayers.forEach { manager.enforceEquipmentRequirements(it) }
    }

    override fun disable() {
        plugin.racesModule?.let { races ->
            races.skillService.unregisterSkillCastListener(HOOK_KEY)
            races.manager.unregisterTierChangeListener(HOOK_KEY)
        }
        HandlerList.unregisterAll(listener)
        HandlerList.unregisterAll(smithingManager)
        smithingManager.unregisterRecipes()
        manager.stop()
        unregisterGrants()
    }

    override fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> =
        command.subcommands()

    private fun resolveVaultAdditionMaterial(materialId: String): Material? {
        val fromVaults = plugin.vaultsModule?.registry?.getMaterial(materialId)?.material
        if (fromVaults != null) return fromVaults
        return when (materialId.lowercase()) {
            "jarl_key_rune" -> Material.ECHO_SHARD
            "odin_key_rune" -> Material.NETHER_STAR
            "runic_key_shard" -> Material.PRISMARINE_CRYSTALS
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
        const val ITEM_GRANT_PREFIX = "armor_"
        private const val HOOK_KEY = "armors"
    }
}
