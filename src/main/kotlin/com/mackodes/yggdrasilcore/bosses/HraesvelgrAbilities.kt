package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.model.RigPose
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector

class HraesvelgrAbilities(
    private val h: BossAbilityHelpers,
) {
    fun galeDive(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val landing = target.location.clone()
        boss.setPose(RigPose.LEAP, 22)
        boss.entity.velocity = Vector(0.0, 0.95, 0.0)
        h.telegraphRing(landing, 6.2, Particle.CLOUD, 18)
        boss.entity.world.playSound(boss.entity.location, Sound.ENTITY_BREEZE_CHARGE, 1.5f, 0.8f)

        h.schedule(boss, 18L) {
            val world = landing.world ?: return@schedule
            boss.setPose(RigPose.STRIKE, 14)
            val dash = landing.toVector().subtract(boss.entity.location.toVector())
            if (dash.lengthSquared() > 1e-4) {
                val speed = (dash.length() / 10.0).coerceIn(1.2, 2.3)
                boss.entity.velocity = dash.normalize().multiply(speed).setY(-0.35)
            }
            world.playSound(landing, Sound.ENTITY_BREEZE_WIND_BURST, 1.5f, 0.75f)
            h.ringParticles(landing.clone().add(0.0, 0.6, 0.0), 6.2, Particle.CLOUD, 20)
            val amount = h.dmg(boss, if (phaseTwo) 13.5 else 11.0)
            h.playersInRange(landing, 6.4).forEach { player ->
                player.damage(amount, boss.entity)
                val push = player.location.toVector().subtract(landing.toVector()).setY(0.0)
                if (push.lengthSquared() > 1e-4) {
                    player.velocity = player.velocity.add(push.normalize().multiply(1.25).setY(0.55))
                }
            }
        }
    }

    fun razorFeathers(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val start = h.chestOrigin(boss)
        val baseDir = h.horizontalDir(start, target.location)
        val spreadAngles = doubleArrayOf(-33.0, -22.0, -11.0, 0.0, 11.0, 22.0, 33.0)

        boss.setPose(RigPose.WINDUP, 20)
        start.world?.playSound(start, Sound.ENTITY_PHANTOM_FLAP, 1.5f, 0.7f)
        val dirs = spreadAngles.map { deg ->
            val dir = h.rotateY(baseDir, Math.toRadians(deg))
            h.telegraphLine(start, start.clone().add(dir.clone().multiply(26.0)), Particle.CLOUD, 8)
            dir
        }

        h.schedule(boss, 18L) {
            val origin = h.chestOrigin(boss)
            origin.world?.playSound(origin, Sound.ENTITY_ARROW_SHOOT, 1.5f, 0.7f)
            boss.setPose(RigPose.STRIKE, 12)
            val hit = HashSet<java.util.UUID>()
            val amount = h.dmg(boss, if (phaseTwo) 12.0 else 9.5)
            dirs.forEach { dir ->
                h.telegraphLine(origin, origin.clone().add(dir.clone().multiply(26.0)), Particle.CRIT, 10)
                h.playersNearRaySegment(origin, dir, 26.0, 1.7).forEach { player ->
                    if (hit.add(player.uniqueId)) {
                        player.damage(amount, boss.entity)
                    }
                }
            }
        }
    }

    fun galeTornado(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val origin = boss.entity.location.clone()
        val baseDir = h.horizontalDir(origin, target.location)
        val angles = if (phaseTwo) doubleArrayOf(-20.0, 0.0, 20.0) else doubleArrayOf(-12.0, 12.0)

        boss.setPose(RigPose.WINDUP, 20)
        origin.world?.playSound(origin, Sound.ENTITY_BREEZE_INHALE, 1.5f, 0.75f)
        val dirs = angles.map { deg ->
            val dir = h.rotateY(baseDir, Math.toRadians(deg))
            h.telegraphLine(origin.clone().add(0.0, 0.8, 0.0), origin.clone().add(dir.clone().multiply(28.0)).add(0.0, 0.8, 0.0), Particle.CLOUD, 12)
            dir
        }

        val amount = h.dmg(boss, if (phaseTwo) 11.5 else 9.5)
        for (step in 0..5) {
            h.schedule(boss, 18L + step * 5L) {
                val hit = HashSet<java.util.UUID>()
                boss.setPose(RigPose.STRIKE, 8)
                dirs.forEach { dir ->
                    val center = origin.clone().add(dir.clone().multiply(4.5 + step * 4.5))
                    center.world?.playSound(center, Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 0.9f)
                    h.ringParticles(center.clone().add(0.0, 1.2, 0.0), 2.6, Particle.CLOUD, 12)
                    h.playersInRange(center, 3.6).forEach { player ->
                        if (hit.add(player.uniqueId)) {
                            player.damage(amount, boss.entity)
                            player.velocity = player.velocity.add(Vector(0.0, 0.72, 0.0))
                            player.addPotionEffect(PotionEffect(PotionEffectType.LEVITATION, 24, 0, false, true, true))
                        }
                    }
                }
            }
        }
    }

    fun stormSnipe(boss: ActiveBoss) {
        val start = h.chestOrigin(boss)
        val spots = h.pickSpreadTargets(
            center = start,
            radius = 40.0,
            baseCount = 4,
            maxCount = 9,
            activeRaiders = boss.peakRaiderCount,
        ).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 26)
        start.world?.playSound(start, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.2f, 1.4f)
        spots.forEach { loc ->
            h.telegraphLine(start, loc.clone().add(0.0, 1.0, 0.0), Particle.ELECTRIC_SPARK, 10)
            h.telegraphRing(loc, 3.2, Particle.ELECTRIC_SPARK, 14)
        }

        val amount = h.dmg(boss, 14.0)
        h.schedule(boss, 24L) {
            boss.setPose(RigPose.STRIKE, 14)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.strikeLightningEffect(spot)
                h.playersInRange(spot, 3.3).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, 40, 0, false, true, true))
                }
            }
        }
    }

    fun tempestCyclone(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.ROAR, 28)
        h.telegraphRing(origin, 9.5, Particle.CLOUD, 20)
        origin.world?.playSound(origin, Sound.ENTITY_BREEZE_INHALE, 1.5f, 0.7f)

        val amount = h.dmg(boss, 10.5)
        h.schedule(boss, 20L) {
            val center = boss.entity.location
            center.world?.playSound(center, Sound.ENTITY_BREEZE_WIND_BURST, 1.6f, 0.6f)
            boss.setPose(RigPose.STRIKE, 14)
            h.ringParticles(center.clone().add(0.0, 1.0, 0.0), 5.0, Particle.CLOUD, 18)
            h.ringParticles(center.clone().add(0.0, 2.4, 0.0), 9.2, Particle.CLOUD, 22)
            h.playersInRange(center, 9.6).forEach { player ->
                player.damage(amount, boss.entity)
                player.velocity = player.velocity.add(Vector(0.0, 0.9, 0.0))
                player.addPotionEffect(PotionEffect(PotionEffectType.LEVITATION, 32, 0, false, true, true))
            }
        }
    }

    fun skyfall(boss: ActiveBoss) {
        val spots = h.pickSpreadTargets(
            center = boss.entity.location,
            radius = 38.0,
            baseCount = 5,
            maxCount = 10,
            activeRaiders = boss.peakRaiderCount,
        ).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 28)
        boss.entity.world.playSound(boss.entity.location, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.1f, 1.3f)
        spots.forEach { spot -> h.telegraphRing(spot, 3.6, Particle.ELECTRIC_SPARK, 14) }

        val amount = h.dmg(boss, 13.0)
        h.schedule(boss, 26L) {
            boss.setPose(RigPose.STRIKE, 14)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.strikeLightningEffect(spot)
                h.playersInRange(spot, 3.8).forEach { player ->
                    player.damage(amount, boss.entity)
                }
            }
        }
    }

    fun galeStrafe(boss: ActiveBoss, target: Player) {
        val entity = boss.entity
        val toTarget = h.horizontalDir(entity.location, target.location)
        val strafeDir = h.rotateY(toTarget, Math.PI * 0.5)
        boss.setPose(RigPose.CHARGE, 28)
        entity.velocity = strafeDir.clone().multiply(1.45).setY(0.50)
        entity.world.playSound(entity.location, Sound.ENTITY_PHANTOM_FLAP, 1.4f, 0.9f)

        val amount = h.dmg(boss, 10.5)
        for (shot in 0..2) {
            h.schedule(boss, 6L + shot * 7L) {
                val origin = h.chestOrigin(boss)
                val aim = h.horizontalDir(origin, target.location)
                h.telegraphLine(origin, origin.clone().add(aim.clone().multiply(26.0)), Particle.CLOUD, 10)
                origin.world?.playSound(origin, Sound.ENTITY_ARROW_SHOOT, 1.2f, 1.1f)
                h.playersNearRaySegment(origin, aim, 26.0, 1.8).forEach { player ->
                    player.damage(amount, entity)
                }
            }
        }
    }

    fun featherTempest(boss: ActiveBoss) {
        val origin = h.chestOrigin(boss)
        boss.setPose(RigPose.CHANNEL, 30)
        origin.world?.playSound(origin, Sound.ENTITY_PHANTOM_FLAP, 1.5f, 0.6f)
        val amount = h.dmg(boss, 11.0)

        for (wave in 0..1) {
            h.schedule(boss, 12L + wave * 12L) {
                val center = h.chestOrigin(boss)
                val world = center.world ?: return@schedule
                world.playSound(center, Sound.ENTITY_ARROW_SHOOT, 1.4f, 0.85f + wave * 0.15f)
                val baseOffset = wave * 22.5
                val hit = HashSet<java.util.UUID>()
                for (i in 0 until 8) {
                    val deg = baseOffset + i * 45.0
                    val dir = h.rotateY(Vector(1.0, 0.0, 0.0), Math.toRadians(deg))
                    h.telegraphLine(center, center.clone().add(dir.clone().multiply(24.0)), Particle.CRIT, 8)
                    h.playersNearRaySegment(center, dir, 24.0, 1.5).forEach { player ->
                        if (hit.add(player.uniqueId)) {
                            player.damage(amount, boss.entity)
                        }
                    }
                }
            }
        }
    }

    fun wrathOfCorpseSwallower(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.CHANNEL, 56)
        boss.entity.velocity = Vector(0.0, 0.85, 0.0)
        origin.world?.playSound(origin, Sound.ENTITY_WITHER_SPAWN, 1.1f, 1.3f)

        val amount = h.dmg(boss, 13.5)
        for (wave in 0..2) {
            h.schedule(boss, 14L + wave * 14L) {
                val spots = h.pickSpreadTargets(
                    center = boss.entity.location,
                    radius = 40.0,
                    baseCount = 5,
                    maxCount = 10,
                    activeRaiders = boss.peakRaiderCount,
                ).map { it.location.clone() }
                spots.forEach { spot -> h.telegraphRing(spot, 3.6, Particle.ELECTRIC_SPARK, 12) }
                h.schedule(boss, 10L) {
                    spots.forEach { spot ->
                        spot.world?.strikeLightningEffect(spot)
                        h.playersInRange(spot, 3.7).forEach { player ->
                            player.damage(amount, boss.entity)
                        }
                    }
                }
            }
        }

        h.schedule(boss, 52L) {
            val center = boss.entity.location
            center.world?.playSound(center, Sound.ENTITY_BREEZE_WIND_BURST, 1.6f, 0.55f)
            h.ringParticles(center.clone().add(0.0, 1.2, 0.0), 12.0, Particle.CLOUD, 24)
            h.playersInRange(center, 12.5).forEach { player ->
                val push = player.location.toVector().subtract(center.toVector()).setY(0.0)
                if (push.lengthSquared() > 1e-4) {
                    player.velocity = player.velocity.add(push.normalize().multiply(1.45).setY(0.55))
                }
            }
        }
    }
}
