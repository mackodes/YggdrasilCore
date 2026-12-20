package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import kotlin.math.roundToInt

class BossCommand(
    private val registry: BossRegistry,
    private val manager: BossManager,
    private val messages: MessageService,
) {
    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = listOf(
        Commands.literal("boss")
            .then(
                Commands.literal("list")
                    .requires { it.sender.hasPermission(PERM_LIST) }
                    .executes { ctx ->
                        listBosses(ctx.source.sender)
                        Command.SINGLE_SUCCESS
                    },
            )
            .then(
                Commands.literal("spawn")
                    .requires { it.sender.hasPermission(PERM_ADMIN_SPAWN) }
                    .then(
                        Commands.argument("bossId", StringArgumentType.word())
                            .suggests { _, builder ->
                                registry.all().forEach { builder.suggest(it.id) }
                                builder.buildFuture()
                            }
                            .executes { ctx ->
                                spawnBoss(ctx.source.sender, StringArgumentType.getString(ctx, "bossId"))
                                Command.SINGLE_SUCCESS
                            },
                    ),
            )
            .then(
                Commands.literal("killall")
                    .requires { it.sender.hasPermission(PERM_ADMIN_MANAGE) }
                    .executes { ctx ->
                        val (killed, orphans) = manager.killAll()
                        messages.send(
                            ctx.source.sender,
                            "bosses.killed-all",
                            MessageService.placeholder("count", killed.toString()),
                            MessageService.placeholder("orphans", orphans.toString()),
                        )
                        Command.SINGLE_SUCCESS
                    },
            ),
    )

    private fun listBosses(sender: CommandSender) {
        messages.send(sender, "bosses.list-header")
        registry.all().forEach { boss ->
            val status = if (boss.enabled) "Enabled" else "Disabled"
            messages.send(
                sender,
                "bosses.list-entry",
                MessageService.placeholder("id", boss.id),
                MessageService.placeholder("boss", boss.plainName),
                MessageService.placeholder("subtitle", boss.subtitle),
                MessageService.placeholder("hp", boss.maxHealth.roundToInt().toString()),
                MessageService.placeholder("status", status),
            )
        }
    }

    private fun spawnBoss(sender: CommandSender, bossId: String) {
        val player = sender as? Player
        if (player == null) {
            messages.send(sender, "general.player-only")
            return
        }
        val def = registry.get(bossId)
        if (def == null) {
            messages.send(player, "bosses.not-found", MessageService.placeholder("id", bossId))
            return
        }
        when (val result = manager.spawn(def, player.location)) {
            is BossSpawnResult.Success -> {
                messages.send(
                    player,
                    "bosses.spawned",
                    MessageService.placeholder("boss", def.plainName),
                    MessageService.placeholder("subtitle", def.subtitle),
                )
            }
            BossSpawnResult.Disabled -> {
                messages.send(player, "bosses.disabled", MessageService.placeholder("boss", def.plainName))
            }
            is BossSpawnResult.CapReached -> {
                messages.send(
                    player,
                    "bosses.cap-reached",
                    MessageService.placeholder("active", result.active.toString()),
                    MessageService.placeholder("max", result.max.toString()),
                )
            }
            BossSpawnResult.InvalidLocation -> {
                messages.send(player, "general.player-only")
            }
        }
    }

    companion object {
        const val PERM_LIST = "yggdrasilcore.boss.list"
        const val PERM_ADMIN_SPAWN = "yggdrasilcore.admin.boss.spawn"
        const val PERM_ADMIN_MANAGE = "yggdrasilcore.admin.boss.manage"
    }
}
