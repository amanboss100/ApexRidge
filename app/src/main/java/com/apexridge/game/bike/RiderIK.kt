package com.apexridge.game.bike

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object RiderIK {

    fun solveTwoBoneIK(
        root: FloatArray, target: FloatArray,
        lenA: Float, lenB: Float, poleHint: FloatArray
    ): FloatArray {
        val dx = target[0] - root[0]; val dy = target[1] - root[1]; val dz = target[2] - root[2]
        val rawDist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        val dist = rawDist.coerceIn(kotlin.math.abs(lenA - lenB) + 0.02f, lenA + lenB - 0.02f)

        val dirX = dx / rawDist; val dirY = dy / rawDist; val dirZ = dz / rawDist
        val cosAngle = ((lenA * lenA + dist * dist - lenB * lenB) / (2f * lenA * dist)).coerceIn(-1f, 1f)
        val sinAngle = sqrt((1f - cosAngle * cosAngle).coerceAtLeast(0f))

        val dotP = poleHint[0] * dirX + poleHint[1] * dirY + poleHint[2] * dirZ
        var bx = poleHint[0] - dirX * dotP; var by = poleHint[1] - dirY * dotP; var bz = poleHint[2] - dirZ * dotP
        val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-4f)
        bx /= bLen; by /= bLen; bz /= bLen

        val along = lenA * cosAngle; val out = lenA * sinAngle
        return floatArrayOf(root[0] + dirX * along + bx * out, root[1] + dirY * along + by * out, root[2] + dirZ * along + bz * out)
    }

    fun drawRiderWithIK(
        vp: FloatArray, bikeMatrix: FloatArray, bikeMesh: BikeMesh,
        steerAngleDeg: Float, leanDeg: Float, speedRatio: Float
    ) {
        val leanShiftX = -(leanDeg / 40f) * 0.22f
        val tuck = speedRatio.coerceIn(0f, 1f) * 0.17f

        val pelvis = floatArrayOf(leanShiftX * 0.4f, 1.18f, -0.34f)
        val shoulderCenter = floatArrayOf(leanShiftX, 1.72f - tuck, 0.04f + tuck * 0.55f)
        val head = floatArrayOf(leanShiftX * 1.15f, 1.98f - tuck * 1.15f, 0.18f + tuck * 0.65f)

        // Realistic matte charcoal leather jacket & glossy carbon helmet
        bikeMesh.drawSegment(vp, bikeMatrix, pelvis, shoulderCenter, 0.165f, 0.06f, 0.065f, 0.075f, 0.72f)
        bikeMesh.drawPart(vp, bikeMatrix, head[0], head[1], head[2], 0f, 0f, 0f, 0.17f, 0.18f, 0.21f, 0.08f, 0.09f, 0.10f, 0f, bikeMesh.sphere, 0.68f, 0.16f)
        bikeMesh.drawPart(vp, bikeMatrix, head[0], head[1] - 0.02f, head[2] + 0.15f, 12f, 0f, 0f, 0.22f, 0.09f, 0.08f, 0.03f, 0.05f, 0.07f, 0f, bikeMesh.cube, 0.9f, 0.08f)

        val rad = Math.toRadians(steerAngleDeg.toDouble())
        val cr = cos(rad).toFloat(); val sr = sin(rad).toFloat()
        val pivotZ = 0.58f; val gx = 0.39f
        val handL = floatArrayOf(-gx * cr, 1.38f, pivotZ + gx * sr)
        val handR = floatArrayOf(gx * cr, 1.38f, pivotZ - gx * sr)

        val shL = floatArrayOf(shoulderCenter[0] - 0.22f, shoulderCenter[1], shoulderCenter[2])
        val shR = floatArrayOf(shoulderCenter[0] + 0.22f, shoulderCenter[1], shoulderCenter[2])
        val elL = solveTwoBoneIK(shL, handL, 0.34f, 0.34f, floatArrayOf(-0.85f, 0.25f, -0.45f))
        val elR = solveTwoBoneIK(shR, handR, 0.34f, 0.34f, floatArrayOf(0.85f, 0.25f, -0.45f))

        bikeMesh.drawSegment(vp, bikeMatrix, shL, elL, 0.068f, 0.07f, 0.075f, 0.085f, 0.68f)
        bikeMesh.drawSegment(vp, bikeMatrix, elL, handL, 0.056f, 0.44f, 0.04f, 0.045f, 0.55f)
        bikeMesh.drawSegment(vp, bikeMatrix, shR, elR, 0.068f, 0.07f, 0.075f, 0.085f, 0.68f)
        bikeMesh.drawSegment(vp, bikeMatrix, elR, handR, 0.056f, 0.44f, 0.04f, 0.045f, 0.55f)

        val hipL = floatArrayOf(pelvis[0] - 0.16f, pelvis[1], pelvis[2])
        val hipR = floatArrayOf(pelvis[0] + 0.16f, pelvis[1], pelvis[2])
        val pegL = floatArrayOf(-0.28f, 0.72f, -0.26f)
        val pegR = floatArrayOf(0.28f, 0.72f, -0.26f)
        val knL = solveTwoBoneIK(hipL, pegL, 0.42f, 0.40f, floatArrayOf(-0.65f, 0.25f, 0.75f))
        val knR = solveTwoBoneIK(hipR, pegR, 0.42f, 0.40f, floatArrayOf(0.65f, 0.25f, 0.75f))

        bikeMesh.drawSegment(vp, bikeMatrix, hipL, knL, 0.085f, 0.055f, 0.06f, 0.07f, 0.75f)
        bikeMesh.drawSegment(vp, bikeMatrix, knL, pegL, 0.072f, 0.045f, 0.045f, 0.05f, 0.62f)
        bikeMesh.drawSegment(vp, bikeMatrix, hipR, knR, 0.085f, 0.055f, 0.06f, 0.07f, 0.75f)
        bikeMesh.drawSegment(vp, bikeMatrix, knR, pegR, 0.072f, 0.045f, 0.045f, 0.05f, 0.62f)
    }
}
