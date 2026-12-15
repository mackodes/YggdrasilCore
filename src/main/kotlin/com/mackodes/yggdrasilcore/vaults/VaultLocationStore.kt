package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.core.config.MessageService
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.block.Block
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Display
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.logging.Logger

data class VaultBlockKey(
    val world: String,
    val x: Int,
    val y: Int,
    val z: Int,
) {
    fun encode(): String = "$world|$x|$y|$z"

    companion object {
        fun of(block: Block): VaultBlockKey =
            VaultBlockKey(block.world.name, block.x, block.y, block.z)

        fun decode(raw: String): VaultBlockKey? {
            val parts = raw.split('|')
            if (parts.size != 4) return null
            val x = parts[1].toIntOrNull() ?: return null
            val y = parts[2].toIntOrNull() ?: return null
            val z = parts[3].toIntOrNull() ?: return null
            return VaultBlockKey(parts[0], x, y, z)
        }
    }
}

class VaultLocationStore(
    private val plugin: Plugin,
    private val registry: VaultRegistry,
    private val messages: MessageService,
    private val logger: Logger,
) {
    private val file = File(plugin.dataFolder, "vault_locations.yml")
    private val boundBlocks = ConcurrentHashMap<VaultBlockKey, String>()
    private val holograms = ConcurrentHashMap<VaultBlockKey, TextDisplay>()
    private var particleTask: BukkitTask? = null

    fun load() {
        boundBlocks.clear()
        if (!file.exists()) return
        val yaml = YamlConfiguration.loadConfiguration(file)
        val section = yaml.getConfigurationSection("locations") ?: return
        section.getKeys(false).forEach { encoded ->
            val key = VaultBlockKey.decode(encoded) ?: return@forEach
            val vaultId = section.getString(encoded)?.lowercase() ?: return@forEach
            boundBlocks[key] = vaultId
        }
    }

    fun save() {
        plugin.dataFolder.mkdirs()
        val yaml = YamlConfiguration()
        val section = yaml.createSection("locations")
        boundBlocks.forEach { (key, vaultId) ->
            section.set(key.encode(), vaultId)
        }
        yaml.save(file)
    }

    fun getVaultId(block: Block): String? =
        boundBlocks[VaultBlockKey.of(block)]

    fun bind(block: Block, vaultId: String) {
        val key = VaultBlockKey.of(block)
        boundBlocks[key] = vaultId.lowercase()
        save()
        refreshHolograms()
    }

    fun unbind(block: Block): Boolean {
        val key = VaultBlockKey.of(block)
        val removed = boundBlocks.remove(key) != null
        holograms.remove(key)?.let { if (it.isValid) it.remove() }
        if (removed) save()
        return removed
    }

    fun startVisuals() {
        stopVisuals()
        refreshHolograms()
        particleTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tickAmbientParticles() },
            20L,
            20L,
        )
    }

    fun stopVisuals() {
        particleTask?.cancel()
        particleTask = null
        clearHolograms()
    }

    fun refreshHolograms() {
        clearHolograms()
        if (!registry.settings.physicalVaults.enabled || !registry.settings.physicalVaults.hologramsEnabled) {
            return
        }
        boundBlocks.forEach { (key, vaultId) ->
            val vault = registry.get(vaultId) ?: return@forEach
            if (!vault.isPhysicalEnabled(registry.settings)) return@forEach
            val world = Bukkit.getWorld(key.world) ?: return@forEach
            val loc = Location(world, key.x + 0.5, key.y + 1.35, key.z + 0.5)
            runCatching {
                val display = world.spawn(loc, TextDisplay::class.java) { entity ->
                    entity.isPersistent = false
                    entity.billboard = Display.Billboard.CENTER
                    entity.text(
                        messages.parse(
                            "${vault.displayName}\n<gray>Right-Click: Key</gray> <dark_gray>|</dark_gray> <gray>Left-Click: Preview</gray>",
                        ),
                    )
                }
                holograms[key] = display
            }.onFailure { ex ->
                logger.warning("Failed to spawn vault hologram at ${key.encode()}: ${ex.message}")
            }
        }
    }

    private fun clearHolograms() {
        holograms.values.forEach { display ->
            if (display.isValid) display.remove()
        }
        holograms.clear()
    }

    private fun tickAmbientParticles() {
        val phys = registry.settings.physicalVaults
        if (!phys.enabled || !phys.ambientParticles || boundBlocks.isEmpty()) return

        boundBlocks.forEach { (key, vaultId) ->
            val vault = registry.get(vaultId) ?: return@forEach
            if (!vault.isPhysicalEnabled(registry.settings)) return@forEach
            val world = Bukkit.getWorld(key.world) ?: return@forEach
            if (!world.isChunkLoaded(key.x shr 4, key.z shr 4)) return@forEach
            val center = Location(world, key.x + 0.5, key.y + 1.1, key.z + 0.5)
            val hasViewer = world.players.any { it.location.distanceSquared(center) <= 576.0 }
            if (!hasViewer) return@forEach

            val dust = Particle.DustOptions(parseColor(vault.auraColorHex), 1.1f)
            world.spawnParticle(Particle.DUST, center, 2, 0.35, 0.25, 0.35, 0.0, dust)
        }
    }

    private fun parseColor(hex: String): Color {
        val cleaned = hex.trim().removePrefix("#")
        return try {
            Color.fromRGB(cleaned.toInt(16) and 0xFFFFFF)
        } catch (_: Throwable) {
            Color.YELLOW
        }
    }
}
