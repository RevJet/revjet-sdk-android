package com.revjet.sdk.compose

import android.net.Uri
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.revjet.sdk.NativeTagResponse
import com.revjet.sdk.RevJetTagView
import com.revjet.sdk.RevJetTagViewListener
import com.revjet.sdk.Tag

/**
 * A composable that shows a tag's ad.
 *
 * Web-based ads draw themselves. Draw native ads in [nativeContent].
 *
 * The handlers are called in addition to those set on the [Tag], and only while the composable is in
 * the composition.
 *
 * @param tag the tag to show.
 * @param onClick called when a click's destination is ready to open.
 * @param modifier the size of the ad. If the tag has `updateDynamicHeight` on, the height requested by
 *   the creative replaces the height set here.
 * @param onBeforeLoad called when the ad is about to load.
 * @param onLoad called when the ad has loaded.
 * @param onClose called when the ad is closed.
 * @param onTrackingEvent called when the ad reports a tracking event.
 * @param onError called when an ad fails to load or a click can't be completed.
 * @param onClickStart called as soon as a click is accepted, while its destination is being resolved.
 *   Each call is followed by exactly one [onClick] or [onError], unless the composable has left the
 *   composition or the tag is destroyed.
 * @param nativeContent draws a native ad from its response.
 */
@Composable
public fun RevJetTag(
    tag: Tag,
    onClick: (Uri) -> Unit,
    modifier: Modifier = Modifier,
    onBeforeLoad: (() -> Unit)? = null,
    onLoad: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    onTrackingEvent: ((Map<String, Any?>) -> Unit)? = null,
    onError: ((Throwable) -> Unit)? = null,
    onClickStart: (() -> Unit)? = null,
    nativeContent: (@Composable (NativeTagResponse) -> Unit)? = null,
) {
    // Updated during composition, because creating the view can start loading immediately
    val handlers =
        rememberUpdatedState(
            Handlers(onClick, onBeforeLoad, onLoad, onClose, onTrackingEvent, onError, onClickStart),
        )
    val listener = remember(tag) { ComposeListener(handlers) }
    DisposableEffect(listener) {
        onDispose { listener.release() }
    }

    val responsiveHeight by tag.responsiveHeight.collectAsStateWithLifecycle()
    val response by tag.nativeResponse.collectAsStateWithLifecycle()

    // The creative's height comes first in the chain, so it overrides the caller's height
    val sized =
        responsiveHeight
            ?.takeIf { tag.updateDynamicHeight && it > 0f }
            ?.let { Modifier.fillMaxWidth().height(it.dp).then(modifier) }
            ?: modifier

    Box(modifier = sized) {
        val content = nativeContent
        val ad = response
        val drawsItsOwnAd = content != null && ad != null

        // A view belongs to one tag, so a different tag needs a new view
        key(tag) {
            AndroidView(
                factory = { context -> RevJetTagView(context, tag, listener) },
                // Native: match the size of the drawn content, which viewability is measured from.
                // Web-based: the creative is drawn in the host itself, so use the given size, or the
                // creative's own size if there is none
                modifier = if (drawsItsOwnAd) Modifier.matchParentSize() else Modifier.fillMaxSize(),
            )
        }

        if (content != null && ad != null) {
            Box(
                modifier =
                    Modifier.fillMaxWidth().pointerInput(tag) {
                        detectTapGestures { offset ->
                            tag.reportNativeTap(
                                x = offset.x,
                                y = offset.y,
                                width = size.width.toFloat(),
                                height = size.height.toFloat(),
                            )
                        }
                    },
            ) {
                content(ad)
            }
        }
    }
}

/** The handlers from the latest composition. */
private class Handlers(
    val click: (Uri) -> Unit,
    val beforeLoad: (() -> Unit)?,
    val load: (() -> Unit)?,
    val close: (() -> Unit)?,
    val trackingEvent: ((Map<String, Any?>) -> Unit)?,
    val error: ((Throwable) -> Unit)?,
    val clickStart: (() -> Unit)?,
)

/**
 * Forwards the view's events to the handlers while the composable is in the composition.
 *
 * The tag can outlive the composable, so [release] removes the handlers.
 */
private class ComposeListener(
    private var handlers: State<Handlers>?,
) : RevJetTagViewListener {
    fun release() {
        handlers = null
    }

    override fun onClick(
        view: RevJetTagView,
        url: Uri,
        tag: Tag,
    ) {
        handlers?.value?.click?.invoke(url)
    }

    override fun onClickStart(
        view: RevJetTagView,
        tag: Tag,
    ) {
        handlers?.value?.clickStart?.invoke()
    }

    override fun onBeforeLoad(
        view: RevJetTagView,
        tag: Tag,
    ) {
        handlers?.value?.beforeLoad?.invoke()
    }

    override fun onLoad(
        view: RevJetTagView,
        tag: Tag,
    ) {
        handlers?.value?.load?.invoke()
    }

    override fun onClose(
        view: RevJetTagView,
        tag: Tag,
    ) {
        handlers?.value?.close?.invoke()
    }

    override fun onTrackingEvent(
        view: RevJetTagView,
        event: Map<String, Any?>,
        tag: Tag,
    ) {
        handlers?.value?.trackingEvent?.invoke(event)
    }

    override fun onError(
        view: RevJetTagView,
        error: Throwable,
        tag: Tag,
    ) {
        handlers?.value?.error?.invoke(error)
    }
}
