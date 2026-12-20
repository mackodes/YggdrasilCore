package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.hooks.BedrockFormButton
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import com.mackodes.yggdrasilcore.core.ui.MenuManager
import com.mackodes.yggdrasilcore.core.ui.MenuView
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.ItemLore
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import java.util.Locale

class VaultPreviewMenu private constructor(
    private val vault: VaultDefinition,
    private val settings: VaultSettings,
    private val previewItems: List<ItemStack>,
    private val currentPity: Int,
    private val vaultLuck: Double,
    private val safePage: Int,
    private val totalPages: Int,
    private val menuManager: MenuManager,
    private val messages: MessageService,
) : MenuView(
    title = messages.parse("${vault.displayName} <dark_gray>(${safePage + 1}/$totalPages)</dark_gray>"),
    rows = 6,
) {
    override fun render(player: Player, inventory: Inventory) {
        val filler = DataItemBuilder(Material.GRAY_STAINED_GLASS_PANE)
            .displayName(Component.empty())
            .build()
        fillBorder(inventory, filler)

        val startIndex = safePage * CONTENT_SLOTS.size
        val endIndex = (startIndex + CONTENT_SLOTS.size).coerceAtMost(previewItems.size)
        for ((offset, index) in (startIndex until endIndex).withIndex()) {
            setSlot(inventory, CONTENT_SLOTS[offset], previewItems[index])
        }

        if (safePage > 0) {
            val prevArrow = DataItemBuilder(Material.ARROW)
                .displayName(messages.parseItemText("<yellow>← Previous Page</yellow>"))
                .lore(listOf(messages.parseItemText("<gray>Page $safePage of $totalPages</gray>")))
                .build()
            setSlot(inventory, PREV_SLOT, prevArrow) {
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.6f, 1.0f)
                menuManager.open(
                    player,
                    VaultPreviewMenu(vault, settings, previewItems, currentPity, vaultLuck, safePage - 1, totalPages, menuManager, messages),
                )
            }
        }

        val luckPct = (vaultLuck * 100.0).toInt()
        val pityTag = "${vault.pityRarity.colorTag}${vault.pityRarity.displayName}"
        val infoLore = buildList {
            if (vault.recommendedStage.isNotBlank()) {
                add(messages.parseItemText("<gray>Stage:</gray> <white>${vault.recommendedStage}</white>"))
            }
            add(messages.parseItemText("<gray>Pity:</gray> <aqua>$currentPity / ${vault.pityThreshold}</aqua> <dark_gray>($pityTag</dark_gray><dark_gray>)</dark_gray>"))
            add(messages.parseItemText("<gray>Vault Luck:</gray> <green>+$luckPct%</green> <dark_gray>(Rare+ weight)</dark_gray>"))
            add(messages.parseItemText("<gray>Smart Rune Boost:</gray> <gold>${settings.smartRunePityMultiplier}x</gold> <dark_gray>(active bloodline)</dark_gray>"))
        }
        val infoBook = DataItemBuilder(Material.BOOK)
            .displayName(messages.parseItemText(vault.displayName))
            .lore(infoLore)
            .build()
        setSlot(inventory, INFO_SLOT, infoBook)

        if (safePage + 1 < totalPages) {
            val nextArrow = DataItemBuilder(Material.ARROW)
                .displayName(messages.parseItemText("<yellow>Next Page →</yellow>"))
                .lore(listOf(messages.parseItemText("<gray>Page ${safePage + 2} of $totalPages</gray>")))
                .build()
            setSlot(inventory, NEXT_SLOT, nextArrow) {
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.6f, 1.0f)
                menuManager.open(
                    player,
                    VaultPreviewMenu(vault, settings, previewItems, currentPity, vaultLuck, safePage + 1, totalPages, menuManager, messages),
                )
            }
        }
    }

    companion object {
        private val LEGACY = LegacyComponentSerializer.legacySection()
        private val CONTENT_SLOTS = listOf(
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43,
        )
        private const val PREV_SLOT = 48
        private const val INFO_SLOT = 49
        private const val NEXT_SLOT = 50

        fun open(
            player: Player,
            vault: VaultDefinition,
            settings: VaultSettings,
            currentPity: Int,
            vaultLuck: Double,
            activeRaceId: String?,
            itemGrantRegistry: ItemGrantRegistry,
            menuManager: MenuManager,
            messages: MessageService,
            hooks: HookRegistry? = null,
            page: Int = 0,
        ) {
            val chances = VaultLootRoller.computeDropChances(
                vault = vault,
                vaultLuck = vaultLuck,
                activeRaceId = activeRaceId,
                smartRuneMultiplier = settings.smartRunePityMultiplier,
            )
            val sortedEntries = vault.rewards
                .sortedWith(compareByDescending<VaultRewardEntry> { it.rarity.rank }.thenBy { it.id })

            if (hooks != null && hooks.bedrock.isBedrockPlayer(player)) {
                val plainTitle = vault.displayName.replace(Regex("<[^>]+>"), "").ifBlank { vault.id }
                val luckPct = (vaultLuck * 100.0).toInt()
                val content = buildString {
                    if (vault.recommendedStage.isNotBlank()) {
                        append("§7Stage: §f${vault.recommendedStage}\n")
                    }
                    append("§7Pity: §b$currentPity / ${vault.pityThreshold} §8(${vault.pityRarity.displayName})\n")
                    append("§7Vault Luck: §a+$luckPct%\n\n")
                    append("§6§lRewards:\n")
                    sortedEntries.forEach { entry ->
                        val pct = String.format(Locale.US, "%.2f%%", chances[entry.id] ?: 0.0)
                        val rarity = LEGACY.serialize(messages.parse("${entry.rarity.colorTag}[${entry.rarity.displayName}]"))
                        val name = LEGACY.serialize(messages.parse(entry.displayName))
                        val star = if (settings.smartRunePityMultiplier > 1.0 &&
                            VaultLootRoller.isMatchingRaceRune(entry.reward, activeRaceId)
                        ) " §6★" else ""
                        append("$rarity $name §7— §f$pct$star\n")
                    }
                }.trimEnd()

                val sent = hooks.bedrock.sendSimpleForm(
                    playerId = player.uniqueId,
                    title = plainTitle,
                    content = content,
                    buttons = listOf(BedrockFormButton("§7Close")),
                    onSelect = {},
                    onClose = {},
                )
                if (sent) return
            }

            val previewItems = sortedEntries.map { entry ->
                val base = (itemGrantRegistry.resolve(entry.reward, 1) ?: ItemStack.of(Material.CHEST)).clone()
                val pct = chances[entry.id] ?: 0.0
                val chanceFormatted = String.format(Locale.US, "%.2f%%", pct)
                val isSmartBoosted = settings.smartRunePityMultiplier > 1.0 &&
                    VaultLootRoller.isMatchingRaceRune(entry.reward, activeRaceId)
                val existing = base.getData(DataComponentTypes.LORE)?.lines().orEmpty()
                val extra = buildList {
                    add(messages.parseItemText("<dark_gray>───────────────</dark_gray>"))
                    add(messages.parseItemText("<gray>Rarity:</gray> ${entry.rarity.colorTag}${entry.rarity.displayName}"))
                    add(messages.parseItemText("<gray>Drop Chance:</gray> <white>$chanceFormatted</white>"))
                    if (isSmartBoosted) {
                        add(messages.parseItemText("<gold>★ Boosted for your active bloodline</gold>"))
                    }
                }
                base.setData(DataComponentTypes.LORE, ItemLore.lore(existing + extra))
                base
            }
            val totalPages = ((previewItems.size + CONTENT_SLOTS.size - 1) / CONTENT_SLOTS.size).coerceAtLeast(1)
            val safePage = page.coerceIn(0, totalPages - 1)
            menuManager.open(
                player,
                VaultPreviewMenu(vault, settings, previewItems, currentPity, vaultLuck, safePage, totalPages, menuManager, messages),
            )
        }
    }
}
