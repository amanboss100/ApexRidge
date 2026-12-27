package com.apexridge.game.world

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sqrt

object PerlinNoise {
    const val WORLD_HALF = 220f
    const val WATER_LEVEL = 0.2f

    private val perm = IntArray(512)

    init {
        val base = IntArray(256) { it }
        var seed = 20270123
        for (i in 255 downTo 1) {
            seed = seed * 1664525 + 1013904223
            val j = ((seed ushr 1) % (i + 1))
            val tmp = base[i]
            base[i] = base[j]
            base[j] = tmp
        }
        for (i in 0 until 512) {
            perm[i] = base[i and 255]
        }
    }

    private fun fade(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)
    private fun lerp(a: Float, b: Float, t: Float): Float = a + t * (b - a)

    private fun grad(hash: Int, x: Float, y: Float): Float {
        return when (hash and 7) {
            0 -> x + y
            1 -> -x + y
            2 -> x - y
            3 -> -x - y
            4 -> x
            5 -> -x
            6 -> y
            else -> -y
        }
    }

    fun noise(x: Float, y: Float, seedOffset: Int = 0): Float {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        val xf = x - xi
        val yf = y - yi

        val X = (xi + seedOffset) and 255
        val Y = (yi + seedOffset * 3) and 255

        val u = fade(xf)
        val v = fade(yf)

        val aa = perm[perm[X] + Y]
        val ab = perm[perm[X] + Y + 1]
        val ba = perm[perm[X + 1] + Y]
        val bb = perm[perm[X + 1] + Y + 1]

        val x1 = lerp(grad(aa, xf, yf), grad(ba, xf - 1f, yf), u)
        val x2 = lerp(grad(ab, xf, yf - 1f), grad(bb, xf - 1f, yf - 1f), u)
        return lerp(x1, x2, v)
    }

    fun fbm(x: Float, y: Float, octaves: Int = 5): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += noise(x * freq, y * freq, i * 17) * amp
            norm += amp
            freq *= 2.04f
            amp *= 0.48f
        }
        return sum / norm
    }

    /** Tileable noise for seamless procedural PBR textures. */
    fun tileable(u: Float, v: Float, freq: Float, seed: Int): Float {
        val x = u * freq
        val y = v * freq
        val p = freq.toInt().coerceAtLeast(1)
        val n00 = noise(x, y, seed)
        val n10 = noise(x - p, y, seed)
        val n01 = noise(x, y - p, seed)
        val n11 = noise(x - p, y - p, seed)
        val s = lerp(lerp(n00, n10, u), lerp(n01, n11, u), v)
        return (s * 0.5f + 0.5f).coerceIn(0f, 1f)
    }

    /** Continuous open-world height including coastal lagoon + rolling mountains. */
    fun terrainHeight(x: Float, z: Float): Float {
        val dist = hypot(x, z)
        val baseHills = fbm(x * 0.0085f, z * 0.0085f, 5) * 26f
        val ridges = (1f - kotlin.math.abs(fbm(x * 0.017f + 13.7f, z * 0.017f - 8.3f, 3))) * 10f

        // Carve a scenic lake basin slightly off-center for the water shader showcase
        val lakeDist = hypot(x - 36f, z + 28f)
        val lakeCarve = if (lakeDist < 72f) {
            val t = (1f - lakeDist / 72f)
            -t * t * 14f
        } else 0f

        // Outer mountain rim keeps the open world naturally framed
        val rimStart = WORLD_HALF * 0.62f
        val rim = if (dist > rimStart) {
            val t = ((dist - rimStart) / (WORLD_HALF - rimStart)).coerceIn(0f, 1.4f)
            t * t * 28f
        } else 0f

        // Smooth valley bowl near origin so spawn is scenic & rideable
        val h = baseHills + ridges * 0.45f + lakeCarve + rim - 1.5f
        return h
    }

    fun terrainNormal(x: Float, z: Float, eps: Float = 0.8f): FloatArray {
        val hL = terrainHeight(x - eps, z)
        val hR = terrainHeight(x + eps, z)
        val hD = terrainHeight(x, z - eps)
        val hU = terrainHeight(x, z + eps)
        val nx = hL - hR
        val ny = 2f * eps
        val nz = hD - hU
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        return floatArrayOf(nx / len, ny / len, nz / len)
    }
}
