package com.portal.tv.repo

/** When Portal starts over at the profile picker after the TV was off. Plain Kotlin, so it can be tested. */
object StandbyPolicy {
    /**
     * True when the screen went off, or the TV restarted, since Portal last started, and there is something for the
     * picker to protect: a second profile to have been left on, or a profile with a code. A boot count below zero
     * means it couldn't be read.
     */
    fun showPicker(
        onboardingDone: Boolean,
        screenWasOff: Boolean,
        bootCount: Int,
        lastBootCount: Int,
        profileCount: Int,
        anyProfileHasCode: Boolean,
    ): Boolean {
        if (!onboardingDone) return false
        val rebooted = bootCount >= 0 && lastBootCount >= 0 && bootCount != lastBootCount
        if (!screenWasOff && !rebooted) return false
        return profileCount > 1 || anyProfileHasCode
    }
}
