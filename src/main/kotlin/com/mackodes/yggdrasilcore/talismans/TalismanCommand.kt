package com.mackodes.yggdrasilcore.talismans

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender

class TalismanCommand(
    private val registry: TalismanRegistry,
    private val manager: TalismanManager,
    private val messages: MessageService,
) {
    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = listOf(
        Commands.literal("talisman")
            .then(
                Commands.literal("list")
                    .requires { it.sender.hasPermission(PERM_LIST) }
                    .executes { ctx ->
                        listTalismans(ctx.source.sender)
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
                                Commands.argument("talismanId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveTalisman(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "talismanId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                            .executes { ctx ->
                                                giveTalisman(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "talismanId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            ),
    )

    private fun listTalismans(sender: CommandSender) {
        messages.send(sender, "talismans.list-header")
        registry.all().forEach { def ->
            val plain = def.displayName.replace(Regex("<[^>]+>"), "").ifBlank { def.id }
            messages.send(
                sender,
                "talismans.list-entry",
                MessageService.placeholder("id", def.id),
                MessageService.placeholder("talisman", plain),
                MessageService.placeholder("subtitle", def.subtitle),
            )
        }
    }

    private fun giveTalisman(sender: CommandSender, targetName: String, talismanId: String, amount: Int) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(sender, "races.player-not-found", MessageService.placeholder("player", targetName))
            return
        }
        val def = registry.get(talismanId)
        if (def == null) {
            messages.send(sender, "talismans.not-found", MessageService.placeholder("id", talismanId))
            return
        }
        repeat(amount) {
            val overflow = target.inventory.addItem(manager.createTalismanItem(def, 1))
            overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        }
        val plain = def.displayName.replace(Regex("<[^>]+>"), "").ifBlank { def.id }
        messages.send(
            sender,
            "talismans.given",
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("talisman", plain),
            MessageService.placeholder("player", target.name),
        )
    }

    companion object {
        const val PERM_LIST = "yggdrasilcore.talisman.list"
        const val PERM_ADMIN_GIVE = "yggdrasilcore.admin.talisman.give"
    }
}
