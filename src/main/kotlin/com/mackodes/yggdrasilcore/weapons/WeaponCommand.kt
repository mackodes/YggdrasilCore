package com.mackodes.yggdrasilcore.weapons

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender

class WeaponCommand(
    private val registry: WeaponRegistry,
    private val messages: MessageService,
) {
    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = listOf(
        Commands.literal("weapon")
            .then(
                Commands.literal("list")
                    .requires { it.sender.hasPermission(PERM_LIST) }
                    .executes { ctx ->
                        listWeapons(ctx.source.sender)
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
                                Commands.argument("weaponId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveWeapon(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "weaponId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 16))
                                            .executes { ctx ->
                                                giveWeapon(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "weaponId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            )
    )

    private fun listWeapons(sender: CommandSender) {
        val all = registry.all()
        if (all.isEmpty()) {
            messages.send(sender, "weapons.list-empty")
            return
        }
        messages.send(sender, "weapons.list-header")
        all.forEach { w ->
            val plain = w.displayName.replace(Regex("<[^>]+>"), "").ifBlank { w.id }
            messages.send(
                sender,
                "weapons.list-entry",
                MessageService.placeholder("id", w.id),
                MessageService.placeholder("weapon", plain),
                MessageService.placeholder("subtitle", w.subtitle),
            )
        }
    }

    private fun giveWeapon(sender: CommandSender, targetName: String, weaponId: String, amount: Int) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(sender, "races.player-not-found", MessageService.placeholder("player", targetName))
            return
        }
        val def = registry.get(weaponId)
        if (def == null) {
            messages.send(sender, "weapons.not-found", MessageService.placeholder("id", weaponId))
            return
        }
        val item = registry.createItem(def, amount)
        val overflow = target.inventory.addItem(item)
        overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        val plain = def.displayName.replace(Regex("<[^>]+>"), "").ifBlank { def.id }
        messages.send(
            sender,
            "weapons.given",
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("weapon", plain),
            MessageService.placeholder("player", target.name),
        )
    }

    companion object {
        const val PERM_LIST = "yggdrasilcore.weapon.list"
        const val PERM_ADMIN_GIVE = "yggdrasilcore.admin.weapon.give"
    }
}
