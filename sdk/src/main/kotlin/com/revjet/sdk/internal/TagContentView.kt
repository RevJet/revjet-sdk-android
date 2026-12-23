package com.revjet.sdk.internal

import android.view.View

/** The content of a [com.revjet.sdk.RevJetTagView]: the app's view for a native ad, or a WebView. */
internal interface TagContentView {
    /** The view to add to the tag view. */
    val view: View

    /** Called when the tag view is attached to a window, and the ad can be measured. */
    fun onHostAttached()

    fun onHostDetached()
}
