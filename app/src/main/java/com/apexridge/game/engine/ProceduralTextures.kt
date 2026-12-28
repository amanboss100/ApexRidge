package com.apexridge.game.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLUtils
import com.apexridge.game.world.PerlinNoise
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

object ProceduralTextures {

    fun createGrassTexture(size: Int = 256): Int {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val v = y.toFloat() / size
                val patch = PerlinNoise.tileable(u, v, 6f, 11)
                val fine = PerlinNoise.tileable(u, v, 24f, 37)
                val dry = PerlinNoise.tileable(u, v, 10f, 73)
                // Natural desaturated alpine olive/meadow grass
                val r = (58 + patch * 24 + dry * 28 + fine * 12).toInt().coerceIn(38, 128)
                val g = (74 + patch * 30 + dry * 14 + fine * 16).toInt().coerceIn(50, 138)
                val b = (38 + patch * 12 + fine * 8).toInt().coerceIn(26, 72)
                bmp.setPixel(x, y, Color.rgb(r, g, b))
            }
        }
        return upload(bmp, repeat = true)
    }

    fun createDirtTexture(size: Int = 256): Int {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val v = y.toFloat() / size
                val n = PerlinNoise.tileable(u, v, 8f, 53)
                val grit = PerlinNoise.tileable(u, v, 30f, 91)
                val r = (92 + n * 32 + grit * 20).toInt().coerceIn(55, 148)
                val g = (74 + n * 24 + grit * 14).toInt().coerceIn(45, 120)
                val b = (56 + n * 18 + grit * 10).toInt().coerceIn(35, 96)
                bmp.setPixel(x, y, Color.rgb(r, g, b))
            }
        }
        return upload(bmp, repeat = true)
    }

    fun createRockTexture(size: Int = 256): Int {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val v = y.toFloat() / size
                val macro = PerlinNoise.tileable(u, v, 6f, 107)
                val strata = sin(v * 20f + macro * 4.2f) * 0.5f + 0.5f
                val crack = PerlinNoise.tileable(u, v, 22f, 139)
                val luma = (78 + macro * 30 + strata * 22 + crack * 18).toInt().coerceIn(48, 154)
                val r = (luma + 3).coerceAtMost(255)
                val g = (luma + 1).coerceAtMost(255)
                val b = (luma + 5).coerceAtMost(255)
                bmp.setPixel(x, y, Color.rgb(r, g, b))
            }
        }
        return upload(bmp, repeat = true)
    }

    fun createSandTexture(size: Int = 256): Int {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val v = y.toFloat() / size
                val ripple = sin((u * 10f + v * 3f) * Math.PI.toFloat() * 2f + PerlinNoise.tileable(u, v, 5f, 17) * 2.0f) * 0.5f + 0.5f
                val grain = PerlinNoise.tileable(u, v, 28f, 71)
                val r = (146 + ripple * 22 + grain * 14).toInt().coerceIn(115, 194)
                val g = (132 + ripple * 18 + grain * 12).toInt().coerceIn(102, 176)
                val b = (106 + ripple * 14 + grain * 10).toInt().coerceIn(82, 146)
                bmp.setPixel(x, y, Color.rgb(r, g, b))
            }
        }
        return upload(bmp, repeat = true)
    }

    fun createRoadTexture(size: Int = 256): Int {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val v = y.toFloat() / size
                val agg = PerlinNoise.tileable(u, v, 32f, 19)
                val macro = PerlinNoise.tileable(u, v, 8f, 61)
                // Dark weathered asphalt with subtle tire-track darkening
                val trackL = exp(-((u - 0.30f) * (u - 0.30f)) / 0.008f)
                val trackR = exp(-((u - 0.70f) * (u - 0.70f)) / 0.008f)
                val tireWear = (trackL + trackR) * 14f

                var base = (54f + agg * 22f + macro * 12f - tireWear).toInt().coerceIn(28, 92)
                var r = base
                var g = base
                var b = (base + 2).coerceAtMost(255)

                val edge = abs(u - 0.5f)
                // Gravel shoulder right at the outer edge
                if (edge > 0.455f) {
                    val gv = (86 + agg * 26).toInt().coerceIn(60, 128)
                    r = gv; g = gv - 6; b = gv - 16
                } else if (edge > 0.405f && edge < 0.432f) {
                    // Slightly weathered solid white highway edge line
                    val wear = (0.76f + macro * 0.24f)
                    r = (214 * wear).toInt()
                    g = (212 * wear).toInt()
                    b = (206 * wear).toInt()
                }

                // Dashed amber/yellow mountain highway center line
                if (edge < 0.015f && ((v * 3.0f) % 1.0f) < 0.46f) {
                    val wear = (0.82f + macro * 0.18f)
                    r = (224 * wear).toInt()
                    g = (176 * wear).toInt()
                    b = (56 * wear).toInt()
                }

                bmp.setPixel(x, y, Color.rgb(r, g, b))
            }
        }
        return upload(bmp, repeat = true)
    }

    private fun upload(bitmap: Bitmap, repeat: Boolean): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        bitmap.recycle()
        return id
    }
}
