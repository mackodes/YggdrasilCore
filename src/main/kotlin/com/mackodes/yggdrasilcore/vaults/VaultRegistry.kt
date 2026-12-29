package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import java.util.logging.Logger

class VaultRegistry(
    private val configManager: ConfigManager,
    private val keys: PluginKeys?,
    private val messages: MessageService?,
    private val itemModelProvider: VanillaItemModelProvider?,
    private val logger: Logger,
) {
    private val definitions = linkedMapOf<String, VaultDefinition>()
    private val materials = linkedMapOf<String, VaultMaterialSpec>()
    var settings: VaultSettings = VaultSettings()
        private set

    fun reload() {
        val yaml = configManager.load(FILE_NAME)
        val settingsSec = yaml.getConfigurationSection("settings")
        val physSec = settingsSec?.getConfigurationSection("physical-vaults")
        val acqSec = settingsSec?.getConfigurationSection("acquisition")
        settings = VaultSettings(
            physicalVaults = VaultPhysicalSettings(
                enabled = physSec?.getBoolean("enabled", true) ?: true,
                hologramsEnabled = physSec?.getBoolean("holograms-enabled", true) ?: true,
                ambientParticles = physSec?.getBoolean("ambient-particles", true) ?: true,
            ),
            portableKeyOpen = settingsSec?.getBoolean("portable-key-open", true) ?: true,
            rollAnimationTicks = (settingsSec?.getInt("roll-animation-ticks", 50) ?: 50).coerceIn(0, 120),
            smartRunePityMultiplier = (settingsSec?.getDouble("smart-rune-pity-multiplier", 1.75) ?: 1.75).coerceAtLeast(1.0),
            craftingEnabled = settingsSec?.getBoolean("crafting-enabled", true) ?: true,
            acquisition = VaultAcquisitionSettings(
                earlyChestKeyChance = (acqSec?.getDouble("early-chest-key-chance", 0.20) ?: 0.20).coerceIn(0.0, 1.0),
                earlyChestShardChance = (acqSec?.getDouble("early-chest-shard-chance", 0.35) ?: 0.35).coerceIn(0.0, 1.0),
                highRiskChestKeyChance = (acqSec?.getDouble("high-risk-chest-key-chance", 0.25) ?: 0.25).coerceIn(0.0, 1.0),
                highRiskChestJarlRuneChance = (acqSec?.getDouble("high-risk-chest-jarl-rune-chance", 0.15) ?: 0.15).coerceIn(0.0, 1.0),
                highRiskChestShardChance = (acqSec?.getDouble("high-risk-chest-shard-chance", 0.50) ?: 0.50).coerceIn(0.0, 1.0),
                highRiskChestOdinRuneChance = (acqSec?.getDouble("high-risk-chest-odin-rune-chance", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                highRiskChestRunicTemplateChance = (acqSec?.getDouble("high-risk-chest-runic-template-chance", 0.15) ?: 0.15).coerceIn(0.0, 1.0),
                minibossRunicTemplateChance = (acqSec?.getDouble("miniboss-runic-template-chance", 0.35) ?: 0.35).coerceIn(0.0, 1.0),
                highRiskChestAsgardianTemplateChance = (acqSec?.getDouble("high-risk-chest-asgardian-template-chance", 0.02) ?: 0.02).coerceIn(0.0, 1.0),
                endgameBossAsgardianTemplateChance = (acqSec?.getDouble("endgame-boss-asgardian-template-chance", 0.04) ?: 0.04).coerceIn(0.0, 1.0),
                endgameBossMythicKeyChance = (acqSec?.getDouble("endgame-boss-mythic-key-chance", 0.015) ?: 0.015).coerceIn(0.0, 1.0),
                endgameBossOdinRuneChance = (acqSec?.getDouble("endgame-boss-odin-rune-chance", 0.0) ?: 0.0).coerceIn(0.0, 1.0),
                minibossJarlRuneChance = (acqSec?.getDouble("miniboss-jarl-rune-chance", 0.35) ?: 0.35).coerceIn(0.0, 1.0),
                earlyChestTier2ShardChance = (acqSec?.getDouble("early-chest-tier2-shard-chance", 0.30) ?: 0.30).coerceIn(0.0, 1.0),
                highRiskChestTier3ShardChance = (acqSec?.getDouble("high-risk-chest-tier3-shard-chance", 0.30) ?: 0.30).coerceIn(0.0, 1.0),
                endgameBossMasterShardChance = (acqSec?.getDouble("endgame-boss-master-shard-chance", 0.05) ?: 0.05).coerceIn(0.0, 1.0),
            ),
        )

        val nextMaterials = linkedMapOf<String, VaultMaterialSpec>()
        yaml.getConfigurationSection("materials")?.let { matRoot ->
            matRoot.getKeys(false).forEach { rawId ->
                val sec = matRoot.getConfigurationSection(rawId) ?: return@forEach
                val id = rawId.lowercase()
                nextMaterials[id] = parseMaterialSpec(id, sec)
            }
        }
        materials.clear()
        materials.putAll(nextMaterials)

        val next = linkedMapOf<String, VaultDefinition>()
        val root = yaml.getConfigurationSection("vaults")
        if (root == null) {
            logger.warning("No 'vaults' section found in $FILE_NAME.")
            definitions.clear()
            return
        }

        root.getKeys(false).forEach { rawId ->
            val section = root.getConfigurationSection(rawId) ?: return@forEach
            val id = rawId.lowercase()
            parseVault(id, section)?.let { next[id] = it }
        }

        definitions.clear()
        definitions.putAll(next)
        logger.info("Loaded ${definitions.size} vault(s) from $FILE_NAME (${enabledVaults().size} enabled).")
    }

    fun get(id: String): VaultDefinition? = definitions[id.lowercase()]

    fun all(): List<VaultDefinition> = definitions.values.toList()

    fun enabledVaults(): List<VaultDefinition> = definitions.values.filter { it.enabled }

    fun getMaterial(id: String): VaultMaterialSpec? = materials[id.lowercase()]

    fun allMaterials(): List<VaultMaterialSpec> = materials.values.toList()

    fun createMaterialItem(spec: VaultMaterialSpec, amount: Int = 1): ItemStack {
        val activeKeys = requireNotNull(keys) { "PluginKeys required to build vault materials" }
        val activeMessages = requireNotNull(messages) { "MessageService required to build vault materials" }
        val builder = DataItemBuilder(spec.material, amount.coerceIn(1, spec.maxStackSize))
            .displayName(activeMessages.parseItemText(spec.displayName))
            .lore(spec.lore.map { activeMessages.parseItemText(it) })
            .maxStackSize(spec.maxStackSize)
            .pdcString(activeKeys.vaultMaterial, spec.id)
        itemModelProvider?.apply(builder, spec.visual)
        return builder.build()
    }

    fun resolveMaterialId(item: ItemStack?): String? {
        if (item == null || item.type.isAir) return null
        val activeKeys = keys ?: return null
        return item.persistentDataContainer.get(activeKeys.vaultMaterial, PersistentDataType.STRING)
    }

    fun createKeyItem(vault: VaultDefinition, amount: Int = 1): ItemStack {
        val activeKeys = requireNotNull(keys) { "PluginKeys required to build vault keys" }
        val activeMessages = requireNotNull(messages) { "MessageService required to build vault keys" }
        val spec = vault.key
        val builder = DataItemBuilder(spec.material, amount.coerceIn(1, 64))
            .displayName(activeMessages.parseItemText(spec.displayName))
            .lore(spec.lore.map { activeMessages.parseItemText(it) })
            .pdcString(activeKeys.vaultKeyTier, vault.id)
        itemModelProvider?.apply(builder, spec.visual)
        return builder.build()
    }

    fun resolveKeyVaultId(item: ItemStack?): String? {
        if (item == null || item.type.isAir) return null
        val activeKeys = keys ?: return null
        return item.persistentDataContainer.get(activeKeys.vaultKeyTier, PersistentDataType.STRING)
    }

    private fun parseVault(id: String, section: ConfigurationSection): VaultDefinition? {
        val keySec = section.getConfigurationSection("key")
        val rewardsSec = section.getConfigurationSection("rewards")
        if (keySec == null || rewardsSec == null) {
            logger.warning("Vault '$id' missing 'key' or 'rewards' section; skipping.")
            return null
        }

        val rewards = rewardsSec.getKeys(false).mapNotNull { rewardId ->
            val entrySec = rewardsSec.getConfigurationSection(rewardId) ?: return@mapNotNull null
            parseReward(id, rewardId, entrySec)
        }
        if (rewards.isEmpty()) {
            logger.warning("Vault '$id' has no valid rewards; skipping.")
            return null
        }

        val matName = keySec.getString("material") ?: "TRIPWIRE_HOOK"
        val material = Material.matchMaterial(matName) ?: run {
            logger.warning("Invalid key material '$matName' for vault '$id', defaulting to TRIPWIRE_HOOK.")
            Material.TRIPWIRE_HOOK
        }
        val cmd = keySec.getInt("custom-model-data", 0).takeIf { it > 0 }
        val pityRarityRaw = section.getString("pity-rarity")?.uppercase() ?: "RARE"
        val pityRarity = runCatching { VaultRarity.valueOf(pityRarityRaw) }.getOrElse { VaultRarity.RARE }

        val physOverride = if (section.contains("physical-vault-enabled")) {
            section.getBoolean("physical-vault-enabled")
        } else {
            null
        }
        val portableOverride = if (section.contains("portable-key-open")) {
            section.getBoolean("portable-key-open")
        } else {
            null
        }

        return VaultDefinition(
            id = id,
            enabled = section.getBoolean("enabled", true),
            physicalVaultEnabled = physOverride,
            portableKeyOpen = portableOverride,
            recommendedStage = section.getString("recommended-stage") ?: "",
            displayName = section.getString("display-name") ?: id,
            subtitle = section.getString("subtitle") ?: "",
            pityThreshold = section.getInt("pity-threshold", 15).coerceAtLeast(1),
            pityRarity = pityRarity,
            broadcastMythic = section.getBoolean("broadcast-mythic", false),
            auraColorHex = section.getString("aura-color") ?: "#FACC15",
            key = VaultKeySpec(
                material = material,
                displayName = keySec.getString("display-name") ?: id,
                lore = keySec.getStringList("lore"),
                visual = ItemVisualSpec(
                    itemModel = keySec.getString("item-model")?.takeIf { it.isNotBlank() } ?: "vault_key_$id",
                    customModelData = cmd,
                    glint = keySec.getBoolean("glint", true),
                ),
            ),
            rewards = rewards,
        )
    }

    private fun parseReward(vaultId: String, rewardId: String, section: ConfigurationSection): VaultRewardEntry? {
        val descriptor = section.getString("reward")?.trim().orEmpty()
        if (descriptor.isEmpty()) {
            logger.warning("Reward '$rewardId' in vault '$vaultId' missing 'reward' descriptor; skipping.")
            return null
        }
        val rarityRaw = section.getString("rarity")?.uppercase() ?: "COMMON"
        val rarity = runCatching { VaultRarity.valueOf(rarityRaw) }.getOrElse { VaultRarity.COMMON }
        val weight = section.getInt("weight", 1).coerceAtLeast(1)
        return VaultRewardEntry(
            id = rewardId.lowercase(),
            rarity = rarity,
            weight = weight,
            displayName = section.getString("display-name") ?: rewardId,
            reward = descriptor,
        )
    }

    private fun parseMaterialSpec(id: String, section: ConfigurationSection): VaultMaterialSpec {
        val matName = section.getString("material") ?: "AMETHYST_SHARD"
        val material = Material.matchMaterial(matName) ?: Material.AMETHYST_SHARD
        val cmd = section.getInt("custom-model-data", 0).takeIf { it > 0 }
        return VaultMaterialSpec(
            id = id,
            material = material,
            displayName = section.getString("display-name") ?: id,
            lore = section.getStringList("lore"),
            maxStackSize = section.getInt("max-stack-size", 64).coerceIn(1, 64),
            visual = ItemVisualSpec(
                itemModel = section.getString("item-model")?.takeIf { it.isNotBlank() } ?: "vault_$id",
                customModelData = cmd,
                glint = section.getBoolean("glint", true),
            ),
        )
    }

    companion object {
        const val FILE_NAME = "vaults.yml"
    }
}
