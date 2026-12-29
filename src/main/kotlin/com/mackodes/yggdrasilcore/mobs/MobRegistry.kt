package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.World
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.entity.EntityType
import java.util.logging.Logger

class MobRegistry(
    private val configManager: ConfigManager,
    private val logger: Logger,
) {
    private val definitions = linkedMapOf<String, NorseMobDefinition>()
    private val presets = linkedMapOf<String, DifficultyPreset>()
    private var baseNorseSpawnChance: Double = 0.035
    var settings: MobSettings = MobSettings()
        private set

    fun reload() {
        val yaml = configManager.load(FILE_NAME)
        val s = yaml.getConfigurationSection("settings")
        val legacyMin = (s?.getInt("min-level", 1) ?: 1).coerceIn(1, 100)
        val legacyMax = (s?.getInt("max-level", 20) ?: 20).coerceIn(legacyMin, 100)
        baseNorseSpawnChance = (s?.getDouble("norse-spawn-chance", 0.035) ?: 0.035).coerceIn(0.0, 1.0)

        presets.clear()
        val diffSec = yaml.getConfigurationSection("difficulties")
        if (diffSec != null && diffSec.getKeys(false).isNotEmpty()) {
            diffSec.getKeys(false).forEachIndexed { idx, rawId ->
                val id = rawId.lowercase()
                val base = "difficulties.$rawId"
                if (!yaml.contains("$base.min-level") && !yaml.contains("$base.max-level")) return@forEachIndexed
                val pMin = ((yaml.get("$base.min-level") as? Number)?.toInt() ?: 1).coerceIn(1, 100)
                val pMax = ((yaml.get("$base.max-level") as? Number)?.toInt() ?: pMin).coerceIn(pMin, 100)
                val pChance = (yaml.get("$base.norse-spawn-chance") as? Number)?.toDouble()?.coerceIn(0.0, 1.0)
                presets[id] = DifficultyPreset(
                    id = id,
                    order = (yaml.get("$base.order") as? Number)?.toInt() ?: (idx + 1),
                    displayName = yaml.getString("$base.display-name") ?: "<gold>$id</gold>",
                    subtitle = yaml.getString("$base.subtitle") ?: "",
                    minLevel = pMin,
                    maxLevel = pMax,
                    norseSpawnChance = pChance,
                    dropChanceMultiplier = ((yaml.get("$base.drop-chance-multiplier") as? Number)?.toDouble() ?: 1.0).coerceIn(0.1, 3.0),
                )
            }
        }
        if (presets.isEmpty()) {
            defaultPresets().forEach { presets[it.id] = it }
        }

        val requestedDiff = s?.getString("active-difficulty")?.trim()?.lowercase()
        val active = if (requestedDiff != null) {
            presets[requestedDiff] ?: presets.values.first()
        } else {
            presets.values.first()
        }
        val usePresetRange = diffSec != null || !requestedDiff.isNullOrBlank()
        val minLevel = if (usePresetRange) active.minLevel else legacyMin
        val maxLevel = if (usePresetRange) active.maxLevel else legacyMax
        val activeChance = active.norseSpawnChance ?: baseNorseSpawnChance

        val hostilesList = s?.getStringList("eligible-hostiles").orEmpty()
        val eligible = if (hostilesList.isEmpty()) {
            MobSettings.DEFAULT_ELIGIBLE_HOSTILES
        } else {
            hostilesList.mapNotNullTo(linkedSetOf()) { raw ->
                runCatching { EntityType.valueOf(raw.trim().uppercase()) }.getOrNull()
            }
        }

        val progSec = s?.getConfigurationSection("progression")
        val progression = ProgressionSettings(
            spawnSafeRadiusBlocks = (progSec?.getDouble("spawn-safe-radius-blocks", 300.0) ?: 300.0).coerceIn(0.0, 5000.0),
            spawnSafeMaxHostileLevel = (progSec?.getInt("spawn-safe-max-hostile-level", 12) ?: 12).coerceIn(0, 100),
            tierAwareSpawning = progSec?.getBoolean("tier-aware-spawning", true) ?: true,
            tierScanRadiusBlocks = (progSec?.getDouble("tier-scan-radius-blocks", 48.0) ?: 48.0).coerceIn(16.0, 128.0),
            tier1MaxUnlockLevel = (progSec?.getInt("tier1-max-unlock-level", 15) ?: 15).coerceIn(1, 100),
            tier1MaxMobLevel = (progSec?.getInt("tier1-max-mob-level", 20) ?: 20).coerceIn(1, 100),
            tier2MaxUnlockLevel = (progSec?.getInt("tier2-max-unlock-level", 35) ?: 35).coerceIn(1, 100),
            tier2MaxMobLevel = (progSec?.getInt("tier2-max-mob-level", 40) ?: 40).coerceIn(1, 100),
            applyInNetherAndEnd = progSec?.getBoolean("apply-in-nether-and-end", false) ?: false,
        )

        val acSec = s?.getConfigurationSection("anti-cheese")
        val antiCheese = AntiCheeseSettings(
            enabled = acSec?.getBoolean("enabled", true) ?: true,
            followRangeBlocks = (acSec?.getDouble("follow-range-blocks", 40.0) ?: 40.0).coerceIn(16.0, 64.0),
            rangedWardStartBlocks = (acSec?.getDouble("ranged-ward-start-blocks", 16.0) ?: 16.0).coerceIn(6.0, 48.0),
            rangedWardMaxBlocks = (acSec?.getDouble("ranged-ward-max-blocks", 28.0) ?: 28.0).coerceIn(12.0, 64.0),
            rangedWardMinReduction = (acSec?.getDouble("ranged-ward-min-reduction", 0.35) ?: 0.35).coerceIn(0.0, 0.90),
            rangedWardMaxReduction = (acSec?.getDouble("ranged-ward-max-reduction", 0.60) ?: 0.60).coerceIn(0.0, 0.90),
            counterCooldownSeconds = (acSec?.getInt("counter-cooldown-seconds", 12) ?: 12).coerceIn(3, 30),
            pillarHeightDiffBlocks = (acSec?.getDouble("pillar-height-diff-blocks", 3.5) ?: 3.5).coerceIn(2.0, 12.0),
            pillarHorizontalRangeBlocks = (acSec?.getDouble("pillar-horizontal-range-blocks", 7.5) ?: 7.5).coerceIn(3.0, 16.0),
            outOfCombatRegenDelaySeconds = (acSec?.getInt("out-of-combat-regen-delay-seconds", 14) ?: 14).coerceIn(4, 60),
            outOfCombatRegenPercentPerSec = (acSec?.getDouble("out-of-combat-regen-percent-per-sec", 0.025) ?: 0.025).coerceIn(0.0, 0.25),
        )

        settings = MobSettings(
            scalingEnabled = s?.getBoolean("scaling-enabled", true) ?: true,
            activeDifficulty = active.id,
            minLevel = minLevel,
            maxLevel = maxLevel,
            levelChance = (s?.getDouble("level-chance", 1.0) ?: 1.0).coerceIn(0.0, 1.0),
            scaleSpawnerMobs = s?.getBoolean("scale-spawner-mobs", false) ?: false,
            showHostileLevelTag = s?.getBoolean("show-hostile-level-tag", true) ?: true,
            healthPerLevel = (s?.getDouble("health-per-level", 0.014) ?: 0.014).coerceIn(0.0, 0.25),
            damagePerLevel = (s?.getDouble("damage-per-level", 0.009) ?: 0.009).coerceIn(0.0, 0.20),
            maxSkillDamage = (s?.getDouble("max-skill-damage", 18.0) ?: 18.0).coerceIn(0.0, 200.0),
            armorPer10Levels = (s?.getDouble("armor-per-10-levels", 0.5) ?: 0.5).coerceIn(0.0, 4.0),
            xpBonusPerLevel = (s?.getDouble("xp-bonus-per-level", 0.02) ?: 0.02).coerceIn(0.0, 0.25),
            announceRangeChange = s?.getBoolean("announce-range-change", true) ?: true,
            norseMobsEnabled = s?.getBoolean("norse-mobs-enabled", true) ?: true,
            norseSpawnChance = activeChance,
            maxActiveNorseMobs = (s?.getInt("max-active-norse-mobs", 24) ?: 24).coerceIn(1, 200),
            maxNorsePerChunk = (s?.getInt("max-norse-per-chunk", 1) ?: 1).coerceIn(1, 10),
            skillTickIntervalTicks = (s?.getLong("skill-tick-interval-ticks", 20L) ?: 20L).coerceIn(10L, 60L),
            showHealthInName = s?.getBoolean("show-health-in-name", true) ?: true,
            globalSkillLockMs = (s?.getLong("global-skill-lock-ms", 3500L) ?: 3500L).coerceIn(500L, 10000L),
            enrageHealthThreshold = (s?.getDouble("enrage-health-threshold", 0.50) ?: 0.50).coerceIn(0.10, 0.90),
            enrageDamageMultiplier = (s?.getDouble("enrage-damage-multiplier", 1.12) ?: 1.12).coerceIn(1.0, 2.5),
            enrageCooldownMultiplier = (s?.getDouble("enrage-cooldown-multiplier", 0.85) ?: 0.85).coerceIn(0.35, 1.0),
            enrageSpeedBonus = (s?.getDouble("enrage-speed-bonus", 0.02) ?: 0.02).coerceIn(0.0, 0.15),
            enrageResistanceTicks = (s?.getInt("enrage-resistance-ticks", 40) ?: 40).coerceIn(0, 200),
            enrageResistanceAmplifier = (s?.getInt("enrage-resistance-amplifier", 0) ?: 0).coerceIn(0, 2),
            warcryBuffDurationTicks = (s?.getInt("warcry-buff-duration-ticks", 70) ?: 70).coerceIn(20, 200),
            warcryGrantResistance = s?.getBoolean("warcry-grant-resistance", false) ?: false,
            seidrWardHealPercent = (s?.getDouble("seidr-ward-heal-percent", 0.06) ?: 0.06).coerceIn(0.0, 0.30),
            soulSiphonHealPercent = (s?.getDouble("soul-siphon-heal-percent", 0.05) ?: 0.05).coerceIn(0.0, 0.25),
            soulSiphonMaxHealPercent = (s?.getDouble("soul-siphon-max-heal-percent", 0.12) ?: 0.12).coerceIn(0.0, 0.50),
            passiveOnHitCooldownMs = (s?.getLong("passive-on-hit-cooldown-ms", 6000L) ?: 6000L).coerceIn(1000L, 20000L),
            skillDebuffMaxAmplifier = (s?.getInt("skill-debuff-max-amplifier", 0) ?: 0).coerceIn(0, 2),
            progression = progression,
            antiCheese = antiCheese,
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

    fun activePreset(): DifficultyPreset =
        presets[settings.activeDifficulty] ?: presets.values.firstOrNull() ?: defaultPresets().first()

    fun getPreset(id: String): DifficultyPreset? = presets[id.lowercase()]

    fun allPresets(): List<DifficultyPreset> = presets.values.sortedBy { it.order }

    fun setDifficulty(presetId: String): DifficultyPreset? {
        val preset = presets[presetId.lowercase()] ?: return null
        settings = settings.copy(
            activeDifficulty = preset.id,
            minLevel = preset.minLevel,
            maxLevel = preset.maxLevel,
            norseSpawnChance = preset.norseSpawnChance ?: baseNorseSpawnChance,
        )
        val yaml = configManager.get(FILE_NAME)
        yaml.set("settings.active-difficulty", preset.id)
        configManager.save(FILE_NAME)
        return preset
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

        val secondaryRaw = sec.getString("secondary-skill")?.trim()?.uppercase()
        val secondarySkill = if (secondaryRaw.isNullOrEmpty() || secondaryRaw == "NONE") {
            NorseMobSkill.NONE
        } else {
            runCatching { NorseMobSkill.valueOf(secondaryRaw) }.getOrElse {
                logger.warning("Norse mob '$id': unknown secondary-skill '$secondaryRaw', defaulting to NONE.")
                NorseMobSkill.NONE
            }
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
            baseArmorToughness = sec.getDouble("base-armor-toughness", 2.0).coerceIn(0.0, 16.0),
            knockbackResistance = sec.getDouble("knockback-resistance", 0.40).coerceIn(0.0, 1.0),
            movementSpeed = sec.getDouble("movement-speed", 0.26).coerceIn(0.15, 0.5),
            minUnlockLevel = sec.getInt("min-unlock-level", 1).coerceIn(1, 100),
            dimensions = dimensions,
            biomeKeywords = biomeKeywords,
            minY = if (sec.contains("min-y")) sec.getDouble("min-y") else null,
            maxY = if (sec.contains("max-y")) sec.getDouble("max-y") else null,
            weapon = parseMaterial(sec.getString("weapon")),
            helmet = parseMaterial(sec.getString("helmet")),
            chestplate = parseMaterial(sec.getString("chestplate")),
            leggings = parseMaterial(sec.getString("leggings")),
            boots = parseMaterial(sec.getString("boots")),
            equipmentAsset = sec.getString("equipment-asset")?.trim()?.takeIf { it.isNotEmpty() },
            weaponModel = sec.getString("weapon-model")?.trim()?.takeIf { it.isNotEmpty() },
            weaponCustomModelData = sec.getInt("weapon-custom-model-data", 0).takeIf { it > 0 },
            ambientParticle = sec.getString("ambient-particle")?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
                ?.let { runCatching { Particle.valueOf(it) }.getOrNull() },
            skill = skill,
            skillCooldownSeconds = sec.getInt("skill-cooldown-seconds", 9).coerceIn(3, 60),
            secondarySkill = secondarySkill,
            secondaryCooldownSeconds = sec.getInt("secondary-cooldown-seconds", 10).coerceIn(3, 60),
            skillDamageMultiplier = sec.getDouble("skill-damage-multiplier", 1.0).coerceIn(0.2, 4.0),
            projectileResistance = sec.getDouble("projectile-resistance", 0.0).coerceIn(0.0, 0.9),
            magicResistance = sec.getDouble("magic-resistance", 0.0).coerceIn(0.0, 0.9),
            thornsDamage = sec.getDouble("thorns-damage", 0.0).coerceIn(0.0, 20.0),
            enragedThornsDamage = sec.getDouble("enraged-thorns-damage", 0.0).coerceIn(0.0, 20.0),
            fireImmune = sec.getBoolean("fire-immune", false),
            fallImmune = sec.getBoolean("fall-immune", false),
            poisonWitherImmune = sec.getBoolean("poison-wither-immune", false),
            lightningImmune = sec.getBoolean("lightning-immune", false),
            enrageRoarRadius = sec.getDouble("enrage-roar-radius", 4.5).coerceIn(0.0, 12.0),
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

        private fun defaultPresets(): List<DifficultyPreset> = listOf(
            DifficultyPreset("midgard", 1, "<green><bold>Dawn of Midgard</bold></green>", "Peaceful Beginnings", 1, 20, 0.025, 1.00),
            DifficultyPreset("jotunheim", 2, "<aqua><bold>Frost of Jötunheim</bold></aqua>", "The Giants Stir", 15, 40, 0.035, 1.10),
            DifficultyPreset("helheim", 3, "<dark_purple><bold>Shadow of Helheim</bold></dark_purple>", "The Dead Rise", 35, 60, 0.045, 1.20),
            DifficultyPreset("fimbulwinter", 4, "<blue><bold>Fimbulwinter</bold></blue>", "The Endless Winter", 55, 80, 0.055, 1.35),
            DifficultyPreset("ragnarok", 5, "<dark_red><bold>Ragnarök</bold></dark_red>", "Twilight of the Gods", 75, 100, 0.070, 1.50),
        )
    }
}
