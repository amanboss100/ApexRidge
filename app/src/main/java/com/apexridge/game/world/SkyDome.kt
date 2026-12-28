package com.apexridge.game.world

import android.opengl.GLES30
import com.apexridge.game.engine.ShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

class SkyDome {
    private val vao: Int
    private val indexCount: Int
    private val shader = ShaderProgram(SKY_VS, SKY_FS, "SkyDome")

    init {
        val stacks = 20
        val slices = 32
        val radius = 380f
        val v = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (i in 0..stacks) {
            val lat = (i.toFloat() / stacks) * Math.PI.toFloat()
            val y = cos(lat)
            val sr = sin(lat)
            for (j in 0..slices) {
                val lon = (j.toFloat() / slices) * Math.PI.toFloat() * 2f
                v.add(sr * cos(lon) * radius)
                v.add(y * radius)
                v.add(sr * sin(lon) * radius)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = i * stride + j
                val b = a + stride
                // Inside-facing winding
                idx.add(a); idx.add(a + 1); idx.add(b)
                idx.add(b); idx.add(a + 1); idx.add(b + 1)
            }
        }
        indexCount = idx.size
        val verts = v.toFloatArray()
        val inds = idx.toIntArray()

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
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)

        val ib = ByteBuffer.allocateDirect(inds.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().put(inds)
        ib.position(0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, bufs[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, inds.size * 4, ib, GLES30.GL_STATIC_DRAW)
        GLES30.glBindVertexArray(0)
    }

    fun draw(vp: FloatArray, camPos: FloatArray, sunDir: FloatArray, time: Float) {
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(false)
        shader.use()
        shader.setMat4("uVP", vp)
        shader.setVec3("uCamPos", camPos[0], camPos[1], camPos[2])
        shader.setVec3("uSunDir", sunDir[0], sunDir[1], sunDir[2])
        shader.setFloat("uTime", time)

        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)

        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    companion object {
        private const val SKY_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uVP;
uniform vec3 uCamPos;
out vec3 vDir;
void main() {
    vDir = normalize(aPos);
    vec3 world = aPos + uCamPos;
    gl_Position = uVP * vec4(world, 1.0);
}
"""

        private const val SKY_FS = """#version 300 es
precision highp float;
in vec3 vDir;
uniform vec3 uSunDir;
uniform float uTime;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash(i + vec2(0.0, 0.0)), hash(i + vec2(1.0, 0.0)), u.x),
        mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x),
        u.y
    );
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * vnoise(p);
        p *= 2.04;
        a *= 0.5;
    }
    return v;
}

vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    vec3 d = normalize(vDir);
    vec3 L = normalize(uSunDir);
    float h = clamp(d.y, 0.0, 1.0);

    // Clear late-afternoon alpine sky gradient
    vec3 zenith  = vec3(0.08, 0.24, 0.52);
    vec3 horizon = vec3(0.62, 0.68, 0.72);
    vec3 warmHaze = vec3(0.95, 0.72, 0.48);

    float sunAmt = max(dot(d, L), 0.0);
    vec3 sky = mix(horizon, zenith, pow(h, 0.55));
    sky = mix(sky, warmHaze, pow(sunAmt, 3.5) * (1.0 - h * 0.65) * 0.75);

    // Soft atmospheric sun halo + bright disc
    sky += vec3(1.0, 0.85, 0.60) * pow(sunAmt, 16.0) * 0.45;
    sky += vec3(1.0, 0.96, 0.85) * smoothstep(0.9982, 0.9994, sunAmt) * 3.5;

    // Drifting procedural clouds projected onto sky dome
    if (d.y > 0.03) {
        vec2 uv = d.xz / (d.y + 0.18) * 1.15 + vec2(uTime * 0.012, uTime * 0.004);
        float c = fbm(uv);
        float cloudMask = smoothstep(0.47, 0.76, c) * smoothstep(0.03, 0.24, d.y);
        vec3 cloudBase = vec3(0.62, 0.68, 0.75);
        vec3 cloudSun  = vec3(1.05, 0.92, 0.76);
        vec3 cloudCol  = mix(cloudBase, cloudSun, 0.35 + pow(sunAmt, 2.0) * 0.65);
        sky = mix(sky, cloudCol, cloudMask * 0.72);
    }

    // ACES Filmic tone mapping + gamma
    sky = pow(aces(sky), vec3(1.0 / 2.2));
    fragColor = vec4(sky, 1.0);
}
"""
    }
}
