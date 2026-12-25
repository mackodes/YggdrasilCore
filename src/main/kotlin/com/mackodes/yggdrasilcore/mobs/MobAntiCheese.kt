package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.entity.SmallFireball
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector
import kotlin.math.cos
import kotlin.math.sin

class MobAntiCheese(
    private val keys: PluginKeys,
    private val messages: MessageService,
) {
    fun handlePlayerDamage(
        elite: ActiveNorseMob,
        attacker: Player,
        distanceBlocks: Double,
        settings: MobSettings,
    ): Double {
        val ac = settings.antiCheese
        val now = System.currentTimeMillis()
        elite.lastCombatMillis = now
        (elite.entity as? Mob)?.target = attacker

        val mult = rangedDamageMultiplier(distanceBlocks, ac)
        if (mult < 1.0) {
            if (now >= elite.nextWardCueMillis) {
                elite.nextWardCueMillis = now + WARD_CUE_COOLDOWN_MS
                attacker.sendActionBar(messages.component("mobs.ranged-ward-cue"))
                attacker.playSound(attacker.location, Sound.ITEM_SHIELD_BLOCK, 0.6f, 1.2f)
            }
            if (now >= elite.nextAntiCheeseCounterMillis) {
                elite.nextAntiCheeseCounterMillis = now + ac.counterCooldownSeconds * 1000L
                executeSnipeCounter(elite, attacker, settings)
            }
        }
        return mult
    }

    fun tryAntiPillar(
        elite: ActiveNorseMob,
        target: Player,
        now: Long,
        settings: MobSettings,
    ): Boolean {
        val ac = settings.antiCheese
        if (!ac.enabled || now < elite.nextAntiCheeseCounterMillis) return false
        val mobLoc = elite.entity.location
        val targetLoc = target.location
        val dx = targetLoc.x - mobLoc.x
        val dz = targetLoc.z - mobLoc.z
        val horizDistSq = dx * dx + dz * dz
        if (!isPillaring(mobLoc.y, targetLoc.y, horizDistSq, ac)) return false

        elite.nextAntiCheeseCounterMillis = now + ac.counterCooldownSeconds * 1000L
        val pull = mobLoc.toVector().subtract(targetLoc.toVector()).setY(0.0)
        if (pull.lengthSquared() > 1e-4) {
            target.velocity = target.velocity.add(pull.normalize().multiply(0.95).setY(0.15))
        }
        target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 40, 0, false, true, true))
        target.world.spawnParticle(Particle.CRIT, targetLoc.clone().add(0.0, 1.0, 0.0), 10, 0.4, 0.4, 0.4, 0.08)
        target.world.playSound(targetLoc, Sound.ENTITY_DROWNED_SHOOT, 0.9f, 0.8f)
        return true
    }

    fun tickOutOfCombatRegen(
        elite: ActiveNorseMob,
        now: Long,
        settings: MobSettings,
        onHeal: (ActiveNorseMob) -> Unit,
    ) {
        val ac = settings.antiCheese
        if (!ac.enabled || ac.outOfCombatRegenPercentPerSec <= 0.0) return
        if (now - elite.lastCombatMillis < ac.outOfCombatRegenDelaySeconds * 1000L) return
        val entity = elite.entity
        val maxHp = entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: elite.definition.baseHealth
        if (entity.health < maxHp) {
            entity.health = (entity.health + maxHp * ac.outOfCombatRegenPercentPerSec).coerceAtMost(maxHp)
            onHeal(elite)
        }
    }

    private fun executeSnipeCounter(elite: ActiveNorseMob, attacker: Player, settings: MobSettings) {
        val entity = elite.entity
        val targetLoc = attacker.location
        val world = targetLoc.world ?: return
        val backDir = targetLoc.direction.setY(0.0).let {
            if (it.lengthSquared() > 1e-4) it.normalize().multiply(-1.0) else Vector(1.0, 0.0, 0.0)
        }
        val blinkSpot = findSafeSpotNear(targetLoc, backDir)
        if (blinkSpot != null) {
            entity.world.spawnParticle(Particle.SMOKE, entity.location.clone().add(0.0, 1.0, 0.0), 8, 0.3, 0.5, 0.3, 0.02)
            entity.teleport(blinkSpot)
            world.spawnParticle(Particle.PORTAL, blinkSpot.clone().add(0.0, 1.0, 0.0), 12, 0.4, 0.5, 0.4, 0.05)
            world.playSound(blinkSpot, Sound.ENTITY_ENDERMAN_TELEPORT, 0.9f, 0.85f)
            return
        }

        val eye = entity.eyeLocation
        val dir = attacker.eyeLocation.toVector().subtract(eye.toVector())
        if (dir.lengthSquared() < 1e-4) return
        val dmg = MobScalingFormula.effectiveSkillDamage(
            baseDamage = elite.definition.baseDamage,
            skillMultiplier = 0.85,
            level = elite.level,
            enraged = elite.enraged,
            settings = settings,
        )
        world.playSound(eye, Sound.ENTITY_BLAZE_SHOOT, 0.9f, 1.0f)
        entity.launchProjectile(SmallFireball::class.java, dir.normalize().multiply(1.25)) { fb ->
            fb.yield = 0f
            fb.setIsIncendiary(false)
            fb.persistentDataContainer.set(keys.norseMobProjectileSkill, PersistentDataType.STRING, "RUNIC_COUNTER")
            fb.persistentDataContainer.set(keys.norseMobProjectileDamage, PersistentDataType.DOUBLE, dmg)
        }
    }

    private fun findSafeSpotNear(anchor: Location, preferredDir: Vector): Location? {
        val world = anchor.world ?: return null
        val angles = doubleArrayOf(0.0, 45.0, -45.0, 90.0, -90.0)
        for (deg in angles) {
            val rad = Math.toRadians(deg)
            val c = cos(rad)
            val s = sin(rad)
            val dx = preferredDir.x * c - preferredDir.z * s
            val dz = preferredDir.x * s + preferredDir.z * c
            val candidate = anchor.clone().add(dx * 2.5, 0.0, dz * 2.5)
            for (dy in 2 downTo -2) {
                val base = candidate.clone().add(0.0, dy.toDouble(), 0.0)
                val ground = base.clone().add(0.0, -1.0, 0.0).block
                val feet = base.block
                val head = base.clone().add(0.0, 1.0, 0.0).block
                if (!ground.isPassable && !ground.isLiquid &&
                    feet.isPassable && !feet.isLiquid &&
                    head.isPassable && !head.isLiquid
                ) {
                    return Location(world, base.blockX + 0.5, base.blockY.toDouble(), base.blockZ + 0.5, anchor.yaw, anchor.pitch)
                }
            }
        }
        return null
    }

    companion object {
        private const val WARD_CUE_COOLDOWN_MS = 3000L

        fun rangedDamageMultiplier(distanceBlocks: Double, settings: AntiCheeseSettings): Double {
            if (!settings.enabled || distanceBlocks <= settings.rangedWardStartBlocks) return 1.0
            val span = (settings.rangedWardMaxBlocks - settings.rangedWardStartBlocks).coerceAtLeast(1.0)
            val progress = ((distanceBlocks - settings.rangedWardStartBlocks) / span).coerceIn(0.0, 1.0)
            val reduction = settings.rangedWardMinReduction +
                (settings.rangedWardMaxReduction - settings.rangedWardMinReduction) * progress
            return (1.0 - reduction).coerceIn(0.10, 1.0)
        }

        fun isPillaring(
            mobY: Double,
            targetY: Double,
            horizontalDistSq: Double,
            settings: AntiCheeseSettings,
        ): Boolean {
            if (!settings.enabled) return false
            val maxHorizSq = settings.pillarHorizontalRangeBlocks * settings.pillarHorizontalRangeBlocks
            return (targetY - mobY) >= settings.pillarHeightDiffBlocks && horizontalDistSq <= maxHorizSq
        }
    }
}
