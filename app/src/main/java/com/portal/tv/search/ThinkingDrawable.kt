package com.portal.tv.search

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.sin

/**
 * Three dots that rise and brighten one after another: the wait indicator shown beside "Thinking" and the other
 * working labels while the AI hasn't answered yet. Runs from [start] until [stop]; the view showing it redraws it each
 * frame (see SearchDialogFragment.startDots), since a TextView doesn't reliably redraw a compound drawable on its own.
 */
class ThinkingDrawable(private val sizePx: Int, color: Int) : Drawable(), Animatable {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private var running = false
    private var startedAt = 0L

    override fun getIntrinsicWidth() = (sizePx * 2.2f).toInt()
    override fun getIntrinsicHeight() = sizePx

    override fun draw(canvas: Canvas) {
        val b = bounds
        val radius = b.height() * 0.2f
        val gap = (b.width() - 6 * radius) / 2f
        val t = if (running) (SystemClock.uptimeMillis() - startedAt) / PERIOD_MS.toFloat() else 0f
        for (i in 0 until 3) {
            // Each dot's wave trails the one before by a sixth of the cycle.
            val wave = ((sin(2 * PI * (t - i / 6f)) + 1) / 2).toFloat()   // 0..1
            paint.alpha = (90 + 165 * wave).toInt()
            val cx = b.left + radius + i * (2 * radius + gap)
            val cy = b.exactCenterY() + radius * 0.9f - wave * radius * 1.8f
            canvas.drawCircle(cx, cy, radius * (0.85f + 0.25f * wave), paint)
        }
    }

    override fun start() {
        if (running) return
        running = true
        startedAt = SystemClock.uptimeMillis()
    }

    override fun stop() {
        running = false
    }

    override fun isRunning() = running

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    private companion object {
        const val PERIOD_MS = 1_100L
    }
}
