package com.mackodes.yggdrasilcore.core.model

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.ItemDisplay
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Vector3f
import java.util.ArrayDeque
import java.util.UUID

sealed interface RigPartSpec {
    val offsetX: Double
    val offsetY: Double
    val offsetZ: Double
    val scaleX: Float
    val scaleY: Float
    val scaleZ: Float
    val pitchDegrees: Float
    val yawDegrees: Float

    data class ItemPart(
        val material: Material,
        val visual: ItemVisualSpec = ItemVisualSpec(),
        override val offsetX: Double = 0.0,
        override val offsetY: Double = 0.0,
        override val offsetZ: Double = 0.0,
        override val scaleX: Float = 1f,
        override val scaleY: Float = 1f,
        override val scaleZ: Float = 1f,
        override val pitchDegrees: Float = 0f,
        override val yawDegrees: Float = 0f,
    ) : RigPartSpec

    data class BlockPart(
        val material: Material,
        override val offsetX: Double = 0.0,
        override val offsetY: Double = 0.0,
        override val offsetZ: Double = 0.0,
        override val scaleX: Float = 1f,
        override val scaleY: Float = 1f,
        override val scaleZ: Float = 1f,
        override val pitchDegrees: Float = 0f,
        override val yawDegrees: Float = 0f,
    ) : RigPartSpec
}

data class DisplayRigSpec(
    val parts: List<RigPartSpec>,
    val segmentedSpine: Boolean = false,
    val segmentSpacing: Double = 1.2,
    val interpolationTicks: Int = 2,
)

class ActiveDisplayRig(
    val ownerId: UUID,
    private val spec: DisplayRigSpec,
    private val displays: List<Display>,
) {
    private val trail = ArrayDeque<Location>()

    fun sync(anchor: Location) {
        if (spec.segmentedSpine) {
            syncSegmented(anchor)
        } else {
            syncRigid(anchor)
        }
    }

    private fun syncRigid(anchor: Location) {
        val yawRad = Math.toRadians(anchor.yaw.toDouble())
        val cos = kotlin.math.cos(yawRad)
        val sin = kotlin.math.sin(yawRad)

        displays.forEachIndexed { index, display ->
            if (!display.isValid) return@forEachIndexed
            val part = spec.parts.getOrNull(index) ?: return@forEachIndexed
            val rotatedX = part.offsetX * cos - part.offsetZ * sin
            val rotatedZ = part.offsetX * sin + part.offsetZ * cos
            val target = Location(
                anchor.world,
                anchor.x + rotatedX,
                anchor.y + part.offsetY,
                anchor.z + rotatedZ,
                anchor.yaw + part.yawDegrees,
                part.pitchDegrees,
            )
            display.teleport(target)
        }
    }

    private fun syncSegmented(anchor: Location) {
        val head = trail.peekFirst()
        if (head == null || head.world != anchor.world || head.distanceSquared(anchor) >= 0.04) {
            trail.addFirst(anchor.clone())
            val maxSamples = (displays.size * 8).coerceAtLeast(24)
            while (trail.size > maxSamples) {
                trail.removeLast()
            }
        }

        val samples = trail.toList()
        displays.forEachIndexed { index, display ->
            if (!display.isValid) return@forEachIndexed
            val part = spec.parts.getOrNull(index) ?: return@forEachIndexed
            val targetDistance = index * spec.segmentSpacing
            val sampled = sampleAlongTrail(samples, targetDistance) ?: anchor
            val target = sampled.clone().add(0.0, part.offsetY, 0.0)
            target.yaw = sampled.yaw + part.yawDegrees
            target.pitch = part.pitchDegrees
            display.teleport(target)
        }
    }

    private fun sampleAlongTrail(samples: List<Location>, distance: Double): Location? {
        if (samples.isEmpty()) return null
        if (distance <= 0.0 || samples.size == 1) return samples.first()
        var walked = 0.0
        for (i in 0 until samples.lastIndex) {
            val a = samples[i]
            val b = samples[i + 1]
            if (a.world != b.world) return a
            val seg = a.distance(b)
            if (walked + seg >= distance && seg > 1e-4) {
                val t = (distance - walked) / seg
                val x = a.x + (b.x - a.x) * t
                val y = a.y + (b.y - a.y) * t
                val z = a.z + (b.z - a.z) * t
                return Location(a.world, x, y, z, a.yaw, a.pitch)
            }
            walked += seg
        }
        return samples.last()
    }

    fun destroy() {
        displays.forEach { display ->
            if (display.isValid) {
                display.remove()
            }
        }
        trail.clear()
    }
}

class DisplayEntityRigProvider(
    private val keys: PluginKeys,
    private val itemModelProvider: VanillaItemModelProvider,
) {
    fun spawn(ownerId: UUID, anchor: Location, spec: DisplayRigSpec): ActiveDisplayRig {
        val world = anchor.world ?: error("Anchor location has no world")
        val ownerTag = ownerId.toString()

        val displays = spec.parts.map { part ->
            val entity: Display = when (part) {
                is RigPartSpec.ItemPart -> world.spawn(anchor, ItemDisplay::class.java) { display ->
                    val stack = itemModelProvider.apply(DataItemBuilder(part.material), part.visual).build()
                    display.setItemStack(stack)
                    configureDisplay(display, part, spec.interpolationTicks, ownerTag)
                }
                is RigPartSpec.BlockPart -> world.spawn(anchor, BlockDisplay::class.java) { display ->
                    display.block = part.material.createBlockData()
                    configureDisplay(display, part, spec.interpolationTicks, ownerTag)
                }
            }
            entity
        }

        return ActiveDisplayRig(ownerId, spec, displays).also { it.sync(anchor) }
    }

    fun purgeOrphans(worlds: Iterable<World>, activeOwnerIds: Set<UUID>): Int {
        val activeStrings = activeOwnerIds.mapTo(HashSet()) { it.toString() }
        var removed = 0
        worlds.forEach { world ->
            world.entities.forEach { entity ->
                if (isOrphanRigEntity(entity, activeStrings)) {
                    entity.remove()
                    removed++
                }
            }
        }
        return removed
    }

    private fun isOrphanRigEntity(entity: Entity, activeOwners: Set<String>): Boolean {
        if (entity !is Display) return false
        val owner = entity.persistentDataContainer.get(keys.bossRigOwner, PersistentDataType.STRING) ?: return false
        return owner !in activeOwners
    }

    private fun configureDisplay(
        display: Display,
        part: RigPartSpec,
        interpolationTicks: Int,
        ownerTag: String,
    ) {
        display.isPersistent = false
        display.teleportDuration = interpolationTicks
        display.interpolationDuration = interpolationTicks
        display.transformation = Transformation(
            Vector3f(0f, 0f, 0f),
            AxisAngle4f(0f, 0f, 1f, 0f),
            Vector3f(part.scaleX, part.scaleY, part.scaleZ),
            AxisAngle4f(0f, 0f, 1f, 0f),
        )
        display.persistentDataContainer.set(keys.bossRigOwner, PersistentDataType.STRING, ownerTag)
    }
}
