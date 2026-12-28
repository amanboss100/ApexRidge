package com.apexridge.game.world

import android.opengl.GLES30
import com.apexridge.game.engine.ShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WaterMesh {
    private val vao: Int
    private val indexCount: Int
    private val shader = ShaderProgram(WATER_VS, WATER_FS, "WaterPBR")

    init {
        val grid = 104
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
                val a = gz * row + gx; val b = a + 1
                val c = a + row; val d = c + 1
                indices[ii++] = a; indices[ii++] = c; indices[ii++] = b
                indices[ii++] = b; indices[ii++] = c; indices[ii++] = d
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
    float w1 = sin(p.x * 0.14 + uTime * 1.6) * 0.18;
    float w2 = cos(p.z * 0.21 - uTime * 1.3) * 0.14;
    float w3 = sin((p.x - p.z) * 0.34 + uTime * 2.1) * 0.06;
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

vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    // Layered analytic ripples for crisp sky & sun reflections
    float nx = cos(vWorldPos.x * 0.14 + uTime * 1.6) * 0.10
             + sin(vWorldPos.x * 0.75 + vWorldPos.z * 0.42 - uTime * 2.6) * 0.055;
    float nz = -sin(vWorldPos.z * 0.21 - uTime * 1.3) * 0.09
             + cos(vWorldPos.z * 0.68 - vWorldPos.x * 0.38 + uTime * 2.1) * 0.055;
    vec3 N = normalize(vec3(-nx, 1.0, -nz));
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);
    vec3 R = reflect(-V, N);

    // Reflected golden-hour sky gradient
    float rh = clamp(R.y, 0.0, 1.0);
    vec3 reflSky = mix(vec3(0.62, 0.66, 0.70), vec3(0.08, 0.24, 0.52), pow(rh, 0.6));
    float reflSun = max(dot(R, L), 0.0);
    reflSky += vec3(1.0, 0.80, 0.50) * pow(reflSun, 8.0) * 0.85;

    // Schlick Fresnel + deep alpine water absorption
    float fresnel = 0.04 + 0.96 * pow(1.0 - max(dot(N, V), 0.0), 4.5);
    vec3 deepWater = vec3(0.015, 0.085, 0.13);
    vec3 lit = mix(deepWater, reflSky, clamp(fresnel * 1.15, 0.0, 0.94));

    // Crisp sun glitter path across water
    vec3 H = normalize(L + V);
    lit += vec3(1.2, 0.98, 0.72) * pow(max(dot(N, H), 0.0), 220.0) * 2.4;

    // Subtle crest foam
    float foam = smoothstep(0.24, 0.38, vWaveH);
    lit = mix(lit, vec3(0.82, 0.86, 0.90), foam * 0.38);

    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(95.0, 340.0, dist);
    float sunAmt = max(dot(-V, L), 0.0);
    vec3 fogColor = mix(vec3(0.38, 0.46, 0.56), vec3(0.86, 0.62, 0.36), pow(sunAmt, 3.0) * 0.7);
    vec3 col = pow(aces(mix(lit, fogColor, fog)), vec3(1.0 / 2.2));
    fragColor = vec4(col, 0.86);
}
"""
    }
}
