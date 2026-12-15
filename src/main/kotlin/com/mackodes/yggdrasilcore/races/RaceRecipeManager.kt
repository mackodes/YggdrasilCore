package com.mackodes.yggdrasilcore.races

import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.PrepareItemCraftEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.plugin.Plugin

class RaceRecipeManager(
    private val plugin: Plugin,
    private val registry: RaceRegistry,
    private val raceManager: RaceManager,
) : Listener {
    private val tier3RecipeKey = NamespacedKey(plugin, "race_craft_tier3_rune")
    private val masterRecipeKey = NamespacedKey(plugin, "race_craft_master_rune")
    private val tier2RecipeRaceIds = mutableMapOf<NamespacedKey, String>()
    private val registeredKeys = mutableListOf<NamespacedKey>()
    private val pluginNamespace = plugin.name.lowercase()

    fun registerRecipes() {
        unregisterRecipes()
        val standardRaces = registry.all().filter { !it.legendary }
        if (standardRaces.isEmpty()) return

        val shards = registry.settings.runeShards
        standardRaces.forEach { race ->
            val catalyst = race.catalystMaterial ?: return@forEach
            val key = NamespacedKey(plugin, "race_craft_tier2_${race.id}")
            val recipe = ShapedRecipe(key, raceManager.createUpgradeRune(race, 1)).apply {
                shape("SSS", "SCS", "SSS")
                setIngredient('S', shards.tier2.material)
                setIngredient('C', catalyst)
            }
            Bukkit.addRecipe(recipe)
            registeredKeys += key
            tier2RecipeRaceIds[key] = race.id
        }

        val placeholderRace = standardRaces.first()
        val tier3Recipe = ShapedRecipe(tier3RecipeKey, raceManager.createTier3Rune(placeholderRace, 1)).apply {
            shape("SSS", "SRS", "SSS")
            setIngredient('S', shards.tier3.material)
            setIngredient('R', registry.settings.upgradeRune.material)
        }
        Bukkit.addRecipe(tier3Recipe)
        registeredKeys += tier3RecipeKey

        val masterRecipe = ShapedRecipe(masterRecipeKey, raceManager.createMasterRune(placeholderRace, 1)).apply {
            shape("MNM", "MRM", "MMM")
            setIngredient('M', shards.master.material)
            setIngredient('N', Material.NETHER_STAR)
            setIngredient('R', registry.settings.tier3Rune.material)
        }
        Bukkit.addRecipe(masterRecipe)
        registeredKeys += masterRecipeKey
    }

    fun unregisterRecipes() {
        registeredKeys.forEach { Bukkit.removeRecipe(it) }
        registeredKeys.clear()
        tier2RecipeRaceIds.clear()
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPrepareCraft(event: PrepareItemCraftEvent) {
        val recipe = event.recipe as? ShapedRecipe ?: return
        val key = recipe.key
        val matrix = event.inventory.matrix
        if (matrix.size < 9) return

        val tier2RaceId = tier2RecipeRaceIds[key]
        if (tier2RaceId != null) {
            val race = registry.get(tier2RaceId)
            val valid = race != null && validateTier2Matrix(matrix, race)
            if (!valid) {
                event.inventory.result = null
            }
            return
        }

        if (key == tier3RecipeKey) {
            val targetRace = resolveTier3Target(matrix)
            event.inventory.result = targetRace?.let { raceManager.createTier3Rune(it, 1) }
            return
        }

        if (key == masterRecipeKey) {
            val targetRace = resolveMasterTarget(matrix)
            event.inventory.result = targetRace?.let { raceManager.createMasterRune(it, 1) }
        }
    }

    private fun validateTier2Matrix(matrix: Array<ItemStack?>, race: RaceDefinition): Boolean {
        val catalyst = race.catalystMaterial ?: return false
        for (slot in OUTER_RING_SLOTS) {
            if (raceManager.getRuneShardId(matrix[slot]) != SHARD_TIER2) return false
        }
        val center = matrix[4] ?: return false
        return center.type == catalyst && hasNoCustomPluginTag(center)
    }

    private fun resolveTier3Target(matrix: Array<ItemStack?>): RaceDefinition? {
        for (slot in OUTER_RING_SLOTS) {
            if (raceManager.getRuneShardId(matrix[slot]) != SHARD_TIER3) return null
        }
        val raceId = raceManager.getUpgradeRuneRaceId(matrix[4]) ?: return null
        return registry.get(raceId)?.takeIf { !it.legendary }
    }

    private fun resolveMasterTarget(matrix: Array<ItemStack?>): RaceDefinition? {
        for (slot in MASTER_SHARD_SLOTS) {
            if (raceManager.getRuneShardId(matrix[slot]) != SHARD_MASTER) return null
        }
        val star = matrix[1] ?: return null
        if (star.type != Material.NETHER_STAR || !hasNoCustomPluginTag(star)) return null

        val raceId = raceManager.getTier3RuneRaceId(matrix[4]) ?: return null
        return registry.get(raceId)?.takeIf { !it.legendary }
    }

    private fun hasNoCustomPluginTag(item: ItemStack): Boolean =
        item.persistentDataContainer.keys.none { it.namespace == pluginNamespace }

    companion object {
        private const val SHARD_TIER2 = "tier2"
        private const val SHARD_TIER3 = "tier3"
        private const val SHARD_MASTER = "master"
        private val OUTER_RING_SLOTS = intArrayOf(0, 1, 2, 3, 5, 6, 7, 8)
        private val MASTER_SHARD_SLOTS = intArrayOf(0, 2, 3, 5, 6, 7, 8)
    }
}
