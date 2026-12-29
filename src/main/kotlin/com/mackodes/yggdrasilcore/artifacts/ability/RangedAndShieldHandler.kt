package com.mackodes.yggdrasilcore.artifacts.ability

import com.mackodes.yggdrasilcore.artifacts.ArtifactCooldownManager
import com.mackodes.yggdrasilcore.artifacts.ArtifactDefinition
import com.mackodes.yggdrasilcore.artifacts.ArtifactRegistry
import com.mackodes.yggdrasilcore.artifacts.ArtifactType
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.Color
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Arrow
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Vector
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RangedAndShieldHandler(
    private val registry: ArtifactRegistry,
    private val cooldowns: ArtifactCooldownManager,
    private val keys: PluginKeys,
    private val messages: MessageService,
    private val isHostileTarget: (Player, LivingEntity) -> Boolean = { _, _ -> true },
) {
    private val shieldRaiseMs = ConcurrentHashMap<UUID, Long>()

    fun recordShieldRaise(player: Player, nowMs: Long = System.currentTimeMillis()) {
        if (hasSvalinn(player)) {
            shieldRaiseMs[player.uniqueId] = nowMs
        }
    }

    fun clearPlayer(playerId: UUID) {
        shieldRaiseMs.remove(playerId)
    }

    fun clearAll() {
        shieldRaiseMs.clear()
    }

    fun isSvalinnBlockingFire(player: Player, cause: EntityDamageEvent.DamageCause): Boolean {
        if (cause != EntityDamageEvent.DamageCause.FIRE &&
            cause != EntityDamageEvent.DamageCause.FIRE_TICK &&
            cause != EntityDamageEvent.DamageCause.LAVA
        ) {
            return false
        }
        return player.isBlocking && hasSvalinn(player)
    }

    fun trySvalinnParry(defender: Player, attacker: LivingEntity?, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!defender.isBlocking) return false
        val svalinn = resolveSvalinn(defender) ?: return false
        val raisedAt = shieldRaiseMs[defender.uniqueId] ?: return false
        if (!isWithinParryWindow(raisedAt, nowMs, svalinn.stats.parryWindowMs)) return false

        val key = "artifact:${svalinn.id}"
        if (cooldowns.isOnCooldown(defender.uniqueId, key, nowMs)) return false

        cooldowns.applyWithVisual(defender, key, svalinn.cooldownSeconds, svalinn.material)
        shieldRaiseMs.remove(defender.uniqueId)

        val origin = defender.location
        val radius = svalinn.stats.waveRadius
        val solarDust = Particle.DustOptions(Color.fromRGB(255, 200, 50), 1.4f)
        defender.world.spawnParticle(Particle.DUST, origin.clone().add(0.0, 1.0, 0.0), 22, radius * 0.45, 0.4, radius * 0.45, 0.0, solarDust)
        defender.world.spawnParticle(Particle.FLAME, origin.clone().add(0.0, 1.0, 0.0), 14, radius * 0.4, 0.3, radius * 0.4, 0.05)
        defender.world.playSound(origin, Sound.BLOCK_BELL_USE, 0.9f, 1.3f)

        defender.getNearbyEntities(radius, 3.0, radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != defender.uniqueId && !it.isDead && isHostileTarget(defender, it) }
            .forEach { target ->
                val push = target.location.toVector().subtract(origin.toVector()).setY(0.0)
                val norm = if (push.lengthSquared() > 0.001) push.normalize().multiply(0.9) else defender.location.direction.multiply(0.8)
                target.velocity = target.velocity.add(norm.setY(0.35))
                if (svalinn.stats.waveIgniteTicks > 0) {
                    target.fireTicks = maxOf(target.fireTicks, svalinn.stats.waveIgniteTicks)
                }
            }

        if (attacker != null && attacker.isValid && !attacker.isDead) {
            attacker.fireTicks = maxOf(attacker.fireTicks, svalinn.stats.waveIgniteTicks)
        }
        messages.actionBar(defender, messages.raw("artifacts.svalinn-parry"))
        return true
    }

    fun handleRepeaterShot(shooter: Player, mainArrow: Arrow, def: ArtifactDefinition) {
        val pierce = def.stats.armorPierceFraction
        mainArrow.persistentDataContainer.set(keys.artifactBoltArmorPierce, PersistentDataType.DOUBLE, pierce)

        val key = "artifact:${def.id}"
        if (cooldowns.isOnCooldown(shooter.uniqueId, key)) {
            return
        }
        cooldowns.applyWithVisual(shooter, key, def.cooldownSeconds, def.material)

        val baseVelocity = mainArrow.velocity
        val speed = baseVelocity.length()
        if (speed <= 0.05) return

        val spreadRad = Math.toRadians(def.stats.spreadDegrees)
        listOf(-spreadRad, spreadRad).forEach { angle ->
            val rotated = rotateY(baseVelocity, angle)
            shooter.world.spawnArrow(mainArrow.location, rotated.clone().normalize(), speed.toFloat(), 0f).apply {
                this.shooter = shooter
                damage = mainArrow.damage * def.stats.sideBoltDamageMultiplier
                pickupStatus = AbstractArrow.PickupStatus.DISALLOWED
                persistentDataContainer.set(keys.artifactBoltArmorPierce, PersistentDataType.DOUBLE, pierce)
            }
        }
    }

    fun resolveBoltPierceDamage(arrow: AbstractArrow, rawDamage: Double): Double? {
        val pierce = arrow.persistentDataContainer.get(keys.artifactBoltArmorPierce, PersistentDataType.DOUBLE) ?: return null
        return computeArmorPierceDamage(rawDamage, pierce)
    }

    private fun hasSvalinn(player: Player): Boolean = resolveSvalinn(player) != null

    private fun resolveSvalinn(player: Player): ArtifactDefinition? {
        val off = registry.resolve(player.inventory.itemInOffHand)
        if (off?.type == ArtifactType.SVALINN) return off
        val main = registry.resolve(player.inventory.itemInMainHand)
        if (main?.type == ArtifactType.SVALINN) return main
        return null
    }

    private fun rotateY(vec: Vector, radians: Double): Vector {
        val cos = kotlin.math.cos(radians)
        val sin = kotlin.math.sin(radians)
        return Vector(
            vec.x * cos - vec.z * sin,
            vec.y,
            vec.x * sin + vec.z * cos,
        )
    }

    companion object {
        fun isWithinParryWindow(raisedAtMs: Long, hitAtMs: Long, windowMs: Long): Boolean {
            val delta = hitAtMs - raisedAtMs
            return delta in 0L..windowMs
        }

        fun computeArmorPierceDamage(baseDamage: Double, pierceFraction: Double): Double =
            (baseDamage * (1.0 + (pierceFraction * 0.5))).coerceAtLeast(0.0)
    }
}
