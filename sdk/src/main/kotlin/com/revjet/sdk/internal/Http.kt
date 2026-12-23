package com.revjet.sdk.internal

import com.revjet.sdk.RevJetError
import com.revjet.sdk.logDebug
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

internal object Http {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000

    /** Sends a GET request on [Dispatchers.IO] and returns the response body. */
    suspend fun get(url: String): String =
        withContext(Dispatchers.IO) {
            val connection = open(url)

            try {
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }

    /**
     * Requests a tracking pixel and ignores the response.
     *
     * Pixel URLs come from the campaign, so they have the same restrictions as click destinations.
     *
     * @return `false` if the URL was blocked. A request that fails still counts as sent.
     */
    suspend fun fire(url: String): Boolean =
        try {
            RedirectResolver.resolve(url)
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: RevJetError.BlockedDestination) {
            logDebug { "Refusing a pixel request to ${error.url}" }
            false
        } catch (error: Exception) {
            logDebug { "Pixel request failed: $url (${error.message})" }
            true
        }

    fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
        }
}
