package com.portal.tv.mymedia

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileInputStream

/**
 * Shows the household's own photos and videos, in a shuffled order, each fading into the next: a photo for a set time, a
 * video to its end. A single one stays up (a video loops). Used for the home screen's background and the screen saver.
 * Black until there is something to show. Everything runs on the main thread except opening the files.
 */
@SuppressLint("ViewConstructor")   // only ever made in code
class MyMediaView(
    context: Context,
    /** Photos drift slowly closer, so the screen saver never leaves the same picture in the same place. */
    private val drifts: Boolean,
    /** How loud videos are, 0 to 1; asked as each one starts and by [applyVolume]. */
    private val volume: () -> Float,
) : FrameLayout(context) {

    /** Runs each time [start] has put something on the screen. */
    var onShown: (() -> Unit)? = null
    /** Runs when none of the items can be shown. */
    var onFailed: (() -> Unit)? = null

    private val texture = TextureView(context)
    /** Hides the change from one video straight to another. */
    private val cover = View(context).apply { setBackgroundColor(Color.BLACK) }
    /** The photo showing (or the last one) and the one that takes its place. */
    private var front = photoView()
    private var back = photoView()
    private var frontItem: MyMedia.Item? = null

    private val surface = MutableStateFlow<Surface?>(null)
    private var player: MediaPlayer? = null
    private var input: FileInputStream? = null
    private var drifting: ObjectAnimator? = null

    private var order: List<MyMedia.Item> = emptyList()
    private var next = 0
    private var job: Job? = null
    private var told = false

    init {
        setBackgroundColor(Color.BLACK)
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        for (view in listOf(texture, cover, back, front)) addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        texture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { surface.value = Surface(st) }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                surface.value = null
                return true
            }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }

    private fun photoView() = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY; alpha = 0f }

    /** Starts, or carries on after [stop] from the item that was showing. */
    fun start(scope: CoroutineScope, items: List<MyMedia.Item>, secondsPerPhoto: Int) {
        stop()
        if (items.toSet() != order.toSet()) { order = items.shuffled(); next = 0 }
        told = false
        job = scope.launch {
            var failures = 0
            while (failures < order.size) {
                val item = order[next % order.size]
                val shown = if (item.isVideo) showVideo(item, loops = order.size == 1) else showPhoto(item)
                if (shown) {
                    failures = 0
                    if (!item.isVideo) { if (order.size == 1) awaitCancellation() else delay(secondsPerPhoto * 1000L) }
                } else {
                    failures++
                    Log.w(TAG, "${item.name} couldn't be shown")
                }
                next = (next + 1) % order.size
            }
            onFailed?.invoke()
        }
    }

    /** Stops the videos and the changing of photos; what is on the screen stays until [start]. */
    fun stop() {
        job?.cancel()
        job = null
        drifting?.pause()
        releasePlayer()
    }

    fun applyVolume() {
        val v = volume()
        runCatching { player?.setVolume(v, v) }
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    private fun tellShown() {
        if (told) return
        told = true
        onShown?.invoke()
    }

    // ---------- Photos ----------

    private suspend fun showPhoto(item: MyMedia.Item): Boolean {
        if (item == frontItem && front.alpha == 1f) {
            drifting?.resume()
            tellShown()
            return true
        }
        val w = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val h = height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val picture = withContext(Dispatchers.IO) { MyMedia.picture(context, item, w, h) } ?: return false
        val incoming = back
        val outgoing = front
        incoming.animate().cancel()
        incoming.alpha = 0f
        incoming.scaleX = 1f
        incoming.scaleY = 1f
        incoming.setImageBitmap(picture)
        incoming.bringToFront()
        front = incoming
        back = outgoing
        frontItem = item
        val leaving = drifting
        if (drifts) drift(incoming)
        incoming.animate().alpha(1f).setDuration(FADE_MS).start()
        tellShown()
        delay(FADE_MS)
        // Set outright too, in case the TV's animations are turned off or this was held up.
        incoming.animate().cancel()
        incoming.alpha = 1f
        leaving?.cancel()
        outgoing.alpha = 0f
        outgoing.setImageDrawable(null)
        releasePlayer()
        return true
    }

    private fun drift(view: View) {
        drifting = ObjectAnimator.ofPropertyValuesHolder(
            view, PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, DRIFT_SCALE), PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, DRIFT_SCALE)
        ).apply {
            duration = DRIFT_MS
            interpolator = LinearInterpolator()
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    // ---------- Videos ----------

    /** Plays [item] and returns at its end; false if it can't be played. With [loops] it plays until cancelled. */
    private suspend fun showVideo(item: MyMedia.Item, loops: Boolean): Boolean {
        val target = withTimeoutOrNull(START_TIMEOUT_MS) { surface.filterNotNull().first() } ?: return false
        if (cover.alpha < 1f) {
            if (front.alpha < 1f) {
                cover.animate().alpha(1f).setDuration(FADE_MS).start()
                delay(FADE_MS)
            }
            cover.animate().cancel()
            cover.alpha = 1f
        }
        releasePlayer()
        val started = CompletableDeferred<Boolean>()
        val ended = CompletableDeferred<Boolean>()
        try {
            val file = FileInputStream(MyMedia.file(context, item)).also { input = it }
            player = MediaPlayer().apply {
                setSurface(target)
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()
                )
                val v = volume()
                setVolume(v, v)
                isLooping = loops
                setOnVideoSizeChangedListener { _, w, h -> fit(w, h) }
                setOnInfoListener { _, what, _ ->
                    if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) started.complete(true)
                    false
                }
                setOnPreparedListener { it.start() }
                setOnCompletionListener { ended.complete(true) }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "Own video error $what/$extra")
                    started.complete(false)
                    ended.complete(false)
                    true
                }
                setDataSource(file.fd)
                prepareAsync()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Own video failed: ${e.message}")
            releasePlayer()
            return false
        }
        if (withTimeoutOrNull(START_TIMEOUT_MS) { started.await() } != true) {
            releasePlayer()
            return false
        }
        cover.animate().alpha(0f).setDuration(FADE_MS).start()
        front.animate().alpha(0f).setDuration(FADE_MS).start()
        tellShown()
        delay(FADE_MS)
        cover.animate().cancel()
        cover.alpha = 0f
        front.animate().cancel()
        front.alpha = 0f
        front.setImageDrawable(null)
        frontItem = null
        drifting?.cancel()
        drifting = null
        return ended.await()
    }

    /** The view stretches a video to its own shape; this undoes that, and then fills the screen or leaves room (see [PhotoFrame]). */
    private fun fit(videoWidth: Int, videoHeight: Int) {
        if (videoWidth <= 0 || videoHeight <= 0 || texture.width == 0 || texture.height == 0) return
        val at = PhotoFrame.place(videoWidth, videoHeight, texture.width, texture.height)
        texture.setTransform(Matrix().apply {
            setScale(at.width / texture.width, at.height / texture.height)
            postTranslate(at.left, at.top)
        })
    }

    private fun releasePlayer() {
        player?.let { runCatching { it.release() } }
        player = null
        runCatching { input?.close() }
        input = null
    }

    private companion object {
        const val TAG = "Portal"
        const val FADE_MS = 1_000L
        const val START_TIMEOUT_MS = 10_000L
        /** How much closer a photo drifts, and how long it takes; it then drifts back. */
        const val DRIFT_SCALE = 1.08f
        const val DRIFT_MS = 40_000L
    }
}
