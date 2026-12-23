package com.revjet.sdk.internal

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import com.revjet.sdk.logDebug

/**
 * Notifies a tag when the network returns, so that a failed ad can be requested again.
 *
 * The initial state is read at registration, not from the first callback: without a network, Android
 * sends no initial callback, so the first one may already be the network returning.
 */
internal class Reachability(
    context: Context,
    private val onRestored: () -> Unit,
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val transitions = NetworkTransitions(isAvailable = isConnected())
    private var isRegistered = false

    private val callback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = report(isAvailable = true)

            override fun onLost(network: Network) = report(isAvailable = false)
        }

    fun start() {
        try {
            connectivity?.registerDefaultNetworkCallback(callback)
            isRegistered = true
        } catch (error: SecurityException) {
            logDebug { "Not watching the network, ACCESS_NETWORK_STATE was removed: ${error.message}" }
        }
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        if (!isRegistered) return

        connectivity?.unregisterNetworkCallback(callback)
        isRegistered = false
    }

    /** Callbacks arrive on a binder thread, but the tag must be used from the main thread. */
    private fun report(isAvailable: Boolean) {
        handler.post {
            if (transitions.update(isAvailable)) onRestored()
        }
    }

    private fun isConnected(): Boolean =
        try {
            connectivity?.activeNetwork != null
        } catch (error: SecurityException) {
            false
        }
}

/** Detects when a connectivity change restores the network. */
internal class NetworkTransitions(
    private var isAvailable: Boolean,
) {
    /** @return `true` if the network was unavailable and is now available. */
    fun update(isAvailable: Boolean): Boolean {
        val isRestored = isAvailable && !this.isAvailable
        this.isAvailable = isAvailable

        return isRestored
    }
}
