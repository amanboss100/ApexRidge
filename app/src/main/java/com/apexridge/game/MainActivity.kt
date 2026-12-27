package com.apexridge.game

import android.annotation.SuppressLint
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.apexridge.game.engine.GameRenderer

class MainActivity : AppCompatActivity() {

    private lateinit var glView: GLSurfaceView
    private lateinit var renderer: GameRenderer

    private lateinit var tvSpeed: TextView
    private lateinit var tvGear: TextView
    private lateinit var tvDistance: TextView
    private lateinit var tvFps: TextView
    private lateinit var tvSurface: TextView
    private lateinit var nitroBar: ProgressBar

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        hideSystemBars()

        glView = findViewById(R.id.glSurfaceView)
        tvSpeed = findViewById(R.id.tvSpeed)
        tvGear = findViewById(R.id.tvGear)
        tvDistance = findViewById(R.id.tvDistance)
        tvFps = findViewById(R.id.tvFps)
        tvSurface = findViewById(R.id.tvSurface)
        nitroBar = findViewById(R.id.nitroBar)

        renderer = GameRenderer { kmh, gear, distKm, nitro, fps, surface ->
            runOnUiThread {
                tvSpeed.text = kmh.toString()
                tvGear.text = gear
                tvDistance.text = String.format("%.1f km", distKm)
                tvFps.text = "$fps FPS"
                tvSurface.text = surface
                nitroBar.progress = nitro
            }
        }

        glView.setEGLContextClientVersion(3)
        glView.setRenderer(renderer)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

        bindHold(findViewById(R.id.btnLeft)) { down -> renderer.inputLeft = down }
        bindHold(findViewById(R.id.btnRight)) { down -> renderer.inputRight = down }
        bindHold(findViewById(R.id.btnGas)) { down -> renderer.inputGas = down }
        bindHold(findViewById(R.id.btnBrake)) { down -> renderer.inputBrake = down }
        bindHold(findViewById(R.id.btnNitro)) { down -> renderer.inputNitro = down }

        findViewById<TextView>(R.id.btnCamera).setOnClickListener {
            renderer.cameraMode = (renderer.cameraMode + 1) % 3
        }
        findViewById<TextView>(R.id.btnReset).setOnClickListener {
            renderer.requestReset()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindHold(view: View, onState: (Boolean) -> Unit) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    v.isPressed = true
                    onState(true)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
                    v.isPressed = false
                    onState(false)
                    true
                }
                else -> false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
        hideSystemBars()
    }

    override fun onPause() {
        glView.onPause()
        super.onPause()
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            )
        }
    }
}
