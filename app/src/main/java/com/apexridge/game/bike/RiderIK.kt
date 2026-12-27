package com.apexridge.game.bike

import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time analytic 2-bone Inverse Kinematics solver.
 * Locks rider hands to rotating handlebars and feet to footpegs while leaning into turns.
 */
object RiderIK {

    fun solveTwoBoneIK(
        root: FloatArray,
        target: FloatArray,
        lenA: Float,
        lenB: Float,
        poleHint: FloatArray
    ): FloatArray {
        val dx = target[0] - root[0]
        val dy = target[1] - root[1]
        val dz = target[2] - root[2]
        val rawDist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        val dist = rawDist.coerceIn(kotlin.math.abs(lenA - lenB) + 0.02f, lenA + lenB - 0.02f)

        val dirX = dx / rawDist
        val dirY = dy / rawDist
        val dirZ = dz / rawDist

        // Law of cosines for elbow/knee bend angle
        val cosAngle = ((lenA * lenA + dist * dist - lenB * lenB) / (2f * lenA * dist)).coerceIn(-1f, 1f)
        val sinAngle = sqrt((1f - cosAngle * cosAngle).coerceAtLeast(0f))

        // Orthonormal bend direction using pole vector
        val dotP = poleHint[0] * dirX + poleHint[1] * dirY + poleHint[2] * dirZ
        var bendX = poleHint[0] - dirX * dotP
        var bendY = poleHint[1] - dirY * dotP
        var bendZ = poleHint[2] - dirZ * dotP
        val bendLen = sqrt(bendX * bendX + bendY * bendY + bendZ * bendZ).coerceAtLeast(1e-4f)
        bendX /= bendLen; bendY /= bendLen; bendZ /= bendLen

        val along = lenA * cosAngle
        val out = lenA * sinAngle
        return floatArrayOf(
            root[0] + dirX * along + bendX * out,
            root[1] + dirY * along + bendY * out,
            root[2] + dirZ * along + bendZ * out
        )
    }

    fun drawRiderWithIK(
        vp: FloatArray,
        bikeMatrix: FloatArray,
        bikeMesh: BikeMesh,
        steerAngleDeg: Float,
        leanDeg: Float,
        speedRatio: Float
    ) {
        val leanShiftX = -(leanDeg / 40f) * 0.20f
        val tuck = speedRatio.coerceIn(0f, 1f) * 0.16f

        val pelvis = floatArrayOf(leanShiftX * 0.4f, 1.18f, -0.34f)
        val shoulderCenter = floatArrayOf(leanShiftX, 1.72f - tuck, 0.04f + tuck * 0.55f)
        val head = floatArrayOf(leanShiftX * 1.15f, 1.98f - tuck * 1.15f, 0.18f + tuck * 0.65f)

        // Draw torso & helmet
        bikeMesh.drawSegment(vp, bikeMatrix, pelvis, shoulderCenter, 0.165f, 0.10f, 0.14f, 0.20f)
        bikeMesh.drawPart(vp, bikeMatrix, head[0], head[1], head[2], 0f, 0f, 0f, 0.17f, 0.18f, 0.21f, 0.0f, 0.90f, 1.0f, 0.25f, bikeMesh.sphere)
        // Helmet visor
        bikeMesh.drawPart(vp, bikeMatrix, head[0], head[1] - 0.02f, head[2] + 0.15f, 12f, 0f, 0f, 0.22f, 0.09f, 0.08f, 0.04f, 0.08f, 0.12f, 0.4f)

        // Handlebar grip targets rotated by steering angle
        val rad = Math.toRadians(steerAngleDeg.toDouble())
        val cr = cos(rad).toFloat()
        val sr = sin(rad).toFloat()
        val pivotZ = 0.58f
        val gripOffsetX = 0.39f
        val handL = floatArrayOf(-gripOffsetX * cr, 1.38f, pivotZ + gripOffsetX * sr)
        val handR = floatArrayOf(gripOffsetX * cr, 1.38f, pivotZ - gripOffsetX * sr)

        val shoulderL = floatArrayOf(shoulderCenter[0] - 0.22f, shoulderCenter[1], shoulderCenter[2])
        val shoulderR = floatArrayOf(shoulderCenter[0] + 0.22f, shoulderCenter[1], shoulderCenter[2])

        val elbowL = solveTwoBoneIK(shoulderL, handL, 0.34f, 0.34f, floatArrayOf(-0.85f, 0.25f, -0.45f))
        val elbowR = solveTwoBoneIK(shoulderR, handR, 0.34f, 0.34f, floatArrayOf(0.85f, 0.25f, -0.45f))

        // Render arms (upper + forearm)
        bikeMesh.drawSegment(vp, bikeMatrix, shoulderL, elbowL, 0.068f, 0.08f, 0.18f, 0.26f)
        bikeMesh.drawSegment(vp, bikeMatrix, elbowL, handL, 0.056f, 0.0f, 0.90f, 1.0f)
        bikeMesh.drawSegment(vp, bikeMatrix, shoulderR, elbowR, 0.068f, 0.08f, 0.18f, 0.26f)
        bikeMesh.drawSegment(vp, bikeMatrix, elbowR, handR, 0.056f, 0.0f, 0.90f, 1.0f)

        // Footpegs & legs IK
        val hipL = floatArrayOf(pelvis[0] - 0.16f, pelvis[1], pelvis[2])
        val hipR = floatArrayOf(pelvis[0] + 0.16f, pelvis[1], pelvis[2])
        val pegL = floatArrayOf(-0.28f, 0.72f, -0.26f)
        val pegR = floatArrayOf(0.28f, 0.72f, -0.26f)

        val kneeL = solveTwoBoneIK(hipL, pegL, 0.42f, 0.40f, floatArrayOf(-0.65f, 0.25f, 0.75f))
        val kneeR = solveTwoBoneIK(hipR, pegR, 0.42f, 0.40f, floatArrayOf(0.65f, 0.25f, 0.75f))

        bikeMesh.drawSegment(vp, bikeMatrix, hipL, kneeL, 0.085f, 0.10f, 0.14f, 0.20f)
        bikeMesh.drawSegment(vp, bikeMatrix, kneeL, pegL, 0.072f, 0.0f, 0.95f, 0.62f)
        bikeMesh.drawSegment(vp, bikeMatrix, hipR, kneeR, 0.085f, 0.10f, 0.14f, 0.20f)
        bikeMesh.drawSegment(vp, bikeMatrix, kneeR, pegR, 0.072f, 0.0f, 0.95f, 0.62f)
    }
}
