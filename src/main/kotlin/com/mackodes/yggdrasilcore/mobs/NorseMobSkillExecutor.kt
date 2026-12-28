package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.World
import org.bukkit.attribute.Attribute
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Arrow
import org.bukkit.entity.Player
import org.bukkit.entity.SmallFireball
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class NorseMobSkillExecutor(
    private val plugin: Plugin,
    private val registry: MobRegistry,
    private val keys: PluginKeys,
    private val onNameplateDirty: (ActiveNorseMob) -> Unit,
) {
    fun tryCastSkill(
        elite: ActiveNorseMob,
        skill: NorseMobSkill,
        target: Player,
        settings: MobSettings,
    ): Boolean {
        val entity = elite.entity
        val distSq = target.location.distanceSquared(entity.location)
        val maxHp = entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: elite.definition.baseHealth
        val hpRatio = entity.health / maxHp.coerceAtLeast(1.0)

        return when (skill) {
            NorseMobSkill.GRAVE_CLEAVE -> if (distSq <= 25.0) {
                castGraveCleave(elite, settings)
                true
            } else false

            NorseMobSkill.SEPULCHRAL_LEAP -> if (distSq in 25.0..196.0) {
                castSepulchralLeap(elite, target, settings)
                true
            } else false

            NorseMobSkill.CHILLING_VOLLEY -> if (distSq in 16.0..400.0) {
                castChillingVolley(elite, target, settings)
                true
            } else false

            NorseMobSkill.GLACIAL_SHATTER -> if (distSq <= 30.25) {
                castGlacialShatter(elite, settings)
                true
            } else false

            NorseMobSkill.TIDAL_PULL -> if (distSq in 25.0..225.0) {
                castTidalPull(elite, target)
                true
            } else false

            NorseMobSkill.RIPTIDE_SURGE -> if (distSq in 9.0..169.0) {
                castRiptideSurge(elite, target, settings)
                true
            } else false

            NorseMobSkill.WYRD_HEX -> if (distSq <= 289.0) {
                castWyrdHex(elite, target, settings)
                true
            } else false

            NorseMobSkill.SEIDR_WARD -> if (distSq <= 36.0 || hpRatio <= 0.75) {
                castSeidrWard(elite, target, settings)
                true
            } else false

            NorseMobSkill.VALHALLA_RUSH -> if (distSq in 16.0..256.0) {
                castValhallaRush(elite, target, settings)
                true
            } else false

            NorseMobSkill.WARCRY_BERSERK -> if (distSq <= 144.0) {
                castWarcryBerserk(elite, settings)
                true
            } else false

            NorseMobSkill.SOUL_SIPHON -> if (distSq <= 49.0) {
                castSoulSiphon(elite, settings)
                true
            } else false

            NorseMobSkill.SHADOW_STEP -> if (distSq in 36.0..256.0) {
                castShadowStep(elite, target, settings)
                true
            } else false

            NorseMobSkill.EMBER_NOVA -> if (distSq <= 64.0) {
                castEmberNova(elite, settings)
                true
            } else false

            NorseMobSkill.MAGMA_BARRAGE -> if (distSq in 25.0..361.0) {
                castMagmaBarrage(elite, target, settings)
                true
            } else false

            NorseMobSkill.VALKYRIE_DIVE -> if (distSq in 25.0..400.0) {
                castValkyrieDive(elite, target, settings)
                true
            } else false

            NorseMobSkill.STORM_SPEAR_WAVE -> if (distSq in 16.0..256.0) {
                castStormSpearWave(elite, target, settings)
                true
            } else false

            NorseMobSkill.NONE -> false
        }
    }

    fun triggerEnrage(elite: ActiveNorseMob, settings: MobSettings) {
        if (elite.enraged) return
        val entity = elite.entity
        if (!entity.isValid || entity.isDead) return

        elite.enraged = true
        entity.persistentDataContainer.set(keys.norseMobEnraged, PersistentDataType.BYTE, 1)
        entity.getAttribute(Attribute.ATTACK_DAMAGE)?.let { attr ->
            attr.baseValue = attr.baseValue * settings.enrageDamageMultiplier
        }
        entity.getAttribute(Attribute.MOVEMENT_SPEED)?.let { attr ->
            attr.baseValue = (attr.baseValue + settings.enrageSpeedBonus).coerceAtMost(0.50)
        }
        if (settings.enrageResistanceTicks > 0) {
            entity.addPotionEffect(
                PotionEffect(
                    PotionEffectType.RESISTANCE,
                    settings.enrageResistanceTicks,
                    settings.enrageResistanceAmplifier,
                    false,
                    true,
                    true,
                ),
            )
        }

        val center = entity.location
        val world = center.world ?: return
        val radius = elite.definition.enrageRoarRadius
        ringParticles(center.clone().add(0.0, 0.4, 0.0), radius.coerceAtLeast(2.0), Particle.FLAME, 14)
        world.playSound(center, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.9f, 0.8f)

        if (radius > 0.0) {
            val radiusSq = radius * radius
            nearbyValidPlayers(world, center, radiusSq).forEach { player ->
                val push = player.location.toVector().subtract(center.toVector()).setY(0.0)
                if (push.lengthSquared() > 1e-4) {
                    player.velocity = player.velocity.add(push.normalize().multiply(0.85).setY(0.35))
                }
            }
        }
        onNameplateDirty(elite)
    }

    fun applyPassiveOnHit(elite: ActiveNorseMob, victim: Player) {
        val now = System.currentTimeMillis()
        if (now < elite.nextPassiveHitMillis) return

        val applied = when (elite.definition.skill) {
            NorseMobSkill.GRAVE_CLEAVE -> {
                victim.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 50, 0, false, true, true))
                true
            }
            NorseMobSkill.CHILLING_VOLLEY -> {
                victim.freezeTicks = maxOf(victim.freezeTicks, 80)
                true
            }
            NorseMobSkill.TIDAL_PULL -> {
                victim.addPotionEffect(PotionEffect(PotionEffectType.MINING_FATIGUE, 50, 0, false, true, true))
                true
            }
            NorseMobSkill.SOUL_SIPHON -> {
                victim.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 60, 0, false, true, true))
                true
            }
            else -> false
        }
        if (applied) {
            elite.nextPassiveHitMillis = now + registry.settings.passiveOnHitCooldownMs
        }
    }

    private fun castGraveCleave(elite: ActiveNorseMob, settings: MobSettings) {
        val origin = elite.entity.location
        val world = origin.world ?: return
        ringParticles(origin.clone().add(0.0, 0.35, 0.0), 4.0, Particle.SMOKE, 12)
        world.playSound(origin, Sound.ENTITY_WITHER_BREAK_BLOCK, 0.7f, 0.6f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val center = elite.entity.location
            val w = center.world ?: return@Runnable
            w.spawnParticle(Particle.SWEEP_ATTACK, center.clone().add(0.0, 1.0, 0.0), 4, 1.2, 0.3, 1.2, 0.0)
            ringParticles(center.clone().add(0.0, 0.6, 0.0), 4.0, Particle.CRIT, 12)
            w.playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.6f)
            val dmg = skillDmg(elite, 1.10, settings)
            nearbyValidPlayers(w, center, 16.0).forEach { player ->
                player.damage(dmg, elite.entity)
                disableShield(player, 70)
                player.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 80, 0, false, true, true))
            }
        }, 17L)
    }

    private fun castSepulchralLeap(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val entity = elite.entity
        val targetSpot = target.location.clone()
        val leap = targetSpot.toVector().subtract(entity.location.toVector())
        if (leap.lengthSquared() > 1e-4) {
            entity.velocity = leap.normalize().multiply(1.15).setY(0.50)
        }
        ringParticles(targetSpot.clone().add(0.0, 0.25, 0.0), 3.2, Particle.SMOKE, 12)
        entity.world.playSound(entity.location, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.8f, 0.7f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val center = entity.location
            val w = center.world ?: return@Runnable
            ringParticles(center.clone().add(0.0, 0.35, 0.0), 3.2, Particle.CRIT, 12)
            w.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 0.8f)
            val dmg = skillDmg(elite, 1.05, settings)
            nearbyValidPlayers(w, center, 10.24).forEach { player ->
                player.damage(dmg, entity)
                player.velocity = player.velocity.add(Vector(0.0, 0.42, 0.0))
            }
        }, 15L)
    }

    private fun castChillingVolley(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val entity = elite.entity
        val eye = entity.eyeLocation
        val targetEye = target.eyeLocation
        val baseDir = targetEye.toVector().subtract(eye.toVector())
        if (baseDir.lengthSquared() < 1e-4) return
        baseDir.normalize()

        val dmg = skillDmg(elite, 0.90, settings)
        val angles = doubleArrayOf(-10.0, 0.0, 10.0)
        entity.world.playSound(eye, Sound.ENTITY_SKELETON_SHOOT, 1.0f, 0.75f)
        entity.world.spawnParticle(Particle.SNOWFLAKE, eye, 8, 0.3, 0.3, 0.3, 0.03)

        for (deg in angles) {
            val dir = rotateY(baseDir.clone(), Math.toRadians(deg)).multiply(1.65)
            entity.launchProjectile(Arrow::class.java, dir) { arrow ->
                arrow.pickupStatus = AbstractArrow.PickupStatus.DISALLOWED
                arrow.isCritical = elite.enraged
                arrow.damage = dmg * 0.5
                arrow.persistentDataContainer.set(keys.norseMobProjectileSkill, PersistentDataType.STRING, "CHILLING_VOLLEY")
                arrow.persistentDataContainer.set(keys.norseMobProjectileDamage, PersistentDataType.DOUBLE, dmg)
            }
        }
    }

    private fun castGlacialShatter(elite: ActiveNorseMob, settings: MobSettings) {
        val origin = elite.entity.location
        val world = origin.world ?: return
        ringParticles(origin.clone().add(0.0, 0.35, 0.0), 4.5, Particle.SNOWFLAKE, 14)
        world.playSound(origin, Sound.BLOCK_GLASS_PLACE, 1.0f, 0.65f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val center = elite.entity.location
            val w = center.world ?: return@Runnable
            ringParticles(center.clone().add(0.0, 0.6, 0.0), 4.5, Particle.SNOWFLAKE, 14)
            w.playSound(center, Sound.BLOCK_GLASS_BREAK, 1.1f, 0.7f)
            val dmg = skillDmg(elite, 1.0, settings)
            nearbyValidPlayers(w, center, 20.25).forEach { player ->
                player.damage(dmg, elite.entity)
                applyDebuff(player, PotionEffectType.SLOWNESS, 60, 2, settings)
                player.freezeTicks = maxOf(player.freezeTicks, 180)
                val push = player.location.toVector().subtract(center.toVector()).setY(0.0)
                if (push.lengthSquared() > 1e-4) {
                    player.velocity = player.velocity.add(push.normalize().multiply(0.75).setY(0.25))
                }
            }
        }, 17L)
    }

    private fun castTidalPull(elite: ActiveNorseMob, target: Player) {
        val entity = elite.entity
        val world = target.world
        val targetCenter = target.location
        ringParticles(targetCenter.clone().add(0.0, 0.4, 0.0), 2.8, Particle.SPLASH, 12)
        world.playSound(targetCenter, Sound.ENTITY_DROWNED_SHOOT, 1.0f, 0.75f)

        nearbyValidPlayers(world, targetCenter, 7.84).forEach { player ->
            val pull = entity.location.toVector().subtract(player.location.toVector()).setY(0.0)
            if (pull.lengthSquared() > 1e-4) {
                player.velocity = player.velocity.add(pull.normalize().multiply(0.90).setY(0.28))
            }
            player.addPotionEffect(PotionEffect(PotionEffectType.MINING_FATIGUE, 80, 0, false, true, true))
            player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 40, 0, false, true, true))
        }
    }

    private fun castRiptideSurge(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val entity = elite.entity
        val dir = target.location.toVector().subtract(entity.location.toVector()).setY(0.0)
        if (dir.lengthSquared() > 1e-4) {
            entity.velocity = dir.normalize().multiply(1.30).setY(0.30)
        }
        ringParticles(entity.location.clone().add(0.0, 0.4, 0.0), 4.2, Particle.SPLASH, 12)
        entity.world.playSound(entity.location, Sound.ITEM_TRIDENT_RIPTIDE_2, 1.0f, 0.9f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val center = entity.location
            val w = center.world ?: return@Runnable
            ringParticles(center.clone().add(0.0, 0.6, 0.0), 4.2, Particle.SPLASH, 14)
            w.playSound(center, Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, 1.0f, 0.85f)
            val dmg = skillDmg(elite, 1.10, settings)
            nearbyValidPlayers(w, center, 17.64).forEach { player ->
                player.damage(dmg, entity)
                player.velocity = player.velocity.add(Vector(0.0, 0.45, 0.0))
            }
        }, 16L)
    }

    private fun castWyrdHex(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val spot = target.location.clone()
        val world = spot.world ?: return
        ringParticles(spot.clone().add(0.0, 0.25, 0.0), 3.5, Particle.WITCH, 14)
        world.playSound(spot, Sound.ENTITY_WITCH_AMBIENT, 1.0f, 0.65f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val w = spot.world ?: return@Runnable
            ringParticles(spot.clone().add(0.0, 0.5, 0.0), 3.5, Particle.DRAGON_BREATH, 14)
            w.playSound(spot, Sound.ENTITY_SPLASH_POTION_BREAK, 1.0f, 0.65f)
            val dmg = skillDmg(elite, 1.0, settings)
            nearbyValidPlayers(w, spot, 12.25).forEach { player ->
                player.damage(dmg, elite.entity)
                player.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, 50, 0, false, true, true))
                applyDebuff(player, PotionEffectType.POISON, 80, 1, settings)
                player.addPotionEffect(PotionEffect(PotionEffectType.DARKNESS, 60, 0, false, true, true))
            }
        }, 18L)
    }

    private fun castSeidrWard(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val entity = elite.entity
        val oldLoc = entity.location.clone()
        val world = oldLoc.world ?: return

        val awayDir = oldLoc.toVector().subtract(target.location.toVector()).setY(0.0)
        val normalizedAway = if (awayDir.lengthSquared() > 1e-4) awayDir.normalize() else Vector(1.0, 0.0, 0.0)
        val safeSpot = findSafeLocation(oldLoc, normalizedAway, 5.0, 8.0)

        ringParticles(oldLoc.clone().add(0.0, 0.4, 0.0), 3.5, Particle.WITCH, 12)
        world.playSound(oldLoc, Sound.ENTITY_ENDERMAN_TELEPORT, 0.9f, 1.2f)

        nearbyValidPlayers(world, oldLoc, 12.25).forEach { player ->
            applyDebuff(player, PotionEffectType.SLOWNESS, 60, 1, settings)
            player.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 60, 0, false, true, true))
        }

        if (safeSpot != null) {
            entity.teleport(safeSpot)
            world.spawnParticle(Particle.WITCH, safeSpot.clone().add(0.0, 1.0, 0.0), 10, 0.4, 0.6, 0.4, 0.02)
        }

        if (settings.seidrWardHealPercent > 0.0) {
            val maxHp = entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: elite.definition.baseHealth
            val newHp = (entity.health + maxHp * settings.seidrWardHealPercent).coerceAtMost(maxHp)
            if (newHp > entity.health) {
                entity.health = newHp
                onNameplateDirty(elite)
            }
        }
    }

    private fun castValhallaRush(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val entity = elite.entity
        ringParticles(entity.location.clone().add(0.0, 0.4, 0.0), 3.0, Particle.CRIT, 12)
        entity.world.playSound(entity.location, Sound.ENTITY_VINDICATOR_CELEBRATE, 1.0f, 0.8f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            if (target.isValid && !target.isDead && target.world == entity.world) {
                val dir = target.location.toVector().subtract(entity.location.toVector()).setY(0.0)
                if (dir.lengthSquared() > 1e-4) {
                    entity.velocity = dir.normalize().multiply(1.45).setY(0.28)
                }
            }
            entity.world.playSound(entity.location, Sound.ENTITY_RAVAGER_ROAR, 0.7f, 1.25f)

            plugin.server.scheduler.runTaskLater(plugin, Runnable {
                if (!isAlive(elite)) return@Runnable
                val center = entity.location
                val w = center.world ?: return@Runnable
                ringParticles(center.clone().add(0.0, 0.5, 0.0), 3.5, Particle.CRIT, 12)
                w.playSound(center, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.1f, 0.75f)
                val dmg = skillDmg(elite, 1.25, settings)
                nearbyValidPlayers(w, center, 12.25).forEach { player ->
                    player.damage(dmg, entity)
                    disableShield(player, 80)
                    val push = player.location.toVector().subtract(center.toVector()).setY(0.0)
                    if (push.lengthSquared() > 1e-4) {
                        player.velocity = player.velocity.add(push.normalize().multiply(0.95).setY(0.32))
                    }
                }
            }, 15L)
        }, 15L)
    }

    private fun castWarcryBerserk(elite: ActiveNorseMob, settings: MobSettings) {
        val entity = elite.entity
        val center = entity.location
        val world = center.world ?: return
        val duration = settings.warcryBuffDurationTicks
        val speedAmp = minOf(1, settings.skillDebuffMaxAmplifier).coerceAtLeast(0)
        entity.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, speedAmp, false, true, true))
        entity.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 0, false, true, true))
        if (settings.warcryGrantResistance) {
            entity.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 0, false, true, true))
        }
        ringParticles(center.clone().add(0.0, 0.5, 0.0), 6.0, Particle.CRIT, 14)
        world.playSound(center, Sound.ENTITY_RAVAGER_ROAR, 0.85f, 1.1f)

        nearbyValidPlayers(world, center, 36.0).forEach { player ->
            player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 50, 0, false, true, true))
        }
    }

    private fun castSoulSiphon(elite: ActiveNorseMob, settings: MobSettings) {
        val origin = elite.entity.location
        val world = origin.world ?: return
        ringParticles(origin.clone().add(0.0, 0.35, 0.0), 6.5, Particle.SOUL, 14)
        world.playSound(origin, Sound.PARTICLE_SOUL_ESCAPE, 1.1f, 0.65f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val center = elite.entity.location
            val w = center.world ?: return@Runnable
            ringParticles(center.clone().add(0.0, 0.7, 0.0), 6.5, Particle.SOUL, 14)
            w.playSound(center, Sound.ENTITY_WITHER_SHOOT, 0.8f, 0.7f)
            val dmg = skillDmg(elite, 1.0, settings)
            var hits = 0
            nearbyValidPlayers(w, center, 42.25).forEach { player ->
                player.damage(dmg, elite.entity)
                applyDebuff(player, PotionEffectType.WITHER, 80, 1, settings)
                player.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 60, 0, false, true, true))
                hits++
            }
            if (hits > 0 && settings.soulSiphonHealPercent > 0.0 && settings.soulSiphonMaxHealPercent > 0.0) {
                val maxHp = elite.entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: elite.definition.baseHealth
                val heal = (maxHp * settings.soulSiphonHealPercent * hits)
                    .coerceAtMost(maxHp * settings.soulSiphonMaxHealPercent)
                elite.entity.health = (elite.entity.health + heal).coerceAtMost(maxHp)
                onNameplateDirty(elite)
            }
        }, 17L)
    }

    private fun castShadowStep(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val entity = elite.entity
        val behindDir = target.location.direction.setY(0.0).let {
            if (it.lengthSquared() > 1e-4) it.normalize().multiply(-1.0) else Vector(0.0, 0.0, 1.0)
        }
        val anchor = target.location.clone()
        val world = anchor.world ?: return
        val dest = findSafeLocation(anchor, behindDir, 1.8, 3.0) ?: return

        world.spawnParticle(Particle.LARGE_SMOKE, dest.clone().add(0.0, 0.9, 0.0), 10, 0.4, 0.5, 0.4, 0.02)
        world.playSound(dest, Sound.ENTITY_ENDERMAN_AMBIENT, 0.9f, 0.6f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val finalWorld = dest.world ?: return@Runnable
            entity.teleport(dest)
            finalWorld.spawnParticle(Particle.SOUL, dest.clone().add(0.0, 1.0, 0.0), 10, 0.5, 0.5, 0.5, 0.04)
            finalWorld.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.7f)
            val dmg = skillDmg(elite, 1.15, settings)
            nearbyValidPlayers(finalWorld, dest, 7.84).forEach { player ->
                player.damage(dmg, entity)
                player.addPotionEffect(PotionEffect(PotionEffectType.DARKNESS, 50, 0, false, true, true))
            }
        }, 11L)
    }

    private fun castEmberNova(elite: ActiveNorseMob, settings: MobSettings) {
        val origin = elite.entity.location
        val world = origin.world ?: return
        ringParticles(origin.clone().add(0.0, 0.35, 0.0), 5.0, Particle.FLAME, 14)
        world.playSound(origin, Sound.ENTITY_BLAZE_AMBIENT, 1.0f, 0.6f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val center = elite.entity.location
            val w = center.world ?: return@Runnable
            ringParticles(center.clone().add(0.0, 0.7, 0.0), 5.0, Particle.FLAME, 14)
            w.playSound(center, Sound.ENTITY_BLAZE_SHOOT, 1.1f, 0.65f)
            val dmg = skillDmg(elite, 1.20, settings)
            nearbyValidPlayers(w, center, 25.0).forEach { player ->
                player.damage(dmg, elite.entity)
                player.fireTicks = maxOf(player.fireTicks, 100)
                val push = player.location.toVector().subtract(center.toVector()).setY(0.0)
                if (push.lengthSquared() > 1e-4) {
                    player.velocity = player.velocity.add(push.normalize().multiply(0.85).setY(0.30))
                }
            }
        }, 18L)
    }

    private fun castMagmaBarrage(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val dmg = skillDmg(elite, 0.85, settings)
        repeat(3) { shot ->
            plugin.server.scheduler.runTaskLater(plugin, Runnable {
                if (!isAlive(elite)) return@Runnable
                val entity = elite.entity
                val eye = entity.eyeLocation
                val aimPoint = if (target.isValid && !target.isDead && target.world == entity.world) {
                    target.eyeLocation
                } else {
                    eye.clone().add(eye.direction.multiply(8.0))
                }
                val dir = aimPoint.toVector().subtract(eye.toVector())
                if (dir.lengthSquared() < 1e-4) return@Runnable
                val velocity = dir.normalize().multiply(1.1)
                entity.world.playSound(eye, Sound.ENTITY_BLAZE_SHOOT, 0.9f, 0.85f + shot * 0.08f)
                entity.launchProjectile(SmallFireball::class.java, velocity) { fb ->
                    fb.yield = 0f
                    fb.setIsIncendiary(false)
                    fb.persistentDataContainer.set(keys.norseMobProjectileSkill, PersistentDataType.STRING, "MAGMA_BARRAGE")
                    fb.persistentDataContainer.set(keys.norseMobProjectileDamage, PersistentDataType.DOUBLE, dmg)
                }
            }, (shot * 5).toLong())
        }
    }

    private fun castValhallaDiveTelegraph(spot: Location) {
        ringParticles(spot.clone().add(0.0, 0.3, 0.0), 4.8, Particle.ELECTRIC_SPARK, 14)
    }

    private fun castValkyrieDive(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val entity = elite.entity
        val spot = target.location.clone()
        val leap = spot.toVector().subtract(entity.location.toVector())
        if (leap.lengthSquared() > 1e-4) {
            entity.velocity = leap.normalize().multiply(1.35).setY(0.55)
        }
        castValhallaDiveTelegraph(spot)
        entity.world.playSound(entity.location, Sound.ENTITY_PHANTOM_FLAP, 1.2f, 0.85f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val world = spot.world ?: return@Runnable
            world.strikeLightningEffect(spot)
            world.spawnParticle(Particle.ELECTRIC_SPARK, spot.clone().add(0.0, 0.8, 0.0), 14, 1.4, 0.7, 1.4, 0.08)
            val dmg = skillDmg(elite, 1.25, settings)
            nearbyValidPlayers(world, spot, 23.04).forEach { player ->
                player.damage(dmg, entity)
                disableShield(player, 60)
                player.velocity = player.velocity.add(Vector(0.0, 0.48, 0.0))
            }
        }, 17L)
    }

    private fun castStormSpearWave(elite: ActiveNorseMob, target: Player, settings: MobSettings) {
        val origin = elite.entity.location.clone()
        val world = origin.world ?: return
        val dir = target.location.toVector().subtract(origin.toVector()).setY(0.0)
        if (dir.lengthSquared() < 1e-4) return
        val unit = dir.normalize()

        val offsets = doubleArrayOf(4.5, 9.0, 13.5)
        val nodes = offsets.map { dist ->
            origin.clone().add(unit.clone().multiply(dist))
        }
        nodes.forEach { node ->
            ringParticles(node.clone().add(0.0, 0.3, 0.0), 2.4, Particle.ELECTRIC_SPARK, 10)
        }
        world.playSound(origin, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.85f, 1.4f)

        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!isAlive(elite)) return@Runnable
            val dmg = skillDmg(elite, 1.10, settings)
            val hitPlayers = HashSet<java.util.UUID>()
            nodes.forEach { node ->
                val w = node.world ?: return@forEach
                w.strikeLightningEffect(node)
                nearbyValidPlayers(w, node, 5.76).forEach { player ->
                    if (!hitPlayers.add(player.uniqueId)) return@forEach
                    player.damage(dmg, elite.entity)
                    player.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, 80, 0, false, true, true))
                    applyDebuff(player, PotionEffectType.SLOWNESS, 50, 1, settings)
                }
            }
        }, 16L)
    }

    private fun applyDebuff(
        player: Player,
        type: PotionEffectType,
        ticks: Int,
        baseAmplifier: Int,
        settings: MobSettings,
    ) {
        val amp = baseAmplifier.coerceAtMost(settings.skillDebuffMaxAmplifier).coerceAtLeast(0)
        player.addPotionEffect(PotionEffect(type, ticks, amp, false, true, true))
    }

    private fun skillDmg(elite: ActiveNorseMob, skillMult: Double, settings: MobSettings): Double =
        MobScalingFormula.effectiveSkillDamage(
            baseDamage = elite.definition.baseDamage,
            skillMultiplier = elite.definition.skillDamageMultiplier * skillMult,
            level = elite.level,
            enraged = elite.enraged,
            settings = settings,
        )

    private fun disableShield(player: Player, ticks: Int) {
        if (player.isBlocking) {
            player.setCooldown(Material.SHIELD, ticks)
        }
    }

    private fun findSafeLocation(origin: Location, preferredDir: Vector, minDist: Double, maxDist: Double): Location? {
        val world = origin.world ?: return null
        val yawOffsets = doubleArrayOf(0.0, 35.0, -35.0, 70.0, -70.0, 110.0)
        val midDist = (minDist + maxDist) * 0.5
        for (deg in yawOffsets) {
            val dir = rotateY(preferredDir.clone(), Math.toRadians(deg)).normalize()
            val candidate = origin.clone().add(dir.multiply(midDist))
            for (dy in 2 downTo -2) {
                val base = candidate.clone().add(0.0, dy.toDouble(), 0.0)
                val ground = base.clone().add(0.0, -1.0, 0.0).block
                val feet = base.block
                val head = base.clone().add(0.0, 1.0, 0.0).block
                if (!ground.isPassable && !ground.isLiquid &&
                    feet.isPassable && !feet.isLiquid &&
                    head.isPassable && !head.isLiquid
                ) {
                    return Location(world, base.blockX + 0.5, base.blockY.toDouble(), base.blockZ + 0.5, origin.yaw, origin.pitch)
                }
            }
        }
        return null
    }

    private fun rotateY(vec: Vector, radians: Double): Vector {
        val c = cos(radians)
        val s = sin(radians)
        val x = vec.x * c - vec.z * s
        val z = vec.x * s + vec.z * c
        return vec.setX(x).setZ(z)
    }

    private fun nearbyValidPlayers(world: World, center: Location, radiusSq: Double): List<Player> {
        val result = ArrayList<Player>(2)
        for (player in world.players) {
            if (!isValidTarget(player)) continue
            if (player.location.distanceSquared(center) <= radiusSq) {
                result.add(player)
            }
        }
        return result
    }

    private fun ringParticles(center: Location, radius: Double, particle: Particle, points: Int) {
        val world = center.world ?: return
        for (i in 0 until points) {
            val angle = (2.0 * PI * i) / points
            world.spawnParticle(
                particle,
                center.x + cos(angle) * radius,
                center.y,
                center.z + sin(angle) * radius,
                1,
                0.04,
                0.04,
                0.04,
                0.0,
            )
        }
    }

    private fun isAlive(elite: ActiveNorseMob): Boolean =
        elite.entity.isValid && !elite.entity.isDead

    private fun isValidTarget(player: Player): Boolean =
        player.isValid &&
            !player.isDead &&
            player.gameMode != GameMode.CREATIVE &&
            player.gameMode != GameMode.SPECTATOR
}
