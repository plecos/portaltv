package com.portal.tv.text

import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The time as the home screen and the screen saver show it, with or without seconds. */
object ClockText {

    /** Digits that are all as wide as each other, so the time doesn't twitch sideways every second. */
    private const val EVEN_DIGITS = "tnum"

    /** "7:05 PM", or "7:05:09 PM" with [seconds]; without the AM or PM when [amPm] is false. */
    fun format(time: Date, locale: Locale, seconds: Boolean, amPm: Boolean): String =
        SimpleDateFormat((if (seconds) "h:mm:ss" else "h:mm") + (if (amPm) " a" else ""), locale).format(time)

    /**
     * How long to wait from [now] (milliseconds since 1970) for the next second to begin. Waiting a flat second instead
     * falls a little further behind each time, until the clock jumps over a second.
     */
    fun untilNextSecond(now: Long): Long = 1000 - Math.floorMod(now, 1000L)

    /** Evens out the digits of [view] while it shows [seconds]. */
    fun style(view: TextView, seconds: Boolean) {
        view.fontFeatureSettings = if (seconds) EVEN_DIGITS else null
    }
}
