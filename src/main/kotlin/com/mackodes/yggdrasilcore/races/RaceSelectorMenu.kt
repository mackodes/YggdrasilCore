package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.ui.MenuView
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory

class RaceSelectorMenu(
    private val registry: RaceRegistry,
    private val raceManager: RaceManager,
    private val messages: MessageService,
    private val isRebirth: Boolean,
) : MenuView(
    title = messages.parse(
        if (isRebirth) "<gold><bold>Yggdrasil Rebirth</bold></gold>" else "<gold><bold>Choose Your Bloodline</bold></gold>"
    ),
    rows = 4,
) {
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
                handleSelect(clicker, race)
            }
        }
    }

    private fun handleSelect(player: Player, race: RaceDefinition) {
        val current = raceManager.getPlayerRace(player.uniqueId)
        if (!isRebirth && current != null) {
            messages.send(
                player,
                "races.already-chosen",
                MessageService.placeholder("race", stripDisplay(current.displayName, current.id)),
            )
            player.closeInventory()
            return
        }

        if (isRebirth) {
            if (current != null && current.legendary && !registry.settings.rebirth.allowChangeFromLegendary) {
                messages.send(
                    player,
                    "races.rebirth-legendary-locked",
                    MessageService.placeholder("race", stripDisplay(current.displayName, current.id)),
                )
                player.closeInventory()
                return
            }
            val remaining = raceManager.remainingRebirthCooldownSeconds(player.uniqueId)
            if (remaining > 0L) {
                messages.send(
                    player,
                    "races.rebirth-cooldown",
                    MessageService.placeholder("remaining", formatDuration(remaining)),
                )
                player.closeInventory()
                return
            }
            if (!raceManager.consumeOneRebirthDraught(player)) {
                messages.send(player, "races.rebirth-missing-item")
                player.closeInventory()
                return
            }
        }

        raceManager.assignRace(player, race.id, recordChangeTimestamp = true)
        val messageKey = if (isRebirth) "races.rebirth-used" else "races.selected"
        messages.send(
            player,
            messageKey,
            MessageService.placeholder("race", stripDisplay(race.displayName, race.id)),
        )
        player.playSound(player.location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.15f)
        player.closeInventory()
    }

    private fun stripDisplay(raw: String, fallback: String): String =
        raw.replace(Regex("<[^>]+>"), "").ifBlank { fallback }

    private fun formatDuration(totalSeconds: Long): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }
}
