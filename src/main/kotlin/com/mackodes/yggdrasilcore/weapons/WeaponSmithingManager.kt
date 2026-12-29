package com.mackodes.yggdrasilcore.weapons

import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.PrepareSmithingEvent
import org.bukkit.inventory.RecipeChoice
import org.bukkit.inventory.SmithingTransformRecipe
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

class WeaponSmithingManager(
    private val plugin: Plugin,
    private val registry: WeaponRegistry,
    private val keys: PluginKeys,
    private val templateMaterialResolver: (String) -> Material?,
) : Listener {
    private val recipesByKey = LinkedHashMap<NamespacedKey, WeaponDefinition>()

    fun registerRecipes() {
        unregisterRecipes()
        if (!registry.settings.smithingEnabled) return

        registry.all().forEach { weapon ->
            val templateId = weapon.smithingTemplate ?: return@forEach
            val fromMat = weapon.smithingFrom ?: return@forEach
            val additionMat = weapon.smithingAddition ?: return@forEach
            val templateMat = templateMaterialResolver(templateId) ?: return@forEach

            val recipeKey = NamespacedKey(plugin, "weapon_smith_${weapon.id}")
            val recipe = SmithingTransformRecipe(
                recipeKey,
                registry.createItem(weapon, 1),
                RecipeChoice.MaterialChoice(templateMat),
                RecipeChoice.MaterialChoice(fromMat),
                RecipeChoice.MaterialChoice(additionMat),
            )
            Bukkit.addRecipe(recipe)
            recipesByKey[recipeKey] = weapon
        }
    }

    fun unregisterRecipes() {
        recipesByKey.keys.forEach { Bukkit.removeRecipe(it) }
        recipesByKey.clear()
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPrepareSmithing(event: PrepareSmithingEvent) {
        val inv = event.inventory
        val recipe = inv.recipe as? SmithingTransformRecipe ?: return
        val weapon = recipesByKey[recipe.key] ?: return

        val template = inv.inputTemplate
        val base = inv.inputEquipment
        val addition = inv.inputMineral
        if (template == null || template.type.isAir ||
            base == null || base.type.isAir ||
            addition == null || addition.type.isAir
        ) {
            event.result = null
            return
        }

        val expectedTemplate = weapon.smithingTemplate
        val actualTemplate = template.persistentDataContainer.get(keys.vaultMaterial, PersistentDataType.STRING)
        if (expectedTemplate == null || actualTemplate != expectedTemplate) {
            event.result = null
            return
        }

        val basePdc = base.persistentDataContainer
        val baseValid = base.type == weapon.smithingFrom &&
            !basePdc.has(keys.weaponId, PersistentDataType.STRING) &&
            !basePdc.has(keys.artifactId, PersistentDataType.STRING)
        if (!baseValid) {
            event.result = null
            return
        }

        val addPdc = addition.persistentDataContainer
        val additionValid = addition.type == weapon.smithingAddition &&
            !addPdc.has(keys.vaultMaterial, PersistentDataType.STRING) &&
            !addPdc.has(keys.armorId, PersistentDataType.STRING) &&
            !addPdc.has(keys.weaponId, PersistentDataType.STRING)
        if (!additionValid) {
            event.result = null
            return
        }

        val upgraded = registry.createItem(weapon, 1)
        if (registry.settings.preserveEnchantmentsOnUpgrade && base.enchantments.isNotEmpty()) {
            upgraded.addUnsafeEnchantments(base.enchantments)
        }
        event.result = upgraded
    }
}
