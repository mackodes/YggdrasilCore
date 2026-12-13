package com.mackodes.yggdrasilcore.core.module

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack

/**
 * Isolated gameplay pillar managed by [ModuleRegistry].
 */
interface FeatureModule {
    val id: String
    val displayName: String

    fun enable()
    fun reload()
    fun disable()

    fun subcommands(): List<LiteralArgumentBuilder<CommandSourceStack>> = emptyList()

    fun rootCommands(): List<Pair<LiteralArgumentBuilder<CommandSourceStack>, String>> = emptyList()
}
