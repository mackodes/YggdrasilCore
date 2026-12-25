package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.model.RigPose
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector

class ThrymAbilities(
    private val h: BossAbilityHelpers,
) {
    fun glacialStomp(boss: ActiveBoss, phaseTwo: Boolean) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.WINDUP, 24)
        h.telegraphRing(origin, 7.2, Particle.SNOWFLAKE, 20)
        origin.world?.playSound(origin, Sound.BLOCK_GLASS_BREAK, 1.4f, 0.55f)

        h.schedule(boss, 22L) {
            val center = boss.entity.location
            val world = center.world ?: return@schedule
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(center, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.5f, 0.6f)
            world.spawnParticle(Particle.BLOCK, center.clone().add(0.0, 0.5, 0.0), 26, 2.5, 0.4, 2.5, 0.12, Material.BLUE_ICE.createBlockData())
            h.ringParticles(center.clone().add(0.0, 0.4, 0.0), 7.2, Particle.SNOWFLAKE, 22)

            val amount = h.dmg(boss, if (phaseTwo) 13.5 else 11.0)
            h.playersInRange(center, 7.4).forEach { player ->
                player.damage(amount, boss.entity)
                player.freezeTicks = maxOf(player.freezeTicks, 180)
                player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 80, 1, false, true, true))
            }
        }
    }

    fun iceLance(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val start = h.chestOrigin(boss)
        val baseDir = h.horizontalDir(start, target.location)
        val angles = if (phaseTwo) doubleArrayOf(-26.0, -13.0, 0.0, 13.0, 26.0) else doubleArrayOf(-16.0, 0.0, 16.0)

        boss.setPose(RigPose.WINDUP, 20)
        start.world?.playSound(start, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.4f, 1.2f)
        val dirs = angles.map { deg ->
            val dir = h.rotateY(baseDir, Math.toRadians(deg))
            h.telegraphLine(start, start.clone().add(dir.clone().multiply(28.0)), Particle.SNOWFLAKE, 12)
            dir
        }

        h.schedule(boss, 18L) {
            val world = start.world ?: return@schedule
            boss.setPose(RigPose.STRIKE, 12)
            world.playSound(start, Sound.ITEM_TRIDENT_THUNDER, 1.1f, 1.4f)
            val hit = HashSet<java.util.UUID>()
            val amount = h.dmg(boss, if (phaseTwo) 13.5 else 11.0)
            dirs.forEach { dir ->
                val endPoint = start.clone().add(dir.clone().multiply(28.0))
                h.telegraphLine(start, endPoint, Particle.SNOWFLAKE, 12)
                h.ringParticles(endPoint, 3.2, Particle.SNOWFLAKE, 12)
                h.playersNearRaySegment(start, dir, 28.0, 1.9).forEach { player ->
                    if (hit.add(player.uniqueId)) {
                        player.damage(amount, boss.entity)
                        player.freezeTicks = maxOf(player.freezeTicks, 160)
                    }
                }
            }
        }
    }

    fun hailstormBarrage(boss: ActiveBoss, phaseTwo: Boolean) {
        val spots = h.pickSpreadTargets(
            center = boss.entity.location,
            radius = 38.0,
            baseCount = if (phaseTwo) 5 else 3,
            maxCount = 10,
            activeRaiders = boss.peakRaiderCount,
        ).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.ROAR, 34)
        boss.entity.world.playSound(boss.entity.location, Sound.WEATHER_RAIN_ABOVE, 1.5f, 0.7f)
        spots.forEach { spot -> h.telegraphRing(spot, 3.8, Particle.SNOWFLAKE, 14) }

        val amount = h.dmg(boss, if (phaseTwo) 9.5 else 8.0)
        for (wave in 0..2) {
            h.schedule(boss, 18L + wave * 8L) {
                boss.setPose(RigPose.STRIKE, 10)
                spots.forEach { spot ->
                    val world = spot.world ?: return@forEach
                    world.playSound(spot, Sound.BLOCK_GLASS_BREAK, 0.9f, 1.1f)
                    world.spawnParticle(Particle.SNOWFLAKE, spot.clone().add(0.0, 1.8, 0.0), 12, 1.6, 0.9, 1.6, 0.04)
                    h.playersInRange(spot, 3.9).forEach { player ->
                        player.damage(amount, boss.entity)
                        player.freezeTicks = maxOf(player.freezeTicks, 180)
                        player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 70, 1, false, true, true))
                    }
                }
            }
        }
    }

    fun permafrostNova(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.ROAR, 38)
        origin.world?.playSound(origin, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.5f, 0.5f)
        val radii = doubleArrayOf(5.5, 11.0, 16.5, 22.0)
        radii.forEach { r -> h.telegraphRing(origin, r, Particle.SNOWFLAKE, 18) }

        val amount = h.dmg(boss, 12.0)
        radii.forEachIndexed { idx, radius ->
            h.schedule(boss, 18L + idx * 7L) {
                val center = boss.entity.location
                center.world?.playSound(center, Sound.BLOCK_GLASS_BREAK, 1.2f, 0.65f + idx * 0.1f)
                h.ringParticles(center.clone().add(0.0, 0.6, 0.0), radius, Particle.SNOWFLAKE, 22)
                h.playersInRing(center, (radius - 2.6).coerceAtLeast(0.0), radius + 2.0).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.freezeTicks = maxOf(player.freezeTicks, 160)
                }
            }
        }
    }

    fun blizzardVortex(boss: ActiveBoss) {
        boss.setPose(RigPose.ROAR, 34)
        boss.entity.world.playSound(boss.entity.location, Sound.ITEM_ELYTRA_FLYING, 1.4f, 0.6f)
        val amount = h.dmg(boss, 11.5)
        for (pulse in 0..2) {
            h.schedule(boss, 8L + pulse * 10L) {
                val center = boss.entity.location
                val world = center.world ?: return@schedule
                h.ringParticles(center.clone().add(0.0, 1.2, 0.0), 13.0 - pulse * 3.0, Particle.SNOWFLAKE, 20)
                if (pulse < 2) {
                    world.playSound(center, Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.7f)
                    h.playersInRange(center, 14.0).forEach { player ->
                        val pull = center.toVector().subtract(player.location.toVector()).setY(0.0)
                        if (pull.lengthSquared() > 1e-4) {
                            player.velocity = player.velocity.add(pull.normalize().multiply(0.65).setY(0.16))
                        }
                    }
                } else {
                    boss.setPose(RigPose.STRIKE, 14)
                    world.playSound(center, Sound.BLOCK_GLASS_BREAK, 1.5f, 0.5f)
                    h.playersInRange(center, 7.8).forEach { player ->
                        player.damage(amount, boss.entity)
                        player.freezeTicks = maxOf(player.freezeTicks, 180)
                        player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 70, 1, false, true, true))
                    }
                }
            }
        }
    }

    fun frostPillars(boss: ActiveBoss) {
        val spots = h.pickSpreadTargets(
            center = boss.entity.location,
            radius = 36.0,
            baseCount = 5,
            maxCount = 10,
            activeRaiders = boss.peakRaiderCount,
        ).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 26)
        boss.entity.world.playSound(boss.entity.location, Sound.BLOCK_GLASS_PLACE, 1.4f, 0.7f)
        spots.forEach { spot -> h.telegraphRing(spot, 3.5, Particle.SNOWFLAKE, 14) }

        val amount = h.dmg(boss, 12.0)
        val packedIce = Material.PACKED_ICE.createBlockData()
        h.schedule(boss, 24L) {
            boss.setPose(RigPose.STRIKE, 12)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.playSound(spot, Sound.BLOCK_GLASS_BREAK, 1.1f, 0.8f)
                world.spawnParticle(Particle.BLOCK, spot.clone().add(0.0, 2.0, 0.0), 16, 0.45, 1.4, 0.45, 0.05, packedIce)
                h.playersInRange(spot, 3.6).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.velocity = player.velocity.add(Vector(0.0, 0.75, 0.0))
                    player.freezeTicks = maxOf(player.freezeTicks, 160)
                }
            }
        }
    }

    fun rimeStepBlink(boss: ActiveBoss, target: Player) {
        val backDir = target.location.direction.setY(0.0).let {
            if (it.lengthSquared() > 1e-4) it.normalize().multiply(-1.0) else Vector(1.0, 0.0, 0.0)
        }
        val dest = h.safeBlinkLocation(target.location, backDir) ?: return
        boss.setPose(RigPose.CHANNEL, 16)
        boss.entity.world.spawnParticle(Particle.SNOWFLAKE, boss.entity.location.clone().add(0.0, 1.5, 0.0), 18, 0.9, 1.2, 0.9, 0.06)
        dest.world?.playSound(dest, Sound.BLOCK_GLASS_PLACE, 1.2f, 1.3f)

        h.schedule(boss, 12L) {
            val world = dest.world ?: return@schedule
            boss.entity.teleport(dest)
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(dest, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.3f, 0.7f)
            h.ringParticles(dest.clone().add(0.0, 0.5, 0.0), 5.5, Particle.SNOWFLAKE, 20)
            val amount = h.dmg(boss, 12.5)
            h.playersInRange(dest, 5.8).forEach { player ->
                player.damage(amount, boss.entity)
                player.freezeTicks = maxOf(player.freezeTicks, 160)
                player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 60, 1, false, true, true))
            }
        }
    }

    fun glacialCharge(boss: ActiveBoss, target: Player) {
        val origin = boss.entity.location.clone()
        val dir = h.horizontalDir(origin, target.location)
        boss.setPose(RigPose.CHARGE, 26)
        h.telegraphLine(origin.clone().add(0.0, 0.4, 0.0), origin.clone().add(dir.clone().multiply(18.0)).add(0.0, 0.4, 0.0), Particle.SNOWFLAKE, 12)
        origin.world?.playSound(origin, Sound.BLOCK_GLASS_BREAK, 1.3f, 0.9f)

        h.schedule(boss, 14L) {
            val entity = boss.entity
            entity.velocity = dir.clone().multiply(1.90).setY(0.20)
            val hit = HashSet<java.util.UUID>()
            val amount = h.dmg(boss, 12.0)
            for (wave in 0..3) {
                h.schedule(boss, (wave * 4).toLong()) {
                    val point = entity.location
                    h.ringParticles(point.clone().add(0.0, 0.4, 0.0), 3.6, Particle.SNOWFLAKE, 14)
                    h.playersInRange(point, 4.0).forEach { player ->
                        if (hit.add(player.uniqueId)) {
                            player.damage(amount, entity)
                            player.freezeTicks = maxOf(player.freezeTicks, 180)
                        }
                    }
                }
            }
        }
    }

    fun heartOfNiflheim(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.CHANNEL, 52)
        origin.world?.playSound(origin, Sound.ENTITY_WITHER_SPAWN, 1.1f, 1.1f)
        h.telegraphRing(origin, 5.5, Particle.FLAME, 18)
        h.telegraphRing(origin, 18.0, Particle.SNOWFLAKE, 22)

        val amount = h.dmg(boss, 13.0)
        for (wave in 0..2) {
            h.schedule(boss, 24L + wave * 12L) {
                val world = origin.world ?: return@schedule
                world.playSound(origin, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.5f, 0.5f + wave * 0.12f)
                h.ringParticles(origin.clone().add(0.0, 0.6, 0.0), 5.5, Particle.FLAME, 18)
                h.ringParticles(origin.clone().add(0.0, 0.8, 0.0), 16.0, Particle.SNOWFLAKE, 24)
                h.playersInRing(origin, 5.8, 28.0).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.freezeTicks = maxOf(player.freezeTicks, 200)
                    player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 80, 1, false, true, true))
                }
            }
        }
    }
}
