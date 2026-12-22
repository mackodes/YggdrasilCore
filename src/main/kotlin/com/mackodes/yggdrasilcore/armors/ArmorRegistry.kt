package com.mackodes.yggdrasilcore.armors

import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.model.ItemVisualSpec
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.Equippable
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers
import net.kyori.adventure.key.Key
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import java.util.logging.Logger

class ArmorRegistry(
    private val configManager: ConfigManager,
    private val keys: PluginKeys,
    private val messages: MessageService,
    private val itemModelProvider: VanillaItemModelProvider,
    private val logger: Logger,
) {
    private var configuration: ArmorConfiguration = ArmorConfiguration(
        settings = ArmorSettings(),
        sets = emptyMap(),
        pieces = emptyMap(),
    )

    val settings: ArmorSettings
        get() = configuration.settings

    val sets: Map<String, ArmorSetDefinition>
        get() = configuration.sets

    fun reload() {
        val yaml = configManager.load(ARMORS_CONFIG)
        configuration = ArmorConfigLoader.parse(yaml, logger)
        logger.info("Loaded ${configuration.pieces.size} Norse armor piece(s) across ${configuration.sets.size} set(s).")
    }

    fun all(): Collection<ArmorPieceDefinition> = configuration.pieces.values

    fun get(id: String): ArmorPieceDefinition? = configuration.pieces[id.lowercase()]

    fun getSet(setId: String): ArmorSetDefinition? = configuration.sets[setId.lowercase()]

    fun resolveArmorId(stack: ItemStack?): String? {
        if (stack == null || stack.type.isAir) return null
        return stack.persistentDataContainer.get(keys.armorId, PersistentDataType.STRING)
    }

    fun resolvePiece(stack: ItemStack?): ArmorPieceDefinition? {
        val id = resolveArmorId(stack) ?: return null
        return get(id)
    }

    fun createItem(def: ArmorPieceDefinition, amount: Int = 1): ItemStack {
        val namespace = configManager.coreConfig().getString("visuals.namespace", "yggdrasilcore") ?: "yggdrasilcore"
        val builder = DataItemBuilder(def.material, amount.coerceAtLeast(1))
            .displayName(messages.parse(def.displayName))
            .lore(def.lore.map { messages.parse(it) })
            .unbreakable(def.unbreakable)
            .pdcString(keys.armorId, def.id)
            .pdcString(keys.armorSetId, def.setId)

        itemModelProvider.apply(
            builder,
            ItemVisualSpec(
                itemModel = def.itemModel,
                customModelData = def.customModelData,
                glint = def.glint,
            ),
        )

        builder.edit { stack ->
            val equippableBuilder = Equippable.equippable(def.slot.equipmentSlot)
            def.equipmentAsset?.let { asset ->
                val assetKey = if (':' in asset) Key.key(asset) else Key.key(namespace, asset)
                equippableBuilder.assetId(assetKey)
            }
            stack.setData(DataComponentTypes.EQUIPPABLE, equippableBuilder.build())

            val modifiers = ItemAttributeModifiers.itemAttributes()
            val slotGroup = def.slot.slotGroup
            if (def.attributes.armor > 0.0) {
                modifiers.addModifier(
                    Attribute.ARMOR,
                    AttributeModifier(
                        keys.custom("armor_${def.id}_armor"),
                        def.attributes.armor,
                        AttributeModifier.Operation.ADD_NUMBER,
                        slotGroup,
                    ),
                )
            }
            if (def.attributes.armorToughness > 0.0) {
                modifiers.addModifier(
                    Attribute.ARMOR_TOUGHNESS,
                    AttributeModifier(
                        keys.custom("armor_${def.id}_toughness"),
                        def.attributes.armorToughness,
                        AttributeModifier.Operation.ADD_NUMBER,
                        slotGroup,
                    ),
                )
            }
            if (def.attributes.knockbackResistance > 0.0) {
                modifiers.addModifier(
                    Attribute.KNOCKBACK_RESISTANCE,
                    AttributeModifier(
                        keys.custom("armor_${def.id}_kb"),
                        def.attributes.knockbackResistance,
                        AttributeModifier.Operation.ADD_NUMBER,
                        slotGroup,
                    ),
                )
            }
            if (def.attributes.maxHealth > 0.0) {
                modifiers.addModifier(
                    Attribute.MAX_HEALTH,
                    AttributeModifier(
                        keys.custom("armor_${def.id}_health"),
                        def.attributes.maxHealth,
                        AttributeModifier.Operation.ADD_NUMBER,
                        slotGroup,
                    ),
                )
            }
            stack.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, modifiers.build())
        }

        return builder.build()
    }

    companion object {
        const val ARMORS_CONFIG = "armors.yml"
    }
}
