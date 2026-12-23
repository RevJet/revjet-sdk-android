package com.revjet.sdk.internal

import com.revjet.sdk.Constants
import com.revjet.sdk.DebugMode
import com.revjet.sdk.Option
import com.revjet.sdk.RevJetError
import com.revjet.sdk.domain
import com.revjet.sdk.queryItems
import com.revjet.sdk.stringValue

internal object AdRequest {
    /** A host name with an optional port, as [Option.CustomDomain] requires. */
    private val HOST = Regex("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*(:\\d{1,5})?")

    private const val PLC_ID = "_plc_id"
    private const val AD_KEY = "adkey"
    private const val DEBUG = "debug"
    private const val SDK = "_js_sdk"
    private const val APP_ID = "_js_app_id"

    /**
     * Validates the configuration supplied by the app.
     *
     * @throws RevJetError.InvalidConfiguration if the tag or key is blank, or the domain isn't a valid host
     *   name.
     */
    fun validate(
        tag: String,
        key: String,
        options: List<Option>,
    ) {
        if (tag.isBlank() || key.isBlank() || !HOST.matches(options.domain)) {
            throw RevJetError.InvalidConfiguration()
        }
    }

    /**
     * Returns the URL of a native ad request.
     *
     * Option values are added as plain strings. [com.revjet.sdk.jsLiteral] is only for the tag script.
     *
     * @throws RevJetError.InvalidConfiguration see [validate].
     */
    fun nativeUrl(
        tag: String,
        key: String,
        plcId: String?,
        debugMode: DebugMode?,
        options: List<Option>,
        customParameters: Map<String, String>,
        identity: Identity,
    ): String {
        validate(tag, key, options)

        val parameters = mutableListOf<Pair<String, String>>()

        parameters += PLC_ID to (plcId ?: "")
        parameters += AD_KEY to key
        debugMode?.let { parameters += DEBUG to it.value }

        // The same values web-based tags report through `MRAID_ENV`
        parameters += SDK to identity.sdkName
        parameters += APP_ID to identity.appId

        val optionItems = options.filterNot { it is Option.CustomDomain }.flatMap { it.queryItems }
        optionItems.forEach { (name, value) -> parameters += name to value.stringValue }

        // The app's own parameters and options override the values the SDK reads
        val appNames = optionItems.map { it.first }.toSet() + customParameters.keys
        parameters += identity.parameters.filterNot { (name, _) -> name in appNames }

        customParameters.toSortedMap().forEach { (name, value) -> parameters += name to value }

        val query =
            parameters.joinToString("&") { (name, value) ->
                "${name.percentEncoded()}=${value.percentEncoded()}"
            }

        // Encoded, because the tag must be a single path segment
        return "${Constants.HTTPS}://${options.domain}/${tag.percentEncoded()}?$query"
    }
}
