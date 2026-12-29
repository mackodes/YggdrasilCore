package com.mackodes.yggdrasilcore.weapons

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.inventory.EquipmentSlotGroup
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import java.util.logging.Logger

class WeaponRegistry(
    private val configManager: ConfigManager,
    private val keys: PluginKeys?,
    private val messages: MessageService?,
    private val itemModelProvider: VanillaItemModelProvider?,
    private val logger: Logger,
) {
    private var configuration = WeaponConfiguration(WeaponSettings(), emptyMap())

    val settings: WeaponSettings
        get() = configuration.settings

    fun reload() {
        val yaml = configManager.load(FILE_NAME)
        configuration = WeaponConfigLoader.parse(yaml, logger)
        logger.info("Loaded ${configuration.weapons.size} mid-game Norse weapon(s) from $FILE_NAME.")
    }

    fun all(): List<WeaponDefinition> = configuration.weapons.values.toList()

    fun get(id: String): WeaponDefinition? = configuration.weapons[id.lowercase()]

    fun resolveWeaponId(stack: ItemStack?): String? {
        val activeKeys = keys ?: return null
        if (stack == null || stack.type.isAir) return null
        return stack.persistentDataContainer.get(activeKeys.weaponId, PersistentDataType.STRING)
    }

    fun resolve(stack: ItemStack?): WeaponDefinition? {
        val id = resolveWeaponId(stack) ?: return null
        return get(id)
    }

    fun createItem(def: WeaponDefinition, amount: Int = 1): ItemStack {
        val activeKeys = requireNotNull(keys) { "PluginKeys required to build weapon items" }
        val activeMessages = requireNotNull(messages) { "MessageService required to build weapon items" }

        val builder = DataItemBuilder(def.material, amount.coerceAtLeast(1))
            .displayName(activeMessages.parseItemText(def.displayName))
            .lore(def.lore.map { activeMessages.parseItemText(it) })
            .maxStackSize(1)
            .pdcString(activeKeys.weaponId, def.id)

        if (def.unbreakable) {
            builder.unbreakable(true)
        }

        itemModelProvider?.apply(
            builder,
            ItemVisualSpec(
                itemModel = def.itemModel,
                customModelData = def.customModelData,
                glint = def.glint,
            ),
        )

        if (def.attributes.hasAny()) {
            builder.edit { stack ->
                val modifiers = ItemAttributeModifiers.itemAttributes()
                def.attributes.attackDamage?.let { dmg ->
                    modifiers.addModifier(
                        Attribute.ATTACK_DAMAGE,
                        AttributeModifier(
                            activeKeys.custom("weapon_${def.id}_attack_damage"),
                            dmg,
                            AttributeModifier.Operation.ADD_NUMBER,
                            EquipmentSlotGroup.MAINHAND,
                        ),
                    )
                }
                def.attributes.attackSpeed?.let { speed ->
                    modifiers.addModifier(
                        Attribute.ATTACK_SPEED,
                        AttributeModifier(
                            activeKeys.custom("weapon_${def.id}_attack_speed"),
                            speed,
                            AttributeModifier.Operation.ADD_NUMBER,
                            EquipmentSlotGroup.MAINHAND,
                        ),
                    )
                }
                def.attributes.entityInteractionRange?.let { reach ->
                    modifiers.addModifier(
                        Attribute.ENTITY_INTERACTION_RANGE,
                        AttributeModifier(
                            activeKeys.custom("weapon_${def.id}_reach"),
                            reach,
                            AttributeModifier.Operation.ADD_NUMBER,
                            EquipmentSlotGroup.MAINHAND,
                        ),
                    )
                }
                stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, modifiers.build())
            }
        }

        return builder.build()
    }

    companion object {
        const val FILE_NAME = "weapons.yml"
    }
}
