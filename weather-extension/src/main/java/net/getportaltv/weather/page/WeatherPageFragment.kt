package net.getportaltv.weather.page

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.portal.tv.background.WeatherBackground
import com.portal.tv.repo.MoonPhase
import com.portal.tv.repo.MoonSky
import com.portal.tv.ui.AlertStyle
import com.portal.tv.ui.MoonPhotoDrawable
import com.portal.tv.ui.WeatherIcons
import com.portal.tv.weather.WeatherAlert
import com.portal.tv.weather.WeatherReport
import kotlinx.coroutines.launch
import net.getportaltv.weather.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import com.portal.tv.text.Dates
import com.portal.tv.text.str
import com.portal.tv.text.strCount
import java.util.Locale

/**
 * Weather page, opened from the time and weather panel on the home screen:
 * current conditions, the next 12 hours, a 10-day forecast, details such as UV and air quality,
 * and the moon. It sits on a weather video, or a drawn scene when there is no video. Units follow
 * the profile's weather setting. Back returns to the home screen.
 */
class WeatherPageFragment : Fragment() {

    private var backgroundKey: String? = null

    /** Reloads the forecast, for after the place has changed. */
    private var refreshWeather: (() -> Unit)? = null

    /** What the person has chosen in Portal, read with each report: whether to show °C and km/h, alerts, and the scene behind the page. */
    private var metric = true
    private var showAlerts = true
    private var pageBackground = true

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_weather, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val status = view.findViewById<TextView>(R.id.weather_status)
        val scroll = view.findViewById<ScrollView>(R.id.weather_scroll)
        val retry = view.findViewById<TextView>(R.id.weather_retry)
        val refreshButton = view.findViewById<TextView>(R.id.weather_refresh)
        val updated = view.findViewById<TextView>(R.id.weather_updated)
        var showing = false
        var lastAsOf = 0L

        fun show(data: HostClient.PageData) {
            metric = data.metric
            showAlerts = data.showAlerts
            pageBackground = data.pageBackground
            val report = data.report
            lastAsOf = data.asOfMillis
            status.visibility = View.GONE
            retry.visibility = View.GONE
            scroll.visibility = View.VISIBLE
            if (!showing) scroll.requestFocus()
            showing = true
            refreshButton.visibility = View.VISIBLE
            refreshButton.isEnabled = true
            refreshButton.text = str(R.string.refresh)
            bind(view, report)
            applyBackground(view, report)
            loadAlerts(view)
            updated.visibility = View.VISIBLE
            updated.text = str(R.string.updated, ago(data.asOfMillis)) + (if (data.stale) str(R.string.couldnt_refresh) else "")
        }

        fun refresh() {
            retry.visibility = View.GONE
            refreshButton.isEnabled = false
            refreshButton.text = str(R.string.refreshing)
            viewLifecycleOwner.lifecycleScope.launch {
                // What Portal has now is shown straight away, then Portal is asked to fetch fresh weather.
                if (!showing) {
                    HostClient.report(requireContext(), refresh = false).data?.let { show(it) }
                    if (!showing) {
                        status.visibility = View.VISIBLE
                        status.text = str(R.string.loading)
                    }
                }
                val result = HostClient.report(requireContext(), refresh = true)
                val data = result.data
                if (data != null) {
                    show(data)
                } else if (!showing) {
                    status.visibility = View.VISIBLE
                    status.text = str(R.string.couldnt_load_weather, result.error ?: str(R.string.error))
                    retry.visibility = View.VISIBLE
                    retry.requestFocus()
                } else {
                    // Still showing the last report: say the refresh didn't work and let it be tried again.
                    refreshButton.isEnabled = true
                    refreshButton.text = str(R.string.refresh)
                    updated.text = str(R.string.updated_couldnt_refresh, ago(lastAsOf))
                }
            }
        }

