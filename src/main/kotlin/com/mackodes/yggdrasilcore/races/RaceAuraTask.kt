package com.mackodes.yggdrasilcore.races

import org.bukkit.Color
import org.bukkit.Particle
import org.bukkit.Tag
import org.bukkit.attribute.Attribute
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import kotlin.math.cos
import kotlin.math.sin

class RaceAuraTask(
    private val plugin: Plugin,
    private val raceManager: RaceManager,
    private val skillService: RaceSkillService,
) {
    private var task: BukkitTask? = null
    private var tickCounter = 0L

    fun start() {
        stop()
        task = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { runCycle() },
            20L,
            20L,
        )
    }

    fun stop() {
        task?.cancel()
        task = null
        tickCounter = 0L
    }

    private fun runCycle() {
        tickCounter += 20L
        skillService.tickDecoys()

        plugin.server.onlinePlayers.forEach { player ->
            val race = raceManager.getEffectivePlayerRace(player.uniqueId)
            if (race == null) {
                raceManager.setConditionalHealthDelta(player, 0.0)
                raceManager.setConditionalSpeedScalar(player, 0.0)
                return@forEach
            }

            updateConditionalHealth(player, race)
            updateWaterAndSand(player, race)
            updateFloraRegen(player, race)
            updateStatusImmunities(player, race)
            spawnPassiveAura(player, race)
        }
    }

    private fun spawnPassiveAura(player: Player, race: RaceDefinition) {
        val hex = race.passiveAuraColorHex ?: return
        if (player.isInvisible || player.isDead || skillService.hasActiveAura(player.uniqueId)) return
        val world = player.world
        val base = player.location
        val angle = (tickCounter / 20.0) * 1.1
        val dust = Particle.DustOptions(skillService.parseColorPublic(hex), 0.95f)
        val radius = 0.75

        for (i in 0 until 2) {
            val theta = angle + (i * Math.PI)
            world.spawnParticle(
                Particle.DUST,
                base.x + cos(theta) * radius,
                base.y + 0.95,
                base.z + sin(theta) * radius,
                1,
                0.0,
                0.0,
                0.0,
                0.0,
                dust,
            )
        }
        when (race.skill.type) {
            RaceActiveSkillType.GRASP_OF_HELHEIM -> {
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, base.x, base.y + 0.35, base.z, 1, 0.3, 0.1, 0.3, 0.01)
            }
            RaceActiveSkillType.ALLFATHER_SIGHT_WARD -> {
                world.spawnParticle(Particle.DUST, base.x + cos(angle) * 0.45, base.y + 2.15, base.z + sin(angle) * 0.45, 1, 0.0, 0.0, 0.0, 0.0, ALLFATHER_HALO_GOLD)
            }
            else -> Unit
        }
    }

    private fun updateConditionalHealth(player: Player, race: RaceDefinition) {
        var delta = 0.0
        if (race.combat.meleeFragilityHealthDelta != 0.0 && raceManager.isMeleeFragilityActive(player.uniqueId)) {
            delta += race.combat.meleeFragilityHealthDelta
        }
        if (race.combat.soloHealthDelta != 0.0) {
            val radius = race.combat.allyCheckRadius
            val radiusSq = radius * radius
            val hasAllyNearby = player.world.players.any { other ->
                other.uniqueId != player.uniqueId && other.location.distanceSquared(player.location) <= radiusSq
            }
            if (!hasAllyNearby) {
                delta += race.combat.soloHealthDelta
            }
        }
        raceManager.setConditionalHealthDelta(player, delta)
    }

    private fun updateWaterAndSand(player: Player, race: RaceDefinition) {
        if (player.isInWater) {
            if (race.utility.waterDolphinsGrace) {
                player.addPotionEffect(PotionEffect(PotionEffectType.DOLPHINS_GRACE, 45, 0, true, false, false))
            }
            if (race.utility.waterBreathingInWater) {
                player.addPotionEffect(PotionEffect(PotionEffectType.WATER_BREATHING, 45, 0, true, false, false))
            }
        }

        val penalty = race.utility.sandSpeedPenalty
        if (penalty != 0.0 && player.isSprinting) {
            val blockBelow = player.location.block.getRelative(BlockFace.DOWN).type
            val biomeKey = player.location.block.biome.key.key
            val isAridBiome = "desert" in biomeKey || "badlands" in biomeKey
            if (isAridBiome && Tag.SAND.isTagged(blockBelow)) {
                raceManager.setConditionalSpeedScalar(player, penalty)
                return
            }
        }
        raceManager.setConditionalSpeedScalar(player, 0.0)
    }

    private fun updateFloraRegen(player: Player, race: RaceDefinition) {
        if (!race.utility.daylightFloraRegen) return
        val interval = race.utility.floraRegenIntervalTicks.coerceAtLeast(20L)
        if (tickCounter % interval != 0L) return

        val world = player.world
        val time = world.time
        if (time > 12300L) return

        val feetBlock = player.location.block
        if (feetBlock.lightFromSky < 10) return

        val maxHp = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
        if (player.health >= maxHp || player.isDead) return

        if (isNearFlora(player)) {
            player.health = (player.health + race.utility.floraRegenAmount).coerceAtMost(maxHp)
        }
    }

    private fun isNearFlora(player: Player): Boolean {
        val origin = player.location.block
        for (dx in -3..3) {
            for (dy in -1..2) {
                for (dz in -3..3) {
                    val type = origin.getRelative(dx, dy, dz).type
                    if (Tag.LEAVES.isTagged(type) ||
                        Tag.LOGS.isTagged(type) ||
                        Tag.FLOWERS.isTagged(type) ||
                        Tag.SAPLINGS.isTagged(type)
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun updateStatusImmunities(player: Player, race: RaceDefinition) {
        if (race.combat.immuneFire && player.fireTicks > 0) {
            player.fireTicks = 0
        }
        if (!race.combat.immuneFreezeWitherPoison) return
        if (player.freezeTicks > 0) {
            player.freezeTicks = 0
        }
        player.removePotionEffect(PotionEffectType.WITHER)
        player.removePotionEffect(PotionEffectType.POISON)
    }

    companion object {
        private val ALLFATHER_HALO_GOLD = Particle.DustOptions(Color.fromRGB(250, 204, 21), 0.9f)
    }
}
