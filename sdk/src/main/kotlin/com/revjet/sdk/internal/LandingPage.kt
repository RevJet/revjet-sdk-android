package com.revjet.sdk.internal

import com.revjet.sdk.RevJetError
import java.net.URI
import java.net.URISyntaxException

internal object LandingPage {
    /**
     * Builds the click URL of a native ad from the response's link, the tap's position, and the
     * additional parameters.
     *
     * @throws RevJetError.InvalidLPFormat if the result isn't a valid URL.
     */
    fun url(
        link: String,
        tapLocation: Pair<Float, Float>?,
        parameters: List<Pair<String, String>>,
    ): String {
        val url = link.withTapLocation(tapLocation).withParameters(parameters)

        try {
            URI(url)
        } catch (error: URISyntaxException) {
            throw RevJetError.InvalidLPFormat(base = link, location = tapLocation?.toString() ?: "none")
        }

        return url
    }

    /** Replaces the placeholders for the tap's coordinates. */
    private fun String.withTapLocation(location: Pair<Float, Float>?): String {
        location ?: return this

        return replace("\$\$CX\$\$", location.first.toInt().toString())
            .replace("\$\$CY\$\$", location.second.toInt().toString())
    }
}

/** Adds the parameters to the URL's query. */
internal fun String.withParameters(parameters: List<Pair<String, String>>): String {
    if (parameters.isEmpty()) return this

    val query =
        parameters.joinToString("&") { (name, value) ->
            "${name.percentEncoded()}=${value.percentEncoded()}"
        }

    return if (contains("?")) "$this&$query" else "$this?$query"
}
