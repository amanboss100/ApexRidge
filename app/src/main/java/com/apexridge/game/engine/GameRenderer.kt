package com.apexridge.game.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.apexridge.game.bike.BikeMesh
import com.apexridge.game.bike.BikePhysics
import com.apexridge.game.bike.RiderIK
import com.apexridge.game.world.InstancedWorldProps
import com.apexridge.game.world.SplineRoad
import com.apexridge.game.world.TerrainMesh
import com.apexridge.game.world.WaterMesh
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class GameRenderer(
    private val onTelemetry: (kmh: Int, gear: String, distKm: Float, nitro: Int, fps: Int, surface: String) -> Unit
) : GLSurfaceView.Renderer {

    private lateinit var terrain: TerrainMesh
    private lateinit var road: SplineRoad
    private lateinit var water: WaterMesh
    private lateinit var props: InstancedWorldProps
    private lateinit var bikeMesh: BikeMesh
    lateinit var physics: BikePhysics
        private set

    @Volatile var cameraMode = 0 // 0 = Chase, 1 = Close, 2 = Low Action
    @Volatile var inputLeft = false
    @Volatile var inputRight = false
    @Volatile var inputGas = false
    @Volatile var inputBrake = false
    @Volatile var inputNitro = false
    @Volatile private var resetRequested = false

    fun requestReset() {
        resetRequested = true
    }

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val bikeMatrix = FloatArray(16)
    private val camPos = floatArrayOf(0f, 8f, -12f)
    private val sunDir = floatArrayOf(0.45f, 0.72f, 0.52f)

    private var lastNs = System.nanoTime()
    private var simTime = 0f
    private var frames = 0
    private var fpsTimer = 0f
    private var currentFps = 60
    private var aspect = 16f / 9f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.06f, 0.12f, 0.20f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        val texGrass = ProceduralTextures.createGrassTexture()
        val texDirt = ProceduralTextures.createDirtTexture()
        val texRock = ProceduralTextures.createRockTexture()
        val texSand = ProceduralTextures.createSandTexture()
        val texRoad = ProceduralTextures.createRoadTexture()

        terrain = TerrainMesh(texGrass, texDirt, texRock, texSand)
        road = SplineRoad(texRoad)
        water = WaterMesh()
        props = InstancedWorldProps(road)
        bikeMesh = BikeMesh()
        physics = BikePhysics(road)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        aspect = width.toFloat() / height.coerceAtLeast(1)
        Matrix.perspectiveM(proj, 0, 62f, aspect, 0.2f, 450f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        lastNs = now
        simTime += dt

        if (resetRequested) {
            physics.resetToRoad()
            resetRequested = false
        }
        physics.steerLeft = inputLeft
        physics.steerRight = inputRight
        physics.throttle = inputGas
        physics.brake = inputBrake
        physics.nitroPressed = inputNitro
        physics.update(dt)

        // Subtle dynamic FOV surge during nitro
        val fov = if (physics.nitroPressed && physics.throttle && physics.nitro > 2f) 71f else 62f
        Matrix.perspectiveM(proj, 0, fov, aspect, 0.2f, 450f)

        // Smooth camera tracking
        val rad = Math.toRadians(physics.headingDeg.toDouble())
        val fx = sin(rad).toFloat()
        val fz = cos(rad).toFloat()
        val backDist = when (cameraMode) { 0 -> 7.2f; 1 -> 4.6f; else -> 2.8f }
        val camHeight = when (cameraMode) { 0 -> 3.4f; 1 -> 2.2f; else -> 1.65f }
        val targetX = physics.x - fx * backDist
        val targetY = physics.y + camHeight
        val targetZ = physics.z - fz * backDist

        val smooth = (7.5f * dt).coerceAtMost(1f)
        camPos[0] += (targetX - camPos[0]) * smooth
        camPos[1] += (targetY - camPos[1]) * smooth
        camPos[2] += (targetZ - camPos[2]) * smooth

        Matrix.setLookAtM(
            view, 0,
            camPos[0], camPos[1], camPos[2],
            physics.x + fx * 4.2f, physics.y + 1.3f, physics.z + fz * 4.2f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // 1. Perlin Noise Terrain + 4-Layer Splat Mapping
        terrain.draw(vp, camPos, sunDir)

        // 2. Catmull-Rom Spline Road
        road.draw(vp, camPos, sunDir)

        // 3. GPU-Instanced Trees, Rocks & Neon Highway Poles
        props.drawAll(vp, camPos, sunDir)

        // 4. High-Poly Procedural Sportbike + Analytic 2-Bone Rider IK
        Matrix.setIdentityM(bikeMatrix, 0)
        Matrix.translateM(bikeMatrix, 0, physics.x, physics.y, physics.z)
        Matrix.rotateM(bikeMatrix, 0, physics.headingDeg, 0f, 1f, 0f)
        Matrix.rotateM(bikeMatrix, 0, physics.pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(bikeMatrix, 0, -physics.leanDeg, 0f, 0f, 1f)

        val nitroOn = physics.nitroPressed && physics.throttle && physics.nitro > 2f
        bikeMesh.drawBike(vp, bikeMatrix, camPos, sunDir, physics.wheelSpinDeg, physics.steerVisualDeg, nitroOn)
        RiderIK.drawRiderWithIK(vp, bikeMatrix, bikeMesh, physics.steerVisualDeg, physics.leanDeg, kotlin.math.abs(physics.speed) / 58f)

        // 5. Animated GLSL Water Shader (drawn last for transparency)
        water.draw(vp, camPos, sunDir, simTime)

        // Throttled HUD telemetry update (~10 Hz)
        frames++
        fpsTimer += dt
        if (fpsTimer >= 0.12f) {
            currentFps = (frames / fpsTimer).toInt().coerceIn(1, 144)
            frames = 0
            fpsTimer = 0f
            val kmh = (kotlin.math.abs(physics.speed) * 3.6f).toInt()
            val gear = when {
                physics.speed < -0.5f -> "R"
                kmh < 2 -> "N"
                kmh < 35 -> "1"
                kmh < 72 -> "2"
                kmh < 112 -> "3"
                kmh < 150 -> "4"
                kmh < 185 -> "5"
                else -> "6"
            }
            onTelemetry(kmh, gear, physics.totalDistanceM / 1000f, physics.nitro.toInt(), currentFps, physics.surfaceLabel)
        }
    }
}
