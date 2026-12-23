package com.revjet.sdk.internal

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import java.lang.ref.WeakReference

/**
 * Tracks how much of a view is visible and reports changes.
 *
 * Exposure is checked when the view tree is drawn or scrolled, when the ad's activity leaves the
 * foreground, and periodically. The periodic check detects changes that trigger no callback, such as an
 * ancestor moving.
 *
 * MRAID 3.0 §4.1.1 requires at least five checks per second, and changes to be delivered within 200 ms.
 * The period is half of that, to leave time for delivery. According to §7.5, an activity is in the
 * foreground from `onResume` to `onPause`.
 */
internal class ExposureTracker(
    view: View,
    private val periodMs: Long = PERIOD_MS,
    private val onChange: (ExposureData) -> Unit,
) {
    private val trackedView = WeakReference(view)
    private val handler = Handler(Looper.getMainLooper())

    /**
     * The lifecycle that determines whether the ad is in the foreground: the activity's, or the
     * process's if the view has no activity.
     *
     * The activity is found through the view's parents after it is attached. The WebView can't provide
     * it, because it uses the application context to support preloading.
     */
    private var host: WeakReference<Activity>? = null

    private var isTracking = false
    private var isForeground = true
    private var lastCheckMs = 0L

    private val preDrawListener =
        ViewTreeObserver.OnPreDrawListener {
            checkIfDue()
            true
        }

    private val scrollListener = ViewTreeObserver.OnScrollChangedListener { checkIfDue() }

    private val activityCallbacks =
        object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (activity === host?.get()) enterForeground()
            }

            override fun onActivityPaused(activity: Activity) {
                if (activity === host?.get()) leaveForeground()
            }

            override fun onActivityCreated(
                activity: Activity,
                savedInstanceState: Bundle?,
            ) = Unit

            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(
                activity: Activity,
                outState: Bundle,
            ) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        }

    private val processObserver =
        object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = enterForeground()

            override fun onStop(owner: LifecycleOwner) = leaveForeground()
        }

    private val poll =
        object : Runnable {
            override fun run() {
                check()
                handler.postDelayed(this, periodMs)
            }
        }

    /** Starts tracking. Calling this method again has no effect. */
    fun start() {
        if (isTracking) return

        val view = trackedView.get() ?: return
        isTracking = true

        view.viewTreeObserver.addOnPreDrawListener(preDrawListener)
        view.viewTreeObserver.addOnScrollChangedListener(scrollListener)
        val activity = view.hostActivity()
        host = activity?.let(::WeakReference)
        if (activity != null) {
            activity.application.registerActivityLifecycleCallbacks(activityCallbacks)
        } else {
            ProcessLifecycleOwner.get().lifecycle.addObserver(processObserver)
        }

        startPolling()
        check()
    }

    fun stop() {
        if (!isTracking) return
        isTracking = false

        trackedView.get()?.viewTreeObserver?.let { observer ->
            if (observer.isAlive) {
                observer.removeOnPreDrawListener(preDrawListener)
                observer.removeOnScrollChangedListener(scrollListener)
            }
        }
        val activity = host?.get()
        if (activity != null) {
            activity.application.unregisterActivityLifecycleCallbacks(activityCallbacks)
        } else {
            ProcessLifecycleOwner.get().lifecycle.removeObserver(processObserver)
        }
        stopPolling()
    }

    private fun enterForeground() {
        isForeground = true
        startPolling()
        check()
    }

    private fun leaveForeground() {
        isForeground = false
        stopPolling()

        // Nothing is visible while the activity isn't in the foreground
        onChange(ExposureData.ZERO)
    }

    private fun startPolling() {
        stopPolling()
        handler.postDelayed(poll, periodMs)
    }

    private fun stopPolling() = handler.removeCallbacks(poll)

    /** Limits checks to one per [periodMs], because pre-draw is called for every frame. */
    private fun checkIfDue() {
        val now = SystemClock.uptimeMillis()
        if (now - lastCheckMs < periodMs) return

        check()
    }

    private fun check() {
        if (!isTracking || !isForeground) return

        lastCheckMs = SystemClock.uptimeMillis()
        val view = trackedView.get() ?: return

        onChange(ViewExposure.calculate(view))
    }

    private companion object {
        const val PERIOD_MS = 100L
    }
}

/** The activity that shows the view, from the nearest parent with an activity context. */
private fun View.hostActivity(): Activity? =
    generateSequence(this) { it.parent as? View }.firstNotNullOfOrNull { it.context.findActivity() }

/** The activity of a context, unwrapping any context wrappers. */
private fun Context.findActivity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.firstNotNullOfOrNull { it as? Activity }
