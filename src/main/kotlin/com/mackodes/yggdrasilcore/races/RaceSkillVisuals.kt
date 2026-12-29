package com.mackodes.yggdrasilcore.races

import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import kotlin.math.cos
import kotlin.math.sin

object RaceSkillVisuals {
    private val WARCRY_DUST = Particle.DustOptions(Color.fromRGB(0xFF, 0x44, 0x44), 1.25f)
    private val HYMN_DUST = Particle.DustOptions(Color.fromRGB(0xD8, 0x70, 0xFF), 1.15f)
    private val VERDANT_DUST = Particle.DustOptions(Color.fromRGB(0x4A, 0xDE, 0x80), 1.2f)
    private val SEER_DUST = Particle.DustOptions(Color.fromRGB(0xFA, 0xCC, 0x15), 1.2f)

    fun playValkyrieWings(player: Player) {
        val base = player.location
        val world = base.world ?: return
        val forward = base.direction.setY(0.0).let {
            if (it.lengthSquared() > 1e-4) it.normalize() else Vector(0.0, 0.0, 1.0)
        }
        val right = Vector(-forward.z, 0.0, forward.x)
        val anchor = base.clone().add(0.0, 1.2, 0.0).subtract(forward.clone().multiply(0.45))

        for (side in intArrayOf(-1, 1)) {
            for (i in 0 until 6) {
                val t = i / 5.0
                val spread = 0.35 + t * 1.15
                val lift = 0.15 + sin(t * Math.PI * 0.85) * 0.75
                val back = t * 0.35
                val pt = anchor.clone()
                    .add(right.clone().multiply(side * spread))
                    .add(0.0, lift, 0.0)
                    .subtract(forward.clone().multiply(back))
                val particle = if (i % 2 == 0) Particle.CLOUD else Particle.END_ROD
                world.spawnParticle(particle, pt, 1, 0.02, 0.02, 0.02, 0.01)
            }
        }
        world.playSound(base, Sound.ENTITY_BREEZE_JUMP, 0.95f, 1.15f)
        world.playSound(base, Sound.ENTITY_PHANTOM_FLAP, 0.7f, 1.25f)
    }

    fun playValkyrieLandingGust(player: Player) {
        val base = player.location
        val world = base.world ?: return
        spawnRing(base.clone().add(0.0, 0.15, 0.0), 1.8, 10, Particle.CLOUD, null)
        world.spawnParticle(Particle.GUST, base.clone().add(0.0, 0.3, 0.0), 2, 0.25, 0.1, 0.25, 0.02)
        world.playSound(base, Sound.ENTITY_BREEZE_JUMP, 0.75f, 1.2f)
    }

    fun playWarCryRing(player: Player, radius: Double) {
        val base = player.location
        val world = base.world ?: return
        spawnRing(base.clone().add(0.0, 0.2, 0.0), radius, 14, Particle.DUST, WARCRY_DUST)
        spawnRing(base.clone().add(0.0, 0.45, 0.0), (radius * 0.75).coerceAtLeast(1.0), 10, Particle.CRIT, null)
        world.playSound(base, Sound.ENTITY_RAVAGER_ROAR, 0.75f, 1.25f)
        world.playSound(base, Sound.BLOCK_ANVIL_LAND, 0.25f, 1.35f)
    }

    fun playFuryExtendBurst(player: Player) {
        val base = player.location
        val world = base.world ?: return
        world.spawnParticle(Particle.FLAME, base.clone().add(0.0, 1.1, 0.0), 8, 0.3, 0.35, 0.3, 0.03)
        world.playSound(base, Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.8f, 1.15f)
        world.playSound(base, Sound.ITEM_SHIELD_BLOCK, 0.55f, 1.45f)
    }

