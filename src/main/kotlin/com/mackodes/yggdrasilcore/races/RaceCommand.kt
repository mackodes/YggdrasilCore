package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.BoolArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.Bukkit
import org.bukkit.entity.Player

class RaceCommand(
    private val registry: RaceRegistry,
    private val raceManager: RaceManager,
    private val skillService: RaceSkillService,
    private val selectionUi: RaceSelectionUi,
    private val messages: MessageService,
) {
    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = listOf(
        buildRaceBranch(),
        buildProfileBranch(),
        buildSkillBranch(),
    )

    private fun buildProfileBranch(): LiteralArgumentBuilder<CommandSourceStack> =
        Commands.literal("profile")
            .requires { it.sender.hasPermission(PERM_INFO) }
            .executes { ctx ->
                val player = ctx.source.sender as? Player
                if (player == null) {
                    messages.send(ctx.source.sender, "general.player-only")
                } else {
                    selectionUi.openProfile(player, player)
                }
                Command.SINGLE_SUCCESS
            }

    private fun buildSkillBranch(): LiteralArgumentBuilder<CommandSourceStack> =
        Commands.literal("skill")
            .requires { it.sender.hasPermission(PERM_SKILL) }
            .executes { ctx ->
                val player = ctx.source.sender as? Player
                if (player == null) {
                    messages.send(ctx.source.sender, "general.player-only")
                } else {
                    skillService.trigger(player)
                }
                Command.SINGLE_SUCCESS
            }

    private fun buildRaceBranch(): LiteralArgumentBuilder<CommandSourceStack> =
        Commands.literal("race")
            .then(
                Commands.literal("select")
                    .requires { it.sender.hasPermission(PERM_SELECT) }
                    .executes { ctx ->
                        val player = ctx.source.sender as? Player
                        if (player == null) {
                            messages.send(ctx.source.sender, "general.player-only")
                            return@executes Command.SINGLE_SUCCESS
                        }
                        val current = raceManager.getPlayerRace(player.uniqueId)
                        if (current != null) {
                            messages.send(
                                player,
                                "races.already-chosen",
                                MessageService.placeholder("race", stripDisplay(current.displayName, current.id)),
                            )
                        } else {
                            selectionUi.open(player, isRebirth = false)
                        }
                        Command.SINGLE_SUCCESS
                    }
            )
            .then(
                Commands.literal("info")
                    .requires { it.sender.hasPermission(PERM_INFO) }
                    .executes { ctx ->
                        val player = ctx.source.sender as? Player
                        if (player == null) {
                            messages.send(ctx.source.sender, "general.player-only")
                        } else {
                            selectionUi.openProfile(player, player)
                        }
                        Command.SINGLE_SUCCESS
                    }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .requires { it.sender.hasPermission(PERM_INFO_OTHERS) }
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .executes { ctx ->
                                val targetName = StringArgumentType.getString(ctx, "target")
                                val target = Bukkit.getPlayerExact(targetName)
                                if (target == null) {
                                    messages.send(
                                        ctx.source.sender,
                                        "races.player-not-found",
                                        MessageService.placeholder("player", targetName),
                                    )
                                } else {
                                    val viewer = ctx.source.sender as? Player
                                    if (viewer != null) {
                                        selectionUi.openProfile(viewer, target)
                                    } else {
                                        sendRaceInfo(ctx.source.sender, target)
                                    }
                                }
                                Command.SINGLE_SUCCESS
                            }
                    )
            )
            .then(
                Commands.literal("set")
                    .requires { it.sender.hasPermission(PERM_ADMIN_SET) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("raceId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        val targetName = StringArgumentType.getString(ctx, "target")
                                        val raceId = StringArgumentType.getString(ctx, "raceId")
                                        val target = Bukkit.getPlayerExact(targetName)
                                        if (target == null) {
                                            messages.send(
                                                ctx.source.sender,
                                                "races.player-not-found",
                                                MessageService.placeholder("player", targetName),
                                            )
                                            return@executes Command.SINGLE_SUCCESS
                                        }
                                        val assigned = raceManager.assignRace(target, raceId)
                                        if (assigned == null) {
                                            messages.send(
                                                ctx.source.sender,
                                                "races.not-found",
                                                MessageService.placeholder("id", raceId),
                                            )
                                            return@executes Command.SINGLE_SUCCESS
                                        }
                                        val plainRace = stripDisplay(assigned.displayName, assigned.id)
                                        messages.send(
                                            target,
                                            "races.selected",
                                            MessageService.placeholder("race", plainRace),
                                        )
                                        raceManager.announceBloodlineAcquired(target, assigned, "races.acquired-subtitle")
                                        messages.send(
                                            ctx.source.sender,
                                            "races.admin-set",
                                            MessageService.placeholder("player", target.name),
                                            MessageService.placeholder("race", plainRace),
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                            )
                    )
            )
            .then(
                Commands.literal("reset")
                    .requires { it.sender.hasPermission(PERM_ADMIN_RESET) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .executes { ctx ->
                                resetRace(ctx.source.sender, StringArgumentType.getString(ctx, "target"), openSelect = true)
                                Command.SINGLE_SUCCESS
                            }
                            .then(
                                Commands.argument("openSelect", BoolArgumentType.bool())
                                    .executes { ctx ->
                                        resetRace(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            BoolArgumentType.getBool(ctx, "openSelect"),
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                            )
                    )
            )
            .then(
                Commands.literal("give-draught")
                    .requires { it.sender.hasPermission(PERM_ADMIN_GIVE) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .executes { ctx ->
                                giveDraught(ctx.source.sender, StringArgumentType.getString(ctx, "target"), 1)
                                Command.SINGLE_SUCCESS
                            }
                            .then(
                                Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                    .executes { ctx ->
                                        giveDraught(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            IntegerArgumentType.getInteger(ctx, "amount"),
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                            )
                    )
            )
            .then(
                Commands.literal("suppress")
                    .requires { it.sender.hasPermission(PERM_ADMIN_SUPPRESS) }
                    .executes { ctx ->
                        toggleGlobalSuppression(ctx.source.sender)
                        Command.SINGLE_SUCCESS
                    }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .executes { ctx ->
                                togglePlayerSuppression(ctx.source.sender, StringArgumentType.getString(ctx, "target"))
                                Command.SINGLE_SUCCESS
                            }
                    )
            )

    private fun toggleGlobalSuppression(sender: org.bukkit.command.CommandSender) {
        val online = Bukkit.getOnlinePlayers().toList()
        val previouslySuppressed = online.associate { it.uniqueId to raceManager.isSuppressed(it.uniqueId) }
        val globalSealed = raceManager.toggleGlobalStandardSuppression(online)

        online.forEach { player ->
            val race = raceManager.getPlayerRace(player.uniqueId)
            if (race == null || race.legendary) return@forEach
            val wasSealed = previouslySuppressed[player.uniqueId] == true
            val nowSealed = raceManager.isSuppressed(player.uniqueId)
            if (wasSealed != nowSealed) {
                if (nowSealed) skillService.clearAura(player.uniqueId)
                raceManager.announceNornsDecree(player, nowSealed)
            }
        }

        val key = if (globalSealed) "races.admin-suppress-global-on" else "races.admin-suppress-global-off"
        messages.send(sender, key)
    }

    private fun togglePlayerSuppression(sender: org.bukkit.command.CommandSender, targetName: String) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(
                sender,
                "races.player-not-found",
                MessageService.placeholder("player", targetName),
            )
            return
        }

        val race = raceManager.getPlayerRace(target.uniqueId)
        if (race != null && race.legendary) {
            messages.send(
                sender,
                "races.admin-suppress-legendary-immune",
                MessageService.placeholder("player", target.name),
                MessageService.placeholder("race", stripDisplay(race.displayName, race.id)),
            )
            return
        }

        val wasSealed = raceManager.isSuppressed(target.uniqueId)
        val nowSealed = raceManager.togglePlayerSuppression(target)
        if (nowSealed) {
            skillService.clearAura(target.uniqueId)
        }
        if (wasSealed != nowSealed && race != null) {
            raceManager.announceNornsDecree(target, nowSealed)
        }

        val key = if (nowSealed) "races.admin-suppress-player-on" else "races.admin-suppress-player-off"
        messages.send(
            sender,
            key,
            MessageService.placeholder("player", target.name),
        )
    }

    private fun resetRace(sender: org.bukkit.command.CommandSender, targetName: String, openSelect: Boolean) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(
                sender,
                "races.player-not-found",
                MessageService.placeholder("player", targetName),
            )
            return
        }
        raceManager.resetRace(target)
        messages.send(
            sender,
            "races.admin-reset",
            MessageService.placeholder("player", target.name),
        )
        if (openSelect) {
            selectionUi.open(target, isRebirth = false)
        } else {
            selectionUi.assignRandom(target, isRebirth = false)
        }
    }

    private fun giveDraught(sender: org.bukkit.command.CommandSender, targetName: String, amount: Int) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(
                sender,
                "races.player-not-found",
                MessageService.placeholder("player", targetName),
            )
            return
        }
        repeat(amount) {
            val item = raceManager.createRebirthDraught(1)
            val overflow = target.inventory.addItem(item)
            overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        }
        messages.send(
            sender,
            "races.draught-given",
            MessageService.placeholder("player", target.name),
            MessageService.placeholder("amount", amount.toString()),
        )
    }

    private fun sendRaceInfo(viewer: org.bukkit.command.CommandSender, target: Player) {
        val race = raceManager.getPlayerRace(target.uniqueId)
        if (race == null) {
            messages.send(
                viewer,
                "races.info-none",
                MessageService.placeholder("player", target.name),
            )
            return
        }
        messages.send(
            viewer,
            "races.info-header",
            MessageService.placeholder("player", target.name),
            MessageService.placeholder("race", stripDisplay(race.displayName, race.id)),
            MessageService.placeholder("subtitle", stripDisplay(race.subtitle, race.id)),
        )
        race.lore.forEach { line ->
            viewer.sendMessage(messages.parse(line))
        }
    }

    private fun stripDisplay(raw: String, fallback: String): String =
        raw.replace(Regex("<[^>]+>"), "").ifBlank { fallback }

    companion object {
        const val PERM_SELECT = "yggdrasilcore.race.select"
        const val PERM_INFO = "yggdrasilcore.race.info"
        const val PERM_INFO_OTHERS = "yggdrasilcore.admin.race.info"
        const val PERM_SKILL = "yggdrasilcore.race.skill"
        const val PERM_ADMIN_SET = "yggdrasilcore.admin.race.set"
        const val PERM_ADMIN_RESET = "yggdrasilcore.admin.race.reset"
        const val PERM_ADMIN_GIVE = "yggdrasilcore.admin.race.give"
        const val PERM_ADMIN_SUPPRESS = "yggdrasilcore.admin.race.suppress"
    }
}
