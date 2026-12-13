package com.mackodes.yggdrasilcore.core.hooks

import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.geysermc.cumulus.form.ModalForm
import org.geysermc.cumulus.form.SimpleForm
import org.geysermc.cumulus.util.FormImage
import org.geysermc.floodgate.api.FloodgateApi
import java.util.UUID

data class BedrockFormButton(
    val label: String,
    val iconPath: String? = null,
)

interface BedrockHook {
    val available: Boolean
    fun isBedrockPlayer(uuid: UUID): Boolean
    fun isBedrockPlayer(player: Player): Boolean = isBedrockPlayer(player.uniqueId)

    fun sendSimpleForm(
        playerId: UUID,
        title: String,
        content: String,
        buttons: List<BedrockFormButton>,
        onSelect: (Int) -> Unit,
        onClose: () -> Unit = {},
    ): Boolean

    fun sendModalForm(
        playerId: UUID,
        title: String,
        content: String,
        confirmText: String,
        backText: String,
        onConfirm: () -> Unit,
        onBack: () -> Unit,
        onClose: () -> Unit = {},
    ): Boolean
}

object NoOpBedrockHook : BedrockHook {
    override val available: Boolean = false
    override fun isBedrockPlayer(uuid: UUID): Boolean = false

    override fun sendSimpleForm(
        playerId: UUID,
        title: String,
        content: String,
        buttons: List<BedrockFormButton>,
        onSelect: (Int) -> Unit,
        onClose: () -> Unit,
    ): Boolean = false

    override fun sendModalForm(
        playerId: UUID,
        title: String,
        content: String,
        confirmText: String,
        backText: String,
        onConfirm: () -> Unit,
        onBack: () -> Unit,
        onClose: () -> Unit,
    ): Boolean = false
}

class FloodgateBedrockHook(
    private val plugin: Plugin,
) : BedrockHook {
    override val available: Boolean = true

    override fun isBedrockPlayer(uuid: UUID): Boolean = try {
        FloodgateApi.getInstance().isFloodgatePlayer(uuid)
    } catch (_: Throwable) {
        false
    }

    override fun sendSimpleForm(
        playerId: UUID,
        title: String,
        content: String,
        buttons: List<BedrockFormButton>,
        onSelect: (Int) -> Unit,
        onClose: () -> Unit,
    ): Boolean {
        val builder = SimpleForm.builder()
            .title(title)
            .content(content)

        buttons.forEach { button ->
            val icon = button.iconPath?.takeIf { it.isNotBlank() }
            if (icon != null) {
                val type = if (icon.startsWith("http://", ignoreCase = true) || icon.startsWith("https://", ignoreCase = true)) {
                    FormImage.Type.URL
                } else {
                    FormImage.Type.PATH
                }
                builder.button(button.label, type, icon)
            } else {
                builder.button(button.label)
            }
        }

        builder.validResultHandler { response ->
            val clicked = response.clickedButtonId()
            runSync { onSelect(clicked) }
        }
        builder.closedOrInvalidResultHandler { _ ->
            runSync(onClose)
        }

        return try {
            FloodgateApi.getInstance().sendForm(playerId, builder.build())
        } catch (_: Throwable) {
            false
        }
    }

    override fun sendModalForm(
        playerId: UUID,
        title: String,
        content: String,
        confirmText: String,
        backText: String,
        onConfirm: () -> Unit,
        onBack: () -> Unit,
        onClose: () -> Unit,
    ): Boolean {
        val form = ModalForm.builder()
            .title(title)
            .content(content)
            .button1(confirmText)
            .button2(backText)
            .validResultHandler { response ->
                val confirmed = response.clickedFirst()
                runSync {
                    if (confirmed) onConfirm() else onBack()
                }
            }
            .closedOrInvalidResultHandler { _ ->
                runSync(onClose)
            }
            .build()

        return try {
            FloodgateApi.getInstance().sendForm(playerId, form)
        } catch (_: Throwable) {
            false
        }
    }

    private fun runSync(action: () -> Unit) {
        plugin.server.scheduler.runTask(plugin, Runnable { action() })
    }
}
