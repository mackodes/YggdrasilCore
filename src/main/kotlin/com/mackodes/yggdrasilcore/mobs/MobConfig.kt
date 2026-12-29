package com.mackodes.yggdrasilcore.mobs

import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.World
import org.bukkit.entity.EntityType

enum class NorseMobSkill {
    // Primary skills
    GRAVE_CLEAVE,
    CHILLING_VOLLEY,
    TIDAL_PULL,
    WYRD_HEX,
    VALHALLA_RUSH,
    SOUL_SIPHON,
    EMBER_NOVA,
    VALKYRIE_DIVE,

    // Secondary skills
    SEPULCHRAL_LEAP,
    GLACIAL_SHATTER,
    RIPTIDE_SURGE,
    SEIDR_WARD,
    WARCRY_BERSERK,
    SHADOW_STEP,
    MAGMA_BARRAGE,
    STORM_SPEAR_WAVE,

    NONE,
}

data class MobDropSpec(
    val item: String,
    val min: Int = 1,
    val max: Int = 1,
    val chance: Double = 1.0,
)

data class DifficultyPreset(
    val id: String,
    val order: Int,
    val displayName: String,
    val subtitle: String,
    val minLevel: Int,
    val maxLevel: Int,
    val norseSpawnChance: Double? = null,
    val dropChanceMultiplier: Double = 1.0,
) {
    val plainName: String
        get() = displayName.replace(Regex("<[^>]+>"), "").ifBlank { id }
}

data class ProgressionSettings(
    val spawnSafeRadiusBlocks: Double = 300.0,
    val spawnSafeMaxHostileLevel: Int = 12,
    val tierAwareSpawning: Boolean = true,
    val tierScanRadiusBlocks: Double = 48.0,
    val tier1MaxUnlockLevel: Int = 15,
    val tier1MaxMobLevel: Int = 20,
    val tier2MaxUnlockLevel: Int = 35,
    val tier2MaxMobLevel: Int = 40,
    val applyInNetherAndEnd: Boolean = false,
)

data class AntiCheeseSettings(
    val enabled: Boolean = true,
    val followRangeBlocks: Double = 40.0,
    val rangedWardStartBlocks: Double = 16.0,
    val rangedWardMaxBlocks: Double = 28.0,
    val rangedWardMinReduction: Double = 0.35,
    val rangedWardMaxReduction: Double = 0.60,
    val counterCooldownSeconds: Int = 12,
    val pillarHeightDiffBlocks: Double = 3.5,
    val pillarHorizontalRangeBlocks: Double = 7.5,
    val outOfCombatRegenDelaySeconds: Int = 14,
    val outOfCombatRegenPercentPerSec: Double = 0.025,
)

data class MobSettings(
    val scalingEnabled: Boolean = true,
    val activeDifficulty: String = "midgard",
    val minLevel: Int = 1,
    val maxLevel: Int = 20,
    val levelChance: Double = 1.0,
    val scaleSpawnerMobs: Boolean = false,
    val showHostileLevelTag: Boolean = true,
    val healthPerLevel: Double = 0.014,
    val damagePerLevel: Double = 0.009,
    val maxSkillDamage: Double = 18.0,
    val armorPer10Levels: Double = 0.5,
    val xpBonusPerLevel: Double = 0.02,
    val announceRangeChange: Boolean = true,
    val norseMobsEnabled: Boolean = true,
    val norseSpawnChance: Double = 0.035,
    val maxActiveNorseMobs: Int = 24,
    val maxNorsePerChunk: Int = 1,
    val skillTickIntervalTicks: Long = 20L,
    val showHealthInName: Boolean = true,
    val globalSkillLockMs: Long = 3500L,
    val enrageHealthThreshold: Double = 0.50,
    val enrageDamageMultiplier: Double = 1.12,
    val enrageCooldownMultiplier: Double = 0.85,
    val enrageSpeedBonus: Double = 0.02,
    val enrageResistanceTicks: Int = 40,
    val enrageResistanceAmplifier: Int = 0,
    val warcryBuffDurationTicks: Int = 70,
    val warcryGrantResistance: Boolean = false,
    val seidrWardHealPercent: Double = 0.06,
    val soulSiphonHealPercent: Double = 0.05,
    val soulSiphonMaxHealPercent: Double = 0.12,
    val passiveOnHitCooldownMs: Long = 6000L,
    val skillDebuffMaxAmplifier: Int = 0,
    val progression: ProgressionSettings = ProgressionSettings(),
    val antiCheese: AntiCheeseSettings = AntiCheeseSettings(),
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
    val baseArmorToughness: Double = 2.0,
    val knockbackResistance: Double = 0.40,
    val movementSpeed: Double,
    val minUnlockLevel: Int,
    val dimensions: Set<World.Environment>,
    val biomeKeywords: List<String>,
    val minY: Double?,
    val maxY: Double?,
    val weapon: Material?,
    val helmet: Material?,
    val chestplate: Material?,
    val leggings: Material? = null,
    val boots: Material? = null,
    val equipmentAsset: String? = null,
    val weaponModel: String? = null,
    val weaponCustomModelData: Int? = null,
    val ambientParticle: Particle? = null,
    val skill: NorseMobSkill,
    val skillCooldownSeconds: Int,
    val secondarySkill: NorseMobSkill = NorseMobSkill.NONE,
    val secondaryCooldownSeconds: Int = 10,
    val skillDamageMultiplier: Double = 1.0,
    val projectileResistance: Double = 0.0,
    val magicResistance: Double = 0.0,
    val thornsDamage: Double = 0.0,
    val enragedThornsDamage: Double = 0.0,
    val fireImmune: Boolean = false,
    val fallImmune: Boolean = false,
    val poisonWitherImmune: Boolean = false,
    val lightningImmune: Boolean = false,
    val enrageRoarRadius: Double = 4.5,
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
