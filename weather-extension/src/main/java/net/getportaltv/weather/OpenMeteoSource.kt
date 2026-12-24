package net.getportaltv.weather

import com.portal.tv.text.str
import com.portal.tv.weather.WeatherDay
import com.portal.tv.weather.WeatherHour
import com.portal.tv.weather.WeatherPlace
import com.portal.tv.weather.WeatherReport
import net.getportaltv.weather.page.DayNote
import org.json.JSONObject
import java.time.LocalDate

/** Current conditions and forecast from Open-Meteo (free, no API key). [base] is only different when a debug build points it at a test server. */
internal class OpenMeteoSource(private val base: String = DEFAULT_BASE) {

    fun fetch(place: WeatherPlace): Fetched<WeatherReport> {
        return try {
            val url = "$base/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code," +
                "wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl,cloud_cover,is_day" +
                "&hourly=temperature_2m,weather_code,is_day,precipitation_probability,precipitation,uv_index,visibility" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max," +
                "sunrise,sunset,uv_index_max,precipitation_sum,wind_speed_10m_max,snowfall_sum" +
                "&timezone=auto&forecast_days=10"
            val response = Http.get(url)
            val body = response.body.takeIf { response.ok } ?: return Fetched.Failed(response.failure ?: str(R.string.weather_error))
            Fetched.Ok(parse(JSONObject(body), place.city).copy(aqi = airQuality(place)))
        } catch (e: Exception) {
            Fetched.Failed(str(R.string.weather_error))
        }
    }

