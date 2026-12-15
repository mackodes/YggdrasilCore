package com.mackodes.yggdrasilcore.core.ui

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack

class ItemCatalogMenu private constructor(
    private val items: List<ItemStack>,
    private val safePage: Int,
    private val totalPages: Int,
    private val menuManager: MenuManager,
    private val messages: MessageService,
) : MenuView(
    title = messages.parse("<gold>YggdrasilCore Items</gold> <dark_gray>(${safePage + 1}/$totalPages)</dark_gray>"),
    rows = 6,
) {
    override fun render(player: Player, inventory: Inventory) {
        val filler = DataItemBuilder(Material.GRAY_STAINED_GLASS_PANE)
            .displayName(Component.empty())
            .build()
        fillBorder(inventory, filler)

        val startIndex = safePage * CONTENT_SLOTS.size
        val endIndex = (startIndex + CONTENT_SLOTS.size).coerceAtMost(items.size)
        for ((offset, index) in (startIndex until endIndex).withIndex()) {
            val slot = CONTENT_SLOTS[offset]
            val template = items[index]
            setSlot(inventory, slot, template.clone()) { event ->
                val amount = if (event.isShiftClick) template.maxStackSize else 1
                val grant = template.clone().apply { this.amount = amount }
                val overflow = player.inventory.addItem(grant)
                overflow.values.forEach { remaining ->
                    player.world.dropItemNaturally(player.location, remaining)
                }
                player.playSound(player.location, Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.2f)
            }
        }

        if (safePage > 0) {
            val prevArrow = DataItemBuilder(Material.ARROW)
                .displayName(messages.parseItemText("<yellow>← Previous Page</yellow>"))
                .lore(listOf(messages.parseItemText("<gray>Page $safePage of $totalPages</gray>")))
                .build()
            setSlot(inventory, PREV_SLOT, prevArrow) {
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.6f, 1.0f)
                menuManager.open(player, ItemCatalogMenu(items, safePage - 1, totalPages, menuManager, messages))
            }
        }

        val pageInfo = DataItemBuilder(Material.BOOK)
            .displayName(messages.parseItemText("<gold>Page ${safePage + 1} / $totalPages</gold>"))
            .lore(
                listOf(
                    messages.parseItemText("<gray>${items.size} items</gray>"),
                    messages.parseItemText("<dark_gray>Left-click: Take 1x</dark_gray>"),
                    messages.parseItemText("<dark_gray>Shift-click: Take stack</dark_gray>"),
                ),
            )
            .build()
        setSlot(inventory, INFO_SLOT, pageInfo)

        if (safePage + 1 < totalPages) {
            val nextArrow = DataItemBuilder(Material.ARROW)
                .displayName(messages.parseItemText("<yellow>Next Page →</yellow>"))
                .lore(listOf(messages.parseItemText("<gray>Page ${safePage + 2} of $totalPages</gray>")))
                .build()
            setSlot(inventory, NEXT_SLOT, nextArrow) {
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.6f, 1.0f)
                menuManager.open(player, ItemCatalogMenu(items, safePage + 1, totalPages, menuManager, messages))
            }
        }
    }

    companion object {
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
            itemGrantRegistry: ItemGrantRegistry,
            menuManager: MenuManager,
            messages: MessageService,
            page: Int = 0,
        ) {
            val items = itemGrantRegistry.catalogItems()
            val totalPages = ((items.size + CONTENT_SLOTS.size - 1) / CONTENT_SLOTS.size).coerceAtLeast(1)
            val safePage = page.coerceIn(0, totalPages - 1)
            menuManager.open(player, ItemCatalogMenu(items, safePage, totalPages, menuManager, messages))
        }
    }
}
