package com.mackodes.yggdrasilcore.talismans

import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import org.bukkit.Color
import org.bukkit.Particle
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Monster
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask

class TalismanTask(
    private val plugin: Plugin,
    private val registry: TalismanRegistry,
    private val manager: TalismanManager,
    private val listener: TalismanListener,
    private val hooks: HookRegistry,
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
        plugin.server.onlinePlayers.forEach { player ->
            if (player.isDead) return@forEach
            val active = manager.resolveActiveTalisman(player)
            manager.syncSpeedModifier(player, active)
            if (active == null) return@forEach

            val effects = active.effects
            val feedback = registry.settings.showEffectFeedback
            if (effects.waterBreathing && player.isInWater) {
                player.addPotionEffect(PotionEffect(PotionEffectType.WATER_BREATHING, 45, 0, true, false, feedback))
            }

            if (effects.outOfCombatRegenAmount > 0.0 &&
                tickCounter % effects.regenIntervalTicks == 0L &&
                listener.isOutOfCombat(player.uniqueId) &&
                (player.isSneaking || player.velocity.lengthSquared() < 0.01)
            ) {
                val maxHp = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
                if (player.health < maxHp) {
                    player.health = (player.health + effects.outOfCombatRegenAmount).coerceAtMost(maxHp)
                    if (feedback) {
                        player.world.spawnParticle(Particle.HAPPY_VILLAGER, player.location.add(0.0, 1.1, 0.0), 4, 0.3, 0.3, 0.3, 0.01)
                    }
                }
            }

            if (effects.sneakNightVision && player.isSneaking) {
                player.addPotionEffect(PotionEffect(PotionEffectType.NIGHT_VISION, 240, 0, true, false, false))
            }

            if (effects.sneakRevealRadius > 0.0 && player.isSneaking) {
                val r = effects.sneakRevealRadius
                val isBedrock = hooks.bedrock.isBedrockPlayer(player)
                player.getNearbyEntities(r, r, r)
                    .filterIsInstance<Monster>()
                    .forEach { mob ->
                        mob.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, 35, 0, true, false, false))
                        if (isBedrock) {
                            player.spawnParticle(
                                Particle.DUST,
                                mob.location.add(0.0, mob.height + 0.4, 0.0),
                                3,
                                0.15,
                                0.2,
                                0.15,
                                0.0,
                                Particle.DustOptions(Color.fromRGB(250, 204, 21), 1.3f),
                            )
                        }
                    }
            }
        }
    }
}
