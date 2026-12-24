package net.getportaltv.weather.page

import com.portal.tv.weather.WeatherDay
import com.portal.tv.text.Dates
import com.portal.tv.text.str
import java.util.Locale
import net.getportaltv.weather.R

/**
 * What the 10-day forecast says about a day beyond its icon, in short human sentences. Free of
 * Android types so it can be unit tested.
 */
object DayNote {

    const val WIND_KMH = 32.0
    const val UV = 6.0

    /** Less than this much rain (mm) or snow (cm) isn't worth giving an amount for. */
    const val TRACE_MM = 0.2
    private const val TRACE_CM = 0.3

    /** An hour with at least this chance of rain or snow counts as a wet one; below it a time of day isn't worth giving either. */
    const val WET_CHANCE = 30

    /** A day with this many wet hours or fewer has only a brief shower; this many or more is wet most of the day. */
    const val BRIEF_HOURS = 2
    const val MOST_OF_DAY_HOURS = 16

    /** From this many wet hours the day's icon shows the weather itself, not the sky between the showers. */
    const val WET_ICON_HOURS = 4

    /** An hour of the day as it is said: 0 is "12 AM", 15 is "3 PM". */
    fun hourLabel(h: Int): String = Dates.hour(h)

    /** True for the weather codes of drizzle, rain, snow, showers and thunderstorms: a day with precipitation in it. */
    fun wet(code: Int): Boolean = code in 51..67 || code in 71..77 || code in 80..86 || code in 95..99

    /** True for the weather codes of snow, snow grains and snow showers. */
    fun snowy(code: Int) = code in 71..77 || code in 85..86

    /**
     * The sentence for a day with rain or snow in it, such as "70% chance of light rain, about 0.25 in",
     * or null for a dry day. [kind] is what falls, in lower case ("light rain"). The amount is left off
     * when it is only a trace, and so is the chance when it is zero.
     */
    fun precipitation(day: WeatherDay, kind: String, metric: Boolean): String? {
        if (!wet(day.code)) return null
        var chance = if (day.rainChance > 0) str(R.string.chance, day.rainChance, kind) else kind.replaceFirstChar { it.uppercase() }
        // The daily chance is the highest of the day's hours, so say when that is: it may be tonight, not now.
        day.rainPeakHour?.takeIf { day.rainChance >= WET_CHANCE }?.let { chance = str(R.string.around, chance, Dates.atHour(it)) }
        val amount = if (snowy(day.code)) snow(day.snowCm, metric) else rain(day.precipMm, metric)
        return if (amount == null) chance else str(R.string.about_2, chance, amount)
    }

    private fun rain(mm: Double?, metric: Boolean): String? {
        if (mm == null || mm < TRACE_MM) return null
        return if (metric) {
            if (mm >= 10) "${Math.round(mm)} mm" else "%.1f mm".format(Locale.US, mm)
        } else {
            val inches = mm / 25.4
            if (inches >= 1) str(R.string.inches_tenths).format(Locale.US, inches) else str(R.string.inches_hundredths).format(Locale.US, inches)
        }
    }

    private fun snow(cm: Double?, metric: Boolean): String? {
        if (cm == null || cm < TRACE_CM) return null
        return if (metric) {
            if (cm >= 10) "${Math.round(cm)} cm" else "%.1f cm".format(Locale.US, cm)
        } else {
            str(R.string.inches_tenths).format(Locale.US, cm / 2.54)
        }
    }

    /** The weather code for the day's icon: the sky between showers, unless it is wet for a good part of the day. */
    fun iconCode(day: WeatherDay): Int {
        val mask = day.wetHours ?: return day.code
        val sky = day.skyCode ?: return day.code
        return if (Integer.bitCount(mask) >= WET_ICON_HOURS) day.code else sky
    }

    /** Runs of consecutive wet hours in [mask], earliest first, each as its first and last hour. */
    internal fun runs(mask: Int): List<IntRange> {
        val out = ArrayList<IntRange>()
        var start = -1
        for (h in 0..24) {
            val wet = h < 24 && (mask shr h) and 1 == 1
            if (wet && start < 0) start = h
            if (!wet && start >= 0) { out.add(start until h); start = -1 }
        }
        return out
    }

    /** A time as said at the end of a span: 24 is "midnight". */
    private fun clock(h: Int) = if (h % 24 == 0) str(R.string.midnight) else hourLabel(h)

    /** "2 to 8 PM" for hours [first] to [endExclusive] (the first hour in, the hour after the last out), or "11 AM to 3 PM" when they differ in AM and PM. */
    internal fun span(first: Int, endExclusive: Int): String {
        val sameHalf = first % 24 != 0 && endExclusive % 24 != 0 && (first < 12) == (endExclusive < 12)
        return if (sameHalf) str(R.string.to, if (first % 12 == 0) 12 else first % 12, clock(endExclusive)) else str(R.string.to, clock(first), clock(endExclusive))
    }

