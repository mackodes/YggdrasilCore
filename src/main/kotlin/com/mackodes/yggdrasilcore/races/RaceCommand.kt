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
    private val overheadIndicator: RaceOverheadIndicator,
) {
    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = listOf(
        buildRaceBranch(),
        buildProfileBranch(),
        buildSkillBranch(),
        buildTagBranch(),
    )

    fun rootCommands(): List<Pair<LiteralArgumentBuilder<CommandSourceStack>, String>> = listOf(
        buildPublicProfileCommand() to "Open your active Bloodline Profile",
        buildPublicInfoCommand() to "View bloodline tiers and skill progression",
    )

    private fun buildPublicProfileCommand(): LiteralArgumentBuilder<CommandSourceStack> =
        Commands.literal("yggprofile")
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

    private fun buildPublicInfoCommand(): LiteralArgumentBuilder<CommandSourceStack> =
        Commands.literal("ygginfo")
            .requires { it.sender.hasPermission(PERM_INFO) }
            .executes { ctx ->
                val player = ctx.source.sender as? Player
                if (player == null) {
                    messages.send(ctx.source.sender, "general.player-only")
                } else {
                    val race = raceManager.getPlayerRace(player.uniqueId)
                    if (race == null) {
                        messages.send(player, "races.info-none", MessageService.placeholder("player", player.name))
                    } else {
                        selectionUi.openRaceInfo(player, race)
                    }
                }
                Command.SINGLE_SUCCESS
            }
            .then(
                Commands.argument("raceId", StringArgumentType.word())
                    .suggests { _, builder ->
                        registry.all().forEach { builder.suggest(it.id) }
                        builder.buildFuture()
                    }
                    .executes { ctx ->
                        val raceId = StringArgumentType.getString(ctx, "raceId")
                        val race = registry.get(raceId)
                        if (race == null) {
                            messages.send(ctx.source.sender, "races.not-found", MessageService.placeholder("id", raceId))
                            return@executes Command.SINGLE_SUCCESS
                        }
                        val player = ctx.source.sender as? Player
                        if (player != null) {
                            selectionUi.openRaceInfo(player, race)
                        } else {
                            sendRaceCodexConsole(ctx.source.sender, race)
                        }
                        Command.SINGLE_SUCCESS
                    }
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
                            messages.send(ctx.source.sender, "races.player-not-found", MessageService.placeholder("player", targetName))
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

    private fun buildTagBranch(): LiteralArgumentBuilder<CommandSourceStack> =
        Commands.literal("tag")
            .requires { it.sender.hasPermission(PERM_TAG) }
            .executes { ctx ->
                handleTagCommand(ctx.source.sender, explicitVisible = null)
                Command.SINGLE_SUCCESS
            }
            .then(
                Commands.literal("on")
                    .executes { ctx ->
                        handleTagCommand(ctx.source.sender, explicitVisible = true)
                        Command.SINGLE_SUCCESS
                    }
            )
            .then(
                Commands.literal("off")
                    .executes { ctx ->
                        handleTagCommand(ctx.source.sender, explicitVisible = false)
                        Command.SINGLE_SUCCESS
                    }
            )

    private fun handleTagCommand(sender: org.bukkit.command.CommandSender, explicitVisible: Boolean?) {
        val player = sender as? Player
        if (player == null) {
            messages.send(sender, "general.player-only")
            return
        }
        if (!registry.settings.overheadIndicator.enabled) {
            messages.send(player, "races.tag-disabled")
            return
        }
        val visible = if (explicitVisible == null) {
            overheadIndicator.toggleViewerTags(player)
        } else {
            overheadIndicator.setViewerTagsVisible(player, explicitVisible)
        }
        messages.send(player, if (visible) "races.tag-shown" else "races.tag-hidden")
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
                            val race = raceManager.getPlayerRace(player.uniqueId)
                            if (race == null) {
                                messages.send(player, "races.info-none", MessageService.placeholder("player", player.name))
                            } else {
                                selectionUi.openRaceInfo(player, race)
                            }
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
                                    val race = raceManager.getPlayerRace(target.uniqueId)
                                    val viewer = ctx.source.sender as? Player
                                    if (race == null) {
                                        messages.send(ctx.source.sender, "races.info-none", MessageService.placeholder("player", target.name))
                                    } else if (viewer != null) {
                                        selectionUi.openRaceInfo(viewer, race)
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
            .then(
                Commands.literal("tier")
                    .requires { it.sender.hasPermission(PERM_ADMIN_TIER) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("tier", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        listOf("1", "2", "3", "4", "master").forEach { builder.suggest(it) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        setPlayerTierCommand(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "tier"),
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                            )
                    )
            )
            .then(
                Commands.literal("give-upgrade-rune")
                    .requires { it.sender.hasPermission(PERM_ADMIN_GIVE) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("raceId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().filter { !it.legendary }.forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveUpgradeRune(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "raceId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                            .executes { ctx ->
                                                giveUpgradeRune(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "raceId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            )
            .then(
                Commands.literal("give-tier3-rune")
                    .requires { it.sender.hasPermission(PERM_ADMIN_GIVE) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("raceId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().filter { !it.legendary }.forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveTier3Rune(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "raceId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                            .executes { ctx ->
                                                giveTier3Rune(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "raceId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            )
            .then(
                Commands.literal("give-master-rune")
                    .requires { it.sender.hasPermission(PERM_ADMIN_GIVE) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("raceId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().filter { !it.legendary }.forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveMasterRune(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "raceId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                            .executes { ctx ->
                                                giveMasterRune(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "raceId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            )
            .then(
                Commands.literal("give-shard")
                    .requires { it.sender.hasPermission(PERM_ADMIN_GIVE) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("shardId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.settings.runeShards.all().forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveShard(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "shardId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                            .executes { ctx ->
                                                giveShard(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "shardId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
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

    private fun setPlayerTierCommand(sender: org.bukkit.command.CommandSender, targetName: String, rawTier: String) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(
                sender,
                "races.player-not-found",
                MessageService.placeholder("player", targetName),
            )
            return
        }
        val parsed = RaceTier.parse(rawTier)
        if (parsed == null) {
            messages.send(
                sender,
                "races.tier-invalid",
                MessageService.placeholder("tier", rawTier),
            )
            return
        }
        val currentRace = raceManager.getPlayerRace(target.uniqueId)
        if (currentRace == null) {
            messages.send(
                sender,
                "races.info-none",
                MessageService.placeholder("player", target.name),
            )
            return
        }
        if (currentRace.legendary) {
            messages.send(sender, "races.tier-legendary-max")
            return
        }
        val applied = raceManager.setPlayerTier(target, parsed) ?: return
        val tierName = RaceTier.displayName(applied)
        messages.send(
            sender,
            "races.admin-tier-set",
            MessageService.placeholder("player", target.name),
            MessageService.placeholder("tier", tierName),
            MessageService.placeholder("race", stripDisplay(currentRace.displayName, currentRace.id)),
        )
        raceManager.announceTierUpgraded(target, currentRace, applied)
    }

    private fun giveUpgradeRune(
        sender: org.bukkit.command.CommandSender,
        targetName: String,
        raceId: String,
        amount: Int,
    ) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(
                sender,
                "races.player-not-found",
                MessageService.placeholder("player", targetName),
            )
            return
        }
        val race = registry.get(raceId)
        if (race == null || race.legendary) {
            messages.send(
                sender,
                "races.not-found",
                MessageService.placeholder("id", raceId),
            )
            return
        }
        val stack = raceManager.createUpgradeRune(race, amount)
        val overflow = target.inventory.addItem(stack)
        overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        messages.send(
            sender,
            "races.upgrade-rune-given",
            MessageService.placeholder("player", target.name),
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("race", stripDisplay(race.displayName, race.id)),
        )
    }

    private fun giveTier3Rune(
        sender: org.bukkit.command.CommandSender,
        targetName: String,
        raceId: String,
        amount: Int,
    ) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(sender, "races.player-not-found", MessageService.placeholder("player", targetName))
            return
        }
        val race = registry.get(raceId)
        if (race == null || race.legendary) {
            messages.send(sender, "races.not-found", MessageService.placeholder("id", raceId))
            return
        }
        val stack = raceManager.createTier3Rune(race, amount)
        val overflow = target.inventory.addItem(stack)
        overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        messages.send(
            sender,
            "races.tier3-rune-given",
            MessageService.placeholder("player", target.name),
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("race", stripDisplay(race.displayName, race.id)),
        )
    }

    private fun giveShard(
        sender: org.bukkit.command.CommandSender,
        targetName: String,
        shardId: String,
        amount: Int,
    ) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(sender, "races.player-not-found", MessageService.placeholder("player", targetName))
            return
        }
        val spec = registry.settings.runeShards.byId(shardId)
        val stack = raceManager.createRuneShard(shardId, amount)
        if (spec == null || stack == null) {
            messages.send(sender, "races.not-found", MessageService.placeholder("id", shardId))
            return
        }
        val overflow = target.inventory.addItem(stack)
        overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        messages.send(
            sender,
            "races.shard-given",
            MessageService.placeholder("player", target.name),
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("shard", stripDisplay(spec.displayName, spec.id)),
        )
    }

    private fun giveMasterRune(
        sender: org.bukkit.command.CommandSender,
        targetName: String,
        raceId: String,
        amount: Int,
    ) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(
                sender,
                "races.player-not-found",
                MessageService.placeholder("player", targetName),
            )
            return
        }
        val race = registry.get(raceId)
        if (race == null || race.legendary) {
            messages.send(
                sender,
                "races.not-found",
                MessageService.placeholder("id", raceId),
            )
            return
        }
        val stack = raceManager.createMasterRune(race, amount)
        val overflow = target.inventory.addItem(stack)
        overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        val masterName = race.masterRuneName ?: stripDisplay(race.displayName, race.id)
        messages.send(
            sender,
            "races.master-rune-given",
            MessageService.placeholder("player", target.name),
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("master_rune", masterName),
        )
    }

    private fun sendRaceCodexConsole(viewer: org.bukkit.command.CommandSender, race: RaceDefinition) {
        messages.send(
            viewer,
            "races.info-header",
            MessageService.placeholder("player", "Codex"),
            MessageService.placeholder("race", stripDisplay(race.displayName, race.id)),
            MessageService.placeholder("subtitle", stripDisplay(race.subtitle, race.id)),
        )
        race.tierSummaries.values.forEach { summary ->
            viewer.sendMessage(messages.parse("<gold>${summary.name}</gold> <gray>— ${summary.lore.joinToString("; ")}</gray>"))
        }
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
        val tierName = RaceTier.displayName(raceManager.getPlayerTier(target.uniqueId))
        messages.send(
            viewer,
            "races.info-header",
            MessageService.placeholder("player", target.name),
            MessageService.placeholder("race", "${stripDisplay(race.displayName, race.id)} [$tierName]"),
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
        const val PERM_TAG = "yggdrasilcore.race.tag"
        const val PERM_ADMIN_SET = "yggdrasilcore.admin.race.set"
        const val PERM_ADMIN_RESET = "yggdrasilcore.admin.race.reset"
        const val PERM_ADMIN_GIVE = "yggdrasilcore.admin.race.give"
        const val PERM_ADMIN_SUPPRESS = "yggdrasilcore.admin.race.suppress"
        const val PERM_ADMIN_TIER = "yggdrasilcore.admin.race.tier"
    }
}
