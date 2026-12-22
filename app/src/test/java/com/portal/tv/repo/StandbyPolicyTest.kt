package com.portal.tv.repo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StandbyPolicyTest {

    private fun show(
        onboardingDone: Boolean = true,
        screenWasOff: Boolean = false,
        bootCount: Int = 5,
        lastBootCount: Int = 5,
        profileCount: Int = 2,
        anyProfileHasCode: Boolean = false,
    ) = StandbyPolicy.showPicker(onboardingDone, screenWasOff, bootCount, lastBootCount, profileCount, anyProfileHasCode)

    @Test fun nothingHappenedSinceTheLastStart() = assertFalse(show())

    @Test fun screenWasOff() = assertTrue(show(screenWasOff = true))

    @Test fun tvRestarted() = assertTrue(show(bootCount = 6))

    @Test fun unreadableBootCountIsNotARestart() {
        assertFalse(show(bootCount = -1))
        assertFalse(show(lastBootCount = -1))
    }

    @Test fun neverDuringSetup() = assertFalse(show(onboardingDone = false, screenWasOff = true, bootCount = 6))

    @Test fun oneProfileWithoutACodeHasNothingToProtect() {
        assertFalse(show(screenWasOff = true, profileCount = 1))
        assertFalse(show(bootCount = 6, profileCount = 1))
    }

    @Test fun oneProfileWithACodeIsAskedForItAgain() =
        assertTrue(show(screenWasOff = true, profileCount = 1, anyProfileHasCode = true))
}
