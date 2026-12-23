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
        longAway: Boolean = false,
        profileCount: Int = 2,
        anyProfileHasCode: Boolean = false,
    ) = StandbyPolicy.showPicker(
        onboardingDone, screenWasOff, bootCount, lastBootCount, longAway, profileCount, anyProfileHasCode
    )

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

    // ---------- Closed by Android, so a screen-off may have been missed ----------

    private val hour = 60 * 60_000L

    @Test fun closedAndAwayForLong() = assertTrue(show(longAway = true))

    @Test fun awayForLongFollowsTheSameRules() {
        assertFalse(show(longAway = true, onboardingDone = false))
        assertFalse(show(longAway = true, profileCount = 1))
        assertTrue(show(longAway = true, profileCount = 1, anyProfileHasCode = true))
    }

    @Test fun aNightAwayIsLong() = assertTrue(StandbyPolicy.longAway(lastInFront = 20 * hour, now = 30 * hour))

    @Test fun aQuickRestartCrashOrUpdateIsNotLong() {
        assertFalse(StandbyPolicy.longAway(lastInFront = 20 * hour, now = 20 * hour + 5_000L))
        // Portal notes that it is in front every 15 minutes, so a crash looks at most that long.
        assertFalse(StandbyPolicy.longAway(lastInFront = 20 * hour, now = 20 * hour + 15 * 60_000L))
    }

    @Test fun aMovieIsNotLong() = assertFalse(StandbyPolicy.longAway(lastInFront = 0L, now = 5 * hour / 2))

    @Test fun longStartsExactlyAtTheThreshold() {
        assertFalse(StandbyPolicy.longAway(lastInFront = 1_000L, now = 1_000L + StandbyPolicy.LONG_AWAY_MS - 1))
        assertTrue(StandbyPolicy.longAway(lastInFront = 1_000L, now = 1_000L + StandbyPolicy.LONG_AWAY_MS))
    }

    @Test fun neverNotedIsNotLong() = assertFalse(StandbyPolicy.longAway(lastInFront = -1L, now = 30 * hour))

    @Test fun aTimeFromBeforeARestartIsLeftToTheBootCount() {
        // The time since the TV started begins again at zero with a restart.
        val away = StandbyPolicy.longAway(lastInFront = 30 * hour, now = 60_000L)
        assertFalse(away)
        assertTrue(show(longAway = away, bootCount = 6))
    }
}
