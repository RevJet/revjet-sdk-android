package com.revjet.sdk.internal

import com.revjet.sdk.RevJetSDK

/**
 * What the SDK reports about itself, the device and the user's privacy choices, shared by the ad
 * request and `MRAID_ENV`, and read once per load so that one request never mixes two states.
 */
internal data class Identity(
    val sdkName: String,
    val appId: String,
    val advertisingId: String,
    val isAdTrackingLimited: Boolean,
    val privacy: PrivacySignals = PrivacySignals.of(emptyMap<String, Any>(), isAdTrackingLimited),
) {
    /** The advertising ID and the privacy signals, as ad request parameters. */
    val parameters: List<Pair<String, String>>
        get() =
            buildList {
                if (advertisingId.isNotEmpty()) add(ADVERTISING_ID to advertisingId)
                addAll(privacy.parameters)
            }

    companion object {
        /** The name the ad server reads the Google advertising ID under. */
        const val ADVERTISING_ID: String = "_aaid"

        /**
         * @param advertisingId as read from the device, before any policy is applied.
         * @param isLimitAdTrackingEnabled as read from the device.
         * @param stored what the app's consent tool stored, see [PrivacySignals.stored].
         */
        fun of(
            appId: String,
            advertisingId: String,
            isLimitAdTrackingEnabled: Boolean,
            stored: Map<String, *> = emptyMap<String, Any>(),
        ): Identity {
            val isCoppaCompliant = RevJetSDK.isCOPPACompliant
            // Google Play services answers with zeros when the user deleted the identifier, or the
            // app does not hold the AD_ID permission: there is no identifier to report
            val isWithheld = advertisingId.all { it == '0' || it == '-' }
            // A user who opted out of personalized ads still has an identifier on older devices,
            // and Play policy forbids using it for ads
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
