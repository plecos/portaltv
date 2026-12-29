package com.portal.tv.text

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

class ClockTextTest {

    private val evening: Date = GregorianCalendar(2026, Calendar.DECEMBER, 29, 19, 5, 9).time

    @Test
    fun withoutSecondsItIsTheOriginalClock() {
        assertEquals("7:05 PM", ClockText.format(evening, Locale.US, seconds = false, amPm = true))
        assertEquals("7:05", ClockText.format(evening, Locale.US, seconds = false, amPm = false))
    }

    @Test
    fun secondsComeBeforeAmOrPm() {
        assertEquals("7:05:09 PM", ClockText.format(evening, Locale.US, seconds = true, amPm = true))
        assertEquals("7:05:09", ClockText.format(evening, Locale.US, seconds = true, amPm = false))
    }

    @Test
    fun theNextTickIsWhenTheSecondChanges() {
        assertEquals(1000L, ClockText.untilNextSecond(5_000L))
        assertEquals(750L, ClockText.untilNextSecond(5_250L))
        assertEquals(1L, ClockText.untilNextSecond(5_999L))
    }
}
