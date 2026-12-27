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
    val shader = ShaderProgram(BIKE_VS, BIKE_FS, "BikeMetallic")
    val cube = buildCube()
    val tire = buildTorus(0.42f, 0.135f, 28, 14)
    val rim = buildTorus(0.28f, 0.04f, 24, 10)
    val limb = buildCylinder(0.085f, 1.0f, 12)
    val sphere = buildSphere(1.0f, 14, 10)

    private val tmp = FloatArray(16)
    private val mvp = FloatArray(16)

    fun drawPart(
        vp: FloatArray,
        parent: FloatArray,
        tx: Float, ty: Float, tz: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        emissive: Float = 0f,
        mesh: PrimitiveMesh = cube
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
        mesh.draw()
    }

    /** Draw a 3D bone cylinder directly from point A to point B (used by 2-bone IK). */
    fun drawSegment(
        vp: FloatArray,
        parent: FloatArray,
        a: FloatArray,
        b: FloatArray,
        radius: Float,
        r: Float, g: Float, blue: Float
    ) {
        val dx = b[0] - a[0]
        val dy = b[1] - a[1]
        val dz = b[2] - a[2]
        val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        val midX = (a[0] + b[0]) * 0.5f
        val midY = (a[1] + b[1]) * 0.5f
        val midZ = (a[2] + b[2]) * 0.5f

        // Align Y axis of cylinder with direction vector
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
        shader.setFloat("uEmissive", 0.05f)
        limb.draw()
    }

    fun drawBike(
        vp: FloatArray,
        bikeMatrix: FloatArray,
        camPos: FloatArray,
        sunDir: FloatArray,
        wheelSpin: Float,
        steerAngle: Float,
        nitroActive: Boolean
    ) {
        shader.use()
        shader.setVec3("uCamPos", camPos[0], camPos[1], camPos[2])
        shader.setVec3("uSunDir", sunDir[0], sunDir[1], sunDir[2])

        // Front wheel (turns with steerAngle + spins with speed)
        drawPart(vp, bikeMatrix, 0f, 0.52f, 1.05f, wheelSpin, steerAngle, 90f, 1f, 1f, 1f, 0.08f, 0.09f, 0.11f, 0f, tire)
        drawPart(vp, bikeMatrix, 0f, 0.52f, 1.05f, wheelSpin, steerAngle, 90f, 1f, 1f, 1f, 0.0f, 0.85f, 1.0f, 0.2f, rim)

        // Rear wide tire
        drawPart(vp, bikeMatrix, 0f, 0.52f, -1.02f, wheelSpin, 0f, 90f, 1.15f, 1.25f, 1.15f, 0.08f, 0.09f, 0.11f, 0f, tire)
        drawPart(vp, bikeMatrix, 0f, 0.52f, -1.02f, wheelSpin, 0f, 90f, 1.15f, 1.25f, 1.15f, 0.0f, 1.0f, 0.55f, 0.2f, rim)

        // Chassis & aerodynamic fairing
        drawPart(vp, bikeMatrix, 0f, 0.92f, 0.05f, 0f, 0f, 0f, 0.52f, 0.42f, 1.55f, 0.08f, 0.12f, 0.18f)
        // Sculpted fuel tank (glossy electric cyan)
        drawPart(vp, bikeMatrix, 0f, 1.25f, 0.26f, -10f, 0f, 0f, 0.50f, 0.34f, 0.82f, 0.02f, 0.72f, 0.92f)
        // Aggressive front nose cowl
        drawPart(vp, bikeMatrix, 0f, 1.22f, 0.86f, 22f, 0f, 0f, 0.48f, 0.32f, 0.72f, 0.05f, 0.10f, 0.16f)
        // Windscreen visor
        drawPart(vp, bikeMatrix, 0f, 1.48f, 0.68f, 38f, 0f, 0f, 0.38f, 0.28f, 0.42f, 0.12f, 0.35f, 0.48f, 0.18f)
        // Tail section
        drawPart(vp, bikeMatrix, 0f, 1.20f, -0.78f, -18f, 0f, 0f, 0.36f, 0.18f, 0.92f, 0.04f, 0.88f, 0.98f)
        // Seat pad
        drawPart(vp, bikeMatrix, 0f, 1.10f, -0.32f, 0f, 0f, 0f, 0.34f, 0.10f, 0.58f, 0.12f, 0.12f, 0.14f)

        // Front forks + handlebars
        drawPart(vp, bikeMatrix, -0.17f, 0.94f, 0.90f, -24f, steerAngle, 0f, 0.06f, 0.95f, 0.06f, 0.65f, 0.72f, 0.78f)
        drawPart(vp, bikeMatrix, 0.17f, 0.94f, 0.90f, -24f, steerAngle, 0f, 0.06f, 0.95f, 0.06f, 0.65f, 0.72f, 0.78f)
        drawPart(vp, bikeMatrix, 0f, 1.38f, 0.58f, 0f, steerAngle, 0f, 0.86f, 0.055f, 0.055f, 0.18f, 0.22f, 0.28f)

        // Dual exhausts (glow amber/cyan on nitro!)
        val exGlow = if (nitroActive) 1.4f else 0.1f
        val exR = if (nitroActive) 1.0f else 0.48f
        val exG = if (nitroActive) 0.72f else 0.52f
        val exB = if (nitroActive) 0.1f else 0.58f
        drawPart(vp, bikeMatrix, -0.26f, 0.86f, -0.92f, 12f, 0f, 0f, 0.10f, 0.10f, 0.72f, exR, exG, exB, exGlow)
        drawPart(vp, bikeMatrix, 0.26f, 0.86f, -0.92f, 12f, 0f, 0f, 0.10f, 0.10f, 0.72f, exR, exG, exB, exGlow)

        // Glowing LED Headlight & Tail strip
        drawPart(vp, bikeMatrix, 0f, 1.18f, 1.18f, 0f, 0f, 0f, 0.34f, 0.08f, 0.08f, 0.0f, 0.95f, 1.0f, 1.6f)
        drawPart(vp, bikeMatrix, 0f, 1.24f, -1.24f, 0f, 0f, 0f, 0.28f, 0.06f, 0.06f, 1.0f, 0.22f, 0.42f, 1.4f)
    }

    private fun buildCube(): PrimitiveMesh {
        val v = ArrayList<Float>()
        val idx = ArrayList<Int>()
        val s = 0.5f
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
            idx.add(b); idx.add(b + 1); idx.add(b + 2)
            idx.add(b); idx.add(b + 2); idx.add(b + 3)
        }
        return PrimitiveMesh(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildTorus(majorR: Float, minorR: Float, majSeg: Int, minSeg: Int): PrimitiveMesh {
        val v = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (i in 0..majSeg) {
            val theta = (i.toFloat() / majSeg) * Math.PI.toFloat() * 2f
            val ct = cos(theta); val st = sin(theta)
            for (j in 0..minSeg) {
                val phi = (j.toFloat() / minSeg) * Math.PI.toFloat() * 2f
                val cp = cos(phi); val sp = sin(phi)
                val x = (majorR + minorR * cp) * ct
                val y = minorR * sp
                val z = (majorR + minorR * cp) * st
                v.add(x); v.add(y); v.add(z)
                v.add(cp * ct); v.add(sp); v.add(cp * st)
            }
        }
        val stride = minSeg + 1
        for (i in 0 until majSeg) {
            for (j in 0 until minSeg) {
                val a = i * stride + j
                val b = a + stride
                idx.add(a); idx.add(b); idx.add(a + 1)
                idx.add(b); idx.add(b + 1); idx.add(a + 1)
            }
        }
        return PrimitiveMesh(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildCylinder(r: Float, h: Float, segs: Int): PrimitiveMesh {
        val v = ArrayList<Float>()
        val idx = ArrayList<Int>()
        val hh = h * 0.5f
        for (i in 0..segs) {
            val a = (i.toFloat() / segs) * Math.PI.toFloat() * 2f
            val ca = cos(a); val sa = sin(a)
            v.add(ca * r); v.add(-hh); v.add(sa * r); v.add(ca); v.add(0f); v.add(sa)
            v.add(ca * r); v.add(hh); v.add(sa * r); v.add(ca); v.add(0f); v.add(sa)
        }
        for (i in 0 until segs) {
            val b = i * 2
            idx.add(b); idx.add(b + 2); idx.add(b + 1)
            idx.add(b + 1); idx.add(b + 2); idx.add(b + 3)
        }
        return PrimitiveMesh(v.toFloatArray(), idx.toIntArray())
    }

    private fun buildSphere(r: Float, stacks: Int, slices: Int): PrimitiveMesh {
        val v = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (i in 0..stacks) {
            val lat = (i.toFloat() / stacks) * Math.PI.toFloat()
            val y = cos(lat)
            val sr = sin(lat)
            for (j in 0..slices) {
                val lon = (j.toFloat() / slices) * Math.PI.toFloat() * 2f
                val x = sr * cos(lon)
                val z = sr * sin(lon)
                v.add(x * r); v.add(y * r); v.add(z * r)
                v.add(x); v.add(y); v.add(z)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = i * stride + j
                val b = a + stride
                idx.add(a); idx.add(a + 1); idx.add(b)
                idx.add(b); idx.add(a + 1); idx.add(b + 1)
            }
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
out vec4 fragColor;
void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(uSunDir);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 H = normalize(L + V);

    float diff = max(dot(N, L), 0.0);
    float spec = pow(max(dot(N, H), 0.0), 64.0) * 0.9;
    float fres = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.35;

    vec3 col = uColor * (0.28 + diff * 0.85 + uEmissive)
             + vec3(0.85, 0.95, 1.0) * spec
             + vec3(0.0, 0.85, 1.0) * fres;
    fragColor = vec4(col, 1.0);
}
"""
    }
}
