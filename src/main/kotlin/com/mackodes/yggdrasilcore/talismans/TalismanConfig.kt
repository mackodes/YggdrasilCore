package com.mackodes.yggdrasilcore.talismans

import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import org.bukkit.Material

enum class TalismanActivationMode {
    OFFHAND_OR_HOTBAR,
    OFFHAND_ONLY,
}

data class TalismanSettings(
    val activationMode: TalismanActivationMode = TalismanActivationMode.OFFHAND_OR_HOTBAR,
    val showEffectFeedback: Boolean = true,
)

data class TalismanEffectsConfig(
    val movementSpeedMultiplier: Double = 0.0,
    val fallDamageMultiplier: Double = 1.0,
    val fireDamageMultiplier: Double = 1.0,
    val projectileDamageMultiplier: Double = 1.0,
    val outOfCombatRegenAmount: Double = 0.0,
    val regenIntervalTicks: Long = 80L,
    val cropGrowthBonus: Double = 0.0,
    val xpBonus: Double = 0.0,
    val enchantLapisSaveChance: Double = 0.0,
    val autoSmeltOres: Boolean = false,
    val waterBreathing: Boolean = false,
    val boatSpeedMultiplier: Double = 0.0,
    val fishingBonusChance: Double = 0.0,
    val sneakRevealRadius: Double = 0.0,
    val sneakNightVision: Boolean = false,
    val firstStrikeBonus: Double = 0.0,
    val firstStrikeSlowTicks: Int = 0,
    val firstStrikeCooldownMs: Long = 12000L,
    val doubleJumpVelocity: Double = 0.0,
    val doubleJumpCooldownMs: Long = 5000L,
    val blockInteractionRangeBonus: Double = 0.0,
    val blockBreakSpeedMultiplier: Double = 0.0,
    val stepHeightBonus: Double = 0.0,
    val mountSpeedMultiplier: Double = 0.0,
    val autoReplantCrops: Boolean = false,
    val bonemealSaveChance: Double = 0.0,
    val hungerDrainSaveChance: Double = 0.0,
    val foodBonusSaturation: Float = 0.0f,
    val toolDurabilitySaveChance: Double = 0.0,
    val directBlockPickup: Boolean = false,
)

data class TalismanDefinition(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val material: Material,
    val visual: ItemVisualSpec,
    val lore: List<String>,
    val effects: TalismanEffectsConfig,
)

object TalismanHelpers {
    private val WHOLESOME_FOODS: Set<Material> = setOf(
        Material.APPLE,
        Material.GOLDEN_APPLE,
        Material.COOKED_BEEF,
        Material.COOKED_PORKCHOP,
        Material.COOKED_MUTTON,
        Material.COOKED_CHICKEN,
        Material.COOKED_RABBIT,
        Material.COOKED_COD,
        Material.COOKED_SALMON,
        Material.BAKED_POTATO,
        Material.BREAD,
        Material.GOLDEN_CARROT,
        Material.PUMPKIN_PIE,
        Material.MUSHROOM_STEW,
        Material.RABBIT_STEW,
        Material.BEETROOT_SOUP,
    )

    fun cropSeedMaterial(cropType: Material): Material? = when (cropType) {
        Material.WHEAT -> Material.WHEAT_SEEDS
        Material.CARROTS -> Material.CARROT
        Material.POTATOES -> Material.POTATO
        Material.BEETROOTS -> Material.BEETROOT_SEEDS
        Material.NETHER_WART -> Material.NETHER_WART
        Material.TORCHFLOWER_CROP -> Material.TORCHFLOWER_SEEDS
        else -> null
    }

    fun isGatheringTool(material: Material): Boolean {
        val name = material.name
        return name.endsWith("_PICKAXE") ||
            name.endsWith("_AXE") ||
            name.endsWith("_SHOVEL") ||
            name.endsWith("_HOE") ||
            material == Material.SHEARS ||
            material == Material.BRUSH
    }

    fun isWholesomeFood(material: Material): Boolean = material in WHOLESOME_FOODS

    fun clampBonusSaturation(currentSaturation: Float, bonus: Float, currentFoodLevel: Int): Float {
        if (bonus <= 0.0f) return currentSaturation
        return (currentSaturation + bonus).coerceAtMost(currentFoodLevel.toFloat().coerceAtLeast(0.0f))
    }
}
