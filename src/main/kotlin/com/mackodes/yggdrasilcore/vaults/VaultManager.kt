package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.database.PlayerProfileCache
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.module.BonusModifierService
import com.mackodes.yggdrasilcore.core.module.BonusType
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import com.mackodes.yggdrasilcore.core.module.ProfileSectionRegistry
import com.mackodes.yggdrasilcore.core.ui.MenuManager
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

class VaultManager(
    private val registry: VaultRegistry,
    private val profileCache: PlayerProfileCache,
    private val bonusService: BonusModifierService,
    private val itemGrantRegistry: ItemGrantRegistry,
    private val profileSections: ProfileSectionRegistry,
    private val menuManager: MenuManager,
    private val messages: MessageService,
    private val hooks: HookRegistry,
) {
    private val registeredItemKeys = mutableListOf<String>()

    fun start() {
        registerGrants()
        hooks.placeholders.register("pity") { offlinePlayer, param ->
            val uuid = offlinePlayer?.uniqueId ?: return@register null
            val vault = registry.get(param) ?: return@register null
            val pity = profileCache.get(uuid)?.getPity(vault.id) ?: 0
            "$pity/${vault.pityThreshold}"
        }
        profileSections.register(PROFILE_SECTION_ID) { player ->
            val profile = profileCache.get(player.uniqueId) ?: return@register emptyList()
            val lines = registry.enabledVaults().map { vault ->
                val plain = plainName(vault.displayName, vault.id)
                val pity = profile.getPity(vault.id)
                "<gray>• $plain Pity:</gray> <aqua>$pity/${vault.pityThreshold}</aqua>"
            }
            if (lines.isEmpty()) emptyList() else listOf("<gold>Vault Pity:</gold>") + lines
        }
    }

    fun reload() {
        unregisterGrants()
        registerGrants()
    }

    fun stop() {
        unregisterGrants()
        hooks.placeholders.unregister("pity")
        profileSections.unregister(PROFILE_SECTION_ID)
    }

    fun getPity(player: Player, vaultId: String): Int =
        profileCache.get(player.uniqueId)?.getPity(vaultId.lowercase()) ?: 0

    fun setPity(player: Player, vaultId: String, value: Int) {
        val id = vaultId.lowercase()
        profileCache.update(player.uniqueId) { profile ->
            profile.setPity(id, value)
        }
        profileCache.saveAsync(player.uniqueId)
    }

    fun openPreview(player: Player, vault: VaultDefinition) {
        if (!vault.enabled) {
            messages.send(
                player,
                "vaults.disabled",
                MessageService.placeholder("vault", plainName(vault.displayName, vault.id)),
            )
            return
        }
        val profile = profileCache.get(player.uniqueId)
        val currentPity = profile?.getPity(vault.id) ?: 0
        val luck = bonusService.multiplier(player.uniqueId, BonusType.VAULT_LUCK)
        VaultPreviewMenu.open(
            player = player,
            vault = vault,
            settings = registry.settings,
            currentPity = currentPity,
            vaultLuck = luck,
            activeRaceId = profile?.raceId,
            itemGrantRegistry = itemGrantRegistry,
            menuManager = menuManager,
            messages = messages,
            hooks = hooks,
        )
    }

    fun openVault(
        player: Player,
        vault: VaultDefinition,
        fromPhysicalBlock: Boolean,
        preferredHand: EquipmentSlot? = null,
    ): Boolean {
        if (!vault.enabled) {
            messages.send(
                player,
                "vaults.disabled",
                MessageService.placeholder("vault", plainName(vault.displayName, vault.id)),
            )
            return false
        }
        if (fromPhysicalBlock && !vault.isPhysicalEnabled(registry.settings)) {
            messages.send(
                player,
                "vaults.physical-disabled",
                MessageService.placeholder("vault", plainName(vault.displayName, vault.id)),
            )
            return false
        }
        if (!fromPhysicalBlock && !vault.isPortableEnabled(registry.settings)) {
            messages.send(
                player,
                "vaults.portable-disabled",
                MessageService.placeholder("vault", plainName(vault.displayName, vault.id)),
            )
            return false
        }

        if (!consumeMatchingKey(player, vault.id, preferredHand)) {
            messages.send(
                player,
                "vaults.wrong-key",
                MessageService.placeholder("key", plainName(vault.key.displayName, vault.id)),
            )
            return false
        }

        val profile = profileCache.getOrCreate(player.uniqueId)
        val currentPity = profile.getPity(vault.id)
        val luck = bonusService.multiplier(player.uniqueId, BonusType.VAULT_LUCK)
        val result = VaultLootRoller.roll(
            vault = vault,
            currentPity = currentPity,
            vaultLuck = luck,
            activeRaceId = profile.raceId,
            smartRuneMultiplier = registry.settings.smartRunePityMultiplier,
        )

        profileCache.update(player.uniqueId) {
            it.setPity(vault.id, result.nextPityCount)
        }
        profileCache.saveAsync(player.uniqueId)

        val rewardStack = itemGrantRegistry.resolve(result.entry.reward, 1) ?: ItemStack.of(Material.DIAMOND)
        val animTicks = registry.settings.rollAnimationTicks
        if (animTicks <= 0) {
            deliverReward(player, vault, result, rewardStack, messages)
        } else {
            menuManager.open(
                player,
                VaultRollMenu(
                    vault = vault,
                    rollResult = result,
                    wonStack = rewardStack,
                    totalAnimationTicks = animTicks,
                    itemGrantRegistry = itemGrantRegistry,
                    messages = messages,
                    isBedrock = hooks.bedrock.isBedrockPlayer(player),
                ),
            )
        }
        return true
    }

    private fun consumeMatchingKey(player: Player, vaultId: String, preferredHand: EquipmentSlot?): Boolean {
        val inv = player.inventory
        val hands = when (preferredHand) {
            EquipmentSlot.OFF_HAND -> listOf(EquipmentSlot.OFF_HAND, EquipmentSlot.HAND)
            else -> listOf(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)
        }
        for (hand in hands) {
            val stack = if (hand == EquipmentSlot.HAND) inv.itemInMainHand else inv.itemInOffHand
            if (registry.resolveKeyVaultId(stack) == vaultId) {
                if (stack.amount > 1) {
                    stack.amount -= 1
                } else if (hand == EquipmentSlot.HAND) {
                    inv.setItemInMainHand(null)
                } else {
                    inv.setItemInOffHand(null)
                }
                return true
            }
        }
        return false
    }

    private fun registerGrants() {
        registeredItemKeys.clear()
        registry.allMaterials().forEach { mat ->
            val key = "$MATERIAL_GRANT_PREFIX${mat.id}"
            registeredItemKeys += key
            itemGrantRegistry.register(key) { _, amount ->
                registry.createMaterialItem(mat, amount)
            }
        }
        registry.enabledVaults().forEach { vault ->
            val key = "$KEY_GRANT_PREFIX${vault.id}"
            registeredItemKeys += key
            itemGrantRegistry.register(key) { _, amount ->
                registry.createKeyItem(vault, amount)
            }
        }
    }

    private fun unregisterGrants() {
        registeredItemKeys.forEach { itemGrantRegistry.unregister(it) }
        registeredItemKeys.clear()
    }

    private fun plainName(raw: String, fallback: String): String =
        raw.replace(Regex("<[^>]+>"), "").ifBlank { fallback }

    companion object {
        const val KEY_GRANT_PREFIX = "vault_key_"
        const val MATERIAL_GRANT_PREFIX = "vault_material_"
        const val PROFILE_SECTION_ID = "vaults"

        fun deliverReward(
            player: Player,
            vault: VaultDefinition,
            rollResult: VaultRollResult,
            wonStack: ItemStack,
            messages: MessageService,
        ) {
            val overflow = player.inventory.addItem(wonStack.clone())
            overflow.values.forEach { remaining ->
                player.world.dropItemNaturally(player.location, remaining)
            }
            val plainVault = vault.displayName.replace(Regex("<[^>]+>"), "").ifBlank { vault.id }
            val entry = rollResult.entry
            val rarityLabel = "${entry.rarity.colorTag}${entry.rarity.displayName}"
            messages.send(
                player,
                "vaults.opened",
                MessageService.placeholder("vault", plainVault),
                MessageService.componentPlaceholder("rarity", messages.parse(rarityLabel)),
                MessageService.componentPlaceholder("reward", messages.parse(entry.displayName)),
            )
            if (rollResult.triggeredPity) {
                messages.send(
                    player,
                    "vaults.pity-triggered",
                    MessageService.componentPlaceholder("rarity", messages.parse(rarityLabel)),
                    MessageService.componentPlaceholder("reward", messages.parse(entry.displayName)),
                )
            }
            if (entry.rarity == VaultRarity.MYTHIC) {
                player.world.spawnParticle(Particle.TOTEM_OF_UNDYING, player.location.add(0.0, 1.2, 0.0), 30, 0.7, 0.8, 0.7, 0.1)
                player.world.playSound(player.location, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.1f)
                if (vault.broadcastMythic) {
                    Bukkit.broadcast(
                        messages.prefixed(
                            "vaults.mythic-broadcast",
                            MessageService.placeholder("player", player.name),
                            MessageService.componentPlaceholder("reward", messages.parse(entry.displayName)),
                            MessageService.placeholder("vault", plainVault),
                        ),
                    )
                }
            } else {
                player.world.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.25f)
            }
        }
    }
}
