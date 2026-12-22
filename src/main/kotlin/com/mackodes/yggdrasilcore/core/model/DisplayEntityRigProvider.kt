package com.mackodes.yggdrasilcore.core.model

import com.mackodes.yggdrasilcore.core.config.DataItemBuilder
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.util.EulerAngle
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.ArrayDeque
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class RigPartRole {
    BODY,
    HEAD,
    LEFT_ARM,
    RIGHT_ARM,
    LEFT_LEG,
    RIGHT_LEG,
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

data class BedrockAttachableSpec(
    val material: Material,
    val visual: ItemVisualSpec = ItemVisualSpec(),
)

data class DisplayRigSpec(
    val parts: List<RigPartSpec>,
    val segmentedSpine: Boolean = false,
    val segmentSpacing: Double = 1.2,
    val trailStartOffset: Double = 0.0,
    val interpolationTicks: Int = 2,
    val bedrockAttachable: BedrockAttachableSpec? = null,
)

class ActiveDisplayRig(
    val ownerId: UUID,
    private val spec: DisplayRigSpec,
    private val displays: List<Display>,
    private val bedrockStand: ArmorStand? = null,
) {
    private val trail = ArrayDeque<Location>()
    private var lastX: Double = Double.NaN
    private var lastZ: Double = Double.NaN
    private var lastRootX: Double = Double.NaN
    private var lastRootY: Double = Double.NaN
    private var lastRootZ: Double = Double.NaN
    private var lastRootYaw: Float = Float.NaN
    private var walkPhase: Double = 0.0
    private var walkBlend: Double = 0.0
    private var windupBlend: Float = 0f
    private var strikeBlend: Float = 0f
    private var roarBlend: Float = 0f
    private var smoothedBodyYaw: Float = Float.NaN
    private var smoothedHeadYaw: Float = Float.NaN
    private var lastBedrockStateMask: Int = -1

    fun sync(anchor: Location) {
        sync(anchor, RigPose.IDLE, 0, false, anchor.yaw)
    }

    fun sync(
        anchor: Location,
        pose: RigPose,
        animTick: Int,
        phaseTwo: Boolean,
        bodyYaw: Float = anchor.yaw,
    ) {
        updateWalkAndYaw(anchor, bodyYaw)

        bedrockStand?.let { stand ->
            if (stand.isValid) {
                val standLoc = Location(anchor.world, anchor.x, anchor.y, anchor.z, smoothedBodyYaw, 0f)
                stand.teleport(standLoc)
                syncBedrockPoseFlags(stand, walkBlend > 0.15, pose, phaseTwo)
            }
        }

        if (spec.segmentedSpine) {
            syncSegmented(anchor, pose, animTick, phaseTwo, smoothedBodyYaw)
        } else {
            syncRigid(anchor, pose, animTick, phaseTwo, smoothedBodyYaw, smoothedHeadYaw)
        }
    }

    private fun syncBedrockPoseFlags(
        stand: ArmorStand,
        walking: Boolean,
        pose: RigPose,
        phaseTwo: Boolean,
    ) {
        val windup = pose == RigPose.WINDUP
        val strike = pose == RigPose.STRIKE
        val roar = pose == RigPose.ROAR
        val mask = (if (walking) 1 else 0) or
            (if (windup) 2 else 0) or
            (if (strike) 4 else 0) or
            (if (roar) 8 else 0) or
            (if (phaseTwo) 16 else 0)
        if (mask == lastBedrockStateMask) return
        lastBedrockStateMask = mask

        // Geyser translates negative Euler degrees on bodyPose/leftArmPose into standard Bedrock EntityFlags
        // (IN_LOVE, CELEBRATING, CHARGING, CRITICAL, DANCING) without rotating the helmet's head bone.
        stand.bodyPose = EulerAngle(
            if (walking) -0.05 else 0.05,
            if (windup) -0.05 else 0.05,
            0.05,
        )
        stand.leftArmPose = EulerAngle(
            if (strike) -0.05 else 0.05,
            if (roar) -0.05 else 0.05,
            if (phaseTwo) -0.05 else 0.05,
        )
    }

    private fun updateWalkAndYaw(anchor: Location, targetBodyYaw: Float) {
        if (smoothedBodyYaw.isNaN()) {
            smoothedBodyYaw = targetBodyYaw
            smoothedHeadYaw = anchor.yaw
        } else {
            smoothedBodyYaw = lerpAngle(smoothedBodyYaw, targetBodyYaw, 0.30f)
            smoothedHeadYaw = lerpAngle(smoothedHeadYaw, anchor.yaw, 0.38f)
        }

        if (lastX.isNaN() || lastZ.isNaN()) {
            lastX = anchor.x
            lastZ = anchor.z
            return
        }
        val moved = hypot(anchor.x - lastX, anchor.z - lastZ)
        lastX = anchor.x
        lastZ = anchor.z
        if (moved > 0.03) {
            walkPhase += (moved * 1.45).coerceAtMost(0.85)
            walkBlend = (walkBlend + 0.25).coerceAtMost(1.0)
        } else {
            walkBlend = (walkBlend - 0.18).coerceAtLeast(0.0)
        }
    }

    private fun lerpAngle(current: Float, target: Float, alpha: Float): Float {
        var diff = (target - current) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        if (abs(diff) < 0.35f) return current
        return current + diff * alpha
    }

    private fun wrapAngle(angle: Float): Float {
        var diff = angle % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }

    private fun lerpFloat(current: Float, target: Float, alpha: Float): Float {
        val next = current + (target - current) * alpha
        return if (abs(next - target) < 0.005f) target else next
    }

    private fun syncRigid(
        anchor: Location,
        pose: RigPose,
        animTick: Int,
        phaseTwo: Boolean,
        bodyYaw: Float,
        headYaw: Float,
    ) {
        // Smooth pose weights matching Bedrock's 60 FPS Molang lerp curves so arms & weapons never snap or jitter
        windupBlend = lerpFloat(windupBlend, if (pose == RigPose.WINDUP) 1f else 0f, 0.32f)
        strikeBlend = lerpFloat(strikeBlend, if (pose == RigPose.STRIKE) 1f else 0f, 0.48f)
        roarBlend = lerpFloat(roarBlend, if (pose == RigPose.ROAR) 1f else 0f, 0.30f)
        val idleBlend = (1f - maxOf(windupBlend, strikeBlend, roarBlend)).coerceIn(0f, 1f)

        val t = animTick.toDouble()
        val breath = (sin(t * 0.08) * if (phaseTwo) 0.045 else 0.025).toFloat()
        val walkSwing = (sin(walkPhase) * walkBlend).toFloat()
        val strideBob = abs(walkSwing) * 0.04f
        val roarLift = roarBlend * 0.12f

        val rootMoved = lastRootX.isNaN() ||
            abs(anchor.x - lastRootX) > 0.001 ||
            abs(anchor.y - lastRootY) > 0.001 ||
            abs(anchor.z - lastRootZ) > 0.001 ||
            abs(wrapAngle(bodyYaw - lastRootYaw)) > 0.05f
        val rootTarget = if (rootMoved) {
            lastRootX = anchor.x
            lastRootY = anchor.y
            lastRootZ = anchor.z
            lastRootYaw = bodyYaw
            Location(anchor.world, anchor.x, anchor.y, anchor.z, bodyYaw, 0f)
        } else {
            null
        }

        val headYawDelta = wrapAngle(headYaw - bodyYaw).coerceIn(-45f, 45f)

        // Exact hierarchical right-arm bone kinematics (identical to Bedrock's right_arm -> weapon child bone)
        val rightArmPart = spec.parts.firstOrNull { it.role == RigPartRole.RIGHT_ARM }
        val rightArmHalfLen = rightArmPart?.let { (it.scaleY * 0.25f).coerceIn(0.6f, 1.8f) } ?: 1.2f
        val rightArmSwingDeg = -15f +
            (walkSwing * 18f + (sin(t * 0.08) * 2.0).toFloat()) * idleBlend +
            windupBlend * -100f +
            strikeBlend * 25f +
            roarBlend * -110f
        val rightArmRollDeg = windupBlend * 6f + strikeBlend * -4f + roarBlend * 18f
        val rightArmRot = Quaternionf()
            .rotateX(Math.toRadians(rightArmSwingDeg.toDouble()).toFloat())
            .rotateZ(Math.toRadians(rightArmRollDeg.toDouble()).toFloat())
        val rightShoulder = rightArmPart?.let {
            Vector3f(
                it.offsetX.toFloat(),
                it.offsetY.toFloat() + rightArmHalfLen + breath + strideBob + roarLift,
                it.offsetZ.toFloat(),
            )
        }

        displays.forEachIndexed { index, display ->
            if (!display.isValid) return@forEachIndexed
            val part = spec.parts.getOrNull(index) ?: return@forEachIndexed

            var localX = part.offsetX.toFloat()
            var localY = part.offsetY.toFloat()
            var localZ = part.offsetZ.toFloat()
            var scaleMul = 1f
            var rotation: Quaternionf

            when (part.role) {
                RigPartRole.BODY -> {
                    localY += breath + strideBob + roarLift
                    val pitchDeg = part.pitchDegrees + windupBlend * -7f + strikeBlend * 10f + roarBlend * -9f
                    rotation = eulerRotation(part.yawDegrees, pitchDeg, 0f)
                }

                RigPartRole.HEAD -> {
                    localY += breath * 1.1f + strideBob + roarBlend * 0.16f + windupBlend * 0.08f
                    val pitchDeg = part.pitchDegrees +
                        idleBlend * anchor.pitch.coerceIn(-20f, 20f) * 0.45f +
                        windupBlend * -8f +
                        strikeBlend * 10f +
                        roarBlend * -16f
                    rotation = eulerRotation(part.yawDegrees + headYawDelta, pitchDeg, 0f)
                }

                RigPartRole.LEFT_LEG, RigPartRole.RIGHT_LEG -> {
                    val sign = if (part.role == RigPartRole.LEFT_LEG) 1f else -1f
                    val swingDeg = sign * walkSwing * 24f
                    val halfLen = (part.scaleY * 0.25f).coerceIn(0.6f, 1.8f)
                    val legRot = Quaternionf().rotateX(Math.toRadians(swingDeg.toDouble()).toFloat())
                    val hip = Vector3f(localX, localY + halfLen, localZ)
                    val center = Vector3f(0f, -halfLen, 0f).rotate(legRot).add(hip)
                    localX = center.x
                    localY = center.y
                    localZ = center.z
                    rotation = legRot
                }

                RigPartRole.LEFT_ARM -> {
                    val halfLen = (part.scaleY * 0.25f).coerceIn(0.6f, 1.8f)
                    val swingDeg = (-walkSwing * 20f + (sin(t * 0.08) * 2.5).toFloat()) * idleBlend +
                        windupBlend * -42f +
                        strikeBlend * 32f +
                        roarBlend * -68f
                    val rollDeg = windupBlend * -8f + strikeBlend * 6f + roarBlend * -18f
                    val armRot = Quaternionf()
                        .rotateX(Math.toRadians(swingDeg.toDouble()).toFloat())
                        .rotateZ(Math.toRadians(rollDeg.toDouble()).toFloat())
                    val shoulder = Vector3f(localX, localY + halfLen + breath + strideBob + roarLift, localZ)
                    val center = Vector3f(0f, -halfLen, 0f).rotate(armRot).add(shoulder)
                    localX = center.x
                    localY = center.y
                    localZ = center.z
                    rotation = armRot
                }

                RigPartRole.RIGHT_ARM -> {
                    val shoulder = rightShoulder ?: Vector3f(localX, localY + rightArmHalfLen + breath, localZ)
                    val center = Vector3f(0f, -rightArmHalfLen, 0f).rotate(rightArmRot).add(shoulder)
                    localX = center.x
                    localY = center.y
                    localZ = center.z
                    rotation = Quaternionf(rightArmRot)
                }

                RigPartRole.WEAPON -> {
                    if (rightShoulder != null) {
                        // True parent-child skeletal attachment to right fist socket (zero chord-vs-arc shake)
                        val fistDist = rightArmHalfLen * 1.72f
                        val fistSocket = Vector3f(0f, -fistDist, 0f).rotate(rightArmRot).add(rightShoulder)
                        val weaponRot = Quaternionf(rightArmRot)
                            .rotateX(Math.toRadians(part.pitchDegrees.toDouble()).toFloat())
                            .rotateY(Math.toRadians(-part.yawDegrees.toDouble()).toFloat())
                        val gripOffset = Vector3f(part.offsetX.toFloat(), part.offsetY.toFloat(), part.offsetZ.toFloat())
                            .rotate(weaponRot)
                        localX = fistSocket.x + gripOffset.x
                        localY = fistSocket.y + gripOffset.y
                        localZ = fistSocket.z + gripOffset.z
                        rotation = weaponRot
                        scaleMul = 1f + strikeBlend * 0.05f
                    } else {
                        localY += breath * 1.2f + windupBlend * 0.95f - strikeBlend * 0.40f + roarBlend * 0.70f
                        localZ += windupBlend * -0.30f + strikeBlend * 0.85f
                        val pitchDeg = part.pitchDegrees +
                            idleBlend * (sin(t * 0.08) * 5.0).toFloat() +
                            windupBlend * -65f +
                            strikeBlend * 70f +
                            roarBlend * -42f
                        scaleMul = 1f + maxOf(windupBlend, strikeBlend, roarBlend) * 0.08f
                        rotation = eulerRotation(part.yawDegrees, pitchDeg, 0f)
                    }
                }

                RigPartRole.LEFT_WING, RigPartRole.RIGHT_WING -> {
                    val sideSign = if (part.offsetX >= 0.0) 1.0 else -1.0
                    val flapSpeed = when {
                        pose == RigPose.STRIKE || pose == RigPose.ROAR -> 0.36
                        pose == RigPose.WINDUP || phaseTwo -> 0.28
                        else -> 0.20
                    }
                    val flapAmp = (if (phaseTwo) 26.0 else 20.0) * idleBlend +
                        36.0 * windupBlend +
                        42.0 * strikeBlend +
                        38.0 * roarBlend
                    val wave = sin(t * flapSpeed)
                    val flapDeg = wave * flapAmp
                    val flapRad = Math.toRadians(flapDeg)

                    val shoulderOffset = 0.60
                    val armLength = (abs(part.offsetX) - shoulderOffset).coerceAtLeast(0.0)
                    localX = (sideSign * (shoulderOffset + armLength * cos(flapRad))).toFloat()
                    localY = (part.offsetY + armLength * sin(flapRad) + windupBlend * 0.20).toFloat()
                    val yawDeg = part.yawDegrees + (sideSign * wave * 6.0).toFloat()
                    val rollDeg = (sideSign * flapDeg).toFloat()
                    rotation = eulerRotation(yawDeg, part.pitchDegrees, rollDeg)
                }

                RigPartRole.ORBIT -> {
                    val radius = hypot(part.offsetX, part.offsetZ).coerceAtLeast(0.8)
                    val baseAngle = atan2(part.offsetZ, part.offsetX)
                    val speed = when {
                        pose == RigPose.ROAR || pose == RigPose.STRIKE -> 0.18
                        phaseTwo -> 0.14
                        else -> 0.09
                    }
                    val radiusScale = (if (phaseTwo) 1.08 else 1.0) * idleBlend +
                        1.12 * windupBlend +
                        1.22 * strikeBlend +
                        1.18 * roarBlend
                    val angle = baseAngle + t * speed
                    localX = (cos(angle) * radius * radiusScale).toFloat()
                    localZ = (sin(angle) * radius * radiusScale).toFloat()
                    localY += (sin(t * 0.14 + index * 1.1) * 0.16).toFloat()
                    val yawDeg = part.yawDegrees + ((t * 8.0) % 360.0).toFloat()
                    if (phaseTwo) scaleMul = 1.08f
                    rotation = eulerRotation(yawDeg, part.pitchDegrees, 0f)
                }

                RigPartRole.CROWN -> {
                    localY += breath * 1.1f + roarBlend * 0.20f + windupBlend * 0.10f
                    val yawDeg = part.yawDegrees + headYawDelta + if (phaseTwo) (sin(t * 0.12) * 5.0).toFloat() else 0f
                    if (phaseTwo) scaleMul = 1.05f
                    rotation = eulerRotation(yawDeg, part.pitchDegrees, 0f)
                }

                RigPartRole.ARMOR -> {
                    val expand = (if (phaseTwo) 1.04f else 1.0f) * idleBlend +
                        1.06f * windupBlend +
                        1.04f * strikeBlend +
                        1.12f * roarBlend
                    localX *= expand
                    localZ *= expand
                    localY += breath + roarLift
                    if (phaseTwo) scaleMul = 1.04f
                    rotation = eulerRotation(part.yawDegrees, part.pitchDegrees, 0f)
                }
            }

            if (rootTarget != null) {
                display.teleport(rootTarget)
            }
            applyLocalTransform(display, part, localX, localY, localZ, rotation, scaleMul)
        }
    }

    private fun eulerRotation(yawDeg: Float, pitchDeg: Float, rollDeg: Float): Quaternionf =
        Quaternionf()
            .rotateY(Math.toRadians(-yawDeg.toDouble()).toFloat())
            .rotateX(Math.toRadians(pitchDeg.toDouble()).toFloat())
            .rotateZ(Math.toRadians(rollDeg.toDouble()).toFloat())

    private fun applyLocalTransform(
        display: Display,
        part: RigPartSpec,
        localX: Float,
        localY: Float,
        localZ: Float,
        leftRotation: Quaternionf,
        scaleMultiplier: Float,
    ) {
        val sx = part.scaleX * scaleMultiplier
        val sy = part.scaleY * scaleMultiplier
        val sz = part.scaleZ * scaleMultiplier
        val translation = if (part is RigPartSpec.BlockPart) {
            Vector3f(-sx * 0.5f, -sy * 0.5f, -sz * 0.5f).rotate(leftRotation).add(localX, localY, localZ)
        } else {
            Vector3f(localX, localY, localZ)
        }
        display.interpolationDelay = 0
        display.transformation = Transformation(
            translation,
            leftRotation,
            Vector3f(sx, sy, sz),
            Quaternionf(),
        )
    }

    private fun syncSegmented(
        anchor: Location,
        pose: RigPose,
        animTick: Int,
        phaseTwo: Boolean,
        bodyYaw: Float,
    ) {
        val bodyAnchor = anchor.clone().apply { yaw = bodyYaw }
        val head = trail.peekFirst()
        if (head == null || head.world != bodyAnchor.world || head.distanceSquared(bodyAnchor) >= 0.04) {
            trail.addFirst(bodyAnchor)
            val maxSamples = (displays.size * 8).coerceAtLeast(24)
            while (trail.size > maxSamples) {
                trail.removeLast()
            }
        }

        val samples = trail.toList()
        val t = animTick.toDouble()
        val slitherAmp = when {
            pose == RigPose.STRIKE -> 0.40
            pose == RigPose.ROAR -> 0.34
            phaseTwo -> 0.28
            else -> 0.20
        }

        displays.forEachIndexed { index, display ->
            if (!display.isValid) return@forEachIndexed
            val part = spec.parts.getOrNull(index) ?: return@forEachIndexed
            val targetDistance = spec.trailStartOffset + index * spec.segmentSpacing
            val sampled = sampleAlongTrail(samples, targetDistance) ?: fallbackBehind(bodyAnchor, targetDistance)

            val yawRad = Math.toRadians(sampled.yaw.toDouble())
            val lateralWave = if (index == 0) 0.0 else sin(t * 0.20 - index * 0.65) * slitherAmp
            val lateralX = cos(yawRad) * lateralWave
            val lateralZ = sin(yawRad) * lateralWave
            val verticalWave = sin(t * 0.15 - index * 0.5) * 0.08 + when {
                index == 0 && (pose == RigPose.ROAR || pose == RigPose.WINDUP) -> 0.36
                index == 1 && (pose == RigPose.ROAR || pose == RigPose.WINDUP) -> 0.18
                else -> 0.0
            }

            val extraPitch = when {
                index == 0 && pose == RigPose.ROAR -> -20f
                index == 0 && pose == RigPose.WINDUP -> -15f
                index == 0 && pose == RigPose.STRIKE -> 14f
                else -> 0f
            }
            val extraRoll = (sin(t * 0.20 - index * 0.65) * 9.0).toFloat()
            val scaleMul = if (phaseTwo && index == 0) 1.08f else 1f

            val target = Location(
                sampled.world,
                sampled.x + lateralX,
                sampled.y + part.offsetY + verticalWave,
                sampled.z + lateralZ,
                sampled.yaw + part.yawDegrees,
                (part.pitchDegrees + extraPitch).coerceIn(-89f, 89f),
            )
            display.teleport(target)
            applyAnimatedTransform(display, part, 0f, extraRoll, scaleMul)
        }
    }

    private fun applyAnimatedTransform(
        display: Display,
        part: RigPartSpec,
        pitchDegrees: Float,
        rollDegrees: Float,
        scaleMultiplier: Float,
    ) {
        val sx = part.scaleX * scaleMultiplier
        val sy = part.scaleY * scaleMultiplier
        val sz = part.scaleZ * scaleMultiplier
        val pitchRad = Math.toRadians(pitchDegrees.toDouble()).toFloat()
        val rollRad = Math.toRadians(rollDegrees.toDouble()).toFloat()
        val leftRotation = Quaternionf().rotateX(pitchRad).rotateZ(rollRad)
        val rightRotation = Quaternionf()
        val translation = if (part is RigPartSpec.BlockPart) {
            Vector3f(-sx * 0.5f, -sy * 0.5f, -sz * 0.5f).rotate(leftRotation)
        } else {
            Vector3f(0f, 0f, 0f)
        }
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

    fun hideBedrockModelFrom(plugin: Plugin, player: Player) {
        val stand = bedrockStand ?: return
        if (stand.isValid) {
            player.hideEntity(plugin, stand)
        }
    }

    fun destroy() {
        displays.forEach { display ->
            if (display.isValid) {
                display.remove()
            }
        }
        bedrockStand?.let { stand ->
            if (stand.isValid) {
                stand.remove()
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
                    display.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.FIXED
                    configureDisplay(display, part, spec.interpolationTicks, ownerTag)
                }
                is RigPartSpec.BlockPart -> world.spawn(anchor, BlockDisplay::class.java) { display ->
                    display.block = part.material.createBlockData()
                    configureDisplay(display, part, spec.interpolationTicks, ownerTag)
                }
            }
            entity
        }

        val bedrockStand = spec.bedrockAttachable?.let { attach ->
            world.spawn(anchor, ArmorStand::class.java) { stand ->
                stand.isPersistent = false
                stand.isVisible = false
                stand.isInvulnerable = true
                stand.setGravity(false)
                stand.isSilent = true
                stand.setBasePlate(false)
                stand.setCanPickupItems(false)
                stand.addDisabledSlots(
                    EquipmentSlot.HEAD,
                    EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS,
                    EquipmentSlot.FEET,
                    EquipmentSlot.HAND,
                    EquipmentSlot.OFF_HAND,
                )
                val stack = itemModelProvider.apply(DataItemBuilder(attach.material), attach.visual).build()
                stand.equipment.setHelmet(stack)
                stand.persistentDataContainer.set(keys.bossRigOwner, PersistentDataType.STRING, ownerTag)
            }
        }

        return ActiveDisplayRig(ownerId, spec, displays, bedrockStand).also { it.sync(anchor) }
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
        if (entity !is Display && entity !is ArmorStand) return false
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
