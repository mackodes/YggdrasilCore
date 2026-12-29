package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import org.bukkit.Material

enum class VaultRarity(
    val displayName: String,
    val colorTag: String,
    val rank: Int,
) {
    COMMON("Common", "<white>", 1),
    UNCOMMON("Uncommon", "<green>", 2),
    RARE("Rare", "<aqua>", 3),
    EPIC("Epic", "<light_purple>", 4),
    MYTHIC("Mythic", "<gold>", 5),
}

data class VaultPhysicalSettings(
    val enabled: Boolean = true,
    val hologramsEnabled: Boolean = true,
    val ambientParticles: Boolean = true,
)

data class VaultAcquisitionSettings(
    val earlyChestKeyChance: Double = 0.20,
    val earlyChestShardChance: Double = 0.35,
    val highRiskChestKeyChance: Double = 0.25,
    val highRiskChestJarlRuneChance: Double = 0.15,
    val highRiskChestShardChance: Double = 0.50,
    val highRiskChestOdinRuneChance: Double = 0.0,
    val highRiskChestRunicTemplateChance: Double = 0.15,
    val minibossRunicTemplateChance: Double = 0.35,
    val highRiskChestAsgardianTemplateChance: Double = 0.02,
    val endgameBossAsgardianTemplateChance: Double = 0.04,
    val endgameBossMythicKeyChance: Double = 0.015,
    val endgameBossOdinRuneChance: Double = 0.0,
    val minibossJarlRuneChance: Double = 0.35,
    val earlyChestTier2ShardChance: Double = 0.30,
    val highRiskChestTier3ShardChance: Double = 0.30,
    val endgameBossMasterShardChance: Double = 0.05,
)

data class VaultMaterialSpec(
    val id: String,
    val material: Material,
    val displayName: String,
    val lore: List<String>,
    val maxStackSize: Int,
    val visual: ItemVisualSpec,
)

data class VaultSettings(
    val physicalVaults: VaultPhysicalSettings = VaultPhysicalSettings(),
    val portableKeyOpen: Boolean = true,
    val rollAnimationTicks: Int = 50,
    val smartRunePityMultiplier: Double = 1.75,
    val craftingEnabled: Boolean = true,
    val acquisition: VaultAcquisitionSettings = VaultAcquisitionSettings(),
)

data class VaultKeySpec(
    val material: Material,
    val displayName: String,
    val lore: List<String>,
    val visual: ItemVisualSpec,
)

data class VaultRewardEntry(
    val id: String,
    val rarity: VaultRarity,
    val weight: Int,
    val displayName: String,
    val reward: String,
)

data class VaultDefinition(
    val id: String,
    val enabled: Boolean,
    val physicalVaultEnabled: Boolean?,
    val portableKeyOpen: Boolean?,
    val recommendedStage: String,
    val displayName: String,
    val subtitle: String,
    val pityThreshold: Int,
    val pityRarity: VaultRarity,
    val broadcastMythic: Boolean,
    val auraColorHex: String,
    val key: VaultKeySpec,
    val rewards: List<VaultRewardEntry>,
) {
    fun isPhysicalEnabled(settings: VaultSettings): Boolean =
        enabled && settings.physicalVaults.enabled && (physicalVaultEnabled ?: true)

    fun isPortableEnabled(settings: VaultSettings): Boolean =
        enabled && (portableKeyOpen ?: settings.portableKeyOpen)
}
