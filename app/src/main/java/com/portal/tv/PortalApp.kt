package com.portal.tv

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import com.portal.tv.repo.ParentUnlock
import com.portal.tv.repo.Standby
import com.portal.tv.text.Strings

class PortalApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        Strings.use(this)
    }

    override fun onCreate() {
        super.onCreate()
        // Registered here, not by the activity, so a screen-off is noted even after the activity has been destroyed.
        // (Android doesn't deliver it to a receiver in the manifest.) It is missed if Portal isn't running as the
        // TV goes off; then a restart of the TV or a long time away is what brings the picker (see StandbyPolicy).
        registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_SCREEN_OFF) return
                Standby.screenWentOff(context)
                ParentUnlock.clear()
            }
        }, IntentFilter(Intent.ACTION_SCREEN_OFF), Context.RECEIVER_NOT_EXPORTED)
        // Started while the TV is already off, by a service or an update for example: that screen-off was missed.
        if (!getSystemService(PowerManager::class.java).isInteractive) Standby.screenWentOff(this)
    }
}
