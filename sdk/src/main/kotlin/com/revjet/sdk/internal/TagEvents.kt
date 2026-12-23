package com.revjet.sdk.internal

import android.net.Uri

/** The events of a tag, from loading to display. */
internal interface TagEvents {
    fun onBeforeLoad() {}

    fun onLoad() {}

    fun onClickStart() {}

    fun onClick(url: Uri) {}

    fun onTrackingEvent(event: Map<String, Any?>) {}

    fun onError(error: Throwable) {}

    fun onClose() {}
}
