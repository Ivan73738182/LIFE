package com.ivan.girlslife

import android.app.Activity
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var renderer: GameRenderer
    private lateinit var glView: GLSurfaceView
    private lateinit var hud: TextView
    private lateinit var hint: TextView
    private var dragX = 0f

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        renderer = GameRenderer(
            onMessage = { msg -> runOnUiThread { hud.text = msg } },
            onHint = { h -> runOnUiThread { hint.text = if (h.isEmpty()) "" else "Рядом: $h" } }
        )

        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            // Тяни пальцем по свободной части экрана, чтобы крутить камеру
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> dragX = e.x
                    MotionEvent.ACTION_MOVE -> {
                        renderer.camYaw += (e.x - dragX) * 0.008f
                        dragX = e.x
                    }
                }
                true
            }
        }

        val root = FrameLayout(this)
        root.addView(
            glView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        hud = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setShadowLayer(4f, 0f, 0f, Color.BLACK)
            text = "Добро пожаловать домой!"
        }
        root.addView(
            hud,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START).apply { setMargins(dp(16), dp(12), 0, 0) }
        )

        hint = TextView(this).apply {
            textSize = 18f
            setTextColor(Color.WHITE)
            setShadowLayer(4f, 0f, 0f, Color.BLACK)
        }
        root.addView(
            hint,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { setMargins(0, 0, 0, dp(24)) }
        )

        val joy = Joystick(this) { x, y ->
            renderer.moveX = x
            renderer.moveY = y
        }
        root.addView(
            joy,
            FrameLayout.LayoutParams(dp(150), dp(150), Gravity.BOTTOM or Gravity.START)
                .apply { setMargins(dp(20), 0, 0, dp(20)) }
        )

        val actBtn = makeButton("Действие").apply {
            setOnClickListener { renderer.interactRequested = true }
        }
        root.addView(
            actBtn,
            FrameLayout.LayoutParams(dp(110), dp(110), Gravity.BOTTOM or Gravity.END)
                .apply { setMargins(0, 0, dp(20), dp(20)) }
        )

        val runBtn = makeButton("Бег").apply {
            setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> renderer.running = true
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> renderer.running = false
                }
                true
            }
        }
        root.addView(
            runBtn,
            FrameLayout.LayoutParams(dp(90), dp(90), Gravity.BOTTOM or Gravity.END)
                .apply { setMargins(0, 0, dp(140), dp(20)) }
        )

        setContentView(root)
    }

    private fun makeButton(label: String): Button = Button(this).apply {
        text = label
        textSize = 14f
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.argb(120, 0, 0, 0))
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
    }

    override fun onPause() {
        super.onPause()
        glView.onPause()
    }
}
