package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

class VaultCommand(
    private val registry: VaultRegistry,
    private val manager: VaultManager,
    private val locations: VaultLocationStore,
    private val messages: MessageService,
) {
    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = listOf(
        Commands.literal("vault")
            .then(
                Commands.literal("list")
                    .requires { it.sender.hasPermission(PERM_LIST) }
                    .executes { ctx ->
                        listVaults(ctx.source.sender)
                        Command.SINGLE_SUCCESS
                    }
            )
            .then(
                Commands.literal("preview")
                    .requires { it.sender.hasPermission(PERM_PREVIEW) }
                    .then(
                        Commands.argument("vaultId", StringArgumentType.word())
                            .suggests { _, builder ->
                                registry.enabledVaults().forEach { builder.suggest(it.id) }
                                builder.buildFuture()
                            }
                            .executes { ctx ->
                                val player = ctx.source.sender as? Player
                                if (player == null) {
                                    messages.send(ctx.source.sender, "general.player-only")
                                    return@executes Command.SINGLE_SUCCESS
                                }
                                val vaultId = StringArgumentType.getString(ctx, "vaultId")
                                val vault = registry.get(vaultId)
                                if (vault == null) {
                                    messages.send(player, "vaults.not-found", MessageService.placeholder("id", vaultId))
                                    return@executes Command.SINGLE_SUCCESS
                                }
                                manager.openPreview(player, vault)
                                Command.SINGLE_SUCCESS
                            }
                    )
            )
            .then(
                Commands.literal("give-key")
                    .requires { it.sender.hasPermission(PERM_ADMIN_GIVE) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("vaultId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveKey(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "vaultId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                            .executes { ctx ->
                                                giveKey(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "vaultId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            )
            .then(
                Commands.literal("bind")
                    .requires { it.sender.hasPermission(PERM_ADMIN_MANAGE) }
                    .then(
                        Commands.argument("vaultId", StringArgumentType.word())
                            .suggests { _, builder ->
                                registry.all().forEach { builder.suggest(it.id) }
                                builder.buildFuture()
                            }
                            .executes { ctx ->
                                bindTargetBlock(ctx.source.sender, StringArgumentType.getString(ctx, "vaultId"))
                                Command.SINGLE_SUCCESS
                            }
                    )
            )
            .then(
                Commands.literal("unbind")
                    .requires { it.sender.hasPermission(PERM_ADMIN_MANAGE) }
                    .executes { ctx ->
                        unbindTargetBlock(ctx.source.sender)
                        Command.SINGLE_SUCCESS
                    }
            )
            .then(
                Commands.literal("pity")
                    .requires { it.sender.hasPermission(PERM_ADMIN_PITY) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("vaultId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.all().forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        handlePity(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "vaultId"),
                                            null,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("value", IntegerArgumentType.integer(0, 1000))
                                            .executes { ctx ->
                                                handlePity(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "vaultId"),
                                                    IntegerArgumentType.getInteger(ctx, "value"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            )
            .then(
                Commands.literal("give-material")
                    .requires { it.sender.hasPermission(PERM_ADMIN_GIVE) }
                    .then(
                        Commands.argument("target", StringArgumentType.word())
                            .suggests { _, builder ->
                                Bukkit.getOnlinePlayers().forEach { builder.suggest(it.name) }
                                builder.buildFuture()
                            }
                            .then(
                                Commands.argument("materialId", StringArgumentType.word())
                                    .suggests { _, builder ->
                                        registry.allMaterials().forEach { builder.suggest(it.id) }
                                        builder.buildFuture()
                                    }
                                    .executes { ctx ->
                                        giveMaterial(
                                            ctx.source.sender,
                                            StringArgumentType.getString(ctx, "target"),
                                            StringArgumentType.getString(ctx, "materialId"),
                                            1,
                                        )
                                        Command.SINGLE_SUCCESS
                                    }
                                    .then(
                                        Commands.argument("amount", IntegerArgumentType.integer(1, 64))
                                            .executes { ctx ->
                                                giveMaterial(
                                                    ctx.source.sender,
                                                    StringArgumentType.getString(ctx, "target"),
                                                    StringArgumentType.getString(ctx, "materialId"),
                                                    IntegerArgumentType.getInteger(ctx, "amount"),
                                                )
                                                Command.SINGLE_SUCCESS
                                            }
                                    )
                            )
                    )
            ),
    )

    private fun listVaults(sender: CommandSender) {
        messages.send(sender, "vaults.list-header")
        registry.all().forEach { vault ->
            val plain = plainName(vault.displayName, vault.id)
            val status = if (vault.enabled) "Enabled" else "Disabled"
            messages.send(
                sender,
                "vaults.list-entry",
                MessageService.placeholder("id", vault.id),
                MessageService.placeholder("vault", plain),
                MessageService.placeholder("stage", vault.recommendedStage.ifBlank { vault.subtitle }),
                MessageService.placeholder("status", status),
            )
        }
    }

    private fun giveKey(sender: CommandSender, targetName: String, vaultId: String, amount: Int) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(sender, "races.player-not-found", MessageService.placeholder("player", targetName))
            return
        }
        val vault = registry.get(vaultId)
        if (vault == null) {
            messages.send(sender, "vaults.not-found", MessageService.placeholder("id", vaultId))
            return
        }
        if (!vault.enabled) {
            messages.send(sender, "vaults.disabled", MessageService.placeholder("vault", plainName(vault.displayName, vault.id)))
            return
        }
        val overflow = target.inventory.addItem(registry.createKeyItem(vault, amount))
        overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        messages.send(
            sender,
            "vaults.key-given",
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("key", plainName(vault.key.displayName, vault.id)),
            MessageService.placeholder("player", target.name),
        )
    }

    private fun bindTargetBlock(sender: CommandSender, vaultId: String) {
        val player = sender as? Player
        if (player == null) {
            messages.send(sender, "general.player-only")
            return
        }
        val vault = registry.get(vaultId)
        if (vault == null) {
            messages.send(player, "vaults.not-found", MessageService.placeholder("id", vaultId))
            return
        }
        if (!vault.isPhysicalEnabled(registry.settings)) {
            messages.send(player, "vaults.physical-disabled", MessageService.placeholder("vault", plainName(vault.displayName, vault.id)))
            return
        }
        val block = player.getTargetBlockExact(6)
        if (block == null || block.type.isAir) {
            messages.send(player, "vaults.not-looking-at-block")
            return
        }
        locations.bind(block, vault.id)
        messages.send(player, "vaults.bound", MessageService.placeholder("vault", plainName(vault.displayName, vault.id)))
    }

    private fun unbindTargetBlock(sender: CommandSender) {
        val player = sender as? Player
        if (player == null) {
            messages.send(sender, "general.player-only")
            return
        }
        val block = player.getTargetBlockExact(6)
        if (block == null || block.type.isAir) {
            messages.send(player, "vaults.not-looking-at-block")
            return
        }
        if (!locations.unbind(block)) {
            messages.send(player, "vaults.not-bound")
            return
        }
        messages.send(player, "vaults.unbound")
    }

    private fun handlePity(sender: CommandSender, targetName: String, vaultId: String, newValue: Int?) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(sender, "races.player-not-found", MessageService.placeholder("player", targetName))
            return
        }
        val vault = registry.get(vaultId)
        if (vault == null) {
            messages.send(sender, "vaults.not-found", MessageService.placeholder("id", vaultId))
            return
        }
        val plainVault = plainName(vault.displayName, vault.id)
        if (newValue == null) {
            val pity = manager.getPity(target, vault.id)
            messages.send(
                sender,
                "vaults.pity-view",
                MessageService.placeholder("player", target.name),
                MessageService.placeholder("vault", plainVault),
                MessageService.placeholder("pity", pity.toString()),
                MessageService.placeholder("threshold", vault.pityThreshold.toString()),
            )
            return
        }
        manager.setPity(target, vault.id, newValue)
        messages.send(
            sender,
            "vaults.pity-set",
            MessageService.placeholder("player", target.name),
            MessageService.placeholder("vault", plainVault),
            MessageService.placeholder("pity", newValue.toString()),
        )
    }

    private fun giveMaterial(sender: CommandSender, targetName: String, materialId: String, amount: Int) {
        val target = Bukkit.getPlayerExact(targetName)
        if (target == null) {
            messages.send(sender, "races.player-not-found", MessageService.placeholder("player", targetName))
            return
        }
        val spec = registry.getMaterial(materialId)
        if (spec == null) {
            messages.send(sender, "vaults.material-not-found", MessageService.placeholder("id", materialId))
            return
        }
        val overflow = target.inventory.addItem(registry.createMaterialItem(spec, amount))
        overflow.values.forEach { target.world.dropItemNaturally(target.location, it) }
        messages.send(
            sender,
            "vaults.material-given",
            MessageService.placeholder("amount", amount.toString()),
            MessageService.placeholder("material", plainName(spec.displayName, spec.id)),
            MessageService.placeholder("player", target.name),
        )
    }

    private fun plainName(raw: String, fallback: String): String =
        raw.replace(Regex("<[^>]+>"), "").ifBlank { fallback }

    companion object {
        const val PERM_LIST = "yggdrasilcore.vault.list"
        const val PERM_PREVIEW = "yggdrasilcore.vault.preview"
        const val PERM_ADMIN_GIVE = "yggdrasilcore.admin.vault.give"
        const val PERM_ADMIN_MANAGE = "yggdrasilcore.admin.vault.manage"
        const val PERM_ADMIN_PITY = "yggdrasilcore.admin.vault.pity"
    }
}
