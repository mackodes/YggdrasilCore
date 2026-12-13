package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.database.PlayerProfileCache
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import org.bukkit.Color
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

    fun clearAura(playerId: UUID) {
        activeAuras.remove(playerId)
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
        val race = raceManager.getPlayerRace(player.uniqueId)
        val skill = race?.skill
        if (race == null || skill == null || skill.type == RaceActiveSkillType.NONE) {
            messages.send(player, "races.skill-unavailable")
            return false
        }
        if (raceManager.isSuppressed(player.uniqueId)) {
            messages.send(player, "races.suppressed-blocked")
            player.playSound(player.location, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.7f, 0.7f)
            return false
        }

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
            RaceActiveSkillType.VALKYRIE_ASCENT -> executeValkyrieAscent(player, skill)
            RaceActiveSkillType.BERSERKER_FURY -> executeBerserkerFury(player, skill)
            RaceActiveSkillType.HYMN_OF_RENEWAL -> executeHymnOfRenewal(player, skill)
            RaceActiveSkillType.TEMPEST_SURGE -> executeTempestSurge(player, skill)
            RaceActiveSkillType.WORLD_TREE_EMBRACE -> executeWorldTreeEmbrace(player, skill)
            RaceActiveSkillType.SEER_REFLEX -> executeSeerReflex(player, skill)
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

    private fun executeValkyrieAscent(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        val launch = caster.location.direction.multiply(0.55).setY(0.68)
        caster.velocity = launch
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.JUMP_BOOST, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.SLOW_FALLING, duration, 0, true, false, true))

        caster.world.spawnParticle(Particle.GUST, caster.location, 3, 0.3, 0.1, 0.3, 0.02)
        caster.world.playSound(caster.location, Sound.ENTITY_BREEZE_JUMP, 1.0f, 1.15f)
    }

    private fun executeBerserkerFury(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 0, true, false, true))

        caster.world.spawnParticle(Particle.FLAME, caster.location.add(0.0, 1.0, 0.0), 14, 0.45, 0.5, 0.45, 0.03)
        caster.world.playSound(caster.location, Sound.ENTITY_RAVAGER_ROAR, 0.7f, 1.25f)
    }

    private fun executeHymnOfRenewal(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 0, true, false, true))

        caster.world.spawnParticle(Particle.NOTE, caster.location.add(0.0, 1.4, 0.0), 10, 0.8, 0.4, 0.8, 1.0)
        caster.world.playSound(caster.location, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.25f)
    }

    private fun executeTempestSurge(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.CONDUIT_POWER, duration, 0, true, false, true))

        caster.world.spawnParticle(Particle.ELECTRIC_SPARK, caster.location.add(0.0, 1.0, 0.0), 16, 0.6, 0.6, 0.6, 0.05)
        caster.world.playSound(caster.location, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 1.6f)
    }

    private fun executeWorldTreeEmbrace(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        val maxHp = caster.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        if (skill.instantHeal > 0.0 && !caster.isDead) {
            caster.health = (caster.health + skill.instantHeal).coerceAtMost(maxHp)
        }
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.FIRE_RESISTANCE, duration, 0, true, false, true))

        caster.world.spawnParticle(Particle.HAPPY_VILLAGER, caster.location.add(0.0, 1.0, 0.0), 12, 0.5, 0.5, 0.5, 0.02)
        caster.world.playSound(caster.location, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 0.9f, 1.2f)
    }

    private fun executeSeerReflex(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)

        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.HASTE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 0, true, false, true))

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

        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId }
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, duration, 0, true, false, false))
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

        caster.world.spawnParticle(Particle.ELECTRIC_SPARK, caster.location.add(0.0, 1.0, 0.0), 24, 0.8, 0.7, 0.8, 0.08)
        caster.world.playSound(caster.location, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 1.1f)
    }

    private fun executeTricksterDecoy(caster: Player, skill: RaceActiveSkillConfig) {
        val origin = caster.location.clone()
        spawnDecoy(caster, origin, skill.durationTicks)

        caster.world.spawnParticle(Particle.LARGE_SMOKE, origin.clone().add(0.0, 1.0, 0.0), 18, 0.6, 0.6, 0.6, 0.04)
        caster.world.playSound(origin, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.35f)

        val dash = caster.location.direction.normalize().multiply(1.15).setY(0.32)
        caster.velocity = dash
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

        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId }
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 100, 1, true, true, true))
                target.freezeTicks = maxOf(target.freezeTicks, 160)
            }

        caster.world.spawnParticle(Particle.SNOWFLAKE, caster.location.add(0.0, 1.0, 0.0), 24, 1.5, 0.5, 1.5, 0.03)
        caster.world.playSound(caster.location, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.0f, 0.7f)
    }

    private fun executeBifrostVigilance(caster: Player, skill: RaceActiveSkillConfig) {
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)
        val duration = skill.durationTicks

        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 2, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.REGENERATION, duration, 1, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 3, true, false, true))

        val origin = caster.location.toVector()
        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId && (it is Enemy || it is Player) }
            .forEach { threat ->
                threat.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, duration, 0, true, false, false))
                if (threat.location.distanceSquared(caster.location) <= 36.0) {
                    val push = threat.location.toVector().subtract(origin).setY(0.0)
                    if (push.lengthSquared() > 1e-4) {
                        threat.velocity = push.normalize().multiply(1.1).setY(0.4)
                    }
                }
                if (isBedrock) {
                    spawnBeaconMarker(caster, threat.location, Color.fromRGB(255, 90, 180))
                }
            }

        caster.world.playSound(caster.location, Sound.BLOCK_BEACON_ACTIVATE, 0.85f, 1.45f)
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
}
