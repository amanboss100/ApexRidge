package com.apexridge.game.world

import android.opengl.GLES30
import com.apexridge.game.engine.ShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WaterMesh {
    private val vao: Int
    private val indexCount: Int
    private val shader: ShaderProgram

    init {
        val grid = 96
        val half = PerlinNoise.WORLD_HALF
        val step = (half * 2f) / grid
        val verts = FloatArray((grid + 1) * (grid + 1) * 3)
        val indices = IntArray(grid * grid * 6)

        var vi = 0
        for (gz in 0..grid) {
            val z = -half + gz * step
            for (gx in 0..grid) {
                val x = -half + gx * step
                verts[vi++] = x
                verts[vi++] = PerlinNoise.WATER_LEVEL
                verts[vi++] = z
            }
        }
        var ii = 0
        val row = grid + 1
        for (gz in 0 until grid) {
            for (gx in 0 until grid) {
                val a = gz * row + gx
                val b = a + 1
                val c = a + row
                val d = c + 1
                indices[ii++] = a
                indices[ii++] = c
                indices[ii++] = b
                indices[ii++] = b
                indices[ii++] = c
                indices[ii++] = d
            }
        }
        indexCount = indices.size

        val vaoArr = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vao = vaoArr[0]
        GLES30.glBindVertexArray(vao)

        val vb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(verts)
        vb.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bufs[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, vb, GLES30.GL_STATIC_DRAW)

        val ib = ByteBuffer.allocateDirect(indices.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().put(indices)
        ib.position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, bufs[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, ib, GLES30.GL_STATIC_DRAW)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
        GLES30.glBindVertexArray(0)

        shader = ShaderProgram(WATER_VS, WATER_FS, "Water")
    }

    fun draw(vp: FloatArray, camPos: FloatArray, sunDir: FloatArray, time: Float) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        shader.use()
        shader.setMat4("uVP", vp)
        shader.setVec3("uCamPos", camPos[0], camPos[1], camPos[2])
        shader.setVec3("uSunDir", sunDir[0], sunDir[1], sunDir[2])
        shader.setFloat("uTime", time)

        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    companion object {
        private const val WATER_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uVP;
uniform float uTime;
out vec3 vWorldPos;
out float vWaveH;
void main() {
    vec3 p = aPos;
    float w1 = sin(p.x * 0.14 + uTime * 1.9) * 0.28;
    float w2 = cos(p.z * 0.19 - uTime * 1.5) * 0.22;
    float w3 = sin((p.x + p.z) * 0.29 + uTime * 2.4) * 0.10;
    p.y += (w1 + w2 + w3);
    vWaveH = w1 + w2 + w3;
    vWorldPos = p;
    gl_Position = uVP * vec4(p, 1.0);
}
"""

        private const val WATER_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in float vWaveH;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform float uTime;
out vec4 fragColor;

void main() {
    // Analytic animated wave normal
    float nx = cos(vWorldPos.x * 0.14 + uTime * 1.9) * 0.16 + sin(vWorldPos.x * 0.55 - uTime * 2.8) * 0.08;
    float nz = -sin(vWorldPos.z * 0.19 - uTime * 1.5) * 0.14 + cos(vWorldPos.z * 0.48 + uTime * 2.3) * 0.08;
    vec3 N = normalize(vec3(-nx, 1.0, -nz));
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);
    vec3 H = normalize(L + V);

    // Fresnel sky reflection blending deep ocean teal to neon horizon cyan
    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.2);
    vec3 deepCol = vec3(0.02, 0.17, 0.26);
    vec3 skyRefl = vec3(0.10, 0.58, 0.78);
    vec3 col = mix(deepCol, skyRefl, clamp(fresnel * 1.2, 0.0, 0.92));

    // Specular solar glint
    float spec = pow(max(dot(N, H), 0.0), 96.0);
    col += vec3(0.85, 0.97, 1.0) * spec * 1.25;

    // Subtle crest foam
    float foam = smoothstep(0.32, 0.55, vWaveH);
    col = mix(col, vec3(0.75, 0.94, 1.0), foam * 0.45);

    // Distance fog
    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(140.0, 390.0, dist);
    vec3 fogColor = vec3(0.06, 0.12, 0.20);
    fragColor = vec4(mix(col, fogColor, fog), 0.80);
}
"""
    }
}
