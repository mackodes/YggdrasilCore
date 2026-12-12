package com.mackodes.yggdrasilcore.core.config

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import io.papermc.paper.datacomponent.item.ItemLore
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

class DataItemBuilder(material: Material, amount: Int = 1) {
    private val item = ItemStack.of(material, amount)

    fun displayName(component: Component): DataItemBuilder = apply {
        item.setData(
            DataComponentTypes.CUSTOM_NAME,
            component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE),
        )
    }

    fun lore(lines: List<Component>): DataItemBuilder = apply {
        val normalized = lines.map {
            it.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
        }
        item.setData(DataComponentTypes.LORE, ItemLore.lore(normalized))
    }

    fun itemModel(modelKey: Key): DataItemBuilder = apply {
        item.setData(DataComponentTypes.ITEM_MODEL, modelKey)
    }

    fun customModelData(value: Int): DataItemBuilder = apply {
        item.setData(
            DataComponentTypes.CUSTOM_MODEL_DATA,
            CustomModelData.customModelData().addFloat(value.toFloat()).build(),
        )
    }

    fun maxStackSize(size: Int): DataItemBuilder = apply {
        item.setData(DataComponentTypes.MAX_STACK_SIZE, size.coerceIn(1, 99))
    }

    fun unbreakable(value: Boolean = true): DataItemBuilder = apply {
        if (value) {
            item.setData(DataComponentTypes.UNBREAKABLE)
        } else {
            item.resetData(DataComponentTypes.UNBREAKABLE)
        }
    }

    fun glint(value: Boolean): DataItemBuilder = apply {
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, value)
    }

    fun pdcString(key: NamespacedKey, value: String): DataItemBuilder = apply {
        item.editPersistentDataContainer { pdc ->
            pdc.set(key, PersistentDataType.STRING, value)
        }
    }

    fun pdcInt(key: NamespacedKey, value: Int): DataItemBuilder = apply {
        item.editPersistentDataContainer { pdc ->
            pdc.set(key, PersistentDataType.INTEGER, value)
        }
    }

    fun pdcByte(key: NamespacedKey, value: Byte): DataItemBuilder = apply {
        item.editPersistentDataContainer { pdc ->
            pdc.set(key, PersistentDataType.BYTE, value)
        }
    }

    fun edit(block: (ItemStack) -> Unit): DataItemBuilder = apply {
        block(item)
    }

    fun build(): ItemStack = item.clone()
}
