package com.portal.tv.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.portal.tv.R
import com.portal.tv.extensions.BundledExtension
import com.portal.tv.extensions.CatalogInstaller
import com.portal.tv.repo.ProfileManager
import com.portal.tv.text.str

/**
 * For a Portal that was upgraded (setup isn't shown again): the weather now comes from an extension that ships inside Portal,
 * so the home screen explains that once and asks whether to install it. Nothing is installed without the person choosing Install,
 * and Android still asks to confirm. A person who chooses Not now (or Back) isn't asked again; Settings, Weather installs it later.
 */
object WeatherOffer {

    @Volatile private var showing: PortalDialog? = null
    @Volatile private var waitingForPermission = false

    /** Looks, off the main thread, whether to ask, and asks from an adult's home screen. Kids are never asked. */
    fun checkAndShow(activity: Activity) {
        val app = activity.applicationContext
        if (ProfileManager.getActive(app)?.isKids != false) return
        if (showing?.isShowing == true) return
        kotlin.concurrent.thread(name = "weather-offer") {
            // Back from Android's "Install unknown apps" page, now allowed: carry straight on to the install.
            if (waitingForPermission && CatalogInstaller.canInstall(app)) {
                waitingForPermission = false
                activity.runOnUiThread { if (!activity.isFinishing) install(activity) }
                return@thread
            }
            waitingForPermission = false
            if (BundledExtension.needsOffer(app)) {
                activity.runOnUiThread { if (!activity.isFinishing && showing?.isShowing != true) show(activity) }
            }
        }
    }

    private fun show(activity: Activity) {
        BundledExtension.markOffered(activity)
        showing = PortalDialog.Builder(activity)
            .setTitle(str(R.string.weather_now_extension))
            .setMessage(
                str(R.string.portals_weather_now_comes_from_extension)
            )
            .setPositiveButton(str(R.string.install)) { _, _ -> install(activity) }
            .setNegativeButton(str(R.string.not_now)) { _, _ -> BundledExtension.setDeclined(activity, true) }
            .setOnCancelListener { BundledExtension.setDeclined(activity, true) }
            .show()
    }

    private fun install(activity: Activity) {
        val app = activity.applicationContext
        kotlin.concurrent.thread(name = "weather-install") {
            val result = BundledExtension.installIfNeeded(app, force = true)
            activity.runOnUiThread {
                val say = when (result) {
                    BundledExtension.Result.STARTED -> str(R.string.confirm_install_on_screen_android_shows_2)
                    BundledExtension.Result.UP_TO_DATE -> str(R.string.weather_extension_already_installed)
                    BundledExtension.Result.NOT_ALLOWED -> {
                        waitingForPermission = true
                        runCatching {
                            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")))
                        }.onFailure { waitingForPermission = false }
                        str(R.string.select_portals_switch_turn_on_then_press)
                    }
                    BundledExtension.Result.FOREIGN -> str(R.string.another_app_uses_weather_extensions_name)
                    else -> str(R.string.copy_portal_doesnt_have_weather_extension_2)
                }
                Toast.makeText(app, say, Toast.LENGTH_LONG).show()
            }
        }
    }
}
