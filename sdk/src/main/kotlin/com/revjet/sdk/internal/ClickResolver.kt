package com.revjet.sdk.internal

import com.revjet.sdk.RevJetError
import com.revjet.sdk.RevJetSDK
import com.revjet.sdk.logDebug
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Resolves the destination of a tag's clicks, one at a time.
 *
 * Each accepted click is reported as started, and then exactly once as resolved or failed, unless the
 * scope is cancelled. Further clicks are ignored in the meantime.
 */
internal class ClickResolver(
    private val scope: CoroutineScope,
    private val timeoutMillis: () -> Long = { RevJetSDK.clickTimeoutMillis },
    private val resolve: suspend (String) -> String = RedirectResolver::resolve,
) {
    var isResolving = false
        private set

    fun open(
        url: String,
        onStart: () -> Unit,
        onResolved: (String) -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        if (isResolving) {
            logDebug { "Ignoring a click while another is being followed" }
            return
        }

        // A destroyed tag can't complete a click, so don't report that one started
        if (!scope.isActive) {
            logDebug { "Ignoring a click on a tag that was destroyed" }
            return
        }

        isResolving = true
        onStart()

        scope.launch {
            val result =
                try {
                    resolve(url, timeoutMillis())
                } finally {
                    isResolving = false
                }

            result.fold(
                onSuccess = { destination ->
                    // Report exceptions from the app's handler as a failed click
                    try {
                        onResolved(destination)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        onError(error)
                    }
                },
                onFailure = { error ->
                    logDebug { "Click was not opened: ${error.message}" }
                    onError(error)
                },
            )
        }
    }

    private suspend fun resolve(
        url: String,
        timeout: Long,
    ): Result<String> {
        // Runs outside the caller's job, so a blocked request can't delay the timeout. The failure is
        // returned as a value, so it doesn't cancel the scope
        val destination = scope.async { runCatching { resolve(url) } }

        return try {
            withTimeout(timeout) { destination.await() }
        } catch (error: TimeoutCancellationException) {
            destination.cancel()
            Result.failure(RevJetError.ClickTimedOut(timeout))
        }
    }
}
