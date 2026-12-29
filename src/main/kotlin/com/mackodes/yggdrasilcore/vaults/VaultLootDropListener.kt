package com.mackodes.yggdrasilcore.vaults

import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import org.bukkit.entity.EntityType
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.world.LootGenerateEvent
import java.util.concurrent.ThreadLocalRandom

class VaultLootDropListener(
    private val registry: VaultRegistry,
    private val itemGrantRegistry: ItemGrantRegistry,
) : Listener {

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onLootGenerate(event: LootGenerateEvent) {
        val tableKey = event.lootTable.key.key.lowercase()
        val acq = registry.settings.acquisition
        val rng = ThreadLocalRandom.current()

        if (tableKey in EARLY_CHEST_TABLES) {
            val karls = registry.get(VaultRecipeManager.VAULT_KARLS)
            if (karls != null && karls.enabled && acq.earlyChestKeyChance > 0.0 && rng.nextDouble() < acq.earlyChestKeyChance) {
                event.loot.add(registry.createKeyItem(karls, 1))
            }
            val shard = registry.getMaterial(VaultRecipeManager.MAT_RUNIC_SHARD)
            if (shard != null && acq.earlyChestShardChance > 0.0 && rng.nextDouble() < acq.earlyChestShardChance) {
                event.loot.add(registry.createMaterialItem(shard, rng.nextInt(1, 3)))
            }
            if (acq.earlyChestTier2ShardChance > 0.0 && rng.nextDouble() < acq.earlyChestTier2ShardChance) {
                itemGrantRegistry.resolve("race_shard_tier2", rng.nextInt(1, 3))?.let { event.loot.add(it) }
            }
            return
        }

        val isOminousTrial = "trial_chambers" in tableKey && "ominous" in tableKey
        if (tableKey in HIGH_RISK_CHEST_TABLES || isOminousTrial) {
            val jarls = registry.get(VaultRecipeManager.VAULT_JARLS)
            if (jarls != null && jarls.enabled && acq.highRiskChestKeyChance > 0.0 && rng.nextDouble() < acq.highRiskChestKeyChance) {
                event.loot.add(registry.createKeyItem(jarls, 1))
            }
            val jarlRune = registry.getMaterial(VaultRecipeManager.MAT_JARL_RUNE)
            if (jarlRune != null && acq.highRiskChestJarlRuneChance > 0.0 && rng.nextDouble() < acq.highRiskChestJarlRuneChance) {
                event.loot.add(registry.createMaterialItem(jarlRune, 1))
            }
            val shard = registry.getMaterial(VaultRecipeManager.MAT_RUNIC_SHARD)
            if (shard != null && acq.highRiskChestShardChance > 0.0 && rng.nextDouble() < acq.highRiskChestShardChance) {
                event.loot.add(registry.createMaterialItem(shard, rng.nextInt(1, 4)))
            }
            if (acq.highRiskChestTier3ShardChance > 0.0 && rng.nextDouble() < acq.highRiskChestTier3ShardChance) {
                itemGrantRegistry.resolve("race_shard_tier3", rng.nextInt(1, 3))?.let { event.loot.add(it) }
            }
            val odinRune = registry.getMaterial(VaultRecipeManager.MAT_ODIN_RUNE)
            if (odinRune != null && acq.highRiskChestOdinRuneChance > 0.0 && rng.nextDouble() < acq.highRiskChestOdinRuneChance) {
                event.loot.add(registry.createMaterialItem(odinRune, 1))
            }
            val runicTemplate = registry.getMaterial(VaultRecipeManager.MAT_RUNIC_TEMPLATE)
            if (runicTemplate != null && acq.highRiskChestRunicTemplateChance > 0.0 && rng.nextDouble() < acq.highRiskChestRunicTemplateChance) {
                event.loot.add(registry.createMaterialItem(runicTemplate, 1))
            }
            val asgardianTemplate = registry.getMaterial(VaultRecipeManager.MAT_ASGARDIAN_TEMPLATE)
            if (asgardianTemplate != null && acq.highRiskChestAsgardianTemplateChance > 0.0 && rng.nextDouble() < acq.highRiskChestAsgardianTemplateChance) {
                event.loot.add(registry.createMaterialItem(asgardianTemplate, 1))
            }
            return
        }

        if ("trial_chambers" in tableKey && "reward" in tableKey) {
            val shard = registry.getMaterial(VaultRecipeManager.MAT_RUNIC_SHARD)
            if (shard != null && acq.earlyChestShardChance > 0.0 && rng.nextDouble() < acq.earlyChestShardChance) {
                event.loot.add(registry.createMaterialItem(shard, rng.nextInt(1, 3)))
            }
            if (acq.earlyChestTier2ShardChance > 0.0 && rng.nextDouble() < acq.earlyChestTier2ShardChance) {
                itemGrantRegistry.resolve("race_shard_tier2", rng.nextInt(1, 3))?.let { event.loot.add(it) }
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    fun onEntityDeath(event: EntityDeathEvent) {
        if (event.entity.killer == null) return
        val acq = registry.settings.acquisition
        val rng = ThreadLocalRandom.current()

        when (event.entityType) {
            EntityType.ENDER_DRAGON,
            EntityType.WITHER -> {
                val odins = registry.get(VaultRecipeManager.VAULT_ODINS)
                if (odins != null && odins.enabled && acq.endgameBossMythicKeyChance > 0.0 && rng.nextDouble() < acq.endgameBossMythicKeyChance) {
                    event.drops.add(registry.createKeyItem(odins, 1))
                }
                val odinRune = registry.getMaterial(VaultRecipeManager.MAT_ODIN_RUNE)
                if (odinRune != null && acq.endgameBossOdinRuneChance > 0.0 && rng.nextDouble() < acq.endgameBossOdinRuneChance) {
                    event.drops.add(registry.createMaterialItem(odinRune, 1))
                }
                val asgardianTemplate = registry.getMaterial(VaultRecipeManager.MAT_ASGARDIAN_TEMPLATE)
                if (asgardianTemplate != null && acq.endgameBossAsgardianTemplateChance > 0.0 && rng.nextDouble() < acq.endgameBossAsgardianTemplateChance) {
                    event.drops.add(registry.createMaterialItem(asgardianTemplate, 1))
                }
                if (acq.endgameBossMasterShardChance > 0.0 && rng.nextDouble() < acq.endgameBossMasterShardChance) {
                    itemGrantRegistry.resolve("race_shard_master", 1)?.let { event.drops.add(it) }
                }
            }
            EntityType.WARDEN,
            EntityType.ELDER_GUARDIAN -> {
                val jarlRune = registry.getMaterial(VaultRecipeManager.MAT_JARL_RUNE)
                if (jarlRune != null && acq.minibossJarlRuneChance > 0.0 && rng.nextDouble() < acq.minibossJarlRuneChance) {
                    event.drops.add(registry.createMaterialItem(jarlRune, 1))
                }
                val runicTemplate = registry.getMaterial(VaultRecipeManager.MAT_RUNIC_TEMPLATE)
                if (runicTemplate != null && acq.minibossRunicTemplateChance > 0.0 && rng.nextDouble() < acq.minibossRunicTemplateChance) {
                    event.drops.add(registry.createMaterialItem(runicTemplate, 1))
                }
                if (acq.highRiskChestTier3ShardChance > 0.0 && rng.nextDouble() < acq.highRiskChestTier3ShardChance) {
                    itemGrantRegistry.resolve("race_shard_tier3", rng.nextInt(1, 3))?.let { event.drops.add(it) }
                }
            }
            else -> Unit
        }
    }

    companion object {
        private val EARLY_CHEST_TABLES = setOf(
            "chests/simple_dungeon",
            "chests/abandoned_mineshaft",
            "chests/shipwreck_treasure",
            "chests/pillager_outpost",
            "chests/ruined_portal",
        )
        private val HIGH_RISK_CHEST_TABLES = setOf(
            "chests/bastion_treasure",
            "chests/ancient_city",
            "chests/end_city_treasure",
        )
    }
}
