package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.model.RigPose
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector

class HrungnirAbilities(
    private val h: BossAbilityHelpers,
) {
    fun whetstoneSlam(boss: ActiveBoss, phaseTwo: Boolean) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.WINDUP, 24)
        h.telegraphRing(origin, 7.0, Particle.CRIT, 18)
        origin.world?.playSound(origin, Sound.ENTITY_IRON_GOLEM_REPAIR, 1.4f, 0.55f)

        h.schedule(boss, 22L) {
            val loc = boss.entity.location
            val world = loc.world ?: return@schedule
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(loc, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.5f, 0.7f)
            world.spawnParticle(Particle.BLOCK, loc.clone().add(0.0, 0.4, 0.0), 28, 2.6, 0.4, 2.6, 0.1, Material.BASALT.createBlockData())
            world.spawnParticle(Particle.EXPLOSION, loc.clone().add(0.0, 0.6, 0.0), 2, 1.2, 0.2, 1.2, 0.0)

            val amount = h.dmg(boss, if (phaseTwo) 14.5 else 11.5)
            h.playersInRange(loc, 7.2).forEach { player ->
                player.damage(amount, boss.entity)
                h.disableShield(player, 80)
                player.velocity = player.velocity.add(Vector(0.0, 0.72, 0.0))
                h.applyDebuff(boss, player, PotionEffectType.SLOWNESS, 70, 1)
            }
        }
    }

    fun boulderToss(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val start = h.chestOrigin(boss)
        val spots = h.pickSpreadTargets(
            center = boss.entity.location,
            radius = 36.0,
            baseCount = if (phaseTwo) 4 else 3,
            maxCount = 10,
            activeRaiders = boss.peakRaiderCount,
            primary = target,
        ).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 22)
        start.world?.playSound(start, Sound.ENTITY_RAVAGER_ATTACK, 1.3f, 0.6f)
        spots.forEach { spot -> h.telegraphRing(spot, 3.8, Particle.FLAME, 14) }

        h.schedule(boss, 20L) {
            boss.setPose(RigPose.STRIKE, 12)
            val amount = h.dmg(boss, if (phaseTwo) 13.0 else 10.5)
            val basalt = Material.POLISHED_BASALT.createBlockData()
            spots.forEach { impact ->
                val world = impact.world ?: return@forEach
                world.playSound(impact, Sound.ENTITY_GENERIC_EXPLODE, 1.1f, 0.75f)
                world.spawnParticle(Particle.BLOCK, impact.clone().add(0.0, 0.5, 0.0), 18, 1.4, 0.5, 1.4, 0.12, basalt)
                h.playersInRange(impact, 4.0).forEach { player ->
                    player.damage(amount, boss.entity)
                    val push = player.location.toVector().subtract(impact.toVector()).setY(0.0)
                    val dir = if (push.lengthSquared() > 1e-4) push.normalize().multiply(0.95) else Vector()
                    player.velocity = player.velocity.add(dir.setY(0.48))
                }
            }
        }
    }

    fun whetstoneBarrage(boss: ActiveBoss, phaseTwo: Boolean) {
        val start = h.chestOrigin(boss)
        val targets = h.pickSpreadTargets(
            center = start,
            radius = 38.0,
            baseCount = if (phaseTwo) 5 else 3,
            maxCount = 10,
            activeRaiders = boss.peakRaiderCount,
        )
        if (targets.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 22)
        start.world?.playSound(start, Sound.BLOCK_GRINDSTONE_USE, 1.5f, 0.65f)
        val directions = targets.map { t ->
            val delta = t.location.clone().add(0.0, 1.0, 0.0).toVector().subtract(start.toVector())
            val dir = if (delta.lengthSquared() > 1e-4) delta.normalize() else start.direction.normalize()
            h.telegraphLine(start, start.clone().add(dir.clone().multiply(30.0)), Particle.CRIT, 12)
            dir
        }

        h.schedule(boss, 20L) {
            val origin = h.chestOrigin(boss)
            val world = origin.world ?: return@schedule
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(origin, Sound.ENTITY_ARROW_SHOOT, 1.5f, 0.55f)
            val hit = HashSet<java.util.UUID>()
            val amount = h.dmg(boss, if (phaseTwo) 13.0 else 10.5)
            val basalt = Material.BASALT.createBlockData()

            directions.forEach { dir ->
                h.telegraphLine(origin, origin.clone().add(dir.clone().multiply(30.0)), Particle.BLOCK, 12)
                world.spawnParticle(Particle.BLOCK, origin.clone().add(dir.clone().multiply(12.0)), 6, 0.6, 0.4, 0.6, 0.05, basalt)
                h.playersNearRaySegment(origin, dir, 30.0, 1.8).forEach { player ->
                    if (hit.add(player.uniqueId)) {
                        player.damage(amount, boss.entity)
                        player.velocity = player.velocity.add(dir.clone().setY(0.25).multiply(0.75))
                    }
                }
            }
        }
    }

    fun tectonicFissure(boss: ActiveBoss, target: Player) {
        val origin = boss.entity.location.clone()
        val baseDir = h.horizontalDir(origin, target.location)
        val angles = if (boss.phaseTwo) doubleArrayOf(-24.0, 0.0, 24.0) else doubleArrayOf(0.0)

        boss.setPose(RigPose.WINDUP, 24)
        origin.world?.playSound(origin, Sound.ENTITY_WARDEN_DIG, 1.4f, 0.7f)
        val dirs = angles.map { deg ->
            val dir = h.rotateY(baseDir, Math.toRadians(deg))
            h.telegraphLine(origin.clone().add(0.0, 0.3, 0.0), origin.clone().add(dir.clone().multiply(28.0)).add(0.0, 0.3, 0.0), Particle.FLAME, 12)
            dir
        }

        val amount = h.dmg(boss, 13.5)
        val blackstone = Material.GILDED_BLACKSTONE.createBlockData()
        for (wave in 0..4) {
            h.schedule(boss, 20L + wave * 3L) {
                val world = origin.world ?: return@schedule
                boss.setPose(RigPose.STRIKE, 10)
                val dist = 4.0 + wave * 5.6
                val hit = HashSet<java.util.UUID>()
                dirs.forEach { dir ->
                    val point = origin.clone().add(dir.clone().multiply(dist))
                    world.playSound(point, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 0.7f)
                    world.spawnParticle(Particle.BLOCK, point.clone().add(0.0, 0.7, 0.0), 14, 1.2, 0.6, 1.2, 0.1, blackstone)
                    h.playersInRange(point, 3.4).forEach { player ->
                        if (hit.add(player.uniqueId)) {
                            player.damage(amount, boss.entity)
                            player.velocity = player.velocity.add(Vector(0.0, 0.75, 0.0))
                            h.applyDebuff(boss, player, PotionEffectType.SLOWNESS, 60, 1)
                        }
                    }
                }
            }
        }
    }

    fun stonequake(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.ROAR, 36)
        origin.world?.playSound(origin, Sound.ENTITY_WARDEN_SONIC_CHARGE, 1.3f, 0.6f)
        val radii = doubleArrayOf(5.5, 11.0, 16.5)
        radii.forEach { r -> h.telegraphRing(origin, r, Particle.CRIT, 18) }

        val amount = h.dmg(boss, 11.0)
        val basalt = Material.BASALT.createBlockData()
        radii.forEachIndexed { wave, radius ->
            h.schedule(boss, 18L + wave * 9L) {
                val center = boss.entity.location
                val world = center.world ?: return@schedule
                boss.setPose(RigPose.STRIKE, 10)
                world.playSound(center, Sound.ENTITY_IRON_GOLEM_HURT, 1.4f, 0.5f + wave * 0.1f)
                h.ringParticles(center, radius, Particle.BLOCK, 22, basalt)
                h.playersInRing(center, (radius - 2.6).coerceAtLeast(0.0), radius + 2.0).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.velocity = player.velocity.add(Vector(0.0, 0.62, 0.0))
                }
            }
        }
    }

    fun earthenWard(boss: ActiveBoss) {
        val loc = boss.entity.location
        val world = loc.world ?: return
        boss.setPose(RigPose.CHANNEL, 28)
        world.playSound(loc, Sound.BLOCK_ANVIL_USE, 1.4f, 0.65f)
        h.ringParticles(loc.clone().add(0.0, 1.4, 0.0), 4.0, Particle.ENCHANTED_HIT, 20)
        if (boss.definition.wardResistanceTicks > 0) {
            boss.entity.addPotionEffect(
                PotionEffect(
                    PotionEffectType.RESISTANCE,
                    boss.definition.wardResistanceTicks,
                    boss.definition.wardResistanceAmplifier,
                    false,
                    true,
                    true,
                ),
            )
        }
        if (boss.definition.wardHealPercent > 0.0) {
            val actualMax = boss.entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: boss.definition.maxHealth
            boss.entity.health = (boss.entity.health + actualMax * boss.definition.wardHealPercent).coerceAtMost(actualMax)
        }

        val amount = h.dmg(boss, 8.5)
        h.playersInRange(loc, 6.5).forEach { player ->
            player.damage(amount, boss.entity)
            val push = player.location.toVector().subtract(loc.toVector()).setY(0.0)
            if (push.lengthSquared() > 1e-4) {
                player.velocity = player.velocity.add(push.normalize().multiply(1.25).setY(0.4))
            }
        }
    }

    fun jotunnLeapCrush(boss: ActiveBoss, target: Player) {
        val entity = boss.entity
        val landing = target.location.clone()
        boss.setPose(RigPose.LEAP, 24)
        val jump = landing.toVector().subtract(entity.location.toVector())
        if (jump.lengthSquared() > 1e-4) {
            val speed = (jump.length() / 12.0).coerceIn(1.0, 2.1)
            entity.velocity = jump.normalize().multiply(speed).setY(0.85)
        }
        h.telegraphRing(landing, 6.5, Particle.FLAME, 20)
        entity.world.playSound(entity.location, Sound.ENTITY_RAVAGER_ROAR, 1.3f, 0.65f)

        h.schedule(boss, 20L) {
            val world = landing.world ?: return@schedule
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(landing, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.6f, 0.55f)
            world.spawnParticle(Particle.BLOCK, landing.clone().add(0.0, 0.4, 0.0), 28, 2.5, 0.4, 2.5, 0.14, Material.BASALT.createBlockData())
            h.ringParticles(landing.clone().add(0.0, 0.5, 0.0), 6.5, Particle.CRIT, 22)
            val amount = h.dmg(boss, 13.5)
            h.playersInRange(landing, 6.8).forEach { player ->
                player.damage(amount, entity)
                h.disableShield(player, 90)
                player.velocity = player.velocity.add(Vector(0.0, 0.78, 0.0))
            }
        }
    }

    fun gullfaxiCharge(boss: ActiveBoss, target: Player) {
        val origin = boss.entity.location.clone()
        val dir = h.horizontalDir(origin, target.location)
        boss.setPose(RigPose.CHARGE, 28)
        h.telegraphLine(origin.clone().add(0.0, 0.4, 0.0), origin.clone().add(dir.clone().multiply(18.0)).add(0.0, 0.4, 0.0), Particle.CRIT, 12)
        origin.world?.playSound(origin, Sound.ENTITY_IRON_GOLEM_STEP, 1.5f, 0.5f)

        h.schedule(boss, 14L) {
            val entity = boss.entity
            entity.velocity = dir.clone().multiply(1.95).setY(0.22)
            val world = entity.world
            world.playSound(entity.location, Sound.ENTITY_RAVAGER_ROAR, 1.4f, 0.7f)
            val hit = HashSet<java.util.UUID>()
            val amount = h.dmg(boss, 12.5)
            val basalt = Material.BASALT.createBlockData()

            for (wave in 0..3) {
                h.schedule(boss, (wave * 4).toLong()) {
                    val point = entity.location
                    world.spawnParticle(Particle.BLOCK, point.clone().add(0.0, 0.4, 0.0), 12, 1.1, 0.4, 1.1, 0.1, basalt)
                    h.playersInRange(point, 4.2).forEach { player ->
                        if (hit.add(player.uniqueId)) {
                            player.damage(amount, entity)
                            val side = h.rotateY(dir, Math.PI * 0.5).multiply(0.95).setY(0.45)
                            player.velocity = player.velocity.add(side)
                        }
                    }
                }
            }
        }
    }

    fun rumbleOfJotunheim(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.CHANNEL, 48)
        origin.world?.playSound(origin, Sound.ENTITY_WITHER_SPAWN, 1.1f, 0.6f)
        val radii = doubleArrayOf(7.0, 14.0, 22.0)
        radii.forEach { r -> h.telegraphRing(origin, r, Particle.FLAME, 20) }

        val amount = h.dmg(boss, 14.0)
        val blackstone = Material.GILDED_BLACKSTONE.createBlockData()
        radii.forEachIndexed { idx, radius ->
            h.schedule(boss, 22L + idx * 10L) {
                val center = boss.entity.location
                val world = center.world ?: return@schedule
                boss.setPose(RigPose.STRIKE, 10)
                world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.4f, 0.55f + idx * 0.1f)
                h.ringParticles(center.clone().add(0.0, 0.5, 0.0), radius, Particle.BLOCK, 24, blackstone)
                h.playersInRing(center, (radius - 2.8).coerceAtLeast(0.0), radius + 2.4).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.velocity = player.velocity.add(Vector(0.0, 0.80, 0.0))
                    h.applyDebuff(boss, player, PotionEffectType.SLOWNESS, 60, 1)
                }
            }
        }
    }
}
