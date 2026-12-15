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
