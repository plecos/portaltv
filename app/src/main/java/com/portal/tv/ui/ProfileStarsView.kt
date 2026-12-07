package com.portal.tv.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The stars over [ProfileBackdropView]: they stream slowly out of the middle of the logo's ring, whose centre is below
 * the bottom of the screen ([ProfileBackdropView.RING_CENTER_Y]), as if the screen were drifting through it. Each one
 * fades in as it leaves the disc, grows a little and speeds up as it comes nearer, and twinkles; when it has gone off
 * the screen a new one starts from the disc. It only animates while it is on screen, and each frame is a few hundred
 * circles, so it is cheap. Set [animated] to false for a still scatter of the same stars.
 */
class ProfileStarsView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    /** Whether the stars move. Off, they are drawn once. */
    var animated = true
        set(value) {
            field = value
            updateRunning()
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var running = false
    private var lastFrame = 0L
    private var time = 0f

    /**
     * A star's place is its direction from the ring's centre and its distance from it ([r]), as a fraction of the
     * screen's height.
     */
    private class Star(
        var angle: Float, var r: Float, val size: Float, val alpha: Int, val sparkle: Boolean,
        val phase: Float, val twinkle: Float
    )

    private val random = Random(23)

    /** A new star. At the start they are spread over the whole sky; later ones begin inside the disc. */
    private fun spawn(index: Int, spread: Boolean) = Star(
        // Only the directions that cross the screen, which is above the centre: up, and out to either side.
        angle = (-PI + EDGE + random.nextDouble() * (PI - 2 * EDGE)).toFloat(),
        // Spread so that, flowing at a speed that grows with distance, the sky stays evenly filled.
        r = if (spread) (exp(random.nextDouble() * ln((FARTHEST + NEAR) / NEAR)) * NEAR - NEAR).toFloat()
            else (random.nextFloat() * BORN).toFloat(),
        size = 0.7f + random.nextFloat() * 1.3f,
        alpha = 70 + random.nextInt(170),
        sparkle = index % 25 == 0,
        phase = random.nextFloat(),
        twinkle = 0.10f + random.nextFloat() * 0.30f
    )

    private val stars = MutableList(380) { spawn(it, spread = true) }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateRunning()
    }

    override fun onDetachedFromWindow() {
        running = false
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateRunning()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateRunning()
    }

    /** A dialog (the PIN pad, say) takes the focus: the stars hold still so the screen can answer the remote quickly. */
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        updateRunning()
    }

    private fun updateRunning() {
        val now = animated && isAttachedToWindow && isShown && windowVisibility == VISIBLE && hasWindowFocus()
        if (now && !running) {
            lastFrame = 0L   // don't count the time spent still as one big step
            postInvalidateOnAnimation()
        }
        running = now
    }

    /** Moves every star outward; the farther out, the faster, which gives the sense of depth. */
    private fun step(dt: Float) {
        time += dt
        for (i in stars.indices) {
            val star = stars[i]
            star.r += FLOW * (star.r + NEAR) * dt
            if (star.r > FARTHEST) stars[i] = spawn(i, spread = false)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        if (running) {
            val now = System.nanoTime()
            if (lastFrame != 0L) step(min((now - lastFrame) / 1e9f, 0.1f))
            lastFrame = now
        }

        val ox = w / 2f
        val oy = h * ProfileBackdropView.RING_CENTER_Y
        val farthest = hypot(ox, oy) / h
        for (star in stars) {
            val cx = ox + cos(star.angle) * star.r * h
            val cy = oy + sin(star.angle) * star.r * h
            if (cx < -8 || cx > w + 8 || cy < -8 || cy > h + 8) continue

            // Fades in as it comes out of the disc, and is a little bigger and brighter nearer the edges.
            val emerge = ((star.r - BORN) / (FADE_IN - BORN)).coerceIn(0f, 1f)
            val travel = (star.r / farthest).coerceIn(0f, 1f)
            val twinkle = if (animated) 0.6f + 0.4f * sin(2f * PI.toFloat() * (time * star.twinkle + star.phase)) else 1f
            val alpha = star.alpha * twinkle * emerge * (0.7f + 0.3f * travel)
            paint.color = Color.argb(alpha.toInt().coerceIn(0, 255), 255, 250, 235)
            val size = star.size * density * (0.6f + 0.6f * travel)
            if (star.sparkle) {
                val long = size * 3.4f * (0.75f + 0.25f * twinkle)
                val short = size * 0.55f
                path.reset()
                path.moveTo(cx, cy - long)
                path.quadTo(cx + short, cy - short, cx + long, cy)
                path.quadTo(cx + short, cy + short, cx, cy + long)
                path.quadTo(cx - short, cy + short, cx - long, cy)
                path.quadTo(cx - short, cy - short, cx, cy - long)
                canvas.drawPath(path, paint)
            } else {
                canvas.drawCircle(cx, cy, size, paint)
            }
        }
        if (running) postInvalidateOnAnimation()
    }

    private companion object {
        /** How fast the stars flow out: a fraction of their distance (plus [NEAR]) each second. */
        const val FLOW = 0.025f
        /** Keeps the stars near the centre moving too, as a fraction of the screen's height. */
        const val NEAR = 0.3f
        /** New stars start within this distance of the centre, inside the disc and out of sight. */
        const val BORN = 0.35f
        /** And are fully bright by this distance, a little inside the ring (its radius is 0.78 of the height). */
        const val FADE_IN = 0.7f
        /** Past this the star is off every screen shape a TV has, and starts again. */
        const val FARTHEST = 1.8f
        /** Directions this close to straight sideways never cross the screen, so no star is wasted on them. */
        const val EDGE = 0.2
    }
}
