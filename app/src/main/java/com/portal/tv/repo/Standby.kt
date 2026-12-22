package com.portal.tv.repo

import android.content.Context
import android.provider.Settings

/** What Portal remembers about the TV having been off, until it next starts. [StandbyPolicy] decides what it means. */
object Standby {

    private const val PREFS = "portal_standby"
    private const val KEY_SCREEN_WAS_OFF = "screen_was_off"
    private const val KEY_LAST_BOOT_COUNT = "last_boot_count"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun screenWentOff(context: Context) {
        // Not during the first-run setup: there is no picker to come back to yet.
        if (Onboarding.isDone(context)) prefs(context).edit().putBoolean(KEY_SCREEN_WAS_OFF, true).apply()
    }

    fun screenWasOff(context: Context): Boolean = prefs(context).getBoolean(KEY_SCREEN_WAS_OFF, false)

    /** Whether Portal should start over at the profile picker. */
    fun needsPicker(context: Context): Boolean {
        val bootCount = bootCount(context)
        val profiles = ProfileManager.getAll(context)
        return StandbyPolicy.showPicker(
            onboardingDone = Onboarding.isDone(context),
            screenWasOff = screenWasOff(context),
            bootCount = bootCount,
            lastBootCount = prefs(context).getInt(KEY_LAST_BOOT_COUNT, bootCount),
            profileCount = profiles.size,
            anyProfileHasCode = profiles.any { ProfileCode.isSet(context, it.id) },
        )
    }

    /** The screen-off and any restart have been dealt with. */
    fun handled(context: Context) {
        prefs(context).edit()
            .putInt(KEY_LAST_BOOT_COUNT, bootCount(context))
            .remove(KEY_SCREEN_WAS_OFF)
            .apply()
    }

    private fun bootCount(context: Context) =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
}
