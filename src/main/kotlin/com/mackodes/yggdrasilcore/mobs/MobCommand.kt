package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import java.util.concurrent.ThreadLocalRandom

class MobCommand(
    private val registry: MobRegistry,
    private val manager: MobManager,
    private val messages: MessageService,
) {
    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = listOf(
        Commands.literal("mob")
            .then(
                Commands.literal("list")
                    .requires { it.sender.hasPermission(PERM_LIST) }
                    .executes { ctx ->
                        listMobs(ctx.source.sender)
                        Command.SINGLE_SUCCESS
                    },
            )
            .then(
                Commands.literal("stats")
                    .requires { it.sender.hasPermission(PERM_ADMIN_MANAGE) }
                    .executes { ctx ->
                        showRangeAndStats(ctx.source.sender)
                        Command.SINGLE_SUCCESS
                    },
            )
            .then(
                Commands.literal("range")
                    .requires { it.sender.hasPermission(PERM_ADMIN_MANAGE) }
                    .executes { ctx ->
                        showRangeAndStats(ctx.source.sender)
                        Command.SINGLE_SUCCESS
                    }
                    .then(
                        Commands.argument("min", IntegerArgumentType.integer(1, 100))
                            .then(
                                Commands.argument("max", IntegerArgumentType.integer(1, 100))
                                    .executes { ctx ->
                                        val min = IntegerArgumentType.getInteger(ctx, "min")
                                        val max = IntegerArgumentType.getInteger(ctx, "max")
                                        if (min > max) {
                                            messages.send(ctx.source.sender, "mobs.range-invalid")
                                            return@executes Command.SINGLE_SUCCESS
                                        }
                                        manager.setLevelRange(min, max)
                                        showRangeAndStats(ctx.source.sender)
                                        Command.SINGLE_SUCCESS
                                    },
                            ),
                    ),
            )
            .then(
                Commands.literal("scaling")
                    .requires { it.sender.hasPermission(PERM_ADMIN_MANAGE) }
                    .then(
                        Commands.literal("on")
                            .executes { ctx ->
                                manager.setScalingEnabled(true)
                                messages.send(ctx.source.sender, "mobs.scaling-toggled", MessageService.placeholder("state", "Enabled"))
                                Command.SINGLE_SUCCESS
                            },
                    )
                    .then(
                        Commands.literal("off")
                            .executes { ctx ->
                                manager.setScalingEnabled(false)
                                messages.send(ctx.source.sender, "mobs.scaling-toggled", MessageService.placeholder("state", "Disabled"))
                                Command.SINGLE_SUCCESS
                            },
                    ),
            )
            .then(
                Commands.literal("spawn")
                    .requires { it.sender.hasPermission(PERM_ADMIN_SPAWN) }
                    .then(
                        Commands.argument("mobId", StringArgumentType.word())
                            .suggests { _, builder ->
                                registry.all().forEach { builder.suggest(it.id) }
                                builder.buildFuture()
                            }
                            .executes { ctx ->
                                val rolled = MobScalingFormula.rollLevel(registry.settings, ThreadLocalRandom.current())
                                spawnMob(ctx.source.sender, StringArgumentType.getString(ctx, "mobId"), rolled)
                                Command.SINGLE_SUCCESS
                            }
                            .then(
                                Commands.argument("level", IntegerArgumentType.integer(1, 100))
                                    .executes { ctx ->
                                        spawnMob(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "mobId"),
                                            IntegerArgumentType.getInteger(ctx, "level"),
                                        )
                                        Command.SINGLE_SUCCESS
                                    },
                            ),
                    ),
            )
            .then(
                Commands.literal("clear")
                    .requires { it.sender.hasPermission(PERM_ADMIN_MANAGE) }
                    .executes { ctx ->
                        val removed = manager.clearAllElites()
                        messages.send(
                            ctx.source.sender,
                            "mobs.cleared",
                            MessageService.placeholder("count", removed.toString()),
                        )
                        Command.SINGLE_SUCCESS
                    },
            ),
    )

    private fun listMobs(sender: CommandSender) {
        messages.send(sender, "mobs.list-header")
        registry.all().forEach { mob ->
            val status = if (mob.enabled) "Enabled" else "Disabled"
            messages.send(
                sender,
                "mobs.list-entry",
                MessageService.placeholder("id", mob.id),
                MessageService.placeholder("mob", mob.plainName),
                MessageService.placeholder("unlock", mob.minUnlockLevel.toString()),
                MessageService.placeholder("status", status),
            )
        }
    }

    private fun showRangeAndStats(sender: CommandSender) {
        val s = registry.settings
        messages.send(
            sender,
            "mobs.range-view",
            MessageService.placeholder("min", s.minLevel.toString()),
            MessageService.placeholder("max", s.maxLevel.toString()),
            MessageService.placeholder("scaling", if (s.scalingEnabled) "Enabled" else "Disabled"),
            MessageService.placeholder("active", manager.activeEliteCount().toString()),
            MessageService.placeholder("cap", s.maxActiveNorseMobs.toString()),
        )
    }

    private fun spawnMob(sender: CommandSender, mobId: String, level: Int) {
        val player = sender as? Player
        if (player == null) {
            messages.send(sender, "general.player-only")
            return
        }
        val def = registry.get(mobId)
        if (def == null) {
            messages.send(player, "mobs.not-found", MessageService.placeholder("id", mobId))
            return
        }
        if (!def.enabled) {
            messages.send(player, "mobs.disabled", MessageService.placeholder("mob", def.plainName))
            return
        }
        manager.spawnNorseElite(def, player.location, level)
        messages.send(
            player,
            "mobs.spawned",
            MessageService.placeholder("level", level.toString()),
            MessageService.placeholder("mob", def.plainName),
        )
    }

    companion object {
        const val PERM_LIST = "yggdrasilcore.mob.list"
        const val PERM_ADMIN_SPAWN = "yggdrasilcore.admin.mob.spawn"
        const val PERM_ADMIN_MANAGE = "yggdrasilcore.admin.mob.manage"
    }
}
