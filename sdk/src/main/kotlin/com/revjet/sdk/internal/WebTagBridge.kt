package com.revjet.sdk.internal

import android.net.Uri
import android.os.Build
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import com.revjet.sdk.RevJetError
import com.revjet.sdk.logDebug
import org.json.JSONObject

/** The events that the ad document sends to the SDK. */
internal enum class BridgeEvent(
    val eventName: String,
) {
    ON_LOAD("onLoad"),
    ON_TRACKING_EVENT("onTrackingEvent"),
    ON_CLICK("onClick"),
    CLOSE("close"),
    LOG_DEBUG("logDebug"),
    ON_RESIZE("onResize"),
    ON_MRAID_INIT("onMRAIDInit"),
    ;

    companion object {
        fun from(name: String): BridgeEvent? = entries.firstOrNull { it.eventName == name }
    }
}

/**
 * Handles messages and navigation from the ad document.
 *
 * This class is a security boundary: it accepts messages only from the main frame of the ad document,
 * and doesn't let the document navigate to another page.
 */
internal class WebTagBridge(
    private val tag: WebBasedTag,
) : WebViewClient(),
    WebViewCompat.WebMessageListener {
    override fun onPostMessage(
        view: WebView,
        message: WebMessageCompat,
        sourceOrigin: Uri,
        isMainFrame: Boolean,
        replyProxy: JavaScriptReplyProxy,
    ) {
        if (!isFromAdDocument(sourceOrigin, isMainFrame)) {
            logDebug { "Ignoring a message from a frame that is not the ad document: $sourceOrigin" }
            return
        }

        val envelope = runCatching { JSONObject(message.data.orEmpty()) }.getOrNull() ?: return
        val event = BridgeEvent.from(envelope.optString("name"))

        if (event == null) {
            logDebug { "Unknown message from the ad document: ${envelope.optString("name")}" }
            return
        }

        handle(event, envelope.opt("body"))
    }

    /**
     * Subframes inherit the document's origin, so checking the origin isn't enough: only the main frame
     * is trusted.
     */
    private fun isFromAdDocument(
        sourceOrigin: Uri,
        isMainFrame: Boolean,
    ): Boolean {
        if (!isMainFrame) return false

        return isAdDocument(sourceOrigin)
    }

    private fun handle(
        event: BridgeEvent,
        body: Any?,
    ) {
        when (event) {
            BridgeEvent.ON_LOAD -> tag.onDocumentLoaded()

            BridgeEvent.ON_TRACKING_EVENT -> {
                val properties = body as? JSONObject
                if (properties == null) {
                    logDebug { "Tracking event without details: $body" }
                    tag.reportError(RevJetError.TrackingEventDetailsUnavailable())
                    return
                }

                tag.onTrackingEventReported(properties.toMap())
                logDebug { "Tracking event: $properties" }
            }

            BridgeEvent.ON_CLICK -> {
                val url = body as? String
                if (url.isNullOrEmpty()) {
                    logDebug { "Invalid URL in onClick: $body" }
                    tag.reportError(RevJetError.NoClickURL())
                    return
                }

                tag.openClick(url)
            }

            BridgeEvent.CLOSE -> tag.onClosedByCreative()

            BridgeEvent.LOG_DEBUG -> logDebug { "MRAID: $body" }

            BridgeEvent.ON_RESIZE -> {
                val height = (body as? Number)?.toFloat() ?: return
                tag.onHeightReported(height)
            }

            BridgeEvent.ON_MRAID_INIT -> tag.onMraidReady()
        }
    }

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean {
        val url = request.url?.toString().orEmpty()

        // A tap on a link is a click. Android reports whether a gesture started the navigation
        if (request.hasGesture() && request.isForMainFrame) {
            tag.openClick(url)
            return true
        }

        // Creatives render in subframes, which can navigate freely
        if (!request.isForMainFrame) return false

        if (!isAdDocument(request.url)) {
            logDebug { "Refusing to navigate the ad away to $url" }
            return true
        }

        return false
    }

    /** Without this override, Android stops the app when the renderer crashes. Requires Android 8. */
    @RequiresApi(Build.VERSION_CODES.O)
    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean {
        tag.onRenderProcessGone(view, detail.didCrash())
        return true
    }

    /** Whether the URL belongs to the ad document loaded by the SDK. */
    private fun isAdDocument(url: Uri?): Boolean {
        val expected = Uri.parse(tag.baseUrl)

        return url?.scheme == expected.scheme && url?.host == expected.host
    }

    private fun JSONObject.toMap(): Map<String, Any?> =
        keys().asSequence().associateWith { key -> if (isNull(key)) null else get(key) }
}
