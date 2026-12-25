package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.model.RigPose
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.Tameable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.world.EntitiesLoadEvent

class BossListener(
    private val manager: BossManager,
) : Listener {
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onHitboxAttacked(event: PrePlayerAttackEntityEvent) {
        if (event.attacked !is Interaction) return
        val boss = manager.resolveHitboxBoss(event.attacked) ?: return
        event.isCancelled = true
        if (!boss.isAlive()) return
        event.player.attack(boss.entity)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBossChangeBlock(event: EntityChangeBlockEvent) {
        if (manager.getByEntity(event.entity.uniqueId) != null) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBossEnvironmentalDamage(event: EntityDamageEvent) {
        val boss = manager.getByEntity(event.entity.uniqueId) ?: return
        if (event.cause in IGNORED_CAUSES) {
            event.isCancelled = true
            return
        }
        if (event is EntityDamageByEntityEvent) {
            val attacker = resolvePlayer(event.damager)
            if (attacker != null && attacker.isValid && attacker.world == boss.entity.world) {
                val dist = attacker.location.distance(boss.entity.location)
                event.damage *= manager.applyRangedWard(boss, attacker, dist)
            }
        }
        if (boss.incomingDamageScale < 1.0) {
            event.damage = event.damage * boss.incomingDamageScale
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBossProjectileDamage(event: EntityDamageByEntityEvent) {
        val projectile = event.damager as? Projectile ?: return
        val shooter = projectile.shooter as? LivingEntity ?: return
        val boss = manager.getByEntity(shooter.uniqueId) ?: return
        val minDamage = boss.definition.attackDamage * 0.60 * boss.damageMultiplier
        if (event.entity is Player && event.damage < minDamage) {
            event.damage = minDamage
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBossMeleeAttack(event: EntityDamageByEntityEvent) {
        val boss = manager.getByEntity(event.damager.uniqueId) ?: return
        if (boss.pose == RigPose.IDLE) {
            boss.setPose(RigPose.STRIKE, 10)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBossDamaged(event: EntityDamageByEntityEvent) {
        val boss = manager.getByEntity(event.entity.uniqueId) ?: return
        val attacker = resolvePlayer(event.damager) ?: return
        if (event.finalDamage > 0.0) {
            boss.tracker.record(attacker.uniqueId, attacker.name, event.finalDamage)
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onBossDeath(event: EntityDeathEvent) {
        val boss = manager.getByEntity(event.entity.uniqueId) ?: return
        event.drops.clear()
        event.droppedExp = 400
        manager.handleDefeat(boss, event.entity.killer)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onEntitiesLoad(event: EntitiesLoadEvent) {
        event.entities.forEach { entity ->
            if (entity is LivingEntity) {
                manager.reattachIfBoss(entity)
            }
        }
    }

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        manager.onPlayerJoin(event.player)
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        manager.removePlayerFromBars(event.player)
    }

    private fun resolvePlayer(damager: Entity): Player? = when (damager) {
        is Player -> damager
        is Projectile -> damager.shooter as? Player
        is Tameable -> damager.owner as? Player
        else -> null
    }

    companion object {
        private val IGNORED_CAUSES = setOf(
            EntityDamageEvent.DamageCause.SUFFOCATION,
            EntityDamageEvent.DamageCause.DROWNING,
            EntityDamageEvent.DamageCause.CRAMMING,
            EntityDamageEvent.DamageCause.FALL,
            EntityDamageEvent.DamageCause.FREEZE,
            EntityDamageEvent.DamageCause.LIGHTNING,
            EntityDamageEvent.DamageCause.FIRE,
            EntityDamageEvent.DamageCause.FIRE_TICK,
        )
    }
}
