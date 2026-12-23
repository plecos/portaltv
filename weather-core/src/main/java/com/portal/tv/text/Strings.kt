package com.portal.tv.text

import android.content.Context

/**
 * The words on screen, looked up by resource id in the TV's language. Portal and its weather extension make most of their screens
 * in code, and much of the wording comes from plain objects with no [Context] at hand, so the app's own is kept here once, when
 * the process starts ([use]). Android keeps an application's resources in step with the TV's language, so a phrase is always
 * looked up when it is needed and never kept: a `val` holding one would stay in the old language after a change.
 *
 * Only text for people goes through here. What Portal sends to the AI model, logs, or tells an extension's author stays English.
 */
object Strings {

    /** Where the words come from: Android's resources on a TV, the strings.xml files themselves in a unit test. */
    interface Source {
        fun text(id: Int, args: Array<out Any?>): String
        fun plural(id: Int, count: Int, args: Array<out Any?>): String
    }

    @Volatile
    private var source: Source? = null

    /** Call from `Application.attachBaseContext`, which runs before any of the app's providers, services or screens. */
    fun use(app: Context) = use(object : Source {
        override fun text(id: Int, args: Array<out Any?>): String =
            if (args.isEmpty()) app.resources.getString(id) else app.resources.getString(id, *args)

        override fun plural(id: Int, count: Int, args: Array<out Any?>): String =
            app.resources.getQuantityString(id, count, *args)
    })

    fun use(source: Source) { this.source = source }

    internal fun source(): Source = checkNotNull(source) { "Strings.use wasn't called before the first phrase was needed" }
}

/** The phrase [id] in the TV's language, with [args] in its places. */
fun str(id: Int, vararg args: Any?): String = Strings.source().text(id, args)

/** The form of the phrase [id] that goes with [count] ("1 video", "3 videos"), with [args] in its places. */
fun strCount(id: Int, count: Int, vararg args: Any?): String = Strings.source().plural(id, count, args)
