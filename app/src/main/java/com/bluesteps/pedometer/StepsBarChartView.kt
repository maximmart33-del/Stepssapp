package com.bluesteps.pedometer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class StepsBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var values: List<Int> = List(7) { 0 }
        set(value) { field = value; invalidate() }

    var labels: List<String> = listOf("П", "В", "С", "Ч", "П", "С", "В")
        set(value) { field = value; invalidate() }

    var goal: Int = 10000
        set(value) { field = value.coerceAtLeast(1); invalidate() }

    var todayIndex: Int = -1
        set(value) { field = value; invalidate() }

    var onDayClick: ((Int) -> Unit)? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#132035")
    }
    private val trackBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#1E324D")
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dayLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 32f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val valueLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        textSize = 27f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val goalHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 22f
        textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.isEmpty()) return

        val slotW = width.toFloat() / values.size
        val capsuleW = (slotW * 0.56f).coerceIn(36f, 84f)
        val radius = capsuleW / 2f

        val dayY = 34f
        val valY = 78f
        val capsuleTop = 98f
        val capsuleBottom = height - 14f
        val capsuleH = (capsuleBottom - capsuleTop).coerceAtLeast(40f)

        val goalLabel = if (goal >= 1000) "${goal / 1000} тыс." else "$goal"
        val maxScale = maxOf(goal.toFloat(), (values.maxOrNull() ?: 0).toFloat(), 1000f)

        values.forEachIndexed { idx, v ->
            val cx = slotW * idx + slotW / 2f
            val isToday = idx == todayIndex

            dayLabelPaint.color = if (isToday) Color.parseColor("#38E8FF") else Color.parseColor("#94A3B8")
            if (idx < labels.size) {
                canvas.drawText(labels[idx], cx, dayY, dayLabelPaint)
            }

            valueLabelPaint.color = when {
                v >= goal -> Color.parseColor("#34D399")
                isToday -> Color.parseColor("#FFFFFF")
                v > 0 -> Color.parseColor("#CBD5E1")
                else -> Color.parseColor("#64748B")
            }
            canvas.drawText(StepUtils.formatCompact(v.toLong()), cx, valY, valueLabelPaint)

            val trackRect = RectF(cx - capsuleW / 2f, capsuleTop, cx + capsuleW / 2f, capsuleBottom)
            canvas.drawRoundRect(trackRect, radius, radius, trackPaint)
            if (isToday) {
                trackBorderPaint.color = Color.parseColor("#4D00D2FF")
                canvas.drawRoundRect(trackRect, radius, radius, trackBorderPaint)
            }

            if (v > 0) {
                val ratio = (v.toFloat() / maxScale).coerceIn(0f, 1f)
                val fillH = (capsuleH * ratio).coerceAtLeast(capsuleW * 0.7f).coerceAtMost(capsuleH)
                val fillTop = capsuleBottom - fillH
                val fillRect = RectF(cx - capsuleW / 2f, fillTop, cx + capsuleW / 2f, capsuleBottom)

                fillPaint.shader = if (v >= goal) {
                    LinearGradient(
                        0f, fillTop, 0f, capsuleBottom,
                        Color.parseColor("#34D399"), Color.parseColor("#059669"),
                        Shader.TileMode.CLAMP
                    )
                } else {
                    LinearGradient(
                        0f, fillTop, 0f, capsuleBottom,
                        Color.parseColor("#38E8FF"), Color.parseColor("#0077FF"),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(fillRect, radius, radius, fillPaint)
            }

            if (idx == 0) {
                canvas.drawText(goalLabel, cx, capsuleTop + 36f, goalHintPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && values.isNotEmpty()) {
            val slotW = width.toFloat() / values.size
            val idx = (event.x / slotW).toInt().coerceIn(0, values.size - 1)
            onDayClick?.invoke(idx)
            performClick()
            return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
