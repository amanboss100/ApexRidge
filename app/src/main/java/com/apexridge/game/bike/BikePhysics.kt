package com.apexridge.game.bike

import com.apexridge.game.world.PerlinNoise
import com.apexridge.game.world.SplineRoad
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class BikePhysics(private val road: SplineRoad) {
    var x = 0f
    var y = 0f
    var z = 0f
    var headingDeg = 0f
    var speed = 0f          // m/s
    var leanDeg = 0f
    var steerVisualDeg = 0f
    var wheelSpinDeg = 0f
    var pitchDeg = 0f
    var nitro = 100f
    var totalDistanceM = 0f
    var surfaceLabel = "ASPHALT"

    @Volatile var throttle = false
    @Volatile var brake = false
    @Volatile var steerLeft = false
    @Volatile var steerRight = false
    @Volatile var nitroPressed = false

    init {
        resetToRoad()
    }

    fun resetToRoad() {
        val s = road.samples.first()
        x = s.x
        y = s.y + 0.08f
        z = s.z
        headingDeg = Math.toDegrees(atan2(s.tx.toDouble(), s.tz.toDouble())).toFloat()
        speed = 0f
        leanDeg = 0f
        nitro = 100f
    }

    fun update(dtRaw: Float) {
        val dt = dtRaw.coerceIn(0.001f, 0.05f)
        val rq = road.queryNearest(x, z)
        val onRoad = rq.dist < road.roadWidth * 0.56f
        val inWater = y < PerlinNoise.WATER_LEVEL + 0.28f

        surfaceLabel = when {
            inWater -> "WATER"
            onRoad -> "ASPHALT"
            else -> "OFF-ROAD"
        }

        val maxSpeed = when {
            inWater -> 16f
            onRoad -> 58f      // ~208 km/h
            else -> 36f
        }
        val usingNitro = nitroPressed && nitro > 2f && throttle
        val top = if (usingNitro) maxSpeed * 1.28f else maxSpeed
        val accel = if (usingNitro) 34f else if (onRoad) 20f else 12.5f

        if (throttle) {
            speed += accel * dt
        } else if (brake) {
            speed -= (if (speed > 2f) 32f else 12f) * dt
        } else {
            val drag = if (inWater) 18f else if (onRoad) 6.5f else 11.5f
            speed *= (1f - (drag * 0.06f) * dt).coerceIn(0f, 1f)
            if (abs(speed) < 0.25f) speed = 0f
        }

        if (usingNitro) {
            nitro = (nitro - 28f * dt).coerceAtLeast(0f)
        } else {
            nitro = (nitro + 9f * dt).coerceAtMost(100f)
        }
        speed = speed.coerceIn(-10f, top)

        val steerInput = (if (steerLeft) 1f else 0f) - (if (steerRight) 1f else 0f)
        val steerRate = (66f - (abs(speed) / 60f) * 26f).coerceIn(28f, 66f)
        if (abs(speed) > 0.3f) {
            val dirSign = if (speed >= 0f) 1f else -1f
            headingDeg += steerInput * steerRate * dt * dirSign
        }

        val targetLean = steerInput * (abs(speed) / 28f).coerceIn(0.15f, 1.0f) * 34f
        leanDeg += (targetLean - leanDeg) * (8f * dt).coerceAtMost(1f)
        val targetSteer = steerInput * 18f
        steerVisualDeg += (targetSteer - steerVisualDeg) * (12f * dt).coerceAtMost(1f)

        val rad = Math.toRadians(headingDeg.toDouble())
        val fx = sin(rad).toFloat()
        val fz = cos(rad).toFloat()

        x += fx * speed * dt
        z += fz * speed * dt
        totalDistanceM += abs(speed) * dt

        // Soft world boundary so player stays inside the open-world valley
        val limit = PerlinNoise.WORLD_HALF - 22f
        if (x > limit || x < -limit) {
            x = x.coerceIn(-limit, limit)
            speed *= 0.6f
        }
        if (z > limit || z < -limit) {
            z = z.coerceIn(-limit, limit)
            speed *= 0.6f
        }

        // Ground height blends smoothly between spline road and Perlin terrain
        val terrainY = PerlinNoise.terrainHeight(x, z)
        val groundY = if (onRoad) rq.y else terrainY
        val targetY = groundY.coerceAtLeast(PerlinNoise.WATER_LEVEL - 0.15f)
        y += (targetY - y) * (14f * dt).coerceAtMost(1f)

        // Compute chassis pitch from slope ahead
        val hAhead = if (onRoad) rq.y else PerlinNoise.terrainHeight(x + fx * 1.6f, z + fz * 1.6f)
        val targetPitch = Math.toDegrees(atan2((targetY - hAhead).toDouble(), 1.6)).toFloat().coerceIn(-22f, 22f)
        pitchDeg += (targetPitch - pitchDeg) * (8f * dt).coerceAtMost(1f)

        wheelSpinDeg = (wheelSpinDeg + speed * dt * 145f) % 360f
    }
}
