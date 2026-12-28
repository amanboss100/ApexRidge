package com.apexridge.game.bike

import android.opengl.GLES30
import android.opengl.Matrix
import com.apexridge.game.engine.ShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

class PrimitiveMesh(verts: FloatArray, indices: IntArray) {
    private val vao: Int
    private val indexCount = indices.size

    init {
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
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, 12)
        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }
}

class BikeMesh {
    val shader = ShaderProgram(BIKE_VS, BIKE_FS, "BikePBR")
    private val shadowShader = ShaderProgram(SHADOW_VS, SHADOW_FS, "ContactShadow")
    val cube = buildCube()
    val tire = buildTorus(0.42f, 0.145f, 32, 16)
    val rim = buildTorus(0.27f, 0.036f, 26, 10)
    val brakeDisc = buildCylinder(0.22f, 0.025f, 18)
    val limb = buildCylinder(0.085f, 1.0f, 14)
    val sphere = buildSphere(1.0f, 16, 12)
    private val shadowQuad = buildShadowQuad()

    private val tmp = FloatArray(16)
    private val mvp = FloatArray(16)

    fun drawGroundShadow(vp: FloatArray, x: Float, y: Float, z: Float, headingDeg: Float) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        shadowShader.use()
        Matrix.setIdentityM(tmp, 0)
        Matrix.translateM(tmp, 0, x, y + 0.07f, z)
        Matrix.rotateM(tmp, 0, headingDeg, 0f, 1f, 0f)
        Matrix.scaleM(tmp, 0, 1.35f, 1f, 3.05f)
        Matrix.multiplyMM(mvp, 0, vp, 0, tmp, 0)
        shadowShader.setMat4("uMVP", mvp)
        shadowQuad.draw()
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun drawPart(
        vp: FloatArray,
        parent: FloatArray,
        tx: Float, ty: Float, tz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0f,
        mesh: PrimitiveMesh = cube,
        metallic: Float = 0.55f,
        roughness: Float = 0.28f
    ) {
        System.arraycopy(parent, 0, tmp, 0, 16)
        Matrix.translateM(tmp, 0, tx, ty, tz)
        if (rx != 0f) Matrix.rotateM(tmp, 0, rx, 1f, 0f, 0f)
        if (ry != 0f) Matrix.rotateM(tmp, 0, ry, 0f, 1f, 0f)
        if (rz != 0f) Matrix.rotateM(tmp, 0, rz, 0f, 0f, 1f)
        Matrix.scaleM(tmp, 0, sx, sy, sz)
        Matrix.multiplyMM(mvp, 0, vp, 0, tmp, 0)
        shader.setMat4("uModel", tmp)
        shader.setMat4("uMVP", mvp)
        shader.setVec3("uColor", r, g, b)
        shader.setFloat("uEmissive", emissive)
        shader.setFloat("uMetallic", metallic)
        shader.setFloat("uRoughness", roughness)
        mesh.draw()
    }

