package com.apexridge.game.world

import android.opengl.GLES30
import com.apexridge.game.engine.ShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TerrainMesh(
    private val texGrass: Int,
    private val texDirt: Int,
    private val texRock: Int,
    private val texSand: Int
) {
    private val vao: Int
    private val indexCount: Int
    private val shader: ShaderProgram

    init {
        val grid = 156
        val size = PerlinNoise.WORLD_HALF * 2f
        val step = size / grid
        val verts = FloatArray((grid + 1) * (grid + 1) * 8)
        val indices = IntArray(grid * grid * 6)

        var vi = 0
        for (gz in 0..grid) {
            val z = -PerlinNoise.WORLD_HALF + gz * step
            for (gx in 0..grid) {
                val x = -PerlinNoise.WORLD_HALF + gx * step
                val y = PerlinNoise.terrainHeight(x, z)
                val n = PerlinNoise.terrainNormal(x, z)
                verts[vi++] = x
                verts[vi++] = y
                verts[vi++] = z
                verts[vi++] = n[0]
                verts[vi++] = n[1]
                verts[vi++] = n[2]
                verts[vi++] = gx.toFloat() * 0.24f
                verts[vi++] = gz.toFloat() * 0.24f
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

        val stride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 24)
        GLES30.glBindVertexArray(0)

        shader = ShaderProgram(TERRAIN_VS, TERRAIN_FS, "TerrainSplatPBR")
    }

    fun draw(vp: FloatArray, camPos: FloatArray, sunDir: FloatArray) {
        shader.use()
        shader.setMat4("uVP", vp)
        shader.setVec3("uCamPos", camPos[0], camPos[1], camPos[2])
        shader.setVec3("uSunDir", sunDir[0], sunDir[1], sunDir[2])

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texGrass)
        shader.setInt("uGrass", 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texDirt)
        shader.setInt("uDirt", 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texRock)
        shader.setInt("uRock", 2)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texSand)
        shader.setInt("uSand", 3)

        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    companion object {
        private const val TERRAIN_VS = """#version 300 es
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

        private const val TERRAIN_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUV;

uniform sampler2D uGrass;
uniform sampler2D uDirt;
uniform sampler2D uRock;
uniform sampler2D uSand;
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
    float h = vWorldPos.y;
    float slope = 1.0 - clamp(N.y, 0.0, 1.0);

    // Linearize textures + dual-scale anti-tiling blend
    vec3 grassCol = pow(mix(texture(uGrass, vUV).rgb, texture(uGrass, vUV * 0.23).rgb, 0.45), vec3(2.2));
    vec3 dirtCol  = pow(mix(texture(uDirt,  vUV).rgb, texture(uDirt,  vUV * 0.29).rgb, 0.45), vec3(2.2));
    vec3 rockCol  = pow(mix(texture(uRock,  vUV).rgb, texture(uRock,  vUV * 0.19).rgb, 0.45), vec3(2.2));
    vec3 sandCol  = pow(mix(texture(uSand,  vUV).rgb, texture(uSand,  vUV * 0.27).rgb, 0.40), vec3(2.2));

    // Procedural bump/micro-normal perturbation from height detail
    float gx = dFdx(dot(rockCol, vec3(0.33))) * 1.4;
    float gy = dFdy(dot(rockCol, vec3(0.33))) * 1.4;
    N = normalize(N - vec3(gx, 0.0, gy) * (0.45 + slope * 0.9));

    // 4-Layer Splat Mapping weights
    float wSand  = 1.0 - smoothstep(-0.2, 2.8, h);
    float wRock  = clamp(smoothstep(0.22, 0.54, slope) + smoothstep(13.5, 24.0, h) * 0.85, 0.0, 1.0);
    float wDirt  = smoothstep(0.10, 0.28, slope) * (1.0 - wRock) * 0.78;
    float wGrass = max(1.0 - wSand - wRock - wDirt, 0.0);

    float wSum = max(wSand + wDirt + wGrass + wRock, 0.001);
    vec3 albedo = (sandCol * wSand + dirtCol * wDirt + grassCol * wGrass + rockCol * wRock) / wSum;

    // Snow caps on highest alpine ridges
    float snow = smoothstep(20.5, 29.0, h) * (1.0 - smoothstep(0.32, 0.62, slope));
    albedo = mix(albedo, vec3(0.76, 0.82, 0.88), snow * 0.72);

    // Wet shoreline darkening near water level
    float wet = 1.0 - smoothstep(0.1, 1.25, h);
    albedo *= (1.0 - wet * 0.32);

    // Golden-hour sunlight + cool sky hemisphere ambient
    float diff = max(dot(N, L), 0.0);
    float hemi = N.y * 0.5 + 0.5;
    vec3 ambient = mix(vec3(0.08, 0.09, 0.11), vec3(0.26, 0.34, 0.46), hemi);
    vec3 lit = albedo * (ambient + diff * vec3(1.85, 1.52, 1.15));

    // Subtle sheen on wet sand
    vec3 H = normalize(L + V);
    float wetSpec = pow(max(dot(N, H), 0.0), 48.0) * wet * 0.35;
    lit += vec3(1.0, 0.90, 0.75) * wetSpec;

    // Aerial perspective scattering matching golden sky dome
    float dist = length(uCamPos - vWorldPos);
    float fog = smoothstep(95.0, 340.0, dist);
    float sunAmt = max(dot(-V, L), 0.0);
    vec3 fogColor = mix(vec3(0.38, 0.46, 0.56), vec3(0.86, 0.62, 0.36), pow(sunAmt, 3.0) * 0.7);
    vec3 col = mix(lit, fogColor, fog);

    col = pow(aces(col), vec3(1.0 / 2.2));
    fragColor = vec4(col, 1.0);
}
"""
    }
}
