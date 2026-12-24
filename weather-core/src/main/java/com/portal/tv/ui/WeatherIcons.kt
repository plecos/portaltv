package com.portal.tv.ui

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import com.portal.tv.text.str
import net.getportaltv.weather.core.R

/** Weather icons and wording, shared by the home screen and the weather page. */
object WeatherIcons {

    /** Plain-language description of a WMO weather code. */
    fun describe(code: Int): String = when (code) {
        0 -> str(R.string.core_clear)
        1 -> str(R.string.core_mostly_clear)
        2 -> str(R.string.core_partly_cloudy)
        3 -> str(R.string.core_overcast)
        45, 48 -> str(R.string.core_fog)
        51, 53, 55 -> str(R.string.core_drizzle)
        56, 57 -> str(R.string.core_freezing_drizzle)
        61 -> str(R.string.core_light_rain)
        63 -> str(R.string.core_rain)
        65 -> str(R.string.core_heavy_rain)
        66, 67 -> str(R.string.core_freezing_rain)
        71 -> str(R.string.core_light_snow)
        73 -> str(R.string.core_snow)
        75 -> str(R.string.core_heavy_snow)
        77 -> str(R.string.core_snow_grains)
        80, 81, 82 -> str(R.string.core_showers)
        85, 86 -> str(R.string.core_snow_showers)
        95 -> str(R.string.core_thunderstorm)
        96, 99 -> str(R.string.core_thunderstorm_with_hail)
        else -> str(R.string.core_unknown)
    }

    /** The sun or moon with the weather in front of it, at [sizeDp], as on the home screen. */
    fun layered(context: Context, sizeDp: Int, code: Int, isDay: Boolean): View {
        val px = (sizeDp * context.resources.displayMetrics.density).toInt()
        return ImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(px, px)
            setImageDrawable(WeatherGlyphDrawable(context, code, isDay))
        }
    }
}
