package com.bluesteps.pedometer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.sin

class CircularProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var steps: Int = 0
        set(value) {
            val prev = displayedSteps
            field = value
            animator?.cancel()
            animator = ValueAnimator.ofFloat(prev, value.toFloat()).apply {
                duration = 520L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    displayedSteps = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

    var goal: Int = 10000
        set(value) { field = value.coerceAtLeast(1); invalidate() }

    private var displayedSteps: Float = 0f
    private var animator: ValueAnimator? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 34f
        color = Color.parseColor("#182B47")
    }

    private val outerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 52f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#2A00D2FF")
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 34f
        strokeCap = Paint.Cap.ROUND
    }

    private val tipDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val topLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 36f
        isFakeBoldText = true
    }

    private val stepsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        textSize = 114f
        isFakeBoldText = true
    }

    private val goalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.parseColor("#CBD5E1")
        textSize = 36f
    }

    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.parseColor("#64A8D8")
        textSize = 27f
    }

    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        val pad = 46f
        val left = (width - size) / 2f + pad
        val top = (height - size) / 2f + pad
        rect.set(left, top, left + size - pad * 2, top + size - pad * 2)

        val cx = width / 2f
        val cy = height / 2f
        val radius = (size - pad * 2) / 2f

        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        val ratio = (displayedSteps / goal.toFloat()).coerceIn(0f, 1f)
        val sweep = ratio * 360f
        val met = displayedSteps >= goal

        if (sweep > 0.5f) {
            outerHaloPaint.color = if (met) Color.parseColor("#3034D399") else Color.parseColor("#3300D2FF")
            canvas.drawArc(rect, -90f, sweep, false, outerHaloPaint)

            progressPaint.shader = if (met) {
                SweepGradient(
                    cx, cy,
                    intArrayOf(Color.parseColor("#10B981"), Color.parseColor("#34D399"), Color.parseColor("#38E8FF"), Color.parseColor("#10B981")),
                    null
                )
            } else {
                SweepGradient(
                    cx, cy,
                    intArrayOf(Color.parseColor("#0077FF"), Color.parseColor("#00D2FF"), Color.parseColor("#38E8FF"), Color.parseColor("#0077FF")),
                    null
                )
            }
            canvas.drawArc(rect, -90f, sweep, false, progressPaint)

            val angleRad = Math.toRadians((-90.0 + sweep))
            val tipX = cx + radius * cos(angleRad).toFloat()
            val tipY = cy + radius * sin(angleRad).toFloat()
            canvas.drawCircle(tipX, tipY, 10f, tipDotPaint)
        }

        topLabelPaint.color = if (met) Color.parseColor("#34D399") else Color.parseColor("#38E8FF")
        val pct = (ratio * 100).toInt()
        val topText = if (met) "✓ Цель выполнена" else "$pct% от цели"

        canvas.drawText(topText, cx, cy - 86f, topLabelPaint)
        canvas.drawText(StepUtils.formatNumber(displayedSteps.toInt()), cx, cy + 32f, stepsPaint)
        canvas.drawText("из ${StepUtils.formatNumber(goal)} шагов", cx, cy + 94f, goalPaint)
        canvas.drawText("✎ нажми, чтобы изменить", cx, cy + 142f, hintPaint)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
