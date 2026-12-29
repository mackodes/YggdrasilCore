package com.mackodes.yggdrasilcore.artifacts

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import java.util.logging.Logger

class ArtifactRegistry(
    private val configManager: ConfigManager,
    private val keys: PluginKeys?,
    private val messages: MessageService?,
    private val itemModelProvider: VanillaItemModelProvider?,
    private val logger: Logger,
) {
    private val definitions = linkedMapOf<String, ArtifactDefinition>()

    fun reload() {
        val yaml = configManager.load(FILE_NAME)
        val root = yaml.getConfigurationSection("artifacts")
        if (root == null) {
            logger.warning("No 'artifacts' section found in $FILE_NAME.")
            definitions.clear()
            return
        }

        val next = linkedMapOf<String, ArtifactDefinition>()
        root.getKeys(false).forEach { rawId ->
            val section = root.getConfigurationSection(rawId) ?: return@forEach
            val id = rawId.lowercase()
            val def = parseArtifact(id, section) ?: return@forEach
            next[id] = def
        }

        definitions.clear()
        definitions.putAll(next)
        logger.info("Loaded ${definitions.size} mythic artifact(s) from $FILE_NAME.")
    }

    fun get(id: String): ArtifactDefinition? = definitions[id.lowercase()]

    fun all(): List<ArtifactDefinition> = definitions.values.toList()

    fun getArtifactId(item: ItemStack?): String? {
        val activeKeys = keys ?: return null
        if (item == null || item.type.isAir) return null
        return item.persistentDataContainer.get(activeKeys.artifactId, PersistentDataType.STRING)
    }

    fun resolve(item: ItemStack?): ArtifactDefinition? {
        val id = getArtifactId(item) ?: return null
        return get(id)
    }

    fun createItem(def: ArtifactDefinition, amount: Int = 1): ItemStack {
        val activeKeys = requireNotNull(keys) { "PluginKeys required to build artifact items" }
        val activeMessages = requireNotNull(messages) { "MessageService required to build artifact items" }
        val builder = DataItemBuilder(def.material, amount.coerceIn(1, 64))
            .displayName(activeMessages.parseItemText(def.displayName))
            .lore(def.lore.map { activeMessages.parseItemText(it) })
            .maxStackSize(1)
            .pdcString(activeKeys.artifactId, def.id)
        if (def.unbreakable) {
            builder.unbreakable(true)
        }
        itemModelProvider?.apply(builder, def.visual)
        if (def.type == ArtifactType.IVALDIS_REPEATER && def.stats.quickChargeLevel > 0) {
            builder.edit { stack ->
                stack.addUnsafeEnchantment(Enchantment.QUICK_CHARGE, def.stats.quickChargeLevel.coerceIn(1, 5))
            }
        }
        return builder.build()
    }

    private fun parseArtifact(id: String, section: ConfigurationSection): ArtifactDefinition? {
        val rawType = section.getString("type")?.uppercase() ?: id.uppercase()
        val type = try {
            ArtifactType.valueOf(rawType)
        } catch (_: IllegalArgumentException) {
            logger.warning("Unknown artifact type '$rawType' for '$id'; skipping.")
            return null
        }

        val matName = section.getString("material") ?: "NETHERITE_SWORD"
        val material = Material.matchMaterial(matName) ?: run {
            logger.warning("Invalid material '$matName' for artifact '$id', defaulting to NETHERITE_SWORD.")
            Material.NETHERITE_SWORD
        }

        val cmd = section.getInt("custom-model-data", 0).takeIf { it > 0 }
        val stats = section.getConfigurationSection("stats")

        return ArtifactDefinition(
            id = id,
            type = type,
            displayName = section.getString("display-name") ?: id,
            subtitle = section.getString("subtitle") ?: "",
            material = material,
            visual = ItemVisualSpec(
                itemModel = section.getString("item-model")?.takeIf { it.isNotBlank() } ?: "artifact_$id",
                customModelData = cmd,
                glint = section.getBoolean("glint", true),
            ),
            unbreakable = section.getBoolean("unbreakable", false),
            cooldownSeconds = section.getLong("cooldown-seconds", 0L).coerceAtLeast(0L),
            lore = section.getStringList("lore"),
            stats = ArtifactStatsConfig(
                smashMinFall = stats?.getDouble("smash-min-fall", 4.0) ?: 4.0,
                smashLightningDamage = (stats?.getDouble("smash-lightning-damage", 6.0) ?: 6.0).coerceAtLeast(0.0),
                throwCooldownSeconds = (stats?.getLong("throw-cooldown-seconds", 3L) ?: 3L).coerceAtLeast(0L),
                throwDamage = (stats?.getDouble("throw-damage", 9.0) ?: 9.0).coerceAtLeast(0.0),
                throwLightningDamage = (stats?.getDouble("throw-lightning-damage", 5.0) ?: 5.0).coerceAtLeast(0.0),
                throwRange = (stats?.getDouble("throw-range", 20.0) ?: 20.0).coerceAtLeast(2.0),
                lanceDamage = (stats?.getDouble("lance-damage", 13.0) ?: 13.0).coerceAtLeast(0.0),
                lanceRange = (stats?.getDouble("lance-range", 32.0) ?: 32.0).coerceAtLeast(4.0),
                distanceDamagePerBlock = (stats?.getDouble("distance-damage-per-block", 0.0) ?: 0.0).coerceAtLeast(0.0),
                maxDistanceDamageBonus = (stats?.getDouble("max-distance-damage-bonus", 0.0) ?: 0.0).coerceAtLeast(0.0),
                bonusMeleeDamage = stats?.getDouble("bonus-melee-damage", 0.0) ?: 0.0,
                curseDurationSeconds = (stats?.getLong("curse-duration-seconds", 20L) ?: 20L).coerceAtLeast(1L),
                curseBloodPrice = (stats?.getDouble("curse-blood-price", 4.0) ?: 4.0).coerceAtLeast(0.0),
                bossDamageMultiplier = (stats?.getDouble("boss-damage-multiplier", 0.0) ?: 0.0).coerceAtLeast(0.0),
                cleaveRange = (stats?.getDouble("cleave-range", 4.5) ?: 4.5).coerceAtLeast(1.0),
                cleaveDamage = (stats?.getDouble("cleave-damage", 9.0) ?: 9.0).coerceAtLeast(0.0),
                shieldDisableTicks = (stats?.getInt("shield-disable-ticks", 100) ?: 100).coerceAtLeast(0),
                flashRadius = (stats?.getDouble("flash-radius", 6.0) ?: 6.0).coerceAtLeast(1.0),
                blindTicks = (stats?.getInt("blind-ticks", 50) ?: 50).coerceAtLeast(0),
                speedTicks = (stats?.getInt("speed-ticks", 80) ?: 80).coerceAtLeast(0),
                lowHpThreshold = (stats?.getDouble("low-hp-threshold", 0.50) ?: 0.50).coerceIn(0.05, 1.0),
                lowHpCritBonus = (stats?.getDouble("low-hp-crit-bonus", 0.25) ?: 0.25).coerceAtLeast(0.0),
                summonCount = (stats?.getInt("summon-count", 2) ?: 2).coerceIn(1, 5),
                summonDurationTicks = (stats?.getInt("summon-duration-ticks", 240) ?: 240).coerceAtLeast(20),
                summonAttackDamage = (stats?.getDouble("summon-attack-damage", 5.5) ?: 5.5).coerceAtLeast(1.0),
                summonMaxHealth = (stats?.getDouble("summon-max-health", 16.0) ?: 16.0).coerceAtLeast(4.0),
                quickChargeLevel = (stats?.getInt("quick-charge-level", 2) ?: 2).coerceIn(0, 5),
                armorPierceFraction = (stats?.getDouble("armor-pierce-fraction", 0.30) ?: 0.30).coerceIn(0.0, 1.0),
                spreadDegrees = (stats?.getDouble("spread-degrees", 4.0) ?: 4.0).coerceIn(0.0, 25.0),
                sideBoltDamageMultiplier = (stats?.getDouble("side-bolt-damage-multiplier", 0.60) ?: 0.60).coerceIn(0.1, 1.5),
                meleeIgniteTicks = (stats?.getInt("melee-ignite-ticks", 60) ?: 60).coerceAtLeast(0),
                boltDamage = (stats?.getDouble("bolt-damage", 9.0) ?: 9.0).coerceAtLeast(0.0),
                boltRange = (stats?.getDouble("bolt-range", 26.0) ?: 26.0).coerceAtLeast(2.0),
                undeadFrostBonus = (stats?.getDouble("undead-frost-bonus", 0.35) ?: 0.35).coerceAtLeast(0.0),
                parryWindowMs = (stats?.getLong("parry-window-ms", 500L) ?: 500L).coerceAtLeast(50L),
                waveRadius = (stats?.getDouble("wave-radius", 4.0) ?: 4.0).coerceAtLeast(1.0),
                waveIgniteTicks = (stats?.getInt("wave-ignite-ticks", 40) ?: 40).coerceAtLeast(0),
            ),
        )
    }

    companion object {
        const val FILE_NAME = "artifacts.yml"
    }
}
