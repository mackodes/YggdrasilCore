package com.mackodes.yggdrasilcore.mobs

import org.bukkit.Material
import org.bukkit.World
import org.bukkit.entity.EntityType

enum class NorseMobSkill {
    GRAVE_CLEAVE,
    CHILLING_VOLLEY,
    TIDAL_PULL,
    WYRD_HEX,
    VALHALLA_RUSH,
    SOUL_SIPHON,
    EMBER_NOVA,
    VALKYRIE_DIVE,
}

data class MobDropSpec(
    val item: String,
    val min: Int = 1,
    val max: Int = 1,
    val chance: Double = 1.0,
)

data class MobSettings(
    val scalingEnabled: Boolean = true,
    val minLevel: Int = 1,
    val maxLevel: Int = 10,
    val levelChance: Double = 1.0,
    val scaleSpawnerMobs: Boolean = false,
    val showHostileLevelTag: Boolean = true,
    val healthPerLevel: Double = 0.025,
    val damagePerLevel: Double = 0.018,
    val armorPer10Levels: Double = 0.8,
    val xpBonusPerLevel: Double = 0.02,
    val announceRangeChange: Boolean = true,
    val norseMobsEnabled: Boolean = true,
    val norseSpawnChance: Double = 0.05,
    val maxActiveNorseMobs: Int = 40,
    val maxNorsePerChunk: Int = 2,
    val skillTickIntervalTicks: Long = 20L,
    val eligibleHostiles: Set<EntityType> = DEFAULT_ELIGIBLE_HOSTILES,
) {
    companion object {
        val DEFAULT_ELIGIBLE_HOSTILES: Set<EntityType> = setOf(
            EntityType.ZOMBIE,
            EntityType.ZOMBIE_VILLAGER,
            EntityType.SKELETON,
            EntityType.CREEPER,
            EntityType.SPIDER,
            EntityType.CAVE_SPIDER,
            EntityType.DROWNED,
            EntityType.HUSK,
            EntityType.STRAY,
            EntityType.BOGGED,
            EntityType.ENDERMAN,
            EntityType.WITCH,
            EntityType.BLAZE,
            EntityType.WITHER_SKELETON,
            EntityType.PIGLIN,
            EntityType.PIGLIN_BRUTE,
            EntityType.HOGLIN,
            EntityType.ZOGLIN,
            EntityType.PILLAGER,
            EntityType.VINDICATOR,
            EntityType.EVOKER,
            EntityType.PHANTOM,
            EntityType.MAGMA_CUBE,
            EntityType.SLIME,
            EntityType.SILVERFISH,
            EntityType.GUARDIAN,
            EntityType.BREEZE,
        )
    }
}

data class NorseMobDefinition(
    val id: String,
    val enabled: Boolean,
    val displayName: String,
    val carrier: EntityType,
    val scale: Double,
    val baseHealth: Double,
    val baseDamage: Double,
    val baseArmor: Double,
    val movementSpeed: Double,
    val minUnlockLevel: Int,
    val dimensions: Set<World.Environment>,
    val biomeKeywords: List<String>,
    val minY: Double?,
    val maxY: Double?,
    val weapon: Material?,
    val helmet: Material?,
    val chestplate: Material?,
    val skill: NorseMobSkill,
    val skillCooldownSeconds: Int,
    val drops: List<MobDropSpec>,
) {
    val plainName: String
        get() = displayName.replace(Regex("<[^>]+>"), "").ifBlank { id }

    fun matchesSpawnContext(
        environment: World.Environment,
        biomeKey: String,
        y: Double,
        serverMaxLevel: Int,
    ): Boolean {
        if (!enabled) return false
        if (serverMaxLevel < minUnlockLevel) return false
        if (dimensions.isNotEmpty() && environment !in dimensions) return false
        if (minY != null && y < minY) return false
        if (maxY != null && y > maxY) return false
        if (biomeKeywords.isNotEmpty()) {
            val lower = biomeKey.lowercase()
            if (biomeKeywords.none { lower.contains(it) }) return false
        }
        return true
    }
}
