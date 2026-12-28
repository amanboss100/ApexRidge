package com.apexridge.game.world

import android.opengl.GLES30
import com.apexridge.game.engine.ShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class InstancedWorldProps(private val road: SplineRoad) {
    private val shader = ShaderProgram(INST_VS, INST_FS, "InstancedPropsPBR")

    private val treeGroup: PropGroup
    private val trunkGroup: PropGroup
    private val rockGroup: PropGroup
    private val postGroup: PropGroup
    private val reflectorGroup: PropGroup

    init {
        val rng = Random(2027)

        // 1. Realistic Alpine Conifers (separate dark bark trunk + olive/pine foliage)
        val foliageInst = ArrayList<FloatArray>()
        val trunkInst = ArrayList<FloatArray>()
        var attempts = 0
        while (foliageInst.size < 340 && attempts < 2800) {
            attempts++
            val x = rng.nextFloat() * (PerlinNoise.WORLD_HALF * 1.75f) - PerlinNoise.WORLD_HALF * 0.875f
            val z = rng.nextFloat() * (PerlinNoise.WORLD_HALF * 1.75f) - PerlinNoise.WORLD_HALF * 0.875f
            val y = PerlinNoise.terrainHeight(x, z)
            if (y < PerlinNoise.WATER_LEVEL + 1.4f || y > 21f) continue
            val rq = road.queryNearest(x, z)
            if (rq.dist < road.roadWidth * 0.9f + 2.8f) continue
            val scale = 0.85f + rng.nextFloat() * 1.25f
            val vTone = rng.nextFloat()
            // Natural desaturated dark pine greens
            foliageInst.add(floatArrayOf(x, y - 0.1f, z, scale, 0.08f + vTone * 0.06f, 0.16f + vTone * 0.10f, 0.08f + vTone * 0.04f))
            trunkInst.add(floatArrayOf(x, y - 0.15f, z, scale, 0.16f, 0.11f, 0.07f))
        }
        treeGroup = buildGroup(buildConiferMesh(), foliageInst)
        trunkGroup = buildGroup(buildTrunkMesh(), trunkInst)

        // 2. Organic Displaced Boulders (NO stacked cubes!)
        val rockInstances = ArrayList<FloatArray>()
        attempts = 0
        while (rockInstances.size < 220 && attempts < 2000) {
            attempts++
            val x = rng.nextFloat() * (PerlinNoise.WORLD_HALF * 1.72f) - PerlinNoise.WORLD_HALF * 0.86f
            val z = rng.nextFloat() * (PerlinNoise.WORLD_HALF * 1.72f) - PerlinNoise.WORLD_HALF * 0.86f
            val y = PerlinNoise.terrainHeight(x, z)
            if (y < PerlinNoise.WATER_LEVEL - 0.4f) continue
            val rq = road.queryNearest(x, z)
            if (rq.dist < road.roadWidth * 0.72f + 1.8f) continue
            val scale = 0.55f + rng.nextFloat() * 1.45f
            val tone = 0.24f + rng.nextFloat() * 0.16f
            rockInstances.add(floatArrayOf(x, y - 0.25f, z, scale, tone, tone - 0.01f, tone + 0.02f))
        }
        rockGroup = buildGroup(buildOrganicBoulderMesh(), rockInstances)

        // 3. Realistic Galvanized Steel Highway Delineator Posts + White/Amber Reflectors
        val postInstances = ArrayList<FloatArray>()
        val reflInstances = ArrayList<FloatArray>()
        val half = road.roadWidth * 0.5f + 0.75f
        for (i in road.samples.indices step 6) {
            val s = road.samples[i]
            postInstances.add(floatArrayOf(s.x - s.rx * half, s.y - 0.12f, s.z - s.rz * half, 1f, 0.46f, 0.48f, 0.50f))
            postInstances.add(floatArrayOf(s.x + s.rx * half, s.y - 0.12f, s.z + s.rz * half, 1f, 0.46f, 0.48f, 0.50f))
            reflInstances.add(floatArrayOf(s.x - s.rx * half, s.y + 0.72f, s.z - s.rz * half, 1f, 0.92f, 0.92f, 0.90f))
            reflInstances.add(floatArrayOf(s.x + s.rx * half, s.y + 0.72f, s.z + s.rz * half, 1f, 0.95f, 0.62f, 0.14f))
        }
        postGroup = buildGroup(buildSteelPostMesh(), postInstances)
        reflectorGroup = buildGroup(buildReflectorMesh(), reflInstances)
    }

    fun drawAll(vp: FloatArray, camPos: FloatArray, sunDir: FloatArray) {
        shader.use()
        shader.setMat4("uVP", vp)
        shader.setVec3("uCamPos", camPos[0], camPos[1], camPos[2])
        shader.setVec3("uSunDir", sunDir[0], sunDir[1], sunDir[2])
        trunkGroup.draw()
        treeGroup.draw()
        rockGroup.draw()
        postGroup.draw()
        reflectorGroup.draw()
    }

    private data class MeshData(val verts: FloatArray, val indices: IntArray)
    private class PropGroup(val vao: Int, val indexCount: Int, val instanceCount: Int) {
        fun draw() {
            if (instanceCount <= 0) return
            GLES30.glBindVertexArray(vao)
            GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0, instanceCount)
            GLES30.glBindVertexArray(0)
        }
    }

    private fun buildGroup(mesh: MeshData, instances: List<FloatArray>): PropGroup {
        val instData = FloatArray(instances.size * 7)
        var k = 0
        for (inst in instances) for (v in inst) instData[k++] = v

        val vaoArr = IntArray(1)
        val bufs = IntArray(3)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(3, bufs, 0)
        val vao = vaoArr[0]
        GLES30.glBindVertexArray(vao)

        val vb = ByteBuffer.allocateDirect(mesh.verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(mesh.verts)
        vb.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bufs[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.verts.size * 4, vb, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)

        val ib = ByteBuffer.allocateDirect(mesh.indices.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().put(mesh.indices)
        ib.position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, bufs[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.indices.size * 4, ib, GLES30.GL_STATIC_DRAW)

        val instBuf = ByteBuffer.allocateDirect(instData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(instData)
        instBuf.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bufs[2])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, instData.size * 4, instBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, 28, 0)
        GLES30.glVertexAttribDivisor(2, 1)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, 28, 16)
        GLES30.glVertexAttribDivisor(3, 1)

        GLES30.glBindVertexArray(0)
        return PropGroup(vao, mesh.indices.size, instances.size)
    }

    private fun buildConiferMesh(): MeshData {
        val v = ArrayList<Float>(); val idx = ArrayList<Int>()
        // 4 overlapping irregular tiers for natural alpine pine silhouette
        addCone(v, idx, 0f, 1.5f, 0f, 2.2f, 2.8f, 10)
        addCone(v, idx, 0f, 3.0f, 0f, 1.85f, 2.7f, 10)
        addCone(v, idx, 0f, 4.4f, 0f, 1.35f, 2.5f, 9)
        addCone(v, idx, 0f, 5.7f, 0f, 0.85f, 2.2f, 8)
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildTrunkMesh(): MeshData {
        val v = ArrayList<Float>(); val idx = ArrayList<Int>()
        addBox(v, idx, 0f, 0.9f, 0f, 0.36f, 2.0f, 0.36f)
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildOrganicBoulderMesh(): MeshData {
        val v = ArrayList<Float>(); val idx = ArrayList<Int>()
        val stacks = 7; val slices = 10
        for (i in 0..stacks) {
            val lat = (i.toFloat() / stacks) * Math.PI.toFloat()
            val cy = cos(lat); val sr = sin(lat)
            for (j in 0..slices) {
                val lon = (j.toFloat() / slices) * Math.PI.toFloat() * 2f
                val bx = sr * cos(lon); val bz = sr * sin(lon)
                // Deterministic rocky facet displacement
                val n = 0.78f + 0.28f * kotlin.math.abs(sin(bx * 3.7f + bz * 2.9f + cy * 4.1f))
                val rx = bx * 1.25f * n
                val ry = (cy * 0.78f * n + 0.42f)
                val rz = bz * 1.08f * n
                v.add(rx); v.add(ry); v.add(rz)
                v.add(bx); v.add(cy); v.add(bz)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = i * stride + j; val b = a + stride
                idx.add(a); idx.add(a + 1); idx.add(b)
                idx.add(b); idx.add(a + 1); idx.add(b + 1)
            }
        }
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildSteelPostMesh(): MeshData {
        val v = ArrayList<Float>(); val idx = ArrayList<Int>()
        addBox(v, idx, 0f, 0.5f, 0f, 0.12f, 1.0f, 0.08f)
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildReflectorMesh(): MeshData {
        val v = ArrayList<Float>(); val idx = ArrayList<Int>()
        addBox(v, idx, 0f, 0f, 0f, 0.16f, 0.18f, 0.12f)
        return MeshData(v.toFloatArray(), idx.toIntArray())
    }

    private fun addCone(v: ArrayList<Float>, idx: ArrayList<Int>, cx: Float, cy: Float, cz: Float, r: Float, h: Float, segs: Int) {
        val base = v.size / 6
        v.add(cx); v.add(cy + h); v.add(cz); v.add(0f); v.add(1f); v.add(0f)
        for (i in 0 until segs) {
            val a = (i.toFloat() / segs) * Math.PI.toFloat() * 2f
            val jitter = 0.86f + 0.24f * sin(i * 2.7f)
            val nx = cos(a); val nz = sin(a)
            v.add(cx + nx * r * jitter); v.add(cy); v.add(cz + nz * r * jitter)
            v.add(nx * 0.82f); v.add(0.48f); v.add(nz * 0.82f)
        }
        for (i in 0 until segs) {
            val next = (i + 1) % segs
            idx.add(base); idx.add(base + 1 + next); idx.add(base + 1 + i)
        }
    }

    private fun addBox(v: ArrayList<Float>, idx: ArrayList<Int>, cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val faces = arrayOf(
            floatArrayOf(0f, 0f, 1f, -hx, -hy, hz, hx, -hy, hz, hx, hy, hz, -hx, hy, hz),
            floatArrayOf(0f, 0f, -1f, hx, -hy, -hz, -hx, -hy, -hz, -hx, hy, -hz, hx, hy, -hz),
            floatArrayOf(1f, 0f, 0f, hx, -hy, hz, hx, -hy, -hz, hx, hy, -hz, hx, hy, hz),
            floatArrayOf(-1f, 0f, 0f, -hx, -hy, -hz, -hx, -hy, hz, -hx, hy, hz, -hx, hy, -hz),
            floatArrayOf(0f, 1f, 0f, -hx, hy, hz, hx, hy, hz, hx, hy, -hz, -hx, hy, -hz),
            floatArrayOf(0f, -1f, 0f, -hx, -hy, -hz, hx, -hy, -hz, hx, -hy, hz, -hx, -hy, hz)
        )
        for (f in faces) {
            val b = v.size / 6
            for (i in 0 until 4) {
                v.add(cx + f[3 + i * 3]); v.add(cy + f[4 + i * 3]); v.add(cz + f[5 + i * 3])
                v.add(f[0]); v.add(f[1]); v.add(f[2])
            }
            idx.add(b); idx.add(b + 1); idx.add(b + 2)
            idx.add(b); idx.add(b + 2); idx.add(b + 3)
        }
    }

    companion object {
        private const val INST_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec4 aInstPosScale;
layout(location = 3) in vec3 aInstColor;
uniform mat4 uVP;
out vec3 vWorldPos;
out vec3 vNormal;
out vec3 vColor;
void main() {
    vec3 world = aPos * aInstPosScale.w + aInstPosScale.xyz;
    vWorldPos = world;
    vNormal = aNormal;
    vColor = aInstColor;
    gl_Position = uVP * vec4(world, 1.0);
}
"""

        private const val INST_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec3 vColor;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
out vec4 fragColor;

vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(uSunDir);
    vec3 V = normalize(uCamPos - vWorldPos);
    float diff = max(dot(N, L), 0.0);
    float hemi = N.y * 0.5 + 0.5;
    vec3 ambient = mix(vec3(0.08, 0.09, 0.11), vec3(0.24, 0.32, 0.42), hemi);
    vec3 lit = vColor * (ambient + diff * vec3(1.85, 1.52, 1.15));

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
