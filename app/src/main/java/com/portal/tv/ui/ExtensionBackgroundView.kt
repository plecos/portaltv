package com.portal.tv.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.util.Log
import android.view.SurfaceControlViewHost
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import com.portal.tv.R
import com.portal.tv.extensions.BackgroundChoice
import com.portal.tv.extensions.BackgroundProtocol
import com.portal.tv.extensions.ExtensionRegistry
import com.portal.tv.text.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shows a background that an extension draws. The extension draws in its own process (it makes a SurfaceControlViewHost
 * and sends Portal the picture), so none of its code runs inside Portal; this view only displays what comes back. It is
 * behind the home screen's other views, can't take the remote or a touch, and is plain black until the first picture
 * arrives. If the extension doesn't answer in time, goes away, or is no longer allowed, [onFailed] runs once and Portal
 * puts its own background back. [followsProfile] is true for the home screen's background, which a kid profile may only use
 * if a parent allowed it; the screen saver belongs to the TV, so it passes false and whoever is signed in makes no difference.
 */
class ExtensionBackgroundView(context: Context, private val followsProfile: Boolean = true) : FrameLayout(context) {

    private val surface = SurfaceView(context)
    private val handler = Handler(Looper.getMainLooper())
    private var connection: ServiceConnection? = null
    private var service: Messenger? = null
    private var shown: SurfaceControlViewHost.SurfacePackage? = null
    private var running = false
    /** Whether the extension asked for direction presses (and Portal found it still allowed to draw). */
    private var acceptsKeys = false

    /** Whether the picture showing has a clock of its own, so the screen saver should leave out Portal's. */
    var hasOwnClock = false
        private set

    /** Runs when the first picture from the extension is showing. */
    var onReady: (() -> Unit)? = null
    /** Runs, once per [start], when the extension can't be used. */
    var onFailed: ((String) -> Unit)? = null

    private val timeout = Runnable { fail(str(R.string.didnt_answer_in_time)) }

    init {
        // Black until there is something to show; the extension's surface then cuts through it.
        setBackgroundColor(Color.BLACK)
        // Never in the way: not focusable and not clickable.
        isFocusable = false
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        surface.isFocusable = false
        surface.isClickable = false
        surface.visibility = View.INVISIBLE
        addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** Asks [packageName] to draw. Safe to call again after [stop]. [scope] is for the check that it is still allowed. */
    fun start(packageName: String, scope: CoroutineScope) {
        if (running) return
        running = true
        handler.postDelayed(timeout, BackgroundProtocol.READY_TIMEOUT_MS)
        scope.launch {
            // Checked again now: still installed, still signed by who was allowed, still allowed to draw.
            val ext = withContext(Dispatchers.IO) { ExtensionRegistry.find(context, packageName) }
            // A kid profile uses it only if a parent turned it on for that kid.
            val profile = if (followsProfile) com.portal.tv.repo.ProfileManager.getActive(context) else null
            val kid = profile?.isKids == true
            val kidAllowed = kid && profile != null && com.portal.tv.settings.BackgroundSettings.kidCanPickExtension(context, profile.id)
            val use = BackgroundChoice.resolve(packageName, ext?.granted.orEmpty(), ext?.backgroundService != null, kid = kid, kidAllowed = kidAllowed)
            val serviceName = ext?.backgroundService
            acceptsKeys = ext?.backgroundKeys == true
            if (!running) return@launch
            if (use !is BackgroundChoice.Use.Extension || serviceName == null) { fail((use as? BackgroundChoice.Use.Own)?.reason ?: str(R.string.cant_used_2)); return@launch }
            bind(packageName, serviceName)
        }
    }

    private fun bind(packageName: String, serviceName: String) {
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                service = Messenger(binder)
                begin()
            }
            override fun onServiceDisconnected(name: ComponentName) = fail(str(R.string.stopped))
            override fun onBindingDied(name: ComponentName) = fail(str(R.string.stopped))
            override fun onNullBinding(name: ComponentName) = fail(str(R.string.didnt_offer_background))
        }
        connection = conn
        val bound = runCatching {
            context.bindService(Intent(BackgroundProtocol.ACTION).setComponent(ComponentName(packageName, serviceName)), conn, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
        if (!bound) fail(str(R.string.portal_couldnt_connect))
    }

    /** Sends the size, the display and the token the extension needs to draw into this view's surface. */
    private fun begin() {
        val messenger = service ?: return
        // The token exists once the view is on a window; wait for the first layout if it isn't yet.
        if (!isAttachedToWindow || width == 0) { post { if (running && service != null) begin() }; return }
        val (w, h) = BackgroundChoice.size(width, height)
        val replies = Messenger(object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                if (msg.what != BackgroundProtocol.MSG_READY || !running || shown != null) return
                val pkg = msg.data?.getParcelable(BackgroundProtocol.KEY_PACKAGE, SurfaceControlViewHost.SurfacePackage::class.java)
                    ?: return fail(str(R.string.sent_nothing_show))
                shown = pkg
                hasOwnClock = !followsProfile && msg.data.getBoolean(BackgroundProtocol.KEY_OWN_CLOCK, false)
                surface.setChildSurfacePackage(pkg)
                surface.visibility = View.VISIBLE
                handler.removeCallbacks(timeout)
                onReady?.invoke()
            }
        })
        val message = Message.obtain(null, BackgroundProtocol.MSG_START).apply {
            replyTo = replies
            data = Bundle().apply {
                putInt(BackgroundProtocol.KEY_WIDTH, w)
                putInt(BackgroundProtocol.KEY_HEIGHT, h)
                putBinder(BackgroundProtocol.KEY_HOST_TOKEN, surface.hostToken)
                putInt(BackgroundProtocol.KEY_DISPLAY_ID, display?.displayId ?: 0)
                putInt(BackgroundProtocol.KEY_MAX_FPS, BackgroundProtocol.MAX_FPS)
                // The screen saver is the one that doesn't follow the profile.
                putBoolean(BackgroundProtocol.KEY_SCREEN_SAVER, !followsProfile)
            }
        }
        runCatching { messenger.send(message) }.onFailure { fail(str(R.string.portal_couldnt_reach)) }
    }

    /**
     * Passes a remote key to the extension if it asked for it, is showing a picture, and the key is one Portal forwards (a
     * direction). Returns whether it was passed on; if not, the caller treats the key as it always did (it wakes the TV).
     */
    fun sendKey(keyCode: Int): Boolean {
        val messenger = service ?: return false
        if (!running || shown == null || !acceptsKeys || !BackgroundProtocol.forwards(keyCode)) return false
        val message = Message.obtain(null, BackgroundProtocol.MSG_KEY).apply { data = Bundle().apply { putInt(BackgroundProtocol.KEY_CODE, keyCode) } }
        return runCatching { messenger.send(message) }.isSuccess
    }

    private fun fail(reason: String) {
        if (!running) return
        Log.w("Portal", "Extension background failed: $reason")
        stop()
        onFailed?.invoke(reason)
    }

    /** Lets go of the extension and what it drew. The view stays, black, and can be started again. */
    fun stop() {
        running = false
        handler.removeCallbacks(timeout)
        runCatching { service?.send(Message.obtain(null, BackgroundProtocol.MSG_STOP)) }
        service = null
        acceptsKeys = false
        hasOwnClock = false
        connection?.let { runCatching { context.unbindService(it) } }
        connection = null
        shown?.let { runCatching { it.release() } }
        shown = null
        surface.visibility = View.INVISIBLE
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }
}
