package com.apexridge.game.world

import android.opengl.GLES30
import com.apexridge.game.engine.ShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.hypot
import kotlin.math.sqrt

data class RoadSample(
    val x: Float, val y: Float, val z: Float,
    val tx: Float, val tz: Float,
    val rx: Float, val rz: Float,
    val v: Float
)

data class RoadQuery(
    val dist: Float, val y: Float,
    val tx: Float, val tz: Float,
    val sample: RoadSample
)

class SplineRoad(private val textureId: Int) {
    val roadWidth = 10.5f
    val samples = ArrayList<RoadSample>()

    private val vao: Int
    private val indexCount: Int
    private val shader: ShaderProgram

    init {
        val controlPoints = arrayOf(
            floatArrayOf(0f, -92f),
            floatArrayOf(78f, -104f),
            floatArrayOf(128f, -45f),
            floatArrayOf(115f, 38f),
            floatArrayOf(58f, 92f),
            floatArrayOf(-18f, 108f),
            floatArrayOf(-96f, 82f),
            floatArrayOf(-132f, 14f),
            floatArrayOf(-116f, -66f),
            floatArrayOf(-56f, -104f)
        )

        val stepsPerSeg = 28
        val n = controlPoints.size
        val raw = ArrayList<FloatArray>()
        for (i in 0 until n) {
            val p0 = controlPoints[(i - 1 + n) % n]
            val p1 = controlPoints[i]
            val p2 = controlPoints[(i + 1) % n]
            val p3 = controlPoints[(i + 2) % n]
            for (s in 0 until stepsPerSeg) {
                val t = s.toFloat() / stepsPerSeg
                val x = catmullRom(p0[0], p1[0], p2[0], p3[0], t)
                val z = catmullRom(p0[1], p1[1], p2[1], p3[1], t)
                val terrainY = PerlinNoise.terrainHeight(x, z).coerceAtLeast(PerlinNoise.WATER_LEVEL + 0.65f)
                raw.add(floatArrayOf(x, terrainY + 0.22f, z))
            }
        }

        val smoothY = FloatArray(raw.size) { raw[it][1] }
        repeat(7) {
            val copy = smoothY.copyOf()
            for (i in raw.indices) {
                smoothY[i] = (copy[(i - 1 + raw.size) % raw.size] + copy[i] * 2f + copy[(i + 1) % raw.size]) * 0.25f
            }
        }

        var totalDist = 0f
        for (i in raw.indices) {
            val prev = raw[(i - 1 + raw.size) % raw.size]
            val curr = raw[i]
            val next = raw[(i + 1) % raw.size]
            if (i > 0) totalDist += hypot(curr[0] - prev[0], curr[2] - prev[2])
            var tx = next[0] - prev[0]
            var tz = next[2] - prev[2]
            val len = sqrt(tx * tx + tz * tz).coerceAtLeast(1e-5f)
            tx /= len; tz /= len
            samples.add(RoadSample(curr[0], smoothY[i], curr[2], tx, tz, -tz, tx, totalDist * 0.085f))
        }

        val halfW = roadWidth * 0.5f
        val skirtW = halfW + 2.6f
        val verts = FloatArray((samples.size + 1) * 4 * 8)
        val indices = IntArray(samples.size * 3 * 6)
        var vi = 0; var ii = 0

        for (i in 0..samples.size) {
            val s = samples[i % samples.size]
            val vCoord = if (i == samples.size) s.v + 12f else s.v
            val offsets = floatArrayOf(-skirtW, -halfW, halfW, skirtW)
            val yDrops = floatArrayOf(-1.35f, 0f, 0f, -1.35f)
            val us = floatArrayOf(0f, 0f, 1f, 1f)
            for (k in 0 until 4) {
                verts[vi++] = s.x + s.rx * offsets[k]
                verts[vi++] = s.y + yDrops[k]
                verts[vi++] = s.z + s.rz * offsets[k]
                verts[vi++] = 0f; verts[vi++] = 1f; verts[vi++] = 0f
                verts[vi++] = us[k]; verts[vi++] = vCoord
            }
        }
        for (i in 0 until samples.size) {
            val base = i * 4
            for (k in 0 until 3) {
                val a = base + k; val b = base + k + 1
                val c = base + 4 + k; val d = base + 4 + k + 1
                indices[ii++] = a; indices[ii++] = c; indices[ii++] = b
                indices[ii++] = b; indices[ii++] = c; indices[ii++] = d
            }
        }
        indexCount = indices.size

        val vaoArr = IntArray(1)
        val bufArr = IntArray(2)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(2, bufArr, 0)
        vao = vaoArr[0]
        GLES30.glBindVertexArray(vao)

        val vb: FloatBuffer = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(verts)
        vb.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bufArr[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vb, GLES30.GL_STATIC_DRAW)

        val ib: IntBuffer = ByteBuffer.allocateDirect(indices.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().put(indices)
        ib.position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, bufArr[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, ib, GLES30.GL_STATIC_DRAW)

        val stride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glBindVertexArray(0)

        shader = ShaderProgram(ROAD_VS, ROAD_FS, "RoadPBR")
    }

    fun queryNearest(x: Float, z: Float): RoadQuery {
        var bestIdx = 0
        var bestD2 = Float.MAX_VALUE
        for (i in samples.indices) {
            val s = samples[i]
            val dx = x - s.x; val dz = z - s.z
            val d2 = dx * dx + dz * dz
            if (d2 < bestD2) { bestD2 = d2; bestIdx = i }
        }
        val s = samples[bestIdx]
        return RoadQuery(sqrt(bestD2), s.y, s.tx, s.tz, s)
    }

    fun draw(vp: FloatArray, camPos: FloatArray, sunDir: FloatArray) {
        shader.use()
        shader.setMat4("uVP", vp)
        shader.setVec3("uCamPos", camPos[0], camPos[1], camPos[2])
        shader.setVec3("uSunDir", sunDir[0], sunDir[1], sunDir[2])
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        shader.setInt("uRoadTex", 0)
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    private fun catmullRom(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val t2 = t * t; val t3 = t2 * t
        return 0.5f * ((2f * p1) + (-p0 + p2) * t + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 + (-p0 + 3f * p1 - 3f * p2 + p3) * t3)
    }

    companion object {
        private const val ROAD_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUV;
uniform mat4 uVP;
out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUV;
void main() {
    vWorldPos = aPos;
    vNormal = aNormal;
    vUV = aUV;
    gl_Position = uVP * vec4(aPos, 1.0);
}
"""

        private const val ROAD_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUV;
uniform sampler2D uRoadTex;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
out vec4 fragColor;

vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    vec3 albedo = pow(texture(uRoadTex, vUV).rgb, vec3(2.2));
    vec3 N = normalize(vNormal);
    vec3 L = normalize(uSunDir);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 H = normalize(L + V);

    float diff = max(dot(N, L), 0.0);
    // Warm golden grazing-angle asphalt sheen
    float fres = pow(1.0 - max(dot(N, V), 0.0), 4.0);
    float spec = pow(max(dot(N, H), 0.0), 44.0) * (0.28 + fres * 0.45);
    vec3 ambient = vec3(0.18, 0.22, 0.29);

    vec3 lit = albedo * (ambient + diff * vec3(1.85, 1.52, 1.15))
             + vec3(1.0, 0.88, 0.68) * spec;

    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(95.0, 340.0, dist);
    float sunAmt = max(dot(-V, L), 0.0);
    vec3 fogColor = mix(vec3(0.38, 0.46, 0.56), vec3(0.86, 0.62, 0.36), pow(sunAmt, 3.0) * 0.7);
    vec3 col = pow(aces(mix(lit, fogColor, fog)), vec3(1.0 / 2.2));
    fragColor = vec4(col, 1.0);
}
"""
    }
}
