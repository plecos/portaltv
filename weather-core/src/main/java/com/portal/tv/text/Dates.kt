package com.portal.tv.text

import net.getportaltv.weather.core.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Dates and times in the language the words around them are in, each in that language's own order ("Nov 26", "26 de nov"). */
object Dates {

    /**
     * The locale to write dates in: the TV's, or US English on a TV set to a language Portal has no words in, so a French month
     * doesn't end up in an English sentence.
     */
    fun locale(): Locale = Locale.getDefault().takeIf { it.language == str(R.string.core_language) } ?: Locale.US

    /** The language to ask the AI to answer in, by its English name; null for English, which it answers in unasked. */
    fun answerLanguage(): String? = str(R.string.core_ai_language).ifEmpty { null }

    /** "Nov 26" */
    fun short(month: Int, day: Int): String =
        // A leap year, so that a February 29 birthday can be written.
        LocalDate.of(2024, month, day.coerceIn(1, Month.of(month).maxLength())).format(pattern(R.string.core_date_short, locale()))

    /** "Thu, Nov 26" */
    fun withWeekday(date: LocalDate, locale: Locale = locale()): String = date.format(pattern(R.string.core_date_weekday, locale))

    /** "November" */
    fun month(month: Int): String = Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, locale())

    /** "Thursday" */
    fun weekday(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL_STANDALONE, locale())

    /** "AM" or "PM" for an hour from 0 to 23 (24 is midnight again). */
    fun amPm(hour: Int): String = str(if (hour % 24 < 12) R.string.core_am else R.string.core_pm)

    /** An hour of the day as it is said: 0 is "12 AM", 15 is "3 PM". */
    fun hour(hour: Int): String = str(R.string.core_hour, if (hour % 12 == 0) 12 else hour % 12, amPm(hour))

    /** [hour] as it follows "from" or "around", where some languages want an article that agrees with it ("la 1", "las 3"). */
    fun atHour(hour: Int): String = str(if (hour % 12 == 1) R.string.core_at_hour_one else R.string.core_at_hour, hour(hour))

    private fun pattern(id: Int, locale: Locale) = DateTimeFormatter.ofPattern(str(id), locale)
}
