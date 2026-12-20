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
import android.view.View
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import com.portal.tv.kids.KidsMonitorService
import com.portal.tv.repo.KidsSchedule
import com.portal.tv.repo.Onboarding
import com.portal.tv.repo.ParentUnlock
import com.portal.tv.repo.ProfileCode
import com.portal.tv.repo.ProfileManager
import com.portal.tv.screensaver.ScreensaverFragment
import com.portal.tv.screensaver.ScreensaverSettings
import com.portal.tv.ui.HomeFragment
import com.portal.tv.ui.IntroAnimation
import com.portal.tv.ui.PinPad
import com.portal.tv.ui.OnboardingFragment
import com.portal.tv.ui.ProfilePickerFragment

class PortalActivity : FragmentActivity() {

    private val idleHandler = Handler(Looper.getMainLooper())
    private val idleRunnable = Runnable { onIdle() }

    private val standbyPrefs get() = getSharedPreferences("portal_viewing_session", MODE_PRIVATE)
    private var restartingForStandby = false

    private val standbyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!Onboarding.isDone(this@PortalActivity)) return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    standbyPrefs.edit().putBoolean(STANDBY_PENDING, true).commit()
                    ParentUnlock.clear()
                }
                Intent.ACTION_SCREEN_ON -> {
                    if (!needsStandbyPicker()) return
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        restartForStandby()
                    } else if (Settings.canDrawOverlays(this@PortalActivity) &&
                        packageManager.resolveActivity(
                            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                            PackageManager.MATCH_DEFAULT_ONLY
                        )?.activityInfo?.packageName == packageName
                    ) {
                        runCatching {
                            startActivity(Intent(this@PortalActivity, PortalActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP))
                        }
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val afterStandby = needsStandbyPicker()
        super.onCreate(if (afterStandby) null else savedInstanceState)
        setContentView(R.layout.activity_portal)
        registerReceiver(standbyReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }, Context.RECEIVER_NOT_EXPORTED)
        // Tidy up after updates that took videos out of the app, without slowing the start.
        kotlin.concurrent.thread(name = "video-tidy") {
            com.portal.tv.background.BackgroundRepository.removeStaleCopies(applicationContext)
            com.portal.tv.video.DownloadedVideos.repairAll(applicationContext)
        }

        if (savedInstanceState == null || afterStandby) {
            // Portal is starting afresh, so a parent's "skip bedtime tonight" from before no longer applies.
            com.portal.tv.repo.KidsSchedule.endBedtimeSkips(this)
            // Nothing works without a profile, so start by picking or creating one. A profile with
            // a code is asked for it again on a fresh start, so the picker comes first.
            com.portal.tv.repo.Onboarding.migrate(this)
            val onboarding = !com.portal.tv.repo.Onboarding.isDone(this)
            val active = ProfileManager.getActive(this)
            val toPicker = afterStandby || active == null || ProfileCode.isSet(this, active.id)
            val first = when {
                onboarding -> OnboardingFragment.forFirstRun()
                toPicker -> ProfilePickerFragment.forLaunch()
                else -> HomeFragment()
            }
            if (afterStandby) {
                KidsMonitorService.stop(this)
                KidsSchedule.endSession(this)
            }
            supportFragmentManager.beginTransaction()
                .replace(R.id.container, first, STANDBY_PICKER.takeIf { afterStandby })
                .commit()
            // A fresh start gets the ring intro, laid over whichever screen comes first. The setup has
            // no use for it: it is the first thing a new TV shows.
            if (!onboarding && !afterStandby) IntroAnimation.play(findViewById(android.R.id.content), expectHome = !toPicker)
        }
    }

    private fun needsStandbyPicker(): Boolean =
        standbyPrefs.getBoolean(STANDBY_PENDING, false) &&
            getSystemService(PowerManager::class.java).isInteractive && Onboarding.isDone(this)

    private fun restartForStandby() {
        if (restartingForStandby) return
        restartingForStandby = true
        IntroAnimation.current?.skip()
        findViewById<View>(R.id.container).visibility = View.INVISIBLE
        recreate()
    }

    override fun onResumeFragments() {
        super.onResumeFragments()
        if (needsStandbyPicker() && supportFragmentManager.findFragmentByTag(STANDBY_PICKER) == null) {
            restartForStandby()
        }
    }

    internal fun finishStandbySelection() {
        if (getSystemService(PowerManager::class.java).isInteractive && !restartingForStandby) {
            standbyPrefs.edit().remove(STANDBY_PENDING).apply()
        }
    }

    override fun onDestroy() {
        unregisterReceiver(standbyReceiver)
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
    }

    override fun onPause() {
        super.onPause()
        idleHandler.removeCallbacks(idleRunnable)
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
            this, "Enter ${profile.name}'s code",
            onDone = { pin ->
                asking = false
                if (ProfileCode.verify(this, profile.id, pin)) {
                    supportFragmentManager.popBackStack()
                    scheduleIdle()
                } else {
                    android.widget.Toast.makeText(this, "Wrong code", android.widget.Toast.LENGTH_SHORT).show()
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
    companion object {
        private const val STANDBY_PENDING = "standby_selection_required"
        internal const val STANDBY_PICKER = "standby_picker"
    }
}
