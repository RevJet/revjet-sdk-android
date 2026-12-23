package com.revjet.sdk.internal

import com.revjet.sdk.RevJetSDK

/**
 * Information about the SDK, the device, and the user's privacy choices.
 *
 * Used by the ad request and `MRAID_ENV`. Read once per load, so that each request uses a consistent
 * state.
 */
internal data class Identity(
    val sdkName: String,
    val appId: String,
    val advertisingId: String,
    val isAdTrackingLimited: Boolean,
    val privacy: PrivacySignals = PrivacySignals.of(emptyMap<String, Any>(), isAdTrackingLimited),
) {
    /** The advertising identifier and the privacy choices, as ad request parameters. */
    val parameters: List<Pair<String, String>>
        get() =
            buildList {
                if (advertisingId.isNotEmpty()) add(ADVERTISING_ID to advertisingId)
                addAll(privacy.parameters)
            }

    companion object {
        /** The ad server's parameter name for the Google advertising ID. */
        const val ADVERTISING_ID: String = "_aaid"

        /**
         * @param advertisingId the identifier read from the device, before any policy is applied.
         * @param isLimitAdTrackingEnabled the setting read from the device.
         * @param stored the values stored by the app's CMP. See [PrivacySignals.stored].
         */
        fun of(
            appId: String,
            advertisingId: String,
            isLimitAdTrackingEnabled: Boolean,
            stored: Map<String, *> = emptyMap<String, Any>(),
        ): Identity {
            val isCoppaCompliant = RevJetSDK.isCOPPACompliant
            // Google Play services returns zeros if the user deleted the identifier, or if the app
            // doesn't have the AD_ID permission
            val isWithheld = advertisingId.all { it == '0' || it == '-' }
            // On older devices, the identifier remains available after the user opts out of
            // personalized ads, but Google Play policy doesn't allow using it for ads
            val isAdTrackingLimited = isCoppaCompliant || isWithheld || isLimitAdTrackingEnabled
            val privacy = PrivacySignals.of(stored, isAdTrackingLimited, isCoppa = isCoppaCompliant)

            return Identity(
                sdkName = RevJetSDK.name,
                appId = appId,
                advertisingId = if (privacy.allowsAdvertisingId) advertisingId else "",
                isAdTrackingLimited = isAdTrackingLimited,
                privacy = privacy,
            )
        }
    }
}
