package com.revjet.sdk.internal

import com.revjet.sdk.RevJetError
import com.revjet.sdk.logDebug
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

/**
 * Follows a click's redirects to its final URL.
 *
 * Redirects are followed here instead of by the platform, so that each one can be checked: they are
 * controlled by the servers that answer. A redirect to a non-web URL, such as an app store, deep, or
 * phone link, ends the chain. The app receives that URL, and it isn't requested.
 */
internal object RedirectResolver {
    private const val MAX_HOPS = 10

    private val webSchemes = setOf("http", "https")

    /**
     * Schemes that are never valid click destinations.
     *
     * `intent:` is blocked because `ACTION_VIEW` can't open it, and an app that parses it into an `Intent`
     * would let an ad start its private components.
     */
    private val refusedSchemes = setOf("javascript", "file", "content", "data", "blob", "about", "intent")

    /**
     * @return the final URL.
     * @throws RevJetError.BlockedDestination if the URL or one of its redirects isn't publicly routable,
     *   or isn't a valid click destination.
     * @throws RevJetError.NoRedirectURL if the redirects can't be followed.
     */
    suspend fun resolve(url: String): String {
        if (!isWeb(url)) return outsideTheWeb(url)
        RequestDestination.check(url)

        return withContext(Dispatchers.IO) {
            var current = url

            repeat(MAX_HOPS) {
                val location =
                    runCatching { locationOf(current) }
                        .getOrElse { throw RevJetError.NoRedirectURL(it) }
                        ?: return@withContext current

                val next = next(current, location)
                if (!isWeb(next)) return@withContext outsideTheWeb(next)

                RequestDestination.check(next)
                current = next
            }

            current
        }
    }

    /**
     * Returns the URL a redirect leads to. A relative [location] is resolved against [current].
     *
     * @throws RevJetError.NoRedirectURL if [location] isn't a valid URL.
     */
    fun next(
        current: String,
        location: String,
    ): String =
        runCatching { URI(current).resolve(location.trim()).toString() }
            .getOrElse { throw RevJetError.NoRedirectURL(it) }

    private fun isWeb(url: String): Boolean = scheme(url) in webSchemes

    /** Returns a non-web URL unchanged, or throws if it isn't a valid click destination. */
    private fun outsideTheWeb(url: String): String {
        val scheme = scheme(url)
        if (scheme == null || scheme in refusedSchemes) {
            logDebug { "Refusing a click to $url" }
            throw RevJetError.BlockedDestination(url)
        }

        return url
    }

    private fun scheme(url: String): String? = runCatching { URI(url.trim()).scheme?.lowercase() }.getOrNull()

    /** The redirect's `Location` header, or `null` if the response isn't a redirect. */
    private fun locationOf(url: String): String? {
        val connection = Http.open(url).apply { instanceFollowRedirects = false }

        return try {
            val code = connection.responseCode
            if (code in 300..399) connection.getHeaderField("Location") else null
        } finally {
            connection.disconnect()
        }
    }
}