        retry.setOnClickListener { refresh() }
        refreshButton.setOnClickListener { refresh() }
        refreshWeather = ::refresh
        refresh()
    }

    private fun ago(time: Long): String {
        val minutes = (System.currentTimeMillis() - time) / 60_000
        return when {
            time == 0L || minutes < 1 -> str(R.string.just_now)
            minutes < 60 -> str(R.string.min_ago, minutes)
            minutes < 24 * 60 -> str(R.string.hr_ago, minutes / 60)
            else -> (minutes / (24 * 60)).toInt().let { strCount(R.plurals.day_ago, it, it) }
        }
    }

    private fun bind(view: View, r: WeatherReport) {
        // The moon in the icons and the scene is turned to match the sky here.
        MoonSky.where = if (r.latitude != 0.0 || r.longitude != 0.0) r.latitude to r.longitude else null
        view.findViewById<TextView>(R.id.weather_title).text =
            if (r.city != null) str(R.string.weather_2, r.city) else str(R.string.weather)

        view.findViewById<FrameLayout>(R.id.weather_current_icon).apply {
            removeAllViews()
            addView(WeatherIcons.layered(context, 120, r.code, r.isDay))
        }
        view.findViewById<TextView>(R.id.weather_temp).text = temp(r.tempC)
        view.findViewById<TextView>(R.id.weather_condition).text = WeatherIcons.describe(r.code)
        view.findViewById<TextView>(R.id.weather_detail_feels).text = str(R.string.feels_like, temp(r.feelsLikeC))
        view.findViewById<TextView>(R.id.weather_detail_humidity).text = str(R.string.humidity, r.humidity)
        view.findViewById<TextView>(R.id.weather_detail_wind).text =
            str(R.string.wind, wind(r.windKmh), compass(r.windDirection))
        val today = r.days.firstOrNull()
        val middle = view.findViewById<View>(R.id.weather_range_bar).parent as View
        middle.visibility = if (today == null) View.INVISIBLE else View.VISIBLE
        today?.let {
            view.findViewById<TextView>(R.id.weather_today_summary).text =
                (if (it.wetHours == 0) null else DayNote.precipitation(it, WeatherIcons.describe(it.code).lowercase(), metric))
                    ?: DayNote.of(it, metric)
                    ?: str(R.string.no_rain_or_snow_expected_today)
            view.findViewById<TempRangeView>(R.id.weather_range_bar)
                .set(it.hourlyC, dayFraction(r.utcOffsetSeconds), it.lowC, it.highC, r.tempC, temp(it.lowC), temp(it.highC))
        }

        val hourly = view.findViewById<LinearLayout>(R.id.weather_hourly)
        hourly.removeAllViews()
        r.hours.forEachIndexed { i, h ->
            hourly.addView(column(
                top = if (i == 0) str(R.string.now) else hourLabel(h.hour24),
                icon = WeatherIcons.layered(requireContext(), 44, h.code, h.isDay),
                bottom = temp(h.tempC),
                rain = h.rainChance
            ))
        }

        buildDetails(view, r)
        buildMoon(view, r)

        val radarSection = view.findViewById<View>(R.id.weather_radar_section)
        // The place Portal gives is rounded to about 10 km, which is plenty for a map.
        val place = r.latitude to r.longitude
        if (place.first == 0.0 && place.second == 0.0) {
            radarSection.visibility = View.GONE
        } else {
            radarSection.visibility = View.VISIBLE
            val radar = view.findViewById<RadarView>(R.id.weather_radar)
            radar.show(
                place.first, place.second, ZoneOffset.ofTotalSeconds(r.utcOffsetSeconds),
                startZoom = if (radar.isLocated) radar.zoom else null
            )
            radar.bindControls(
                view.findViewById(R.id.radar_zoom_in),
                view.findViewById(R.id.radar_zoom_out),
                view.findViewById(R.id.radar_play),
                view.findViewById(R.id.radar_layers),
                view.findViewById(R.id.radar_move),
                view.findViewById(R.id.radar_pin)
            ) { lat, lon, done ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val saved = HostClient.setSpot(requireContext(), lat, lon)
                    done(saved)
                    if (saved) refreshWeather?.invoke()
                }
            }
            view.findViewById<View>(R.id.radar_fullscreen).setOnClickListener {
                parentFragmentManager.beginTransaction()
                    .replace(
                        R.id.container,
                        RadarFragment.of(radar.home.first, radar.home.second, r.utcOffsetSeconds, radar.zoom,
                            radar.centerLat, radar.centerLon)
                    )
                    .addToBackStack("radar")
                    .commit()
            }
        }

        val daily = view.findViewById<LinearLayout>(R.id.weather_daily)
        daily.removeAllViews()
        r.days.forEachIndexed { i, d ->
            daily.addView(dayRow(
                name = if (i == 0) str(R.string.today_2)
                else Dates.weekday(d.date.dayOfWeek).replaceFirstChar { it.uppercase() },
                code = DayNote.iconCode(d),
                summary = DayNote.summary(
                    d,
                    sky = WeatherIcons.describe(d.skyCode ?: d.code),
                    kind = if (DayNote.wet(d.code)) WeatherIcons.describe(d.code).lowercase() else str(R.string.rain_2),
                    metric = metric
                ),
                note = DayNote.of(d, metric),
                low = temp(d.lowC),
                high = temp(d.highC)
            ))
        }
    }


    // ---------- Alerts ----------

    /** Shows the active National Weather Service alerts at the top of the page, if the profile wants them. */
    private fun loadAlerts(view: View) {
        val context = requireContext()
        val box = view.findViewById<LinearLayout>(R.id.weather_alerts)
        if (!showAlerts) {
            box.visibility = View.GONE
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val alerts = HostClient.alerts(context)
            if (!isAdded) return@launch
            box.removeAllViews()
            for (alert in alerts) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = AlertStyle.background(alert, dp(14).toFloat())
                    setPadding(dp(20), dp(12), dp(20), dp(12))
                    isFocusable = true
                    isClickable = true
                    setOnFocusChangeListener { v, hasFocus ->
                        v.animate().scaleX(if (hasFocus) 1.01f else 1f).scaleY(if (hasFocus) 1.01f else 1f).setDuration(120).start()
                        v.alpha = if (hasFocus) 1f else 0.92f
                    }
                    setOnClickListener { showAlertDetails(alert) }
                }
                val text = AlertStyle.textColor(alert)
                row.addView(label(alert.event, 22f).apply { setTextColor(text); setTypeface(typeface, android.graphics.Typeface.BOLD) })
                val sub = listOf(AlertStyle.until(context, alert), alert.area).filter { it.isNotEmpty() }.joinToString("  ·  ")
                row.addView(label(sub, 16f).apply { setTextColor(text); alpha = 0.85f })
                box.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) })
            }
            box.visibility = if (alerts.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    /** The full text of an alert, with what to do about it. */
    private fun showAlertDetails(alert: WeatherAlert) {
        val body = buildString {
            val until = AlertStyle.until(requireContext(), alert)
            if (until.isNotEmpty()) append(until.replaceFirstChar { it.uppercase() }).append("\n\n")
            append(alert.description.replace(Regex("(?<!\\n)\\n(?!\\n)"), " ").trim())
            if (alert.instruction.isNotBlank()) {
                append(str(R.string.what_do)).append(alert.instruction.replace(Regex("(?<!\\n)\\n(?!\\n)"), " ").trim())
            }
            if (alert.area.isNotBlank()) append(str(R.string.area)).append(alert.area)
        }
        android.app.AlertDialog.Builder(requireContext())
            .setTitle(alert.event)
            .setMessage(body)
            .setPositiveButton("OK", null)
            .show()
    }

    // ---------- Background ----------

    /** Draws the scene for the current conditions behind the page, unless the person turned the background off in Portal. */
    private fun applyBackground(view: View, r: WeatherReport) {
        val effect = view.findViewById<WeatherEffectView>(R.id.weather_bg_effect)
        val dim = view.findViewById<View>(R.id.weather_bg_dim)
        if (!pageBackground) {
            backgroundKey = null
            effect.visibility = View.GONE
            dim.visibility = View.GONE
            return
        }
        val kind = WeatherBackground.kindFor(r.code)
        val key = "$kind/${r.isDay}"
        if (key == backgroundKey) return
        backgroundKey = key
        dim.visibility = View.VISIBLE
        effect.visibility = View.VISIBLE
        effect.show(kind, r.isDay)
    }

    override fun onDestroyView() {
        backgroundKey = null
        super.onDestroyView()
    }

    // ---------- Details ----------

    private fun buildDetails(view: View, r: WeatherReport) {
        val box = view.findViewById<LinearLayout>(R.id.weather_details)
        box.removeAllViews()
        val today = r.days.firstOrNull()
        val tiles = buildList<Pair<String, String>> {
            today?.sunrise?.let { add(str(R.string.sunrise) to clock(it)) }
            today?.sunset?.let { add(str(R.string.sunset) to clock(it)) }
            r.uvIndex?.let { uv ->
                val peak = today?.uvMax?.let { str(R.string.peak, Math.round(it)) } ?: ""
                add(str(R.string.uv_index) to "${Math.round(uv)} ${uvLabel(uv)}$peak")
            }
            r.gustKmh?.let { add(str(R.string.wind_gusts) to wind(it)) }
            r.cloudCover?.let { add(str(R.string.cloud_cover) to "$it%") }
            r.pressureHpa?.let { add(str(R.string.pressure) to pressure(it)) }
            r.visibilityKm?.let { add(str(R.string.visibility) to distance(it)) }
            today?.precipMm?.let { add(str(R.string.rain_today) to precip(it)) }
            r.aqi?.let { add(str(R.string.air_quality) to "$it ${aqiLabel(it)}") }
        }
        tiles.chunked(3).forEach { rowTiles ->
            val row = LinearLayout(requireContext()).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in 0 until 3) {
                val tile = rowTiles.getOrNull(i)
                row.addView(
                    LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        if (tile != null) {
                            addView(label(tile.first, 15f, secondary = true))
                            addView(label(tile.second, 22f))
                        }
                    },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )
            }
            box.addView(row)
        }
        box.visibility = if (tiles.isEmpty()) View.GONE else View.VISIBLE
    }

    // ---------- Moon ----------

    private fun buildMoon(view: View, r: WeatherReport) {
        val box = view.findViewById<LinearLayout>(R.id.weather_moon)
        box.removeAllViews()
        val ctx = requireContext()
        val now = System.currentTimeMillis()
        val moon = MoonPhase.stateAt(now)
        val offset = ZoneOffset.ofTotalSeconds(r.utcOffsetSeconds)
        val zone = if (r.latitude == 0.0 && r.longitude == 0.0) java.time.ZoneId.systemDefault() else offset
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Dates.locale())
        fun at(t: Long) = Instant.ofEpochMilli(t).atZone(zone)

        box.addView(
            androidx.appcompat.widget.AppCompatImageView(ctx).apply {
                setImageDrawable(MoonPhotoDrawable.now(ctx))
            },
            LinearLayout.LayoutParams(dp(110), dp(110)).apply { marginEnd = dp(28) }
        )

        val text = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        text.addView(label(moon.name, 24f))
        text.addView(label(
            if (moon.waxing) str(R.string.lit_waxing_day_29, Math.round(moon.illumination * 100), Math.round(moon.ageDays))
            else str(R.string.lit_waning_day_29, Math.round(moon.illumination * 100), Math.round(moon.ageDays)), 18f, secondary = true
        ).apply { setPadding(0, dp(2), 0, dp(10)) })

        val nextFull = MoonPhase.nextPhase(now, full = true)
        val nextNew = MoonPhase.nextPhase(now, full = false)
        fun upcoming(name: String, t: Long): String {
            val days = MoonPhase.daysUntil(now, t, zone)
            val when_ = when (days) { 0 -> str(R.string.today); 1 -> str(R.string.tomorrow); else -> strCount(R.plurals.in_day, days, days) }
            return str(R.string.next, name, Dates.withWeekday(at(t).toLocalDate()), when_)
        }
        // The nearer of the two comes first.
        for ((name, t) in listOf(str(R.string.full_moon) to nextFull, str(R.string.new_moon) to nextNew).sortedBy { it.second }) {
            text.addView(label(upcoming(name, t), 18f))
        }

        if (r.latitude != 0.0 || r.longitude != 0.0) {
            val dayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            val rs = MoonPhase.riseSet(dayStart, r.latitude, r.longitude)
            val parts = listOfNotNull(
                rs.rise?.let { str(R.string.moonrise, at(it).format(timeFmt)) },
                rs.set?.let { str(R.string.moonset, at(it).format(timeFmt)) }
            )
            if (parts.isNotEmpty()) {
                text.addView(label(parts.joinToString("  ·  "), 18f, secondary = true)
                    .apply { setPadding(0, dp(10), 0, 0) })
            }
        }
        box.addView(text)
    }

    // ---------- Detail wording ----------

    private fun clock(iso: String): String = try {
        LocalDateTime.parse(iso).format(DateTimeFormatter.ofPattern("h:mm a", Dates.locale()))
    } catch (e: Exception) {
        iso.takeLast(5)
    }

    private fun uvLabel(uv: Double) = when {
        uv < 3 -> str(R.string.low)
        uv < 6 -> str(R.string.moderate)
        uv < 8 -> str(R.string.high)
        uv < 11 -> str(R.string.very_high)
        else -> str(R.string.extreme)
    }

    private fun aqiLabel(aqi: Int) = when {
        aqi <= 50 -> str(R.string.good)
        aqi <= 100 -> str(R.string.moderate)
        aqi <= 150 -> str(R.string.unhealthy_for_sensitive_groups)
        aqi <= 200 -> str(R.string.unhealthy)
        aqi <= 300 -> str(R.string.very_unhealthy)
        else -> str(R.string.hazardous)
    }

    private fun pressure(hPa: Double) =
        if (metric) "${Math.round(hPa)} hPa" else "%.2f inHg".format(Locale.US, hPa * 0.02953)

    private fun distance(km: Double) =
        if (metric) "${Math.round(km)} km" else "${Math.round(km * 0.621371)} mi"

    private fun precip(mm: Double) =
        if (metric) "%.1f mm".format(Locale.US, mm) else str(R.string.inches_hundredths).format(Locale.US, mm / 25.4)

    // ---------- Rows ----------

    private fun column(top: String, icon: View, bottom: String, rain: Int? = null): View {
        val ctx = requireContext()
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            minimumWidth = dp(66)
            setPadding(dp(4), dp(6), dp(4), dp(6))
            addView(label(top, 16f, secondary = true).apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(icon, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                topMargin = dp(8); bottomMargin = dp(8)
            })
            addView(label(bottom, 20f).apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(label(if (rain != null && rain >= 10) "$rain%" else " ", 14f, secondary = true)
                .apply { gravity = Gravity.CENTER_HORIZONTAL })
        }
    }

    private fun dayRow(name: String, code: Int, summary: String, note: String?, low: String, high: String): View {
        val ctx = requireContext()
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
            addView(label(name, 20f).apply { width = dp(170) })
            addView(WeatherIcons.layered(ctx, 40, code, true),
                LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(16) })
            // The words take whatever room is left, so the temperatures are never pushed off the row. A
            // wet day's sentence ("70% chance of light rain, about 0.25 in") may run to a second line.
            addView(label(summary, 18f, secondary = true).apply {
                isSingleLine = false
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12) })
            addView(label(note ?: "", 18f).apply {
                width = dp(150); gravity = Gravity.END
                setPadding(0, 0, dp(16), 0)
            })
            addView(label(low, 20f, secondary = true).apply { width = dp(64); gravity = Gravity.END })
            addView(label(high, 20f).apply { width = dp(64); gravity = Gravity.END })
        }
    }

    private fun label(text: String, sp: Float, secondary: Boolean = false) = TextView(requireContext()).apply {
        this.text = text
        isSingleLine = true
        textSize = sp
        typeface = resources.getFont(R.font.inter)
        setTextColor(resources.getColor(if (secondary) R.color.text_secondary else R.color.text_primary, null))
    }

    // ---------- Formatting ----------

    /** How far through the day it is at the place now, 0 at local midnight to 1 at the next. */
    private fun dayFraction(utcOffsetSeconds: Int): Double {
        val t = java.time.OffsetDateTime.now(ZoneOffset.ofTotalSeconds(utcOffsetSeconds)).toLocalTime()
        return t.toSecondOfDay() / 86400.0
    }

    private fun temp(c: Double): String =
        if (metric) "${Math.round(c)}°" else "${Math.round(c * 9.0 / 5.0 + 32.0)}°"

    private fun wind(kmh: Double): String =
        if (metric) "${Math.round(kmh)} km/h" else "${Math.round(kmh * 0.621371)} mph"

    private fun compass(degrees: Int): String {
        val names = listOf(str(R.string.n), str(R.string.ne), str(R.string.e), str(R.string.se), str(R.string.s), str(R.string.sw), str(R.string.w), str(R.string.nw))
        return names[Math.floorMod(Math.round(degrees / 45.0).toInt(), 8)]
    }

    private fun hourLabel(h: Int): String = Dates.hour(h)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
