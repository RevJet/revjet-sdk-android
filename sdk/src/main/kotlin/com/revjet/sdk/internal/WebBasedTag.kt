package com.revjet.sdk.internal

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.revjet.sdk.Constants
import com.revjet.sdk.DebugMode
import com.revjet.sdk.Option
import com.revjet.sdk.RevJetError
import com.revjet.sdk.RevJetSDK
import com.revjet.sdk.domain
import com.revjet.sdk.hasCustomDomain
import com.revjet.sdk.jsLiteral
import com.revjet.sdk.logDebug
import com.revjet.sdk.queryItems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A tag whose creative is shown in a WebView and uses MRAID.
 */
internal class WebBasedTag(
    context: Context,
    events: TagEvents,
    private val tag: String,
    private val key: String,
    private val plcId: String?,
    private val isScrollEnabled: Boolean,
    private val updateDynamicHeight: Boolean,
    private val debugMode: DebugMode?,
    private val options: List<Option>,
    private val customParameters: Map<String, String>,
    reloadsOnReachable: Boolean,
    scope: CoroutineScope = mainScope(),
    private val hasRequiredWebViewFeatures: () -> Boolean = {
        WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    },
) : TagModel(context, events, reloadsOnReachable, scope) {
    /** Whether MRAID is ready in the ad document. */
    var isReady: Boolean = false
        private set

    private var placementType = Mraid.PlacementType.INLINE
    private var viewState = Mraid.ViewState.DEFAULT

    private var lastExposure: ExposureData? = null
    private var lastNotifiedExposure: ExposureData? = null
    private var lastNotifiedPosition: Rect? = null

    private val bridge = WebTagBridge(this)

    /** The origin of the ad document. The bridge accepts messages only from this origin. */
    val baseUrl: String get() = "${Constants.HTTPS}://${options.domain}"

    private var createdWebView: WebView? = null

    /** The script that defines `MRAID_ENV` and `mraid` in [createdWebView], replaced for each load. */
    private var mraidScript: ScriptHandler? = null

    /**
     * The WebView that shows the ad, created on first use. This lets a tag be preloaded before it has a
     * view.
     */
    @get:SuppressLint("SetJavaScriptEnabled")
    val webView: WebView
        get() =
            createdWebView ?: createWebView().also {
                createdWebView = it
                onWebViewChanged?.invoke(it)
            }

    /** Called when the WebView is created or discarded, so that the view showing it can update. */
    var onWebViewChanged: ((WebView?) -> Unit)? = null

    /**
     * @throws RevJetError.WebViewUnsupported or [RevJetError.WebViewUnavailable]. Exceptions from the
     *   WebView provider are wrapped, so they don't reach the app.
     */
    private fun createWebView(): WebView =
        try {
            newWebView()
        } catch (error: RevJetError) {
            throw error
        } catch (error: Exception) {
            throw RevJetError.WebViewUnavailable(error)
        }

    private fun newWebView(): WebView {
        // Without these features, the SDK can't distinguish the ad document from other content
        if (!hasRequiredWebViewFeatures()) throw RevJetError.WebViewUnsupported()

        return WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

            isVerticalScrollBarEnabled = isScrollEnabled
            isHorizontalScrollBarEnabled = false
            isScrollContainer = isScrollEnabled
            setBackgroundColor(0)

            webViewClient = bridge

            WebViewCompat.addWebMessageListener(this, BRIDGE_OBJECT, setOf(baseUrl), bridge)
            // This setting applies to the entire process. Only turn it on, to keep the app's own choice
            if (RevJetSDK.isDebugEnabled) WebView.setWebContentsDebuggingEnabled(true)
        }
    }

    override fun load() {
        scope.launch {
            state.isClosedByUser.value = false
            isReady = false
            lastExposure = null
            lastNotifiedExposure = null
            lastNotifiedPosition = null
            state.isLoaded.value = false
            state.isLoading.value = true

            val (advertisingId, isLimitAdTrackingEnabled) = AdvertisingId.read(context)
            val stored = withContext(Dispatchers.IO) { PrivacySignals.stored(context) }
            val identity = Identity.of(context.packageName, advertisingId, isLimitAdTrackingEnabled, stored)

            val view =
                try {
                    AdRequest.validate(tag, key, options)
                    webView
                } catch (error: RevJetError) {
                    // Report invalid requests and unsupported devices to the app
                    state.isLoading.value = false
                    events.onError(error)

                    return@launch
                }

            // Replace the script, so the creative sees the current privacy choices
            mraidScript?.remove()
            mraidScript =
                WebViewCompat.addDocumentStartJavaScript(
                    view,
                    Mraid.script(context, identity),
                    setOf(baseUrl),
                )

            events.onBeforeLoad()
            view.loadDataWithBaseURL("$baseUrl/", script(identity), "text/html", "utf-8", null)
        }
    }

    /**
     * Discards the WebView after its renderer stopped. The WebView can't be used again, and keeping it
     * would stop the app.
     */
    fun onRenderProcessGone(
        view: WebView,
        didCrash: Boolean,
    ) {
        if (view !== createdWebView) return

        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
        createdWebView = null
        mraidScript = null
        onWebViewChanged?.invoke(null)

        isReady = false
        state.isLoaded.value = false
        state.isLoading.value = false
        events.onError(RevJetError.WebViewRenderProcessGone(didCrash))
    }

    override fun destroy() {
        createdWebView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        createdWebView = null
        mraidScript = null
        super.destroy()
    }

    /**
     * Returns the HTML that loads the creative through the JavaScript tag.
     *
     * @param identity sent as tag properties, which the JavaScript tag adds to its ad request.
     */
    fun script(identity: Identity): String {
        val debug = debugMode?.let { "debug: ${JsLiteral.string(it.value)}," }.orEmpty()
        val customDomain =
            if (options.hasCustomDomain) {
                "custom_domain: ${JsLiteral.string(options.domain)},"
            } else {
                ""
            }

        return template()
            .replace("{{DOMAIN}}", options.domain)
            .replace("{{TAG}}", JsLiteral.string(tag))
            .replace("{{KEY}}", JsLiteral.string(key))
            .replace("{{DEBUG}}", debug)
            .replace("{{PLC_ID}}", JsLiteral.string(plcId.orEmpty()))
            .replace("{{CUSTOM_DOMAIN}}", customDomain)
            .replace("{{OPTIONS}}", formattedOptions())
            .replace("{{CUSTOM_PARAMETERS}}", formattedCustomParameters(identity))
    }

    private fun template(): String = context.assets.open(TEMPLATE_ASSET).use { it.readBytes().decodeToString() }

    /**
     * Each entry includes a trailing comma, so an empty set of options leaves none behind.
     */
    private fun formattedOptions(): String =
        options
            .filterNot { it is Option.CustomDomain }
            .flatMap { it.queryItems }
            .joinToString("\n            ") { (name, value) ->
                "${JsLiteral.string(name)}: ${value.jsLiteral},"
            }

    /** The advertising identifier and privacy choices. The app's own parameters override them. */
    private fun formattedCustomParameters(identity: Identity): String =
        (identity.parameters.toMap() + customParameters).entries.joinToString(",\n        ") { (name, value) ->
            "${JsLiteral.string(name)}: ${JsLiteral.string(value)}"
        }

    fun onDocumentLoaded() {
        state.isLoaded.value = true
        state.isLoading.value = false
        events.onLoad()
        logDebug { "onLoad called" }
    }

    fun onClosedByCreative() {
        state.isClosedByUser.value = true
        events.onClose()
        logDebug { "MRAID: close" }
    }

    fun onHeightReported(height: Float) {
        if (!updateDynamicHeight) return

        state.responsiveHeight.value = height
        logDebug { "Dynamic height: $height" }
    }

    fun onTrackingEventReported(event: Map<String, Any?>) {
        events.onTrackingEvent(event)
    }

    /** Reports a message from the ad document that couldn't be handled. */
    fun reportError(error: RevJetError) {
        events.onError(error)
    }

    /**
     * Creatives that load late check `getState()`, so the state must change before `ready` is sent.
     */
    fun onMraidReady() {
        initializeView()
        notifyReadyEvent()
    }

    private fun fireChangeEvent(properties: String) {
        evaluate("window.mraid._fireChangeEvent({$properties});")
    }

    private fun notifyReadyEvent() {
        evaluate("window.mraid._notifyReadyEvent();") {
            isReady = true
            notifyExposureChange(lastExposure)
        }
    }

    private fun initializeView() {
        val metrics = context.resources.displayMetrics
        val screenWidth = metrics.widthPixels.toDp()
        val screenHeight = metrics.heightPixels.toDp()
        val current = position()

        // `calendar`, `storePicture`, `vpaid`, and `location` aren't supported
        fireChangeEvent(
            """
            placementType: ${JsLiteral.string(placementType.value)},
            state: ${JsLiteral.string(viewState.value)},
            sizeChange: { width: $screenWidth, height: $screenHeight },
            maxSize: { width: $screenWidth, height: $screenHeight },
            currentAppOrientation: $appOrientation,
            currentPosition: $current,
            defaultPosition: $current,
            supports: {
                sms: ${canOpen("sms:")},
                tel: ${canOpen("tel:")},
                calendar: false,
                storePicture: false,
                inlineVideo: true,
                vpaid: false,
                location: false
            }
            """.trimIndent(),
        )
        lastNotifiedPosition = containerPosition()
    }

    /** Reports the ad container's position if it has changed. */
    fun updatePosition() {
        if (!isReady) return

        val position = containerPosition()
        if (position == lastNotifiedPosition) return

        lastNotifiedPosition = position

        val metrics = context.resources.displayMetrics
        val maxSize = maxSize()
        val reported = position(position)
        fireChangeEvent(
            """
            sizeChange: { width: ${metrics.widthPixels.toDp()}, height: ${metrics.heightPixels.toDp()} },
            maxSize: { width: ${maxSize.first}, height: ${maxSize.second} },
            currentAppOrientation: $appOrientation,
            currentPosition: $reported,
            defaultPosition: $reported
            """.trimIndent(),
        )
    }

    /**
     * Reports how much of the ad is visible.
     *
     * The value is saved even if MRAID isn't ready, so that [notifyReadyEvent] can deliver it.
     */
    fun notifyExposureChange(exposure: ExposureData?) {
        val data = exposure ?: return

        lastExposure = data
        if (!isReady) return
        if (lastNotifiedExposure == data) return

        lastNotifiedExposure = data
        updatePosition()

        // MRAID 3.0 §7.5 requires `null` for values that aren't visible or measured
        val rectangle =
            data.visibleRectangle?.let {
                """{ "x": ${it.left}, "y": ${it.top}, "width": ${it.width()}, "height": ${it.height()} }"""
            } ?: "null"

        evaluate(
            "window.mraid._notifyExposureChangeEvent({ " +
                "\"exposedPercentage\": ${data.exposedPercentage}, " +
                "\"visibleRectangle\": $rectangle, " +
                "\"occlusionRectangles\": null });",
        )
    }

    private fun containerPosition(): Rect {
        val view = createdWebView ?: return Rect()
        val location = IntArray(2)
        view.getLocationInWindow(location)

        return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }

    private fun maxSize(): Pair<Int, Int> {
        val view = createdWebView
        val root = view?.rootView

        return if (root != null && root.width > 0) {
            root.width.toDp() to root.height.toDp()
        } else {
            val metrics = context.resources.displayMetrics
            metrics.widthPixels.toDp() to metrics.heightPixels.toDp()
        }
    }

    private fun position(rect: Rect = containerPosition()): String =
        "{ x: ${rect.left.toDp()}, y: ${rect.top.toDp()}, " +
            "width: ${rect.width().toDp()}, height: ${rect.height().toDp()} }"

    /** `locked` is true because `forceOrientation` isn't supported. */
    private val appOrientation: String
        get() {
            val metrics = context.resources.displayMetrics
            val orientation = if (metrics.widthPixels > metrics.heightPixels) "landscape" else "portrait"

            return "{ orientation: ${JsLiteral.string(orientation)}, locked: true }"
        }

    private fun Int.toDp(): Int = (this / context.resources.displayMetrics.density).toInt()

    private fun canOpen(scheme: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(scheme))

        return intent.resolveActivity(context.packageManager) != null ||
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
    }

    private fun evaluate(
        script: String,
        onDone: (() -> Unit)? = null,
    ) {
        scope.launch {
            createdWebView?.evaluateJavascript(script) { onDone?.invoke() }
        }
    }

    private companion object {
        const val BRIDGE_OBJECT = "RevJetBridge"
        const val TEMPLATE_ASSET = "revjet/tag.html"
    }
}
