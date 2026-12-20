package com.mackodes.yggdrasilcore.mobs

import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Vector
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class ActiveNorseMob(
    val definition: NorseMobDefinition,
    val entity: LivingEntity,
    val level: Int,
) {
    var nextSkillMillis: Long = System.currentTimeMillis() + 3000L
    var rushUsed: Boolean = false
}

class MobManager(
    private val plugin: Plugin,
    private val registry: MobRegistry,
    private val itemGrantRegistry: ItemGrantRegistry,
    private val keys: PluginKeys,
    private val messages: MessageService,
) {
    private val activeElites = ConcurrentHashMap<UUID, ActiveNorseMob>()
    private var tickTask: BukkitTask? = null

    fun start() {
        startTicker()
    }

    fun reload() {
        startTicker()
    }

    fun stop() {
        tickTask?.cancel()
        tickTask = null
        activeElites.clear()
    }

    fun activeEliteCount(): Int = activeElites.size

    fun getActiveElite(entityId: UUID): ActiveNorseMob? = activeElites[entityId]

    fun countElitesInChunk(worldId: UUID, chunkX: Int, chunkZ: Int): Int {
        var count = 0
        for (mob in activeElites.values) {
            val e = mob.entity
            if (!e.isValid || e.isDead) continue
            if (e.world.uid == worldId && (e.location.blockX shr 4) == chunkX && (e.location.blockZ shr 4) == chunkZ) {
                count++
            }
        }
        return count
    }

    fun setLevelRange(newMin: Int, newMax: Int): Pair<Int, Int> {
        val oldMin = registry.settings.minLevel
        val oldMax = registry.settings.maxLevel
        registry.updateRange(newMin, newMax)
        val updatedMin = registry.settings.minLevel
        val updatedMax = registry.settings.maxLevel

        if (registry.settings.announceRangeChange && (updatedMin != oldMin || updatedMax != oldMax)) {
            val increased = MobScalingFormula.isDifficultyIncrease(oldMin, oldMax, updatedMin, updatedMax)
            if (increased) {
                Bukkit.broadcast(
                    messages.prefixed(
                        "mobs.range-increased-broadcast",
                        MessageService.placeholder("min", updatedMin.toString()),
                        MessageService.placeholder("max", updatedMax.toString()),
                    ),
                )
                plugin.server.onlinePlayers.forEach { player ->
                    messages.title(
                        player,
                        messages.raw("mobs.range-increased-title"),
                        messages.raw("mobs.range-increased-subtitle"),
                        Duration.ofMillis(350),
                        Duration.ofMillis(2600),
                        Duration.ofMillis(500),
                        MessageService.placeholder("min", updatedMin.toString()),
                        MessageService.placeholder("max", updatedMax.toString()),
                    )
                    player.playSound(player.location, Sound.ENTITY_WITHER_AMBIENT, 0.9f, 0.7f)
                }
            } else {
                Bukkit.broadcast(
                    messages.prefixed(
                        "mobs.range-changed-broadcast",
                        MessageService.placeholder("min", updatedMin.toString()),
                        MessageService.placeholder("max", updatedMax.toString()),
                    ),
                )
            }
        }
        return updatedMin to updatedMax
    }

    fun setScalingEnabled(enabled: Boolean) {
        registry.setScalingEnabled(enabled)
    }

    fun clearAllElites(): Int {
        val snapshot = activeElites.values.toList()
        activeElites.clear()
        var removed = 0
        snapshot.forEach { mob ->
            if (mob.entity.isValid) {
                mob.entity.remove()
                removed++
            }
        }
        return removed
    }

    fun applyHostileScaling(entity: LivingEntity, level: Int) {
        val settings = registry.settings
        val hpMult = MobScalingFormula.healthMultiplier(level, settings)
        val dmgMult = MobScalingFormula.damageMultiplier(level, settings)
        val bonusArmor = MobScalingFormula.bonusArmor(level, settings)

        entity.getAttribute(Attribute.MAX_HEALTH)?.let { attr ->
            attr.baseValue = attr.baseValue * hpMult
            entity.health = attr.value
        }
        entity.getAttribute(Attribute.ATTACK_DAMAGE)?.let { attr ->
            attr.baseValue = attr.baseValue * dmgMult
        }
        if (bonusArmor > 0.0) {
            entity.getAttribute(Attribute.ARMOR)?.let { attr ->
                attr.baseValue = (attr.baseValue + bonusArmor).coerceAtMost(24.0)
            }
        }

        entity.persistentDataContainer.set(keys.mobLevel, PersistentDataType.INTEGER, level)

        if (settings.showHostileLevelTag && entity.customName() == null) {
            val typeName = formatEntityName(entity.type.name)
            entity.customName(messages.parse("<gray>[Lv.$level]</gray> <white>$typeName</white>"))
            entity.isCustomNameVisible = false
        }
    }

    fun spawnNorseElite(def: NorseMobDefinition, location: Location, level: Int): ActiveNorseMob? {
        val world = location.world ?: return null
        val spawned = world.spawnEntity(location, def.carrier) as? LivingEntity ?: return null
        val settings = registry.settings

        val hpMult = MobScalingFormula.healthMultiplier(level, settings)
        val dmgMult = MobScalingFormula.damageMultiplier(level, settings)
        val bonusArmor = MobScalingFormula.bonusArmor(level, settings)

        spawned.customName(messages.parse("<gold>[Lv.$level]</gold> ${def.displayName}"))
        spawned.isCustomNameVisible = true

        spawned.getAttribute(Attribute.MAX_HEALTH)?.let { attr ->
            attr.baseValue = def.baseHealth * hpMult
            spawned.health = attr.value
        }
        spawned.getAttribute(Attribute.ATTACK_DAMAGE)?.baseValue = def.baseDamage * dmgMult
        spawned.getAttribute(Attribute.ARMOR)?.baseValue = (def.baseArmor + bonusArmor).coerceAtMost(24.0)
        spawned.getAttribute(Attribute.MOVEMENT_SPEED)?.baseValue = def.movementSpeed
        spawned.getAttribute(Attribute.SCALE)?.baseValue = def.scale

        spawned.equipment?.let { eq ->
            def.weapon?.let {
                eq.setItemInMainHand(ItemStack.of(it))
                eq.setDropChance(EquipmentSlot.HAND, 0f)
            }
            def.helmet?.let {
                eq.setHelmet(ItemStack.of(it))
                eq.setDropChance(EquipmentSlot.HEAD, 0f)
            }
            def.chestplate?.let {
                eq.setChestplate(ItemStack.of(it))
                eq.setDropChance(EquipmentSlot.CHEST, 0f)
            }
        }

        val pdc = spawned.persistentDataContainer
        pdc.set(keys.norseMobId, PersistentDataType.STRING, def.id)
        pdc.set(keys.mobLevel, PersistentDataType.INTEGER, level)

        val active = ActiveNorseMob(def, spawned, level)
        activeElites[spawned.uniqueId] = active
        return active
    }

    fun handleEliteOnHit(elite: ActiveNorseMob, victim: Player) {
        val now = System.currentTimeMillis()
        if (now < elite.nextSkillMillis) return
        val def = elite.definition

        when (def.skill) {
            NorseMobSkill.GRAVE_CLEAVE -> {
                elite.nextSkillMillis = now + def.skillCooldownSeconds * 1000L
                victim.addPotionEffect(PotionEffect(PotionEffectType.WEAKNESS, 60, 0, false, true, true))
                victim.world.spawnParticle(Particle.SWEEP_ATTACK, victim.location.add(0.0, 1.0, 0.0), 3, 0.4, 0.2, 0.4, 0.0)
                victim.world.playSound(victim.location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 0.7f)
            }
            NorseMobSkill.CHILLING_VOLLEY -> {
                elite.nextSkillMillis = now + def.skillCooldownSeconds * 1000L
                victim.freezeTicks = maxOf(victim.freezeTicks, 140)
                victim.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 60, 1, false, true, true))
                victim.world.spawnParticle(Particle.SNOWFLAKE, victim.location.add(0.0, 1.0, 0.0), 12, 0.5, 0.6, 0.5, 0.04)
                victim.world.playSound(victim.location, Sound.ENTITY_PLAYER_HURT_FREEZE, 0.9f, 1.1f)
            }
            NorseMobSkill.SOUL_SIPHON -> {
                elite.nextSkillMillis = now + def.skillCooldownSeconds * 1000L
                victim.addPotionEffect(PotionEffect(PotionEffectType.WITHER, 80, 0, false, true, true))
                val maxHp = elite.entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: def.baseHealth
                elite.entity.health = (elite.entity.health + 6.0).coerceAtMost(maxHp)
                victim.world.spawnParticle(Particle.SOUL, victim.location.add(0.0, 1.1, 0.0), 10, 0.4, 0.5, 0.4, 0.03)
                victim.world.playSound(victim.location, Sound.PARTICLE_SOUL_ESCAPE, 1.0f, 0.8f)
            }
            NorseMobSkill.TIDAL_PULL -> {
                elite.nextSkillMillis = now + def.skillCooldownSeconds * 1000L
                victim.addPotionEffect(PotionEffect(PotionEffectType.MINING_FATIGUE, 60, 0, false, true, true))
                victim.world.spawnParticle(Particle.SPLASH, victim.location.add(0.0, 1.0, 0.0), 16, 0.5, 0.5, 0.5, 0.08)
                victim.world.playSound(victim.location, Sound.ENTITY_PLAYER_SPLASH, 0.9f, 0.9f)
            }
            else -> Unit
        }
    }

    fun handleEliteDeath(entity: LivingEntity) {
        val elite = activeElites.remove(entity.uniqueId)
        val def = elite?.definition ?: run {
            val id = entity.persistentDataContainer.get(keys.norseMobId, PersistentDataType.STRING) ?: return
            registry.get(id) ?: return
        }
        val loc = entity.location
        val world = loc.world ?: return
        val rng = ThreadLocalRandom.current()

        def.drops.forEach { drop ->
            if (drop.chance < 1.0 && rng.nextDouble() > drop.chance) return@forEach
            val amount = if (drop.max > drop.min) rng.nextInt(drop.min, drop.max + 1) else drop.min
            val stack = itemGrantRegistry.resolve(drop.item, amount) ?: return@forEach
            world.dropItemNaturally(loc, stack)
        }
    }

    private fun startTicker() {
        tickTask?.cancel()
        val interval = registry.settings.skillTickIntervalTicks
        tickTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tickActiveElites() },
            interval,
            interval,
        )
    }

    private fun tickActiveElites() {
        if (activeElites.isEmpty()) return
        val now = System.currentTimeMillis()
        val iterator = activeElites.entries.iterator()

        while (iterator.hasNext()) {
            val (_, elite) = iterator.next()
            val entity = elite.entity
            if (!entity.isValid || entity.isDead) {
                iterator.remove()
                continue
            }

            if (elite.definition.skill == NorseMobSkill.VALHALLA_RUSH && !elite.rushUsed) {
                val maxHp = entity.getAttribute(Attribute.MAX_HEALTH)?.value ?: elite.definition.baseHealth
                if (entity.health <= maxHp * 0.5) {
                    elite.rushUsed = true
                    entity.addPotionEffect(PotionEffect(PotionEffectType.SPEED, 100, 1, false, true, true))
                    entity.addPotionEffect(PotionEffect(PotionEffectType.STRENGTH, 100, 0, false, true, true))
                    entity.world.spawnParticle(Particle.CRIT, entity.location.add(0.0, 1.2, 0.0), 18, 0.6, 0.6, 0.6, 0.08)
                    entity.world.playSound(entity.location, Sound.ENTITY_VINDICATOR_CELEBRATE, 1.0f, 0.85f)
                }
                continue
            }

            if (now < elite.nextSkillMillis) continue
            val mob = entity as? Mob ?: continue
            val target = mob.target as? Player ?: continue
            if (!isValidTarget(target) || target.world != entity.world) continue

            val distSq = target.location.distanceSquared(entity.location)
            when (elite.definition.skill) {
                NorseMobSkill.WYRD_HEX -> if (distSq <= 256.0) castWyrdHex(elite, target, now)
                NorseMobSkill.TIDAL_PULL -> if (distSq in 25.0..196.0) castTidalPull(elite, target, now)
                NorseMobSkill.EMBER_NOVA -> if (distSq <= 196.0) castEmberNova(elite, now)
                NorseMobSkill.VALKYRIE_DIVE -> if (distSq in 36.0..400.0) castValkyrieDive(elite, target, now)
                else -> Unit
            }
        }
    }

    private fun castWyrdHex(elite: ActiveNorseMob, target: Player, now: Long) {
        elite.nextSkillMillis = now + elite.definition.skillCooldownSeconds * 1000L
        val spot = target.location.clone()
        ringParticles(spot.clone().add(0.0, 0.25, 0.0), 3.0, Particle.WITCH, 16)
        spot.world?.playSound(spot, Sound.ENTITY_WITCH_AMBIENT, 1.0f, 0.7f)

        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                if (!elite.entity.isValid || elite.entity.isDead) return@Runnable
                val world = spot.world ?: return@Runnable
                ringParticles(spot.clone().add(0.0, 0.4, 0.0), 3.0, Particle.DRAGON_BREATH, 16)
                world.playSound(spot, Sound.ENTITY_SPLASH_POTION_BREAK, 0.9f, 0.7f)
                if (isValidTarget(target) && target.world == world && target.location.distanceSquared(spot) <= 10.24) {
                    target.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, 40, 0, false, true, true))
                    target.addPotionEffect(PotionEffect(PotionEffectType.POISON, 60, 0, false, true, true))
                }
            },
            18L,
        )
    }

    private fun castTidalPull(elite: ActiveNorseMob, target: Player, now: Long) {
        elite.nextSkillMillis = now + elite.definition.skillCooldownSeconds * 1000L
        val pull = elite.entity.location.toVector().subtract(target.location.toVector()).setY(0.0)
        if (pull.lengthSquared() > 1e-4) {
            target.velocity = target.velocity.add(pull.normalize().multiply(0.75).setY(0.25))
        }
        target.addPotionEffect(PotionEffect(PotionEffectType.MINING_FATIGUE, 60, 0, false, true, true))
        target.world.spawnParticle(Particle.SPLASH, target.location.add(0.0, 1.0, 0.0), 18, 0.6, 0.6, 0.6, 0.1)
        target.world.playSound(target.location, Sound.ENTITY_DROWNED_SHOOT, 1.0f, 0.8f)
    }

    private fun castEmberNova(elite: ActiveNorseMob, now: Long) {
        elite.nextSkillMillis = now + elite.definition.skillCooldownSeconds * 1000L
        val origin = elite.entity.location.clone()
        ringParticles(origin.clone().add(0.0, 0.3, 0.0), 4.5, Particle.FLAME, 20)
        origin.world?.playSound(origin, Sound.ENTITY_BLAZE_AMBIENT, 1.0f, 0.65f)

        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                if (!elite.entity.isValid || elite.entity.isDead) return@Runnable
                val center = elite.entity.location
                val world = center.world ?: return@Runnable
                world.playSound(center, Sound.ENTITY_BLAZE_SHOOT, 1.1f, 0.7f)
                ringParticles(center.clone().add(0.0, 0.6, 0.0), 4.5, Particle.FLAME, 24)
                val dmg = 7.0 * MobScalingFormula.damageMultiplier(elite.level, registry.settings)
                val mob = elite.entity as? Mob
                val target = mob?.target as? Player
                if (target != null && isValidTarget(target) && target.world == world && target.location.distanceSquared(center) <= 22.0) {
                    target.damage(dmg, elite.entity)
                    target.fireTicks = maxOf(target.fireTicks, 80)
                }
            },
            18L,
        )
    }

    private fun castValkyrieDive(elite: ActiveNorseMob, target: Player, now: Long) {
        elite.nextSkillMillis = now + elite.definition.skillCooldownSeconds * 1000L
        val spot = target.location.clone()
        val leap = spot.toVector().subtract(elite.entity.location.toVector())
        if (leap.lengthSquared() > 1e-4) {
            elite.entity.velocity = leap.normalize().multiply(1.35).setY(0.55)
        }
        ringParticles(spot.clone().add(0.0, 0.3, 0.0), 4.2, Particle.ELECTRIC_SPARK, 18)
        elite.entity.world.playSound(elite.entity.location, Sound.ENTITY_PHANTOM_FLAP, 1.2f, 0.9f)

        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable {
                if (!elite.entity.isValid || elite.entity.isDead) return@Runnable
                val world = spot.world ?: return@Runnable
                world.spawnParticle(Particle.ELECTRIC_SPARK, spot.clone().add(0.0, 0.8, 0.0), 22, 1.4, 0.8, 1.4, 0.08)
                world.playSound(spot, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.8f, 1.3f)
                val dmg = 8.0 * MobScalingFormula.damageMultiplier(elite.level, registry.settings)
                if (isValidTarget(target) && target.world == world && target.location.distanceSquared(spot) <= 20.25) {
                    target.damage(dmg, elite.entity)
                    target.velocity = target.velocity.add(Vector(0.0, 0.45, 0.0))
                }
            },
            16L,
        )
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

    private fun isValidTarget(player: Player): Boolean =
        player.isValid &&
            !player.isDead &&
            player.gameMode != GameMode.CREATIVE &&
            player.gameMode != GameMode.SPECTATOR

    private fun formatEntityName(enumName: String): String =
        enumName.lowercase().split('_').joinToString(" ") { part ->
            part.replaceFirstChar { it.uppercase() }
        }
}
