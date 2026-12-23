package com.portal.tv.repo

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** What Portal remembers about the TV having been off, until it next starts. [StandbyPolicy] decides what it means. */
object Standby {

    private const val PREFS = "portal_standby"
    private const val KEY_SCREEN_WAS_OFF = "screen_was_off"
    private const val KEY_LAST_BOOT_COUNT = "last_boot_count"
    private const val KEY_LAST_IN_FRONT = "last_in_front"

    /** Portal has been on screen since its process started, so a screen-off from then on is seen as it happens. */
    private var startedInThisProcess = false

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun screenWentOff(context: Context) {
        // Not during the first-run setup: there is no picker to come back to yet.
        if (Onboarding.isDone(context)) prefs(context).edit().putBoolean(KEY_SCREEN_WAS_OFF, true).apply()
    }

    fun screenWasOff(context: Context): Boolean = prefs(context).getBoolean(KEY_SCREEN_WAS_OFF, false)

    /** Portal is on screen now. Kept for the next start, in case Android closes Portal and the screen-off is missed. */
    fun inFront(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_IN_FRONT, SystemClock.elapsedRealtime()).apply()
    }

    /** Whether Portal should start over at the profile picker. */
    fun needsPicker(context: Context): Boolean {
        val bootCount = bootCount(context)
        val profiles = ProfileManager.getAll(context)
        return StandbyPolicy.showPicker(
            onboardingDone = Onboarding.isDone(context),
            screenWasOff = screenWasOff(context),
            bootCount = bootCount,
            lastBootCount = prefs(context).getInt(KEY_LAST_BOOT_COUNT, bootCount),
            longAway = !startedInThisProcess && StandbyPolicy.longAway(
                lastInFront = prefs(context).getLong(KEY_LAST_IN_FRONT, -1L),
                now = SystemClock.elapsedRealtime(),
            ),
            profileCount = profiles.size,
            anyProfileHasCode = profiles.any { ProfileCode.isSet(context, it.id) },
        )
    }

    /** The screen-off, any restart and any long time away have been dealt with. */
    fun handled(context: Context) {
        startedInThisProcess = true
        prefs(context).edit()
            .putInt(KEY_LAST_BOOT_COUNT, bootCount(context))
            .remove(KEY_SCREEN_WAS_OFF)
            .apply()
    }

    private fun bootCount(context: Context) =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
}
