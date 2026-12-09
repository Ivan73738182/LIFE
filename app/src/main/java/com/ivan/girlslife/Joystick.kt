package com.ivan.girlslife

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

// Круглый джойстик: отдаёт (x вправо, y вперёд) от -1 до 1
class Joystick(context: Context, private val onMove: (Float, Float) -> Unit) : View(context) {
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 255, 255, 255) }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 255, 255, 255) }
    private var kx = 0f
    private var ky = 0f

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f
        canvas.drawCircle(cx, cy, r, basePaint)
        canvas.drawCircle(cx + kx * r * 0.6f, cy + ky * r * 0.6f, r * 0.35f, knobPaint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val r = min(width, height) / 2f
                var dx = (e.x - width / 2f) / r
                var dy = (e.y - height / 2f) / r
                val len = hypot(dx, dy)
                if (len > 1f) {
                    dx /= len
                    dy /= len
                }
                kx = dx
                ky = dy
                onMove(dx, -dy)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                kx = 0f
                ky = 0f
                onMove(0f, 0f)
            }
        }
        invalidate()
        return true
    }
}
