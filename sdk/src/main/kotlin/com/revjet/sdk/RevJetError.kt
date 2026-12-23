package com.revjet.sdk

/** An error reported by the SDK. */
public sealed class RevJetError(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    /** The ad request couldn't be built, because the tag's configuration is invalid. */
    public class InvalidConfiguration :
        RevJetError(
            "The configuration required to build a valid ad request is incorrect or incomplete. " +
                "Check the tag, key and options.",
        )

    /** The ad reported a click without a URL. */
    public class NoClickURL :
        RevJetError(
            "The ad reported a click without a destination URL.",
        )

    /** The redirects of a click couldn't be followed, for example because the device is offline. */
    public class NoRedirectURL(
        cause: Throwable,
    ) : RevJetError(
            "Resolving the click URL failed: ${cause.message}",
            cause,
        )

    /** A click took longer than the time limit. See [RevJetSDK.setClickTimeoutMillis]. */
    public class ClickTimedOut(
        public val timeoutMillis: Long,
    ) : RevJetError("The click's destination was not resolved within $timeoutMillis ms.")

    /** The landing page of a native ad isn't a valid URL. */
    public class InvalidLPFormat(
        public val base: String,
        public val location: String,
    ) : RevJetError("URL construction failed for base: $base, with location: $location")

    /** The ad reported a tracking event without its details. */
    public class TrackingEventDetailsUnavailable :
        RevJetError(
            "Tracking event details are unavailable.",
        )

    /**
     * A click led to a destination the SDK doesn't allow.
     *
     * Creatives choose the URL of a click, so the SDK blocks private and loopback addresses, and schemes
     * such as `javascript:`.
     */
    public class BlockedDestination(
        public val url: String,
    ) : RevJetError(
            "The SDK refused to request '$url'. Only publicly routable destinations are requested.",
        )

    /**
     * The device's WebView is too old to show web-based ads safely.
     *
     * The SDK requires `WEB_MESSAGE_LISTENER` and `DOCUMENT_START_SCRIPT` to distinguish the ad document
     * from other content. Versions of WebView updated through Google Play support both.
     */
    public class WebViewUnsupported :
        RevJetError(
            "This device's WebView lacks WEB_MESSAGE_LISTENER or DOCUMENT_START_SCRIPT, which the SDK " +
                "needs to tell the ad document apart from content inside it.",
        )

    /**
     * The WebView couldn't be created, for example because it is disabled or being updated.
     */
    public class WebViewUnavailable(
        cause: Throwable,
    ) : RevJetError(
            "The WebView could not be created: ${cause.message}",
            cause,
        )

    /**
     * The WebView's renderer crashed or was stopped by the system.
     *
     * The app keeps running. Reload the tag to show an ad in a new WebView.
     */
    public class WebViewRenderProcessGone(
        public val didCrash: Boolean,
    ) : RevJetError(
            if (didCrash) "The ad's WebView renderer crashed." else "The system killed the ad's WebView renderer.",
        )
}
