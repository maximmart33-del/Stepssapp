package com.bluesteps.pedometer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class AnimatedBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val bgPaint = Paint()
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val startTime = System.currentTimeMillis()
    private var bgShaderSet = false

    private data class Particle(val xFrac: Float, val yFrac: Float, val speed: Float, val radius: Float, val phase: Float)

    private val particles = listOf(
        Particle(0.12f, 0.18f, 0.018f, 3.2f, 0.4f),
        Particle(0.84f, 0.14f, 0.015f, 2.8f, 1.8f),
        Particle(0.32f, 0.42f, 0.022f, 2.4f, 2.5f),
        Particle(0.75f, 0.56f, 0.016f, 3.6f, 3.9f),
        Particle(0.18f, 0.72f, 0.020f, 2.6f, 5.1f),
        Particle(0.58f, 0.85f, 0.017f, 3.0f, 0.9f),
        Particle(0.90f, 0.36f, 0.024f, 2.2f, 4.3f),
        Particle(0.45f, 0.25f, 0.014f, 2.8f, 2.1f),
        Particle(0.65f, 0.68f, 0.019f, 2.5f, 1.2f),
        Particle(0.24f, 0.92f, 0.021f, 3.2f, 3.4f)
    )

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            bgPaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    Color.parseColor("#07142B"),
                    Color.parseColor("#040A18"),
                    Color.parseColor("#081B36")
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            bgShaderSet = true
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (bgShaderSet) {
            canvas.drawRect(0f, 0f, w, h, bgPaint)
        }

        val t = (System.currentTimeMillis() - startTime) / 1000f

        // Плавно плывущее неоново-голубое северное сияние (3 световые сферы)
        drawGlowOrb(
            canvas,
            cx = w * (0.25f + 0.18f * sin(t * 0.42f)),
            cy = h * (0.20f + 0.08f * cos(t * 0.35f)),
            radius = w * 0.68f,
            centerColor = Color.parseColor("#4400D2FF")
        )
        drawGlowOrb(
            canvas,
            cx = w * (0.82f + 0.14f * cos(t * 0.38f)),
            cy = h * (0.48f + 0.11f * sin(t * 0.31f)),
            radius = w * 0.62f,
            centerColor = Color.parseColor("#3B0077FF")
        )
        drawGlowOrb(
            canvas,
            cx = w * (0.35f + 0.20f * sin(t * 0.28f + 1.5f)),
            cy = h * (0.84f + 0.07f * cos(t * 0.36f)),
            radius = w * 0.66f,
            centerColor = Color.parseColor("#3338E8FF")
        )

        // Мерцающие плавающие частицы света
        for (p in particles) {
            val py = ((p.yFrac - (t * p.speed)) % 1f + 1f) % 1f
            val px = p.xFrac + 0.025f * sin(t * 0.9f + p.phase)
            val alpha = (85 + 115 * (0.5f + 0.5f * sin(t * 1.6f + p.phase))).toInt().coerceIn(30, 210)
            particlePaint.color = Color.argb(alpha, 56, 232, 255)
            canvas.drawCircle(px * w, py * h, p.radius * resources.displayMetrics.density * 0.55f, particlePaint)
        }

        postInvalidateOnAnimation()
    }

    private fun drawGlowOrb(canvas: Canvas, cx: Float, cy: Float, radius: Float, centerColor: Int) {
        orbPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(centerColor, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, orbPaint)
    }
}
