package com.revjet.sdk

import android.net.Uri
import android.view.View

/**
 * Receives events from a [RevJetTagView].
 *
 * Only [onClick] is required. Native tags also need [onNativeResponse].
 */
public interface RevJetTagViewListener {
    /**
     * Called when a click's destination is ready to open.
     *
     * @param url the final URL after all redirects. It can also be a non-web URL, such as a Play Store
     *   or `tel:` link. The device may have no app that can open it.
     */
    public fun onClick(
        view: RevJetTagView,
        url: Uri,
        tag: Tag,
    )

    /**
     * Called as soon as a click is accepted, while its destination is being resolved.
     *
     * Use it to show a loading state. Each call is followed by exactly one [onClick] or [onError],
     * unless the view has been released or the tag destroyed. Further clicks are ignored in the
     * meantime.
     */
    public fun onClickStart(
        view: RevJetTagView,
        tag: Tag,
    ) {}

    /** Called when the ad is about to load. */
    public fun onBeforeLoad(
        view: RevJetTagView,
        tag: Tag,
    ) {}

    /** Called when the ad has loaded. */
    public fun onLoad(
        view: RevJetTagView,
        tag: Tag,
    ) {}

    /** Called when an ad fails to load or a click can't be completed. */
    public fun onError(
        view: RevJetTagView,
        error: Throwable,
        tag: Tag,
    ) {}

    /** Called when the ad is closed. */
    public fun onClose(
        view: RevJetTagView,
        tag: Tag,
    ) {}

    /** Called when the ad reports a tracking event. */
    public fun onTrackingEvent(
        view: RevJetTagView,
        event: Map<String, Any?>,
        tag: Tag,
    ) {}

    /**
     * Returns the view that displays a native ad. Required for native tags.
     *
     * @return the view to show, or `null` if the ad is drawn elsewhere, as in the Compose `RevJetTag`.
     */
    public fun onNativeResponse(
        view: RevJetTagView,
        response: NativeTagResponse,
        tag: Tag,
    ): View? = null
}
