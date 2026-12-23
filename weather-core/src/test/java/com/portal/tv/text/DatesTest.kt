package com.portal.tv.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

class DatesTest {

    init { TestStrings.use() }

    private val day = LocalDate.of(2026, 11, 7)

    @Test
    fun englishDatesAndTimes() {
        assertEquals("Nov 7", Dates.short(11, 7))
        assertEquals("Sat, Nov 7", Dates.withWeekday(day))
        assertEquals("November", Dates.month(11))
        assertEquals("Thursday", Dates.weekday(DayOfWeek.THURSDAY))
        assertEquals("12 AM", Dates.hour(0))
        assertEquals("3 PM", Dates.atHour(15))
        assertNull(Dates.answerLanguage())
    }

    @Test
    fun spanishDatesAndTimes() = TestStrings.inSpanish {
        assertEquals("7 de nov", Dates.short(11, 7))
        assertEquals("sáb 7 de nov", Dates.withWeekday(day))
        assertEquals("noviembre", Dates.month(11))
        assertEquals("jueves", Dates.weekday(DayOfWeek.THURSDAY))
        assertEquals("12 a.m.", Dates.hour(0))
        assertEquals("la 1 p.m.", Dates.atHour(13))
        assertEquals("las 3 p.m.", Dates.atHour(15))
        assertEquals("Latin American Spanish", Dates.answerLanguage())
    }

    @Test
    fun aTvInALanguagePortalHasNoWordsInGetsEnglishDates() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try { assertEquals("Sat, Nov 7", Dates.withWeekday(day)) } finally { Locale.setDefault(before) }
    }

    @Test
    fun aLeapDayBirthdayCanBeWritten() = assertEquals("Feb 29", Dates.short(2, 29))
}
