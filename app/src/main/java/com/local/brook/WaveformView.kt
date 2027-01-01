package com.local.brook

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Sleek Obsidian/Emerald live audio equalizer bar view driven by real microphone RMS levels.
 */
class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var barCount: Int = 5
        set(value) {
            field = max(3, value)
            levels = FloatArray(field) { 0.14f }
            invalidate()
        }

    private var levels = FloatArray(barCount) { 0.14f }
    private var phase = 0f
    private val rect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.sky_blue)
        style = Paint.Style.FILL
    }

    fun setBarColor(colorInt: Int) {
        paint.color = colorInt
        invalidate()
    }

    fun pushLevel(rms: Float) {
        val clamped = max(0f, min(1f, rms))
        phase += 0.65f
        for (i in 0 until barCount) {
            val centerBias = 1f - (kotlin.math.abs(i - (barCount - 1) / 2f) / max(1f, barCount / 2f)) * 0.28f
            val wave = 0.65f + 0.35f * sin(phase + i * 1.25f)
            val target = max(0.22f, min(1f, (0.22f + clamped * 0.95f) * centerBias * wave))
            levels[i] = levels[i] * 0.35f + target * 0.65f
        }
        postInvalidateOnAnimation()
    }

    fun reset() {
        for (i in 0 until barCount) levels[i] = 0.14f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val gap = w / (barCount * 2.4f)
        val barWidth = (w - gap * (barCount - 1)) / barCount
        val radius = barWidth / 2f

        for (i in 0 until barCount) {
            val barH = max(barWidth, h * levels[i])
            val left = i * (barWidth + gap)
            val top = (h - barH) / 2f
            rect.set(left, top, left + barWidth, top + barH)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }
}
