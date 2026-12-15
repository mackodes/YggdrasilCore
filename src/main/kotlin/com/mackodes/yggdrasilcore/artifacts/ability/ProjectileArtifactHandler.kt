package com.mackodes.yggdrasilcore.artifacts.ability

import com.mackodes.yggdrasilcore.artifacts.ArtifactCooldownManager
import com.mackodes.yggdrasilcore.artifacts.ArtifactDefinition
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.EntityType
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.AxisAngle4f
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.EnumSet
import java.util.UUID

class ProjectileArtifactHandler(
    private val plugin: Plugin,
    private val cooldowns: ArtifactCooldownManager,
    private val itemModelProvider: VanillaItemModelProvider,
    private val messages: MessageService,
) {
    private enum class ProjectileKind {
        MJOLNIR_RETURN,
        GUNGNIR_RETURN,
        GUNGNIR_LANCE,
        LAEVATEINN_BOLT,
    }

    private data class ActiveProjectile(
        val ownerId: UUID,
        val kind: ProjectileKind,
        val display: ItemDisplay?,
        val location: Location,
        val velocity: Vector,
        val speed: Double,
        val maxDistance: Double,
        val damage: Double,
        val extraDamage: Double,
        val distanceDamagePerBlock: Double = 0.0,
        val maxDistanceDamageBonus: Double = 0.0,
        val originSlot: Int = -1,
        val thrownItem: ItemStack? = null,
        val lockedTargetId: UUID? = null,
        var distanceTraveled: Double = 0.0,
        var returning: Boolean = false,
        var spinRadians: Float = 0f,
        val hitEntities: MutableSet<UUID> = hashSetOf(),
    )

    private val active = mutableListOf<ActiveProjectile>()
    private var tickTask: BukkitTask? = null

    fun recallActiveByEmptyHand(player: Player): Boolean =
        recallActive(player, setOf(ProjectileKind.MJOLNIR_RETURN, ProjectileKind.GUNGNIR_RETURN, ProjectileKind.GUNGNIR_LANCE))

    private fun recallActive(player: Player, kinds: Set<ProjectileKind>): Boolean {
        val proj = active.firstOrNull { it.ownerId == player.uniqueId && !it.returning && it.kind in kinds }
            ?: return false
        proj.returning = true
        player.world.playSound(player.location, Sound.ITEM_TRIDENT_RETURN, 0.85f, 0.9f)
        return true
    }

    fun triggerMjolnirThrow(player: Player, def: ArtifactDefinition) {
        if (recallActive(player, setOf(ProjectileKind.MJOLNIR_RETURN))) return

        val key = "artifact:${def.id}"
        val remaining = cooldowns.remainingSeconds(player.uniqueId, key)
        if (remaining > 0L) {
            sendCooldown(player, def, remaining)
            return
        }

        val slot = player.inventory.heldItemSlot
        val heldItem = player.inventory.itemInMainHand
        if (heldItem.type.isAir) return
        val taken = heldItem.clone()
        player.inventory.setItem(slot, null)

        cooldowns.applyWithVisual(player, key, def.cooldownSeconds, def.material)
        val origin = player.eyeLocation.clone().add(player.location.direction.multiply(0.8))
        val display = spawnVisualDisplay(origin, def, scale = 0.85f, isSpear = false)
        val dir = player.location.direction.normalize()

        active += ActiveProjectile(
            ownerId = player.uniqueId,
            kind = ProjectileKind.MJOLNIR_RETURN,
            display = display,
            location = origin,
            velocity = dir,
            speed = 1.75,
            maxDistance = def.stats.throwRange,
            damage = def.stats.throwDamage,
            extraDamage = def.stats.throwLightningDamage,
            originSlot = slot,
            thrownItem = taken,
        )
        ensureTicking()
        player.world.playSound(player.location, Sound.ITEM_TRIDENT_THROW, 0.9f, 0.8f)
    }

    fun triggerGungnirThrow(player: Player, def: ArtifactDefinition, isLance: Boolean) {
        if (recallActive(player, setOf(ProjectileKind.GUNGNIR_RETURN, ProjectileKind.GUNGNIR_LANCE))) return

        if (!isLance) {
            val key = "artifact:${def.id}:throw"
            val remaining = cooldowns.remainingSeconds(player.uniqueId, key)
            if (remaining > 0L) {
                sendCooldown(player, def, remaining)
                return
            }
            val slot = player.inventory.heldItemSlot
            val heldItem = player.inventory.itemInMainHand
            if (heldItem.type.isAir) return
            val taken = heldItem.clone()
            player.inventory.setItem(slot, null)

            cooldowns.setCooldown(player.uniqueId, key, def.stats.throwCooldownSeconds)
            val origin = player.eyeLocation.clone().add(player.location.direction.multiply(0.8))
            val display = spawnVisualDisplay(origin, def, scale = 1.15f, isSpear = true)
            val dir = player.location.direction.normalize()

            active += ActiveProjectile(
                ownerId = player.uniqueId,
                kind = ProjectileKind.GUNGNIR_RETURN,
                display = display,
                location = origin,
                velocity = dir,
                speed = 2.2,
                maxDistance = def.stats.throwRange,
                damage = def.stats.throwDamage,
                extraDamage = 0.0,
                distanceDamagePerBlock = def.stats.distanceDamagePerBlock,
                maxDistanceDamageBonus = def.stats.maxDistanceDamageBonus,
                originSlot = slot,
                thrownItem = taken,
            )
            ensureTicking()
            player.world.playSound(player.location, Sound.ITEM_TRIDENT_THROW, 0.9f, 1.35f)
            return
        }

        val key = "artifact:${def.id}:lance"
        val remaining = cooldowns.remainingSeconds(player.uniqueId, key)
        if (remaining > 0L) {
            sendCooldown(player, def, remaining)
            return
        }

        val ray = player.world.rayTraceEntities(
            player.eyeLocation,
            player.location.direction,
            def.stats.lanceRange,
            0.75,
        ) { entity ->
            entity is LivingEntity && entity.uniqueId != player.uniqueId && !entity.isDead
        }
        val locked = ray?.hitEntity as? LivingEntity
        if (locked == null) {
            messages.send(player, "artifacts.gungnir-no-target")
            return
        }

        val slot = player.inventory.heldItemSlot
        val heldItem = player.inventory.itemInMainHand
        if (heldItem.type.isAir) return
        val taken = heldItem.clone()
        player.inventory.setItem(slot, null)

        cooldowns.setCooldown(player.uniqueId, key, def.cooldownSeconds)
        val origin = player.eyeLocation.clone().add(player.location.direction.multiply(0.8))
        val display = spawnVisualDisplay(origin, def, scale = 1.25f, isSpear = true)
        val dir = locked.location.add(0.0, locked.height * 0.5, 0.0).toVector().subtract(origin.toVector()).normalize()

        active += ActiveProjectile(
            ownerId = player.uniqueId,
            kind = ProjectileKind.GUNGNIR_LANCE,
            display = display,
            location = origin,
            velocity = dir,
            speed = 2.5,
            maxDistance = def.stats.lanceRange + 2.0,
            damage = def.stats.lanceDamage,
            extraDamage = 0.0,
            distanceDamagePerBlock = def.stats.distanceDamagePerBlock,
            maxDistanceDamageBonus = def.stats.maxDistanceDamageBonus,
            originSlot = slot,
            thrownItem = taken,
            lockedTargetId = locked.uniqueId,
        )
        ensureTicking()
        player.world.playSound(player.location, Sound.ITEM_TRIDENT_RIPTIDE_3, 0.9f, 1.3f)
        messages.send(
            player,
            "artifacts.gungnir-locked",
            MessageService.placeholder("target", locked.name),
        )
    }

    fun triggerLaevateinnBolt(player: Player, def: ArtifactDefinition) {
        val key = "artifact:${def.id}"
        val remaining = cooldowns.remainingSeconds(player.uniqueId, key)
        if (remaining > 0L) {
            sendCooldown(player, def, remaining)
            return
        }

        cooldowns.applyWithVisual(player, key, def.cooldownSeconds, def.material)
        val origin = player.eyeLocation.clone().add(player.location.direction.multiply(0.8))
        val dir = player.location.direction.normalize()

        active += ActiveProjectile(
            ownerId = player.uniqueId,
            kind = ProjectileKind.LAEVATEINN_BOLT,
            display = null,
            location = origin,
            velocity = dir,
            speed = 1.6,
            maxDistance = def.stats.boltRange,
            damage = def.stats.boltDamage,
            extraDamage = def.stats.undeadFrostBonus,
        )
        ensureTicking()
        player.world.playSound(player.location, Sound.ENTITY_BLAZE_SHOOT, 0.9f, 1.15f)
    }

    fun handleOwnerDeath(player: Player, keepInventory: Boolean, drops: MutableList<ItemStack>) {
        val playerId = player.uniqueId
        active.removeIf { proj ->
            if (proj.ownerId == playerId) {
                if (proj.display != null && proj.display.isValid) proj.display.remove()
                proj.thrownItem?.let { item ->
                    if (keepInventory) {
                        returnItemToOwner(proj, player)
                    } else {
                        drops.add(item)
                    }
                }
                true
            } else {
                false
            }
        }
        if (active.isEmpty()) stopTicking()
    }

    fun cleanupFor(playerId: UUID) {
        val owner = plugin.server.getPlayer(playerId)
        active.removeIf { proj ->
            if (proj.ownerId == playerId) {
                if (proj.display != null && proj.display.isValid) proj.display.remove()
                if (owner != null && owner.isOnline) {
                    returnItemToOwner(proj, owner)
                }
                true
            } else {
                false
            }
        }
        if (active.isEmpty()) stopTicking()
    }

    fun cleanupAll() {
        active.forEach { proj ->
            if (proj.display != null && proj.display.isValid) proj.display.remove()
            plugin.server.getPlayer(proj.ownerId)?.takeIf { it.isOnline }?.let { owner ->
                returnItemToOwner(proj, owner)
            }
        }
        active.clear()
        stopTicking()
    }

    private fun returnItemToOwner(proj: ActiveProjectile, owner: Player) {
        val item = proj.thrownItem ?: return
        val inv = owner.inventory
        if (proj.originSlot in 0 until inv.size) {
            val current = inv.getItem(proj.originSlot)
            if (current == null || current.type.isAir) {
                inv.setItem(proj.originSlot, item)
                return
            }
        }
        val overflow = inv.addItem(item)
        overflow.values.forEach { remaining ->
            owner.world.dropItemNaturally(owner.location, remaining)
        }
    }

    private fun ensureTicking() {
        if (tickTask != null) return
        tickTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { tickAll() },
            1L,
            1L,
        )
    }

    private fun stopTicking() {
        tickTask?.cancel()
        tickTask = null
    }

    private fun tickAll() {
        if (active.isEmpty()) {
            stopTicking()
            return
        }
        val iterator = active.iterator()
        while (iterator.hasNext()) {
            val proj = iterator.next()
            val owner = plugin.server.getPlayer(proj.ownerId)
            if (owner == null || !owner.isOnline) {
                if (proj.display != null && proj.display.isValid) proj.display.remove()
                iterator.remove()
                continue
            }

            if (stepProjectile(proj, owner)) {
                returnItemToOwner(proj, owner)
                if (proj.display != null && proj.display.isValid) proj.display.remove()
                iterator.remove()
            }
        }
        if (active.isEmpty()) stopTicking()
    }

    private fun stepProjectile(proj: ActiveProjectile, owner: Player): Boolean {
        val world = proj.location.world ?: return true
        if (proj.returning) {
            if (owner.world != world) return true
            val handPos = owner.eyeLocation.clone().subtract(0.0, 0.25, 0.0)
            val toHand = handPos.toVector().subtract(proj.location.toVector())
            val dist = toHand.length()
            if (dist <= 1.6) {
                owner.playSound(owner.location, Sound.ITEM_TRIDENT_RETURN, 0.7f, 1.25f)
                return true
            }
            val returnSpeed = maxOf(proj.speed * 1.35, dist * 0.14).coerceAtMost(4.5).coerceAtMost(dist)
            val returnDir = toHand.normalize()
            proj.velocity.copy(returnDir)
            proj.location.add(returnDir.multiply(returnSpeed))
            updateVisual(proj)
            return false
        }

        if (!proj.location.chunk.isLoaded) {
            return if (proj.kind == ProjectileKind.LAEVATEINN_BOLT) {
                true
            } else {
                proj.returning = true
                false
            }
        }

        if (proj.kind == ProjectileKind.GUNGNIR_LANCE && proj.lockedTargetId != null) {
            val target = plugin.server.getEntity(proj.lockedTargetId) as? LivingEntity
            if (target != null && target.isValid && !target.isDead && target.world == world) {
                val aim = target.location.add(0.0, target.height * 0.5, 0.0).toVector()
                    .subtract(proj.location.toVector())
                if (aim.lengthSquared() > 0.01) {
                    proj.velocity.copy(aim.normalize())
                }
            }
        }

        val blockHit = world.rayTraceBlocks(
            proj.location,
            proj.velocity,
            proj.speed,
            FluidCollisionMode.NEVER,
            true,
        )
        val stepDist = blockHit?.hitPosition?.distance(proj.location.toVector()) ?: proj.speed
        val hitResult = world.rayTraceEntities(
            proj.location,
            proj.velocity,
            stepDist,
            0.65,
        ) { entity ->
            entity is LivingEntity &&
                entity.uniqueId != proj.ownerId &&
                !entity.isDead &&
                entity.uniqueId !in proj.hitEntities
        }

        proj.location.add(proj.velocity.clone().multiply(stepDist))
        proj.distanceTraveled += stepDist
        updateVisual(proj)
        spawnTrailParticles(proj)

        val hitLiving = hitResult?.hitEntity as? LivingEntity
        if (hitLiving != null) {
            proj.hitEntities += hitLiving.uniqueId
            applyImpact(proj, owner, hitLiving)
            if (proj.kind == ProjectileKind.LAEVATEINN_BOLT) {
                return true
            }
            if (proj.kind == ProjectileKind.MJOLNIR_RETURN) {
                proj.returning = true
                return false
            }
            if (proj.kind == ProjectileKind.GUNGNIR_LANCE && hitLiving.uniqueId == proj.lockedTargetId) {
                proj.returning = true
                return false
            }
        }

        if (blockHit != null || proj.distanceTraveled >= proj.maxDistance) {
            return if (proj.kind == ProjectileKind.LAEVATEINN_BOLT) {
                world.spawnParticle(Particle.FLAME, proj.location, 12, 0.3, 0.3, 0.3, 0.04)
                true
            } else {
                proj.returning = true
                false
            }
        }
        return false
    }

    private fun applyImpact(proj: ActiveProjectile, owner: Player, target: LivingEntity) {
        when (proj.kind) {
            ProjectileKind.MJOLNIR_RETURN -> {
                target.world.strikeLightningEffect(target.location)
                target.damage(proj.damage + proj.extraDamage, owner)
                target.world.spawnParticle(Particle.ELECTRIC_SPARK, target.location.add(0.0, 1.0, 0.0), 16, 0.4, 0.4, 0.4, 0.05)
            }
            ProjectileKind.GUNGNIR_RETURN,
            ProjectileKind.GUNGNIR_LANCE -> {
                val scaledDamage = computeDistanceScaledDamage(
                    baseDamage = proj.damage,
                    distanceTraveled = proj.distanceTraveled,
                    bonusPerBlock = proj.distanceDamagePerBlock,
                    maxBonus = proj.maxDistanceDamageBonus,
                )
                target.damage(scaledDamage, owner)
                target.world.playSound(target.location, Sound.ITEM_TRIDENT_HIT, 0.9f, 1.15f)
            }
            ProjectileKind.LAEVATEINN_BOLT -> {
                val bonusFactor = if (target.type in UNDEAD_OR_FROST_TYPES) (1.0 + proj.extraDamage) else 1.0
                target.damage(proj.damage * bonusFactor, owner)
                target.fireTicks = maxOf(target.fireTicks, 80)
                target.world.spawnParticle(Particle.FLAME, target.location.add(0.0, 1.0, 0.0), 18, 0.4, 0.4, 0.4, 0.06)
                target.world.playSound(target.location, Sound.ENTITY_BLAZE_HURT, 0.9f, 1.0f)
            }
        }
    }

    private fun spawnVisualDisplay(origin: Location, def: ArtifactDefinition, scale: Float, isSpear: Boolean): ItemDisplay {
        val initialLoc = origin.clone()
        return origin.world!!.spawn(initialLoc, ItemDisplay::class.java) { display ->
            val stack = itemModelProvider.apply(DataItemBuilder(def.material), def.visual).build()
            display.setItemStack(stack)
            display.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.NONE
            display.isPersistent = false
            display.teleportDuration = 1
            display.interpolationDuration = 1
            val leftRot = if (isSpear) {
                Quaternionf().rotateX(SPEAR_PITCH_RADIANS)
            } else {
                Quaternionf()
            }
            display.transformation = Transformation(
                Vector3f(0f, 0f, 0f),
                leftRot,
                Vector3f(scale, scale, scale),
                Quaternionf(),
            )
        }
    }

    private fun updateVisual(proj: ActiveProjectile) {
        val display = proj.display ?: return
        if (!display.isValid) return
        val look = proj.location.clone()
        look.direction = proj.velocity
        display.teleport(look)
        val t = display.transformation
        when (proj.kind) {
            ProjectileKind.MJOLNIR_RETURN -> {
                proj.spinRadians += 0.9f
                display.transformation = Transformation(
                    t.translation,
                    AxisAngle4f(proj.spinRadians, 1f, 0.2f, 0f),
                    t.scale,
                    AxisAngle4f(0f, 0f, 1f, 0f),
                )
            }
            ProjectileKind.GUNGNIR_RETURN,
            ProjectileKind.GUNGNIR_LANCE -> {
                proj.spinRadians += 0.45f
                display.transformation = Transformation(
                    t.translation,
                    Quaternionf().rotateX(SPEAR_PITCH_RADIANS).rotateY(proj.spinRadians),
                    t.scale,
                    Quaternionf(),
                )
            }
            ProjectileKind.LAEVATEINN_BOLT -> Unit
        }
    }

    private fun spawnTrailParticles(proj: ActiveProjectile) {
        val world = proj.location.world ?: return
        when (proj.kind) {
            ProjectileKind.MJOLNIR_RETURN ->
                world.spawnParticle(Particle.ELECTRIC_SPARK, proj.location, 2, 0.1, 0.1, 0.1, 0.01)
            ProjectileKind.GUNGNIR_RETURN ->
                world.spawnParticle(Particle.END_ROD, proj.location, 1, 0.0, 0.0, 0.0, 0.0)
            ProjectileKind.GUNGNIR_LANCE ->
                world.spawnParticle(Particle.END_ROD, proj.location, 3, 0.08, 0.08, 0.08, 0.01)
            ProjectileKind.LAEVATEINN_BOLT -> {
                world.spawnParticle(Particle.FLAME, proj.location, 3, 0.08, 0.08, 0.08, 0.01)
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, proj.location, 1, 0.05, 0.05, 0.05, 0.01)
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

    companion object {
        private val SPEAR_PITCH_RADIANS = Math.toRadians(90.0).toFloat()

        fun computeDistanceScaledDamage(
            baseDamage: Double,
            distanceTraveled: Double,
            bonusPerBlock: Double,
            maxBonus: Double,
        ): Double {
            if (bonusPerBlock <= 0.0 || distanceTraveled <= 0.0) return baseDamage
            val rawBonus = distanceTraveled * bonusPerBlock
            val capped = if (maxBonus > 0.0) rawBonus.coerceAtMost(maxBonus) else rawBonus
            return baseDamage + capped
        }

        private val UNDEAD_OR_FROST_TYPES = EnumSet.of(
            EntityType.ZOMBIE,
            EntityType.HUSK,
            EntityType.DROWNED,
            EntityType.ZOMBIE_VILLAGER,
            EntityType.ZOMBIFIED_PIGLIN,
            EntityType.SKELETON,
            EntityType.WITHER_SKELETON,
            EntityType.STRAY,
            EntityType.BOGGED,
            EntityType.PHANTOM,
            EntityType.WITHER,
            EntityType.SKELETON_HORSE,
            EntityType.ZOMBIE_HORSE,
            EntityType.ZOGLIN,
            EntityType.POLAR_BEAR,
            EntityType.SNOW_GOLEM,
            EntityType.BREEZE,
        )
    }
}
