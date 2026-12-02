package com.revjet.sdk.internal

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ProgressBar
import com.revjet.sdk.RevJetError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Shows a web-based ad: the web view the tag owns. */
@SuppressLint("ViewConstructor")
internal class WebBasedTagUiView(
    context: Context,
    private val model: WebBasedTag,
) : FrameLayout(context),
    TagContentView {
    override val view: View get() = this

    private val progress =
        ProgressBar(context).apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }

    private var tracker: ExposureTracker? = null
    private var scope: CoroutineScope? = null

    /** Null where no WebView can host the ad; the tag reports why through `onError`. */
    private var webView: WebView? = null

    init {
        addView(progress)

        // A renderer that died takes its web view with it, and a reload brings a new one
        model.onWebViewChanged = ::show
        try {
            show(model.webView)
        } catch (_: RevJetError) {
            show(null)
        }
    }

    private fun show(view: WebView?) {
        if (view === webView) return

        tracker?.stop()
        tracker = null
        webView?.let { removeView(it) }
        webView = view

        if (view != null) {
            (view.parent as? ViewGroup)?.removeView(view)
            addView(view, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            if (scope != null) startTracking(view)
        }
    }

    private fun startTracking(view: WebView) {
        tracker = ExposureTracker(view) { model.notifyExposureChange(it) }.also { it.start() }
    }

    override fun onHostAttached() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { this.scope = it }

        scope.launch {
            model.isLoading.collect { isLoading ->
                progress.visibility = if (isLoading) VISIBLE else GONE
            }
        }

        webView?.let(::startTracking)
    }

    override fun onHostDetached() {
        tracker?.stop()
        tracker = null
        scope?.cancel()
        scope = null
    }
}