    fun drawSegment(
        vp: FloatArray, parent: FloatArray,
        a: FloatArray, b: FloatArray,
        radius: Float, r: Float, g: Float, blue: Float,
        roughness: Float = 0.62f
    ) {
        val dx = b[0] - a[0]; val dy = b[1] - a[1]; val dz = b[2] - a[2]
        val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        val midX = (a[0] + b[0]) * 0.5f; val midY = (a[1] + b[1]) * 0.5f; val midZ = (a[2] + b[2]) * 0.5f
        val yaw = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), dz.toDouble())).toFloat()
        val horiz = kotlin.math.sqrt(dx * dx + dz * dz)
        val pitch = Math.toDegrees(kotlin.math.atan2(horiz.toDouble(), dy.toDouble())).toFloat()

        System.arraycopy(parent, 0, tmp, 0, 16)
        Matrix.translateM(tmp, 0, midX, midY, midZ)
        Matrix.rotateM(tmp, 0, yaw, 0f, 1f, 0f)
        Matrix.rotateM(tmp, 0, pitch, 1f, 0f, 0f)
        Matrix.scaleM(tmp, 0, radius / 0.085f, len, radius / 0.085f)
        Matrix.multiplyMM(mvp, 0, vp, 0, tmp, 0)
        shader.setMat4("uModel", tmp)
        shader.setMat4("uMVP", mvp)
        shader.setVec3("uColor", r, g, blue)
        shader.setFloat("uEmissive", 0f)
        shader.setFloat("uMetallic", 0.12f)
        shader.setFloat("uRoughness", roughness)
        limb.draw()
    }

    fun drawBike(
        vp: FloatArray, bikeMatrix: FloatArray,
        camPos: FloatArray, sunDir: FloatArray,
        wheelSpin: Float, steerAngle: Float,
        nitroActive: Boolean, braking: Boolean
    ) {
        shader.use()
        shader.setVec3("uCamPos", camPos[0], camPos[1], camPos[2])
        shader.setVec3("uSunDir", sunDir[0], sunDir[1], sunDir[2])

        // Vulcanized matte rubber tires + forged dark-gunmetal alloy rims + steel brake discs
        drawPart(vp, bikeMatrix, 0f, 0.54f, 1.06f, wheelSpin, steerAngle, 90f, 1f, 1f, 1f, 0.03f, 0.03f, 0.035f, 0f, tire, 0.05f, 0.88f)
        drawPart(vp, bikeMatrix, 0f, 0.54f, 1.06f, wheelSpin, steerAngle, 90f, 1f, 1f, 1f, 0.18f, 0.20f, 0.22f, 0f, rim, 0.85f, 0.24f)
        drawPart(vp, bikeMatrix, 0.14f, 0.54f, 1.06f, wheelSpin, steerAngle, 90f, 1f, 1f, 1f, 0.58f, 0.60f, 0.62f, 0f, brakeDisc, 0.92f, 0.22f)

        drawPart(vp, bikeMatrix, 0f, 0.54f, -1.04f, wheelSpin, 0f, 90f, 1.15f, 1.28f, 1.15f, 0.03f, 0.03f, 0.035f, 0f, tire, 0.05f, 0.88f)
        drawPart(vp, bikeMatrix, 0f, 0.54f, -1.04f, wheelSpin, 0f, 90f, 1.15f, 1.28f, 1.15f, 0.18f, 0.20f, 0.22f, 0f, rim, 0.85f, 0.24f)
        drawPart(vp, bikeMatrix, 0.15f, 0.54f, -1.04f, wheelSpin, 0f, 90f, 0.9f, 1f, 0.9f, 0.58f, 0.60f, 0.62f, 0f, brakeDisc, 0.92f, 0.22f)

        // Carbon-fiber frame & engine block
        drawPart(vp, bikeMatrix, 0f, 0.90f, 0.05f, 0f, 0f, 0f, 0.50f, 0.44f, 1.50f, 0.06f, 0.065f, 0.075f, 0f, cube, 0.45f, 0.42f)
        // Metallic Ducati-style racing crimson fuel tank & side cowls
        drawPart(vp, bikeMatrix, 0f, 1.24f, 0.26f, -10f, 0f, 0f, 0.50f, 0.34f, 0.82f, 0.52f, 0.035f, 0.045f, 0f, cube, 0.72f, 0.18f)
        drawPart(vp, bikeMatrix, -0.27f, 0.98f, 0.46f, 10f, 0f, 0f, 0.09f, 0.38f, 0.82f, 0.50f, 0.03f, 0.04f, 0f, cube, 0.72f, 0.20f)
        drawPart(vp, bikeMatrix, 0.27f, 0.98f, 0.46f, 10f, 0f, 0f, 0.09f, 0.38f, 0.82f, 0.50f, 0.03f, 0.04f, 0f, cube, 0.72f, 0.20f)
        // Front nose & smoked windscreen
        drawPart(vp, bikeMatrix, 0f, 1.21f, 0.86f, 22f, 0f, 0f, 0.46f, 0.30f, 0.70f, 0.52f, 0.035f, 0.045f, 0f, cube, 0.72f, 0.18f)
        drawPart(vp, bikeMatrix, 0f, 1.48f, 0.68f, 38f, 0f, 0f, 0.36f, 0.26f, 0.42f, 0.08f, 0.10f, 0.12f, 0f, cube, 0.30f, 0.08f)
        // Sculpted tail & matte alcantara seat
        drawPart(vp, bikeMatrix, 0f, 1.20f, -0.78f, -18f, 0f, 0f, 0.34f, 0.16f, 0.90f, 0.48f, 0.03f, 0.04f, 0f, cube, 0.72f, 0.20f)
        drawPart(vp, bikeMatrix, 0f, 1.10f, -0.32f, 0f, 0f, 0f, 0.34f, 0.10f, 0.58f, 0.05f, 0.05f, 0.055f, 0f, cube, 0.05f, 0.92f)

        // Brushed gold-anodized USD front forks + black clip-on handlebars
        drawPart(vp, bikeMatrix, -0.17f, 0.94f, 0.90f, -24f, steerAngle, 0f, 0.06f, 0.95f, 0.06f, 0.68f, 0.52f, 0.22f, 0f, cube, 0.92f, 0.24f)
        drawPart(vp, bikeMatrix, 0.17f, 0.94f, 0.90f, -24f, steerAngle, 0f, 0.06f, 0.95f, 0.06f, 0.68f, 0.52f, 0.22f, 0f, cube, 0.92f, 0.24f)
        drawPart(vp, bikeMatrix, 0f, 1.38f, 0.58f, 0f, steerAngle, 0f, 0.84f, 0.05f, 0.05f, 0.12f, 0.12f, 0.14f, 0f, cube, 0.8f, 0.3f)

        // Twin brushed titanium exhaust cans
        val exGlow = if (nitroActive) 1.8f else 0f
        drawPart(vp, bikeMatrix, -0.25f, 0.86f, -0.92f, 12f, 0f, 0f, 0.11f, 0.11f, 0.72f, 0.54f, 0.52f, 0.48f, exGlow, cube, 0.92f, 0.26f)
        drawPart(vp, bikeMatrix, 0.25f, 0.86f, -0.92f, 12f, 0f, 0f, 0.11f, 0.11f, 0.72f, 0.54f, 0.52f, 0.48f, exGlow, cube, 0.92f, 0.26f)

        // Warm white projector headlight & dynamic crimson brake light
        drawPart(vp, bikeMatrix, 0f, 1.18f, 1.18f, 0f, 0f, 0f, 0.30f, 0.07f, 0.06f, 1.0f, 0.95f, 0.85f, 1.6f)
        val tailGlow = if (braking) 2.8f else 0.9f
        drawPart(vp, bikeMatrix, 0f, 1.24f, -1.24f, 0f, 0f, 0f, 0.26f, 0.055f, 0.05f, 0.95f, 0.08f, 0.06f, tailGlow)
    }

    private fun buildShadowQuad(): PrimitiveMesh {
        val v = floatArrayOf(
            -0.5f, 0f, -0.5f, 0f, 1f, 0f,
             0.5f, 0f, -0.5f, 0f, 1f, 0f,
             0.5f, 0f,  0.5f, 0f, 1f, 0f,
            -0.5f, 0f,  0.5f, 0f, 1f, 0f
        )
        return PrimitiveMesh(v, intArrayOf(0, 2, 1, 0, 3, 2))
    }

    private fun buildCube(): PrimitiveMesh {
        val v = ArrayList<Float>(); val idx = ArrayList<Int>(); val s = 0.5f
        val faces = arrayOf(
            floatArrayOf(0f, 0f, 1f, -s, -s, s, s, -s, s, s, s, s, -s, s, s),
            floatArrayOf(0f, 0f, -1f, s, -s, -s, -s, -s, -s, -s, s, -s, s, s, -s),
            floatArrayOf(1f, 0f, 0f, s, -s, s, s, -s, -s, s, s, -s, s, s, s),
            floatArrayOf(-1f, 0f, 0f, -s, -s, -s, -s, -s, s, -s, s, s, -s, s, -s),
            floatArrayOf(0f, 1f, 0f, -s, s, s, s, s, s, s, s, -s, -s, s, -s),
            floatArrayOf(0f, -1f, 0f, -s, -s, -s, s, -s, -s, s, -s, s, -s, -s, s)
        )
        for (f in faces) {
            val b = v.size / 6
            for (i in 0 until 4) {
                v.add(f[3 + i * 3]); v.add(f[4 + i * 3]); v.add(f[5 + i * 3])
                v.add(f[0]); v.add(f[1]); v.add(f[2])
            }
            idx.add(b); idx.add(b + 1); idx.add(b + 2); idx.add(b); idx.add(b + 2); idx.add(b + 3)
        }
        return PrimitiveMesh(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildTorus(majorR: Float, minorR: Float, majSeg: Int, minSeg: Int): PrimitiveMesh {
        val v = ArrayList<Float>(); val idx = ArrayList<Int>()
        for (i in 0..majSeg) {
            val th = (i.toFloat() / majSeg) * Math.PI.toFloat() * 2f; val ct = cos(th); val st = sin(th)
            for (j in 0..minSeg) {
                val ph = (j.toFloat() / minSeg) * Math.PI.toFloat() * 2f; val cp = cos(ph); val sp = sin(ph)
                v.add((majorR + minorR * cp) * ct); v.add(minorR * sp); v.add((majorR + minorR * cp) * st)
                v.add(cp * ct); v.add(sp); v.add(cp * st)
            }
        }
        val stride = minSeg + 1
        for (i in 0 until majSeg) for (j in 0 until minSeg) {
            val a = i * stride + j; val b = a + stride
            idx.add(a); idx.add(b); idx.add(a + 1); idx.add(b); idx.add(b + 1); idx.add(a + 1)
        }
        return PrimitiveMesh(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildCylinder(r: Float, h: Float, segs: Int): PrimitiveMesh {
        val v = ArrayList<Float>(); val idx = ArrayList<Int>(); val hh = h * 0.5f
        for (i in 0..segs) {
            val a = (i.toFloat() / segs) * Math.PI.toFloat() * 2f; val ca = cos(a); val sa = sin(a)
            v.add(ca * r); v.add(-hh); v.add(sa * r); v.add(ca); v.add(0f); v.add(sa)
            v.add(ca * r); v.add(hh); v.add(sa * r); v.add(ca); v.add(0f); v.add(sa)
        }
        for (i in 0 until segs) {
            val b = i * 2
            idx.add(b); idx.add(b + 2); idx.add(b + 1); idx.add(b + 1); idx.add(b + 2); idx.add(b + 3)
        }
        return PrimitiveMesh(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildSphere(r: Float, stacks: Int, slices: Int): PrimitiveMesh {
        val v = ArrayList<Float>(); val idx = ArrayList<Int>()
        for (i in 0..stacks) {
            val lat = (i.toFloat() / stacks) * Math.PI.toFloat(); val y = cos(lat); val sr = sin(lat)
            for (j in 0..slices) {
                val lon = (j.toFloat() / slices) * Math.PI.toFloat() * 2f
                val x = sr * cos(lon); val z = sr * sin(lon)
                v.add(x * r); v.add(y * r); v.add(z * r); v.add(x); v.add(y); v.add(z)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) for (j in 0 until slices) {
            val a = i * stride + j; val b = a + stride
            idx.add(a); idx.add(a + 1); idx.add(b); idx.add(b); idx.add(a + 1); idx.add(b + 1)
        }
        return PrimitiveMesh(v.toFloatArray(), idx.toIntArray())
    }

    companion object {
        private const val BIKE_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
uniform mat4 uModel;
uniform mat4 uMVP;
out vec3 vWorldPos;
out vec3 vNormal;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = mat3(uModel) * aNormal;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

        private const val BIKE_FS = """#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uColor;
uniform float uEmissive;
uniform float uMetallic;
uniform float uRoughness;
out vec4 fragColor;

vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(uSunDir);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 H = normalize(L + V);
    vec3 R = reflect(-V, N);

    // Sky reflection environment approximation (golden horizon + azure zenith)
    float rh = clamp(R.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 envCol = mix(vec3(0.45, 0.44, 0.40), vec3(0.28, 0.48, 0.72), rh);

    float diff = max(dot(N, L), 0.0);
    float shininess = mix(180.0, 14.0, clamp(uRoughness, 0.05, 1.0));
    float spec = pow(max(dot(N, H), 0.0), shininess);
    float fres = pow(1.0 - max(dot(N, V), 0.0), 4.0);

    vec3 sunCol = vec3(1.9, 1.55, 1.18);
    vec3 f0 = mix(vec3(0.04), uColor, uMetallic);
    vec3 diffuse = uColor * (1.0 - uMetallic * 0.75) * (0.20 + diff * sunCol);
    vec3 specular = mix(f0, vec3(1.0), fres) * (spec * 1.4 + envCol * (0.25 + fres * 0.85) * (1.0 - uRoughness * 0.65));

    vec3 lit = diffuse + specular + uColor * uEmissive;
    vec3 col = pow(aces(lit), vec3(1.0 / 2.2));
    fragColor = vec4(col, 1.0);
}
"""

        private const val SHADOW_VS = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uMVP;
out vec2 vUV;
void main() {
    vUV = aPos.xz * 2.0;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

        private const val SHADOW_FS = """#version 300 es
precision mediump float;
in vec2 vUV;
out vec4 fragColor;
void main() {
    float r = length(vUV * vec2(1.0, 0.92));
    float alpha = (1.0 - smoothstep(0.18, 0.98, r)) * 0.62;
    fragColor = vec4(0.01, 0.015, 0.02, alpha);
}
"""
    }
}
