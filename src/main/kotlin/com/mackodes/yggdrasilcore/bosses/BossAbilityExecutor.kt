package com.mackodes.yggdrasilcore.bosses

import com.mackodes.yggdrasilcore.core.model.RigPose
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class BossAbilityExecutor(
    private val plugin: Plugin,
) {
    fun execute(boss: ActiveBoss, ability: BossAbilityType, target: Player) {
        val p2 = boss.phaseTwo
        when (ability) {
            BossAbilityType.WHETSTONE_SLAM -> whetstoneSlam(boss, p2)
            BossAbilityType.BOULDER_TOSS -> boulderToss(boss, target, p2)
            BossAbilityType.WHETSTONE_BARRAGE -> whetstoneBarrage(boss, p2)
            BossAbilityType.TECTONIC_FISSURE -> tectonicFissure(boss, target)
            BossAbilityType.STONEQUAKE -> stonequake(boss)
            BossAbilityType.EARTHEN_WARD -> earthenWard(boss)

            BossAbilityType.CURSED_FLAME_BREATH -> cursedFlameBreath(boss, target, p2)
            BossAbilityType.TAIL_SWEEP -> tailSweep(boss, p2)
            BossAbilityType.DRAGONFIRE_VOLLEY -> dragonfireVolley(boss, p2)
            BossAbilityType.CURSED_GOLD_RAIN -> cursedGoldRain(boss)
            BossAbilityType.GREED_BURST -> greedBurst(boss)
            BossAbilityType.VENOM_COIL -> venomCoil(boss)

            BossAbilityType.GLACIAL_STOMP -> glacialStomp(boss, p2)
            BossAbilityType.ICE_LANCE -> iceLance(boss, target, p2)
            BossAbilityType.HAILSTORM_BARRAGE -> hailstormBarrage(boss, p2)
            BossAbilityType.PERMAFROST_NOVA -> permafrostNova(boss)
            BossAbilityType.BLIZZARD_VORTEX -> blizzardVortex(boss)
            BossAbilityType.FROST_PILLARS -> frostPillars(boss)

            BossAbilityType.GALE_DIVE -> galeDive(boss, target, p2)
            BossAbilityType.RAZOR_FEATHERS -> razorFeathers(boss, target, p2)
            BossAbilityType.GALE_TORNADO -> galeTornado(boss, target, p2)
            BossAbilityType.STORM_SNIPE -> stormSnipe(boss)
            BossAbilityType.TEMPEST_CYCLONE -> tempestCyclone(boss)
            BossAbilityType.SKYFALL -> skyfall(boss)
        }
    }

    private fun dmg(boss: ActiveBoss, base: Double): Double = base * boss.damageMultiplier

    private fun whetstoneSlam(boss: ActiveBoss, phaseTwo: Boolean) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.WINDUP, 24)
        telegraphRing(origin, 6.5, Particle.CRIT, 26)
        origin.world?.playSound(origin, Sound.ENTITY_IRON_GOLEM_REPAIR, 1.4f, 0.55f)

        scheduleBossTask(boss, 22L) {
            val loc = boss.entity.location
            val world = loc.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(loc, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.5f, 0.7f)
            world.spawnParticle(Particle.BLOCK, loc.clone().add(0.0, 0.4, 0.0), 48, 2.8, 0.4, 2.8, 0.1, Material.BASALT.createBlockData())
            world.spawnParticle(Particle.EXPLOSION, loc.clone().add(0.0, 0.6, 0.0), 3, 1.4, 0.2, 1.4, 0.0)

            val amount = dmg(boss, if (phaseTwo) 14.5 else 11.5)
            nearbyTargets(loc, 6.8).forEach { player ->
                player.damage(amount, boss.entity)
                player.velocity = player.velocity.add(Vector(0.0, 0.72, 0.0))
                player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 70, 1, false, true, true))
            }
        }
    }

    private fun boulderToss(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val start = boss.entity.location.clone().add(0.0, 2.5, 0.0)
        val count = if (phaseTwo) 3 else 2
        val targets = pickDistinctTargets(boss.entity.location, 30.0, count, target).map { it.location.clone() }
        if (targets.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 22)
        start.world?.playSound(start, Sound.ENTITY_RAVAGER_ATTACK, 1.3f, 0.6f)
        targets.forEach { spot ->
            telegraphLine(start, spot, Particle.SMOKE, 14)
            telegraphRing(spot, 3.6, Particle.FLAME, 20)
        }

        scheduleBossTask(boss, 20L) {
            boss.setPose(RigPose.STRIKE, 12)
            val amount = dmg(boss, if (phaseTwo) 13.0 else 10.5)
            targets.forEach { impact ->
                val world = impact.world ?: return@forEach
                world.playSound(impact, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.75f)
                world.spawnParticle(Particle.BLOCK, impact.clone().add(0.0, 0.5, 0.0), 34, 1.5, 0.6, 1.5, 0.15, Material.POLISHED_BASALT.createBlockData())
                world.spawnParticle(Particle.EXPLOSION, impact.clone().add(0.0, 0.6, 0.0), 2, 0.6, 0.3, 0.6, 0.0)

                nearbyTargets(impact, 3.8).forEach { player ->
                    player.damage(amount, boss.entity)
                    val push = player.location.toVector().subtract(impact.toVector()).setY(0.0)
                    val dir = if (push.lengthSquared() > 1e-4) push.normalize().multiply(0.95) else Vector(0.0, 0.0, 0.0)
                    player.velocity = player.velocity.add(dir.setY(0.48))
                }
            }
        }
    }

    private fun whetstoneBarrage(boss: ActiveBoss, phaseTwo: Boolean) {
        val start = boss.entity.location.clone().add(0.0, 2.4, 0.0)
        val targets = nearbyTargets(start, 34.0).sortedByDescending { it.location.distanceSquared(start) }.take(if (phaseTwo) 5 else 3)
        if (targets.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 22)
        start.world?.playSound(start, Sound.BLOCK_GRINDSTONE_USE, 1.5f, 0.65f)
        val directions = targets.map { t ->
            val delta = t.location.clone().add(0.0, 1.0, 0.0).toVector().subtract(start.toVector())
            val dir = if (delta.lengthSquared() > 1e-4) delta.normalize() else start.direction.normalize()
            telegraphLine(start, start.clone().add(dir.clone().multiply(28.0)), Particle.CRIT, 16)
            dir
        }

        scheduleBossTask(boss, 20L) {
            val origin = boss.entity.location.clone().add(0.0, 2.4, 0.0)
            val world = origin.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(origin, Sound.ENTITY_ARROW_SHOOT, 1.5f, 0.55f)
            val hit = hashSetOf<Player>()
            val amount = dmg(boss, if (phaseTwo) 13.0 else 10.5)

            directions.forEach { dir ->
                for (step in 1..28) {
                    val point = origin.clone().add(dir.clone().multiply(step.toDouble()))
                    if (step % 2 == 0) {
                        world.spawnParticle(Particle.BLOCK, point, 2, 0.12, 0.12, 0.12, 0.02, Material.BASALT.createBlockData())
                    }
                    nearbyTargets(point, 1.6).forEach { player ->
                        if (hit.add(player)) {
                            player.damage(amount, boss.entity)
                            player.velocity = player.velocity.add(dir.clone().setY(0.25).multiply(0.7))
                        }
                    }
                }
            }
        }
    }

    private fun tectonicFissure(boss: ActiveBoss, target: Player) {
        val origin = boss.entity.location.clone()
        val delta = target.location.toVector().subtract(origin.toVector()).setY(0.0)
        val dir = if (delta.lengthSquared() > 1e-4) delta.normalize() else origin.direction.setY(0.0).normalize()
        val end = origin.clone().add(dir.clone().multiply(26.0))

        boss.setPose(RigPose.WINDUP, 24)
        telegraphLine(origin.clone().add(0.0, 0.3, 0.0), end.clone().add(0.0, 0.3, 0.0), Particle.FLAME, 22)
        origin.world?.playSound(origin, Sound.ENTITY_WARDEN_DIG, 1.4f, 0.7f)

        val amount = dmg(boss, 13.5)
        for (wave in 0..4) {
            scheduleBossTask(boss, 20L + wave * 3L) {
                val world = origin.world ?: return@scheduleBossTask
                boss.setPose(RigPose.STRIKE, 10)
                val dist = 4.0 + wave * 5.2
                val point = origin.clone().add(dir.clone().multiply(dist))
                world.playSound(point, Sound.ENTITY_GENERIC_EXPLODE, 1.1f, 0.7f)
                world.spawnParticle(Particle.BLOCK, point.clone().add(0.0, 0.7, 0.0), 28, 1.4, 0.8, 1.4, 0.12, Material.GILDED_BLACKSTONE.createBlockData())
                nearbyTargets(point, 3.4).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.velocity = player.velocity.add(Vector(0.0, 0.75, 0.0))
                    player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 60, 1, false, true, true))
                }
            }
        }
    }

    private fun stonequake(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.ROAR, 36)
        origin.world?.playSound(origin, Sound.ENTITY_WARDEN_SONIC_CHARGE, 1.3f, 0.6f)
        val radii = listOf(5.0, 10.0, 15.0)
        radii.forEach { r -> telegraphRing(origin, r, Particle.CRIT, (r * 3.0).toInt().coerceIn(20, 38)) }

        val amount = dmg(boss, 11.0)
        radii.forEachIndexed { wave, radius ->
            scheduleBossTask(boss, 18L + wave * 9L) {
                val center = boss.entity.location
                val world = center.world ?: return@scheduleBossTask
                boss.setPose(RigPose.STRIKE, 10)
                world.playSound(center, Sound.ENTITY_IRON_GOLEM_HURT, 1.4f, 0.5f + wave * 0.1f)
                ringParticles(center, radius, Particle.BLOCK, 32, Material.BASALT.createBlockData())
                val minR = (radius - 2.6).coerceAtLeast(0.0)
                val maxR = radius + 2.0
                nearbyTargets(center, maxR).forEach { player ->
                    val dist = player.location.distance(center)
                    if (dist >= minR) {
                        player.damage(amount, boss.entity)
                        player.velocity = player.velocity.add(Vector(0.0, 0.62, 0.0))
                    }
                }
            }
        }
    }

    private fun earthenWard(boss: ActiveBoss) {
        val loc = boss.entity.location
        val world = loc.world ?: return
        boss.setPose(RigPose.ROAR, 26)
        world.playSound(loc, Sound.BLOCK_ANVIL_USE, 1.4f, 0.65f)
        ringParticles(loc.clone().add(0.0, 1.4, 0.0), 3.6, Particle.ENCHANTED_HIT, 28)
        boss.entity.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, 100, 1, false, true, true))
        val actualMax = boss.entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: boss.definition.maxHealth
        boss.entity.health = (boss.entity.health + actualMax * 0.04).coerceAtMost(actualMax)

        val amount = dmg(boss, 8.0)
        nearbyTargets(loc, 6.2).forEach { player ->
            player.damage(amount, boss.entity)
            val push = player.location.toVector().subtract(loc.toVector()).setY(0.0)
            if (push.lengthSquared() > 1e-4) {
                player.velocity = player.velocity.add(push.normalize().multiply(1.25).setY(0.4))
            }
        }
    }

    private fun cursedFlameBreath(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val origin = boss.entity.location.clone().add(0.0, 1.6, 0.0)
        val forward = target.location.toVector().subtract(origin.toVector()).setY(0.0)
        val dir = if (forward.lengthSquared() > 1e-4) forward.normalize() else origin.direction.setY(0.0).normalize()
        boss.setPose(RigPose.WINDUP, 22)
        telegraphLine(origin, origin.clone().add(dir.clone().multiply(15.0)), Particle.DRAGON_BREATH, 18)
        origin.world?.playSound(origin, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.3f, 0.8f)

        scheduleBossTask(boss, 20L) {
            val head = boss.entity.location.clone().add(0.0, 1.6, 0.0)
            val world = head.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(head, Sound.ENTITY_BLAZE_SHOOT, 1.5f, 0.65f)

            for (step in 1..15) {
                val point = head.clone().add(dir.clone().multiply(step.toDouble()))
                world.spawnParticle(Particle.DRAGON_BREATH, point, 5, 0.35 + step * 0.08, 0.3, 0.35 + step * 0.08, 0.02)
                if (step % 2 == 0) {
                    world.spawnParticle(Particle.FLAME, point, 3, 0.25 + step * 0.06, 0.2, 0.25 + step * 0.06, 0.02)
                }
            }

            val amount = dmg(boss, if (phaseTwo) 12.5 else 10.0)
            nearbyTargets(head, 15.5).forEach { player ->
                val toPlayer = player.location.toVector().subtract(head.toVector()).setY(0.0)
                if (toPlayer.lengthSquared() > 1e-4 && toPlayer.normalize().dot(dir) >= 0.65) {
                    player.damage(amount, boss.entity)
                    player.fireTicks = maxOf(player.fireTicks, 80)
                    player.addPotionEffect(PotionEffect(PotionEffectType.POISON, 100, 1, false, true, true))
                }
            }
        }
    }

    private fun tailSweep(boss: ActiveBoss, phaseTwo: Boolean) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.WINDUP, 20)
        telegraphRing(origin, 7.2, Particle.SWEEP_ATTACK, 18)
        origin.world?.playSound(origin, Sound.ENTITY_RAVAGER_ROAR, 1.2f, 0.75f)

        scheduleBossTask(boss, 18L) {
            val center = boss.entity.location
            val world = center.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.5f, 0.55f)
            ringParticles(center.clone().add(0.0, 1.0, 0.0), 6.8, Particle.SWEEP_ATTACK, 18)
            ringParticles(center.clone().add(0.0, 0.8, 0.0), 6.8, Particle.CRIT, 26)

            val amount = dmg(boss, if (phaseTwo) 13.0 else 10.5)
            nearbyTargets(center, 7.4).forEach { player ->
                player.damage(amount, boss.entity)
                val push = player.location.toVector().subtract(center.toVector()).setY(0.0)
                if (push.lengthSquared() > 1e-4) {
                    player.velocity = player.velocity.add(push.normalize().multiply(1.45).setY(0.5))
                }
            }
        }
    }

    private fun dragonfireVolley(boss: ActiveBoss, phaseTwo: Boolean) {
        val start = boss.entity.location.clone().add(0.0, 2.0, 0.0)
        val spots = nearbyTargets(start, 32.0)
            .sortedByDescending { it.location.distanceSquared(start) }
            .take(if (phaseTwo) 5 else 3)
            .map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 22)
        start.world?.playSound(start, Sound.ENTITY_ENDER_DRAGON_SHOOT, 1.4f, 0.75f)
        spots.forEach { spot ->
            telegraphLine(start, spot, Particle.FLAME, 12)
            telegraphRing(spot, 3.6, Particle.DRAGON_BREATH, 18)
        }

        scheduleBossTask(boss, 20L) {
            boss.setPose(RigPose.STRIKE, 14)
            val amount = dmg(boss, if (phaseTwo) 13.0 else 10.5)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.playSound(spot, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 1.2f, 0.85f)
                world.spawnParticle(Particle.DRAGON_BREATH, spot.clone().add(0.0, 0.5, 0.0), 26, 1.6, 0.5, 1.6, 0.04)
                world.spawnParticle(Particle.FLAME, spot.clone().add(0.0, 0.4, 0.0), 18, 1.4, 0.3, 1.4, 0.05)
                nearbyTargets(spot, 3.8).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.fireTicks = maxOf(player.fireTicks, 80)
                    player.addPotionEffect(PotionEffect(PotionEffectType.POISON, 80, 1, false, true, true))
                }
            }
        }
    }

    private fun cursedGoldRain(boss: ActiveBoss) {
        val origin = boss.entity.location
        val spots = nearbyTargets(origin, 34.0).take(6).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.ROAR, 28)
        origin.world?.playSound(origin, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 0.55f)
        spots.forEach { spot -> telegraphRing(spot, 3.8, Particle.WAX_ON, 20) }

        val amount = dmg(boss, 12.0)
        scheduleBossTask(boss, 24L) {
            boss.setPose(RigPose.STRIKE, 14)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.playSound(spot, Sound.BLOCK_BELL_USE, 1.1f, 0.7f)
                for (y in 1..5) {
                    world.spawnParticle(
                        Particle.BLOCK,
                        spot.clone().add(0.0, y * 1.4, 0.0),
                        8,
                        1.0,
                        0.4,
                        1.0,
                        0.1,
                        Material.GOLD_BLOCK.createBlockData(),
                    )
                }
                nearbyTargets(spot, 3.9).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 100, 1, false, true, true))
                }
            }
        }
    }

    private fun greedBurst(boss: ActiveBoss) {
        val loc = boss.entity.location
        val targets = nearbyTargets(loc, 30.0).take(5).map { it.location.clone() }
        if (targets.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 26)
        loc.world?.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.4f, 0.6f)
        targets.forEach { spot -> telegraphRing(spot, 3.6, Particle.WAX_ON, 20) }

        val amount = dmg(boss, 11.5)
        scheduleBossTask(boss, 24L) {
            boss.setPose(RigPose.STRIKE, 12)
            targets.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, 1.1f, 1.15f)
                world.spawnParticle(Particle.BLOCK, spot.clone().add(0.0, 0.6, 0.0), 28, 1.3, 0.7, 1.3, 0.15, Material.GOLD_BLOCK.createBlockData())
                world.spawnParticle(Particle.DRAGON_BREATH, spot.clone().add(0.0, 0.7, 0.0), 16, 1.0, 0.5, 1.0, 0.04)

                nearbyTargets(spot, 3.8).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 80, 0, false, true, true))
                }
            }
        }
    }

    private fun venomCoil(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.ROAR, 26)
        telegraphRing(origin, 9.0, Particle.SNEEZE, 30)
        origin.world?.playSound(origin, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.4f, 0.65f)

        val amount = dmg(boss, 10.0)
        scheduleBossTask(boss, 20L) {
            val center = boss.entity.location
            val world = center.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(center, Sound.ENTITY_SPLASH_POTION_BREAK, 1.4f, 0.6f)
            ringParticles(center.clone().add(0.0, 0.8, 0.0), 4.8, Particle.DRAGON_BREATH, 24)
            ringParticles(center.clone().add(0.0, 0.8, 0.0), 8.8, Particle.SNEEZE, 30)

            nearbyTargets(center, 9.2).forEach { player ->
                player.damage(amount, boss.entity)
                player.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 100, 1, false, true, true))
                player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 80, 0, false, true, true))
            }
        }
    }

    private fun glacialStomp(boss: ActiveBoss, phaseTwo: Boolean) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.WINDUP, 24)
        telegraphRing(origin, 7.0, Particle.SNOWFLAKE, 28)
        origin.world?.playSound(origin, Sound.BLOCK_GLASS_BREAK, 1.4f, 0.55f)

        scheduleBossTask(boss, 22L) {
            val center = boss.entity.location
            val world = center.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(center, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.5f, 0.6f)
            world.spawnParticle(Particle.BLOCK, center.clone().add(0.0, 0.5, 0.0), 44, 2.8, 0.5, 2.8, 0.12, Material.BLUE_ICE.createBlockData())
            ringParticles(center.clone().add(0.0, 0.4, 0.0), 6.8, Particle.SNOWFLAKE, 32)

            val amount = dmg(boss, if (phaseTwo) 13.5 else 11.0)
            nearbyTargets(center, 7.2).forEach { player ->
                player.damage(amount, boss.entity)
                player.freezeTicks = maxOf(player.freezeTicks, 180)
                player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 80, 1, false, true, true))
            }
        }
    }

    private fun iceLance(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val start = boss.entity.location.clone().add(0.0, 2.2, 0.0)
        val delta = target.location.clone().add(0.0, 1.0, 0.0).toVector().subtract(start.toVector())
        val dir = if (delta.lengthSquared() > 1e-4) delta.normalize() else start.direction.normalize()
        val end = start.clone().add(dir.clone().multiply(26.0))

        boss.setPose(RigPose.WINDUP, 20)
        telegraphLine(start, end, Particle.SNOWFLAKE, 24)
        start.world?.playSound(start, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.4f, 1.2f)

        scheduleBossTask(boss, 18L) {
            val world = start.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 12)
            world.playSound(start, Sound.ITEM_TRIDENT_THUNDER, 1.1f, 1.4f)

            val hit = hashSetOf<Player>()
            val amount = dmg(boss, if (phaseTwo) 14.0 else 11.5)
            for (step in 1..26) {
                val point = start.clone().add(dir.clone().multiply(step.toDouble()))
                world.spawnParticle(Particle.SNOWFLAKE, point, 4, 0.18, 0.18, 0.18, 0.02)
                if (step % 2 == 0) {
                    world.spawnParticle(Particle.CRIT, point, 2, 0.1, 0.1, 0.1, 0.02)
                }
                nearbyTargets(point, 1.8).forEach { player ->
                    if (hit.add(player)) {
                        player.damage(amount, boss.entity)
                        player.freezeTicks = maxOf(player.freezeTicks, 160)
                    }
                }
            }
        }
    }

    private fun hailstormBarrage(boss: ActiveBoss, phaseTwo: Boolean) {
        val origin = boss.entity.location
        val spots = nearbyTargets(origin, 32.0)
            .sortedByDescending { it.location.distanceSquared(origin) }
            .take(if (phaseTwo) 5 else 3)
            .map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.ROAR, 34)
        origin.world?.playSound(origin, Sound.WEATHER_RAIN_ABOVE, 1.5f, 0.7f)
        spots.forEach { spot -> telegraphRing(spot, 3.8, Particle.SNOWFLAKE, 20) }

        val amount = dmg(boss, if (phaseTwo) 9.5 else 8.0)
        for (wave in 0..2) {
            scheduleBossTask(boss, 18L + wave * 8L) {
                boss.setPose(RigPose.STRIKE, 10)
                spots.forEach { spot ->
                    val world = spot.world ?: return@forEach
                    world.playSound(spot, Sound.BLOCK_GLASS_BREAK, 1.0f, 1.1f)
                    world.spawnParticle(Particle.SNOWFLAKE, spot.clone().add(0.0, 2.2, 0.0), 22, 1.8, 1.2, 1.8, 0.05)
                    world.spawnParticle(Particle.BLOCK, spot.clone().add(0.0, 1.0, 0.0), 12, 1.4, 0.8, 1.4, 0.08, Material.ICE.createBlockData())
                    nearbyTargets(spot, 3.9).forEach { player ->
                        player.damage(amount, boss.entity)
                        player.freezeTicks = maxOf(player.freezeTicks, 180)
                        player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 70, 1, false, true, true))
                    }
                }
            }
        }
    }

    private fun permafrostNova(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.ROAR, 38)
        origin.world?.playSound(origin, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.5f, 0.5f)
        telegraphRing(origin, 6.0, Particle.SNOWFLAKE, 22)
        telegraphRing(origin, 14.0, Particle.SNOWFLAKE, 30)
        telegraphRing(origin, 22.0, Particle.SNOWFLAKE, 38)

        val radii = listOf(5.5, 11.0, 16.5, 22.0)
        val amount = dmg(boss, 12.0)
        radii.forEachIndexed { idx, radius ->
            scheduleBossTask(boss, 18L + idx * 7L) {
                val center = boss.entity.location
                val world = center.world ?: return@scheduleBossTask
                boss.setPose(RigPose.STRIKE, 10)
                world.playSound(center, Sound.BLOCK_GLASS_BREAK, 1.3f, 0.65f + idx * 0.1f)
                ringParticles(center.clone().add(0.0, 0.6, 0.0), radius, Particle.SNOWFLAKE, 34)
                val minR = (radius - 2.6).coerceAtLeast(0.0)
                val maxR = radius + 2.0
                nearbyTargets(center, maxR).forEach { player ->
                    val dist = player.location.distance(center)
                    if (dist >= minR) {
                        player.damage(amount, boss.entity)
                        player.freezeTicks = maxOf(player.freezeTicks, 160)
                    }
                }
            }
        }
    }

    private fun blizzardVortex(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.ROAR, 34)
        origin.world?.playSound(origin, Sound.ITEM_ELYTRA_FLYING, 1.4f, 0.6f)

        val amount = dmg(boss, 11.5)
        for (pulse in 0..2) {
            scheduleBossTask(boss, 8L + pulse * 10L) {
                val center = boss.entity.location
                val world = center.world ?: return@scheduleBossTask
                ringParticles(center.clone().add(0.0, 1.2, 0.0), 12.0 - pulse * 2.8, Particle.SNOWFLAKE, 30)
                val players = nearbyTargets(center, 13.0)
                if (pulse < 2) {
                    world.playSound(center, Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.7f)
                    players.forEach { player ->
                        val pull = center.toVector().subtract(player.location.toVector()).setY(0.0)
                        if (pull.lengthSquared() > 1e-4) {
                            player.velocity = player.velocity.add(pull.normalize().multiply(0.62).setY(0.16))
                        }
                    }
                } else {
                    boss.setPose(RigPose.STRIKE, 14)
                    world.playSound(center, Sound.BLOCK_GLASS_BREAK, 1.5f, 0.5f)
                    world.spawnParticle(Particle.SNOWFLAKE, center.clone().add(0.0, 1.0, 0.0), 42, 2.8, 1.2, 2.8, 0.12)
                    players.filter { it.location.distance(center) <= 7.5 }.forEach { player ->
                        player.damage(amount, boss.entity)
                        player.freezeTicks = maxOf(player.freezeTicks, 160)
                        player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 70, 1, false, true, true))
                    }
                }
            }
        }
    }

    private fun frostPillars(boss: ActiveBoss) {
        val origin = boss.entity.location
        val spots = nearbyTargets(origin, 30.0).take(5).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 26)
        origin.world?.playSound(origin, Sound.BLOCK_GLASS_PLACE, 1.4f, 0.7f)
        spots.forEach { spot -> telegraphRing(spot, 3.5, Particle.SNOWFLAKE, 20) }

        val amount = dmg(boss, 12.0)
        scheduleBossTask(boss, 24L) {
            boss.setPose(RigPose.STRIKE, 12)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.playSound(spot, Sound.BLOCK_GLASS_BREAK, 1.2f, 0.8f)
                for (y in 0..4) {
                    world.spawnParticle(
                        Particle.BLOCK,
                        spot.clone().add(0.0, y * 0.9, 0.0),
                        10,
                        0.45,
                        0.3,
                        0.45,
                        0.05,
                        Material.PACKED_ICE.createBlockData(),
                    )
                }
                nearbyTargets(spot, 3.6).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.velocity = player.velocity.add(Vector(0.0, 0.75, 0.0))
                    player.freezeTicks = maxOf(player.freezeTicks, 160)
                }
            }
        }
    }

    private fun galeDive(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val landing = target.location.clone()
        boss.setPose(RigPose.WINDUP, 20)
        boss.entity.velocity = Vector(0.0, 0.85, 0.0)
        telegraphRing(landing, 5.8, Particle.CLOUD, 26)
        boss.entity.world.playSound(boss.entity.location, Sound.ENTITY_BREEZE_CHARGE, 1.5f, 0.8f)

        scheduleBossTask(boss, 18L) {
            val world = landing.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 14)
            val dash = landing.toVector().subtract(boss.entity.location.toVector())
            if (dash.lengthSquared() > 1e-4) {
                val dist = dash.length().coerceIn(4.0, 28.0)
                boss.entity.velocity = dash.normalize().multiply((dist / 10.0).coerceIn(1.2, 2.3)).setY(-0.35)
            }
            world.playSound(landing, Sound.ENTITY_BREEZE_WIND_BURST, 1.5f, 0.75f)
            world.spawnParticle(Particle.CLOUD, landing.clone().add(0.0, 0.6, 0.0), 36, 2.2, 0.5, 2.2, 0.12)
            world.spawnParticle(Particle.SWEEP_ATTACK, landing.clone().add(0.0, 0.9, 0.0), 6, 1.6, 0.3, 1.6, 0.0)

            val amount = dmg(boss, if (phaseTwo) 13.5 else 11.0)
            nearbyTargets(landing, 6.0).forEach { player ->
                player.damage(amount, boss.entity)
                val push = player.location.toVector().subtract(landing.toVector()).setY(0.0)
                if (push.lengthSquared() > 1e-4) {
                    player.velocity = player.velocity.add(push.normalize().multiply(1.25).setY(0.55))
                }
            }
        }
    }

    private fun razorFeathers(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val start = boss.entity.location.clone().add(0.0, 1.8, 0.0)
        val delta = target.location.clone().add(0.0, 1.0, 0.0).toVector().subtract(start.toVector()).setY(0.0)
        val baseDir = if (delta.lengthSquared() > 1e-4) delta.normalize() else start.direction.setY(0.0).normalize()
        val spreadAngles = listOf(-33.0, -22.0, -11.0, 0.0, 11.0, 22.0, 33.0)

        boss.setPose(RigPose.WINDUP, 20)
        start.world?.playSound(start, Sound.ENTITY_PHANTOM_FLAP, 1.5f, 0.7f)
        spreadAngles.forEach { deg ->
            val rayDir = rotateY(baseDir, Math.toRadians(deg))
            telegraphLine(start, start.clone().add(rayDir.multiply(24.0)), Particle.CLOUD, 10)
        }

        scheduleBossTask(boss, 18L) {
            val origin = boss.entity.location.clone().add(0.0, 1.8, 0.0)
            val world = origin.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 12)
            world.playSound(origin, Sound.ENTITY_ARROW_SHOOT, 1.5f, 0.7f)

            val hit = hashSetOf<Player>()
            val amount = dmg(boss, if (phaseTwo) 12.0 else 9.5)
            spreadAngles.forEach { deg ->
                val rayDir = rotateY(baseDir, Math.toRadians(deg))
                for (step in 1..24) {
                    val point = origin.clone().add(rayDir.clone().multiply(step.toDouble()))
                    if (step % 2 == 0) {
                        world.spawnParticle(Particle.CRIT, point, 2, 0.1, 0.1, 0.1, 0.02)
                    }
                    nearbyTargets(point, 1.6).forEach { player ->
                        if (hit.add(player)) {
                            player.damage(amount, boss.entity)
                        }
                    }
                }
            }
        }
    }

    private fun galeTornado(boss: ActiveBoss, target: Player, phaseTwo: Boolean) {
        val origin = boss.entity.location.clone()
        val delta = target.location.toVector().subtract(origin.toVector()).setY(0.0)
        val dir = if (delta.lengthSquared() > 1e-4) delta.normalize() else origin.direction.setY(0.0).normalize()

        boss.setPose(RigPose.WINDUP, 20)
        telegraphLine(origin.clone().add(0.0, 0.8, 0.0), origin.clone().add(dir.clone().multiply(28.0)).add(0.0, 0.8, 0.0), Particle.CLOUD, 18)
        origin.world?.playSound(origin, Sound.ENTITY_BREEZE_INHALE, 1.5f, 0.75f)

        val amount = dmg(boss, if (phaseTwo) 12.0 else 9.5)
        for (step in 0..6) {
            scheduleBossTask(boss, 18L + step * 4L) {
                val world = origin.world ?: return@scheduleBossTask
                boss.setPose(RigPose.STRIKE, 8)
                val center = origin.clone().add(dir.clone().multiply(4.0 + step * 4.0))
                world.playSound(center, Sound.ENTITY_BREEZE_WIND_BURST, 1.1f, 0.9f)
                ringParticles(center.clone().add(0.0, 0.8, 0.0), 2.4, Particle.CLOUD, 14)
                ringParticles(center.clone().add(0.0, 2.2, 0.0), 3.0, Particle.CLOUD, 14)
                nearbyTargets(center, 3.6).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.velocity = player.velocity.add(Vector(0.0, 0.75, 0.0))
                    player.addPotionEffect(PotionEffect(PotionEffectType.LEVITATION, 25, 0, false, true, true))
                }
            }
        }
    }

    private fun stormSnipe(boss: ActiveBoss) {
        val start = boss.entity.location.clone().add(0.0, 2.2, 0.0)
        val targets = nearbyTargets(start, 36.0)
            .sortedByDescending { it.location.distanceSquared(start) }
            .take(3)
        if (targets.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 26)
        start.world?.playSound(start, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.2f, 1.4f)
        val spots = targets.map { t ->
            val loc = t.location.clone()
            telegraphLine(start, loc.clone().add(0.0, 1.0, 0.0), Particle.ELECTRIC_SPARK, 18)
            telegraphRing(loc, 3.0, Particle.ELECTRIC_SPARK, 18)
            loc
        }

        val amount = dmg(boss, 14.5)
        scheduleBossTask(boss, 24L) {
            boss.setPose(RigPose.STRIKE, 14)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.strikeLightningEffect(spot)
                world.spawnParticle(Particle.ELECTRIC_SPARK, spot.clone().add(0.0, 1.0, 0.0), 30, 1.2, 1.2, 1.2, 0.12)
                nearbyTargets(spot, 3.2).forEach { player ->
                    player.damage(amount, boss.entity)
                    player.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, 40, 0, false, true, true))
                }
            }
        }
    }

    private fun tempestCyclone(boss: ActiveBoss) {
        val origin = boss.entity.location.clone()
        boss.setPose(RigPose.ROAR, 28)
        telegraphRing(origin, 9.0, Particle.CLOUD, 30)
        origin.world?.playSound(origin, Sound.ENTITY_BREEZE_INHALE, 1.5f, 0.7f)

        val amount = dmg(boss, 10.0)
        scheduleBossTask(boss, 20L) {
            val center = boss.entity.location
            val world = center.world ?: return@scheduleBossTask
            boss.setPose(RigPose.STRIKE, 14)
            world.playSound(center, Sound.ENTITY_BREEZE_WIND_BURST, 1.6f, 0.6f)
            ringParticles(center.clone().add(0.0, 1.0, 0.0), 4.8, Particle.CLOUD, 24)
            ringParticles(center.clone().add(0.0, 2.4, 0.0), 8.6, Particle.CLOUD, 30)

            nearbyTargets(center, 9.2).forEach { player ->
                player.damage(amount, boss.entity)
                player.velocity = player.velocity.add(Vector(0.0, 0.9, 0.0))
                player.addPotionEffect(PotionEffect(PotionEffectType.LEVITATION, 32, 0, false, true, true))
            }
        }
    }

    private fun skyfall(boss: ActiveBoss) {
        val origin = boss.entity.location
        val spots = nearbyTargets(origin, 34.0).take(6).map { it.location.clone() }
        if (spots.isEmpty()) return

        boss.setPose(RigPose.WINDUP, 28)
        origin.world?.playSound(origin, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.1f, 1.3f)
        spots.forEach { spot -> telegraphRing(spot, 3.6, Particle.ELECTRIC_SPARK, 22) }

        val amount = dmg(boss, 13.0)
        scheduleBossTask(boss, 26L) {
            boss.setPose(RigPose.STRIKE, 14)
            spots.forEach { spot ->
                val world = spot.world ?: return@forEach
                world.strikeLightningEffect(spot)
                world.spawnParticle(Particle.ELECTRIC_SPARK, spot.clone().add(0.0, 1.0, 0.0), 28, 1.2, 1.2, 1.2, 0.1)
                nearbyTargets(spot, 3.8).forEach { player ->
                    player.damage(amount, boss.entity)
                }
            }
        }
    }

    private fun pickDistinctTargets(center: Location, radius: Double, count: Int, primary: Player): List<Player> {
        val list = nearbyTargets(center, radius).sortedByDescending { it.location.distanceSquared(center) }
        val result = linkedSetOf<Player>()
        if (isValidTarget(primary) && primary.world == center.world && primary.location.distanceSquared(center) <= radius * radius) {
            result += primary
        }
        for (p in list) {
            if (result.size >= count) break
            result += p
        }
        return result.toList()
    }

    private fun scheduleBossTask(boss: ActiveBoss, delayTicks: Long, action: () -> Unit) {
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

    private fun nearbyTargets(center: Location, radius: Double): List<Player> {
        val world = center.world ?: return emptyList()
        val maxDistSq = radius * radius
        return world.players.filter { player ->
            isValidTarget(player) && player.location.distanceSquared(center) <= maxDistSq
        }
    }

    private fun isValidTarget(player: Player): Boolean =
        player.isValid &&
            !player.isDead &&
            player.gameMode != GameMode.CREATIVE &&
            player.gameMode != GameMode.SPECTATOR

    private fun telegraphRing(center: Location, radius: Double, particle: Particle, points: Int) {
        ringParticles(center.clone().add(0.0, 0.25, 0.0), radius, particle, points)
    }

    private fun ringParticles(center: Location, radius: Double, particle: Particle, points: Int, data: Any? = null) {
        val world = center.world ?: return
        for (i in 0 until points) {
            val angle = (2.0 * PI * i) / points
            val x = center.x + cos(angle) * radius
            val z = center.z + sin(angle) * radius
            if (data != null) {
                world.spawnParticle(particle, x, center.y, z, 1, 0.05, 0.05, 0.05, 0.0, data)
            } else {
                world.spawnParticle(particle, x, center.y, z, 1, 0.05, 0.05, 0.05, 0.0)
            }
        }
    }

    private fun telegraphLine(from: Location, to: Location, particle: Particle, steps: Int) {
        val world = from.world ?: return
        val delta = to.toVector().subtract(from.toVector())
        for (i in 1..steps) {
            val fraction = i.toDouble() / steps
            val point = from.clone().add(delta.clone().multiply(fraction))
            world.spawnParticle(particle, point, 1, 0.05, 0.05, 0.05, 0.0)
        }
    }

    private fun rotateY(vec: Vector, radians: Double): Vector {
        val c = cos(radians)
        val s = sin(radians)
        return Vector(vec.x * c - vec.z * s, vec.y, vec.x * s + vec.z * c)
    }
}
