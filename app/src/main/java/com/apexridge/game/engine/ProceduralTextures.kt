package com.apexridge.game.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLUtils
import com.apexridge.game.world.PerlinNoise
import kotlin.math.abs
import kotlin.math.sin

object ProceduralTextures {

    fun createGrassTexture(size: Int = 256): Int {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x.toFloat() / size
                val v = y.toFloat() / size
                val n = PerlinNoise.tileable(u, v, 8f, 11)
                val blade = PerlinNoise.tileable(u, v, 28f, 37)
                val g = (88 + n * 48 + blade * 24).toInt().coerceIn(50, 175)
                val r = (42 + n * 28 + blade * 10).toInt().coerceIn(25, 110)
                val b = (32 + n * 18).toInt().coerceIn(18, 70)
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
                val n = PerlinNoise.tileable(u, v, 10f, 53)
                val grit = PerlinNoise.tileable(u, v, 32f, 91)
                val r = (108 + n * 40 + grit * 22).toInt().coerceIn(60, 175)
                val g = (78 + n * 28 + grit * 16).toInt().coerceIn(45, 130)
                val b = (50 + n * 18 + grit * 10).toInt().coerceIn(30, 95)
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
                val n = PerlinNoise.tileable(u, v, 6f, 107)
                val strata = (sin(v * 24f + n * 3.5f) * 0.5f + 0.5f)
                val crack = PerlinNoise.tileable(u, v, 20f, 139)
                val base = (76 + n * 36 + strata * 26 + crack * 18).toInt().coerceIn(42, 165)
                val r = (base + 4).coerceAtMost(255)
                val g = (base + 2).coerceAtMost(255)
                val b = (base + 8).coerceAtMost(255)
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
                val ripple = (sin((u * 12f + v * 4f) * Math.PI.toFloat() * 2f + PerlinNoise.tileable(u, v, 5f, 17) * 2.2f) * 0.5f + 0.5f)
                val grain = PerlinNoise.tileable(u, v, 30f, 71)
                val r = (176 + ripple * 26 + grain * 16).toInt().coerceIn(140, 230)
                val g = (156 + ripple * 22 + grain * 14).toInt().coerceIn(120, 210)
                val b = (112 + ripple * 16 + grain * 12).toInt().coerceIn(85, 165)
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
                val noise = PerlinNoise.tileable(u, v, 24f, 19)
                var r = (34 + noise * 18).toInt().coerceIn(24, 62)
                var g = (38 + noise * 18).toInt().coerceIn(26, 66)
                var b = (44 + noise * 20).toInt().coerceIn(30, 74)

                // Outer edge cyan/white shoulder line
                val edge = abs(u - 0.5f)
                if (edge > 0.44f) {
                    // Subtle red/cyan apex rumble curb
                    val block = ((v * 6f).toInt() % 2 == 0)
                    if (block) {
                        r = 0; g = 215; b = 245
                    } else {
                        r = 225; g = 235; b = 242
                    }
                } else if (edge > 0.39f && edge < 0.415f) {
                    r = 210; g = 225; b = 235
                }

                // Dashed neon-green/white center stripe
                if (edge < 0.018f && (v * 4f) % 1f < 0.52f) {
                    r = 40; g = 245; b = 165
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
