package com.apexridge.game.world

import android.opengl.GLES30
import com.apexridge.game.engine.ShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class InstancedWorldProps(private val road: SplineRoad) {
    private val shader = ShaderProgram(INST_VS, INST_FS, "InstancedProps")

    private val treeGroup: PropGroup
    private val rockGroup: PropGroup
    private val poleGroup: PropGroup

    init {
        val rng = Random(2027)

        // 1. Pine trees (instanced)
        val treeInstances = ArrayList<FloatArray>()
        var attempts = 0
        while (treeInstances.size < 320 && attempts < 2400) {
            attempts++
            val x = rng.nextFloat() * (PerlinNoise.WORLD_HALF * 1.75f) - PerlinNoise.WORLD_HALF * 0.875f
            val z = rng.nextFloat() * (PerlinNoise.WORLD_HALF * 1.75f) - PerlinNoise.WORLD_HALF * 0.875f
            val y = PerlinNoise.terrainHeight(x, z)
            if (y < PerlinNoise.WATER_LEVEL + 1.2f || y > 22f) continue
            val rq = road.queryNearest(x, z)
            if (rq.dist < road.roadWidth * 0.85f + 2.5f) continue
            val scale = 0.85f + rng.nextFloat() * 1.15f
            val g = 0.36f + rng.nextFloat() * 0.24f
            treeInstances.add(floatArrayOf(x, y - 0.15f, z, scale, 0.08f, g, 0.18f))
        }
        treeGroup = buildGroup(buildPineMesh(), treeInstances)

        // 2. Boulders / Rocks (instanced)
        val rockInstances = ArrayList<FloatArray>()
        attempts = 0
        while (rockInstances.size < 200 && attempts < 1800) {
            attempts++
            val x = rng.nextFloat() * (PerlinNoise.WORLD_HALF * 1.7f) - PerlinNoise.WORLD_HALF * 0.85f
            val z = rng.nextFloat() * (PerlinNoise.WORLD_HALF * 1.7f) - PerlinNoise.WORLD_HALF * 0.85f
            val y = PerlinNoise.terrainHeight(x, z)
            if (y < PerlinNoise.WATER_LEVEL - 0.5f) continue
            val rq = road.queryNearest(x, z)
            if (rq.dist < road.roadWidth * 0.72f + 1.5f) continue
            val scale = 0.6f + rng.nextFloat() * 1.4f
            val tone = 0.38f + rng.nextFloat() * 0.18f
            rockInstances.add(floatArrayOf(x, y - 0.1f, z, scale, tone, tone + 0.02f, tone + 0.06f))
        }
        rockGroup = buildGroup(buildRockMesh(), rockInstances)

        // 3. Roadside Neon Guide Poles aligned to Catmull-Rom spline (instanced)
        val poleInstances = ArrayList<FloatArray>()
        val half = road.roadWidth * 0.5f + 0.85f
        for (i in road.samples.indices step 5) {
            val s = road.samples[i]
            // Alternate left/right cyan & neon green markers
            poleInstances.add(floatArrayOf(s.x - s.rx * half, s.y - 0.1f, s.z - s.rz * half, 1.0f, 0.0f, 0.90f, 1.0f))
            poleInstances.add(floatArrayOf(s.x + s.rx * half, s.y - 0.1f, s.z + s.rz * half, 1.0f, 0.0f, 1.0f, 0.55f))
        }
        poleGroup = buildGroup(buildPoleMesh(), poleInstances)
    }

    fun drawAll(vp: FloatArray, camPos: FloatArray, sunDir: FloatArray) {
        shader.use()
        shader.setMat4("uVP", vp)
        shader.setVec3("uCamPos", camPos[0], camPos[1], camPos[2])
        shader.setVec3("uSunDir", sunDir[0], sunDir[1], sunDir[2])

        treeGroup.draw()
        rockGroup.draw()
        poleGroup.draw()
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
        for (inst in instances) {
            for (v in inst) instData[k++] = v
        }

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
        // Per-instance: vec4(x, y, z, scale) & vec3(r, g, b)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, 28, 0)
        GLES30.glVertexAttribDivisor(2, 1)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, 28, 16)
        GLES30.glVertexAttribDivisor(3, 1)

        GLES30.glBindVertexArray(0)
        return PropGroup(vao, mesh.indices.size, instances.size)
    }

    private fun buildPineMesh(): MeshData {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        // 3 stacked cones forming a lush pine tree
        addCone(verts, inds, 0f, 1.4f, 0f, 2.0f, 3.6f, 8)
        addCone(verts, inds, 0f, 3.3f, 0f, 1.55f, 3.2f, 8)
        addCone(verts, inds, 0f, 5.0f, 0f, 1.0f, 2.8f, 8)
        // Trunk
        addBox(verts, inds, 0f, 0.8f, 0f, 0.35f, 1.6f, 0.35f)
        return MeshData(verts.toFloatArray(), inds.toIntArray())
    }

    private fun buildRockMesh(): MeshData {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        addBox(verts, inds, 0f, 0.65f, 0f, 1.5f, 1.3f, 1.3f)
        addBox(verts, inds, 0.4f, 0.45f, 0.35f, 0.9f, 0.9f, 1.0f)
        return MeshData(verts.toFloatArray(), inds.toIntArray())
    }

    private fun buildPoleMesh(): MeshData {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Int>()
        addBox(verts, inds, 0f, 1.3f, 0f, 0.14f, 2.6f, 0.14f)
        addBox(verts, inds, 0f, 2.65f, 0f, 0.36f, 0.42f, 0.36f)
        return MeshData(verts.toFloatArray(), inds.toIntArray())
    }

    private fun addCone(v: ArrayList<Float>, idx: ArrayList<Int>, cx: Float, cy: Float, cz: Float, r: Float, h: Float, segs: Int) {
        val base = v.size / 6
        // Tip
        v.add(cx); v.add(cy + h); v.add(cz); v.add(0f); v.add(1f); v.add(0f)
        for (i in 0 until segs) {
            val a = (i.toFloat() / segs) * Math.PI.toFloat() * 2f
            val nx = cos(a)
            val nz = sin(a)
            v.add(cx + nx * r); v.add(cy); v.add(cz + nz * r)
            v.add(nx * 0.85f); v.add(0.45f); v.add(nz * 0.85f)
        }
        for (i in 0 until segs) {
            val next = (i + 1) % segs
            idx.add(base)
            idx.add(base + 1 + next)
            idx.add(base + 1 + i)
        }
    }

    private fun addBox(v: ArrayList<Float>, idx: ArrayList<Int>, cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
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
void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(uSunDir);
    float diff = max(dot(N, L), 0.0);
    // Boost neon poles slightly for crisp highway landmarking
    float isNeon = step(0.85, max(vColor.g, vColor.b)) * (1.0 - step(0.2, vColor.r));
    vec3 col = vColor * (0.40 + diff * 0.72 + isNeon * 0.95);
    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(130.0, 390.0, dist);
    vec3 fogColor = vec3(0.06, 0.12, 0.20);
    fragColor = vec4(mix(col, fogColor, fog), 1.0);
}
"""
    }
}
