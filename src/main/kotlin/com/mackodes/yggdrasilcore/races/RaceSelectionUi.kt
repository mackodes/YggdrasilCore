package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.hooks.BedrockFormButton
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import com.mackodes.yggdrasilcore.core.module.ProfileSectionRegistry
import com.mackodes.yggdrasilcore.core.ui.MenuManager
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.action.DialogActionCallback
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.body.ItemDialogBody
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import java.time.Duration

/**
 * Renders the bloodline selection and profile menus natively for both Java (Paper Dialog API)
 * and Bedrock (Floodgate Cumulus Forms), with an optional chest menu fallback.
 */
class RaceSelectionUi(
    private val plugin: Plugin,
    private val registry: RaceRegistry,
    private val raceManager: RaceManager,
    private val profileSections: ProfileSectionRegistry,
    private val itemModelProvider: VanillaItemModelProvider,
    private val menuManager: MenuManager,
    private val messages: MessageService,
    private val hooks: HookRegistry,
) {
    private val legacySerializer = LegacyComponentSerializer.legacySection()

    fun open(player: Player, isRebirth: Boolean) {
        if (!player.isOnline) return
        if (registry.settings.ui.mode == RaceUiMode.CHEST) {
            menuManager.open(player, RaceSelectorMenu(registry, raceManager, this, messages, isRebirth))
            return
        }

        if (hooks.bedrock.isBedrockPlayer(player)) {
            openBedrockList(player, isRebirth)
        } else {
            openJavaList(player, isRebirth)
        }
    }

    fun openProfile(viewer: Player, target: Player = viewer) {
        if (!viewer.isOnline) return
        val race = raceManager.getPlayerRace(target.uniqueId)
        if (race == null) {
            if (viewer.uniqueId == target.uniqueId) {
                open(viewer, isRebirth = false)
            } else {
                messages.send(
                    viewer,
                    "races.info-none",
                    MessageService.placeholder("player", target.name),
                )
            }
            return
        }

        val lines = buildProfileLines(target, race)
        if (hooks.bedrock.isBedrockPlayer(viewer)) {
            openBedrockProfile(viewer, race, lines)
        } else {
            openJavaProfile(viewer, race, lines)
        }
    }

    private fun buildProfileLines(
        target: Player,
        race: RaceDefinition,
    ): List<String> = buildList {
        if (raceManager.isSuppressed(target.uniqueId)) {
            add("<dark_purple><bold>✦ Sealed by the Norns ✦</bold></dark_purple> <gray>(Bloodline powers suppressed)</gray>")
            add("")
        }
        addAll(race.lore)
        val extraSections = profileSections.collect(target)
        if (extraSections.isNotEmpty()) {
            add("")
            addAll(extraSections)
        }
    }

    private fun openJavaProfile(
        viewer: Player,
        race: RaceDefinition,
        lines: List<String>,
    ) {
        val bodyComponent = joinMiniMessageLines(lines)
        val closeButton = ActionButton.builder(messages.parse("<gray>Close</gray>"))
            .width(120)
            .action(callbackAction {})
            .build()

        val dialog = Dialog.create { factory ->
            factory.empty()
                .base(
                    DialogBase.builder(messages.parse(race.displayName))
                        .body(
                            listOf(
                                buildRaceHeaderBody(race, subtitleSuffix = " · Active Bloodline"),
                                DialogBody.plainMessage(bodyComponent, 280),
                            )
                        )
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .build()
                )
                .type(DialogType.notice(closeButton))
        }
        viewer.showDialog(dialog)
    }

    private fun openBedrockProfile(
        viewer: Player,
        race: RaceDefinition,
        lines: List<String>,
    ) {
        val title = plainName(race)
        val body = buildString {
            if (race.subtitle.isNotBlank()) {
                append(toLegacy(race.subtitle)).append("\n\n")
            }
            lines.forEach { line ->
                append(if (line.isEmpty()) "" else toLegacy(line)).append('\n')
            }
        }.trimEnd()

        val sent = hooks.bedrock.sendSimpleForm(
            playerId = viewer.uniqueId,
            title = title,
            content = body,
            buttons = listOf(BedrockFormButton("§7Close")),
            onSelect = {},
            onClose = {},
        )

        if (!sent) {
            openJavaProfile(viewer, race, lines)
        }
    }

    fun confirmSelection(
        player: Player,
        race: RaceDefinition,
        isRebirth: Boolean,
        fromRandom: Boolean = false,
    ): Boolean {
        val current = raceManager.getPlayerRace(player.uniqueId)
        if (!isRebirth && current != null) {
            messages.send(
                player,
                "races.already-chosen",
                MessageService.placeholder("race", plainName(current)),
            )
            return false
        }

        if (isRebirth) {
            if (current != null && current.legendary && !registry.settings.rebirth.allowChangeFromLegendary) {
                messages.send(
                    player,
                    "races.rebirth-legendary-locked",
                    MessageService.placeholder("race", plainName(current)),
                )
                return false
            }
            val remaining = raceManager.remainingRebirthCooldownSeconds(player.uniqueId)
            if (remaining > 0L) {
                messages.send(
                    player,
                    "races.rebirth-cooldown",
                    MessageService.placeholder("remaining", formatDuration(remaining)),
                )
                return false
            }
            if (!raceManager.consumeOneRebirthDraught(player)) {
                messages.send(player, "races.rebirth-missing-item")
                return false
            }
        }

        raceManager.assignRace(player, race.id, recordChangeTimestamp = true)
        val (messageKey, subtitleKey) = when {
            fromRandom && !isRebirth -> "races.random-assigned" to "races.acquired-random-subtitle"
            isRebirth -> "races.rebirth-used" to "races.acquired-rebirth-subtitle"
            else -> "races.selected" to "races.acquired-subtitle"
        }
        messages.send(
            player,
            messageKey,
            MessageService.placeholder("race", plainName(race)),
        )
        raceManager.announceBloodlineAcquired(player, race, subtitleKey)
        return true
    }

    fun assignRandom(player: Player, isRebirth: Boolean): Boolean {
        val picked = registry.randomSelectable() ?: return false
        return confirmSelection(player, picked, isRebirth, fromRandom = true)
    }

    fun assignRandomIfUnchosen(player: Player) {
        if (!player.isOnline) return
        if (raceManager.getPlayerRaceId(player.uniqueId) != null) return
        assignRandom(player, isRebirth = false)
    }

    private fun openJavaList(player: Player, isRebirth: Boolean) {
        val races = registry.selectable()
        if (races.isEmpty()) return

        val title = messages.parse(
            if (isRebirth) "<gold><bold>Yggdrasil Rebirth</bold></gold>"
            else "<gold><bold>Choose Your Bloodline</bold></gold>"
        )
        val intro = messages.parse(
            if (isRebirth) "<gray>Select a new bloodline below to view its powers, or let fate decide.</gray>"
            else "<gray>Choose your Norse heritage. Select any bloodline to inspect its buffs, perks, and trade-offs.</gray>"
        )

        val columns = registry.settings.ui.columns
        val buttonWidth = if (columns >= 2) 175 else 240

        val raceButtons = races.map { race ->
            val glyph = if (race.iconGlyph.isNotBlank()) "${race.iconGlyph} " else ""
            val label = if (columns >= 2) {
                messages.parse("$glyph${race.displayName}")
            } else {
                messages.parse("$glyph${race.displayName} <dark_gray>-</dark_gray> ${race.subtitle}")
            }
            val tooltipLines = buildList {
                if (race.subtitle.isNotBlank()) add(messages.parse(race.subtitle))
                race.lore.forEach { add(messages.parse(it)) }
                add(Component.empty())
                add(messages.parse("<yellow>Click to inspect & select</yellow>"))
            }
            val tooltip = Component.join(JoinConfiguration.newlines(), tooltipLines)
            ActionButton.builder(label)
                .width(buttonWidth)
                .tooltip(tooltip)
                .action(callbackAction { openJavaDetail(player, race, isRebirth) })
                .build()
        }

        val randomGlyph = registry.settings.ui.randomGlyph.let { if (it.isNotBlank()) "$it " else "" }
        val randomButton = ActionButton.builder(messages.parse("$randomGlyph<light_purple><bold>Random Bloodline</bold></light_purple>"))
            .width(buttonWidth)
            .tooltip(messages.parse("<gray>Bind yourself to a random standard bloodline.</gray>"))
            .action(callbackAction { assignRandom(player, isRebirth) })
            .build()

        val buttons = raceButtons + randomButton

        val exitButton = if (!isRebirth && registry.settings.firstJoin.assignRandomOnDismiss) {
            ActionButton.builder(messages.parse("<gray>Skip (Random Bloodline)</gray>"))
                .width(180)
                .tooltip(messages.parse("<gray>Skip selection and receive a random standard bloodline.</gray>"))
                .action(callbackAction { assignRandomIfUnchosen(player) })
                .build()
        } else {
            ActionButton.builder(messages.parse("<red>Cancel</red>"))
                .width(140)
                .action(callbackAction {})
                .build()
        }

        val allowEscape = isRebirth || !registry.settings.firstJoin.assignRandomOnDismiss
        val dialog = Dialog.create { factory ->
            factory.empty()
                .base(
                    DialogBase.builder(title)
                        .body(listOf(DialogBody.plainMessage(intro, 280)))
                        .canCloseWithEscape(allowEscape)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .build()
                )
                .type(
                    DialogType.multiAction(buttons)
                        .columns(columns)
                        .exitAction(exitButton)
                        .build()
                )
        }
        player.showDialog(dialog)
    }

    private fun openJavaDetail(player: Player, race: RaceDefinition, isRebirth: Boolean) {
        val detailBody = joinMiniMessageLines(race.lore)

        val confirmButton = ActionButton.builder(messages.parse("<green><bold>Swear Bloodline</bold></green>"))
            .width(150)
            .action(callbackAction { confirmSelection(player, race, isRebirth) })
            .build()

        val backButton = ActionButton.builder(messages.parse("<gray>Back</gray>"))
            .width(120)
            .action(callbackAction { openJavaList(player, isRebirth) })
            .build()

        val dialog = Dialog.create { factory ->
            factory.empty()
                .base(
                    DialogBase.builder(messages.parse(race.displayName))
                        .body(
                            listOf(
                                buildRaceHeaderBody(race),
                                DialogBody.plainMessage(detailBody, 280),
                            )
                        )
                        .canCloseWithEscape(false)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .build()
                )
                .type(DialogType.confirmation(confirmButton, backButton))
        }
        player.showDialog(dialog)
    }

    private fun buildRaceHeaderBody(race: RaceDefinition, subtitleSuffix: String = ""): ItemDialogBody {
        val headerLines = buildList {
            add(messages.parse(race.displayName))
            val subtitleText = buildString {
                if (race.subtitle.isNotBlank()) append(race.subtitle)
                if (subtitleSuffix.isNotBlank()) append("<dark_gray>$subtitleSuffix</dark_gray>")
            }
            if (subtitleText.isNotBlank()) {
                add(messages.parse(subtitleText))
            }
        }
        val headerComponent = Component.join(JoinConfiguration.newlines(), headerLines)
        return DialogBody.item(buildRaceIcon(race))
            .description(DialogBody.plainMessage(headerComponent, 220))
            .showDecorations(false)
            .showTooltip(false)
            .build()
    }

    private fun buildRaceIcon(race: RaceDefinition): ItemStack {
        val builder = DataItemBuilder(race.icon)
        itemModelProvider.apply(builder, ItemVisualSpec(itemModel = race.iconModel))
        return builder.build()
    }

    private fun joinMiniMessageLines(lines: List<String>): Component = Component.join(
        JoinConfiguration.newlines(),
        lines.map { line -> if (line.isEmpty()) Component.empty() else messages.parse(line) },
    )

    private fun openBedrockList(player: Player, isRebirth: Boolean) {
        val races = registry.selectable()
        if (races.isEmpty()) return

        val title = if (isRebirth) "Yggdrasil Rebirth" else "Choose Your Bloodline"
        val content = if (isRebirth) {
            "Select a new bloodline to inspect its powers, or choose Random."
        } else {
            "Choose your Norse heritage. Closing without choosing assigns a random standard bloodline."
        }

        val buttons = races.map { race ->
            val name = toLegacy(race.displayName)
            val sub = toLegacy(race.subtitle)
            val label = if (sub.isNotBlank()) "$name\n$sub" else name
            BedrockFormButton(label = label, iconPath = race.bedrockIcon)
        } + BedrockFormButton(
            label = "§d§lRandom Bloodline\n§7Let fate decide",
            iconPath = registry.settings.ui.randomBedrockIcon,
        )

        val sent = hooks.bedrock.sendSimpleForm(
            playerId = player.uniqueId,
            title = title,
            content = content,
            buttons = buttons,
            onSelect = { index ->
                if (!player.isOnline) return@sendSimpleForm
                if (index in races.indices) {
                    openBedrockDetail(player, races[index], isRebirth)
                } else {
                    assignRandom(player, isRebirth)
                }
            },
            onClose = {
                if (!isRebirth && registry.settings.firstJoin.assignRandomOnDismiss) {
                    assignRandomIfUnchosen(player)
                }
            },
        )

        if (!sent) {
            openJavaList(player, isRebirth)
        }
    }

    private fun openBedrockDetail(player: Player, race: RaceDefinition, isRebirth: Boolean) {
        val title = stripDisplay(race.displayName, race.id)
        val body = buildString {
            if (race.subtitle.isNotBlank()) {
                append(toLegacy(race.subtitle)).append("\n\n")
            }
            race.lore.forEach { line ->
                append(toLegacy(line)).append('\n')
            }
        }.trimEnd()

        val sent = hooks.bedrock.sendModalForm(
            playerId = player.uniqueId,
            title = title,
            content = body,
            confirmText = "§a§lSwear Bloodline",
            backText = "§7Back",
            onConfirm = {
                if (player.isOnline) {
                    confirmSelection(player, race, isRebirth)
                }
            },
            onBack = {
                if (player.isOnline) {
                    openBedrockList(player, isRebirth)
                }
            },
            onClose = {
                if (!isRebirth && registry.settings.firstJoin.assignRandomOnDismiss) {
                    assignRandomIfUnchosen(player)
                }
            },
        )

        if (!sent) {
            openJavaDetail(player, race, isRebirth)
        }
    }

    private fun callbackAction(action: () -> Unit): DialogAction =
        DialogAction.customClick(
            DialogActionCallback { _, audience ->
                val target = audience as? Player
                if (target == null || !target.isOnline) return@DialogActionCallback
                plugin.server.scheduler.runTask(plugin, Runnable { action() })
            },
            ClickCallback.Options.builder()
                .uses(1)
                .lifetime(Duration.ofMinutes(10))
                .build(),
        )

    private fun toLegacy(miniMessage: String): String =
        legacySerializer.serialize(messages.parse(miniMessage))

    private fun plainName(race: RaceDefinition): String =
        stripDisplay(race.displayName, race.id)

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
