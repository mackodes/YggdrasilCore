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
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.EntityPotionEffectEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.roundToInt

class MobListener(
    private val registry: MobRegistry,
    private val manager: MobManager,
    private val keys: PluginKeys,
    private val playerTierLookup: (UUID) -> Int = { 4 },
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
        val loc = event.location
        val world = loc.world
        val progression = settings.progression
        val inSafeZone = world != null && MobProgressionGate.isInOverworldSpawnSafeZone(
            environment = world.environment,
            x = loc.x,
            z = loc.z,
            spawnX = world.spawnLocation.x,
            spawnZ = world.spawnLocation.z,
            settings = progression,
        )

        if (world != null &&
            !inSafeZone &&
            settings.norseMobsEnabled &&
            reason !in SPAWNER_REASONS &&
            manager.activeEliteCount() < settings.maxActiveNorseMobs &&
            rng.nextDouble() < settings.norseSpawnChance &&
            manager.countElitesInChunk(world.uid, loc.blockX shr 4, loc.blockZ shr 4) < settings.maxNorsePerChunk
        ) {
            val highestTier = if (progression.tierAwareSpawning &&
                (world.environment == org.bukkit.World.Environment.NORMAL || progression.applyInNetherAndEnd)
            ) {
                MobProgressionGate.highestNearbyPlayerTier(loc, progression, playerTierLookup)
            } else {
                null
            }
            val limits = MobProgressionGate.resolveMinibossLimits(
                environment = world.environment,
                highestNearbyTier = highestTier,
                serverMaxLevel = settings.maxLevel,
                settings = progression,
            )
            val biomeKey = loc.block.biome.key().value()
            val candidates = registry.enabledMobs().filter {
                it.matchesSpawnContext(world.environment, biomeKey, loc.y, limits.maxUnlockLevel)
            }
            if (candidates.isNotEmpty()) {
                val chosen = candidates[rng.nextInt(candidates.size)]
                val (eMin, eMax) = MobProgressionGate.resolveCappedRange(
                    settings.minLevel,
                    settings.maxLevel,
                    limits.maxMobLevel,
                )
                val eliteLevel = MobScalingFormula.rollLevelInRange(eMin, eMax, rng)
                event.isCancelled = true
                manager.spawnNorseElite(chosen, loc, eliteLevel)
                return
            }
        }

        if (!settings.scalingEnabled) return
        if (settings.levelChance < 1.0 && rng.nextDouble() > settings.levelChance) return
        val finalLevel = if (inSafeZone && progression.spawnSafeMaxHostileLevel > 0) {
            val (hMin, hMax) = MobProgressionGate.resolveCappedRange(
                settings.minLevel,
                settings.maxLevel,
                progression.spawnSafeMaxHostileLevel,
            )
            MobScalingFormula.rollLevelInRange(hMin, hMax, rng)
        } else {
            MobScalingFormula.rollLevel(settings, rng)
        }
        manager.applyHostileScaling(entity, finalLevel)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onEliteDamaged(event: EntityDamageEvent) {
        val entity = event.entity as? LivingEntity ?: return
        if (entity is Player) return
        val elite = manager.getOrTrackElite(entity) ?: return
        val def = elite.definition
        val cause = event.cause

        if (def.fireImmune && cause.name in FIRE_CAUSE_NAMES) {
            event.isCancelled = true
            entity.fireTicks = 0
            return
        }
        if (def.fallImmune && cause == EntityDamageEvent.DamageCause.FALL) {
            event.isCancelled = true
            return
        }
        if (def.lightningImmune && cause == EntityDamageEvent.DamageCause.LIGHTNING) {
            event.isCancelled = true
            return
        }
        if (def.poisonWitherImmune && cause in POISON_WITHER_CAUSES) {
            event.isCancelled = true
            return
        }

        if (def.projectileResistance > 0.0 && cause == EntityDamageEvent.DamageCause.PROJECTILE) {
            event.damage *= (1.0 - def.projectileResistance)
        }
        if (def.magicResistance > 0.0 && cause.name in MAGIC_CAUSE_NAMES) {
            event.damage *= (1.0 - def.magicResistance)
        }

        if (event is EntityDamageByEntityEvent) {
            val attackingPlayer = resolveLivingAttacker(event.damager) as? Player
            if (attackingPlayer != null && attackingPlayer.isValid && attackingPlayer.world == entity.world) {
                val dist = attackingPlayer.location.distance(entity.location)
                event.damage *= manager.handleEliteDamagedByPlayer(elite, attackingPlayer, dist)
            }
            if (cause == EntityDamageEvent.DamageCause.ENTITY_ATTACK || cause == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) {
                val thorns = def.thornsDamage + (if (elite.enraged) def.enragedThornsDamage else 0.0)
                if (thorns > 0.0) {
                    val attacker = event.damager as? Player
                    if (attacker != null && attacker.isValid && !attacker.isDead) {
                        attacker.damage(thorns)
                    }
                }
            }
        }

        manager.schedulePostDamageUpdate(elite)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onElitePotionEffect(event: EntityPotionEffectEvent) {
        val entity = event.entity
        if (entity is Player) return
        val elite = manager.getOrTrackElite(entity) ?: return
        if (!elite.definition.poisonWitherImmune) return
        val type = event.newEffect?.type ?: return
        if (type == PotionEffectType.POISON || type == PotionEffectType.WITHER) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEliteAttackPlayer(event: EntityDamageByEntityEvent) {
        val victim = event.entity as? Player ?: return
        val damager = event.damager
        if (damager is Projectile) {
            val skillTag = damager.persistentDataContainer.get(keys.norseMobProjectileSkill, PersistentDataType.STRING)
            if (skillTag != null) {
                val scaledDmg = damager.persistentDataContainer.get(keys.norseMobProjectileDamage, PersistentDataType.DOUBLE)
                if (scaledDmg != null && scaledDmg > 0.0) {
                    event.damage = scaledDmg
                }
                when (skillTag) {
                    "CHILLING_VOLLEY" -> {
                        victim.freezeTicks = maxOf(victim.freezeTicks, 140)
                        victim.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 60, 1, false, true, true))
                    }
                    "MAGMA_BARRAGE" -> {
                        victim.fireTicks = maxOf(victim.fireTicks, 80)
                    }
                    "RUNIC_COUNTER" -> {
                        victim.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 30, 0, false, true, true))
                    }
                }
                return
            }
        }

        val attacker = resolveLivingAttacker(damager) ?: return
        if (attacker is Player) return
        val elite = manager.getOrTrackElite(attacker) ?: return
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

        private val FIRE_CAUSE_NAMES = setOf(
            "FIRE",
            "FIRE_TICK",
            "LAVA",
            "HOT_FLOOR",
            "CAMPFIRE",
        )

        private val POISON_WITHER_CAUSES = setOf(
            EntityDamageEvent.DamageCause.POISON,
            EntityDamageEvent.DamageCause.WITHER,
        )

        private val MAGIC_CAUSE_NAMES = setOf(
            "MAGIC",
            "DRAGON_BREATH",
        )
    }
}
