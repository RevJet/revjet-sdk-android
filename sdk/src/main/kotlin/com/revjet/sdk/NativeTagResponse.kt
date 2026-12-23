package com.revjet.sdk

import android.net.Uri
import com.revjet.sdk.internal.VisibilityEvent

/**
 * The content of a native ad, for the app to display.
 */
public class NativeTagResponse internal constructor(
    /** The version of the response format. */
    public val version: String,
    /**
     * The campaign's fields as JSON. The available fields depend on the creative.
     */
    public val data: String,
    internal val linkValue: String,
    /** The creative's width as sent by the ad server. It can include a unit, as in `300px`. */
    public val width: String,
    /** The creative's height as sent by the ad server. It can include a unit, as in `250px`. */
    public val height: String,
    /** The identifiers of the served ad. */
    public val context: AdContext,
    internal val tracking: List<AdTracking>,
) {
    /** The click URL before redirects. To open it, call [Tag.goToLP]. */
    public val link: Uri get() = Uri.parse(linkValue)
}

/** The identifiers of a served ad. */
public data class AdContext(
    public val crv: String,
    public val eg: String,
    public val tag: String,
    public val adt: String,
)

/** The pixels to request for a tracking event. */
internal class AdTracking(
    val id: Int,
    val type: VisibilityEvent,
    val pixels: List<String>,
)
