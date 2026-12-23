package com.revjet.sdk.internal

import android.content.Context
import android.net.Uri
import com.revjet.sdk.logDebug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The common behavior of native and web-based tags, behind [com.revjet.sdk.Tag].
 *
 * Must be used from the main thread, which also runs its events and timers.
 */
internal sealed class TagModel(
    protected val context: Context,
    protected val events: TagEvents,
    reloadsOnReachable: Boolean,
    protected val scope: CoroutineScope,
) {
    /** State that subclasses write. Everything else reads the flows below. */
    protected class State {
        val isLoaded = MutableStateFlow(false)
        val isLoading = MutableStateFlow(false)
        val isClosedByUser = MutableStateFlow(false)
        val responsiveHeight = MutableStateFlow<Float?>(null)
    }

    protected val state = State()

    val isLoaded: StateFlow<Boolean> = state.isLoaded.asStateFlow()
    val isLoading: StateFlow<Boolean> = state.isLoading.asStateFlow()
    val isClosedByUser: StateFlow<Boolean> = state.isClosedByUser.asStateFlow()

    /** The height requested by a web-based creative, if any. */
    val responsiveHeight: StateFlow<Float?> = state.responsiveHeight.asStateFlow()

    private val reachability =
        if (reloadsOnReachable) Reachability(context, ::onNetworkRestored).also { it.start() } else null

    /** Loads a new ad. Handlers are kept. */
    abstract fun load()

    /** Loads an ad when the network returns, unless one has loaded or is loading. */
    fun onNetworkRestored() {
        if (isLoaded.value || isLoading.value) return

        logDebug { "The network is back, loading again" }
        load()
    }

    /** Releases the model's timers, requests, and views. */
    open fun destroy() {
        reachability?.stop()
        scope.cancel()
    }

    private val clicks = ClickResolver(scope)

    /** Resolves a click's destination and reports the result. */
    fun openClick(url: String) {
        clicks.open(
            url,
            onStart = events::onClickStart,
            onResolved = { events.onClick(Uri.parse(it)) },
            onError = events::onError,
        )
    }

    companion object {
        fun mainScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}
