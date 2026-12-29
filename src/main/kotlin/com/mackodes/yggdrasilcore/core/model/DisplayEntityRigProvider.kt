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
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.util.EulerAngle
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class RigPartRole {
    BODY,
    HEAD,
    JAW,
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
    LEAP,
    CHARGE,
    CHANNEL,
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
    private val hitboxes: Map<Int, Interaction> = emptyMap(),
) {
    private var segWorld: World? = null
    private var segX: DoubleArray = DoubleArray(0)
    private var segY: DoubleArray = DoubleArray(0)
    private var segZ: DoubleArray = DoubleArray(0)
    private var segYaw: FloatArray = FloatArray(0)
    private var lastSentSegX: DoubleArray = DoubleArray(0)
    private var lastSentSegY: DoubleArray = DoubleArray(0)
    private var lastSentSegZ: DoubleArray = DoubleArray(0)
    private var lastSentSegYaw: FloatArray = FloatArray(0)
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
    private var leapBlend: Float = 0f
    private var chargeBlend: Float = 0f
    private var channelBlend: Float = 0f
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
            syncSegmented(anchor, pose, animTick, phaseTwo, smoothedBodyYaw, smoothedHeadYaw)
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
        val isLeap = pose == RigPose.LEAP
        val isCharge = pose == RigPose.CHARGE
        val isChannel = pose == RigPose.CHANNEL
        val windup = pose == RigPose.WINDUP || isLeap
        val strike = pose == RigPose.STRIKE || isCharge
        val roar = pose == RigPose.ROAR || isChannel
        val walkFlag = walking || isCharge
        val p2Flag = phaseTwo || isChannel
        val special = isLeap || isCharge || isChannel
        val mask = (if (walkFlag) 1 else 0) or
            (if (windup) 2 else 0) or
            (if (strike) 4 else 0) or
            (if (roar) 8 else 0) or
            (if (p2Flag) 16 else 0) or
            (if (special) 32 else 0)
        if (mask == lastBedrockStateMask) return
        lastBedrockStateMask = mask

        // Geyser maps negative Euler angles on bodyPose/leftArmPose to Bedrock entity flags
        // without rotating the helmet attachable's head bone.
        stand.bodyPose = EulerAngle(
            if (walkFlag) -0.05 else 0.05,
            if (windup) -0.05 else 0.05,
            if (special) -0.05 else 0.05,
        )
        stand.leftArmPose = EulerAngle(
            if (strike) -0.05 else 0.05,
            if (roar) -0.05 else 0.05,
            if (p2Flag) -0.05 else 0.05,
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
        windupBlend = lerpFloat(windupBlend, if (pose == RigPose.WINDUP) 1f else 0f, 0.32f)
        strikeBlend = lerpFloat(strikeBlend, if (pose == RigPose.STRIKE) 1f else 0f, 0.48f)
        roarBlend = lerpFloat(roarBlend, if (pose == RigPose.ROAR) 1f else 0f, 0.30f)
        leapBlend = lerpFloat(leapBlend, if (pose == RigPose.LEAP) 1f else 0f, 0.35f)
        chargeBlend = lerpFloat(chargeBlend, if (pose == RigPose.CHARGE) 1f else 0f, 0.38f)
        channelBlend = lerpFloat(channelBlend, if (pose == RigPose.CHANNEL) 1f else 0f, 0.28f)
        val peakBlend = maxOf(windupBlend, strikeBlend, roarBlend, leapBlend, chargeBlend, channelBlend)
        val idleBlend = (1f - peakBlend).coerceIn(0f, 1f)

        val t = animTick.toDouble()
        val breath = (sin(t * 0.08) * if (phaseTwo) 0.045 else 0.025).toFloat()
        val walkSwing = (sin(walkPhase) * walkBlend).toFloat()
        val strideBob = abs(walkSwing) * 0.04f
        val roarLift = roarBlend * 0.12f + leapBlend * 0.22f + channelBlend * 0.18f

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
        val hasWings = spec.parts.any { it.role == RigPartRole.LEFT_WING || it.role == RigPartRole.RIGHT_WING }
        val hoverBob = if (hasWings) (sin(t * 0.14) * if (phaseTwo) 0.22 else 0.16).toFloat() else 0f
        val wingRoarLift = if (hasWings) roarBlend * 0.24f + leapBlend * 0.42f + channelBlend * 0.36f else roarLift

        val bodyPart = spec.parts.firstOrNull { it.role == RigPartRole.BODY }
        val bodyOffX = bodyPart?.offsetX?.toFloat() ?: 0f
        val bodyOffY = bodyPart?.offsetY?.toFloat() ?: 0f
        val bodyOffZ = bodyPart?.offsetZ?.toFloat() ?: 0f
        val bodyPitchDeg = (bodyPart?.pitchDegrees ?: 0f) +
            (if (hasWings) walkBlend.toFloat() * 8f * idleBlend else 0f) +
            windupBlend * (if (hasWings) -10f else -7f) +
            strikeBlend * (if (hasWings) 12f else 10f) +
            roarBlend * (if (hasWings) -14f else -9f) +
            leapBlend * -12f +
            chargeBlend * 18f +
            channelBlend * (if (hasWings) -16f else -14f)
        val bodyPos = Vector3f(
            bodyOffX,
            bodyOffY + (if (hasWings) hoverBob + wingRoarLift else breath + strideBob + roarLift),
            bodyOffZ,
        )
        val bodyRot = eulerRotation(bodyPart?.yawDegrees ?: 0f, bodyPitchDeg, 0f)

        val headPart = spec.parts.firstOrNull { it.role == RigPartRole.HEAD }
        val headPitchDeg = (headPart?.pitchDegrees ?: 0f) +
            idleBlend * anchor.pitch.coerceIn(-20f, 20f) * 0.45f +
            windupBlend * -8f +
            strikeBlend * 10f +
            roarBlend * -16f +
            leapBlend * -14f +
            chargeBlend * 16f +
            channelBlend * -22f
        val rigidHeadPos = headPart?.let {
            Vector3f(
                it.offsetX.toFloat(),
                it.offsetY.toFloat() + breath * 1.1f + strideBob + roarBlend * 0.16f + windupBlend * 0.08f +
                    leapBlend * 0.20f + channelBlend * 0.18f,
                it.offsetZ.toFloat(),
            )
        }
        val rigidHeadRot = headPart?.let { eulerRotation(it.yawDegrees + headYawDelta, headPitchDeg, 0f) }

        // Anchor avian head at the lower neck-ruff socket inside the tilted torso collar so dives never open a gap.
        val avianHeadRot = if (hasWings && headPart != null) {
            eulerRotation(headPart.yawDegrees + headYawDelta, headPitchDeg, 0f)
        } else {
            null
        }
        val avianHeadPos = if (hasWings && headPart != null && avianHeadRot != null) {
            val neckBaseLocal = Vector3f(0f, 0.52f, 0.05f)
            val neckSocketRel = Vector3f(
                headPart.offsetX.toFloat() - bodyOffX,
                headPart.offsetY.toFloat() - bodyOffY - neckBaseLocal.y,
                headPart.offsetZ.toFloat() - bodyOffZ - neckBaseLocal.z,
            )
            val neckSocketPos = neckSocketRel.rotate(bodyRot).add(bodyPos)
            Vector3f(neckBaseLocal).rotate(avianHeadRot).add(neckSocketPos)
        } else {
            null
        }
        val activeHeadPos = avianHeadPos ?: rigidHeadPos
        val activeHeadRot = avianHeadRot ?: rigidHeadRot

        val rightArmPart = spec.parts.firstOrNull { it.role == RigPartRole.RIGHT_ARM }
        val rightArmHalfLen = rightArmPart?.let { (it.scaleY * 0.25f).coerceIn(0.6f, 1.8f) } ?: 1.2f
        val rightArmSwingDeg = -15f +
            (walkSwing * 18f + (sin(t * 0.08) * 2.0).toFloat()) * idleBlend +
            windupBlend * -100f +
            strikeBlend * 25f +
            roarBlend * -110f +
            leapBlend * -120f +
            chargeBlend * 42f +
            channelBlend * -145f
        val rightArmRollDeg = windupBlend * 6f + strikeBlend * -4f + roarBlend * 18f +
            leapBlend * 14f + chargeBlend * -12f + channelBlend * 24f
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
                    localX = bodyPos.x
                    localY = bodyPos.y
                    localZ = bodyPos.z
                    rotation = Quaternionf(bodyRot)
                }

                RigPartRole.HEAD -> {
                    if (avianHeadPos != null && avianHeadRot != null) {
                        localX = avianHeadPos.x
                        localY = avianHeadPos.y
                        localZ = avianHeadPos.z
                        rotation = Quaternionf(avianHeadRot)
                    } else {
                        localY += breath * 1.1f + strideBob + roarBlend * 0.16f + windupBlend * 0.08f +
                            leapBlend * 0.20f + channelBlend * 0.18f
                        rotation = rigidHeadRot?.let { Quaternionf(it) } ?: eulerRotation(part.yawDegrees + headYawDelta, headPitchDeg, 0f)
                    }
                }

                RigPartRole.JAW -> {
                    val jawDeg = computeJawOpenDegrees(t, phaseTwo, idleBlend)
                    val basePos = activeHeadPos ?: Vector3f(0f, breath + strideBob, 0f)
                    val baseRot = activeHeadRot ?: eulerRotation(headYawDelta, 0f, 0f)
                    val hinge = Vector3f(part.offsetX.toFloat(), part.offsetY.toFloat(), part.offsetZ.toFloat())
                        .rotate(baseRot)
                        .add(basePos)
                    localX = hinge.x
                    localY = hinge.y
                    localZ = hinge.z
                    rotation = Quaternionf(baseRot).rotateX(Math.toRadians(jawDeg.toDouble()).toFloat())
                }

                RigPartRole.LEFT_LEG, RigPartRole.RIGHT_LEG -> {
                    val sign = if (part.role == RigPartRole.RIGHT_LEG) 1f else -1f
                    if (hasWings) {
                        val talonPitch = (sin(t * 0.14 + sign * 0.5) * 6.0).toFloat() * idleBlend +
                            walkBlend.toFloat() * 20f * idleBlend -
                            14f * windupBlend -
                            44f * strikeBlend +
                            36f * (leapBlend + chargeBlend) -
                            16f * (roarBlend + channelBlend)
                        val talonRoll = sign * ((roarBlend + channelBlend) * 12f + strikeBlend * 6f)
                        val hipSocket = Vector3f(
                            part.offsetX.toFloat() - bodyOffX,
                            part.offsetY.toFloat() - bodyOffY,
                            part.offsetZ.toFloat() - bodyOffZ,
                        ).rotate(bodyRot).add(bodyPos)
                        localX = hipSocket.x
                        localY = hipSocket.y
                        localZ = hipSocket.z
                        rotation = Quaternionf(bodyRot)
                            .rotateX(Math.toRadians((part.pitchDegrees + talonPitch).toDouble()).toFloat())
                            .rotateZ(Math.toRadians(talonRoll.toDouble()).toFloat())
                    } else {
                        val legSign = if (part.role == RigPartRole.LEFT_LEG) 1f else -1f
                        val swingDeg = legSign * (walkSwing * 24f + chargeBlend * 18f)
                        val halfLen = (part.scaleY * 0.25f).coerceIn(0.6f, 1.8f)
                        val legRot = Quaternionf().rotateX(Math.toRadians(swingDeg.toDouble()).toFloat())
                        val hip = Vector3f(localX, localY + halfLen, localZ)
                        val center = Vector3f(0f, -halfLen, 0f).rotate(legRot).add(hip)
                        localX = center.x
                        localY = center.y
                        localZ = center.z
                        rotation = legRot
                    }
                }

                RigPartRole.LEFT_ARM -> {
                    val halfLen = (part.scaleY * 0.25f).coerceIn(0.6f, 1.8f)
                    val swingDeg = (-walkSwing * 20f + (sin(t * 0.08) * 2.5).toFloat()) * idleBlend +
                        windupBlend * -42f +
                        strikeBlend * 32f +
                        roarBlend * -68f +
                        leapBlend * -95f +
                        chargeBlend * -55f +
                        channelBlend * -140f
                    val rollDeg = windupBlend * -8f + strikeBlend * 6f + roarBlend * -18f +
                        leapBlend * -16f + chargeBlend * -20f + channelBlend * -24f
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
                    val sideSign = if (part.role == RigPartRole.RIGHT_WING) 1f else -1f
                    val flapSpeed = 0.16 + (if (phaseTwo) 0.05 else 0.0) +
                        maxOf(strikeBlend, roarBlend, leapBlend, channelBlend) * 0.14
                    val wave = sin(t * flapSpeed).toFloat()
                    val sweepWave = cos(t * flapSpeed).toFloat()
                    val flapDeg = wave * (
                        (if (phaseTwo) 28f else 22f) * idleBlend +
                            12f * windupBlend +
                            26f * strikeBlend +
                            22f * roarBlend +
                            34f * leapBlend +
                            10f * chargeBlend +
                            24f * channelBlend
                        ) +
                        30f * windupBlend -
                        14f * strikeBlend +
                        24f * roarBlend +
                        18f * leapBlend +
                        12f * chargeBlend +
                        28f * channelBlend
                    val yawDeg = part.yawDegrees - sideSign * (
                        sweepWave * 7f * idleBlend +
                            walkBlend.toFloat() * 10f * idleBlend +
                            14f * windupBlend -
                            16f * strikeBlend +
                            24f * chargeBlend -
                            8f * roarBlend
                        )
                    val pitchDeg = part.pitchDegrees + sweepWave * 5f * idleBlend + 12f * chargeBlend - 8f * roarBlend
                    val wingSocket = Vector3f(
                        part.offsetX.toFloat() - bodyOffX,
                        part.offsetY.toFloat() - bodyOffY,
                        part.offsetZ.toFloat() - bodyOffZ,
                    ).rotate(bodyRot).add(bodyPos)
                    localX = wingSocket.x
                    localY = wingSocket.y
                    localZ = wingSocket.z
                    rotation = Quaternionf(bodyRot).mul(eulerRotation(yawDeg, pitchDeg, sideSign * flapDeg))
                }

                RigPartRole.ORBIT -> {
                    val radius = hypot(part.offsetX, part.offsetZ).coerceAtLeast(0.8)
                    val baseAngle = atan2(part.offsetZ, part.offsetX)
                    val speed = when {
                        pose == RigPose.CHANNEL -> 0.28
                        pose == RigPose.ROAR || pose == RigPose.STRIKE || pose == RigPose.CHARGE -> 0.19
                        phaseTwo -> 0.14
                        else -> 0.09
                    }
                    val radiusScale = (if (phaseTwo) 1.08 else 1.0) * idleBlend +
                        1.12 * windupBlend +
                        1.22 * strikeBlend +
                        1.18 * roarBlend +
                        1.26 * leapBlend +
                        1.15 * chargeBlend +
                        1.42 * channelBlend
                    val angle = baseAngle + t * speed
                    localX = (cos(angle) * radius * radiusScale).toFloat()
                    localZ = (sin(angle) * radius * radiusScale).toFloat()
                    localY += hoverBob + (sin(t * 0.14 + index * 1.1) * 0.16).toFloat() + channelBlend * 0.65f + leapBlend * 0.30f
                    val yawDeg = part.yawDegrees + ((t * (if (pose == RigPose.CHANNEL) 16.0 else 8.0)) % 360.0).toFloat()
                    if (phaseTwo || pose == RigPose.CHANNEL) scaleMul = 1.10f
                    rotation = eulerRotation(yawDeg, part.pitchDegrees, 0f)
                }

                RigPartRole.CROWN -> {
                    if (headPart != null && activeHeadPos != null && activeHeadRot != null) {
                        val crownRel = Vector3f(
                            part.offsetX.toFloat() - headPart.offsetX.toFloat(),
                            part.offsetY.toFloat() - headPart.offsetY.toFloat(),
                            part.offsetZ.toFloat() - headPart.offsetZ.toFloat(),
                        ).rotate(activeHeadRot).add(activeHeadPos)
                        localX = crownRel.x
                        localY = crownRel.y
                        localZ = crownRel.z
                        rotation = Quaternionf(activeHeadRot)
                    } else {
                        localY += breath * 1.1f + roarBlend * 0.20f + windupBlend * 0.10f
                        val yawDeg = part.yawDegrees + headYawDelta + if (phaseTwo) (sin(t * 0.12) * 5.0).toFloat() else 0f
                        if (phaseTwo) scaleMul = 1.05f
                        rotation = eulerRotation(yawDeg, part.pitchDegrees, 0f)
                    }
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

    private fun computeJawOpenDegrees(t: Double, phaseTwo: Boolean, idleBlend: Float): Float {
        val idleJaw = (10f + if (phaseTwo) 4f else 0f) +
            (sin(t * 0.14) * (if (phaseTwo) 6.0 else 4.0)).toFloat() +
            walkBlend.toFloat() * (3f + (sin(walkPhase) * 3.0).toFloat())
        val biteChomp = 22f + (sin(t * 0.75) * 16.0).toFloat()
        val roarTremble = (sin(t * 0.60) * 4.0).toFloat()
        return (
            idleJaw * idleBlend +
                (32f + (sin(t * 0.50) * 3.0).toFloat()) * windupBlend +
                biteChomp * strikeBlend +
                (39f + roarTremble) * roarBlend +
                34f * leapBlend +
                28f * chargeBlend +
                (40f + roarTremble) * channelBlend
            ).coerceIn(2f, 46f)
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
        headYaw: Float,
    ) {
        windupBlend = lerpFloat(windupBlend, if (pose == RigPose.WINDUP) 1f else 0f, 0.32f)
        strikeBlend = lerpFloat(strikeBlend, if (pose == RigPose.STRIKE) 1f else 0f, 0.48f)
        roarBlend = lerpFloat(roarBlend, if (pose == RigPose.ROAR) 1f else 0f, 0.30f)
        leapBlend = lerpFloat(leapBlend, if (pose == RigPose.LEAP) 1f else 0f, 0.35f)
        chargeBlend = lerpFloat(chargeBlend, if (pose == RigPose.CHARGE) 1f else 0f, 0.38f)
        channelBlend = lerpFloat(channelBlend, if (pose == RigPose.CHANNEL) 1f else 0f, 0.28f)
        val peakBlend = maxOf(windupBlend, strikeBlend, roarBlend, leapBlend, chargeBlend, channelBlend)
        val idleBlend = (1f - peakBlend).coerceIn(0f, 1f)

        val t = animTick.toDouble()
        val breath = (sin(t * 0.08) * if (phaseTwo) 0.04 else 0.025).toFloat()
        val walkBob = (abs(sin(walkPhase)) * walkBlend * 0.04).toFloat()
        val headYawDelta = wrapAngle(headYaw - bodyYaw).coerceIn(-45f, 45f)
        val chestRearLift = channelBlend * 0.38f + roarBlend * 0.20f + windupBlend * 0.12f + leapBlend * 0.26f
        val chestPitch = -10f * roarBlend - 14f * channelBlend - 6f * windupBlend - 6f * leapBlend + 6f * chargeBlend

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

        val chestZLocal = -spec.trailStartOffset.toFloat()
        val bodyYawRad = Math.toRadians(bodyYaw.toDouble())
        var parentX = anchor.x + sin(bodyYawRad) * spec.trailStartOffset
        var parentZ = anchor.z - cos(bodyYawRad) * spec.trailStartOffset
        var parentYaw = bodyYaw

        val tailCount = (spec.parts.count { it.role == RigPartRole.BODY } - 1).coerceAtLeast(0)
        if (tailCount > 0) {
            val needInit = segWorld != anchor.world || segX.size != tailCount || run {
                val dx0 = parentX - segX[0]
                val dz0 = parentZ - segZ[0]
                dx0 * dx0 + dz0 * dz0 > 400.0
            }
            if (needInit) {
                segWorld = anchor.world
                segX = DoubleArray(tailCount)
                segY = DoubleArray(tailCount)
                segZ = DoubleArray(tailCount)
                segYaw = FloatArray(tailCount)
                lastSentSegX = DoubleArray(tailCount) { Double.NaN }
                lastSentSegY = DoubleArray(tailCount) { Double.NaN }
                lastSentSegZ = DoubleArray(tailCount) { Double.NaN }
                lastSentSegYaw = FloatArray(tailCount) { Float.NaN }
                for (k in 0 until tailCount) {
                    val dist = (k + 1) * spec.segmentSpacing
                    segX[k] = parentX + sin(bodyYawRad) * dist
                    segY[k] = anchor.y
                    segZ[k] = parentZ - cos(bodyYawRad) * dist
                    segYaw[k] = bodyYaw
                }
            }
        }

        val waveAmp = (0.04f + 0.08f * walkBlend.toFloat() + if (phaseTwo) 0.03f else 0f) * idleBlend +
            0.09f * windupBlend +
            0.22f * strikeBlend +
            0.15f * roarBlend +
            0.12f * leapBlend +
            0.24f * chargeBlend +
            0.18f * channelBlend
        val waveFreq = 0.11 + 0.07 * walkBlend + (if (phaseTwo) 0.03 else 0.0) + 0.10 * chargeBlend + 0.08 * strikeBlend

        val chestPart = spec.parts.firstOrNull { it.role == RigPartRole.BODY }
        val headPart = spec.parts.firstOrNull { it.role == RigPartRole.HEAD }
        val frontScaleMul = 1f + if (phaseTwo) 0.04f else 0f
        val chestOffX = chestPart?.offsetX?.toFloat() ?: 0f
        val chestOffY = chestPart?.offsetY?.toFloat() ?: 1.0f
        val chestOffZ = chestPart?.offsetZ?.toFloat() ?: 0f
        val chestPos = Vector3f(
            chestOffX,
            chestOffY + breath + walkBob + chestRearLift,
            chestZLocal + chestOffZ,
        )
        val chestRot = eulerRotation(
            chestPart?.yawDegrees ?: 0f,
            (chestPart?.pitchDegrees ?: 0f) + chestPitch,
            0f,
        )

        // Pivot the head from the lower neck collar inside the chest so turning or rearing never creates a gap.
        val headBreathBob = (sin(t * 0.12) * 0.025).toFloat()
        val headPitchDelta = idleBlend * anchor.pitch.coerceIn(-18f, 18f) * 0.38f -
            12f * channelBlend -
            10f * roarBlend -
            8f * windupBlend -
            6f * leapBlend +
            10f * chargeBlend +
            10f * strikeBlend
        val neckBaseLocal = Vector3f(0f, 1.15f, 1.15f)
        val headRot = headPart?.let {
            Quaternionf(chestRot)
                .rotateY(Math.toRadians(-(it.yawDegrees + headYawDelta).toDouble()).toFloat())
                .rotateX(Math.toRadians((it.pitchDegrees + headPitchDelta).toDouble()).toFloat())
        }
        val headPos = headPart?.let {
            val neckSocketRel = Vector3f(
                it.offsetX.toFloat() - chestOffX,
                it.offsetY.toFloat() - chestOffY - neckBaseLocal.y + headBreathBob,
                it.offsetZ.toFloat() - (chestZLocal + chestOffZ) - neckBaseLocal.z,
            )
            val neckSocketPos = neckSocketRel.mul(frontScaleMul).rotate(chestRot).add(chestPos)
            Vector3f(neckBaseLocal).mul(frontScaleMul).rotate(headRot!!).add(neckSocketPos)
        }

        var bodyIndex = 0
        displays.forEachIndexed { index, display ->
            if (!display.isValid) return@forEachIndexed
            val part = spec.parts.getOrNull(index) ?: return@forEachIndexed

            when (part.role) {
                RigPartRole.HEAD -> {
                    val pos = headPos ?: Vector3f(part.offsetX.toFloat(), part.offsetY.toFloat(), part.offsetZ.toFloat())
                    val rot = headRot?.let { Quaternionf(it) } ?: Quaternionf(chestRot)
                    if (rootTarget != null) {
                        display.teleport(rootTarget)
                    }
                    applyLocalTransform(
                        display = display,
                        part = part,
                        localX = pos.x,
                        localY = pos.y,
                        localZ = pos.z,
                        leftRotation = rot,
                        scaleMultiplier = frontScaleMul,
                    )
                }

                RigPartRole.JAW -> {
                    val jawOpenDeg = computeJawOpenDegrees(t, phaseTwo, idleBlend)
                    val basePos = headPos ?: chestPos
                    val baseRot = headRot ?: chestRot
                    val hinge = Vector3f(part.offsetX.toFloat(), part.offsetY.toFloat(), part.offsetZ.toFloat())
                        .mul(frontScaleMul)
                        .rotate(baseRot)
                        .add(basePos)
                    val jawRot = Quaternionf(baseRot).rotateX(Math.toRadians(jawOpenDeg.toDouble()).toFloat())
                    if (rootTarget != null) {
                        display.teleport(rootTarget)
                    }
                    applyLocalTransform(
                        display = display,
                        part = part,
                        localX = hinge.x,
                        localY = hinge.y,
                        localZ = hinge.z,
                        leftRotation = jawRot,
                        scaleMultiplier = frontScaleMul,
                    )
                }

                RigPartRole.LEFT_LEG, RigPartRole.RIGHT_LEG -> {
                    val sideSign = if (part.role == RigPartRole.RIGHT_LEG) 1f else -1f
                    val walkSwing = (sin(walkPhase) * walkBlend).toFloat() * sideSign
                    val stepLift = maxOf(0f, -(cos(walkPhase) * sideSign).toFloat()) * walkBlend.toFloat()
                    val strikeSwing = (sin(t * 0.45) * 24.0 * sideSign).toFloat() - 12f
                    val legPitchDeg = (walkSwing * 28f + (sin(t * 0.08) * 1.5).toFloat()) * idleBlend +
                        -14f * windupBlend +
                        strikeSwing * strikeBlend +
                        -36f * roarBlend +
                        -42f * leapBlend +
                        (walkSwing * 32f - 8f) * chargeBlend +
                        -40f * channelBlend
                    val legRollDeg = sideSign * (
                        stepLift * 5f * idleBlend +
                            4f * windupBlend +
                            6f * strikeBlend +
                            10f * roarBlend +
                            12f * leapBlend +
                            12f * channelBlend
                        )
                    val shoulderPos = Vector3f(
                        part.offsetX.toFloat(),
                        part.offsetY.toFloat() + stepLift * 0.16f,
                        part.offsetZ.toFloat(),
                    ).mul(frontScaleMul).rotate(chestRot).add(chestPos)
                    val legRot = Quaternionf(chestRot)
                        .rotateX(Math.toRadians((part.pitchDegrees + legPitchDeg).toDouble()).toFloat())
                        .rotateZ(Math.toRadians(legRollDeg.toDouble()).toFloat())
                    if (rootTarget != null) {
                        display.teleport(rootTarget)
                    }
                    applyLocalTransform(
                        display = display,
                        part = part,
                        localX = shoulderPos.x,
                        localY = shoulderPos.y,
                        localZ = shoulderPos.z,
                        leftRotation = legRot,
                        scaleMultiplier = frontScaleMul,
                    )
                }

                RigPartRole.LEFT_WING, RigPartRole.RIGHT_WING -> {
                    val sideSign = if (part.role == RigPartRole.RIGHT_WING) 1f else -1f
                    val flapSpeed = 0.12 + (if (phaseTwo) 0.05 else 0.0) +
                        maxOf(roarBlend, channelBlend, leapBlend, strikeBlend) * 0.14
                    val flapWave = sin(t * flapSpeed).toFloat()
                    val flapBase = 26f + roarBlend * 14f + channelBlend * 18f + leapBlend * 20f - chargeBlend * 12f
                    val flapAmp = (10f + if (phaseTwo) 5f else 0f) * idleBlend +
                        15f * windupBlend +
                        19f * strikeBlend +
                        18f * roarBlend +
                        24f * leapBlend +
                        10f * chargeBlend +
                        22f * channelBlend
                    val rollDeg = sideSign * (flapBase + flapWave * flapAmp)
                    val yawDeg = part.yawDegrees - sideSign * (flapWave * 5f + chargeBlend * 18f + strikeBlend * 10f - roarBlend * 10f)
                    val pitchDeg = part.pitchDegrees + chargeBlend * 10f - roarBlend * 8f - channelBlend * 10f
                    val wingSocket = Vector3f(
                        part.offsetX.toFloat() - chestOffX,
                        part.offsetY.toFloat() - chestOffY,
                        part.offsetZ.toFloat() - chestOffZ,
                    ).mul(frontScaleMul).rotate(chestRot).add(chestPos)
                    val wingRot = Quaternionf(chestRot).mul(eulerRotation(yawDeg, pitchDeg, rollDeg))
                    if (rootTarget != null) {
                        display.teleport(rootTarget)
                    }
                    applyLocalTransform(
                        display = display,
                        part = part,
                        localX = wingSocket.x,
                        localY = wingSocket.y,
                        localZ = wingSocket.z,
                        leftRotation = wingRot,
                        scaleMultiplier = 1f + if (phaseTwo) 0.03f else 0f,
                    )
                }

                else -> {
                    val segIdx = bodyIndex++
                    if (segIdx == 0) {
                        // Front chest stays anchored to rootTarget so planted forelegs do not roll sideways.
                        if (rootTarget != null) {
                            display.teleport(rootTarget)
                        }
                        applyLocalTransform(
                            display = display,
                            part = part,
                            localX = chestPos.x,
                            localY = chestPos.y,
                            localZ = chestPos.z,
                            leftRotation = Quaternionf(chestRot),
                            scaleMultiplier = frontScaleMul,
                        )
                    } else {
                        val k = (segIdx - 1).coerceIn(0, tailCount - 1)
                        val dx = parentX - segX[k]
                        val dz = parentZ - segZ[k]
                        val rawYaw = if (dx * dx + dz * dz > 1e-4) {
                            Math.toDegrees(atan2(-dx, dz)).toFloat()
                        } else {
                            parentYaw
                        }
                        // Clamp per-joint bend so the tail curves cleanly instead of folding into itself on 180-degree turns.
                        val clampedYaw = parentYaw + wrapAngle(rawYaw - parentYaw).coerceIn(-28f, 28f)
                        segYaw[k] = lerpAngle(segYaw[k], clampedYaw, 0.42f)
                        val segRad = Math.toRadians(segYaw[k].toDouble())
                        segX[k] = parentX + sin(segRad) * spec.segmentSpacing
                        segZ[k] = parentZ - cos(segRad) * spec.segmentSpacing
                        segY[k] += (anchor.y - segY[k]) * 0.35

                        val targetY = segY[k] + part.offsetY
                        val moved = lastSentSegX[k].isNaN() ||
                            abs(segX[k] - lastSentSegX[k]) > 0.001 ||
                            abs(targetY - lastSentSegY[k]) > 0.001 ||
                            abs(segZ[k] - lastSentSegZ[k]) > 0.001 ||
                            abs(wrapAngle(segYaw[k] - lastSentSegYaw[k])) > 0.05f
                        if (moved) {
                            lastSentSegX[k] = segX[k]
                            lastSentSegY[k] = targetY
                            lastSentSegZ[k] = segZ[k]
                            lastSentSegYaw[k] = segYaw[k]
                            display.teleport(Location(anchor.world, segX[k], targetY, segZ[k], segYaw[k], 0f))
                            hitboxes[k]?.let { hitbox ->
                                if (hitbox.isValid) {
                                    hitbox.teleport(Location(anchor.world, segX[k], segY[k], segZ[k]))
                                }
                            }
                        }

                        val taper = (k + 1).toFloat() / tailCount.toFloat()
                        val phase = t * waveFreq - (k + 1) * 0.72
                        val sinPhase = sin(phase).toFloat()
                        val waveX = sinPhase * waveAmp * taper
                        val waveYaw = sinPhase * (5f + 7f * walkBlend.toFloat() + 10f * strikeBlend) * taper
                        val waveRoll = sinPhase * (3.5f + 3f * walkBlend.toFloat() + 4f * chargeBlend) * taper
                        val waveY = (sin(t * 0.12 - (k + 1) * 0.5) * 0.03 * taper).toFloat() +
                            if (k == 0) channelBlend * 0.14f + roarBlend * 0.06f else 0f

                        applyLocalTransform(
                            display = display,
                            part = part,
                            localX = waveX,
                            localY = waveY,
                            localZ = 0f,
                            leftRotation = eulerRotation(part.yawDegrees + waveYaw, part.pitchDegrees, waveRoll),
                            scaleMultiplier = 1f,
                        )

                        parentX = segX[k]
                        parentZ = segZ[k]
                        parentYaw = segYaw[k]
                    }
                }
            }
        }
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
        hitboxes.values.forEach { hitbox ->
            if (hitbox.isValid) {
                hitbox.remove()
            }
        }
        segWorld = null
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

        val hitboxes = mutableMapOf<Int, Interaction>()
        val tailCount = (spec.parts.count { it.role == RigPartRole.BODY } - 1).coerceAtLeast(0)
        if (spec.segmentedSpine && tailCount >= 3) {
            listOf(
                1 to (2.5f to 2.2f),
                3 to (2.1f to 1.8f),
            ).forEach { (tailIdx, dims) ->
                if (tailIdx < tailCount) {
                    hitboxes[tailIdx] = world.spawn(anchor, Interaction::class.java) { box ->
                        box.isPersistent = false
                        box.isResponsive = true
                        box.interactionWidth = dims.first
                        box.interactionHeight = dims.second
                        box.persistentDataContainer.set(keys.bossRigOwner, PersistentDataType.STRING, ownerTag)
                    }
                }
            }
        }

        return ActiveDisplayRig(ownerId, spec, displays, bedrockStand, hitboxes).also { it.sync(anchor) }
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
        if (entity !is Display && entity !is ArmorStand && entity !is Interaction) return false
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
