package com.mackodes.yggdrasilcore.races

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.database.PlayerProfileCache
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Enemy
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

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

    private val activeDecoys = ConcurrentHashMap<UUID, DecoyEntry>()

    fun trigger(player: Player): Boolean {
        val race = raceManager.getPlayerRace(player.uniqueId)
        val skill = race?.skill
        if (race == null || skill == null || skill.type == RaceActiveSkillType.NONE) {
            messages.send(player, "races.skill-unavailable")
            return false
        }

        val cooldownKey = "race_skill:${race.id}"
        val now = System.currentTimeMillis()
        val profile = profileCache.getOrCreate(player.uniqueId)
        val expiresAt = profile.getCooldownExpiry(cooldownKey)
        if (expiresAt > now) {
            val remainingSeconds = ceil((expiresAt - now) / 1000.0).toLong().coerceAtLeast(1L)
            messages.send(
                player,
                "races.skill-cooldown",
                MessageService.placeholder("skill", skill.type.displayName),
                MessageService.placeholder("remaining", remainingSeconds.toString()),
            )
            return false
        }

        when (skill.type) {
            RaceActiveSkillType.SONG_OF_RENEWAL -> executeSongOfRenewal(player, skill)
            RaceActiveSkillType.FORESIGHT_PULSE -> executeForesightPulse(player, skill)
            RaceActiveSkillType.ALLFATHER_SIGHT_WARD -> executeAllfatherSightWard(player, skill)
            RaceActiveSkillType.TRICKSTER_DECOY -> executeTricksterDecoy(player, skill)
            RaceActiveSkillType.BIFROST_VIGILANCE -> executeBifrostVigilance(player, skill)
            RaceActiveSkillType.NONE -> return false
        }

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
    }

    private fun executeSongOfRenewal(caster: Player, skill: RaceActiveSkillConfig) {
        val duration = skill.durationTicks
        val regen = PotionEffect(PotionEffectType.REGENERATION, duration, 0, true, true, true)
        val speed = PotionEffect(PotionEffectType.SPEED, duration, 0, true, true, true)

        caster.addPotionEffect(regen)
        caster.addPotionEffect(speed)

        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<Player>()
            .forEach { ally ->
                ally.addPotionEffect(regen)
                ally.addPotionEffect(speed)
                ally.world.spawnParticle(Particle.HEART, ally.location.add(0.0, 2.0, 0.0), 4, 0.3, 0.2, 0.3, 0.0)
            }

        caster.world.spawnParticle(Particle.NOTE, caster.location.add(0.0, 1.4, 0.0), 16, 1.5, 0.6, 1.5, 1.0)
        caster.world.playSound(caster.location, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.25f)
    }

    private fun executeForesightPulse(caster: Player, skill: RaceActiveSkillConfig) {
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)
        val entities = caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId }

        entities.forEach { target ->
            target.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, skill.durationTicks, 0, true, false, false))
            if (isBedrock) {
                spawnBeaconMarker(caster, target.location, Color.fromRGB(255, 215, 0))
            } else {
                caster.spawnParticle(Particle.END_ROD, target.location.add(0.0, 1.2, 0.0), 4, 0.2, 0.4, 0.2, 0.01)
            }
        }
        caster.world.playSound(caster.location, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.4f)
    }

    private fun executeAllfatherSightWard(caster: Player, skill: RaceActiveSkillConfig) {
        raceManager.activateStormWard(caster.uniqueId, skill.durationTicks)
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)

        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId }
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, skill.durationTicks, 0, true, false, false))
                if (isBedrock) {
                    spawnBeaconMarker(caster, target.location, Color.fromRGB(80, 210, 255))
                }
            }

        caster.world.spawnParticle(Particle.ELECTRIC_SPARK, caster.location.add(0.0, 1.0, 0.0), 28, 1.2, 0.8, 1.2, 0.08)
        caster.world.playSound(caster.location, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.9f, 1.2f)
    }

    private fun executeTricksterDecoy(caster: Player, skill: RaceActiveSkillConfig) {
        val origin = caster.location.clone()
        spawnDecoy(caster, origin, skill.durationTicks)

        caster.world.spawnParticle(Particle.LARGE_SMOKE, origin.clone().add(0.0, 1.0, 0.0), 24, 0.6, 0.6, 0.6, 0.04)
        caster.world.playSound(origin, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.35f)

        val dash = caster.location.direction.normalize().multiply(1.15).setY(0.32)
        caster.velocity = dash
        caster.addPotionEffect(PotionEffect(PotionEffectType.INVISIBILITY, skill.durationTicks, 0, true, false, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, skill.durationTicks, 1, true, false, true))
    }

    private fun executeBifrostVigilance(caster: Player, skill: RaceActiveSkillConfig) {
        val isBedrock = hooks.bedrock.isBedrockPlayer(caster)
        val duration = skill.durationTicks

        caster.addPotionEffect(PotionEffect(PotionEffectType.SPEED, duration, 1, true, true, true))
        caster.addPotionEffect(PotionEffect(PotionEffectType.ABSORPTION, duration, 1, true, true, true))

        caster.getNearbyEntities(skill.radius, skill.radius, skill.radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != caster.uniqueId && (it is Enemy || it is Player) }
            .forEach { threat ->
                threat.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, duration, 0, true, false, false))
                if (isBedrock) {
                    spawnBeaconMarker(caster, threat.location, Color.fromRGB(255, 90, 180))
                }
            }

        caster.world.spawnParticle(
            Particle.DUST,
            caster.location.add(0.0, 1.0, 0.0),
            24,
            0.9,
            0.7,
            0.9,
            Particle.DustOptions(Color.fromRGB(160, 220, 255), 1.4f),
        )
        caster.world.playSound(caster.location, Sound.BLOCK_BEACON_ACTIVATE, 0.85f, 1.45f)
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
}