    fun playHymnPulse(player: Player, radius: Double, pulseIndex: Int) {
        val base = player.location
        val world = base.world ?: return
        spawnRing(base.clone().add(0.0, 1.0, 0.0), radius.coerceAtMost(6.0), 12, Particle.DUST, HYMN_DUST)
        world.spawnParticle(Particle.NOTE, base.clone().add(0.0, 1.5, 0.0), 6, 0.8, 0.35, 0.8, 1.0)
        val pitch = (1.0f + pulseIndex * 0.22f).coerceAtMost(2.0f)
        world.playSound(base, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.9f, pitch)
        world.playSound(base, Sound.BLOCK_NOTE_BLOCK_HARP, 0.6f, pitch)
    }

    fun playTempestWake(player: Player, playCastSound: Boolean) {
        val base = player.location
        val world = base.world ?: return
        world.spawnParticle(Particle.SPLASH, base.clone().add(0.0, 0.6, 0.0), 8, 0.4, 0.25, 0.4, 0.04)
        world.spawnParticle(Particle.ELECTRIC_SPARK, base.clone().add(0.0, 0.9, 0.0), 6, 0.35, 0.3, 0.35, 0.03)
        if (playCastSound) {
            world.playSound(base, Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, 0.85f, 1.15f)
            world.playSound(base, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.4f, 1.65f)
        }
    }

    fun playVerdantRoots(player: Player, radius: Double, rootedTargets: List<LivingEntity>) {
        val base = player.location
        val world = base.world ?: return
        spawnRing(base.clone().add(0.0, 0.2, 0.0), radius, 14, Particle.DUST, VERDANT_DUST)
        spawnRing(base.clone().add(0.0, 0.35, 0.0), (radius * 0.65).coerceAtLeast(1.0), 10, Particle.HAPPY_VILLAGER, null)
        for (target in rootedTargets) {
            val loc = target.location
            world.spawnParticle(Particle.HAPPY_VILLAGER, loc.clone().add(0.0, 0.7, 0.0), 4, 0.25, 0.4, 0.25, 0.02)
        }
        world.playSound(base, Sound.BLOCK_AZALEA_LEAVES_BREAK, 1.0f, 0.85f)
        world.playSound(base, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 0.75f, 1.2f)
    }

    fun playIronbarkRecoil(attacker: LivingEntity) {
        val loc = attacker.location
        val world = loc.world ?: return
        world.spawnParticle(Particle.HAPPY_VILLAGER, loc.clone().add(0.0, 1.0, 0.0), 6, 0.25, 0.3, 0.25, 0.02)
        world.playSound(loc, Sound.BLOCK_WOOD_HIT, 0.8f, 0.8f)
    }

    fun playSeerSonarStep(center: Location, radius: Double, playSound: Boolean) {
        val world = center.world ?: return
        spawnRing(center.clone().add(0.0, 0.4, 0.0), radius, 12, Particle.DUST, SEER_DUST)
        spawnRing(center.clone().add(0.0, 0.7, 0.0), radius, 6, Particle.END_ROD, null)
        if (playSound) {
            world.playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.4f)
        }
    }

    fun playForesightDodge(player: Player) {
        val base = player.location
        val world = base.world ?: return
        world.spawnParticle(Particle.END_ROD, base.clone().add(0.0, 1.0, 0.0), 8, 0.3, 0.35, 0.3, 0.03)
        world.spawnParticle(Particle.LARGE_SMOKE, base.clone().add(0.0, 1.0, 0.0), 6, 0.3, 0.35, 0.3, 0.02)
        world.playSound(base, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.55f)
        world.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.6f)
    }

    private fun spawnRing(
        center: Location,
        radius: Double,
        points: Int,
        particle: Particle,
        dust: Particle.DustOptions?,
    ) {
        val world = center.world ?: return
        for (i in 0 until points) {
            val theta = (Math.PI * 2.0 * i) / points
            val x = center.x + cos(theta) * radius
            val z = center.z + sin(theta) * radius
            if (dust != null) {
                world.spawnParticle(particle, x, center.y, z, 1, 0.0, 0.0, 0.0, 0.0, dust)
            } else {
                world.spawnParticle(particle, x, center.y, z, 1, 0.03, 0.03, 0.03, 0.01)
            }
        }
    }
}