    /** The US air quality index here now, or null. Best effort: a failure never fails the weather. */
    private fun airQuality(place: WeatherPlace): Int? {
        val response = Http.get(
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${place.lat}&longitude=${place.lon}" +
                "&current=us_aqi"
        )
        return try {
            response.body?.let { JSONObject(it).getJSONObject("current").optDouble("us_aqi", Double.NaN) }
                ?.takeIf { !it.isNaN() }?.let { Math.round(it).toInt() }
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        const val DEFAULT_BASE = "https://api.open-meteo.com"

        private fun JSONObject.number(name: String): Double? =
            optDouble(name, Double.NaN).takeIf { !it.isNaN() }

        private fun org.json.JSONArray?.number(i: Int): Double? =
            this?.optDouble(i, Double.NaN)?.takeIf { !it.isNaN() }

        /** The hour (0 to 23) on [date] with the highest chance of rain or snow, the earliest if tied; null if none is above zero. */
        internal fun rainPeakHour(times: org.json.JSONArray, chances: org.json.JSONArray?, date: String): Int? {
            if (chances == null) return null
            var best = 0.0
            var hour: Int? = null
            for (i in 0 until minOf(times.length(), chances.length())) {
                val t = times.getString(i)
                if (!t.startsWith(date)) continue
                val c = chances.optDouble(i, Double.NaN)
                if (!c.isNaN() && c > best) { best = c; hour = t.substring(11, 13).toInt() }
            }
            return hour
        }

        /**
         * The hours of [date] when rain or snow is likely, as a bit mask (bit 0 is midnight to 1 AM). An hour counts when its
         * chance is at least [DayNote.WET_CHANCE] percent and, where the source gives amounts, it adds up to at least
         * [DayNote.TRACE_MM]: the chances come in blocks of several hours, so on their own they would make a day of light
         * showers look wet from end to end. With no chances an hour counts when its weather code is a wet one. Null if there is
         * nothing to go on, or no hours for [date].
         */
        internal fun wetHours(
            times: org.json.JSONArray, chances: org.json.JSONArray?, codes: org.json.JSONArray?, date: String,
            amounts: org.json.JSONArray? = null
        ): Int? {
            if (chances == null && codes == null) return null
            var mask = 0
            var any = false
            for (i in 0 until times.length()) {
                val t = times.getString(i)
                if (!t.startsWith(date)) continue
                any = true
                val c = chances.number(i)
                val mm = amounts.number(i)
                val wet = if (c != null) c >= DayNote.WET_CHANCE && (mm == null || mm >= DayNote.TRACE_MM)
                else codes.number(i)?.let { DayNote.wet(it.toInt()) } == true
                if (wet) mask = mask or (1 shl t.substring(11, 13).toInt())
            }
            return if (any) mask else null
        }

        /** The hours of [date] whose weather code is a snow one, in the same bit layout as [wetHours]; null without codes or hours for [date]. */
        internal fun snowHours(times: org.json.JSONArray, codes: org.json.JSONArray?, date: String): Int? {
            if (codes == null) return null
            var mask = 0
            var any = false
            for (i in 0 until minOf(times.length(), codes.length())) {
                val t = times.getString(i)
                if (!t.startsWith(date)) continue
                any = true
                if (DayNote.snowy(codes.optInt(i, -1))) mask = mask or (1 shl t.substring(11, 13).toInt())
            }
            return if (any) mask else null
        }

        /**
         * The weather code that best describes [date]'s sky: the most common code among its daytime hours (sunrise to sunset,
         * or 7 AM to 9 PM without them) that isn't a wet one, the higher code if two are equally common. This is what the day
         * looks like between showers, so one stray fog hour or shower doesn't name the whole day. Null if every daytime hour is wet.
         */
        internal fun skyCode(times: org.json.JSONArray, codes: org.json.JSONArray?, date: String, sunrise: String?, sunset: String?): Int? {
            if (codes == null) return null
            val from = sunrise?.takeIf { it.length >= 13 }?.substring(11, 13)?.toIntOrNull() ?: 7
            val to = sunset?.takeIf { it.length >= 13 }?.substring(11, 13)?.toIntOrNull() ?: 21
            val counts = HashMap<Int, Int>()
            for (i in 0 until minOf(times.length(), codes.length())) {
                val t = times.getString(i)
                if (!t.startsWith(date)) continue
                val hour = t.substring(11, 13).toInt()
                if (hour < from || hour >= to) continue
                val code = codes.optInt(i, -1)
                if (code < 0 || DayNote.wet(code)) continue
                counts[code] = (counts[code] ?: 0) + 1
            }
            return counts.entries.maxWithOrNull(compareBy({ it.value }, { it.key }))?.key
        }

        /** The temperature of each hour of [date], in order, or null if the day is incomplete. */
        private fun dayTemps(times: org.json.JSONArray, temps: org.json.JSONArray?, date: String): List<Double>? {
            if (temps == null) return null
            val out = ArrayList<Double>(24)
            for (i in 0 until times.length()) {
                if (!times.getString(i).startsWith(date)) continue
                val t = temps.optDouble(i, Double.NaN)
                if (t.isNaN()) return null
                out.add(t)
            }
            return out.takeIf { it.size in 23..25 }
        }

        internal fun parse(root: JSONObject, city: String?): WeatherReport {
            val cur = root.getJSONObject("current")
            val hourly = root.getJSONObject("hourly")
            val daily = root.getJSONObject("daily")

            // Hourly arrays start at local midnight; begin at the current hour and take 12.
            val times = hourly.getJSONArray("time")
            val nowHour = cur.getString("time").substring(0, 13)
            var start = 0
            for (i in 0 until times.length()) {
                if (times.getString(i).startsWith(nowHour)) { start = i; break }
            }
            // The first hour is "Now", so it shows the current conditions: the hourly value for the top of the hour can be
            // up to an hour old and disagree (clouds in the strip under a clear sky, or night just after sunrise).
            val hours = (start until minOf(start + 12, times.length())).map { i ->
                val now = i == start
                WeatherHour(
                    hour24 = times.getString(i).substring(11, 13).toInt(),
                    tempC = if (now) cur.getDouble("temperature_2m") else hourly.getJSONArray("temperature_2m").getDouble(i),
                    code = if (now) cur.getInt("weather_code") else hourly.getJSONArray("weather_code").getInt(i),
                    isDay = (if (now) cur.optInt("is_day", 1) else hourly.getJSONArray("is_day").getInt(i)) == 1,
                    rainChance = hourly.optJSONArray("precipitation_probability").number(i)?.toInt()
                )
            }

            val dates = daily.getJSONArray("time")
            val chances = hourly.optJSONArray("precipitation_probability")
            val days = (0 until dates.length()).map { i ->
                WeatherDay(
                    date = LocalDate.parse(dates.getString(i)),
                    code = daily.getJSONArray("weather_code").getInt(i),
                    highC = daily.getJSONArray("temperature_2m_max").getDouble(i),
                    lowC = daily.getJSONArray("temperature_2m_min").getDouble(i),
                    rainChance = daily.getJSONArray("precipitation_probability_max").optInt(i, 0),
                    sunrise = daily.optJSONArray("sunrise")?.optString(i)?.takeIf { it.isNotEmpty() },
                    sunset = daily.optJSONArray("sunset")?.optString(i)?.takeIf { it.isNotEmpty() },
                    uvMax = daily.optJSONArray("uv_index_max").number(i),
                    precipMm = daily.optJSONArray("precipitation_sum").number(i),
                    windMaxKmh = daily.optJSONArray("wind_speed_10m_max").number(i),
                    snowCm = daily.optJSONArray("snowfall_sum").number(i),
                    rainPeakHour = rainPeakHour(times, chances, dates.getString(i)),
                    wetHours = wetHours(times, chances, hourly.optJSONArray("weather_code"), dates.getString(i),
                        hourly.optJSONArray("precipitation")),
                    snowHours = snowHours(times, hourly.optJSONArray("weather_code"), dates.getString(i)),
                    skyCode = skyCode(times, hourly.optJSONArray("weather_code"), dates.getString(i),
                        daily.optJSONArray("sunrise")?.optString(i), daily.optJSONArray("sunset")?.optString(i)),
                    hourlyC = dayTemps(times, hourly.optJSONArray("temperature_2m"), dates.getString(i))
                )
            }

            return WeatherReport(
                city = city,
                tempC = cur.getDouble("temperature_2m"),
                feelsLikeC = cur.getDouble("apparent_temperature"),
                humidity = cur.getInt("relative_humidity_2m"),
                windKmh = cur.getDouble("wind_speed_10m"),
                windDirection = cur.getInt("wind_direction_10m"),
                code = cur.getInt("weather_code"),
                isDay = cur.optInt("is_day", 1) == 1,
                hours = hours,
                days = days,
                latitude = root.optDouble("latitude", 0.0),
                longitude = root.optDouble("longitude", 0.0),
                utcOffsetSeconds = root.optInt("utc_offset_seconds", 0),
                gustKmh = cur.number("wind_gusts_10m"),
                pressureHpa = cur.number("pressure_msl"),
                cloudCover = cur.number("cloud_cover")?.toInt(),
                visibilityKm = hourly.optJSONArray("visibility").number(start)?.let { it / 1000.0 },
                uvIndex = hourly.optJSONArray("uv_index").number(start)
            )
        }
    }
}
