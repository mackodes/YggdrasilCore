package com.mackodes.yggdrasilcore.core.config

import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.title.Title
import java.time.Duration

class MessageService(
    private val configManager: ConfigManager,
) {
    private val miniMessage = MiniMessage.miniMessage()

    fun parse(template: String, vararg resolvers: TagResolver): Component =
        miniMessage.deserialize(template, *resolvers)

    fun parseItemText(template: String, vararg resolvers: TagResolver): Component =
        parse(template, *resolvers).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)

    fun raw(path: String): String =
        configManager.messagesConfig().getString(path) ?: "<red>Missing message: $path</red>"

    fun component(path: String, vararg resolvers: TagResolver): Component =
        parse(raw(path), *resolvers)

    fun prefixed(path: String, vararg resolvers: TagResolver): Component {
        val prefix = configManager.messagesConfig().getString("prefix").orEmpty()
        return parse(prefix + raw(path), *resolvers)
    }

    fun send(audience: Audience, path: String, vararg resolvers: TagResolver) {
        audience.sendMessage(prefixed(path, *resolvers))
    }

    fun sendRaw(audience: Audience, path: String, vararg resolvers: TagResolver) {
        audience.sendMessage(component(path, *resolvers))
    }

    fun actionBar(audience: Audience, template: String, vararg resolvers: TagResolver) {
        audience.sendActionBar(parse(template, *resolvers))
    }

    fun title(
        audience: Audience,
        titleTemplate: String,
        subtitleTemplate: String = "",
        fadeIn: Duration = Duration.ofMillis(250),
        stay: Duration = Duration.ofMillis(1800),
        fadeOut: Duration = Duration.ofMillis(400),
        vararg resolvers: TagResolver,
    ) {
        val title = Title.title(
            parse(titleTemplate, *resolvers),
            parse(subtitleTemplate, *resolvers),
            Title.Times.times(fadeIn, stay, fadeOut),
        )
        audience.showTitle(title)
    }

    companion object {
        fun placeholder(key: String, value: String): TagResolver = Placeholder.unparsed(key, value)
        fun componentPlaceholder(key: String, value: Component): TagResolver = Placeholder.component(key, value)
    }
}
