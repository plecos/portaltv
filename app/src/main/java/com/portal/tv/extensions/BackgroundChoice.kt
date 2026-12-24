package com.portal.tv.extensions

import com.portal.tv.R
import com.portal.tv.text.str

/** The words an extension and Portal use to talk about a home screen background (see docs/EXTENSIONS.md). */
object BackgroundProtocol {
    /** The action Portal binds with; the extension's service answers on a Messenger. */
    const val ACTION = "net.getportaltv.BACKGROUND"

    /** Portal to the extension: draw. [KEY_WIDTH], [KEY_HEIGHT], [KEY_HOST_TOKEN], [KEY_DISPLAY_ID], [KEY_MAX_FPS], [KEY_SCREEN_SAVER]. `replyTo` is set. */
    const val MSG_START = 1
    /** Extension to Portal: ready. Carries [KEY_PACKAGE], the picture to show, and may carry [KEY_OWN_CLOCK]. */
    const val MSG_READY = 2
    /** Portal to the extension: stop and let go of everything. */
    const val MSG_STOP = 3
    /**
     * Portal to the extension: a key was pressed on the remote while this is the screen saver. Carries [KEY_CODE]. Only sent to an
     * extension that declared `screenSaverKeys="true"` on its `<background>`, and only for the keys in [forwards] (up, down, left and right);
     * any other key still wakes the TV, so an extension can never trap someone in the screen saver.
     */
    const val MSG_KEY = 4

    const val KEY_WIDTH = "width"
    const val KEY_HEIGHT = "height"
    const val KEY_HOST_TOKEN = "host_token"
    const val KEY_DISPLAY_ID = "display_id"
    const val KEY_MAX_FPS = "max_fps"
    const val KEY_PACKAGE = "surface_package"
    /** In [MSG_START]: true when the picture is for the screen saver, false for the home screen. */
    const val KEY_SCREEN_SAVER = "screen_saver"
    /**
     * In [MSG_READY]: true when the picture shows the time itself (or the person chose, in the extension, to show none), so the
     * screen saver leaves out its own time and weather. Alerts and greetings still show.
     */
    const val KEY_OWN_CLOCK = "own_clock"
    /** An Android key code (see [android.view.KeyEvent]). */
    const val KEY_CODE = "key_code"

    /** The only keys Portal passes on to an extension during the screen saver: DPAD up (19), down (20), left (21) and right (22). */
    fun forwards(keyCode: Int): Boolean = keyCode in 19..22

    /** Largest picture Portal asks for, in pixels, whatever the screen is. */
    const val MAX_WIDTH = 1920
    const val MAX_HEIGHT = 1080
    /** The most frames a second Portal allows an extension to aim for (an extension picks its own rate, usually 30 or less). It is a request: Portal can't count an extension's frames. */
    const val MAX_FPS = 120
    /** How long Portal waits for an extension to be ready before it gives up and shows its own background. */
    const val READY_TIMEOUT_MS = 5_000L
}

/** What the home screen shows as its background, given what was chosen and what is allowed. */
object BackgroundChoice {

    sealed class Use {
        /** Show [packageName]'s drawing. */
        data class Extension(val packageName: String) : Use()
        /** Show Portal's own background; [reason] says why the extension isn't used. */
        data class Own(val reason: String) : Use()
    }

    const val MODE = "extension"

    /**
     * Decides whether to use an extension's background. [extension] is the one chosen (null if none); [granted] is what it
     * may do right now and [hasService] whether it offers a background that Portal can bind to. A kid profile uses one only if
     * a parent has allowed it for that kid ([kidAllowed]).
     */
    fun resolve(extension: String?, granted: Set<String>, hasService: Boolean, kid: Boolean, kidAllowed: Boolean = false): Use = when {
        kid && !kidAllowed -> Use.Own(str(R.string.parent_hasnt_allowed_extension_background))
        extension == null -> Use.Own(str(R.string.no_extension_chosen))
        Capability.BACKGROUND !in granted -> Use.Own(str(R.string.isnt_allowed_draw_background))
        !hasService -> Use.Own(str(R.string.has_no_background_portal_can_open))
        else -> Use.Extension(extension)
    }

    /** The width and height to ask for: the screen's, but never more than [BackgroundProtocol.MAX_WIDTH] by [BackgroundProtocol.MAX_HEIGHT]. */
    fun size(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return BackgroundProtocol.MAX_WIDTH to BackgroundProtocol.MAX_HEIGHT
        val scale = minOf(1f, BackgroundProtocol.MAX_WIDTH.toFloat() / width, BackgroundProtocol.MAX_HEIGHT.toFloat() / height)
        return maxOf(1, (width * scale).toInt()) to maxOf(1, (height * scale).toInt())
    }
}
