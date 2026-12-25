package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.model.RigPose
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector

class FafnirAbilities(
    private val h: BossAbilityHelpers,
) {
    fun cursedFlameBreath(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val origin = h.chestOrigin(boss)
        val baseDir = h.horizontalDir(origin, target.location)
        boss.setPose(RigPose.WINDUP, 24)
        h.telegraphLine(origin, origin.clone().add(baseDir.clone().multiply(18.0)), Particle.DRAGON_BREATH, 12)
        origin.world?.playSound(origin, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.3f, 0.8f)

        val sweepAngles = doubleArrayOf(-40.0, 0.0, 40.0)
        val amount = h.dmg(boss, if (phaseTwo) 12.0 else 9.5)
        sweepAngles.forEachIndexed { idx, deg ->
            h.schedule(boss, 18L + idx * 7L) {
                val head = h.chestOrigin(boss)
                val world = head.world ?: return@schedule
                boss.setPose(RigPose.STRIKE, 10)
                val dir = h.rotateY(baseDir, Math.toRadians(deg))
                world.playSound(head, Sound.ENTITY_BLAZE_SHOOT, 1.3f, 0.65f + idx * 0.08f)
                h.telegraphLine(head, head.clone().add(dir.clone().multiply(18.0)), Particle.DRAGON_BREATH, 12)
                h.telegraphLine(head, head.clone().add(dir.clone().multiply(14.0)), Particle.FLAME, 8)
                h.playersInCone(head, dir, 18.0, 0.82).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.fireTicks = maxOf(player.fireTicks, 80)
                    player.addPotionEffect(PotionEffect(PotionEffectType.POISON, 100, 1, false, true, true))
                }
            }
        }
    }

    fun tailSweep(boss: ActiveBoss, phaseTwo: Boolean) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.WINDUP, 20)
        h.telegraphRing(origin, 7.6, Particle.SWEEP_ATTACK, 16)
        origin.world?.playSound(origin, Sound.ENTITY_RAVAGER_ROAR, 1.2f, 0.75f)

        h.schedule(boss, 18L) {
            val center = boss.entity.location
            val world = center.world ?: return@schedule
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.5f, 0.55f)
            h.ringParticles(center.clone().add(0.0, 1.0, 0.0), 7.2, Particle.SWEEP_ATTACK, 16)
            val amount = h.dmg(boss, if (phaseTwo) 13.0 else 10.5)
            h.playersInRange(center, 7.6).forEach { player ->
                player.damage(amount, boss.entity)
                val push = player.location.toVector().subtract(center.toVector()).setY(0.0)
                if (push.lengthSquared() > 1e-4) {
                    player.velocity = player.velocity.add(push.normalize().multiply(1.45).setY(0.5))
                }
            }
        }
    }

    fun dragonfireVolley(boss: ActiveBoss, phaseTwo: Boolean) {
        val start = h.chestOrigin(boss)
        val spots = h.pickSpreadTargets(
            center = start,
            radius = 38.0,
            baseCount = if (phaseTwo) 5 else 3,
            maxCount = 10,
            activeRaiders = boss.peakRaiderCount,
        ).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 22)
        start.world?.playSound(start, Sound.ENTITY_ENDER_DRAGON_SHOOT, 1.4f, 0.75f)
        spots.forEach { spot -> h.telegraphRing(spot, 3.8, Particle.DRAGON_BREATH, 14) }

        h.schedule(boss, 20L) {
            boss.setPose(RigPose.STRIKE, 14)
            val amount = h.dmg(boss, if (phaseTwo) 12.5 else 10.0)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.playSound(spot, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 1.0f, 0.85f)
                BossAbilityHelpers.safeSpawnParticle(world, Particle.DRAGON_BREATH, spot.clone().add(0.0, 0.5, 0.0), 16, 1.4, 0.5, 1.4, 0.04)
                h.playersInRange(spot, 4.0).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.fireTicks = maxOf(player.fireTicks, 80)
                    player.addPotionEffect(PotionEffect(PotionEffectType.POISON, 80, 1, false, true, true))
                }
            }
        }
    }

    fun cursedGoldRain(boss: ActiveBoss) {
        val spots = h.pickSpreadTargets(
            center = boss.entity.location,
            radius = 38.0,
            baseCount = 5,
            maxCount = 10,
            activeRaiders = boss.peakRaiderCount,
        ).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.ROAR, 28)
        boss.entity.world.playSound(boss.entity.location, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 0.55f)
        spots.forEach { spot -> h.telegraphRing(spot, 3.8, Particle.WAX_ON, 14) }

        val amount = h.dmg(boss, 12.0)
        val gold = Material.GOLD_BLOCK.createBlockData()
        h.schedule(boss, 24L) {
            boss.setPose(RigPose.STRIKE, 14)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.playSound(spot, Sound.BLOCK_BELL_USE, 1.0f, 0.7f)
                world.spawnParticle(Particle.BLOCK, spot.clone().add(0.0, 2.2, 0.0), 16, 1.1, 1.2, 1.1, 0.1, gold)
                h.playersInRange(spot, 3.9).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 100, 1, false, true, true))
                }
            }
        }
    }

    fun greedBurst(boss: ActiveBoss) {
        val spots = h.pickSpreadTargets(
            center = boss.entity.location,
            radius = 34.0,
            baseCount = 4,
            maxCount = 9,
            activeRaiders = boss.peakRaiderCount,
        ).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 26)
        boss.entity.world.playSound(boss.entity.location, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.4f, 0.6f)
        spots.forEach { spot -> h.telegraphRing(spot, 3.6, Particle.WAX_ON, 14) }

        val amount = h.dmg(boss, 11.5)
        val gold = Material.GOLD_BLOCK.createBlockData()
        h.schedule(boss, 24L) {
            boss.setPose(RigPose.STRIKE, 12)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.15f)
                world.spawnParticle(Particle.BLOCK, spot.clone().add(0.0, 0.6, 0.0), 16, 1.2, 0.6, 1.2, 0.12, gold)
                h.playersInRange(spot, 3.8).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 80, 0, false, true, true))
                }
            }
        }
    }

    fun venomCoil(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.CHANNEL, 28)
        h.telegraphRing(origin, 9.5, Particle.SNEEZE, 20)
        origin.world?.playSound(origin, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.4f, 0.65f)

        val amount = h.dmg(boss, 10.5)
        h.schedule(boss, 20L) {
            val center = boss.entity.location
            val world = center.world ?: return@schedule
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(center, Sound.ENTITY_SPLASH_POTION_BREAK, 1.4f, 0.6f)
            h.ringParticles(center.clone().add(0.0, 0.8, 0.0), 5.0, Particle.DRAGON_BREATH, 18)
            h.ringParticles(center.clone().add(0.0, 0.8, 0.0), 9.5, Particle.SNEEZE, 22)
            h.playersInRange(center, 9.6).forEach { player ->
                player.damage(amount, boss.entity)
                player.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 100, 1, false, true, true))
                player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 80, 0, false, true, true))
            }
        }
    }

    fun wyrmSlitherLunge(boss: ActiveBoss, target: Player) {
        val origin = boss.entity.location.clone()
        val dir = h.horizontalDir(origin, target.location)
        boss.setPose(RigPose.CHARGE, 26)
        h.telegraphLine(origin.clone().add(0.0, 0.4, 0.0), origin.clone().add(dir.clone().multiply(18.0)).add(0.0, 0.4, 0.0), Particle.DRAGON_BREATH, 12)
        origin.world?.playSound(origin, Sound.ENTITY_ENDER_DRAGON_FLAP, 1.4f, 0.7f)

        h.schedule(boss, 14L) {
            val entity = boss.entity
            entity.velocity = dir.clone().multiply(2.0).setY(0.20)
            val hit = HashSet<java.util.UUID>()
            val amount = h.dmg(boss, 12.0)
            for (step in 0..3) {
                h.schedule(boss, (step * 4).toLong()) {
                    val point = entity.location
                    point.world?.let { w ->
                        BossAbilityHelpers.safeSpawnParticle(w, Particle.DRAGON_BREATH, point.clone().add(0.0, 0.6, 0.0), 10, 1.1, 0.3, 1.1, 0.03)
                    }
                    h.playersInRange(point, 4.2).forEach { player ->
                        if (hit.add(player.uniqueId)) {
                            player.damage(amount, entity)
                            player.addPotionEffect(PotionEffect(PotionEffectType.POISON, 80, 1, false, true, true))
                        }
                    }
                }
            }
        }
    }

    fun miasmaLob(boss: ActiveBoss) {
        val spots = h.pickSpreadTargets(
            center = boss.entity.location,
            radius = 40.0,
            baseCount = 4,
            maxCount = 8,
            activeRaiders = boss.peakRaiderCount,
        ).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.LEAP, 22)
        boss.entity.world.playSound(boss.entity.location, Sound.ENTITY_ENDER_DRAGON_SHOOT, 1.2f, 0.6f)
        spots.forEach { spot -> h.telegraphRing(spot, 4.2, Particle.SNEEZE, 14) }

        val amount = h.dmg(boss, 10.0)
        h.schedule(boss, 20L) {
            boss.setPose(RigPose.STRIKE, 10)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.playSound(spot, Sound.ENTITY_SPLASH_POTION_BREAK, 1.0f, 0.55f)
                h.ringParticles(spot.clone().add(0.0, 0.5, 0.0), 4.0, Particle.SNEEZE, 16)
                h.playersInRange(spot, 4.2).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 80, 1, false, true, true))
                    player.addPotionEffect(PotionEffect(PotionEffectType.DARKNESS, 60, 0, false, true, true))
                }
            }
        }
    }

    fun curseOfAndvari(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.CHANNEL, 46)
        origin.world?.playSound(origin, Sound.ENTITY_WITHER_SPAWN, 1.1f, 0.7f)
        val spots = h.pickSpreadTargets(
            center = origin,
            radius = 40.0,
            baseCount = 7,
            maxCount = 12,
            activeRaiders = boss.peakRaiderCount,
        ).map { it.location.clone() }
        spots.forEach { spot -> h.telegraphRing(spot, 4.0, Particle.WAX_ON, 14) }
        h.telegraphRing(origin, 11.0, Particle.DRAGON_BREATH, 20)

        val amount = h.dmg(boss, 13.5)
        val gold = Material.GOLD_BLOCK.createBlockData()
        h.schedule(boss, 26L) {
            val center = boss.entity.location
            center.world?.playSound(center, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 1.4f, 0.65f)
            h.ringParticles(center.clone().add(0.0, 0.8, 0.0), 11.0, Particle.DRAGON_BREATH, 24)
            val hit = HashSet<java.util.UUID>()
            h.playersInRange(center, 11.2).forEach { player ->
                if (hit.add(player.uniqueId)) {
                    player.damage(amount, boss.entity)
                    player.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 100, 1, false, true, true))
                }
            }
            spots.forEach { spot ->
                spot.world?.spawnParticle(Particle.BLOCK, spot.clone().add(0.0, 1.2, 0.0), 14, 1.2, 0.8, 1.2, 0.12, gold)
                h.playersInRange(spot, 4.1).forEach { player ->
                    if (hit.add(player.uniqueId)) {
                        player.damage(amount, boss.entity)
                        player.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 120, 1, false, true, true))
                    }
                }
            }
        }
    }
}
