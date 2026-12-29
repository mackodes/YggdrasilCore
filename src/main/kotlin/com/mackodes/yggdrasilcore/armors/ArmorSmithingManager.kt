package com.mackodes.yggdrasilcore.armors

import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.Bukkit
import org.bukkit.Keyed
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

class ArmorSmithingManager(
    private val plugin: Plugin,
    private val registry: ArmorRegistry,
    private val keys: PluginKeys,
    private val templateRuneMaterialResolver: (String) -> Material?,
) : Listener {
    private val recipesByKey = LinkedHashMap<NamespacedKey, ArmorPieceDefinition>()

    fun registerRecipes() {
        unregisterRecipes()
        if (!registry.settings.smithingEnabled) return

        registry.all().forEach { piece ->
            val templateRuneId = piece.smithingTemplateRune ?: return@forEach
            val from = piece.smithingFrom ?: return@forEach
            val additionMaterial = piece.smithingAdditionMaterial ?: return@forEach
            val templateMaterial = templateRuneMaterialResolver(templateRuneId) ?: return@forEach
            val baseMaterial = when (from) {
                is SmithingBaseRequirement.VanillaMaterial -> from.material
                is SmithingBaseRequirement.CustomArmor -> registry.get(from.armorId)?.material ?: return@forEach
            }

            val recipeKey = NamespacedKey(plugin, "armor_smith_${piece.id}")
            val recipe = SmithingTransformRecipe(
                recipeKey,
                registry.createItem(piece, 1),
                RecipeChoice.MaterialChoice(templateMaterial),
                RecipeChoice.MaterialChoice(baseMaterial),
                RecipeChoice.MaterialChoice(additionMaterial),
            )
            Bukkit.addRecipe(recipe)
            recipesByKey[recipeKey] = piece
        }
    }

    fun unregisterRecipes() {
        recipesByKey.keys.forEach { Bukkit.removeRecipe(it) }
        recipesByKey.clear()
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPrepareSmithing(event: PrepareSmithingEvent) {
        val inv = event.inventory
        val template = inv.inputTemplate
        val base = inv.inputEquipment
        val addition = inv.inputMineral
        val recipe = inv.recipe as? SmithingTransformRecipe
        val piece = recipe?.let { recipesByKey[it.key] }

        // Prevent custom vault templates from being consumed by vanilla armor trim recipes.
        if (piece == null) {
            val recipeNamespace = (inv.recipe as? Keyed)?.key?.namespace
            if (recipeNamespace != plugin.name.lowercase() &&
                template != null && !template.type.isAir &&
                template.persistentDataContainer.get(keys.vaultMaterial, PersistentDataType.STRING) != null
            ) {
                event.result = null
            }
            return
        }

        if (template == null || template.type.isAir ||
            base == null || base.type.isAir ||
            addition == null || addition.type.isAir
        ) {
            event.result = null
            return
        }

        val expectedTemplateRune = piece.smithingTemplateRune
        val actualTemplateRune = template.persistentDataContainer.get(keys.vaultMaterial, PersistentDataType.STRING)
        if (expectedTemplateRune == null || actualTemplateRune != expectedTemplateRune) {
            event.result = null
            return
        }

        val additionValid = addition.type == piece.smithingAdditionMaterial &&
            addition.persistentDataContainer.get(keys.vaultMaterial, PersistentDataType.STRING) == null &&
            registry.resolveArmorId(addition) == null
        if (!additionValid) {
            event.result = null
            return
        }

        val baseValid = when (val req = piece.smithingFrom) {
            is SmithingBaseRequirement.VanillaMaterial ->
                base.type == req.material && registry.resolveArmorId(base) == null
            is SmithingBaseRequirement.CustomArmor ->
                registry.resolveArmorId(base) == req.armorId
            null -> false
        }
        if (!baseValid) {
            event.result = null
            return
        }

        val upgraded = registry.createItem(piece, 1)
        if (registry.settings.preserveEnchantmentsOnUpgrade && base.enchantments.isNotEmpty()) {
            upgraded.addUnsafeEnchantments(base.enchantments)
        }
        event.result = upgraded
    }
}
