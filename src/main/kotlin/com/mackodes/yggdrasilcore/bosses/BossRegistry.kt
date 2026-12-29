package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.model.BedrockAttachableSpec
import com.mackodes.yggdrasilcore.core.model.DisplayRigSpec
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import com.mackodes.yggdrasilcore.core.model.RigPartRole
import com.mackodes.yggdrasilcore.core.model.RigPartSpec
import net.kyori.adventure.bossbar.BossBar
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.entity.EntityType
import java.util.logging.Logger

class BossRegistry(
    private val configManager: ConfigManager,
    private val logger: Logger,
) {
    private val definitions = linkedMapOf<String, BossDefinition>()
    var settings: BossSettings = BossSettings()
        private set

    fun reload() {
        val yaml = configManager.load(FILE_NAME)
        val s = yaml.getConfigurationSection("settings")
        val sc = s?.getConfigurationSection("scaling")
        settings = BossSettings(
            maxActiveBosses = (s?.getInt("max-active-bosses", 3) ?: 3).coerceIn(1, 20),
            rigSyncIntervalTicks = (s?.getLong("rig-sync-interval-ticks", 2L) ?: 2L).coerceIn(1L, 10L),
            despawnTimeoutSeconds = (s?.getLong("despawn-timeout-seconds", 0L) ?: 0L).coerceAtLeast(0L),
            bossBarRange = (s?.getDouble("bossbar-range", 72.0) ?: 72.0).coerceIn(16.0, 256.0),
            aggroRange = (s?.getDouble("aggro-range", 44.0) ?: 44.0).coerceIn(12.0, 96.0),
            minContributionPercent = (s?.getDouble("min-contribution-percent", 0.05) ?: 0.05).coerceIn(0.0, 1.0),
            announceSpawn = s?.getBoolean("announce-spawn", true) ?: true,
            announceDefeat = s?.getBoolean("announce-defeat", true) ?: true,
            announcePhaseTwo = s?.getBoolean("announce-phase-two", true) ?: true,
            hideDisplayRigFromBedrock = s?.getBoolean("hide-display-rig-from-bedrock", true) ?: true,
            ambientAuraParticles = s?.getBoolean("ambient-aura-particles", true) ?: true,
            scaling = BossScalingSettings(
                enabled = sc?.getBoolean("enabled", true) ?: true,
                dynamicLiveRescaling = sc?.getBoolean("dynamic-live-rescaling", true) ?: true,
                rescaleIntervalTicks = (sc?.getInt("rescale-interval-ticks", 100) ?: 100).coerceIn(20, 400),
                scanRadius = (sc?.getDouble("scan-radius", 64.0) ?: 64.0).coerceIn(16.0, 128.0),
                healthPerExtraPlayer = (sc?.getDouble("health-per-extra-player", 0.90) ?: 0.90).coerceIn(0.0, 5.0),
                maxHealthMultiplier = (sc?.getDouble("max-health-multiplier", 35.0) ?: 35.0).coerceIn(1.0, 100.0),
                minIncomingDamageScale = (sc?.getDouble("min-incoming-damage-scale", 0.015) ?: 0.015).coerceIn(0.005, 1.0),
                damagePerExtraPlayer = (sc?.getDouble("damage-per-extra-player", 0.008) ?: 0.008).coerceIn(0.0, 0.5),
                maxDamageMultiplier = (sc?.getDouble("max-damage-multiplier", 1.20) ?: 1.20).coerceIn(1.0, 4.0),
                dynamicContributionScaling = sc?.getBoolean("dynamic-contribution-scaling", true) ?: true,
                minFlatContributionDamage = (sc?.getDouble("min-flat-contribution-damage", 30.0) ?: 30.0).coerceAtLeast(0.0),
            ),
        )

        definitions.clear()
        val bossesSec = yaml.getConfigurationSection("bosses") ?: return
        for (rawId in bossesSec.getKeys(false)) {
            val id = rawId.lowercase()
            val sec = bossesSec.getConfigurationSection(rawId) ?: continue
            val parsed = parseBoss(id, sec) ?: continue
            definitions[id] = parsed
        }
    }

    fun get(id: String): BossDefinition? = definitions[id.lowercase()]

    fun all(): List<BossDefinition> = definitions.values.toList()

    fun enabledBosses(): List<BossDefinition> = definitions.values.filter { it.enabled }

    private fun parseBoss(id: String, sec: ConfigurationSection): BossDefinition? {
        val carrierName = sec.getString("carrier", "IRON_GOLEM")?.uppercase() ?: "IRON_GOLEM"
        val carrier = runCatching { EntityType.valueOf(carrierName) }.getOrNull()
        if (carrier == null) {
            logger.warning("Skipping boss '$id': unknown carrier '$carrierName'.")
            return null
        }

        val rig = parseRig(id, sec.getConfigurationSection("rig"))
        if (rig.parts.isEmpty()) {
            logger.warning("Skipping boss '$id': rig has no valid parts.")
            return null
        }

        val phaseOne = parseAbilities(id, sec.getStringList("phase-one-abilities"))
        val phaseTwo = parseAbilities(id, sec.getStringList("phase-two-abilities")).ifEmpty { phaseOne }
        val phaseThreeUltimate = sec.getString("phase-three-ultimate")?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }?.let { raw ->
            runCatching { BossAbilityType.valueOf(raw) }.getOrNull().also { parsed ->
                if (parsed == null) logger.warning("Boss '$id' skipped unknown phase-three-ultimate '$raw'.")
            }
        }

        return BossDefinition(
            id = id,
            enabled = sec.getBoolean("enabled", true),
            displayName = sec.getString("display-name") ?: "<gold>$id</gold>",
            subtitle = sec.getString("subtitle").orEmpty(),
            carrier = carrier,
            invisibleCarrier = sec.getBoolean("invisible-carrier", false),
            scale = sec.getDouble("scale", 1.5).coerceIn(0.5, 4.0),
            maxHealth = sec.getDouble("max-health", 1200.0).coerceAtLeast(20.0),
            attackDamage = sec.getDouble("attack-damage", 16.0).coerceAtLeast(1.0),
            armor = sec.getDouble("armor", 8.0).coerceIn(0.0, 30.0),
            armorToughness = sec.getDouble("armor-toughness", 4.0).coerceIn(0.0, 20.0),
            movementSpeed = sec.getDouble("movement-speed", 0.29).coerceIn(0.1, 0.8),
            knockbackResistance = sec.getDouble("knockback-resistance", 0.85).coerceIn(0.0, 1.0),
            bossBarColor = parseBarColor(sec.getString("bossbar-color"), BossBar.Color.RED),
            phaseTwoColor = parseBarColor(sec.getString("phase-two-color"), BossBar.Color.PURPLE),
            phaseTwoThreshold = sec.getDouble("phase-two-threshold", 0.55).coerceIn(0.25, 0.90),
            phaseThreeColor = parseBarColor(sec.getString("phase-three-color"), BossBar.Color.RED),
            phaseThreeThreshold = sec.getDouble("phase-three-threshold", 0.20).coerceIn(0.05, 0.45),
            abilityCooldownTicks = sec.getLong("ability-cooldown-ticks", 68L).coerceAtLeast(25L),
            phaseTwoCooldownTicks = sec.getLong("phase-two-cooldown-ticks", 46L).coerceAtLeast(20L),
            phaseThreeCooldownTicks = sec.getLong("phase-three-cooldown-ticks", 36L).coerceAtLeast(18L),
            phaseThreeUltimate = phaseThreeUltimate,
            abilityDamageMultiplier = sec.getDouble("ability-damage-multiplier", 1.0).coerceIn(0.2, 3.0),
            debuffDurationMultiplier = sec.getDouble("debuff-duration-multiplier", 1.0).coerceIn(0.2, 2.5),
            debuffMaxAmplifier = sec.getInt("debuff-max-amplifier", 0).coerceIn(0, 3),
            freezeTicksMultiplier = sec.getDouble("freeze-ticks-multiplier", 1.0).coerceIn(0.2, 2.5),
            wardHealPercent = sec.getDouble("ward-heal-percent", 0.015).coerceIn(0.0, 0.15),
            wardResistanceTicks = sec.getInt("ward-resistance-ticks", 60).coerceIn(0, 200),
            wardResistanceAmplifier = sec.getInt("ward-resistance-amplifier", 0).coerceIn(0, 2),
            ambientParticle = parseParticle(sec.getString("ambient-particle"), Particle.FLAME),
            phaseOneAbilities = phaseOne,
            phaseTwoAbilities = phaseTwo,
            rig = rig,
            topRewards = parseRewards(sec.getMapList("top-rewards")),
            participantRewards = parseRewards(sec.getMapList("participant-rewards")),
        )
    }

    private fun parseRig(bossId: String, sec: ConfigurationSection?): DisplayRigSpec {
        if (sec == null) return DisplayRigSpec(emptyList())
        val segmented = sec.getBoolean("segmented-spine", false)
        val spacing = sec.getDouble("segment-spacing", 1.1).coerceIn(0.4, 4.0)
        val trailStart = sec.getDouble("trail-start-offset", 0.0).coerceIn(0.0, 6.0)
        val interp = sec.getInt("interpolation-ticks", 2).coerceIn(1, 10)

        val parts = sec.getMapList("parts").mapNotNull { raw ->
            val type = raw["type"]?.toString()?.uppercase() ?: "BLOCK"
            val matName = raw["material"]?.toString()?.uppercase() ?: return@mapNotNull null
            val material = Material.matchMaterial(matName)
            if (material == null) {
                logger.warning("Boss '$bossId' rig skipped unknown material '$matName'.")
                return@mapNotNull null
            }
            val roleName = raw["role"]?.toString()?.uppercase() ?: "BODY"
            val role = runCatching { RigPartRole.valueOf(roleName) }.getOrDefault(RigPartRole.BODY)
            val offset = parseTripleDouble(raw["offset"], 0.0, 0.0, 0.0)
            val scale = parseTripleDouble(raw["scale"], 1.0, 1.0, 1.0)
            val pitch = (raw["pitch"] as? Number)?.toFloat() ?: 0f
            val yaw = (raw["yaw"] as? Number)?.toFloat() ?: 0f

            if (type == "ITEM") {
                val visual = ItemVisualSpec(
                    itemModel = raw["item-model"]?.toString()?.takeIf { it.isNotBlank() },
                    customModelData = (raw["custom-model-data"] as? Number)?.toInt(),
                    glint = raw["glint"] as? Boolean,
                )
                RigPartSpec.ItemPart(
                    material = material,
                    visual = visual,
                    offsetX = offset.first,
                    offsetY = offset.second,
                    offsetZ = offset.third,
                    scaleX = scale.first.toFloat(),
                    scaleY = scale.second.toFloat(),
                    scaleZ = scale.third.toFloat(),
                    pitchDegrees = pitch,
                    yawDegrees = yaw,
                    role = role,
                )
            } else {
                RigPartSpec.BlockPart(
                    material = material,
                    offsetX = offset.first,
                    offsetY = offset.second,
                    offsetZ = offset.third,
                    scaleX = scale.first.toFloat(),
                    scaleY = scale.second.toFloat(),
                    scaleZ = scale.third.toFloat(),
                    pitchDegrees = pitch,
                    yawDegrees = yaw,
                    role = role,
                )
            }
        }

        val bedrockAttachable = sec.getConfigurationSection("bedrock-model")?.let { bm ->
            if (!bm.getBoolean("enabled", true)) return@let null
            val matName = bm.getString("material", "IRON_HELMET")?.uppercase() ?: "IRON_HELMET"
            val mat = Material.matchMaterial(matName) ?: Material.IRON_HELMET
            BedrockAttachableSpec(
                material = mat,
                visual = ItemVisualSpec(
                    itemModel = bm.getString("item-model")?.takeIf { it.isNotBlank() },
                    customModelData = bm.getInt("custom-model-data", 0).takeIf { it > 0 },
                ),
            )
        }

        return DisplayRigSpec(
            parts = parts,
            segmentedSpine = segmented,
            segmentSpacing = spacing,
            trailStartOffset = trailStart,
            interpolationTicks = interp,
            bedrockAttachable = bedrockAttachable,
        )
    }

    private fun parseAbilities(bossId: String, names: List<String>): List<BossAbilityType> =
        names.mapNotNull { raw ->
            val parsed = runCatching { BossAbilityType.valueOf(raw.trim().uppercase()) }.getOrNull()
            if (parsed == null) {
                logger.warning("Boss '$bossId' skipped unknown ability '$raw'.")
            }
            parsed
        }

    private fun parseRewards(list: List<Map<*, *>>): List<BossRewardDrop> =
        list.mapNotNull { raw ->
            val item = raw["item"]?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val min = ((raw["min"] as? Number)?.toInt() ?: 1).coerceAtLeast(1)
            val max = ((raw["max"] as? Number)?.toInt() ?: min).coerceAtLeast(min)
            val chance = ((raw["chance"] as? Number)?.toDouble() ?: 1.0).coerceIn(0.0, 1.0)
            BossRewardDrop(item = item, min = min, max = max, chance = chance)
        }

    private fun parseBarColor(raw: String?, fallback: BossBar.Color): BossBar.Color {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { BossBar.Color.valueOf(raw.trim().uppercase()) }.getOrDefault(fallback)
    }

    private fun parseParticle(raw: String?, fallback: Particle): Particle {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { Particle.valueOf(raw.trim().uppercase()) }.getOrDefault(fallback)
    }

    private fun parseTripleDouble(raw: Any?, d0: Double, d1: Double, d2: Double): Triple<Double, Double, Double> {
        val list = raw as? List<*> ?: return Triple(d0, d1, d2)
        val x = (list.getOrNull(0) as? Number)?.toDouble() ?: d0
        val y = (list.getOrNull(1) as? Number)?.toDouble() ?: d1
        val z = (list.getOrNull(2) as? Number)?.toDouble() ?: d2
        return Triple(x, y, z)
    }

    companion object {
        const val FILE_NAME = "bosses.yml"
    }
}
