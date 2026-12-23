package net.getportaltv.weather.page

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import net.getportaltv.weather.R

/**
 * Today's temperature through the day as a smooth line, with a dot where it is now and the low and high written at their
 * points on the line. Without hourly values it falls back to a bar from the low to the high with a dot. It only draws what
 * it is given, in whatever units the labels are in.
 */
class TempRangeView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(R.font.inter)
        textSize = 20f * resources.displayMetrics.scaledDensity
        color = 0xFFFFFFFF.toInt()
    }
    private val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = resources.getFont(R.font.inter)
        textSize = 14f * resources.displayMetrics.scaledDensity
        color = 0xFF8A8A9C.toInt()
    }
    private val track = RectF()
    private val line = Path()
    private val fill = Path()

    private var hoursC: List<Double>? = null
    private var lowC = 0.0
    private var highC = 0.0
    private var nowC = 0.0
    private var nowFraction = 0.5
    private var lowLabel = ""
    private var highLabel = ""

    /**
     * [hoursC] is the temperature each hour of the day from midnight, or null if unknown; [nowFraction] is how far through
     * the day it is now (0 to 1), where the dot goes.
     */
    fun set(hoursC: List<Double>?, nowFraction: Double, lowC: Double, highC: Double, nowC: Double, lowLabel: String, highLabel: String) {
        this.hoursC = hoursC?.takeIf { it.size >= 3 }
        this.nowFraction = nowFraction.coerceIn(0.0, 1.0)
        this.lowC = lowC; this.highC = highC; this.nowC = nowC
        this.lowLabel = lowLabel; this.highLabel = highLabel
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wanted = if (hoursC != null) 140f else 56f
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            resolveSize((wanted * d).toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        val hours = hoursC
        if (hours == null) drawBar(canvas) else drawCurve(canvas, hours)
    }

    private fun drawCurve(canvas: Canvas, hours: List<Double>) {
        val padX = 28f * d
        val top = 30f * d
        val bottom = height - 50f * d
        val left = padX
        val right = width - padX
        if (right <= left || bottom <= top) return

        // The scale covers the hourly values and the current temperature, which can sit a little outside them.
        val lo = minOf(hours.min(), nowC)
        val hi = maxOf(hours.max(), nowC)
        val span = (hi - lo).takeIf { it > 0.5 } ?: 1.0
        fun px(f: Double) = left + (right - left) * f.toFloat()
        fun py(c: Double) = bottom - (bottom - top) * ((c - lo) / span).toFloat()
        val n = hours.size
        val xs = FloatArray(n) { px(it.toDouble() / (n - 1)) }
        val ys = FloatArray(n) { py(hours[it]) }

        // A Catmull-Rom spline through the hourly points: smooth, with no flat spots or kinks between hours.
        val m = FloatArray(n)
        m[0] = (ys[1] - ys[0]) / (xs[1] - xs[0])
        m[n - 1] = (ys[n - 1] - ys[n - 2]) / (xs[n - 1] - xs[n - 2])
        for (i in 1 until n - 1) m[i] = (ys[i + 1] - ys[i - 1]) / (xs[i + 1] - xs[i - 1])
        line.reset()
        line.moveTo(xs[0], ys[0])
        for (i in 0 until n - 1) {
            val dx = (xs[i + 1] - xs[i]) / 3f
            line.cubicTo(xs[i] + dx, ys[i] + m[i] * dx, xs[i + 1] - dx, ys[i + 1] - m[i + 1] * dx, xs[i + 1], ys[i + 1])
        }

        // A soft fill under the line, then the line, cool to warm along the day's temperatures.
        fill.set(line)
        fill.lineTo(xs[n - 1], bottom)
        fill.lineTo(xs[0], bottom)
        fill.close()
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, top, 0f, bottom, 0x40FFB45E, 0x066EA8FF, Shader.TileMode.CLAMP)
        canvas.drawPath(fill, paint)
        paint.shader = LinearGradient(0f, top, 0f, bottom, 0xFFFFB45E.toInt(), 0xFF6EA8FF.toInt(), Shader.TileMode.CLAMP)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f * d
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawPath(line, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL

        // Time marks along the bottom.
        axis.textAlign = Paint.Align.CENTER
        val axisY = height - 4f * d
        for ((f, hour) in listOf(0.0 to 0, 0.25 to 6, 0.5 to 12, 0.75 to 18)) {
            axis.textAlign = if (f == 0.0) Paint.Align.LEFT else Paint.Align.CENTER
            canvas.drawText(com.portal.tv.text.Dates.hour(hour), if (f == 0.0) 0f else px(f), axisY, axis)
        }

        // Low and high, written beside their points on the line (the high above it, the low below it).
        val hiI = hours.indices.maxBy { hours[it] }
        val loI = hours.indices.minBy { hours[it] }
        text.textAlign = Paint.Align.CENTER
        text.color = 0xFFFFFFFF.toInt()
        canvas.drawText(highLabel, xs[hiI].coerceIn(padX, width - padX), ys[hiI] - 10f * d, text)
        text.color = 0xFFB0B0C0.toInt()
        canvas.drawText(lowLabel, xs[loI].coerceIn(padX, width - padX), ys[loI] + 8f * d - text.ascent(), text)

        // Where it is now.
        val x = px(nowFraction)
        val y = py(nowC)
        paint.color = 0x55000000
        canvas.drawCircle(x, y + 1f * d, 11f * d, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(x, y, 10f * d, paint)
    }

    private fun drawBar(canvas: Canvas) {
        val w = width.toFloat()
        val labelWidth = maxOf(text.measureText(lowLabel), text.measureText(highLabel))
        val gap = 16f * d
        val left = labelWidth + gap
        val right = w - labelWidth - gap
        if (right <= left) return
        val cy = height / 2f
        val barH = 10f * d

        val baseline = cy - (text.ascent() + text.descent()) / 2f
        text.color = 0xFFB0B0C0.toInt()
        text.textAlign = Paint.Align.LEFT
        canvas.drawText(lowLabel, 0f, baseline, text)
        text.color = 0xFFFFFFFF.toInt()
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText(highLabel, w, baseline, text)

        track.set(left, cy - barH / 2, right, cy + barH / 2)
        paint.shader = LinearGradient(left, 0f, right, 0f, 0xFF6EA8FF.toInt(), 0xFFFFB45E.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(track, barH / 2, barH / 2, paint)
        paint.shader = null

        val span = highC - lowC
        val fraction = if (span <= 0.0) 0.5 else ((nowC - lowC) / span).coerceIn(0.0, 1.0)
        val x = left + (right - left) * fraction.toFloat()
        paint.color = 0x55000000
        canvas.drawCircle(x, cy + 1f * d, 13f * d, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(x, cy, 12f * d, paint)
    }
}
