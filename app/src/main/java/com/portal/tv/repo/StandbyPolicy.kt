package com.portal.tv.repo

/** When Portal starts over at the profile picker after the TV was off. Plain Kotlin, so it can be tested. */
object StandbyPolicy {
    /**
     * How long away from Portal counts as the TV having been off, when Portal wasn't running to see for itself. Longer
     * than most movies, so coming back from one rarely asks; shorter than a school day, a work day or a night.
     */
    const val LONG_AWAY_MS = 3 * 60 * 60_000L

    /**
     * True when Portal was last in front [LONG_AWAY_MS] or more ago. Both times are milliseconds since the TV started, so
     * changing the clock makes no difference. A [lastInFront] below zero means it was never noted, and one later than
     * [now] is from before a restart of the TV, which the boot count notices.
     */
    fun longAway(lastInFront: Long, now: Long): Boolean = lastInFront >= 0 && now - lastInFront >= LONG_AWAY_MS

    /**
     * True when the screen went off, the TV restarted, or Portal was closed and away for long, since Portal last started,
     * and there is something for the picker to protect: a second profile to have been left on, or a profile with a code.
     * A boot count below zero means it couldn't be read.
     */
    fun showPicker(
        onboardingDone: Boolean,
        screenWasOff: Boolean,
        bootCount: Int,
        lastBootCount: Int,
        longAway: Boolean,
        profileCount: Int,
        anyProfileHasCode: Boolean,
    ): Boolean {
        if (!onboardingDone) return false
        val rebooted = bootCount >= 0 && lastBootCount >= 0 && bootCount != lastBootCount
        if (!screenWasOff && !rebooted && !longAway) return false
        return profileCount > 1 || anyProfileHasCode
    }
}