    /**
     * What to say about a day, in one short sentence. It looks at how many hours of the day are wet, not only the single most
     * likely one: a dry day gets just its sky however small the daily chance, a shower of an hour or two is called brief, and a
     * longer one says from when to when, or that it comes and goes, or that it lasts most of the day. A day with both rain and
     * snow says which comes first ("Rain from 2 PM, changing to snow around 6 PM"), or that they are mixed. [sky] is the sky
     * between the showers ("Overcast") and [kind] what falls by the day's weather code, in lower case ("light rain"). A source
     * that doesn't say which hours are wet gets the older sentence from [precipitation].
     */
    fun summary(day: WeatherDay, sky: String, kind: String, metric: Boolean): String {
        val mask = day.wetHours ?: return precipitation(day, kind, metric) ?: sky
        val count = Integer.bitCount(mask)
        if (count == 0) return sky
        // Which of the wet hours are snow: the source says, or else the day's own code says for all of them.
        val snowMask = (day.snowHours ?: if (snowy(day.code)) mask else 0) and mask
        val rainMask = mask and snowMask.inv()
        val mixed = snowMask != 0 && rainMask != 0
        val word = when {
            mixed -> str(R.string.rain_and_snow)
            snowMask != 0 -> kind.takeIf { snowy(day.code) } ?: str(R.string.snow_2)
            else -> kind.takeIf { !snowy(day.code) } ?: str(R.string.rain_2)
        }
        val firstRain = rainMask.countTrailingZeroBits()
        val firstSnow = snowMask.countTrailingZeroBits()
        val amount = amount(day, snowMask != 0, rainMask != 0, firstSnow < firstRain, metric)?.let { if (mixed) ", $it" else str(R.string.about, it) } ?: ""
        val runs = runs(mask)
        val inOrder = mixed && (lastHour(rainMask) < firstSnow || lastHour(snowMask) < firstRain)
        val text = when {
            inOrder -> {
                val (first, then) = if (firstRain < firstSnow) str(R.string.rain_2) to str(R.string.snow_2) else str(R.string.snow_2) to str(R.string.rain_2)
                val start = first.replaceFirstChar { it.uppercase() }
                val from = minOf(firstRain, firstSnow)
                val turns = Dates.atHour(maxOf(firstRain, firstSnow))
                if (from > 0) str(R.string.from_changing_around, start, Dates.atHour(from), then, turns)
                else str(R.string.changing_around, start, then, turns)
            }
            count <= BRIEF_HOURS -> {
                val hour = day.rainPeakHour?.takeIf { (mask shr it) and 1 == 1 } ?: runs.first().first
                str(R.string.with_brief_around, sky, word, Dates.atHour(hour))
            }
            count >= MOST_OF_DAY_HOURS -> str(R.string.most_day, word.replaceFirstChar { it.uppercase() })
            runs.size == 1 -> {
                val chance = if (day.rainChance > 0) str(R.string.chance, day.rainChance, word) else word.replaceFirstChar { it.uppercase() }
                "$chance, ${span(runs[0].first, runs[0].last + 1)}"
            }
            else -> {
                val longest = runs.maxByOrNull { it.last - it.first }!!
                val start = word.replaceFirstChar { it.uppercase() }
                if (longest.last - longest.first + 1 >= 3) str(R.string.on_and_off_mostly, start, span(longest.first, longest.last + 1))
                else str(R.string.on_and_off, start)
            }
        }
        return text + amount
    }

    private fun lastHour(mask: Int) = 31 - Integer.numberOfLeadingZeros(mask)

    /**
     * How much fell or will, such as "0.16 in" or, on a mixed day, "2.0 cm snow and 2.7 mm rain" (shortened to fit a row, and
     * in the order they come, [snowFirst] or not), or null for a trace. The day's total precipitation counts snow as melted
     * water (about 0.7 cm of snow to a millimetre), so on a mixed day the snow's share is taken off to leave the rain.
     */
    private fun amount(day: WeatherDay, snows: Boolean, rains: Boolean, snowFirst: Boolean, metric: Boolean): String? {
        if (!snows) return rain(day.precipMm, metric)
        if (!rains) return snow(day.snowCm, metric)
        val snowWater = day.snowCm?.let { it / 0.7 } ?: 0.0
        val rainPart = rain(day.precipMm?.minus(snowWater)?.coerceAtLeast(0.0), metric)?.let { str(R.string.rain, it) }
        val snowPart = snow(day.snowCm, metric)?.let { str(R.string.snow, it) }
        return listOfNotNull(if (snowFirst) snowPart else rainPart, if (snowFirst) rainPart else snowPart)
            .joinToString(str(R.string.and)).ifEmpty { null }
    }

    /** A short note on a day with strong wind or one with strong sun, else null. (Rain and snow are in [precipitation].) */
    fun of(day: WeatherDay, metric: Boolean): String? {
        val wind = day.windMaxKmh
        if (wind != null && wind >= WIND_KMH) {
            return if (metric) str(R.string.wind_km_h, Math.round(wind)) else str(R.string.wind_mph, Math.round(wind * 0.621371))
        }
        val uv = day.uvMax
        if (uv != null && uv >= UV) return "UV ${Math.round(uv)}"
        return null
    }
}
