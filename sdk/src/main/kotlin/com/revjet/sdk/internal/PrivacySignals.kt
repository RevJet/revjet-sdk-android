package com.revjet.sdk.internal

import android.content.Context
import com.revjet.sdk.RevJetSDK

/**
 * The user's privacy choices at the time of an ad request: what the app's consent tool (CMP) stored
 * under the IAB keys, and what the app set through [RevJetSDK].
 */
internal data class PrivacySignals(
    /** IAB GPP string (`IABGPP_HDR_GppString`). */
    val gppString: String? = null,
    /** GPP section IDs in force, comma-separated (`IABGPP_GppSID` uses underscores). */
    val gppSectionIds: String? = null,
    /** Whether GDPR applies (`IABTCF_gdprApplies`). */
    val gdprApplies: Boolean = false,
    /** IAB TCF v2 string (`IABTCF_TCString`). */
    val tcString: String? = null,
    /** Purpose 1 and RevJet's vendor consent, read from the CMP's pre-parsed TCF keys. */
    val hasTcfConsent: Boolean = false,
    /** IAB US Privacy string (`IABUSPrivacy_String`), deprecated by IAB but still written by CMPs. */
    val usPrivacy: String? = null,
    /** Limit ad tracking, COPPA, or no identifier on the device. */
    val isAdTrackingLimited: Boolean = false,
    val isCoppa: Boolean = false,
    val doNotSell: Boolean = false,
) {
    /** COPPA, do not sell, or a US Privacy opt-out: no cookies, no personalization, no ad ID. */
    val isRestricted: Boolean
        get() = isCoppa || doNotSell || hasUsPrivacyOptOut

    /** Ad tracking limited alone: no personalization and no ad ID, cookies still allowed. */
    val isLimited: Boolean
        get() = !isRestricted && isAdTrackingLimited

    val allowsAdvertisingId: Boolean
        get() = !isRestricted && !isAdTrackingLimited && (!gdprApplies || hasTcfConsent)

    /** The third character of a US Privacy string is the sale opt-out, `1YYN` for example. */
    private val hasUsPrivacyOptOut: Boolean
        get() = usPrivacy?.getOrNull(2)?.uppercaseChar() == 'Y'

    /** The signals as ad request parameters, in the names the ad server reads. */
    val parameters: List<Pair<String, String>>
        get() =
            buildList {
                gppString?.let { add("gpp" to it) }
                gppSectionIds?.let { add("gpp_sid" to it) }

                // Only when GDPR applies: without a gdpr key the GPP string decides
                if (gdprApplies) {
                    add("gdpr" to "true")
                    tcString?.let { add("gdpr_consent" to it) }
                }

                usPrivacy?.let { add("us_privacy" to it) }
                add("lmt" to if (isAdTrackingLimited) "1" else "0")
                add("coppa" to if (isCoppa) "1" else "0")
                if (doNotSell) add("dns" to "1")

                if (isRestricted) {
                    add("setCookieConsent" to "false")
                    add("dmpUserDataConsent" to "false")
                } else if (isLimited) {
                    add("dmpUserDataConsent" to "false")
                }
            }

    companion object {
        /** RevJet's ID in the IAB Global Vendor List. */
        const val VENDOR_ID: Int = 759

        /**
         * What CMPs store, in the application's default shared preferences. Blocking on first use,
         * so read it off the main thread.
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

            // CMPs store it as a number, and some as a string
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

        /** Whether a TCF binary string, `"0101..."`, has a `1` at the 1-based [position]. */
        private fun String?.isConsented(position: Int): Boolean = this?.getOrNull(position - 1) == '1'
    }
}
