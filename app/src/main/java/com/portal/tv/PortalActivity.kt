package com.portal.tv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.KeyEvent
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import com.portal.tv.kids.KidsMonitorService
import com.portal.tv.repo.KidsSchedule
import com.portal.tv.repo.Onboarding
import com.portal.tv.repo.ProfileCode
import com.portal.tv.repo.ProfileManager
import com.portal.tv.repo.Standby
import com.portal.tv.screensaver.ScreensaverFragment
import com.portal.tv.screensaver.ScreensaverSettings
import com.portal.tv.text.str
import com.portal.tv.ui.HomeFragment
import com.portal.tv.ui.IntroAnimation
import com.portal.tv.ui.PinPad
import com.portal.tv.ui.OnboardingFragment
import com.portal.tv.ui.ProfilePickerFragment

class PortalActivity : FragmentActivity() {

    private val idleHandler = Handler(Looper.getMainLooper())
    private val idleRunnable = Runnable { onIdle() }

    /** Notes now and then that Portal is on screen, so a crash after hours on the home screen isn't taken for a long time away. */
    private val inFrontRunnable = object : Runnable {
        override fun run() {
            Standby.inFront(this@PortalActivity)
            idleHandler.postDelayed(this, IN_FRONT_EVERY_MS)
        }
    }

    /** Set once and never reset: recreate() replaces this activity with a new one. */
    private var restartingForStandby = false

