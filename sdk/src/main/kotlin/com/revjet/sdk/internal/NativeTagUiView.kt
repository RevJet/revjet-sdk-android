package com.revjet.sdk.internal

import android.annotation.SuppressLint
import android.content.Context
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import com.revjet.sdk.NativeTagResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Hosts the app's view for a native ad, and reports its taps and exposure. */
@SuppressLint("ViewConstructor")
internal class NativeTagUiView(
    context: Context,
    private val model: NativeTag,
    private val onResponse: (NativeTagResponse) -> View?,
) : FrameLayout(context),
    TagContentView {
    override val view: View get() = this

    private val progress =
        ProgressBar(context).apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }

    private var adContent: View? = null
    private var tracker: ExposureTracker? = null
    private var scope: CoroutineScope? = null

    /**
     * Detects taps, but not scrolls. Touches are only observed, so the ad's own controls keep working.
     */
    private val gestureDetector =
        GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapUp(event: MotionEvent): Boolean {
                    model.handleClick(event.x to event.y, width.toFloat() to height.toFloat())

                    return false
                }
            },
        )

    init {
        addView(progress)
        // Handle the touch if the ad's view doesn't, so that the rest of the gesture is received
        isClickable = true
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)

        return super.dispatchTouchEvent(event)
    }

    override fun onHostAttached() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { this.scope = it }

        scope.launch {
            model.isLoading.collect { isLoading ->
                progress.visibility = if (isLoading) VISIBLE else GONE
            }
        }
        scope.launch {
            model.response.filterNotNull().collect { response -> show(onResponse(response)) }
        }
        scope.launch {
            model.isLoaded.collect { if (it) startTracking() }
        }

        startTracking()
    }

    override fun onHostDetached() {
        tracker?.stop()
        tracker = null
        scope?.cancel()
        scope = null
    }

    private fun show(content: View?) {
        adContent?.let { removeView(it) }
        adContent = content ?: return

        addView(content, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        progress.visibility = GONE

        // Track the ad's own view from now on
        tracker?.stop()
        tracker = null
        startTracking()
    }

    /**
     * Tracks the app's view for the ad, or this view if the ad is drawn elsewhere, as in Compose.
     */
    private fun startTracking() {
        if (!isAttachedToWindow || !model.isLoaded.value) return
        if (tracker != null) return

        tracker = ExposureTracker(adContent ?: this) { model.updateExposure(it) }.also { it.start() }
    }
}
