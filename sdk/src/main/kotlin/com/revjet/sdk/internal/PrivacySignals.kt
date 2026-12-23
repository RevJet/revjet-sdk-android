package com.revjet.sdk.internal

import android.content.Context
import com.revjet.sdk.RevJetSDK

/**
 * The user's privacy choices at the time of an ad request.
 *
 * Combines the IAB values stored by the app's consent management platform (CMP) with the values set
 * through [RevJetSDK].
 */
internal data class PrivacySignals(
    /** The IAB GPP string (`IABGPP_HDR_GppString`). */
    val gppString: String? = null,
    /** The IDs of the GPP sections that apply, comma-separated (`IABGPP_GppSID` uses underscores). */
    val gppSectionIds: String? = null,
    /** Whether GDPR applies (`IABTCF_gdprApplies`). */
    val gdprApplies: Boolean = false,
    /** The IAB TCF v2 string (`IABTCF_TCString`). */
    val tcString: String? = null,
    /** Whether the user consented to purpose 1 and to RevJet, from the TCF keys the CMP stores. */
    val hasTcfConsent: Boolean = false,
    /** The IAB US Privacy string (`IABUSPrivacy_String`). Deprecated by IAB, but still used by CMPs. */
    val usPrivacy: String? = null,
    /** Whether ad tracking is limited, by the user, by COPPA mode, or because there is no identifier. */
    val isAdTrackingLimited: Boolean = false,
    val isCoppa: Boolean = false,
    val doNotSell: Boolean = false,
) {
    /** Whether COPPA mode, do not sell, or a US Privacy opt-out rules out the advertising identifier. */
    val isRestricted: Boolean
        get() = isCoppa || doNotSell || hasUsPrivacyOptOut

    val allowsAdvertisingId: Boolean
        get() = !isRestricted && !isAdTrackingLimited && (!gdprApplies || hasTcfConsent)

    /** The third character of a US Privacy string is the sale opt-out, as in `1YYN`. */
    private val hasUsPrivacyOptOut: Boolean
        get() = usPrivacy?.getOrNull(2)?.uppercaseChar() == 'Y'

    /** The choices as ad request parameters. */
    val parameters: List<Pair<String, String>>
        get() =
            buildList {
                gppString?.let { add("gpp" to it) }
                gppSectionIds?.let { add("gpp_sid" to it) }

                // Sent only if GDPR applies: without a `gdpr` parameter, the ad server uses the GPP string
                if (gdprApplies) {
                    add("gdpr" to "true")
                    tcString?.let { add("gdpr_consent" to it) }
                }

                usPrivacy?.let { add("us_privacy" to it) }
                add("lmt" to if (isAdTrackingLimited) "1" else "0")
                add("coppa" to if (isCoppa) "1" else "0")
                if (doNotSell) add("dns" to "1")
            }

    companion object {
        /** RevJet's ID in the IAB Global Vendor List. */
        const val VENDOR_ID: Int = 759

        /**
         * The app's default shared preferences, where CMPs store their values.
         *
         * The first access blocks, so don't call this from the main thread.
         */
        fun stored(context: Context): Map<String, *> =
            context
                .getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
                .all

        fun of(
            stored: Map<String, *>,
            isAdTrackingLimited: Boolean,
            isCoppa: Boolean = RevJetSDK.isCOPPACompliant,
            doNotSell: Boolean = RevJetSDK.doNotSell,
            gpp: RevJetSDK.Gpp? = RevJetSDK.gpp,
        ): PrivacySignals {
            fun string(key: String): String? = (stored[key] as? String)?.takeIf { it.isNotEmpty() }

            // Some CMPs store this value as a number, others as a string
            val gdprApplies =
                when (val value = stored["IABTCF_gdprApplies"]) {
                    is Number -> value.toInt() == 1
                    is String -> value == "1"
                    is Boolean -> value
                    else -> false
                }

            return PrivacySignals(
                gppString = if (gpp != null) gpp.string else string("IABGPP_HDR_GppString"),
                gppSectionIds =
                    if (gpp != null) {
                        gpp.sectionIds.joinToString(",").takeIf { it.isNotEmpty() }
                    } else {
                        string("IABGPP_GppSID")?.replace('_', ',')
                    },
                gdprApplies = gdprApplies,
                tcString = string("IABTCF_TCString"),
                hasTcfConsent =
                    string("IABTCF_PurposeConsents").isConsented(1) &&
                        string("IABTCF_VendorConsents").isConsented(VENDOR_ID),
                usPrivacy = string("IABUSPrivacy_String"),
                isAdTrackingLimited = isAdTrackingLimited,
                isCoppa = isCoppa,
                doNotSell = doNotSell,
            )
        }

        /** Whether a TCF binary string, such as `"0101..."`, has a `1` at the given 1-based [position]. */
        private fun String?.isConsented(position: Int): Boolean = this?.getOrNull(position - 1) == '1'
    }
}
