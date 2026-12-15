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
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.ArrayDeque
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class RigPartRole {
    BODY,
    WEAPON,
    LEFT_WING,
    RIGHT_WING,
    ORBIT,
    CROWN,
    ARMOR,
}

enum class RigPose {
    IDLE,
    WINDUP,
    STRIKE,
    ROAR,
}

sealed interface RigPartSpec {
    val offsetX: Double
    val offsetY: Double
    val offsetZ: Double
    val scaleX: Float
    val scaleY: Float
    val scaleZ: Float
    val pitchDegrees: Float
    val yawDegrees: Float
    val role: RigPartRole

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
        override val role: RigPartRole = RigPartRole.BODY,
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
        override val role: RigPartRole = RigPartRole.BODY,
    ) : RigPartSpec
}

data class DisplayRigSpec(
    val parts: List<RigPartSpec>,
    val segmentedSpine: Boolean = false,
    val segmentSpacing: Double = 1.2,
    val trailStartOffset: Double = 0.0,
    val interpolationTicks: Int = 2,
)

class ActiveDisplayRig(
    val ownerId: UUID,
    private val spec: DisplayRigSpec,
    private val displays: List<Display>,
) {
    private val trail = ArrayDeque<Location>()

    fun sync(anchor: Location) {
        sync(anchor, RigPose.IDLE, 0, false)
    }

    fun sync(anchor: Location, pose: RigPose, animTick: Int, phaseTwo: Boolean) {
        if (spec.segmentedSpine) {
            syncSegmented(anchor, pose, animTick, phaseTwo)
        } else {
            syncRigid(anchor, pose, animTick, phaseTwo)
        }
    }

    private fun syncRigid(anchor: Location, pose: RigPose, animTick: Int, phaseTwo: Boolean) {
        val yawRad = Math.toRadians(anchor.yaw.toDouble())
        val cosYaw = cos(yawRad)
        val sinYaw = sin(yawRad)
        val t = animTick.toDouble()
        val breath = sin(t * 0.14) * if (phaseTwo) 0.10 else 0.06

        displays.forEachIndexed { index, display ->
            if (!display.isValid) return@forEachIndexed
            val part = spec.parts.getOrNull(index) ?: return@forEachIndexed

            var localX = part.offsetX
            var localY = part.offsetY
            var localZ = part.offsetZ
            var extraPitch = 0f
            var extraYaw = 0f
            var extraRoll = 0f
            var scaleMul = 1f

            when (part.role) {
                RigPartRole.BODY -> {
                    localY += breath + if (pose == RigPose.ROAR) 0.18 else 0.0
                    if (pose == RigPose.WINDUP) extraPitch -= 6f
                    if (pose == RigPose.STRIKE) extraPitch += 10f
                }

                RigPartRole.WEAPON -> {
                    when (pose) {
                        RigPose.IDLE -> {
                            localY += breath * 1.4
                            extraPitch += (sin(t * 0.14) * 8.0).toFloat()
                        }
                        RigPose.WINDUP -> {
                            localY += 0.85
                            localZ -= 0.25
                            extraPitch -= 65f
                            scaleMul = 1.1f
                        }
                        RigPose.STRIKE -> {
                            localY -= 0.35
                            localZ += 0.75
                            extraPitch += 72f
                            scaleMul = 1.15f
                        }
                        RigPose.ROAR -> {
                            localY += 0.65
                            extraPitch -= 42f
                            scaleMul = 1.12f
                        }
                    }
                }

                RigPartRole.LEFT_WING, RigPartRole.RIGHT_WING -> {
                    val sign = if (part.role == RigPartRole.LEFT_WING) 1f else -1f
                    val flapSpeed = when {
                        pose == RigPose.STRIKE || pose == RigPose.ROAR -> 0.42
                        pose == RigPose.WINDUP || phaseTwo -> 0.32
                        else -> 0.22
                    }
                    val flapAmp = when (pose) {
                        RigPose.IDLE -> if (phaseTwo) 34.0 else 26.0
                        RigPose.WINDUP -> 46.0
                        RigPose.STRIKE -> 52.0
                        RigPose.ROAR -> 48.0
                    }
                    val wave = sin(t * flapSpeed)
                    extraRoll += sign * (wave * flapAmp).toFloat()
                    extraYaw += sign * (wave * 10.0).toFloat()
                    localY += wave * 0.24 + if (pose == RigPose.WINDUP) 0.25 else 0.0
                }

                RigPartRole.ORBIT -> {
                    val radius = hypot(part.offsetX, part.offsetZ).coerceAtLeast(0.8)
                    val baseAngle = atan2(part.offsetZ, part.offsetX)
                    val speed = when {
                        pose == RigPose.ROAR || pose == RigPose.STRIKE -> 0.26
                        phaseTwo -> 0.20
                        else -> 0.13
                    }
                    val radiusScale = when (pose) {
                        RigPose.ROAR -> 1.28
                        RigPose.WINDUP -> 1.18
                        RigPose.STRIKE -> 1.32
                        RigPose.IDLE -> if (phaseTwo) 1.12 else 1.0
                    }
                    val angle = baseAngle + t * speed
                    localX = cos(angle) * radius * radiusScale
                    localZ = sin(angle) * radius * radiusScale
                    localY += sin(t * 0.2 + index * 1.1) * 0.22
                    extraYaw += ((t * 12.0) % 360.0).toFloat()
                    if (phaseTwo) scaleMul = 1.12f
                }

                RigPartRole.CROWN -> {
                    localY += breath * 1.2 + when (pose) {
                        RigPose.ROAR -> 0.24
                        RigPose.WINDUP -> 0.12
                        else -> 0.0
                    }
                    if (phaseTwo) {
                        extraYaw += (sin(t * 0.16) * 8.0).toFloat()
                        scaleMul = 1.08f
                    }
                }

                RigPartRole.ARMOR -> {
                    val expand = when {
                        pose == RigPose.ROAR -> 1.22
                        pose == RigPose.WINDUP -> 1.15
                        phaseTwo -> 1.10
                        else -> 1.0
                    }
                    localX *= expand
                    localZ *= expand
                    localY += breath + if (pose == RigPose.ROAR) 0.15 else 0.0
                    if (phaseTwo) scaleMul = 1.06f
                }
            }

            val rotatedX = localX * cosYaw - localZ * sinYaw
            val rotatedZ = localX * sinYaw + localZ * cosYaw
            val target = Location(
                anchor.world,
                anchor.x + rotatedX,
                anchor.y + localY,
                anchor.z + rotatedZ,
                anchor.yaw + part.yawDegrees + extraYaw,
                (part.pitchDegrees + extraPitch).coerceIn(-89f, 89f),
            )
            display.teleport(target)
            applyAnimatedTransform(display, part, extraRoll, scaleMul)
        }
    }

    private fun syncSegmented(anchor: Location, pose: RigPose, animTick: Int, phaseTwo: Boolean) {
        val head = trail.peekFirst()
        if (head == null || head.world != anchor.world || head.distanceSquared(anchor) >= 0.04) {
            trail.addFirst(anchor.clone())
            val maxSamples = (displays.size * 8).coerceAtLeast(24)
            while (trail.size > maxSamples) {
                trail.removeLast()
            }
        }

        val samples = trail.toList()
        val t = animTick.toDouble()
        val slitherAmp = when {
            pose == RigPose.STRIKE -> 0.42
            pose == RigPose.ROAR -> 0.36
            phaseTwo -> 0.30
            else -> 0.22
        }

        displays.forEachIndexed { index, display ->
            if (!display.isValid) return@forEachIndexed
            val part = spec.parts.getOrNull(index) ?: return@forEachIndexed
            val targetDistance = spec.trailStartOffset + index * spec.segmentSpacing
            val sampled = sampleAlongTrail(samples, targetDistance) ?: fallbackBehind(anchor, targetDistance)

            val yawRad = Math.toRadians(sampled.yaw.toDouble())
            val lateralWave = if (index == 0) 0.0 else sin(t * 0.22 - index * 0.65) * slitherAmp
            val lateralX = cos(yawRad) * lateralWave
            val lateralZ = sin(yawRad) * lateralWave
            val verticalWave = sin(t * 0.18 - index * 0.5) * 0.10 + when {
                index == 0 && (pose == RigPose.ROAR || pose == RigPose.WINDUP) -> 0.45
                index == 1 && (pose == RigPose.ROAR || pose == RigPose.WINDUP) -> 0.22
                else -> 0.0
            }

            val extraPitch = when {
                index == 0 && pose == RigPose.ROAR -> -24f
                index == 0 && pose == RigPose.WINDUP -> -18f
                index == 0 && pose == RigPose.STRIKE -> 16f
                else -> 0f
            }
            val extraRoll = (sin(t * 0.22 - index * 0.65) * 10.0).toFloat()
            val scaleMul = if (phaseTwo && index == 0) 1.12f else 1f

            val target = Location(
                sampled.world,
                sampled.x + lateralX,
                sampled.y + part.offsetY + verticalWave,
                sampled.z + lateralZ,
                sampled.yaw + part.yawDegrees,
                (part.pitchDegrees + extraPitch).coerceIn(-89f, 89f),
            )
            display.teleport(target)
            applyAnimatedTransform(display, part, extraRoll, scaleMul)
        }
    }

    private fun applyAnimatedTransform(
        display: Display,
        part: RigPartSpec,
        rollDegrees: Float,
        scaleMultiplier: Float,
    ) {
        val sx = part.scaleX * scaleMultiplier
        val sy = part.scaleY * scaleMultiplier
        val sz = part.scaleZ * scaleMultiplier
        val translation = if (part is RigPartSpec.BlockPart) {
            Vector3f(-sx * 0.5f, -sy * 0.5f, -sz * 0.5f)
        } else {
            Vector3f(0f, 0f, 0f)
        }
        val rollRad = Math.toRadians(rollDegrees.toDouble()).toFloat()
        val leftRotation = Quaternionf().rotateZ(rollRad)
        val rightRotation = Quaternionf()
        display.interpolationDelay = 0
        display.transformation = Transformation(
            translation,
            leftRotation,
            Vector3f(sx, sy, sz),
            rightRotation,
        )
    }

    private fun sampleAlongTrail(samples: List<Location>, distance: Double): Location? {
        if (samples.isEmpty()) return null
        if (distance <= 0.0) return samples.first()
        if (samples.size == 1) return fallbackBehind(samples.first(), distance)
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
        val remaining = (distance - walked).coerceAtLeast(0.0)
        return fallbackBehind(samples.last(), remaining)
    }

    private fun fallbackBehind(anchor: Location, distance: Double): Location {
        if (distance <= 0.0) return anchor
        val yawRad = Math.toRadians(anchor.yaw.toDouble())
        val backX = sin(yawRad) * distance
        val backZ = -cos(yawRad) * distance
        return Location(anchor.world, anchor.x + backX, anchor.y, anchor.z + backZ, anchor.yaw, anchor.pitch)
    }

    fun hideFrom(plugin: Plugin, player: Player) {
        displays.forEach { display ->
            if (display.isValid) {
                player.hideEntity(plugin, display)
            }
        }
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
        val translation = if (part is RigPartSpec.BlockPart) {
            Vector3f(-part.scaleX * 0.5f, -part.scaleY * 0.5f, -part.scaleZ * 0.5f)
        } else {
            Vector3f(0f, 0f, 0f)
        }
        display.transformation = Transformation(
            translation,
            Quaternionf(),
            Vector3f(part.scaleX, part.scaleY, part.scaleZ),
            Quaternionf(),
        )
        display.persistentDataContainer.set(keys.bossRigOwner, PersistentDataType.STRING, ownerTag)
    }
}
