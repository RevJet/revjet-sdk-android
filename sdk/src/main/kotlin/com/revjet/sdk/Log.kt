package com.revjet.sdk

import android.util.Log

private const val TAG = "RevJetSDK"

/**
 * Logs a message if debug mode is on.
 *
 * The message is a lambda, so it isn't built when debug mode is off.
 */
internal inline fun logDebug(message: () -> String) {
    if (RevJetSDK.isDebugEnabled) {
        Log.d(TAG, message())
    }
}
