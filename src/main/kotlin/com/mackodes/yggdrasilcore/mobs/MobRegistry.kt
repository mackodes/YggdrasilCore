package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.entity.EntityType
import java.util.logging.Logger

class MobRegistry(
    private val configManager: ConfigManager,
    private val logger: Logger,
) {
    private val definitions = linkedMapOf<String, NorseMobDefinition>()
    var settings: MobSettings = MobSettings()
        private set

    fun reload() {
        val yaml = configManager.load(FILE_NAME)
        val s = yaml.getConfigurationSection("settings")
        val minLevel = (s?.getInt("min-level", 1) ?: 1).coerceIn(1, 100)
        val maxLevel = (s?.getInt("max-level", 10) ?: 10).coerceIn(minLevel, 100)
        val hostilesList = s?.getStringList("eligible-hostiles").orEmpty()
        val eligible = if (hostilesList.isEmpty()) {
            MobSettings.DEFAULT_ELIGIBLE_HOSTILES
        } else {
            hostilesList.mapNotNullTo(linkedSetOf()) { raw ->
                runCatching { EntityType.valueOf(raw.trim().uppercase()) }.getOrNull()
            }
        }

        settings = MobSettings(
            scalingEnabled = s?.getBoolean("scaling-enabled", true) ?: true,
            minLevel = minLevel,
            maxLevel = maxLevel,
            levelChance = (s?.getDouble("level-chance", 1.0) ?: 1.0).coerceIn(0.0, 1.0),
            scaleSpawnerMobs = s?.getBoolean("scale-spawner-mobs", false) ?: false,
            showHostileLevelTag = s?.getBoolean("show-hostile-level-tag", true) ?: true,
            healthPerLevel = (s?.getDouble("health-per-level", 0.025) ?: 0.025).coerceIn(0.0, 0.25),
            damagePerLevel = (s?.getDouble("damage-per-level", 0.018) ?: 0.018).coerceIn(0.0, 0.20),
            armorPer10Levels = (s?.getDouble("armor-per-10-levels", 0.8) ?: 0.8).coerceIn(0.0, 4.0),
            xpBonusPerLevel = (s?.getDouble("xp-bonus-per-level", 0.02) ?: 0.02).coerceIn(0.0, 0.25),
            announceRangeChange = s?.getBoolean("announce-range-change", true) ?: true,
            norseMobsEnabled = s?.getBoolean("norse-mobs-enabled", true) ?: true,
            norseSpawnChance = (s?.getDouble("norse-spawn-chance", 0.05) ?: 0.05).coerceIn(0.0, 1.0),
            maxActiveNorseMobs = (s?.getInt("max-active-norse-mobs", 40) ?: 40).coerceIn(1, 200),
            maxNorsePerChunk = (s?.getInt("max-norse-per-chunk", 2) ?: 2).coerceIn(1, 10),
            skillTickIntervalTicks = (s?.getLong("skill-tick-interval-ticks", 20L) ?: 20L).coerceIn(10L, 60L),
            eligibleHostiles = eligible,
        )

        definitions.clear()
        val mobsSec = yaml.getConfigurationSection("norse-mobs") ?: return
        for (rawId in mobsSec.getKeys(false)) {
            val id = rawId.lowercase()
            val sec = mobsSec.getConfigurationSection(rawId) ?: continue
            val parsed = parseMob(id, sec) ?: continue
            definitions[id] = parsed
        }
    }

    fun updateRange(newMin: Int, newMax: Int) {
        val clampedMin = newMin.coerceIn(1, 100)
        val clampedMax = newMax.coerceIn(clampedMin, 100)
        settings = settings.copy(minLevel = clampedMin, maxLevel = clampedMax)
        val yaml = configManager.get(FILE_NAME)
        yaml.set("settings.min-level", clampedMin)
        yaml.set("settings.max-level", clampedMax)
        configManager.save(FILE_NAME)
    }

    fun setScalingEnabled(enabled: Boolean) {
        settings = settings.copy(scalingEnabled = enabled)
        val yaml = configManager.get(FILE_NAME)
        yaml.set("settings.scaling-enabled", enabled)
        configManager.save(FILE_NAME)
    }

    fun get(id: String): NorseMobDefinition? = definitions[id.lowercase()]

    fun all(): List<NorseMobDefinition> = definitions.values.toList()

    fun enabledMobs(): List<NorseMobDefinition> = definitions.values.filter { it.enabled }

    private fun parseMob(id: String, sec: ConfigurationSection): NorseMobDefinition? {
        val carrierName = sec.getString("carrier", "ZOMBIE")?.uppercase() ?: "ZOMBIE"
        val carrier = runCatching { EntityType.valueOf(carrierName) }.getOrNull()
        if (carrier == null) {
            logger.warning("Skipping Norse mob '$id': unknown carrier '$carrierName'.")
            return null
        }

        val skillName = sec.getString("skill", "GRAVE_CLEAVE")?.uppercase() ?: "GRAVE_CLEAVE"
        val skill = runCatching { NorseMobSkill.valueOf(skillName) }.getOrNull()
        if (skill == null) {
            logger.warning("Skipping Norse mob '$id': unknown skill '$skillName'.")
            return null
        }

        val dimensions = sec.getStringList("dimensions").mapNotNullTo(linkedSetOf()) { raw ->
            runCatching { World.Environment.valueOf(raw.trim().uppercase()) }.getOrNull()
        }
        val biomeKeywords = sec.getStringList("biomes").map { it.trim().lowercase() }.filter { it.isNotEmpty() }

        return NorseMobDefinition(
            id = id,
            enabled = sec.getBoolean("enabled", true),
            displayName = sec.getString("display-name") ?: "<gold>$id</gold>",
            carrier = carrier,
            scale = sec.getDouble("scale", 1.08).coerceIn(0.6, 2.0),
            baseHealth = sec.getDouble("base-health", 36.0).coerceAtLeast(10.0),
            baseDamage = sec.getDouble("base-damage", 7.0).coerceAtLeast(1.0),
            baseArmor = sec.getDouble("base-armor", 4.0).coerceIn(0.0, 20.0),
            movementSpeed = sec.getDouble("movement-speed", 0.26).coerceIn(0.15, 0.5),
            minUnlockLevel = sec.getInt("min-unlock-level", 1).coerceIn(1, 100),
            dimensions = dimensions,
            biomeKeywords = biomeKeywords,
            minY = if (sec.contains("min-y")) sec.getDouble("min-y") else null,
            maxY = if (sec.contains("max-y")) sec.getDouble("max-y") else null,
            weapon = parseMaterial(sec.getString("weapon")),
            helmet = parseMaterial(sec.getString("helmet")),
            chestplate = parseMaterial(sec.getString("chestplate")),
            skill = skill,
            skillCooldownSeconds = sec.getInt("skill-cooldown-seconds", 9).coerceIn(3, 60),
            drops = parseDrops(sec.getMapList("drops")),
        )
    }

    private fun parseMaterial(raw: String?): Material? {
        if (raw.isNullOrBlank()) return null
        return Material.matchMaterial(raw.trim().uppercase())
    }

    private fun parseDrops(list: List<Map<*, *>>): List<MobDropSpec> =
        list.mapNotNull { raw ->
            val item = raw["item"]?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val min = ((raw["min"] as? Number)?.toInt() ?: 1).coerceAtLeast(1)
            val max = ((raw["max"] as? Number)?.toInt() ?: min).coerceAtLeast(min)
            val chance = ((raw["chance"] as? Number)?.toDouble() ?: 1.0).coerceIn(0.0, 1.0)
            MobDropSpec(item = item, min = min, max = max, chance = chance)
        }

    companion object {
        const val FILE_NAME = "mobs.yml"
    }
}
