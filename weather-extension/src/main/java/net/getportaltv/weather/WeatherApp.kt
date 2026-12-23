package net.getportaltv.weather

import android.app.Application
import android.content.Context
import com.portal.tv.text.Strings

class WeatherApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Strings.use(this)
    }
}
