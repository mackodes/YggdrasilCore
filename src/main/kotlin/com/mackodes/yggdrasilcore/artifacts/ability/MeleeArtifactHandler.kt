package com.mackodes.yggdrasilcore.artifacts.ability

import com.mackodes.yggdrasilcore.artifacts.ArtifactCooldownManager
import com.mackodes.yggdrasilcore.artifacts.ArtifactDefinition
import com.mackodes.yggdrasilcore.artifacts.ArtifactRegistry
import com.mackodes.yggdrasilcore.artifacts.ArtifactType
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.module.BossEntityTag
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.EntityType
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Vindicator
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class MeleeArtifactHandler(
    private val plugin: Plugin,
    private val registry: ArtifactRegistry,
    private val cooldowns: ArtifactCooldownManager,
    private val bossEntityTag: BossEntityTag,
    private val keys: PluginKeys,
    private val messages: MessageService,
    private val isHostileTarget: (Player, LivingEntity) -> Boolean = { _, _ -> true },
) {
    private data class SummonEntry(
        val ownerId: UUID,
        val entity: Vindicator,
        val expiresAtMs: Long,
    )

    private val summons = ConcurrentHashMap<UUID, SummonEntry>()
    private var auraTask: BukkitTask? = null

    fun start() {
        stop()
        auraTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tick() },
            15L,
            15L,
        )
    }

    fun stop() {
        auraTask?.cancel()
        auraTask = null
        summons.values.forEach { entry ->
            if (entry.entity.isValid) entry.entity.remove()
        }
        summons.clear()
    }

    fun isSummonedMinion(entityId: UUID): Boolean = summons.containsKey(entityId)

    fun summonOwnerId(entity: org.bukkit.entity.Entity): UUID? {
        val raw = entity.persistentDataContainer.get(keys.artifactSummonOwner, PersistentDataType.STRING) ?: return null
        return try {
            UUID.fromString(raw)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun cleanupSummonsFor(ownerId: UUID) {
        summons.entries.removeIf { (_, entry) ->
            if (entry.ownerId == ownerId) {
                if (entry.entity.isValid) entry.entity.remove()
                true
            } else {
                false
            }
        }
    }

    fun directSummonsToTarget(owner: Player, target: LivingEntity) {
        if (target.uniqueId == owner.uniqueId) return
        summons.values.forEach { entry ->
            if (entry.ownerId == owner.uniqueId && entry.entity.isValid && !entry.entity.isDead) {
                entry.entity.target = target
            }
        }
    }

    fun applyMeleeHit(attacker: Player, target: LivingEntity, def: ArtifactDefinition, currentDamage: Double): Double {
        var damage = currentDamage
        when (def.type) {
            ArtifactType.MJOLNIR -> {
                if (attacker.fallDistance >= def.stats.smashMinFall) {
                    target.world.strikeLightningEffect(target.location)
                    damage += def.stats.smashLightningDamage
                    target.world.spawnParticle(Particle.ELECTRIC_SPARK, target.location.add(0.0, 1.0, 0.0), 16, 0.5, 0.5, 0.5, 0.05)
                }
            }
            ArtifactType.TYRFING -> {
                damage += def.stats.bonusMeleeDamage
            }
            ArtifactType.GRAM -> {
                if (bossEntityTag.customBossId(target) != null ||
                    target.type == EntityType.ENDER_DRAGON ||
                    target.type == EntityType.WITHER
                ) {
                    damage *= (1.0 + def.stats.bossDamageMultiplier)
                }
            }
            ArtifactType.SKOFNUNG -> {
                val maxHp = attacker.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
                val isCritical = attacker.fallDistance > 0.0f &&
                    !attacker.isInWater &&
                    !attacker.isClimbing &&
                    !attacker.hasPotionEffect(PotionEffectType.BLINDNESS)
                if (isCritical && (attacker.health / maxHp) < def.stats.lowHpThreshold) {
                    damage *= (1.0 + def.stats.lowHpCritBonus)
                    target.world.spawnParticle(Particle.SOUL, target.location.add(0.0, 1.0, 0.0), 10, 0.3, 0.4, 0.3, 0.03)
                }
            }
            ArtifactType.LAEVATEINN -> {
                if (def.stats.meleeIgniteTicks > 0) {
                    target.fireTicks = maxOf(target.fireTicks, def.stats.meleeIgniteTicks)
                }
            }
            else -> Unit
        }
        return damage
    }

    fun triggerGramCleave(player: Player, def: ArtifactDefinition) {
        val key = "artifact:${def.id}"
        val remaining = cooldowns.remainingSeconds(player.uniqueId, key)
        if (remaining > 0L) {
            sendCooldown(player, def, remaining)
            return
        }

        cooldowns.applyWithVisual(player, key, def.cooldownSeconds, def.material)
        val range = def.stats.cleaveRange
        val origin = player.location
        val forward = origin.direction.setY(0.0).normalize()
        val sweepLoc = player.eyeLocation.clone().add(player.location.direction.multiply(1.8))

        player.world.spawnParticle(Particle.SWEEP_ATTACK, sweepLoc, 3, 0.6, 0.2, 0.6, 0.0)
        player.world.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.85f)

        player.getNearbyEntities(range, 3.0, range)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != player.uniqueId && !it.isDead && isHostileTarget(player, it) }
            .filter { target ->
                val toTarget = target.location.toVector().subtract(origin.toVector()).setY(0.0)
                toTarget.lengthSquared() <= 0.25 || toTarget.normalize().dot(forward) >= 0.35
            }
            .take(6)
            .forEach { target ->
                target.damage(def.stats.cleaveDamage, player)
                if (target is Player) {
                    target.setCooldown(Material.SHIELD, def.stats.shieldDisableTicks)
                    if (target.isBlocking) {
                        target.clearActiveItem()
                        target.world.playSound(target.location, Sound.ITEM_SHIELD_BREAK, 0.9f, 1.0f)
                    }
                }
            }
    }

    fun triggerHofundFlash(player: Player, def: ArtifactDefinition) {
        val key = "artifact:${def.id}"
        val remaining = cooldowns.remainingSeconds(player.uniqueId, key)
        if (remaining > 0L) {
            sendCooldown(player, def, remaining)
            return
        }

        cooldowns.applyWithVisual(player, key, def.cooldownSeconds, def.material)
        val radius = def.stats.flashRadius
        player.addPotionEffect(PotionEffect(PotionEffectType.SPEED, def.stats.speedTicks, 1, true, false, true))

        player.getNearbyEntities(radius, radius, radius)
            .filterIsInstance<LivingEntity>()
            .filter { it.uniqueId != player.uniqueId && !it.isDead && isHostileTarget(player, it) }
            .forEach { target ->
                target.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, def.stats.blindTicks, 0, true, true, true))
            }

        player.world.spawnParticle(Particle.FLASH, player.location.add(0.0, 1.0, 0.0), 1)
        player.world.spawnParticle(Particle.END_ROD, player.location.add(0.0, 1.1, 0.0), 20, 1.2, 0.6, 1.2, 0.05)
        player.world.playSound(player.location, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.5f)
    }

    fun triggerSkofnungSummons(player: Player, def: ArtifactDefinition) {
        val key = "artifact:${def.id}"
        val remaining = cooldowns.remainingSeconds(player.uniqueId, key)
        if (remaining > 0L) {
            sendCooldown(player, def, remaining)
            return
        }

        cooldowns.applyWithVisual(player, key, def.cooldownSeconds, def.material)
        cleanupSummonsFor(player.uniqueId)

        val world = player.world
        val expiresAt = System.currentTimeMillis() + (def.stats.summonDurationTicks * 50L)
        val count = def.stats.summonCount
        val ownerString = player.uniqueId.toString()

        repeat(count) { idx ->
            val offsetX = if (idx % 2 == 0) -1.2 else 1.2
            val spawnLoc = player.location.clone().add(offsetX, 0.1, 0.8)
            val berserker = world.spawn(spawnLoc, Vindicator::class.java) { mob ->
                mob.isPersistent = false
                mob.lootTable = null
                mob.getAttribute(Attribute.MAX_HEALTH)?.baseValue = def.stats.summonMaxHealth
                mob.health = def.stats.summonMaxHealth
                mob.getAttribute(Attribute.ATTACK_DAMAGE)?.baseValue = def.stats.summonAttackDamage
                mob.equipment.setItemInMainHand(ItemStack.of(Material.IRON_AXE))
                mob.equipment.itemInMainHandDropChance = 0f
                mob.addPotionEffect(PotionEffect(PotionEffectType.SPEED, def.stats.summonDurationTicks, 0, true, false, false))
                mob.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, def.stats.summonDurationTicks, 0, true, false, false))
                mob.persistentDataContainer.set(keys.artifactSummonOwner, PersistentDataType.STRING, ownerString)
            }
            summons[berserker.uniqueId] = SummonEntry(player.uniqueId, berserker, expiresAt)
        }

        world.spawnParticle(Particle.SOUL, player.location.add(0.0, 1.0, 0.0), 18, 0.8, 0.5, 0.8, 0.04)
        world.playSound(player.location, Sound.ENTITY_VEX_CHARGE, 0.9f, 0.7f)
        messages.send(player, "artifacts.skofnung-summon")
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        summons.entries.removeIf { (_, entry) ->
            val owner = plugin.server.getPlayer(entry.ownerId)
            if (now >= entry.expiresAtMs || !entry.entity.isValid || entry.entity.isDead || owner == null || !owner.isOnline || owner.isDead) {
                if (entry.entity.isValid) {
                    entry.entity.world.spawnParticle(Particle.SMOKE, entry.entity.location.add(0.0, 1.0, 0.0), 8, 0.3, 0.4, 0.3, 0.02)
                    entry.entity.remove()
                }
                true
            } else {
                false
            }
        }

        val warmGold = Particle.DustOptions(Color.fromRGB(255, 215, 110), 0.9f)
        plugin.server.onlinePlayers.forEach { player ->
            if (player.isDead) return@forEach
            val held = registry.resolve(player.inventory.itemInMainHand)
            if (held?.type == ArtifactType.HOFUND) {
                player.world.spawnParticle(Particle.DUST, player.location.add(0.0, 1.0, 0.0), 2, 0.35, 0.4, 0.35, 0.0, warmGold)
            }
        }
    }

    private fun sendCooldown(player: Player, def: ArtifactDefinition, remaining: Long) {
        val plain = def.displayName.replace(Regex("<[^>]+>"), "").ifBlank { def.id }
        messages.send(
            player,
            "artifacts.cooldown",
            MessageService.placeholder("artifact", plain),
            MessageService.placeholder("remaining", remaining.toString()),
        )
    }
}
