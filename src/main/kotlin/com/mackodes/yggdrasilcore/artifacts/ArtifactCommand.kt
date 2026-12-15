package com.mackodes.yggdrasilcore.artifacts

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender

class ArtifactCommand(
    private val registry: ArtifactRegistry,
    private val messages: MessageService,
) {
    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = listOf(
        Commands.literal("artifact")
            .then(
                Commands.literal("list")
                    .requires { it.sender.hasPermission(PERM_LIST) }
                    .executes { ctx ->
                        listArtifacts(ctx.source.sender)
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
                                Commands.argument("artifactId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveArtifact(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "artifactId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 16))
                                            .executes { ctx ->
                                                giveArtifact(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "artifactId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            ),
    )

    private fun listArtifacts(sender: CommandSender) {
        messages.send(sender, "artifacts.list-header")
        registry.all().forEach { def ->
            val plain = def.displayName.replace(Regex("<[^>]+>"), "").ifBlank { def.id }
            messages.send(
                sender,
                "artifacts.list-entry",
                MessageService.placeholder("id", def.id),
                MessageService.placeholder("artifact", plain),
                MessageService.placeholder("subtitle", def.subtitle),
            )
        }
    }

    private fun giveArtifact(sender: CommandSender, targetName: String, artifactId: String, amount: Int) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(sender, "races.player-not-found", MessageService.placeholder("player", targetName))
            return
        }
        val def = registry.get(artifactId)
        if (def == null) {
            messages.send(sender, "artifacts.not-found", MessageService.placeholder("id", artifactId))
            return
        }
        repeat(amount) {
            val overflow = target.inventory.addItem(registry.createItem(def, 1))
            overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        }
        val plain = def.displayName.replace(Regex("<[^>]+>"), "").ifBlank { def.id }
        messages.send(
            sender,
            "artifacts.given",
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("artifact", plain),
            MessageService.placeholder("player", target.name),
        )
    }

    companion object {
        const val PERM_LIST = "yggdrasilcore.artifact.list"
        const val PERM_ADMIN_GIVE = "yggdrasilcore.admin.artifact.give"
    }
}
