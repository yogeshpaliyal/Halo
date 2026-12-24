package com.yogeshpaliyal.halo.overlay

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import java.lang.ref.WeakReference

/**
 * Invisible activity that lets Halo change the volume from the dial over other apps.
 *
 * Android ignores volume changes from an app with no visible activity unless its foreground
 * service qualifies. On some phones (OxygenOS on Android 16, issues #17 and #57) Halo's
 * foreground service never qualifies, even when it was started while Halo was on screen, so
 * every change from the dial is silently dropped. Only a visible activity helps there.
 *
 * So the dial opens this the first time a volume change is ignored, and it stays (invisible, on
 * top of the current app) while the dial is open, so every later change from the slider and the
 * mute button goes through. It sets the latest step the slider asked for as soon as it is on
 * screen, and closes when the dial closes ([release]). Halo may start an activity from the
 * background because it can draw over other apps, and its dial is on screen at that moment.
 *
 * It also re-starts the service while on screen, which gives the service "while in use" access
 * where that is enough on its own (stock Android after Halo was swiped from recents).
 */
class AudioAccessActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val closeLater = Runnable { close() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        noAnimation()
    }

    override fun onResume() {
        super.onResume()
        instance = WeakReference(this)
        launchedAt = 0L
        // On screen now: this re-start of the service is "while in use".
        runCatching {
            ContextCompat.startForegroundService(
                this,
                Intent(this, HaloService::class.java).setAction(HaloService.ACTION_AUDIO_ACCESS),
            )
        }.onFailure { Log.w(TAG, "Couldn't re-start the service", it) }
        applyPending()
        if (released) {
            close()
        } else {
            // Never linger over the user's app if the dial somehow doesn't say it closed.
            handler.removeCallbacks(closeLater)
            handler.postDelayed(closeLater, MAX_HOLD_MS)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(closeLater)
        if (instance?.get() === this) instance = null
        super.onDestroy()
    }

    /** Sets the latest volume step the dial asked for, now that an activity is on screen. */
    private fun applyPending() {
        val index = pendingIndex
        pendingIndex = -1
        if (index >= 0 && !SystemControls.setVolumeIndex(this, index)) {
            Log.w(TAG, "Volume still ignored with an activity on screen")
        }
    }

    private fun close() {
        handler.removeCallbacks(closeLater)
        if (instance?.get() === this) instance = null
        if (!isFinishing) finish()
        noAnimation()
    }

    @Suppress("DEPRECATION")
    private fun noAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        private const val TAG = "HaloVolume"
        /** Longest it stays on top of the user's app, in case the dial never says it closed. */
        private const val MAX_HOLD_MS = 20_000L
        /** A launch that hasn't shown up by then was blocked; the next ignored change tries again. */
        private const val LAUNCH_TIMEOUT_MS = 2_000L

        // All on the main thread: the dial, the service and this activity share it.
        private var instance: WeakReference<AudioAccessActivity>? = null
        /** Volume step to set once on screen, or -1. */
        private var pendingIndex = -1
        /** The dial closed: close as soon as the pending step is set. */
        private var released = false
        /** When the last launch was asked for, while it hasn't shown up yet (0 = none). */
        private var launchedAt = 0L

        /**
         * A volume change to [volumeIndex] was ignored. Sets it through the activity, opening it
         * if needed, and keeps it open until [release] so the next changes go through too.
         */
        fun hold(context: Context, volumeIndex: Int) {
            released = false
            pendingIndex = volumeIndex
            val open = instance?.get()
            if (open != null && !open.isFinishing) {
                open.applyPending()
                return
            }
            val now = SystemClock.elapsedRealtime()
            // Already on its way: it picks up the newest step when it shows.
            if (launchedAt != 0L && now - launchedAt < LAUNCH_TIMEOUT_MS) return
            launchedAt = now
            val intent = Intent(context, AudioAccessActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_NO_HISTORY,
                )
            runCatching { context.startActivity(intent) }
                .onFailure {
                    launchedAt = 0L
                    Log.w(TAG, "Couldn't open AudioAccessActivity", it)
                }
        }

        /** The dial closed. Closes the activity, after it has set a step still on its way. */
        fun release() {
            released = true
            instance?.get()?.close()
        }
    }
}
