package com.example.spendly.presentation.voice

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.example.spendly.utils.ThemeColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Dải cột âm lượng khi đang nghe (như frame "Ghi giọng nói - Đang nghe" trong Figma).
 * Mỗi lần SpeechRecognizer báo âm lượng (onRmsChanged) thì đẩy một mức mới vào bên phải,
 * các mức cũ trôi sang trái. Cột giữa cao hơn cột hai bên để dải sóng có dáng tròn.
 */
class VoiceWaveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val levels = FloatArray(BAR_COUNT) { IDLE_LEVEL }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ThemeColors.primary(context) }
    private val bar = RectF()

    /** [rmsDb] là giá trị từ onRmsChanged, thường trong khoảng -2..10 dB. */
    fun push(rmsDb: Float) {
        val level = ((rmsDb - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(IDLE_LEVEL, 1f)
        System.arraycopy(levels, 1, levels, 0, BAR_COUNT - 1)
        levels[BAR_COUNT - 1] = level
        invalidate()
    }

    fun reset() {
        levels.fill(IDLE_LEVEL)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        if (w <= 0 || h <= 0) return
        val slot = w.toFloat() / BAR_COUNT
        val barWidth = slot * 0.5f
        val radius = barWidth / 2f
        val centerY = paddingTop + h / 2f
        for (i in 0 until BAR_COUNT) {
            // Dáng vòm: 45% ở hai đầu, 100% ở giữa.
            val shape = 0.45f + 0.55f * sin(PI * (i + 0.5) / BAR_COUNT).toFloat()
            val barHeight = (h * levels[i] * shape).coerceAtLeast(barWidth)
            val left = paddingLeft + i * slot + (slot - barWidth) / 2f
            bar.set(left, centerY - barHeight / 2f, left + barWidth, centerY + barHeight / 2f)
            canvas.drawRoundRect(bar, radius, radius, paint)
        }
    }

    private companion object {
        const val BAR_COUNT = 24
        const val IDLE_LEVEL = 0.12f
        const val MIN_DB = -2f
        const val MAX_DB = 10f
    }
}
