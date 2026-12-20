package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.CreatureSpawnEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.persistence.PersistentDataType
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.roundToInt

class MobListener(
    private val registry: MobRegistry,
    private val manager: MobManager,
    private val keys: PluginKeys,
) : Listener {
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onCreatureSpawn(event: CreatureSpawnEvent) {
        val reason = event.spawnReason
        if (reason in IGNORED_REASONS) return
        val settings = registry.settings
        if (!settings.scaleSpawnerMobs && reason in SPAWNER_REASONS) return

        val entity = event.entity
        if (entity.type !in settings.eligibleHostiles) return

        val pdc = entity.persistentDataContainer
        if (pdc.has(keys.bossId, PersistentDataType.STRING) ||
            pdc.has(keys.norseMobId, PersistentDataType.STRING) ||
            pdc.has(keys.mobLevel, PersistentDataType.INTEGER)
        ) {
            return
        }

        val rng = ThreadLocalRandom.current()
        val rolledLevel = MobScalingFormula.rollLevel(settings, rng)

        if (settings.norseMobsEnabled &&
            reason !in SPAWNER_REASONS &&
            manager.activeEliteCount() < settings.maxActiveNorseMobs &&
            rng.nextDouble() < settings.norseSpawnChance
        ) {
            val loc = event.location
            val world = loc.world
            if (world != null &&
                manager.countElitesInChunk(world.uid, loc.blockX shr 4, loc.blockZ shr 4) < settings.maxNorsePerChunk
            ) {
                val biomeKey = loc.block.biome.key().value()
                val candidates = registry.enabledMobs().filter {
                    it.matchesSpawnContext(world.environment, biomeKey, loc.y, settings.maxLevel)
                }
                if (candidates.isNotEmpty()) {
                    val chosen = candidates[rng.nextInt(candidates.size)]
                    event.isCancelled = true
                    manager.spawnNorseElite(chosen, loc, rolledLevel)
                    return
                }
            }
        }

        if (!settings.scalingEnabled) return
        if (settings.levelChance < 1.0 && rng.nextDouble() > settings.levelChance) return
        manager.applyHostileScaling(entity, rolledLevel)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onEliteAttackPlayer(event: EntityDamageByEntityEvent) {
        val victim = event.entity as? Player ?: return
        val attacker = resolveLivingAttacker(event.damager) ?: return
        val elite = manager.getActiveElite(attacker.uniqueId) ?: return
        manager.handleEliteOnHit(elite, victim)
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onMobDeath(event: EntityDeathEvent) {
        val entity = event.entity
        val pdc = entity.persistentDataContainer
        val level = pdc.get(keys.mobLevel, PersistentDataType.INTEGER)
        if (level != null && level > 1 && event.droppedExp > 0) {
            val xpMult = MobScalingFormula.xpMultiplier(level, registry.settings)
            event.droppedExp = (event.droppedExp * xpMult).roundToInt().coerceAtLeast(1)
        }
        if (pdc.has(keys.norseMobId, PersistentDataType.STRING)) {
            manager.handleEliteDeath(entity)
        }
    }

    private fun resolveLivingAttacker(damager: Entity): LivingEntity? = when (damager) {
        is LivingEntity -> damager
        is Projectile -> damager.shooter as? LivingEntity
        else -> null
    }

    companion object {
        private val IGNORED_REASONS = setOf(
            CreatureSpawnEvent.SpawnReason.CUSTOM,
            CreatureSpawnEvent.SpawnReason.COMMAND,
            CreatureSpawnEvent.SpawnReason.SPAWNER_EGG,
            CreatureSpawnEvent.SpawnReason.BREEDING,
            CreatureSpawnEvent.SpawnReason.BUILD_IRONGOLEM,
            CreatureSpawnEvent.SpawnReason.BUILD_SNOWMAN,
            CreatureSpawnEvent.SpawnReason.BUILD_WITHER,
            CreatureSpawnEvent.SpawnReason.CURED,
        )

        private val SPAWNER_REASONS = setOf(
            CreatureSpawnEvent.SpawnReason.SPAWNER,
            CreatureSpawnEvent.SpawnReason.TRIAL_SPAWNER,
        )
    }
}
