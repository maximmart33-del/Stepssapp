package com.bluesteps.pedometer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

class MonthDayCircleView(context: Context) : View(context) {

    var dayNumber: Int = 0
        set(value) { field = value; invalidate() }

    var progressRatio: Float = 0f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }

    var goalMet: Boolean = false
        set(value) { field = value; invalidate() }

    var isToday: Boolean = false
        set(value) { field = value; invalidate() }

    var isPlaceholderDot: Boolean = false
        set(value) { field = value; invalidate() }

    private val bgCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A3B54")
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val arcRect = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, w)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f

        if (isPlaceholderDot) {
            canvas.drawCircle(cx, cy, size * 0.08f, dotPaint)
            return
        }

        val radius = size * 0.42f
        bgCirclePaint.color = when {
            goalMet -> Color.parseColor("#1D3B38")
            isToday -> Color.parseColor("#152B47")
            else -> Color.parseColor("#162336")
        }
        canvas.drawCircle(cx, cy, radius, bgCirclePaint)

        val strokeW = size * 0.075f
        ringPaint.strokeWidth = strokeW
        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        if (goalMet) {
            ringPaint.color = Color.parseColor("#34D399")
            canvas.drawArc(arcRect, -90f, 360f, false, ringPaint)
        } else if (progressRatio > 0f) {
            ringPaint.color = Color.parseColor("#00D2FF")
            canvas.drawArc(arcRect, -90f, progressRatio * 360f, false, ringPaint)
        } else if (isToday) {
            ringPaint.color = Color.parseColor("#4D38E8FF")
            canvas.drawArc(arcRect, -90f, 360f, false, ringPaint)
        }

        textPaint.textSize = size * 0.34f
        textPaint.color = when {
            goalMet -> Color.parseColor("#34D399")
            isToday -> Color.parseColor("#38E8FF")
            progressRatio > 0f -> Color.WHITE
            else -> Color.parseColor("#94A3B8")
        }
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(dayNumber.toString(), cx, textY, textPaint)
    }
}
