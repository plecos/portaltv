package net.getportaltv.weather

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView
import com.portal.tv.background.WeatherBackground
import net.getportaltv.weather.page.WeatherEffectView

/**
 * What opening Portal TV Weather by itself shows (from the TV's apps, or Google Play's Open button). The extension has no screen
 * of its own: it is Portal TV's weather source and weather page. So this says that, and offers to open Portal, or, when Portal
 * isn't installed, where to get it.
 */
class InfoActivity : Activity() {

    private companion object {
        const val PORTAL = "com.portal.tv"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_info)
        // A daytime sky with drifting clouds. Daytime always: the night sky would fetch a photo of the moon.
        findViewById<WeatherEffectView>(R.id.info_sky).show(WeatherBackground.Kind.PARTLY_CLOUDY, isDay = true)
    }

    override fun onResume() {
        super.onResume()
        // Looked at again each time: Portal may have been installed meanwhile.
        val title = findViewById<TextView>(R.id.info_card_title)
        val text = findViewById<TextView>(R.id.info_card_text)
        val action = findViewById<TextView>(R.id.info_action)
        val qrs = findViewById<View>(R.id.info_qrs)
        val open = packageManager.getLeanbackLaunchIntentForPackage(PORTAL) ?: packageManager.getLaunchIntentForPackage(PORTAL)
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PORTAL"))
        when {
            open != null -> {
                title.text = "Portal TV is installed"
                text.text = "Open it to see the weather. If it isn't showing, choose Portal TV Weather in Portal's Settings, Weather."
                action.text = "Open Portal TV"
                action.visibility = View.VISIBLE
                action.setOnClickListener { runCatching { startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() } }
                qrs.visibility = View.GONE
            }
            store.resolveActivity(packageManager) != null -> {
                title.text = "Get Portal TV"
                text.text = "A free, quieter home screen for Android TV and Google TV. No ads, no tracking."
                action.text = "Get it on Google Play"
                action.visibility = View.VISIBLE
                action.setOnClickListener { runCatching { startActivity(store.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                qrs.visibility = View.VISIBLE
            }
            else -> {
                // No Google Play on this TV: the codes are the way, from a phone.
                title.text = "Get Portal TV"
                text.text = "A free, quieter home screen for Android TV and Google TV. Scan a code with your phone to get it."
                action.visibility = View.GONE
                qrs.visibility = View.VISIBLE
            }
        }
        if (action.visibility == View.VISIBLE) action.requestFocus()
    }
}
