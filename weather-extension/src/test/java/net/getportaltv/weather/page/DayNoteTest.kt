package net.getportaltv.weather.page

import com.portal.tv.text.TestStrings
import com.portal.tv.weather.WeatherDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DayNoteTest {

    init { TestStrings.use() }

    private fun day(
        code: Int = 3, rain: Int = 0, mm: Double? = 0.0, wind: Double? = 10.0, snow: Double? = 0.0, uv: Double? = 2.0,
        peak: Int? = null
    ) = WeatherDay(
        date = LocalDate.of(2026, 11, 1), code = code, highC = 12.0, lowC = 4.0, rainChance = rain,
        uvMax = uv, precipMm = mm, windMaxKmh = wind, snowCm = snow, rainPeakHour = peak
    )

    @Test fun `a likely wet day says when the chance peaks`() {
        val d = day(code = 61, rain = 83, mm = 4.0, peak = 22)
        assertEquals("83% chance of light rain around 10 PM, about 0.16 in", DayNote.precipitation(d, "light rain", false))
        assertEquals("12 AM", DayNote.hourLabel(0))
        assertEquals("12 PM", DayNote.hourLabel(12))
        assertEquals("9 AM", DayNote.hourLabel(9))
    }

    @Test fun `a time is left off when the chance is low or the hour unknown`() {
        assertEquals("20% chance of light rain, about 0.16 in",
            DayNote.precipitation(day(code = 61, rain = 20, mm = 4.0, peak = 22), "light rain", false))
        assertEquals("83% chance of light rain, about 0.16 in",
            DayNote.precipitation(day(code = 61, rain = 83, mm = 4.0, peak = null), "light rain", false))
    }

    @Test fun `a dry day has no precipitation sentence, whatever the chance`() {
        assertNull(DayNote.precipitation(day(code = 3, rain = 40, mm = 0.5), "overcast", true))
        assertNull(DayNote.precipitation(day(code = 45, rain = 11), "fog", false))
    }

    @Test fun `rain says the chance and the amount in the viewer's units`() {
        val d = day(code = 61, rain = 70, mm = 6.35)
        assertEquals("70% chance of light rain, about 6.4 mm", DayNote.precipitation(d, "light rain", true))
        assertEquals("70% chance of light rain, about 0.25 in", DayNote.precipitation(d, "light rain", false))
        assertEquals("90% chance of rain, about 18 mm", DayNote.precipitation(day(code = 63, rain = 90, mm = 18.3), "rain", true))
        assertEquals("90% chance of rain, about 1.1 in", DayNote.precipitation(day(code = 63, rain = 90, mm = 28.0), "rain", false))
    }

    @Test fun `a trace of rain gives no amount`() {
        assertEquals("53% chance of drizzle", DayNote.precipitation(day(code = 51, rain = 53, mm = 0.1), "drizzle", true))
        assertEquals("53% chance of drizzle", DayNote.precipitation(day(code = 51, rain = 53, mm = null), "drizzle", false))
    }

    @Test fun `snow uses the snowfall, not the water`() {
        val d = day(code = 73, rain = 80, mm = 9.0, snow = 5.08)
        assertEquals("80% chance of snow, about 5.1 cm", DayNote.precipitation(d, "snow", true))
        assertEquals("80% chance of snow, about 2.0 in", DayNote.precipitation(d, "snow", false))
        assertEquals("80% chance of snow", DayNote.precipitation(day(code = 71, rain = 80, snow = 0.1), "snow", true))
    }

    @Test fun `a wet day with no chance says only what falls`() {
        assertEquals("Drizzle", DayNote.precipitation(day(code = 51, rain = 0, mm = 0.0), "drizzle", true))
    }

    @Test fun `only wet weather codes count as precipitation`() {
        listOf(51, 55, 61, 65, 67, 71, 75, 77, 80, 82, 85, 86, 95, 99).forEach { assertEquals(it.toString(), true, DayNote.wet(it)) }
        listOf(0, 1, 2, 3, 45, 48).forEach { assertEquals(it.toString(), false, DayNote.wet(it)) }
    }

    @Test fun `a plain day has no note`() {
        assertNull(DayNote.of(day(), metric = true))
        assertNull(DayNote.of(day(code = 63, rain = 90, mm = 20.0), metric = true))
    }

    @Test fun `wind then sun give a note`() {
        assertEquals("Wind 40 km/h", DayNote.of(day(wind = 40.0, uv = 9.0), metric = true))
        assertEquals("Wind 25 mph", DayNote.of(day(wind = 40.0), metric = false))
        assertEquals("UV 7", DayNote.of(day(uv = 6.6), metric = true))
    }

    @Test fun `missing values are ignored`() {
        assertNull(DayNote.of(day(mm = null, wind = null, snow = null, uv = null), metric = true))
    }

    // ---- the day summary, from the hours that are wet ----

    private fun hours(vararg h: Int) = h.fold(0) { m, x -> m or (1 shl x) }

    private fun wetDay(mask: Int?, code: Int = 61, rain: Int = 60, mm: Double? = 0.0, peak: Int? = null, sky: Int? = 3) =
        day(code = code, rain = rain, mm = mm, peak = peak).copy(wetHours = mask, skyCode = sky)

    @Test fun `a dry day says only its sky, however small the daily chance`() {
        // The case of a 17% chance of drizzle in one hour: no hour reaches 30%, so there is nothing to warn about.
        val d = wetDay(mask = 0, code = 51, rain = 17, sky = 3)
        assertEquals("Overcast", DayNote.summary(d, "Overcast", "drizzle", true))
    }

    @Test fun `a shower of an hour or two is called brief and says when`() {
        val d = wetDay(mask = hours(15), code = 51, rain = 40, peak = 15)
        assertEquals("Overcast, with brief drizzle around 3 PM", DayNote.summary(d, "Overcast", "drizzle", true))
        val two = wetDay(mask = hours(15, 16), code = 80, rain = 50, peak = 16)
        assertEquals("Mostly clear, with brief showers around 4 PM", DayNote.summary(two, "Mostly clear", "showers", true))
    }

    @Test fun `one wet stretch says from when to when with the chance and amount`() {
        val d = wetDay(mask = hours(14, 15, 16, 17, 18, 19), rain = 64, mm = 7.3, peak = 17)
        assertEquals("64% chance of light rain, 2 to 8 PM, about 7.3 mm", DayNote.summary(d, "Overcast", "light rain", true))
    }

    @Test fun `a stretch across noon or midnight names both ends`() {
        assertEquals("70% chance of rain, 11 AM to 3 PM",
            DayNote.summary(wetDay(mask = hours(11, 12, 13, 14), rain = 70, code = 63), "Overcast", "rain", true))
        assertEquals("80% chance of rain, 9 PM to midnight",
            DayNote.summary(wetDay(mask = hours(21, 22, 23), rain = 80, code = 63), "Overcast", "rain", true))
        assertEquals("80% chance of rain, midnight to 3 AM",
            DayNote.summary(wetDay(mask = hours(0, 1, 2), rain = 80, code = 63), "Overcast", "rain", true))
    }

    @Test fun `rain on and off names the longest stretch`() {
        val d = wetDay(mask = hours(1, 2, 9, 10, 11, 12, 20), rain = 60)
        assertEquals("Rain on and off, mostly 9 AM to 1 PM", DayNote.summary(d, "Overcast", "rain", true))
        val scattered = wetDay(mask = hours(1, 5, 9, 13), rain = 60)
        assertEquals("Rain on and off", DayNote.summary(scattered, "Overcast", "rain", true))
    }

    @Test fun `rain for most of the day says so`() {
        val d = wetDay(mask = (1 shl 20) - 1, rain = 95, mm = 12.0)
        assertEquals("Light rain most of the day, about 12 mm", DayNote.summary(d, "Overcast", "light rain", true))
    }

    @Test fun `a late storm after a dry day is a stretch, not the whole day`() {
        val d = wetDay(mask = hours(21, 22, 23), code = 95, rain = 85, peak = 22, sky = 1)
        assertEquals("85% chance of thunderstorm, 9 PM to midnight", DayNote.summary(d, "Mainly clear", "thunderstorm", true))
        assertEquals(1, DayNote.iconCode(d))
    }

    @Test fun `the icon shows the weather itself once the day is wet for a good part of it`() {
        assertEquals(3, DayNote.iconCode(wetDay(mask = hours(15), sky = 3)))
        assertEquals(61, DayNote.iconCode(wetDay(mask = hours(14, 15, 16, 17), sky = 3)))
        assertEquals(61, DayNote.iconCode(wetDay(mask = hours(14, 15), sky = null)))
        assertEquals(61, DayNote.iconCode(wetDay(mask = null, sky = 3)))
    }

    @Test fun `a source that gives no wet hours keeps the older sentence`() {
        val d = wetDay(mask = null, code = 61, rain = 83, mm = 4.0, peak = 22)
        assertEquals("83% chance of light rain around 10 PM, about 0.16 in", DayNote.summary(d, "Overcast", "light rain", false))
        assertEquals("Overcast", DayNote.summary(wetDay(mask = null, code = 3, rain = 5), "Overcast", "rain", false))
    }

    // ---- snow, and days with both rain and snow ----

    @Test fun `a snow day says snow, with the amount in centimetres or inches`() {
        val d = wetDay(mask = hours(14, 15, 16, 17, 18, 19), code = 73, rain = 70).copy(snowCm = 5.0, precipMm = 4.0)
        assertEquals("70% chance of snow, 2 to 8 PM, about 5.0 cm", DayNote.summary(d, "Overcast", "snow", true))
        assertEquals("70% chance of snow, 2 to 8 PM, about 2.0 in", DayNote.summary(d, "Overcast", "snow", false))
    }

    @Test fun `rain turning to snow says when it changes`() {
        val d = wetDay(mask = hours(10, 11, 12, 13, 14, 15, 16, 17), code = 71).copy(snowHours = hours(14, 15, 16, 17))
        assertEquals("Rain from 10 AM, changing to snow around 2 PM", DayNote.summary(d, "Overcast", "light snow", true))
    }

    @Test fun `snow turning to rain says so too`() {
        val d = wetDay(mask = hours(2, 3, 4, 5, 6, 7, 8, 9), code = 71).copy(snowHours = hours(2, 3, 4, 5))
        assertEquals("Snow from 2 AM, changing to rain around 6 AM", DayNote.summary(d, "Overcast", "light snow", true))
    }

    @Test fun `a change that starts at midnight leaves the start off`() {
        val d = wetDay(mask = hours(0, 1, 2, 3, 4, 5, 6, 7, 8), code = 73).copy(snowHours = hours(4, 5, 6, 7, 8))
        assertEquals("Rain, changing to snow around 4 AM", DayNote.summary(d, "Overcast", "snow", true))
    }

    @Test fun `a mixed day gives each its own amount, the melted snow taken off the rain`() {
        // 9 mm of precipitation in all, 4.9 cm of it snow (about 7 mm of water), so about 2 mm of rain.
        val d = wetDay(mask = hours(10, 11, 12, 13, 14, 15, 16, 17), code = 71).copy(
            snowHours = hours(14, 15, 16, 17), precipMm = 9.0, snowCm = 4.9
        )
        assertEquals("Rain from 10 AM, changing to snow around 2 PM, 2.0 mm rain and 4.9 cm snow",
            DayNote.summary(d, "Overcast", "light snow", true))
    }

    @Test fun `a mixed day lists the amounts in the order they come`() {
        val d = wetDay(mask = hours(2, 3, 4, 5, 6, 7, 8, 9), code = 71).copy(
            snowHours = hours(2, 3, 4, 5), precipMm = 4.7, snowCm = 2.0
        )
        assertEquals("Snow from 2 AM, changing to rain around 6 AM, 2.0 cm snow and 1.8 mm rain",
            DayNote.summary(d, "Overcast", "light snow", true))
    }

    @Test fun `rain and snow taking turns is called mixed`() {
        val d = wetDay(mask = hours(8, 9, 10, 11), code = 71, rain = 60).copy(snowHours = hours(9, 11))
        assertEquals("60% chance of rain and snow, 8 AM to 12 PM", DayNote.summary(d, "Overcast", "light snow", true))
    }

    @Test fun `a change within an hour is still a change`() {
        val d = wetDay(mask = hours(15, 16), code = 71).copy(snowHours = hours(16))
        assertEquals("Rain from 3 PM, changing to snow around 4 PM", DayNote.summary(d, "Overcast", "light snow", true))
    }

    @Test fun `rain on a day whose worst code is snow is still called rain`() {
        val d = wetDay(mask = hours(14, 15, 16, 17), code = 71, rain = 50).copy(snowHours = 0)
        assertEquals("50% chance of rain, 2 to 6 PM", DayNote.summary(d, "Overcast", "light snow", true))
    }

    @Test fun `Spanish says the same things in its own order`() = TestStrings.inSpanish {
        assertEquals("64% de probabilidad de lluvia ligera, 2 a 8 p.m., aprox. 7.3 mm",
            DayNote.summary(wetDay(mask = hours(14, 15, 16, 17, 18, 19), rain = 64, mm = 7.3), "Nublado", "lluvia ligera", true))
        assertEquals("Nublado, con llovizna por poco tiempo alrededor de la 1 p.m.",
            DayNote.summary(wetDay(mask = hours(13), mm = 0.1), "Nublado", "llovizna", true))
        assertEquals("Lluvia por momentos", DayNote.summary(wetDay(mask = hours(2, 9, 15, 21), mm = 0.1), "Nublado", "lluvia", true))
    }
}
