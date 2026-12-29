package com.mackodes.yggdrasilcore.weapons

import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.EntityType
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.EnumSet
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class WeaponListener(
    private val registry: WeaponRegistry,
    private val keys: PluginKeys,
) : Listener {
    data class ComboState(val count: Int, val lastHitMs: Long)

    private val combos = ConcurrentHashMap<UUID, ComboState>()
    private val cooldowns = ConcurrentHashMap<String, Long>()

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        val target = event.entity as? LivingEntity ?: return
        val nowMs = System.currentTimeMillis()
        val damager = event.damager

        if (target is Player && target.isBlocking && damager is LivingEntity && damager.uniqueId != target.uniqueId) {
            val shield = resolveRunicShield(target)
            if (shield != null && shield.stats.blockRecoilDamage > 0.0 &&
                isReady(target.uniqueId, "weapon:${shield.id}:recoil", nowMs)
            ) {
                setCooldown(target.uniqueId, "weapon:${shield.id}:recoil", shield.stats.blockRecoilCooldownSeconds, nowMs)
                damager.damage(shield.stats.blockRecoilDamage, target)
                target.world.playSound(target.location, Sound.BLOCK_ANVIL_PLACE, 0.35f, 1.6f)
                damager.world.spawnParticle(Particle.CRIT, damager.location.add(0.0, 1.0, 0.0), 5, 0.25, 0.3, 0.25, 0.05)
            }
        }

        if (damager is AbstractArrow) {
            val taggedWeaponId = damager.persistentDataContainer.get(keys.weaponArrowId, PersistentDataType.STRING)
            if (taggedWeaponId != null) {
                val bowDef = registry.get(taggedWeaponId)
                val shooter = damager.shooter as? Player
                if (bowDef != null && bowDef.type == WeaponType.JOTUNN_LONGBOW && shooter != null &&
                    bowDef.stats.slowTicks > 0 && isReady(shooter.uniqueId, "weapon:${bowDef.id}:slow", nowMs)
                ) {
                    setCooldown(shooter.uniqueId, "weapon:${bowDef.id}:slow", bowDef.stats.slowCooldownSeconds, nowMs)
                    target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, bowDef.stats.slowTicks, 0, true, true, true))
                }
            }
            return
        }

        val attacker = damager as? Player ?: return
        val def = registry.resolve(attacker.inventory.itemInMainHand) ?: return

        when (def.type) {
            WeaponType.ULFBERHT_BLADE -> {
                if (def.stats.minibossUndeadBonus > 0.0 && isUlfberhtTarget(target)) {
                    event.damage *= (1.0 + def.stats.minibossUndeadBonus)
                }
            }
            WeaponType.SKEGGOX -> {
                val isCritical = attacker.fallDistance > 0.0f &&
                    !attacker.isInWater &&
                    !attacker.isClimbing &&
                    !attacker.hasPotionEffect(PotionEffectType.BLINDNESS)
                val hitBlockingPlayer = target is Player && target.isBlocking
                if ((isCritical || hitBlockingPlayer) && def.stats.weaknessTicks > 0 &&
                    isReady(attacker.uniqueId, "weapon:${def.id}:weakness", nowMs)
                ) {
                    setCooldown(attacker.uniqueId, "weapon:${def.id}:weakness", def.stats.weaknessCooldownSeconds, nowMs)
                    target.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, def.stats.weaknessTicks, 0, true, true, true))
                    target.world.spawnParticle(Particle.CRIT, target.location.add(0.0, 1.0, 0.0), 6, 0.25, 0.3, 0.25, 0.05)
                }
            }
            WeaponType.SEAX_NIDAVELLIR -> {
                val (nextState, triggered) = computeComboStep(
                    previous = combos[attacker.uniqueId],
                    nowMs = nowMs,
                    comboHits = def.stats.comboHits,
                    windowMs = def.stats.comboWindowMs,
                )
                combos[attacker.uniqueId] = nextState
                if (triggered && def.stats.comboBonusDamage > 0.0) {
                    event.damage += def.stats.comboBonusDamage
                    target.world.spawnParticle(Particle.CRIT, target.location.add(0.0, 1.0, 0.0), 6, 0.25, 0.3, 0.25, 0.05)
                    attacker.playSound(attacker.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.45f, 1.5f)
                }
            }
            else -> Unit
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onShootBow(event: EntityShootBowEvent) {
        val def = registry.resolve(event.bow) ?: return
        if (def.type != WeaponType.JOTUNN_LONGBOW) return
        val arrow = event.projectile as? AbstractArrow ?: return

        arrow.velocity = arrow.velocity.multiply(def.stats.velocityMultiplier)
        if (event.force >= def.stats.minDrawForce) {
            arrow.persistentDataContainer.set(keys.weaponArrowId, PersistentDataType.STRING, def.id)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        val prefix = "${event.player.uniqueId}:"
        combos.remove(event.player.uniqueId)
        cooldowns.keys.removeIf { it.startsWith(prefix) }
    }

    fun clearAll() {
        combos.clear()
        cooldowns.clear()
    }

    private fun resolveRunicShield(player: Player): WeaponDefinition? {
        val off = registry.resolve(player.inventory.itemInOffHand)
        if (off?.type == WeaponType.RUNIC_SHIELD) return off
        val main = registry.resolve(player.inventory.itemInMainHand)
        if (main?.type == WeaponType.RUNIC_SHIELD) return main
        return null
    }

    private fun isUlfberhtTarget(target: LivingEntity): Boolean {
        if (target.persistentDataContainer.has(keys.norseMobId, PersistentDataType.STRING)) {
            return true
        }
        return isEligibleUlfberhtTargetType(target.type)
    }

    private fun isReady(playerId: UUID, actionKey: String, nowMs: Long): Boolean {
        val expiresAt = cooldowns["$playerId:$actionKey"] ?: return true
        return nowMs >= expiresAt
    }

    private fun setCooldown(playerId: UUID, actionKey: String, seconds: Long, nowMs: Long) {
        if (seconds <= 0L) return
        cooldowns["$playerId:$actionKey"] = nowMs + (seconds * 1000L)
    }

    companion object {
        private val UNDEAD_OR_ILLAGER_TYPES = EnumSet.of(
            EntityType.ZOMBIE,
            EntityType.HUSK,
            EntityType.DROWNED,
            EntityType.ZOMBIE_VILLAGER,
            EntityType.ZOMBIFIED_PIGLIN,
            EntityType.SKELETON,
            EntityType.WITHER_SKELETON,
            EntityType.STRAY,
            EntityType.BOGGED,
            EntityType.PHANTOM,
            EntityType.WITHER,
            EntityType.PILLAGER,
            EntityType.VINDICATOR,
            EntityType.EVOKER,
            EntityType.ILLUSIONER,
            EntityType.RAVAGER,
            EntityType.VEX,
            EntityType.WITCH,
        )

        fun isEligibleUlfberhtTargetType(type: EntityType): Boolean = type in UNDEAD_OR_ILLAGER_TYPES

        fun computeComboStep(
            previous: ComboState?,
            nowMs: Long,
            comboHits: Int,
            windowMs: Long,
        ): Pair<ComboState, Boolean> {
            val withinWindow = previous != null && (nowMs - previous.lastHitMs) in 0L..windowMs
            val nextCount = if (withinWindow) previous.count + 1 else 1
            return if (nextCount >= comboHits) {
                ComboState(0, nowMs) to true
            } else {
                ComboState(nextCount, nowMs) to false
            }
        }
    }
}
