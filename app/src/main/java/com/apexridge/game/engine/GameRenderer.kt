package com.apexridge.game.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.apexridge.game.bike.BikeMesh
import com.apexridge.game.bike.BikePhysics
import com.apexridge.game.bike.RiderIK
import com.apexridge.game.world.InstancedWorldProps
import com.apexridge.game.world.SkyDome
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

    private lateinit var skyDome: SkyDome
    private lateinit var terrain: TerrainMesh
    private lateinit var road: SplineRoad
    private lateinit var water: WaterMesh
    private lateinit var props: InstancedWorldProps
    private lateinit var bikeMesh: BikeMesh
    lateinit var physics: BikePhysics
        private set

    @Volatile var cameraMode = 0
    @Volatile var inputLeft = false
    @Volatile var inputRight = false
    @Volatile var inputGas = false
    @Volatile var inputBrake = false
    @Volatile var inputNitro = false
    @Volatile private var resetRequested = false

    fun requestReset() { resetRequested = true }

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val bikeMatrix = FloatArray(16)
    private val camPos = floatArrayOf(0f, 8f, -12f)
    // Low golden-hour alpine sun direction for dramatic realistic shadows & reflections
    private val sunDir = floatArrayOf(0.58f, 0.34f, 0.74f)

    private var lastNs = System.nanoTime()
    private var simTime = 0f
    private var frames = 0
    private var fpsTimer = 0f
    private var currentFps = 60
    private var aspect = 16f / 9f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.38f, 0.48f, 0.58f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        skyDome = SkyDome()
        terrain = TerrainMesh(
            ProceduralTextures.createGrassTexture(),
            ProceduralTextures.createDirtTexture(),
            ProceduralTextures.createRockTexture(),
            ProceduralTextures.createSandTexture()
        )
        road = SplineRoad(ProceduralTextures.createRoadTexture())
        water = WaterMesh()
        props = InstancedWorldProps(road)
        bikeMesh = BikeMesh()
        physics = BikePhysics(road)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        aspect = width.toFloat() / height.coerceAtLeast(1)
        Matrix.perspectiveM(proj, 0, 58f, aspect, 0.2f, 520f)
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

        val fov = if (physics.nitroPressed && physics.throttle && physics.nitro > 2f) 68f else 58f
        Matrix.perspectiveM(proj, 0, fov, aspect, 0.2f, 520f)

        val rad = Math.toRadians(physics.headingDeg.toDouble())
        val fx = sin(rad).toFloat(); val fz = cos(rad).toFloat()
        val backDist = when (cameraMode) { 0 -> 6.8f; 1 -> 4.4f; else -> 2.6f }
        val camHeight = when (cameraMode) { 0 -> 3.0f; 1 -> 2.0f; else -> 1.55f }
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
            physics.x + fx * 4.5f, physics.y + 1.25f, physics.z + fz * 4.5f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // 1. Atmospheric Golden-Hour Sky Dome + Sun + Drifting Clouds
        skyDome.draw(vp, camPos, sunDir, simTime)

        // 2. Perlin Noise Terrain + 4-Layer Splat Mapping + Bump Normals
        terrain.draw(vp, camPos, sunDir)

        // 3. Weathered Asphalt Catmull-Rom Spline Highway
        road.draw(vp, camPos, sunDir)

        // 4. GPU-Instanced Conifer Forest, Organic Boulders & Steel Highway Posts
        props.drawAll(vp, camPos, sunDir)

        // 5. Grounded Contact Shadow directly beneath bike
        bikeMesh.drawGroundShadow(vp, physics.x, physics.y, physics.z, physics.headingDeg)

        // 6. Photoreal Metallic Crimson Sportbike + Matte Rider IK
        Matrix.setIdentityM(bikeMatrix, 0)
        Matrix.translateM(bikeMatrix, 0, physics.x, physics.y, physics.z)
        Matrix.rotateM(bikeMatrix, 0, physics.headingDeg, 0f, 1f, 0f)
        Matrix.rotateM(bikeMatrix, 0, physics.pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(bikeMatrix, 0, -physics.leanDeg, 0f, 0f, 1f)

        val nitroOn = physics.nitroPressed && physics.throttle && physics.nitro > 2f
        bikeMesh.drawBike(vp, bikeMatrix, camPos, sunDir, physics.wheelSpinDeg, physics.steerVisualDeg, nitroOn, physics.brake)
        RiderIK.drawRiderWithIK(vp, bikeMatrix, bikeMesh, physics.steerVisualDeg, physics.leanDeg, kotlin.math.abs(physics.speed) / 58f)

        // 7. Reflective Animated Lake Water Shader
        water.draw(vp, camPos, sunDir, simTime)

        frames++
        fpsTimer += dt
        if (fpsTimer >= 0.12f) {
            currentFps = (frames / fpsTimer).toInt().coerceIn(1, 144)
            frames = 0; fpsTimer = 0f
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
