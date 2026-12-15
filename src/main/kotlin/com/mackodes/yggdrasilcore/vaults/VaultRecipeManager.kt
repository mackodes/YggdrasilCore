package com.mackodes.yggdrasilcore.vaults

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

class VaultRecipeManager(
    private val plugin: Plugin,
    private val registry: VaultRegistry,
) : Listener {
    private val karlsRecipeKey = NamespacedKey(plugin, "vault_craft_karls_wooden")
    private val jarlsRecipeKey = NamespacedKey(plugin, "vault_craft_jarls_runic")
    private val odinsRecipeKey = NamespacedKey(plugin, "vault_craft_odins_mythic")
    private val registeredKeys = mutableListOf<NamespacedKey>()

    fun registerRecipes() {
        unregisterRecipes()
        if (!registry.settings.craftingEnabled) return

        val shard = registry.getMaterial(MAT_RUNIC_SHARD)
        val karls = registry.get(VAULT_KARLS)
        if (shard != null && karls != null && karls.enabled) {
            val recipe = ShapedRecipe(karlsRecipeKey, registry.createKeyItem(karls, 1)).apply {
                shape(" S ", "STS", " S ")
                setIngredient('S', shard.material)
                setIngredient('T', Material.TRIAL_KEY)
            }
            Bukkit.addRecipe(recipe)
            registeredKeys += karlsRecipeKey
        }

        val jarlRune = registry.getMaterial(MAT_JARL_RUNE)
        val jarls = registry.get(VAULT_JARLS)
        if (karls != null && jarlRune != null && jarls != null && jarls.enabled) {
            val recipe = ShapedRecipe(jarlsRecipeKey, registry.createKeyItem(jarls, 1)).apply {
                shape("KKK", "IRI", " I ")
                setIngredient('K', karls.key.material)
                setIngredient('I', Material.IRON_BLOCK)
                setIngredient('R', jarlRune.material)
            }
            Bukkit.addRecipe(recipe)
            registeredKeys += jarlsRecipeKey
        }

        val odinRune = registry.getMaterial(MAT_ODIN_RUNE)
        val odins = registry.get(VAULT_ODINS)
        if (jarls != null && odinRune != null && odins != null && odins.enabled) {
            val recipe = ShapedRecipe(odinsRecipeKey, registry.createKeyItem(odins, 1)).apply {
                shape("JJJ", "GOG", " G ")
                setIngredient('J', jarls.key.material)
                setIngredient('G', Material.GOLD_BLOCK)
                setIngredient('O', odinRune.material)
            }
            Bukkit.addRecipe(recipe)
            registeredKeys += odinsRecipeKey
        }
    }

    fun unregisterRecipes() {
        registeredKeys.forEach { Bukkit.removeRecipe(it) }
        registeredKeys.clear()
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPrepareCraft(event: PrepareItemCraftEvent) {
        val recipe = event.recipe as? ShapedRecipe ?: return
        val key = recipe.key
        if (key != karlsRecipeKey && key != jarlsRecipeKey && key != odinsRecipeKey) return

        val matrix = event.inventory.matrix
        val valid = when (key) {
            karlsRecipeKey -> validateKarls(matrix)
            jarlsRecipeKey -> validateJarls(matrix)
            odinsRecipeKey -> validateOdins(matrix)
            else -> false
        }
        if (!valid) {
            event.inventory.result = null
        }
    }

    private fun validateKarls(matrix: Array<ItemStack?>): Boolean {
        var shards = 0
        var trialKeys = 0
        for (item in matrix) {
            if (item == null || item.type.isAir) continue
            when {
                registry.resolveMaterialId(item) == MAT_RUNIC_SHARD -> shards++
                item.type == Material.TRIAL_KEY && registry.resolveKeyVaultId(item) == null -> trialKeys++
                else -> return false
            }
        }
        return shards == 4 && trialKeys == 1
    }

    private fun validateJarls(matrix: Array<ItemStack?>): Boolean {
        var karlKeys = 0
        var ironBlocks = 0
        var jarlRunes = 0
        for (item in matrix) {
            if (item == null || item.type.isAir) continue
            when {
                registry.resolveKeyVaultId(item) == VAULT_KARLS -> karlKeys++
                item.type == Material.IRON_BLOCK && registry.resolveMaterialId(item) == null -> ironBlocks++
                registry.resolveMaterialId(item) == MAT_JARL_RUNE -> jarlRunes++
                else -> return false
            }
        }
        return karlKeys == 3 && ironBlocks == 3 && jarlRunes == 1
    }

    private fun validateOdins(matrix: Array<ItemStack?>): Boolean {
        var jarlKeys = 0
        var goldBlocks = 0
        var odinRunes = 0
        for (item in matrix) {
            if (item == null || item.type.isAir) continue
            when {
                registry.resolveKeyVaultId(item) == VAULT_JARLS -> jarlKeys++
                item.type == Material.GOLD_BLOCK && registry.resolveMaterialId(item) == null -> goldBlocks++
                registry.resolveMaterialId(item) == MAT_ODIN_RUNE -> odinRunes++
                else -> return false
            }
        }
        return jarlKeys == 3 && goldBlocks == 3 && odinRunes == 1
    }

    companion object {
        const val MAT_RUNIC_SHARD = "runic_key_shard"
        const val MAT_JARL_RUNE = "jarl_key_rune"
        const val MAT_ODIN_RUNE = "odin_key_rune"
        const val VAULT_KARLS = "karls_wooden"
        const val VAULT_JARLS = "jarls_runic"
        const val VAULT_ODINS = "odins_mythic"
    }
}
