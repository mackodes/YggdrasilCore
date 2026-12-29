package com.mackodes.yggdrasilcore.artifacts

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.artifacts.ability.MeleeArtifactHandler
import com.mackodes.yggdrasilcore.artifacts.ability.ProjectileArtifactHandler
import com.mackodes.yggdrasilcore.artifacts.ability.RangedAndShieldHandler
import com.mackodes.yggdrasilcore.artifacts.ability.TyrfingCurseTracker
import com.mackodes.yggdrasilcore.core.module.FeatureModule
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import org.bukkit.event.HandlerList

class ArtifactsModule(
    private val plugin: YggdrasilCorePlugin,
) : FeatureModule {
    override val id: String = "artifacts"
    override val displayName: String = "Mythic Artifacts"

    val registry = ArtifactRegistry(
        configManager = plugin.configManager,
        keys = plugin.keys,
        messages = plugin.messages,
        itemModelProvider = plugin.itemModelProvider,
        logger = plugin.logger,
    )
    private val cooldowns = ArtifactCooldownManager()
    private val projectiles = ProjectileArtifactHandler(
        plugin = plugin,
        cooldowns = cooldowns,
        itemModelProvider = plugin.itemModelProvider,
        messages = plugin.messages,
    )
    private val isHostileTarget: (org.bukkit.entity.Player, org.bukkit.entity.LivingEntity) -> Boolean = { player, entity ->
        plugin.racesModule?.skillService?.isHostileTarget(player, entity) ?: true
    }
    private val melee = MeleeArtifactHandler(
        plugin = plugin,
        registry = registry,
        cooldowns = cooldowns,
        bossEntityTag = plugin.bossEntityTag,
        keys = plugin.keys,
        messages = plugin.messages,
        isHostileTarget = isHostileTarget,
    )
    private val rangedAndShield = RangedAndShieldHandler(
        registry = registry,
        cooldowns = cooldowns,
        keys = plugin.keys,
        messages = plugin.messages,
        isHostileTarget = isHostileTarget,
    )
    private val tyrfing = TyrfingCurseTracker(plugin, registry, plugin.messages)
    private val listener = ArtifactListener(
        plugin = plugin,
        registry = registry,
        cooldowns = cooldowns,
        projectiles = projectiles,
        melee = melee,
        rangedAndShield = rangedAndShield,
        tyrfing = tyrfing,
        isHostileTarget = isHostileTarget,
    )
    private val command = ArtifactCommand(registry, plugin.messages)
    private val registeredItemKeys = mutableListOf<String>()

    override fun enable() {
        registry.reload()
        registerGrants()
        plugin.server.pluginManager.registerEvents(listener, plugin)
        melee.start()
        tyrfing.start()
    }

    override fun reload() {
        unregisterGrants()
        registry.reload()
        registerGrants()
    }

    override fun disable() {
        HandlerList.unregisterAll(listener)
        tyrfing.stop()
        melee.stop()
        projectiles.cleanupAll()
        rangedAndShield.clearAll()
        cooldowns.clearAll()
        unregisterGrants()
    }

    override fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> =
        command.subcommands()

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
        const val ITEM_GRANT_PREFIX = "artifact_"
    }
}
