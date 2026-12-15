package com.mackodes.yggdrasilcore.core.command

import com.mackodes.yggdrasilcore.YggdrasilCorePlugin
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.ui.ItemCatalogMenu
import com.mojang.brigadier.Command
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import org.bukkit.entity.Player

class RootCommandRegistrar(
    private val plugin: YggdrasilCorePlugin,
) {
    fun register() {
        plugin.lifecycleManager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            val root = buildRootTree()
            event.registrar().register(
                root.build(),
                "YggdrasilCore administration and gameplay commands",
                listOf("ygg", "yg"),
            )
            plugin.moduleRegistry.allModules().forEach { module ->
                module.rootCommands().forEach { (cmd, description) ->
                    event.registrar().register(cmd.build(), description)
                }
            }
        }
    }

    private fun buildRootTree(): LiteralArgumentBuilder<CommandSourceStack> {
        val root = Commands.literal("yggdrasil")
            .then(
                Commands.literal("reload")
                    .requires { it.sender.hasPermission(PERM_RELOAD) }
                    .executes { ctx ->
                        val sender = ctx.source.sender
                        val start = System.currentTimeMillis()
                        runCatching { plugin.reloadPlugin() }
                            .onSuccess { reloadedCount ->
                                val elapsed = System.currentTimeMillis() - start
                                plugin.messages.send(
                                    sender,
                                    "general.reload-success",
                                    MessageService.placeholder("modules", reloadedCount.toString()),
                                    MessageService.placeholder("time", elapsed.toString()),
                                )
                            }
                            .onFailure { ex ->
                                plugin.messages.send(
                                    sender,
                                    "general.reload-failed",
                                    MessageService.placeholder("error", ex.message ?: ex.javaClass.simpleName),
                                )
                            }
                        Command.SINGLE_SUCCESS
                    }
            )
            .then(
                Commands.literal("status")
                    .requires { it.sender.hasPermission(PERM_STATUS) }
                    .executes { ctx ->
                        val sender = ctx.source.sender
                        plugin.messages.send(
                            sender,
                            "general.status-header",
                            MessageService.placeholder("version", plugin.pluginMeta.version),
                            MessageService.placeholder("database", plugin.databaseManager.dialect.name),
                        )
                        plugin.moduleRegistry.allModules().forEach { module ->
                            val stateKey = if (plugin.moduleRegistry.isActive(module.id)) {
                                "general.state-enabled"
                            } else {
                                "general.state-disabled"
                            }
                            plugin.messages.sendRaw(
                                sender,
                                "general.status-module-line",
                                MessageService.placeholder("module", module.displayName),
                                MessageService.componentPlaceholder("state", plugin.messages.component(stateKey)),
                            )
                        }
                        val hooks = plugin.hooks.activeHookNames().joinToString(", ").ifEmpty { "None" }
                        plugin.messages.sendRaw(
                            sender,
                            "general.status-hooks-line",
                            MessageService.placeholder("hooks", hooks),
                        )
                        Command.SINGLE_SUCCESS
                    }
            )
            .then(
                Commands.literal("items")
                    .requires { it.sender.hasPermission(PERM_ITEMS) }
                    .executes { ctx ->
                        val sender = ctx.source.sender
                        val player = sender as? Player
                        if (player == null) {
                            plugin.messages.send(sender, "general.player-only")
                        } else {
                            ItemCatalogMenu.open(
                                player = player,
                                itemGrantRegistry = plugin.itemGrantRegistry,
                                menuManager = plugin.menuManager,
                                messages = plugin.messages,
                            )
                        }
                        Command.SINGLE_SUCCESS
                    }
            )

        plugin.moduleRegistry.allModules().forEach { module ->
            module.subcommands().forEach { sub ->
                root.then(sub)
            }
        }
        return root
    }

    companion object {
        const val PERM_RELOAD = "yggdrasilcore.admin.reload"
        const val PERM_STATUS = "yggdrasilcore.admin.status"
        const val PERM_ITEMS = "yggdrasilcore.admin.items"
    }
}
