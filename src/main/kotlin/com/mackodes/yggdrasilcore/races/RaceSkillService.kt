package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.database.PlayerProfileCache
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import org.bukkit.Color
import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Enemy
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

class RaceSkillService(
    private val plugin: Plugin,
    private val raceManager: RaceManager,
    private val profileCache: PlayerProfileCache,
    private val messages: MessageService,
    private val hooks: HookRegistry,
) {
    private data class DecoyEntry(
        val stand: ArmorStand,
        val expiresAtMs: Long,
    )

    private data class ActiveSkillAura(
        val type: RaceActiveSkillType,
        val expiresAtMs: Long,
        val dust: Particle.DustOptions,
        val accent: Particle?,
        var angle: Double = 0.0,
    )

    private val activeDecoys = ConcurrentHashMap<UUID, DecoyEntry>()
    private val activeAuras = ConcurrentHashMap<UUID, ActiveSkillAura>()
    private val firstSkillHitArmed = ConcurrentHashMap<UUID, RaceActiveSkillType>()
    private var auraTask: BukkitTask? = null

    fun start() {
        stop()
        auraTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tickAuras() },
            10L,
            10L,
        )
    }

    fun stop() {
        auraTask?.cancel()
        auraTask = null
        cleanupAll()
    }

    fun hasActiveAura(playerId: UUID): Boolean {
        val aura = activeAuras[playerId] ?: return false
        if (aura.expiresAtMs <= System.currentTimeMillis()) {
            activeAuras.remove(playerId, aura)
            return false
        }
        return true
    }

    fun isSkillActive(playerId: UUID, type: RaceActiveSkillType): Boolean {
        val aura = activeAuras[playerId] ?: return false
        if (aura.expiresAtMs <= System.currentTimeMillis()) {
            activeAuras.remove(playerId, aura)
            return false
        }
        return aura.type == type
    }

    fun armFirstSkillHit(playerId: UUID, type: RaceActiveSkillType) {
        firstSkillHitArmed[playerId] = type
    }

    fun consumeFirstSkillHit(playerId: UUID, type: RaceActiveSkillType): Boolean {
        if (!isSkillActive(playerId, type)) {
            firstSkillHitArmed.remove(playerId, type)
            return false
        }
        return firstSkillHitArmed.remove(playerId, type)
    }

    fun clearAura(playerId: UUID) {
        activeAuras.remove(playerId)
        firstSkillHitArmed.remove(playerId)
    }

    fun remainingCooldownSeconds(playerId: UUID, race: RaceDefinition): Long {
        if (race.skill.type == RaceActiveSkillType.NONE) return 0L
        val profile = profileCache.get(playerId) ?: return 0L
        val expiresAt = profile.getCooldownExpiry("race_skill:${race.id}")
        val remainingMs = expiresAt - System.currentTimeMillis()
        if (remainingMs <= 0L) return 0L
        return ceil(remainingMs / 1000.0).toLong().coerceAtLeast(1L)
    }

    fun trigger(player: Player): Boolean {
        val baseRace = raceManager.getPlayerRace(player.uniqueId)
        if (baseRace == null || baseRace.skill.type == RaceActiveSkillType.NONE) {
            messages.send(player, "races.skill-unavailable")
            return false
        }
        val race = raceManager.getEffectivePlayerRace(player.uniqueId)
        if (race == null) {
            messages.send(player, "races.suppressed-blocked")
            player.playSound(player.location, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.7f, 0.7f)
            return false
        }
        val skill = race.skill

        val remainingSeconds = remainingCooldownSeconds(player.uniqueId, race)
        if (remainingSeconds > 0L) {
            messages.send(
                player,
                "races.skill-cooldown",
                MessageService.placeholder("skill", skill.type.displayName),
                MessageService.placeholder("remaining", remainingSeconds.toString()),
            )
            return false
        }

        val cooldownKey = "race_skill:${race.id}"
        val now = System.currentTimeMillis()

        when (skill.type) {
            RaceActiveSkillType.VALKYRIE_ASCENT -> executeValkyrieAscent(player, skill, race.tier)
            RaceActiveSkillType.BERSERKER_FURY -> executeBerserkerFury(player, skill, race.tier)
            RaceActiveSkillType.HYMN_OF_RENEWAL -> executeHymnOfRenewal(player, skill, race.tier)
            RaceActiveSkillType.TEMPEST_SURGE -> executeTempestSurge(player, skill, race.tier)
            RaceActiveSkillType.WORLD_TREE_EMBRACE -> executeWorldTreeEmbrace(player, skill, race.tier)
            RaceActiveSkillType.SEER_REFLEX -> executeSeerReflex(player, skill, race.tier)
            RaceActiveSkillType.ALLFATHER_SIGHT_WARD -> executeAllfatherSightWard(player, skill)
            RaceActiveSkillType.WRATH_OF_MIDGARD -> executeWrathOfMidgard(player, skill)
            RaceActiveSkillType.TRICKSTER_DECOY -> executeTricksterDecoy(player, skill)
            RaceActiveSkillType.GRASP_OF_HELHEIM -> executeGraspOfHelheim(player, skill)
            RaceActiveSkillType.BIFROST_VIGILANCE -> executeBifrostVigilance(player, skill)
            RaceActiveSkillType.NONE -> return false
        }

        registerAura(player, skill)

        if (skill.cooldownSeconds > 0L) {
            profileCache.update(player.uniqueId) {
                it.setCooldownExpiry(cooldownKey, now + (skill.cooldownSeconds * 1000L))
            }
        }

        messages.send(
            player,
            "races.skill-activated",
            MessageService.placeholder("skill", skill.type.displayName),
        )
        return true
    }

    fun reduceCooldown(playerId: UUID, raceId: String, seconds: Long) {
        if (seconds <= 0L) return
        val key = "race_skill:$raceId"
        val profile = profileCache.get(playerId) ?: return
        val currentExpiry = profile.getCooldownExpiry(key)
        val now = System.currentTimeMillis()
        if (currentExpiry <= now) return
        profileCache.update(playerId) {
            it.setCooldownExpiry(key, currentExpiry - (seconds * 1000L))
        }
    }

    fun tickDecoys() {
        val now = System.currentTimeMillis()
        activeDecoys.entries.removeIf { (_, entry) ->
            if (entry.expiresAtMs <= now || !entry.stand.isValid) {
                if (entry.stand.isValid) entry.stand.remove()
                true
            } else {
                false
            }
        }
    }

    fun cleanupAll() {
        activeDecoys.values.forEach { entry ->
            if (entry.stand.isValid) entry.stand.remove()
        }
        activeDecoys.clear()
        activeAuras.clear()
        firstSkillHitArmed.clear()
    }

    private fun tickAuras() {
        if (activeAuras.isEmpty()) return
        val now = System.currentTimeMillis()
        val iterator = activeAuras.entries.iterator()

        while (iterator.hasNext()) {
            val (uuid, aura) = iterator.next()
            val player = plugin.server.getPlayer(uuid)
            if (player == null || !player.isOnline || player.isDead || aura.expiresAtMs <= now) {
                iterator.remove()
                continue
            }
            if (player.isInvisible) {
                continue
            }

            aura.angle += 0.9
            val base = player.location
            val world = base.world ?: continue
            val radius = 0.65

            for (i in 0 until 3) {
                val theta = aura.angle + (i * (Math.PI * 2.0 / 3.0))
                world.spawnParticle(
                    Particle.DUST,
                    base.x + cos(theta) * radius,
                    base.y + 0.9,
                    base.z + sin(theta) * radius,
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    aura.dust,
                )
            }

            aura.accent?.let { accentParticle ->
                world.spawnParticle(
                    accentParticle,
                    base.x,
                    base.y + 1.15,
                    base.z,
                    1,
                    0.25,
                    0.25,
                    0.25,
                    0.01,
                )
            }
        }
    }

    private fun registerAura(player: Player, skill: RaceActiveSkillConfig) {
        val color = parseColor(skill.auraColorHex)
        val accent = accentParticleFor(skill.type)
        val expiresAt = System.currentTimeMillis() + (skill.durationTicks * 50L)
        activeAuras[player.uniqueId] = ActiveSkillAura(
            type = skill.type,
            expiresAtMs = expiresAt,
            dust = Particle.DustOptions(color, 1.15f),
            accent = accent,
        )
    }

    private fun executeValkyrieAscent(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        val launch = caster.location.direction.multiply(0.55).setY(0.68)
        caster.velocity = launch
        caster.addPotionEffect(PotionEffect(PotionEffectType.SLOW_FALLING, duration, 0, true, false, true))

        if (tier >= RaceTier.TIER_II) {
            val origin = caster.location.toVector()
            caster.getNearbyEntities(3.5, 3.0, 3.5)
                .filterIsInstance<LivingEntity>()
                .filter { it.uniqueId != caster.uniqueId }
                .forEach { target ->
                    val push = target.location.toVector().subtract(origin)
                    push.y = 0.0
                    val horizontal = if (push.lengthSquared() > 0.001) push.normalize().multiply(0.65) else caster.location.direction.multiply(0.5)
                    target.velocity = target.velocity.add(horizontal.setY(0.28))
                }
        }
        if (tier >= RaceTier.MASTER) {
            armFirstSkillHit(caster.uniqueId, RaceActiveSkillType.VALKYRIE_ASCENT)
        }

        caster.world.spawnParticle(Particle.GUST, caster.location, 3, 0.3, 0.1, 0.3, 0.02)
        caster.world.playSound(caster.location, Sound.ENTITY_BREEZE_JUMP, 1.0f, 1.15f)
    }

    private fun executeBerserkerFury(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        if (tier >= RaceTier.TIER_II) {
            if (skill.instantHeal > 0.0 && !caster.isDead) {
                val maxHp = caster.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
                caster.health = (caster.health + skill.instantHeal).coerceAtMost(maxHp)
            }
            caster.removePotionEffect(PotionEffectType.SLOWNESS)
            caster.removePotionEffect(PotionEffectType.WEAKNESS)
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 0, true, false, true))
        if (tier >= RaceTier.MASTER) {
            caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, 80, 1, true, false, true))
            armFirstSkillHit(caster.uniqueId, RaceActiveSkillType.BERSERKER_FURY)
        }
        val absAmp = if (tier >= RaceTier.TIER_III) 1 else 0
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, absAmp, true, false, true))

        caster.world.spawnParticle(Particle.FLAME, caster.location.add(0.0, 1.0, 0.0), 14, 0.45, 0.5, 0.45, 0.03)
        caster.world.playSound(caster.location, Sound.ENTITY_RAVAGER_ROAR, 0.7f, 1.25f)
    }

    private fun executeHymnOfRenewal(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        if (skill.instantHeal > 0.0 && !caster.isDead) {
            val maxHp = caster.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
            caster.health = (caster.health + skill.instantHeal).coerceAtMost(maxHp)
        }
        if (skill.cleanseDebuffs) {
            caster.removePotionEffect(PotionEffectType.POISON)
            caster.removePotionEffect(PotionEffectType.WEAKNESS)
            caster.removePotionEffect(PotionEffectType.SLOWNESS)
            caster.removePotionEffect(PotionEffectType.WITHER)
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 1, true, false, true))

        if (tier >= RaceTier.TIER_III) {
            caster.getNearbyEntities(10.0, 6.0, 10.0)
                .filterIsInstance<Player>()
                .forEach { ally ->
                    ally.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, 80, 0, true, false, true))
                }
        }

        caster.world.spawnParticle(Particle.NOTE, caster.location.add(0.0, 1.4, 0.0), 10, 0.8, 0.4, 0.8, 1.0)
        caster.world.playSound(caster.location, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.25f)
    }

    private fun executeTempestSurge(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 1, true, false, true))

        if (tier >= RaceTier.TIER_II) {
            val scale = if (caster.isInWater || caster.world.hasStorm()) 0.95 else 0.65
            val dash = caster.location.direction.normalize().multiply(scale).setY(0.18)
            caster.velocity = dash
            caster.world.spawnParticle(Particle.SPLASH, caster.location.add(0.0, 0.6, 0.0), 12, 0.4, 0.3, 0.4, 0.05)
        }

        caster.world.spawnParticle(Particle.ELECTRIC_SPARK, caster.location.add(0.0, 1.0, 0.0), 16, 0.6, 0.6, 0.6, 0.05)
        caster.world.playSound(caster.location, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.6f)
    }

    private fun executeWorldTreeEmbrace(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        val maxHp = caster.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        if (skill.instantHeal > 0.0 && !caster.isDead) {
            caster.health = (caster.health + skill.instantHeal).coerceAtMost(maxHp)
        }
        if (tier >= RaceTier.TIER_II) {
            caster.foodLevel = (caster.foodLevel + 3).coerceAtMost(20)
            caster.saturation = (caster.saturation + 2.0f).coerceAtMost(caster.foodLevel.toFloat())
        }
        if (skill.cureFireAndPoison) {
            caster.fireTicks = 0
            caster.removePotionEffect(PotionEffectType.POISON)
            caster.removePotionEffect(PotionEffectType.WITHER)
        }
        if (tier >= RaceTier.TIER_III) {
            caster.getNearbyEntities(4.0, 3.0, 4.0)
                .filterIsInstance<LivingEntity>()
                .filter { it.uniqueId != caster.uniqueId }
                .forEach { target ->
                    target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 50, 0, true, true, true))
                }
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 0, true, false, true))
        if (tier >= RaceTier.MASTER) {
            caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, 80, 1, true, false, true))
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.FIRE_RESISTANCE, duration, 0, true, false, true))

        caster.world.spawnParticle(Particle.HAPPY_VILLAGER, caster.location.add(0.0, 1.0, 0.0), 12, 0.5, 0.5, 0.5, 0.02)
        caster.world.playSound(caster.location, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 0.9f, 1.2f)
    }

    private fun executeSeerReflex(caster: Player, skill: RaceActiveSkillConfig, tier: Int) {
        val duration = skill.durationTicks
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)

        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 1, true, false, true))
        if (tier >= RaceTier.TIER_II) {
            caster.addPotionEffect(PotionEffect(PotionEffectType.NIGHT_VISION, duration + 100, 0, true, false, true))
        }
        if (tier >= RaceTier.MASTER) {
            val dash = caster.location.direction.normalize().multiply(0.72).setY(0.22)
            caster.velocity = dash
            caster.world.spawnParticle(Particle.END_ROD, caster.location.add(0.0, 1.0, 0.0), 10, 0.35, 0.35, 0.35, 0.03)
            armFirstSkillHit(caster.uniqueId, RaceActiveSkillType.SEER_REFLEX)
        }

        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId }
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, duration, 0, true, false, false))
                if (isBedrock) {
                    spawnBeaconMarker(caster, target.location, Color.fromRGB(250, 204, 21))
                } else {
                    caster.spawnParticle(Particle.END_ROD, target.location.add(0.0, 1.2, 0.0), 3, 0.2, 0.3, 0.2, 0.01)
                }
            }
        caster.world.playSound(caster.location, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.4f)
    }

    private fun executeAllfatherSightWard(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        raceManager.activateStormWard(caster.uniqueId, duration)
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)

        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 2, true, false, true))

        var decreed = 0
        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId }
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, duration, 0, true, false, false))
                if (decreed < 10 && target.location.distanceSquared(caster.location) <= 24.0 * 24.0) {
                    decreed++
                    target.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 120, 0, true, true, true))
                    target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 120, 0, true, true, true))
                    for (step in 0 until 4) {
                        caster.world.spawnParticle(
                            Particle.END_ROD,
                            target.location.x,
                            target.location.y + 0.5 + (step * 1.2),
                            target.location.z,
                            1,
                            0.04,
                            0.04,
                            0.04,
                            0.01,
                        )
                    }
                }
                if (isBedrock) {
                    spawnBeaconMarker(caster, target.location, Color.fromRGB(80, 210, 255))
                }
            }

        caster.world.spawnParticle(Particle.ELECTRIC_SPARK, caster.location.add(0.0, 1.0, 0.0), 20, 1.0, 0.6, 1.0, 0.06)
        caster.world.playSound(caster.location, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.9f, 1.2f)
    }

    private fun executeWrathOfMidgard(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 3, true, false, true))

        val base = caster.location
        val world = caster.world
        for (i in 0 until 6) {
            val theta = i * (Math.PI * 2.0 / 6.0)
            val strikeLoc = base.clone().add(cos(theta) * 4.5, 0.0, sin(theta) * 4.5)
            world.strikeLightningEffect(strikeLoc)
        }

        val origin = base.toVector()
        caster.getNearbyEntities(6.0, 4.0, 6.0)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId && !it.isDead }
            .take(8)
            .forEach { target ->
                target.damage(6.0, caster)
                val push = target.location.toVector().subtract(origin).setY(0.0)
                val horizontal = if (push.lengthSquared() > 1e-4) push.normalize().multiply(0.55) else base.direction.setY(0.0).multiply(0.4)
                target.velocity = target.velocity.add(horizontal.setY(0.25))
            }

        world.spawnParticle(Particle.ELECTRIC_SPARK, base.clone().add(0.0, 1.0, 0.0), 24, 0.8, 0.7, 0.8, 0.08)
        world.playSound(base, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 1.1f)
    }

    private fun executeTricksterDecoy(caster: Player, skill: RaceActiveSkillConfig) {
        val origin = caster.location.clone()
        spawnDecoy(caster, origin, skill.durationTicks)

        caster.getNearbyEntities(5.0, 4.0, 5.0)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId }
            .take(8)
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, 40, 0, true, true, true))
            }

        caster.world.spawnParticle(Particle.LARGE_SMOKE, origin.clone().add(0.0, 1.0, 0.0), 18, 0.6, 0.6, 0.6, 0.04)
        caster.world.spawnParticle(Particle.PORTAL, origin.clone().add(0.0, 1.0, 0.0), 16, 0.5, 0.6, 0.5, 0.25)
        caster.world.playSound(origin, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.35f)

        val dir = caster.location.direction.normalize()
        val eye = caster.eyeLocation
        val ray = caster.world.rayTraceBlocks(eye, dir, 8.0, FluidCollisionMode.NEVER, true)
        val blinkDist = if (ray != null) {
            (ray.hitPosition.distance(eye.toVector()) - 0.8).coerceAtLeast(0.0)
        } else {
            7.5
        }
        val targetLoc = origin.clone().add(dir.clone().multiply(blinkDist))
        targetLoc.yaw = origin.yaw
        targetLoc.pitch = origin.pitch
        if (blinkDist >= 1.0 && targetLoc.block.isPassable && targetLoc.block.getRelative(0, 1, 0).isPassable) {
            caster.teleport(targetLoc)
            caster.world.spawnParticle(Particle.PORTAL, targetLoc.clone().add(0.0, 1.0, 0.0), 14, 0.4, 0.5, 0.4, 0.2)
        } else {
            caster.velocity = dir.multiply(1.15).setY(0.32)
        }

        caster.addPotionEffect(PotionEffect(PotionEffectType.INVISIBILITY, skill.durationTicks, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, skill.durationTicks, 2, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, skill.durationTicks, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, skill.durationTicks, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, skill.durationTicks, 2, true, false, true))
    }

    private fun executeGraspOfHelheim(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        val maxHp = caster.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        if (skill.instantHeal > 0.0 && !caster.isDead) {
            caster.health = (caster.health + skill.instantHeal).coerceAtMost(maxHp)
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 3, true, false, true))

        var drainedCount = 0
        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId && !it.isDead }
            .take(8)
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 100, 1, true, true, true))
                target.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 80, 1, true, true, true))
                target.freezeTicks = maxOf(target.freezeTicks, 160)
                target.damage(4.0, caster)
                drainedCount++
            }
        if (drainedCount > 0 && !caster.isDead) {
            caster.health = (caster.health + (drainedCount * 2.0)).coerceAtMost(maxHp)
        }

        val base = caster.location
        val world = caster.world
        for (i in 0 until 12) {
            val theta = i * (Math.PI * 2.0 / 12.0)
            val px = base.x + cos(theta) * 3.5
            val pz = base.z + sin(theta) * 3.5
            world.spawnParticle(Particle.SNOWFLAKE, px, base.y + 0.8, pz, 1, 0.1, 0.1, 0.1, 0.02)
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, px, base.y + 0.5, pz, 1, 0.05, 0.05, 0.05, 0.01)
        }
        world.playSound(base, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.0f, 0.7f)
    }

    private fun executeBifrostVigilance(caster: Player, skill: RaceActiveSkillConfig) {
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)
        val duration = skill.durationTicks

        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 2, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 3, true, false, true))

        val base = caster.location
        val world = caster.world
        BIFROST_BEAM_COLORS.forEachIndexed { idx, color ->
            val dust = Particle.DustOptions(color, 1.5f)
            val theta = idx * (Math.PI * 2.0 / BIFROST_BEAM_COLORS.size)
            val px = base.x + cos(theta) * 0.75
            val pz = base.z + sin(theta) * 0.75
            for (h in 0 until 3) {
                world.spawnParticle(Particle.DUST, px, base.y + 1.0 + (h * 4.5), pz, 1, 0.05, 0.3, 0.05, 0.0, dust)
            }
        }

        val origin = base.toVector()
        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId && (it is Enemy || it is Player) }
            .forEach { threat ->
                threat.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, duration, 0, true, false, false))
                if (threat.location.distanceSquared(base) <= 49.0) {
                    val push = threat.location.toVector().subtract(origin).setY(0.0)
                    if (push.lengthSquared() > 1e-4) {
                        threat.velocity = push.normalize().multiply(1.25).setY(0.45)
                    }
                }
                if (isBedrock) {
                    spawnBeaconMarker(caster, threat.location, Color.fromRGB(255, 90, 180))
                }
            }

        world.playSound(base, Sound.BLOCK_BEACON_ACTIVATE, 0.85f, 1.45f)
    }

    fun triggerUndyingBurst(player: Player, race: RaceDefinition) {
        when (race.skill.type) {
            RaceActiveSkillType.TRICKSTER_DECOY -> {
                spawnDecoy(player, player.location.clone(), 120)
                player.addPotionEffect(PotionEffect(PotionEffectType.INVISIBILITY, 100, 0, true, false, true))
                player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 100, 2, true, false, true))
                player.world.spawnParticle(Particle.LARGE_SMOKE, player.location.add(0.0, 1.0, 0.0), 20, 0.6, 0.6, 0.6, 0.05)
            }
            RaceActiveSkillType.GRASP_OF_HELHEIM -> {
                player.getNearbyEntities(6.0, 6.0, 6.0)
                    .filterIsInstance<LivingEntity>()
                    .filter { it.uniqueId != player.uniqueId }
                    .forEach { target ->
                        target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 100, 2, true, true, true))
                        target.freezeTicks = maxOf(target.freezeTicks, 160)
                    }
                player.world.spawnParticle(Particle.SNOWFLAKE, player.location.add(0.0, 1.0, 0.0), 24, 1.2, 0.5, 1.2, 0.03)
            }
            RaceActiveSkillType.WRATH_OF_MIDGARD -> {
                player.world.strikeLightningEffect(player.location)
                player.getNearbyEntities(6.0, 6.0, 6.0)
                    .filterIsInstance<LivingEntity>()
                    .filter { it.uniqueId != player.uniqueId }
                    .forEach { target ->
                        target.damage(6.0, player)
                    }
            }
            RaceActiveSkillType.BIFROST_VIGILANCE -> {
                val origin = player.location.toVector()
                player.getNearbyEntities(6.0, 6.0, 6.0)
                    .filterIsInstance<LivingEntity>()
                    .filter { it.uniqueId != player.uniqueId }
                    .forEach { target ->
                        val push = target.location.toVector().subtract(origin).setY(0.0)
                        if (push.lengthSquared() > 1e-4) {
                            target.velocity = push.normalize().multiply(1.25).setY(0.45)
                        }
                    }
            }
            else -> {
                player.world.spawnParticle(Particle.END_ROD, player.location.add(0.0, 1.0, 0.0), 20, 0.8, 0.6, 0.8, 0.04)
            }
        }
    }

    private fun spawnDecoy(caster: Player, location: Location, durationTicks: Int) {
        activeDecoys.remove(caster.uniqueId)?.let { old ->
            if (old.stand.isValid) old.stand.remove()
        }

        val stand = location.world?.spawn(location, ArmorStand::class.java) { decoy ->
            decoy.isPersistent = false
            decoy.isInvulnerable = true
            decoy.setGravity(false)
            decoy.setBasePlate(false)
            decoy.setArms(true)
            decoy.customName(caster.displayName())
            decoy.isCustomNameVisible = true
            decoy.equipment.setHelmet(
                caster.inventory.helmet.takeUnless { it.isEmpty }?.clone() ?: ItemStack.of(Material.PLAYER_HEAD)
            )
            decoy.equipment.setChestplate(caster.inventory.chestplate.takeUnless { it.isEmpty }?.clone())
            decoy.equipment.setLeggings(caster.inventory.leggings.takeUnless { it.isEmpty }?.clone())
            decoy.equipment.setBoots(caster.inventory.boots.takeUnless { it.isEmpty }?.clone())
            decoy.equipment.setItemInMainHand(caster.inventory.itemInMainHand.clone())
        } ?: return

        val expiresAt = System.currentTimeMillis() + (durationTicks * 50L)
        activeDecoys[caster.uniqueId] = DecoyEntry(stand, expiresAt)

        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                val current = activeDecoys[caster.uniqueId]
                if (current != null && current.stand === stand) {
                    activeDecoys.remove(caster.uniqueId)
                    if (stand.isValid) stand.remove()
                }
            },
            durationTicks.toLong(),
        )
    }

    private fun spawnBeaconMarker(viewer: Player, target: Location, color: Color) {
        val dust = Particle.DustOptions(color, 1.5f)
        for (i in 0..4) {
            viewer.spawnParticle(
                Particle.DUST,
                target.x,
                target.y + 0.6 + (i * 0.6),
                target.z,
                2,
                0.08,
                0.05,
                0.08,
                0.0,
                dust,
            )
        }
    }

    private fun accentParticleFor(type: RaceActiveSkillType): Particle? = when (type) {
        RaceActiveSkillType.VALKYRIE_ASCENT -> Particle.CLOUD
        RaceActiveSkillType.BERSERKER_FURY -> Particle.FLAME
        RaceActiveSkillType.HYMN_OF_RENEWAL -> Particle.NOTE
        RaceActiveSkillType.TEMPEST_SURGE -> Particle.ELECTRIC_SPARK
        RaceActiveSkillType.WORLD_TREE_EMBRACE -> Particle.HAPPY_VILLAGER
        RaceActiveSkillType.SEER_REFLEX -> Particle.END_ROD
        RaceActiveSkillType.ALLFATHER_SIGHT_WARD -> Particle.ELECTRIC_SPARK
        RaceActiveSkillType.WRATH_OF_MIDGARD -> Particle.ELECTRIC_SPARK
        RaceActiveSkillType.TRICKSTER_DECOY -> Particle.SMOKE
        RaceActiveSkillType.GRASP_OF_HELHEIM -> Particle.SNOWFLAKE
        RaceActiveSkillType.BIFROST_VIGILANCE -> Particle.END_ROD
        RaceActiveSkillType.NONE -> null
    }

    fun parseColorPublic(hex: String): Color = parseColor(hex)

    private fun parseColor(hex: String): Color {
        val cleaned = hex.trim().removePrefix("#")
        return try {
            Color.fromRGB(cleaned.toInt(16) and 0xFFFFFF)
        } catch (_: Throwable) {
            Color.WHITE
        }
    }

    companion object {
        private val BIFROST_BEAM_COLORS = listOf(
            Color.fromRGB(239, 68, 68),
            Color.fromRGB(249, 115, 22),
            Color.fromRGB(250, 204, 21),
            Color.fromRGB(34, 197, 94),
            Color.fromRGB(56, 189, 248),
            Color.fromRGB(168, 85, 247),
        )
    }
}
