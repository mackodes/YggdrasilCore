package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Color
import org.bukkit.GameMode
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPotionEffectEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleSneakEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RaceOverheadIndicator(
    private val plugin: Plugin,
    private val registry: RaceRegistry,
    private val raceManager: RaceManager,
    private val keys: PluginKeys,
    private val messages: MessageService,
    private val hooks: HookRegistry,
) : Listener {
    private val displaysByPlayer = ConcurrentHashMap<UUID, TextDisplay>()
    private val lastRenderedMeta = ConcurrentHashMap<UUID, String>()
    private val hiddenViewers: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
    private var metaRefreshTask: BukkitTask? = null

    fun start() {
        purgeOrphans()
        raceManager.registerTierChangeListener(LISTENER_KEY) { player ->
            refresh(player)
        }
        refreshAll()
        metaRefreshTask?.cancel()
        metaRefreshTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { refreshChangedMeta() },
            META_CHECK_INTERVAL_TICKS,
            META_CHECK_INTERVAL_TICKS,
        )
    }

    fun stop() {
        metaRefreshTask?.cancel()
        metaRefreshTask = null
        raceManager.unregisterTierChangeListener(LISTENER_KEY)
        displaysByPlayer.values.forEach { display ->
            if (display.isValid) display.remove()
        }
        displaysByPlayer.clear()
        lastRenderedMeta.clear()
        hiddenViewers.clear()
        purgeOrphans()
    }

    fun isTagsHiddenFor(viewerId: UUID): Boolean = viewerId in hiddenViewers

    fun toggleViewerTags(viewer: Player): Boolean =
        setViewerTagsVisible(viewer, viewer.uniqueId in hiddenViewers)

    fun setViewerTagsVisible(viewer: Player, visible: Boolean): Boolean {
        if (!visible) {
            hiddenViewers.add(viewer.uniqueId)
            displaysByPlayer.values.forEach { display ->
                if (display.isValid) viewer.hideEntity(plugin, display)
            }
            return false
        }
        hiddenViewers.remove(viewer.uniqueId)
        val showToSelf = registry.settings.overheadIndicator.showToSelf
        displaysByPlayer.forEach { (ownerId, display) ->
            if (!display.isValid) return@forEach
            if (ownerId == viewer.uniqueId && !showToSelf) {
                viewer.hideEntity(plugin, display)
            } else {
                viewer.showEntity(plugin, display)
            }
        }
        return true
    }

    fun refreshAll() {
        plugin.server.onlinePlayers.forEach { refresh(it) }
    }

    fun refresh(player: Player) {
        val settings = registry.settings.overheadIndicator
        if (!shouldShow(player, settings)) {
            remove(player.uniqueId)
            return
        }

        val race = raceManager.getPlayerRace(player.uniqueId) ?: run {
            remove(player.uniqueId)
            return
        }

        val prefixRaw = hooks.chatMeta.prefix(player)
        val suffixRaw = hooks.chatMeta.suffix(player)
        lastRenderedMeta[player.uniqueId] = "$prefixRaw|$suffixRaw"

        val component = buildTwoLineLabel(
            player = player,
            race = race,
            tier = raceManager.getPlayerTier(player.uniqueId),
            settings = settings,
            prefixRaw = prefixRaw,
            suffixRaw = suffixRaw,
        )
        val viewRange = (settings.viewRangeBlocks / 64.0).toFloat().coerceIn(0.05f, 2.0f)
        val opacity = settings.textOpacity.coerceIn(30, 255).toByte()
        val transform = Transformation(
            Vector3f(0f, settings.yOffset, 0f),
            Quaternionf(),
            Vector3f(settings.scale, settings.scale, settings.scale),
            Quaternionf(),
        )

        val existing = displaysByPlayer[player.uniqueId]
        if (existing != null &&
            existing.isValid &&
            existing.world == player.world &&
            existing.vehicle?.uniqueId == player.uniqueId
        ) {
            existing.text(component)
            existing.viewRange = viewRange
            existing.textOpacity = opacity
            existing.transformation = transform
            syncOwnerVisibility(player, existing, settings.showToSelf && player.uniqueId !in hiddenViewers)
            return
        }

        remove(player.uniqueId)
        val display = player.world.spawn(player.location, TextDisplay::class.java) { td ->
            td.isPersistent = false
            td.billboard = Display.Billboard.CENTER
            td.isSeeThrough = false
            td.isShadowed = true
            td.backgroundColor = Color.fromARGB(0, 0, 0, 0)
            td.textOpacity = opacity
            td.viewRange = viewRange
            td.text(component)
            td.transformation = transform
            td.persistentDataContainer.set(keys.raceOverheadOwner, PersistentDataType.STRING, player.uniqueId.toString())
        }
        player.addPassenger(display)
        syncVisibilityOnSpawn(player, display, settings.showToSelf)
        displaysByPlayer[player.uniqueId] = display
    }

    private fun refreshChangedMeta() {
        if (displaysByPlayer.isEmpty()) return
        plugin.server.onlinePlayers.forEach { player ->
            if (!displaysByPlayer.containsKey(player.uniqueId)) return@forEach
            val metaKey = "${hooks.chatMeta.prefix(player)}|${hooks.chatMeta.suffix(player)}"
            if (lastRenderedMeta[player.uniqueId] != metaKey) {
                refresh(player)
            }
        }
    }

    private fun remove(playerId: UUID) {
        lastRenderedMeta.remove(playerId)
        displaysByPlayer.remove(playerId)?.let { display ->
            if (display.isValid) display.remove()
        }
    }

    private fun shouldShow(player: Player, settings: OverheadIndicatorSettings): Boolean {
        if (!settings.enabled || !player.isOnline || player.isDead) return false
        if (player.gameMode == GameMode.SPECTATOR) return false
        if (player.isInvisible || player.hasPotionEffect(PotionEffectType.INVISIBILITY)) return false
        if (settings.hideWhenSneaking && player.isSneaking) return false
        if (raceManager.isSuppressed(player.uniqueId)) return false
        return raceManager.getPlayerRace(player.uniqueId) != null
    }

    private fun buildTwoLineLabel(
        player: Player,
        race: RaceDefinition,
        tier: Int,
        settings: OverheadIndicatorSettings,
        prefixRaw: String,
        suffixRaw: String,
    ): Component {
        val plainName = race.displayName.replace(TAG_REGEX, "").ifBlank { race.id }
        val raceHex = MUTED_RACE_COLORS[race.id] ?: DEFAULT_MUTED_RACE_COLOR
        val raceMuted = "<$raceHex>$plainName</$raceHex>"
        val tierLabel = if (race.legendary) "Mythic" else RaceTier.displayName(tier)
        val tierHex = when {
            race.legendary || tier >= RaceTier.MASTER -> "#CCB07A"
            tier >= RaceTier.TIER_III -> "#B3A0CC"
            tier >= RaceTier.TIER_II -> "#93B8D4"
            else -> "#9CA3AF"
        }
        val topLineRaw = settings.format
            .replace("<race_muted>", raceMuted)
            .replace("<race>", race.displayName)
            .replace("<tier>", tierLabel)
            .replace("<tier_color>", "<$tierHex>")
            .replace("</tier_color>", "</$tierHex>")
        val topLine = messages.parse(topLineRaw)

        val prefixComp = parseMetaComponent(prefixRaw)
        val suffixComp = parseMetaComponent(suffixRaw)
        val nameComp = Component.text(player.name, NamedTextColor.WHITE)
        val bottomLine = Component.empty()
            .append(prefixComp)
            .append(nameComp)
            .append(suffixComp)

        return Component.empty()
            .append(topLine)
            .append(Component.newline())
            .append(bottomLine)
    }

    private fun parseMetaComponent(raw: String): Component {
        if (raw.isEmpty()) return Component.empty()
        val hasLegacy = '&' in raw || '\u00A7' in raw
        val hasMini = '<' in raw && '>' in raw
        return when {
            hasMini && !hasLegacy -> messages.parse(raw)
            hasLegacy -> {
                val normalized = raw.replace('\u00A7', '&')
                LEGACY_SERIALIZER.deserialize(normalized)
            }
            else -> Component.text(raw)
        }
    }

    private fun syncOwnerVisibility(player: Player, display: TextDisplay, showToSelf: Boolean) {
        if (showToSelf) {
            player.showEntity(plugin, display)
        } else {
            player.hideEntity(plugin, display)
        }
    }

    private fun syncVisibilityOnSpawn(owner: Player, display: TextDisplay, showToSelf: Boolean) {
        syncOwnerVisibility(owner, display, showToSelf && owner.uniqueId !in hiddenViewers)
        hiddenViewers.forEach { viewerId ->
            if (viewerId == owner.uniqueId) return@forEach
            val viewer = plugin.server.getPlayer(viewerId) ?: return@forEach
            if (viewer.isOnline) viewer.hideEntity(plugin, display)
        }
    }

    private fun purgeOrphans() {
        val activeIds = displaysByPlayer.values.mapTo(HashSet()) { it.uniqueId }
        plugin.server.worlds.forEach { world ->
            world.getEntitiesByClass(TextDisplay::class.java).forEach { entity ->
                if (entity.persistentDataContainer.has(keys.raceOverheadOwner, PersistentDataType.STRING) &&
                    entity.uniqueId !in activeIds
                ) {
                    entity.remove()
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable { if (player.isOnline) refresh(player) },
            20L,
        )
        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable { if (player.isOnline) refresh(player) },
            45L,
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(event: PlayerQuitEvent) {
        hiddenViewers.remove(event.player.uniqueId)
        remove(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onDeath(event: PlayerDeathEvent) {
        remove(event.player.uniqueId)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onRespawn(event: PlayerRespawnEvent) {
        val player = event.player
        remove(player.uniqueId)
        plugin.server.scheduler.runTask(
            plugin,
            Runnable { if (player.isOnline) refresh(player) },
        )
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onChangedWorld(event: PlayerChangedWorldEvent) {
        val player = event.player
        remove(player.uniqueId)
        plugin.server.scheduler.runTask(
            plugin,
            Runnable { if (player.isOnline) refresh(player) },
        )
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) {
        val player = event.player
        val existing = displaysByPlayer[player.uniqueId]
        val crossWorld = event.from.world != event.to.world
        if (crossWorld || (existing != null && existing.vehicle?.uniqueId != player.uniqueId)) {
            if (crossWorld) remove(player.uniqueId)
            plugin.server.scheduler.runTask(
                plugin,
                Runnable { if (player.isOnline) refresh(player) },
            )
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onGameModeChange(event: PlayerGameModeChangeEvent) {
        val player = event.player
        plugin.server.scheduler.runTask(
            plugin,
            Runnable { if (player.isOnline) refresh(player) },
        )
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onToggleSneak(event: PlayerToggleSneakEvent) {
        if (!registry.settings.overheadIndicator.hideWhenSneaking) return
        val player = event.player
        plugin.server.scheduler.runTask(
            plugin,
            Runnable { if (player.isOnline) refresh(player) },
        )
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPotionEffect(event: EntityPotionEffectEvent) {
        val player = event.entity as? Player ?: return
        val changedType = event.newEffect?.type ?: event.oldEffect?.type ?: event.modifiedType
        if (changedType != PotionEffectType.INVISIBILITY) return
        plugin.server.scheduler.runTask(
            plugin,
            Runnable { if (player.isOnline) refresh(player) },
        )
    }

    companion object {
        private const val LISTENER_KEY = "overhead_indicator"
        private const val META_CHECK_INTERVAL_TICKS = 200L
        private const val DEFAULT_MUTED_RACE_COLOR = "#C2CAD4"
        private val TAG_REGEX = Regex("<[^>]+>")
        private val LEGACY_SERIALIZER: LegacyComponentSerializer = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build()
        private val MUTED_RACE_COLORS = mapOf(
            "valkyrie_sworn" to "#9FC5D6",
            "einjar_born" to "#C99595",
            "skald_weaver" to "#BFA5CC",
            "fjord_voyager" to "#92B4D4",
            "yggdrasil_verdant" to "#97BF9E",
            "vanaheim_seer" to "#CCB888",
            "allfathers_chosen" to "#8EBCC9",
            "thunder_sworn" to "#D1C186",
            "tricksters_shadow" to "#B39AC9",
            "helheim_sovereign" to "#8CA5C9",
            "bifrost_warden" to "#D4B47C",
        )
    }
}
