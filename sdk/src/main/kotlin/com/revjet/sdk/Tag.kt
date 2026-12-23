package com.revjet.sdk

import android.content.Context
import android.net.Uri
import androidx.annotation.MainThread
import androidx.annotation.RestrictTo
import com.revjet.sdk.internal.NativeTag
import com.revjet.sdk.internal.TagEvents
import com.revjet.sdk.internal.TagModel
import com.revjet.sdk.internal.WebBasedTag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * An ad placement: its configuration, state, and events.
 *
 * Display it with [RevJetTagView], or with `RevJetTag` in Compose. A tag is independent of the view
 * that shows it, so you can load it in advance with [preload]. Call [destroy] when you no longer need
 * it.
 *
 * Use this class from the main thread. State is updated and handlers are called there too.
 */
public class Tag
    @JvmOverloads
    constructor(
        context: Context,
        public val type: TagType,
        public val tag: String,
        public val key: String,
        /** The identifier of the placement that shows the ad. */
        public val plcId: String? = null,
        /** Whether the content of a web-based ad can scroll. */
        public val isScrollEnabled: Boolean = false,
        /** Whether the ad resizes to the height requested by the creative. */
        public val updateDynamicHeight: Boolean = false,
        /** Whether to retry when the network returns, if no ad has loaded. */
        public val reloadsOnReachable: Boolean = false,
        /** Keeps test traffic out of production statistics. */
        public val debugMode: DebugMode? = null,
        /** Options for the ad server and the creative. */
        public val options: List<Option> = emptyList(),
        /** Additional request parameters for the ad server. */
        public val customParameters: Map<String, String> = emptyMap(),
    ) {
        private val noResponse: StateFlow<NativeTagResponse?> = MutableStateFlow(null).asStateFlow()

        /**
         * Event handlers of the view that shows the tag.
         *
         * They are separate from the app's handlers so that neither overwrites the other.
         */
        internal var viewEvents: TagEvents? = null

        /** Forwards the model's events to the app's handlers, then to the view. */
        private val events =
            object : TagEvents {
                override fun onBeforeLoad() {
                    this@Tag.onBeforeLoad?.invoke()
                    viewEvents?.onBeforeLoad()
                }

                override fun onLoad() {
                    this@Tag.onLoad?.invoke()
                    viewEvents?.onLoad()
                }

                override fun onClickStart() {
                    this@Tag.onClickStart?.invoke()
                    viewEvents?.onClickStart()
                }

                override fun onClick(url: Uri) {
                    this@Tag.onClick?.invoke(url)
                    viewEvents?.onClick(url)
                }

                override fun onTrackingEvent(event: Map<String, Any?>) {
                    this@Tag.onTrackingEvent?.invoke(event)
                    viewEvents?.onTrackingEvent(event)
                }

                override fun onError(error: Throwable) {
                    this@Tag.onError?.invoke(error)
                    viewEvents?.onError(error)
                }

                override fun onClose() {
                    this@Tag.onClose?.invoke()
                    viewEvents?.onClose()
                }
            }

        internal val model: TagModel =
            when (type) {
                TagType.NATIVE ->
                    NativeTag(
                        context = context.applicationContext,
                        events = events,
                        tag = tag,
                        key = key,
                        plcId = plcId,
                        debugMode = debugMode,
                        options = options,
                        customParameters = customParameters,
                        reloadsOnReachable = reloadsOnReachable,
                    )

                TagType.WEB_BASED ->
                    WebBasedTag(
                        context = context.applicationContext,
                        events = events,
                        tag = tag,
                        key = key,
                        plcId = plcId,
                        isScrollEnabled = isScrollEnabled,
                        updateDynamicHeight = updateDynamicHeight,
                        debugMode = debugMode,
                        options = options,
                        customParameters = customParameters,
                        reloadsOnReachable = reloadsOnReachable,
                    )
            }

        /** Whether an ad has loaded. */
        public val isLoaded: StateFlow<Boolean> get() = model.isLoaded

        /** Whether an ad is being loaded. */
        public val isLoading: StateFlow<Boolean> get() = model.isLoading

        /** Whether the user closed the ad. */
        public val isClosedByUser: StateFlow<Boolean> get() = model.isClosedByUser

        /** The height requested by the creative, in dp, if [updateDynamicHeight] is on. */
        public val responsiveHeight: StateFlow<Float?> get() = model.responsiveHeight

        /** Called when the ad is about to load. */
        public var onBeforeLoad: (() -> Unit)? = null

        /** Called when the ad has loaded. */
        public var onLoad: (() -> Unit)? = null

        /**
         * Called as soon as a click is accepted, while its destination is being resolved.
         *
         * Use it to show a loading state. Each call is followed by exactly one [onClick] or
         * [onError], unless the tag is destroyed. Further clicks are ignored in the meantime.
         */
        public var onClickStart: (() -> Unit)? = null

        /**
         * Called with the final URL of a click, after all redirects.
         *
         * It can also be a non-web URL, such as a Play Store or `tel:` link. The device may have no
         * app that can open it.
         */
        public var onClick: ((Uri) -> Unit)? = null

        /** Called when the ad reports a tracking event. */
        public var onTrackingEvent: ((Map<String, Any?>) -> Unit)? = null

        /** Called when an ad fails to load or a click can't be completed. */
        public var onError: ((Throwable) -> Unit)? = null

        /** Called when the ad is closed. */
        public var onClose: (() -> Unit)? = null

        /**
         * The loaded native ad, for the app to draw. Always `null` for web-based tags.
         */
        public val nativeResponse: StateFlow<NativeTagResponse?>
            get() = (model as? NativeTag)?.response ?: noResponse

        /**
         * Reports a tap on a native ad drawn by the app.
         *
         * @param x and [y] are the position of the tap, in pixels.
         * @param width and [height] are the size of the ad, in pixels.
         */
        @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
        @MainThread
        public fun reportNativeTap(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
        ) {
            (model as? NativeTag)?.handleClick(x to y, width to height)
        }

        /** Loads a new ad. */
        @MainThread
        public fun reload() {
            model.load()
        }

        /**
         * Loads the ad before it is shown.
         *
         * The handlers you pass are also called for later loads.
         */
        @JvmOverloads
        @MainThread
        public fun preload(
            onBeforeLoad: (() -> Unit)? = null,
            onLoad: (() -> Unit)? = null,
        ): Tag {
            onBeforeLoad?.let { this.onBeforeLoad = it }
            onLoad?.let { this.onLoad = it }

            model.load()

            return this
        }

        /**
         * Opens the landing page of a native ad.
         *
         * Native ads don't open their landing page on their own. Call this method when the user taps
         * your call to action, then open the URL delivered to [onClick].
         *
         * @param url a URL to open instead of the ad's own landing page.
         */
        @JvmOverloads
        @MainThread
        public fun goToLP(url: String? = null) {
            (model as? NativeTag)?.goToLP(url)
        }

        /** Tracks an event by ID, then opens the landing page of a native ad. */
        @MainThread
        public fun goToLPEvent(eventTag: String) {
            (model as? NativeTag)?.goToLPEvent(eventTag)
        }

        /** Tracks an event by name, then opens the landing page of a native ad. */
        @MainThread
        public fun goToLPEventByName(eventName: String) {
            (model as? NativeTag)?.goToLPEventByName(eventName)
        }

        /**
         * Releases the tag's WebView, requests, and timers.
         *
         * Call this method when you no longer need the tag, for example in `onDestroy`. Otherwise, the
         * WebView stays in memory.
         */
        @MainThread
        public fun destroy() {
            model.destroy()
        }
    }
