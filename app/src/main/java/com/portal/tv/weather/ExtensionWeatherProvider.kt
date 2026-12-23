package com.portal.tv.weather

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import android.util.Log
import com.portal.tv.R
import com.portal.tv.extensions.Capability
import com.portal.tv.extensions.ExtensionRegistry
import com.portal.tv.extensions.TextSafety
import com.portal.tv.text.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume

/**
 * Weather from an extension. Each time Portal wants weather it checks the extension is still installed, still signed by who
 * was allowed and still allowed to be a weather source, asks it, and keeps the answer only if [WeatherValidator] accepts it.
 * No other source stands in when it can't answer: Portal keeps showing what it had, marked as old.
 */
class ExtensionWeatherProvider(
    private val context: Context,
    private val packageName: String,
    override val name: String
) : WeatherProvider {

    private val app = context.applicationContext

    /** What an extension sent back: JSON, or the bytes of a picture. */
    private class Reply(val json: String?, val image: ByteArray?)

    override suspend fun fetchReport(place: WeatherPlace): ProviderResult<WeatherReport> {
        val (answer, _) = ask(WeatherProtocol.MSG_REPORT) { putPlace(place) }
        return when (answer) {
            is ProviderResult.Failed -> answer
            is ProviderResult.Ok -> answer.value.json?.let { WeatherValidator.report(it, place) }?.let { ProviderResult.Ok(it) }
                ?: ProviderResult.Failed(UNUSABLE)
        }
    }

    override suspend fun fetchAlerts(place: WeatherPlace): ProviderResult<List<WeatherAlert>> {
        val (answer, shownAs) = ask(WeatherProtocol.MSG_ALERTS) { putPlace(place) }
        return when (answer) {
            is ProviderResult.Failed -> answer
            is ProviderResult.Ok -> answer.value.json?.let { WeatherValidator.alerts(it, packageName, shownAs) }?.let { ProviderResult.Ok(it) }
                ?: ProviderResult.Failed(UNUSABLE)
        }
    }

    override suspend fun searchCities(query: String): ProviderResult<List<WeatherCity>> {
        val (answer, _) = ask(WeatherProtocol.MSG_SEARCH_CITIES) { putString(WeatherProtocol.KEY_QUERY, query) }
        return when (answer) {
            is ProviderResult.Failed -> answer
            is ProviderResult.Ok -> answer.value.json?.let { WeatherValidator.cities(it) }?.let { ProviderResult.Ok(it) }
                ?: ProviderResult.Failed(UNUSABLE)
        }
    }

    override suspend fun radarIndex(place: WeatherPlace): ProviderResult<RadarIndex> {
        val (answer, _) = ask(WeatherProtocol.MSG_RADAR_INDEX) { putPlace(place) }
        return when (answer) {
            is ProviderResult.Failed -> answer
            is ProviderResult.Ok -> answer.value.json?.let { WeatherValidator.radar(it) }?.let { ProviderResult.Ok(it) }
                ?: ProviderResult.Failed(UNUSABLE)
        }
    }

    override suspend fun radarImage(ref: String, zoom: Int, x0: Double, y0: Double, w: Int, h: Int): ProviderResult<ByteArray> {
        val (answer, _) = ask(WeatherProtocol.MSG_RADAR_IMAGE) {
            putString(WeatherProtocol.KEY_REF, ref)
            putInt(WeatherProtocol.KEY_ZOOM, zoom)
            putDouble(WeatherProtocol.KEY_X, x0)
            putDouble(WeatherProtocol.KEY_Y, y0)
            putInt(WeatherProtocol.KEY_W, w)
            putInt(WeatherProtocol.KEY_H, h)
        }
        return when (answer) {
            is ProviderResult.Failed -> answer
            is ProviderResult.Ok -> answer.value.image?.takeIf { WeatherValidator.png(it, w, h) }?.let { ProviderResult.Ok(it) }
                ?: ProviderResult.Failed(UNUSABLE)
        }
    }

    /** Where the TV is, as far as a source outside Portal is told: a hundredth of a degree, about 1 km. */
    private fun Bundle.putPlace(place: WeatherPlace) {
        putDouble(WeatherProtocol.KEY_LAT, WeatherProtocol.rounded(place.lat))
        putDouble(WeatherProtocol.KEY_LON, WeatherProtocol.rounded(place.lon))
        place.city?.let { putString(WeatherProtocol.KEY_CITY, it) }
    }

    /** The extension's raw answer to the question [fill] builds, or why there is none; and the name to show it under. */
    private suspend fun ask(what: Int, fill: Bundle.() -> Unit): Pair<ProviderResult<Reply>, String> {
        // Checked again now: still installed, still signed by who was allowed, still allowed to supply the weather.
        val ext = withContext(Dispatchers.IO) { ExtensionRegistry.find(context, packageName) }
        val service = ext?.weatherService
        if (ext == null || service == null || Capability.WEATHER_SOURCE !in ext.granted) {
            return ProviderResult.Failed(str(R.string.isnt_available)) to name
        }
        val result = try {
            withTimeout(WeatherProtocol.ANSWER_TIMEOUT_MS) { exchange(service, what, fill) }
        } catch (e: TimeoutCancellationException) {
            ProviderResult.Failed(str(R.string.didnt_answer))
        }
        return result to ext.name
    }

    private suspend fun exchange(service: String, what: Int, fill: Bundle.() -> Unit): ProviderResult<Reply> =
        suspendCancellableCoroutine { cont ->
            var connection: ServiceConnection? = null
            // Timing only, so a slow start of the extension can be told from a slow answer.
            val started = SystemClock.elapsedRealtime()
            fun since() = SystemClock.elapsedRealtime() - started
            fun finish(result: ProviderResult<Reply>) {
                if (!cont.isActive) return
                Log.i(LOG, "weather question $what finished after ${since()} ms: " + if (result is ProviderResult.Ok) "answered" else (result as ProviderResult.Failed).reason)
                connection?.let { runCatching { app.unbindService(it) } }
                cont.resume(result)
            }
            val replies = Messenger(object : Handler(Looper.getMainLooper()) {
                override fun handleMessage(msg: Message) {
                    if (msg.what != WeatherProtocol.MSG_REPLY) return
                    // Only the three named keys are read, each with its own typed getter; the rest of the message is never looked at.
                    val data = msg.data
                    val json = data?.getString(WeatherProtocol.KEY_JSON)
                    val image = data?.getByteArray(WeatherProtocol.KEY_IMAGE)
                    val error = data?.getString(WeatherProtocol.KEY_ERROR)
                    finish(
                        when {
                            json != null || image != null -> ProviderResult.Ok(Reply(json, image))
                            else -> ProviderResult.Failed(error?.trim()?.takeIf { it.isNotEmpty() && it.length <= WeatherProtocol.MAX_ERROR && TextSafety.isPlain(it) } ?: str(R.string.had_no_answer))
                        }
                    )
                }
            })
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                    Log.i(LOG, "weather service connected after ${since()} ms")
                    val request = Message.obtain(null, what).apply {
                        replyTo = replies
                        data = Bundle().apply(fill)
                    }
                    if (runCatching { Messenger(binder).send(request) }.isFailure) finish(ProviderResult.Failed(str(R.string.portal_couldnt_reach_2)))
                }
                override fun onServiceDisconnected(name: ComponentName) = finish(ProviderResult.Failed(str(R.string.stopped_2)))
                override fun onBindingDied(name: ComponentName) = finish(ProviderResult.Failed(str(R.string.stopped_2)))
                override fun onNullBinding(name: ComponentName) = finish(ProviderResult.Failed(str(R.string.didnt_offer_weather)))
            }
            connection = conn
            cont.invokeOnCancellation { runCatching { app.unbindService(conn) } }
            Log.i(LOG, "weather question $what: binding")
            val bound = runCatching {
                app.bindService(Intent(WeatherProtocol.ACTION).setComponent(ComponentName(packageName, service)), conn, Context.BIND_AUTO_CREATE)
            }.getOrDefault(false)
            if (!bound) finish(ProviderResult.Failed(str(R.string.portal_couldnt_connect_2)))
        }

    private companion object {
        val UNUSABLE: String get() = str(R.string.its_weather_couldnt_used)
        const val LOG = "PortalWeatherHost"
    }
}
