package com.revjet.sdk

/** The type of ad a [Tag] shows. */
public enum class TagType {
    /** The app draws the ad from a [NativeTagResponse]. */
    NATIVE,

    /** The ad draws itself in a WebView, with support for MRAID 3.0. */
    WEB_BASED,
}
