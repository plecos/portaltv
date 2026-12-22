package com.portal.tv

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.portal.tv.repo.ParentUnlock
import com.portal.tv.repo.Standby

class PortalApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // Registered here, not by the activity, so a screen-off is noted even after the activity has been destroyed.
        // (Android doesn't deliver it to a receiver in the manifest.) If the whole process is killed while the TV is
        // off, it is missed; only a restart of the TV is still noticed.
        registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_SCREEN_OFF) return
                Standby.screenWentOff(context)
                ParentUnlock.clear()
            }
        }, IntentFilter(Intent.ACTION_SCREEN_OFF), Context.RECEIVER_NOT_EXPORTED)
    }
}
