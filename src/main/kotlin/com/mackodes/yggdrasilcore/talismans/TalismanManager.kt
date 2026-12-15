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
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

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
    private val registeredItemKeys = mutableListOf<String>()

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
        onlinePlayers.forEach { syncSpeedModifier(it) }
    }

    fun stop(onlinePlayers: Iterable<Player>) {
        unregisterGrants()
        hooks.placeholders.unregister("talisman")
        profileSections.unregister(PROFILE_SECTION_ID)
        doubleJumpService?.unregisterProvider(PROFILE_SECTION_ID)
        onlinePlayers.forEach { clearSpeedModifier(it) }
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

    fun syncSpeedModifier(player: Player, active: TalismanDefinition? = resolveActiveTalisman(player)) {
        val speed = active?.effects?.movementSpeedMultiplier ?: 0.0
        val instance = player.getAttribute(Attribute.MOVEMENT_SPEED) ?: return
        val existing = instance.getModifier(speedModifierKey)
        if (speed == 0.0) {
            if (existing != null) instance.removeModifier(speedModifierKey)
            return
        }
        if (existing != null && existing.amount == speed && existing.operation == AttributeModifier.Operation.ADD_SCALAR) {
            return
        }
        if (existing != null) instance.removeModifier(speedModifierKey)
        instance.addModifier(AttributeModifier(speedModifierKey, speed, AttributeModifier.Operation.ADD_SCALAR))
    }

    fun clearSpeedModifier(player: Player) {
        player.getAttribute(Attribute.MOVEMENT_SPEED)?.removeModifier(speedModifierKey)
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
