package com.mackodes.yggdrasilcore.armors

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender

class ArmorCommand(
    private val registry: ArmorRegistry,
    private val messages: MessageService,
) {
    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = listOf(
        Commands.literal("armor")
            .then(
                Commands.literal("list")
                    .requires { it.sender.hasPermission(PERM_LIST) }
                    .executes { ctx ->
                        listArmors(ctx.source.sender)
                        Command.SINGLE_SUCCESS
                    }
            )
            .then(
                Commands.literal("give")
                    .requires { it.sender.hasPermission(PERM_ADMIN_GIVE) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("armorId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveArmor(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "armorId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 16))
                                            .executes { ctx ->
                                                giveArmor(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "armorId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            ),
    )

    private fun listArmors(sender: CommandSender) {
        messages.send(sender, "armors.list-header")
        registry.all().forEach { def ->
            val setLabel = registry.getSet(def.setId)?.plainName ?: def.setId
            messages.send(
                sender,
                "armors.list-entry",
                MessageService.placeholder("id", def.id),
                MessageService.placeholder("armor", def.plainName),
                MessageService.placeholder("set", setLabel),
            )
        }
    }

    private fun giveArmor(sender: CommandSender, targetName: String, armorId: String, amount: Int) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(sender, "races.player-not-found", MessageService.placeholder("player", targetName))
            return
        }
        val def = registry.get(armorId)
        if (def == null) {
            messages.send(sender, "armors.not-found", MessageService.placeholder("id", armorId))
            return
        }
        repeat(amount) {
            val overflow = target.inventory.addItem(registry.createItem(def, 1))
            overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        }
        messages.send(
            sender,
            "armors.given",
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("armor", def.plainName),
            MessageService.placeholder("player", target.name),
        )
    }

    companion object {
        const val PERM_LIST = "yggdrasilcore.armor.list"
        const val PERM_ADMIN_GIVE = "yggdrasilcore.admin.armor.give"
    }
}
