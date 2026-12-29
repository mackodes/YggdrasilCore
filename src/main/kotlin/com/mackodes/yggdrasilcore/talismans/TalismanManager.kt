package com.mackodes.yggdrasilcore.talismans

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import com.mackodes.yggdrasilcore.core.module.DoubleJumpService
import com.mackodes.yggdrasilcore.core.module.DoubleJumpSpec
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import com.mackodes.yggdrasilcore.core.module.ProfileSectionRegistry
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class TalismanManager(
    private val registry: TalismanRegistry,
    private val keys: PluginKeys,
    private val messages: MessageService,
    private val itemModelProvider: VanillaItemModelProvider,
    private val itemGrantRegistry: ItemGrantRegistry,
    private val profileSections: ProfileSectionRegistry,
    private val hooks: HookRegistry,
    private val doubleJumpService: DoubleJumpService? = null,
) {
    private val speedModifierKey: NamespacedKey = keys.custom("talisman_movement_speed")
    private val blockReachModifierKey: NamespacedKey = keys.custom("talisman_block_reach")
    private val blockBreakSpeedModifierKey: NamespacedKey = keys.custom("talisman_block_break_speed")
    private val stepHeightModifierKey: NamespacedKey = keys.custom("talisman_step_height")
    private val mountSpeedModifierKey: NamespacedKey = keys.custom("talisman_mount_speed")

    private val registeredItemKeys = mutableListOf<String>()
    // Empty string sentinel caches "no active talisman" distinctly from an uncached player.
    private val activeCache = ConcurrentHashMap<UUID, String>()
    private val boostedMounts = ConcurrentHashMap<UUID, LivingEntity>()

    fun start() {
        registerGrants()
        hooks.placeholders.register("talisman") { offlinePlayer, param ->
            val player = offlinePlayer?.player
            val active = if (player != null && player.isOnline) resolveActiveTalisman(player) else null
            when (param) {
                "", "id" -> active?.id ?: "none"
                "name" -> active?.displayName ?: "None"
                "subtitle" -> active?.subtitle ?: ""
                else -> null
            }
        }
        profileSections.register(PROFILE_SECTION_ID) { player ->
            val active = resolveActiveTalisman(player)
            if (active == null) {
                emptyList()
            } else {
                listOf(
                    "<gold>Active Talisman:</gold> ${active.displayName} <gray>(${active.subtitle})</gray>",
                )
            }
        }
        doubleJumpService?.registerProvider(PROFILE_SECTION_ID) { player ->
            val active = resolveActiveTalisman(player) ?: return@registerProvider null
            if (active.effects.doubleJumpVelocity <= 0.0) return@registerProvider null
            DoubleJumpSpec(
                velocity = active.effects.doubleJumpVelocity,
                cooldownMs = active.effects.doubleJumpCooldownMs,
                particle = Particle.GUST,
                accentParticle = Particle.CLOUD,
                sound = Sound.ENTITY_BREEZE_JUMP,
                soundPitch = 1.15f,
            )
        }
    }

    fun reload(onlinePlayers: Iterable<Player>) {
        unregisterGrants()
        registerGrants()
        activeCache.clear()
        onlinePlayers.forEach { refreshActiveTalisman(it) }
    }

    fun stop(onlinePlayers: Iterable<Player>) {
        unregisterGrants()
        hooks.placeholders.unregister("talisman")
        profileSections.unregister(PROFILE_SECTION_ID)
        doubleJumpService?.unregisterProvider(PROFILE_SECTION_ID)
        onlinePlayers.forEach { clearAttributes(it) }
        boostedMounts.values.forEach { mount ->
            mount.getAttribute(Attribute.MOVEMENT_SPEED)?.removeModifier(mountSpeedModifierKey)
        }
        boostedMounts.clear()
        activeCache.clear()
    }

    fun createTalismanItem(talisman: TalismanDefinition, amount: Int = 1): ItemStack {
        val builder = DataItemBuilder(talisman.material, amount.coerceIn(1, 64))
            .displayName(messages.parseItemText(talisman.displayName))
            .lore(talisman.lore.map { messages.parseItemText(it) })
            .maxStackSize(1)
            .pdcString(keys.talismanId, talisman.id)
        itemModelProvider.apply(builder, talisman.visual)
        return builder.build()
    }

    fun getTalismanId(item: ItemStack?): String? {
        if (item == null || item.type.isAir) return null
        return item.persistentDataContainer.get(keys.talismanId, PersistentDataType.STRING)
    }

    fun resolveActiveTalisman(player: Player): TalismanDefinition? {
        val cached = activeCache[player.uniqueId]
        if (cached != null) {
            return if (cached.isEmpty()) null else registry.get(cached)
        }
        val found = scanActiveTalisman(player)
        activeCache[player.uniqueId] = found?.id ?: ""
        return found
    }

    fun refreshActiveTalisman(player: Player): TalismanDefinition? {
        val found = scanActiveTalisman(player)
        activeCache[player.uniqueId] = found?.id ?: ""
        syncAttributes(player, found)
        syncMountModifier(player, player.vehicle, found)
        return found
    }

    fun syncAttributes(player: Player, active: TalismanDefinition? = resolveActiveTalisman(player)) {
        val fx = active?.effects
        syncAttribute(
            player = player,
            attribute = Attribute.MOVEMENT_SPEED,
            key = speedModifierKey,
            value = fx?.movementSpeedMultiplier ?: 0.0,
            operation = AttributeModifier.Operation.ADD_SCALAR,
        )
        syncAttribute(
            player = player,
            attribute = Attribute.BLOCK_INTERACTION_RANGE,
            key = blockReachModifierKey,
            value = fx?.blockInteractionRangeBonus ?: 0.0,
            operation = AttributeModifier.Operation.ADD_NUMBER,
        )
        syncAttribute(
            player = player,
            attribute = Attribute.BLOCK_BREAK_SPEED,
            key = blockBreakSpeedModifierKey,
            value = fx?.blockBreakSpeedMultiplier ?: 0.0,
            operation = AttributeModifier.Operation.ADD_SCALAR,
        )
        syncAttribute(
            player = player,
            attribute = Attribute.STEP_HEIGHT,
            key = stepHeightModifierKey,
            value = fx?.stepHeightBonus ?: 0.0,
            operation = AttributeModifier.Operation.ADD_NUMBER,
        )
    }

    fun clearAttributes(player: Player) {
        player.getAttribute(Attribute.MOVEMENT_SPEED)?.removeModifier(speedModifierKey)
        player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE)?.removeModifier(blockReachModifierKey)
        player.getAttribute(Attribute.BLOCK_BREAK_SPEED)?.removeModifier(blockBreakSpeedModifierKey)
        player.getAttribute(Attribute.STEP_HEIGHT)?.removeModifier(stepHeightModifierKey)
        clearMountModifier(player.uniqueId, player.vehicle)
    }

    fun syncMountModifier(
        player: Player,
        vehicle: Entity?,
        active: TalismanDefinition? = resolveActiveTalisman(player),
    ) {
        val prev = boostedMounts[player.uniqueId]
        if (prev != null && prev.uniqueId != vehicle?.uniqueId) {
            prev.getAttribute(Attribute.MOVEMENT_SPEED)?.removeModifier(mountSpeedModifierKey)
            boostedMounts.remove(player.uniqueId)
        }
        val mount = vehicle as? LivingEntity
        val bonus = active?.effects?.mountSpeedMultiplier ?: 0.0
        if (mount == null || bonus <= 0.0) {
            mount?.getAttribute(Attribute.MOVEMENT_SPEED)?.removeModifier(mountSpeedModifierKey)
            boostedMounts.remove(player.uniqueId)
            return
        }
        val attr = mount.getAttribute(Attribute.MOVEMENT_SPEED) ?: return
        val existing = attr.getModifier(mountSpeedModifierKey)
        if (existing != null && existing.amount == bonus && existing.operation == AttributeModifier.Operation.ADD_SCALAR) {
            boostedMounts[player.uniqueId] = mount
            return
        }
        if (existing != null) attr.removeModifier(mountSpeedModifierKey)
        attr.addModifier(AttributeModifier(mountSpeedModifierKey, bonus, AttributeModifier.Operation.ADD_SCALAR))
        boostedMounts[player.uniqueId] = mount
    }

    fun clearMountModifier(playerId: UUID, vehicle: Entity? = null) {
        boostedMounts.remove(playerId)?.getAttribute(Attribute.MOVEMENT_SPEED)?.removeModifier(mountSpeedModifierKey)
        (vehicle as? LivingEntity)?.getAttribute(Attribute.MOVEMENT_SPEED)?.removeModifier(mountSpeedModifierKey)
    }

    fun clearPlayer(playerId: UUID, player: Player? = null) {
        activeCache.remove(playerId)
        if (player != null) {
            clearAttributes(player)
        } else {
            clearMountModifier(playerId)
        }
    }

    private fun scanActiveTalisman(player: Player): TalismanDefinition? {
        val inventory = player.inventory
        getTalismanId(inventory.itemInOffHand)?.let { id ->
            registry.get(id)?.let { return it }
        }
        if (registry.settings.activationMode == TalismanActivationMode.OFFHAND_ONLY) {
            return null
        }
        for (slot in 0 until 9) {
            val stack = inventory.getItem(slot) ?: continue
            val id = getTalismanId(stack) ?: continue
            registry.get(id)?.let { return it }
        }
        return null
    }

    private fun syncAttribute(
        player: Player,
        attribute: Attribute,
        key: NamespacedKey,
        value: Double,
        operation: AttributeModifier.Operation,
    ) {
        val instance = player.getAttribute(attribute) ?: return
        val existing = instance.getModifier(key)
        if (value == 0.0) {
            if (existing != null) instance.removeModifier(key)
            return
        }
        if (existing != null && existing.amount == value && existing.operation == operation) {
            return
        }
        if (existing != null) instance.removeModifier(key)
        instance.addModifier(AttributeModifier(key, value, operation))
    }

    private fun registerGrants() {
        registeredItemKeys.clear()
        registry.all().forEach { talisman ->
            val key = "$ITEM_GRANT_PREFIX${talisman.id}"
            registeredItemKeys += key
            itemGrantRegistry.register(key) { _, amount ->
                createTalismanItem(talisman, amount)
            }
        }
    }

    private fun unregisterGrants() {
        registeredItemKeys.forEach { itemGrantRegistry.unregister(it) }
        registeredItemKeys.clear()
    }

    companion object {
        const val ITEM_GRANT_PREFIX = "talisman_"
        const val PROFILE_SECTION_ID = "talismans"
    }
}
