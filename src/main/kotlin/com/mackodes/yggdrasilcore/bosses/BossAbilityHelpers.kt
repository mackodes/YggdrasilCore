package com.mackodes.yggdrasilcore.bosses

import org.bukkit.Color
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class BossAbilityHelpers(
    private val plugin: Plugin,
) {
    fun dmg(boss: ActiveBoss, base: Double): Double =
        base * boss.definition.abilityDamageMultiplier * boss.damageMultiplier

    fun applyDebuff(
        boss: ActiveBoss,
        player: Player,
        type: PotionEffectType,
        baseTicks: Int,
        baseAmplifier: Int,
    ) {
        val ticks = (baseTicks * boss.definition.debuffDurationMultiplier).toInt().coerceAtLeast(10)
        val amp = baseAmplifier.coerceAtMost(boss.definition.debuffMaxAmplifier).coerceAtLeast(0)
        player.addPotionEffect(PotionEffect(type, ticks, amp, false, true, true))
    }

    fun applyFreeze(boss: ActiveBoss, player: Player, baseTicks: Int) {
        val scaled = (baseTicks * boss.definition.freezeTicksMultiplier).toInt().coerceAtLeast(0)
        player.freezeTicks = maxOf(player.freezeTicks, scaled)
    }

    fun chestOrigin(boss: ActiveBoss): Location =
        boss.entity.location.clone().add(0.0, boss.entity.height.coerceAtLeast(1.8) * 0.65, 0.0)

    fun schedule(boss: ActiveBoss, delayTicks: Long, action: () -> Unit) {
        val task = plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                if (!boss.isAlive()) return@Runnable
                action()
            },
            delayTicks,
        )
        boss.trackTask(task)
    }

    fun isValidTarget(player: Player): Boolean =
        player.isValid &&
            !player.isDead &&
            player.gameMode != GameMode.CREATIVE &&
            player.gameMode != GameMode.SPECTATOR

    fun disableShield(player: Player, ticks: Int) {
        if (player.isBlocking) {
            player.setCooldown(Material.SHIELD, ticks)
        }
    }

    fun playersInRange(center: Location, radius: Double): List<Player> {
        val world = center.world ?: return emptyList()
        val maxSq = radius * radius
        val result = ArrayList<Player>(8)
        for (player in world.players) {
            if (!isValidTarget(player)) continue
            if (player.location.distanceSquared(center) <= maxSq) {
                result.add(player)
            }
        }
        return result
    }

    fun playersInRing(center: Location, minRadius: Double, maxRadius: Double): List<Player> {
        val world = center.world ?: return emptyList()
        val minSq = minRadius * minRadius
        val maxSq = maxRadius * maxRadius
        val result = ArrayList<Player>(8)
        for (player in world.players) {
            if (!isValidTarget(player)) continue
            val distSq = player.location.distanceSquared(center)
            if (distSq in minSq..maxSq) {
                result.add(player)
            }
        }
        return result
    }

    fun playersNearRaySegment(
        start: Location,
        dir: Vector,
        length: Double,
        hitRadius: Double,
    ): List<Player> {
        val world = start.world ?: return emptyList()
        val dirLenSq = dir.lengthSquared()
        if (dirLenSq < 1e-6) return emptyList()
        val hitSq = hitRadius * hitRadius
        val sx = start.x
        val sy = start.y
        val sz = start.z
        val ux = dir.x
        val uy = dir.y
        val uz = dir.z
        val invLen = 1.0 / kotlin.math.sqrt(dirLenSq)
        val nx = ux * invLen
        val ny = uy * invLen
        val nz = uz * invLen

        val result = ArrayList<Player>(6)
        for (player in world.players) {
            if (!isValidTarget(player)) continue
            val loc = player.location
            val px = loc.x - sx
            val py = (loc.y + 1.0) - sy
            val pz = loc.z - sz
            val t = (px * nx + py * ny + pz * nz).coerceIn(0.0, length)
            val cx = px - nx * t
            val cy = py - ny * t
            val cz = pz - nz * t
            if (cx * cx + cy * cy + cz * cz <= hitSq) {
                result.add(player)
            }
        }
        return result
    }

    fun playersInCone(origin: Location, dir: Vector, length: Double, minDot: Double): List<Player> {
        val world = origin.world ?: return emptyList()
        val maxSq = length * length
        val result = ArrayList<Player>(8)
        for (player in world.players) {
            if (!isValidTarget(player)) continue
            val toX = player.location.x - origin.x
            val toZ = player.location.z - origin.z
            val distSq = toX * toX + toZ * toZ
            if (distSq > maxSq || distSq < 1e-4) continue
            val inv = 1.0 / kotlin.math.sqrt(distSq)
            val dot = (toX * inv) * dir.x + (toZ * inv) * dir.z
            if (dot >= minDot) {
                result.add(player)
            }
        }
        return result
    }

    fun pickSpreadTargets(
        center: Location,
        radius: Double,
        baseCount: Int,
        maxCount: Int,
        activeRaiders: Int,
        primary: Player? = null,
    ): List<Player> {
        val wanted = BossRaidScaler.scaledTargetCount(baseCount, activeRaiders, maxCount)
        val candidates = playersInRange(center, radius).sortedByDescending { it.location.distanceSquared(center) }
        val result = ArrayList<Player>(wanted)
        if (primary != null && isValidTarget(primary) && primary.world == center.world &&
            primary.location.distanceSquared(center) <= radius * radius
        ) {
            result.add(primary)
        }
        for (p in candidates) {
            if (result.size >= wanted) break
            if (p !== primary) result.add(p)
        }
        return result
    }

    fun safeBlinkLocation(anchor: Location, preferredDir: Vector): Location? {
        val world = anchor.world ?: return null
        val angles = doubleArrayOf(0.0, 45.0, -45.0, 90.0, -90.0)
        for (deg in angles) {
            val dir = rotateY(preferredDir, Math.toRadians(deg)).normalize()
            val candidate = anchor.clone().add(dir.multiply(2.8))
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

    fun rotateY(vec: Vector, radians: Double): Vector {
        val c = cos(radians)
        val s = sin(radians)
        return Vector(vec.x * c - vec.z * s, vec.y, vec.x * s + vec.z * c)
    }

    fun horizontalDir(from: Location, to: Location): Vector {
        val delta = to.toVector().subtract(from.toVector()).setY(0.0)
        return if (delta.lengthSquared() > 1e-4) delta.normalize() else from.direction.setY(0.0).let {
            if (it.lengthSquared() > 1e-4) it.normalize() else Vector(0.0, 0.0, 1.0)
        }
    }

    fun telegraphRing(center: Location, radius: Double, particle: Particle, points: Int = 18) {
        ringParticles(center.clone().add(0.0, 0.25, 0.0), radius, particle, points.coerceAtMost(20))
    }

    fun telegraphLine(from: Location, to: Location, particle: Particle, steps: Int = 12) {
        val world = from.world ?: return
        val capped = steps.coerceIn(4, 14)
        for (i in 0..capped) {
            val t = i.toDouble() / capped.toDouble()
            safeSpawnParticle(
                world = world,
                particle = particle,
                x = from.x + (to.x - from.x) * t,
                y = from.y + (to.y - from.y) * t,
                z = from.z + (to.z - from.z) * t,
                count = 1,
                offsetX = 0.05,
                offsetY = 0.05,
                offsetZ = 0.05,
                extra = 0.0,
            )
        }
    }

    fun ringParticles(
        center: Location,
        radius: Double,
        particle: Particle,
        points: Int = 20,
        data: Any? = null,
    ) {
        val world = center.world ?: return
        val capped = points.coerceIn(8, 24)
        for (i in 0 until capped) {
            val angle = (2.0 * PI * i) / capped
            val x = center.x + cos(angle) * radius
            val z = center.z + sin(angle) * radius
            safeSpawnParticle(world, particle, x, center.y, z, 1, 0.04, 0.04, 0.04, 0.0, data)
        }
    }

    companion object {
        fun safeSpawnParticle(
            world: World,
            particle: Particle,
            loc: Location,
            count: Int,
            offsetX: Double,
            offsetY: Double,
            offsetZ: Double,
            extra: Double,
            data: Any? = null,
        ) {
            safeSpawnParticle(world, particle, loc.x, loc.y, loc.z, count, offsetX, offsetY, offsetZ, extra, data)
        }

        fun safeSpawnParticle(
            world: World,
            particle: Particle,
            x: Double,
            y: Double,
            z: Double,
            count: Int,
            offsetX: Double,
            offsetY: Double,
            offsetZ: Double,
            extra: Double,
            data: Any? = null,
        ) {
            val resolvedData: Any? = data ?: when (particle.dataType) {
                Float::class.javaPrimitiveType, Float::class.javaObjectType -> 1.0f
                Color::class.java -> Color.WHITE
                else -> null
            }
            if (resolvedData != null) {
                world.spawnParticle(particle, x, y, z, count, offsetX, offsetY, offsetZ, extra, resolvedData)
            } else {
                world.spawnParticle(particle, x, y, z, count, offsetX, offsetY, offsetZ, extra)
            }
        }
    }
}
