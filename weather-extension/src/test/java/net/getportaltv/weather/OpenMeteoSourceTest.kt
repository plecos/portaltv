package net.getportaltv.weather

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OpenMeteoSourceTest {

    /** A response shaped like Open-Meteo's, with 48 hourly rows starting at midnight on Oct 30. */
    private fun sample(nowHour: String = "2026-10-30T13:00", isDay: Int = 1): JSONObject {
        val times = JSONArray()
        val temps = JSONArray()
        val codes = JSONArray()
        val days = JSONArray()
        for (h in 0 until 48) {
            val date = if (h < 24) "2026-10-30" else "2026-10-31"
            times.put("%sT%02d:00".format(date, h % 24))
            temps.put(10.0 + h)
            codes.put(if (h % 2 == 0) 0 else 3)
            days.put(if (h in 6..18 || h in 30..42) 1 else 0)
        }
        return JSONObject()
            .put("current", JSONObject()
                .put("time", nowHour)
                .put("temperature_2m", 21.4)
                .put("apparent_temperature", 19.9)
                .put("relative_humidity_2m", 52)
                .put("weather_code", 3)
                .put("wind_speed_10m", 14.2)
                .put("wind_direction_10m", 315)
                .put("is_day", isDay))
            .put("hourly", JSONObject()
                .put("time", times).put("temperature_2m", temps)
                .put("weather_code", codes).put("is_day", days))
            .put("daily", JSONObject()
                .put("time", JSONArray(listOf("2026-10-30", "2026-10-31", "2026-11-01")))
                .put("weather_code", JSONArray(listOf(0, 61, 95)))
                .put("temperature_2m_max", JSONArray(listOf(23.0, 18.5, 16.0)))
                .put("temperature_2m_min", JSONArray(listOf(10.0, 9.5, 8.0)))
                .put("precipitation_probability_max", JSONArray(listOf(0, 70, 90))))
    }

    @Test
    fun parse_readsTheCurrentConditions() {
        val r = OpenMeteoSource.parse(sample(), "Washington")
        assertEquals("Washington", r.city)
        assertEquals(21.4, r.tempC, 0.001)
        assertEquals(19.9, r.feelsLikeC, 0.001)
        assertEquals(52, r.humidity)
        assertEquals(14.2, r.windKmh, 0.001)
        assertEquals(315, r.windDirection)
        assertEquals(3, r.code)
        assertTrue(r.isDay)
    }

    @Test
    fun parse_marksNightWhenIsDayIsZero() {
        assertFalse(OpenMeteoSource.parse(sample(isDay = 0), null).isDay)
    }

    @Test
    fun parse_startsTheHoursAtTheCurrentHourAndTakesTwelve() {
        val r = OpenMeteoSource.parse(sample("2026-10-30T13:00"), null)
        assertEquals(12, r.hours.size)
        assertEquals(13, r.hours.first().hour24)
        // The first hour is "Now": the current conditions, not the hourly value for the top of the hour.
        assertEquals(21.4, r.hours.first().tempC, 0.001)
        assertEquals(3, r.hours.first().code)
        assertEquals(10.0 + 14, r.hours[1].tempC, 0.001)
        // 13:00 through 23:00 and then midnight, crossing into the next day.
        assertEquals((13..23).toList() + listOf(0), r.hours.map { it.hour24 })
    }

    @Test
    fun parse_stopsAtTheEndOfTheHourlyData() {
        val r = OpenMeteoSource.parse(sample("2026-10-31T20:00"), null)
        assertEquals(4, r.hours.size) // 20:00 to 23:00 are all that's left
    }

    @Test
    fun parse_readsTheDailyForecast() {
        val r = OpenMeteoSource.parse(sample(), null)
        assertEquals(3, r.days.size)
        assertEquals(LocalDate.of(2026, 10, 31), r.days[1].date)
        assertEquals(61, r.days[1].code)
        assertEquals(18.5, r.days[1].highC, 0.001)
        assertEquals(9.5, r.days[1].lowC, 0.001)
        assertEquals(70, r.days[1].rainChance)
    }

    @Test
    fun parse_allowsAMissingCity() {
        assertEquals(null, OpenMeteoSource.parse(sample(), null).city)
    }

    @Test
    fun parse_readsTheExtraDetailsWhenPresent() {
        val root = sample()
        root.put("latitude", 38.9).put("longitude", -77.0).put("utc_offset_seconds", -14400)
        root.getJSONObject("current")
            .put("wind_gusts_10m", 31.5).put("pressure_msl", 1013.2).put("cloud_cover", 64)
        val hourly = root.getJSONObject("hourly")
        hourly.put("precipitation_probability", JSONArray(List(48) { it % 100 }))
        hourly.put("uv_index", JSONArray(List(48) { it / 10.0 }))
        hourly.put("visibility", JSONArray(List(48) { 24000.0 }))
        val daily = root.getJSONObject("daily")
        daily.put("sunrise", JSONArray(listOf("2026-10-30T07:12", "2026-10-31T07:13", "2026-11-01T07:14")))
        daily.put("sunset", JSONArray(listOf("2026-10-30T17:58", "2026-10-31T17:57", "2026-11-01T17:55")))
        daily.put("uv_index_max", JSONArray(listOf(3.4, 2.0, 1.0)))
        daily.put("precipitation_sum", JSONArray(listOf(0.0, 5.5, 12.0)))

        val r = OpenMeteoSource.parse(root, null)
        assertEquals(38.9, r.latitude, 0.001)
        assertEquals(-14400, r.utcOffsetSeconds)
        assertEquals(31.5, r.gustKmh!!, 0.001)
        assertEquals(1013.2, r.pressureHpa!!, 0.001)
        assertEquals(64, r.cloudCover)
        assertEquals(24.0, r.visibilityKm!!, 0.001)
        assertEquals(1.3, r.uvIndex!!, 0.001)               // the 13:00 row
        assertEquals(13, r.hours.first().rainChance)
        assertEquals(23, r.days[0].rainPeakHour) // the chances rise through the day: 23% at 23:00
        assertEquals("2026-10-30T07:12", r.days[0].sunrise)
        assertEquals("2026-10-30T17:58", r.days[0].sunset)
        assertEquals(3.4, r.days[0].uvMax!!, 0.001)
        assertEquals(5.5, r.days[1].precipMm!!, 0.001)
    }

    @Test
    fun theRainPeakIsTheEarliestHighestHourOfThatDayOrNone() {
        val times = JSONArray(listOf("2026-11-14T20:00", "2026-11-14T21:00", "2026-11-14T22:00", "2026-11-14T23:00", "2026-11-15T00:00"))
        val chances = JSONArray(listOf(23, 83, 83, 52, 99))
        assertEquals(21, OpenMeteoSource.rainPeakHour(times, chances, "2026-11-14"))
        assertEquals(0, OpenMeteoSource.rainPeakHour(times, chances, "2026-11-15"))
        assertEquals(null, OpenMeteoSource.rainPeakHour(times, JSONArray(listOf(0, 0, 0, 0, 0)), "2026-11-14"))
        assertEquals(null, OpenMeteoSource.rainPeakHour(times, null, "2026-11-14"))
        assertEquals(null, OpenMeteoSource.rainPeakHour(times, chances, "2026-11-20"))
    }

    @Test
    fun parse_leavesTheExtrasEmptyForAnOlderSavedResponse() {
        val r = OpenMeteoSource.parse(sample(), null)
        assertEquals(null, r.gustKmh)
        assertEquals(null, r.uvIndex)
        assertEquals(null, r.visibilityKm)
        assertEquals(null, r.hours.first().rainChance)
        assertEquals(null, r.days[0].sunrise)
        assertEquals(null, r.aqi)
    }

    private fun dayTimes(date: String) = JSONArray(List(24) { "%sT%02d:00".format(date, it) })

    @Test
    fun wetHours_marksTheHoursWithAtLeastThirtyPercent() {
        val chances = JSONArray(List(24) { if (it == 15) 40 else if (it == 16) 17 else 0 })
        assertEquals(1 shl 15, OpenMeteoSource.wetHours(dayTimes("2026-11-14"), chances, null, "2026-11-14"))
        assertEquals(0, OpenMeteoSource.wetHours(dayTimes("2026-11-14"), JSONArray(List(24) { 17 }), null, "2026-11-14"))
    }

    @Test
    fun wetHours_needsARealAmountWhereTheSourceGivesOne() {
        // A block of 46% chances over six hours, but only two of the hours actually add up to rain.
        val chances = JSONArray(List(24) { if (it in 6..11) 46 else 0 })
        val mm = JSONArray(List(24) { when (it) { 9 -> 0.6; 10 -> 2.2; 7 -> 0.1; else -> 0.0 } })
        assertEquals((1 shl 9) or (1 shl 10), OpenMeteoSource.wetHours(dayTimes("2026-11-14"), chances, null, "2026-11-14", mm))
    }

    @Test
    fun wetHours_usesTheWeatherCodeWhenThereAreNoChances() {
        val codes = JSONArray(List(24) { if (it in 2..3) 61 else 3 })
        assertEquals((1 shl 2) or (1 shl 3), OpenMeteoSource.wetHours(dayTimes("2026-11-14"), null, codes, "2026-11-14"))
    }

    @Test
    fun wetHours_isNullWithoutDataOrHoursForTheDay() {
        assertEquals(null, OpenMeteoSource.wetHours(dayTimes("2026-11-14"), null, null, "2026-11-14"))
        assertEquals(null, OpenMeteoSource.wetHours(dayTimes("2026-11-14"), JSONArray(List(24) { 90 }), null, "2026-11-20"))
    }

    @Test
    fun skyCode_isTheMostCommonDryDaytimeCodeNotAStrayFogOrShower() {
        // Fog before sunrise and at 8 AM, a shower at 3 PM, and overcast the rest of the daylight.
        val codes = JSONArray(List(24) { when (it) { in 0..5 -> 45; 8 -> 45; 15 -> 80; else -> 3 } })
        assertEquals(3, OpenMeteoSource.skyCode(dayTimes("2026-11-14"), codes, "2026-11-14", "2026-11-14T07:30", "2026-11-14T16:30"))
    }

    @Test
    fun skyCode_isNullWhenEveryDaytimeHourIsWet() {
        assertEquals(null, OpenMeteoSource.skyCode(dayTimes("2026-11-14"), JSONArray(List(24) { 63 }), "2026-11-14", null, null))
    }

    @Test
    fun parse_fillsTheWetHoursAndSkyOfEachDay() {
        val root = sample()
        root.getJSONObject("hourly").put("precipitation_probability", JSONArray(List(48) { if (it == 30) 55 else 0 }))
        val r = OpenMeteoSource.parse(root, null)
        assertEquals(0, r.days[0].wetHours)
        assertEquals(1 shl 6, r.days[1].wetHours)
        assertEquals(null, r.days[2].wetHours)
    }

    @Test
    fun snowHours_marksTheHoursWithASnowCode() {
        val codes = JSONArray(List(24) { if (it == 3 || it == 4) 71 else if (it == 5) 61 else 3 })
        assertEquals((1 shl 3) or (1 shl 4), OpenMeteoSource.snowHours(dayTimes("2026-11-14"), codes, "2026-11-14"))
        assertEquals(0, OpenMeteoSource.snowHours(dayTimes("2026-11-14"), JSONArray(List(24) { 61 }), "2026-11-14"))
        assertEquals(null, OpenMeteoSource.snowHours(dayTimes("2026-11-14"), null, "2026-11-14"))
        assertEquals(null, OpenMeteoSource.snowHours(dayTimes("2026-11-14"), codes, "2026-11-20"))
    }
}
