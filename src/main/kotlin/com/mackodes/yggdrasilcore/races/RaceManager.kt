package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.database.PlayerProfileCache
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import com.mackodes.yggdrasilcore.core.module.BonusModifierService
import com.mackodes.yggdrasilcore.core.module.BonusType
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RaceManager(
    private val registry: RaceRegistry,
    private val profileCache: PlayerProfileCache,
    private val keys: PluginKeys,
    private val messages: MessageService,
    private val itemModelProvider: VanillaItemModelProvider,
    private val bonusService: BonusModifierService,
    private val itemGrantRegistry: ItemGrantRegistry,
    private val hooks: HookRegistry,
) {
    private val maxHealthKey: NamespacedKey = keys.custom("race_max_health")
    private val moveSpeedKey: NamespacedKey = keys.custom("race_movement_speed")
    private val knockbackResistKey: NamespacedKey = keys.custom("race_knockback_resistance")
    private val waterEfficiencyKey: NamespacedKey = keys.custom("race_water_efficiency")
    private val condHealthKey: NamespacedKey = keys.custom("race_cond_health")
    private val condSpeedKey: NamespacedKey = keys.custom("race_cond_speed")

    private val meleeFragilityUntil = ConcurrentHashMap<UUID, Long>()
    private val stormWardUntil = ConcurrentHashMap<UUID, Long>()

    fun start() {
        bonusService.registerProvider(BONUS_SOURCE) { playerId, type ->
            val race = getPlayerRace(playerId) ?: return@registerProvider 0.0
            when (type) {
                BonusType.RUNE_POTENCY -> race.utility.runePotencyBonus
                BonusType.VAULT_LUCK -> race.utility.vaultLuckBonus
                BonusType.COMBAT_XP -> race.utility.combatXpBonus
                BonusType.TRADE_PAYOUT -> race.utility.tradePayoutBonus
                BonusType.ORE_FORTUNE -> race.utility.oreFortuneBonus
                BonusType.ENCHANTING_EFFICIENCY -> race.utility.enchantingEfficiencyBonus
            }
        }

        itemGrantRegistry.register(REBIRTH_ITEM_KEY) { _, amount ->
            createRebirthDraught(amount)
        }

        hooks.placeholders.register("race") { offlinePlayer, param ->
            val uuid = offlinePlayer?.uniqueId ?: return@register null
            val race = getPlayerRace(uuid)
            when (param) {
                "", "id" -> race?.id ?: "none"
                "name" -> race?.displayName ?: "Unchosen"
                "subtitle" -> race?.subtitle ?: ""
                "legendary" -> (race?.legendary == true).toString()
                else -> null
            }
        }
    }

    fun stop(onlinePlayers: Iterable<Player>) {
        bonusService.unregisterProvider(BONUS_SOURCE)
        itemGrantRegistry.unregister(REBIRTH_ITEM_KEY)
        hooks.placeholders.unregister("race")
        onlinePlayers.forEach { clearAllModifiers(it) }
        meleeFragilityUntil.clear()
        stormWardUntil.clear()
    }

    fun getPlayerRaceId(playerId: UUID): String? =
        profileCache.get(playerId)?.raceId

    fun getPlayerRace(playerId: UUID): RaceDefinition? {
        val id = getPlayerRaceId(playerId) ?: return null
        return registry.get(id)
    }

    fun assignRace(player: Player, raceId: String, recordChangeTimestamp: Boolean = true): RaceDefinition? {
        val definition = registry.get(raceId) ?: return null
        profileCache.update(player.uniqueId) { profile ->
            profile.raceId = definition.id
            if (recordChangeTimestamp) {
                profile.lastRaceChangeEpochMs = System.currentTimeMillis()
            }
        }
        meleeFragilityUntil.remove(player.uniqueId)
        stormWardUntil.remove(player.uniqueId)
        applyBaseModifiers(player, definition)
        return definition
    }

    fun resetRace(player: Player) {
        profileCache.update(player.uniqueId) { profile ->
            profile.raceId = null
        }
        meleeFragilityUntil.remove(player.uniqueId)
        stormWardUntil.remove(player.uniqueId)
        clearAllModifiers(player)
    }

    fun clearTransientState(playerId: UUID) {
        meleeFragilityUntil.remove(playerId)
        stormWardUntil.remove(playerId)
    }

    fun applyBaseModifiers(player: Player, race: RaceDefinition? = getPlayerRace(player.uniqueId)) {
        clearBaseModifiers(player)
        if (race == null) {
            clearConditionalModifiers(player)
            clampHealth(player)
            return
        }

        val attrs = race.attributes
        if (attrs.maxHealthDelta != 0.0) {
            addModifier(player, Attribute.MAX_HEALTH, maxHealthKey, attrs.maxHealthDelta, AttributeModifier.Operation.ADD_NUMBER)
        }
        if (attrs.movementSpeedMultiplier != 0.0) {
            addModifier(player, Attribute.MOVEMENT_SPEED, moveSpeedKey, attrs.movementSpeedMultiplier, AttributeModifier.Operation.ADD_SCALAR)
        }
        if (attrs.knockbackResistance != 0.0) {
            addModifier(player, Attribute.KNOCKBACK_RESISTANCE, knockbackResistKey, attrs.knockbackResistance, AttributeModifier.Operation.ADD_NUMBER)
        }
        if (attrs.waterMovementEfficiency != 0.0) {
            addModifier(player, Attribute.WATER_MOVEMENT_EFFICIENCY, waterEfficiencyKey, attrs.waterMovementEfficiency, AttributeModifier.Operation.ADD_NUMBER)
        }
        clampHealth(player)
    }

    fun setConditionalHealthDelta(player: Player, delta: Double) {
        setSingleModifier(player, Attribute.MAX_HEALTH, condHealthKey, delta, AttributeModifier.Operation.ADD_NUMBER)
        clampHealth(player)
    }

    fun setConditionalSpeedScalar(player: Player, scalar: Double) {
        setSingleModifier(player, Attribute.MOVEMENT_SPEED, condSpeedKey, scalar, AttributeModifier.Operation.ADD_SCALAR)
    }

    fun triggerMeleeFragility(playerId: UUID, durationTicks: Long) {
        if (durationTicks <= 0L) return
        meleeFragilityUntil[playerId] = System.currentTimeMillis() + (durationTicks * 50L)
    }

    fun isMeleeFragilityActive(playerId: UUID): Boolean =
        (meleeFragilityUntil[playerId] ?: 0L) > System.currentTimeMillis()

    fun activateStormWard(playerId: UUID, durationTicks: Int) {
        if (durationTicks <= 0) return
        stormWardUntil[playerId] = System.currentTimeMillis() + (durationTicks * 50L)
    }

    fun isStormWardActive(playerId: UUID): Boolean =
        (stormWardUntil[playerId] ?: 0L) > System.currentTimeMillis()

    fun remainingRebirthCooldownSeconds(playerId: UUID): Long {
        val cooldown = registry.settings.rebirth.cooldownSeconds
        if (cooldown <= 0L) return 0L
        val profile = profileCache.get(playerId) ?: return 0L
        if (profile.raceId == null || profile.lastRaceChangeEpochMs <= 0L) return 0L
        val elapsedSeconds = (System.currentTimeMillis() - profile.lastRaceChangeEpochMs) / 1000L
        return (cooldown - elapsedSeconds).coerceAtLeast(0L)
    }

    fun createRebirthDraught(amount: Int = 1): ItemStack {
        val spec = registry.settings.rebirth.item
        val builder = DataItemBuilder(spec.material, amount.coerceIn(1, 64))
            .displayName(messages.parseItemText(spec.displayName))
            .lore(spec.lore.map { messages.parseItemText(it) })
            .maxStackSize(1)
            .pdcByte(keys.rebirthDraught, 1)
        itemModelProvider.apply(builder, spec.visual)
        return builder.build()
    }

    fun isRebirthDraught(item: ItemStack?): Boolean {
        if (item == null || item.type.isAir) return false
        return item.persistentDataContainer.has(keys.rebirthDraught, PersistentDataType.BYTE)
    }

    fun consumeOneRebirthDraught(player: Player): Boolean {
        val inventory = player.inventory
        val mainHand = inventory.itemInMainHand
        if (isRebirthDraught(mainHand)) {
            decrementHandOrSlot(inventory.heldItemSlot, mainHand, player)
            return true
        }
        val offHand = inventory.itemInOffHand
        if (isRebirthDraught(offHand)) {
            if (offHand.amount > 1) {
                offHand.amount -= 1
            } else {
                inventory.setItemInOffHand(null)
            }
            return true
        }
        for (slot in 0 until inventory.size) {
            val stack = inventory.getItem(slot) ?: continue
            if (isRebirthDraught(stack)) {
                decrementHandOrSlot(slot, stack, player)
                return true
            }
        }
        return false
    }

    private fun decrementHandOrSlot(slot: Int, stack: ItemStack, player: Player) {
        if (stack.amount > 1) {
            stack.amount -= 1
        } else {
            player.inventory.setItem(slot, null)
        }
    }

    private fun clearAllModifiers(player: Player) {
        clearBaseModifiers(player)
        clearConditionalModifiers(player)
        clampHealth(player)
    }

    private fun clearBaseModifiers(player: Player) {
        removeModifier(player, Attribute.MAX_HEALTH, maxHealthKey)
        removeModifier(player, Attribute.MOVEMENT_SPEED, moveSpeedKey)
        removeModifier(player, Attribute.KNOCKBACK_RESISTANCE, knockbackResistKey)
        removeModifier(player, Attribute.WATER_MOVEMENT_EFFICIENCY, waterEfficiencyKey)
    }

    private fun clearConditionalModifiers(player: Player) {
        removeModifier(player, Attribute.MAX_HEALTH, condHealthKey)
        removeModifier(player, Attribute.MOVEMENT_SPEED, condSpeedKey)
    }

    private fun setSingleModifier(
        player: Player,
        attribute: Attribute,
        key: NamespacedKey,
        amount: Double,
        operation: AttributeModifier.Operation,
    ) {
        val instance = player.getAttribute(attribute) ?: return
        val existing = instance.getModifier(key)
        if (amount == 0.0) {
            if (existing != null) instance.removeModifier(key)
            return
        }
        if (existing != null && existing.amount == amount && existing.operation == operation) {
            return
        }
        if (existing != null) {
            instance.removeModifier(key)
        }
        instance.addModifier(AttributeModifier(key, amount, operation))
    }

    private fun addModifier(
        player: Player,
        attribute: Attribute,
        key: NamespacedKey,
        amount: Double,
        operation: AttributeModifier.Operation,
    ) {
        val instance = player.getAttribute(attribute) ?: return
        instance.removeModifier(key)
        instance.addModifier(AttributeModifier(key, amount, operation))
    }

    private fun removeModifier(player: Player, attribute: Attribute, key: NamespacedKey) {
        player.getAttribute(attribute)?.removeModifier(key)
    }

    private fun clampHealth(player: Player) {
        val max = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        if (player.health > max) {
            player.health = max
        }
    }

    companion object {
        const val BONUS_SOURCE = "races"
        const val REBIRTH_ITEM_KEY = "rebirth_draught"
    }
}
