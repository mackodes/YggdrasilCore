package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.ui.MenuView
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.inventory.Inventory

class RaceSelectorMenu(
    private val registry: RaceRegistry,
    private val raceManager: RaceManager,
    private val selectionUi: RaceSelectionUi,
    private val messages: MessageService,
    private val isRebirth: Boolean,
) : MenuView(
    title = messages.parse(
        if (isRebirth) "<gold><bold>Yggdrasil Rebirth</bold></gold>" else "<gold><bold>Choose Your Bloodline</bold></gold>"
    ),
    rows = 4,
) {
    private var completedSelection = false

    override fun render(player: Player, inventory: Inventory) {
        val borderPane = DataItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
            .displayName(messages.parseItemText(" "))
            .build()
        fillBorder(inventory, borderPane)

        val selectableRaces = registry.selectable()
        val fallbackSlots = listOf(10, 11, 12, 14, 15, 16, 19, 20, 21, 23, 24, 25)
        var fallbackIndex = 0
        val currentRaceId = raceManager.getPlayerRaceId(player.uniqueId)

        selectableRaces.forEach { race ->
            val slot = race.menuSlot?.takeIf { it in 0 until inventory.size }
                ?: fallbackSlots.getOrElse(fallbackIndex++) { 13 }

            val loreLines = buildList {
                if (race.subtitle.isNotBlank()) {
                    add(messages.parseItemText(race.subtitle))
                    add(messages.parseItemText(" "))
                }
                race.lore.forEach { line -> add(messages.parseItemText(line)) }
                add(messages.parseItemText(" "))
                if (race.id == currentRaceId) {
                    add(messages.parseItemText("<gray>Current Bloodline</gray>"))
                } else {
                    add(messages.parseItemText("<yellow>Click to swear this bloodline</yellow>"))
                }
            }

            val icon = DataItemBuilder(race.icon)
                .displayName(messages.parseItemText(race.displayName))
                .lore(loreLines)
                .glint(race.id == currentRaceId)
                .build()

            setSlot(inventory, slot, icon) { event ->
                val clicker = event.whoClicked as? Player ?: return@setSlot
                completedSelection = true
                selectionUi.confirmSelection(clicker, race, isRebirth)
                clicker.closeInventory()
            }
        }

        val randomIcon = DataItemBuilder(Material.ENDER_EYE)
            .displayName(messages.parseItemText("<light_purple><bold>Random Bloodline</bold></light_purple>"))
            .lore(
                listOf(
                    messages.parseItemText("<gray>Let fate bind you to a random</gray>"),
                    messages.parseItemText("<gray>standard bloodline.</gray>"),
                )
            )
            .glint(true)
            .build()

        setSlot(inventory, 22, randomIcon) { event ->
            val clicker = event.whoClicked as? Player ?: return@setSlot
            completedSelection = true
            selectionUi.assignRandom(clicker, isRebirth)
            clicker.closeInventory()
        }
    }

    override fun onClose(event: InventoryCloseEvent) {
        if (completedSelection) return
        if (!isRebirth && !registry.settings.firstJoin.assignRandomOnDismiss) return
        val player = event.player as? Player ?: return
        selectionUi.assignRandomIfUnchosen(player, isRebirth)
    }
}