    /** Comes back to the profile picker as the TV wakes. [PortalApp] is what notes that it went off. */
    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_SCREEN_ON || !needsStandbyPicker()) return
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) restartForStandby()
            else returnToPortal()
        }
    }

    /**
     * Brings Portal back over whatever app the TV woke into. Android only allows this with "Display over other apps",
     * and Portal only does it as the home app. Otherwise the picker appears the next time Portal is on screen.
     */
    private fun returnToPortal() {
        if (!Settings.canDrawOverlays(this)) return
        val home = packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
        if (home != packageName) return
        runCatching {
            startActivity(Intent(this, PortalActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }.onFailure { android.util.Log.w("Portal", "Couldn't return to Portal on wake", it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val afterStandby = Standby.needsPicker(this)
        // After standby, don't restore the screens that were open: they belong to whoever was using the TV.
        super.onCreate(if (afterStandby) null else savedInstanceState)
        setContentView(R.layout.activity_portal)
        registerReceiver(wakeReceiver, IntentFilter(Intent.ACTION_SCREEN_ON), Context.RECEIVER_NOT_EXPORTED)
        // Tidy up after updates that took videos out of the app, without slowing the start.
        kotlin.concurrent.thread(name = "video-tidy") {
            com.portal.tv.background.BackgroundRepository.removeStaleCopies(applicationContext)
            com.portal.tv.video.DownloadedVideos.repairAll(applicationContext)
        }

        if (savedInstanceState == null || afterStandby) startFresh(afterStandby)
        Standby.handled(this)
    }

    /** Puts up the first screen of a fresh start, or of the return from standby. */
    private fun startFresh(afterStandby: Boolean) {
        // Portal is starting afresh, so a parent's "skip bedtime tonight" from before no longer applies.
        KidsSchedule.endBedtimeSkips(this)
        // Nothing works without a profile, so start by picking or creating one. A profile with
        // a code is asked for it again on a fresh start, so the picker comes first.
        Onboarding.migrate(this)
        val onboarding = !Onboarding.isDone(this)
        val active = ProfileManager.getActive(this)
        val toPicker = afterStandby || active == null || ProfileCode.isSet(this, active.id)
        val first = when {
            onboarding -> OnboardingFragment.forFirstRun()
            toPicker -> ProfilePickerFragment.forLaunch()
            else -> HomeFragment()
        }
        if (afterStandby) {
            // Whoever had an app open is done with it: stop timing them.
            KidsMonitorService.stop(this)
            KidsSchedule.endSession(this)
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.container, first)
            .commit()
        // A fresh start gets the ring intro, laid over whichever screen comes first. The setup has
        // no use for it (it is the first thing a new TV shows), and nor does waking the TV.
        if (!onboarding && !afterStandby) IntroAnimation.play(findViewById(android.R.id.content), expectHome = !toPicker)
    }

    /** True when the screen has been off, is on again, and the picker is due. */
    private fun needsStandbyPicker(): Boolean {
        if (!Standby.screenWasOff(this) || !getSystemService(PowerManager::class.java).isInteractive) return false
        if (Standby.needsPicker(this)) return true
        // Nothing to protect: forget it, so adding a profile later doesn't act on an old screen-off.
        Standby.handled(this)
        return false
    }

    private fun restartForStandby() {
        if (restartingForStandby) return
        restartingForStandby = true
        IntroAnimation.current?.skip()
        recreate()
    }

    override fun onResumeFragments() {
        super.onResumeFragments()
        if (needsStandbyPicker()) restartForStandby()
    }

    override fun onDestroy() {
        unregisterReceiver(wakeReceiver)
        super.onDestroy()
    }

    // ---------- Screen saver ----------

    override fun onResume() {
        super.onResume()
        // Watching for severe weather alerts carries on while another app is open.
        com.portal.tv.alerts.SevereAlertService.ensureRunning(this)
        com.portal.tv.reminders.ReminderService.ensureRunning(this)
        // The weather comes from an extension that ships inside Portal: once setup is done, allow it if it has just arrived.
        // Asking to install it is done on the home screen, for an adult.
        // The Google Play build looks during setup too: its weather extension arrives from Google Play while setup waits for it.
        if (com.portal.tv.BuildConfig.PLAY || com.portal.tv.repo.Onboarding.isDone(this)) {
            kotlin.concurrent.thread(name = "bundled-extensions") { com.portal.tv.extensions.BundledExtension.onStart(applicationContext) }
        }
        // Keep the TV's start time in step with the screen saver's "Start after", which is the same for every
        // profile. Quietly: it only writes if Portal is already allowed to.
        com.portal.tv.adb.SelfSetup.syncStartAfterQuietly(this, ScreensaverSettings.idleMinutes(this))
        scheduleIdle()
        inFrontRunnable.run()
    }

    override fun onPause() {
        super.onPause()
        idleHandler.removeCallbacks(idleRunnable)
        idleHandler.removeCallbacks(inFrontRunnable)
        Standby.inFront(this)
    }

    /** Any key or touch restarts the idle countdown. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        scheduleIdle()
    }

    /**
     * Restarts the idle countdown. Used by windows of their own, such as the search panel, whose key presses and touches
     * never reach this activity, and by long jobs such as an answer being written or read aloud.
     */
    fun noteActivity() = scheduleIdle()

    /** The first key press only wakes the screen saver; it doesn't reach whatever is behind it. */
    // Lint wrongly calls this restricted: it is the platform Activity method, overridden here as usual.
    @android.annotation.SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Any key skips the intro, and is not passed on.
        IntroAnimation.current?.let {
            if (event.action == KeyEvent.ACTION_DOWN) it.skip()
            return true
        }
        if (isScreensaverShowing()) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                // The direction keys go to an extension that draws the screen saver and asked for them; every other key wakes the TV.
                val saver = supportFragmentManager.findFragmentById(R.id.container)?.view as? com.portal.tv.screensaver.ScreensaverView
                if (saver?.handleKey(event.keyCode) != true) leaveScreensaver()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isScreensaverShowing() =
        supportFragmentManager.findFragmentById(R.id.container) is ScreensaverFragment

    private fun scheduleIdle() {
        idleHandler.removeCallbacks(idleRunnable)
        val minutes = ScreensaverSettings.idleMinutes(this)
        if (minutes > 0) idleHandler.postDelayed(idleRunnable, minutes * 60_000L)
    }

    /** Starts only from the home screen, so it never interrupts setup, Settings or a PIN prompt. */
    private fun onIdle() {
        if (supportFragmentManager.findFragmentById(R.id.container) is HomeFragment) {
            // The search panel sits over the home screen. Typing, talking and answers all call noteActivity(), so if the
            // countdown still ran out the person has really gone; close the panel and let the screen saver start.
            supportFragmentManager.fragments.filterIsInstance<androidx.fragment.app.DialogFragment>()
                .forEach { it.dismissAllowingStateLoss() }
            startScreensaver()
        } else scheduleIdle()
    }

    /** Whether the running screen saver was started from Settings to look at it, which needs no code to leave. */
    private var previewing = false

    /** A code prompt for the active profile is open, so more key presses don't open another. */
    private var asking = false

    /**
     * Leave the screen saver. If the active profile has a code it is asked for first, and the saver stays up until
     * it is right. A wrong code or Cancel leaves the saver as it was; the next key press asks again.
     */
    private fun leaveScreensaver() {
        val profile = ProfileManager.getActive(this)
        if (previewing || profile == null || !ProfileCode.isSet(this, profile.id)) {
            supportFragmentManager.popBackStack()
            scheduleIdle()
            return
        }
        if (asking) return
        asking = true
        PinPad.ask(
            this, str(R.string.enter_code, profile.name),
            onDone = { pin ->
                asking = false
                if (ProfileCode.verify(this, profile.id, pin)) {
                    supportFragmentManager.popBackStack()
                    scheduleIdle()
                } else {
                    android.widget.Toast.makeText(this, str(R.string.wrong_code), android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            onCancel = { asking = false }
        )
    }

    fun startScreensaver(preview: Boolean = false) {
        if (isScreensaverShowing() || supportFragmentManager.isStateSaved) return
        previewing = preview
        supportFragmentManager.beginTransaction()
            .replace(R.id.container, ScreensaverFragment())
            .addToBackStack("screensaver")
            .commit()
    }

    private companion object {
        const val IN_FRONT_EVERY_MS = 15 * 60_000L
    }
}
