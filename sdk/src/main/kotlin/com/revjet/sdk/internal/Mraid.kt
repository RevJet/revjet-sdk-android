package com.revjet.sdk.internal

import android.content.Context
import com.revjet.sdk.RevJetSDK

/** The MRAID environment and API injected into the ad document. */
internal object Mraid {
    /** The state of the ad container, as defined by MRAID. */
    enum class ViewState(
        val value: String,
    ) {
        LOADING("loading"),
        DEFAULT("default"),
        EXPANDED("expanded"),
        HIDDEN("hidden"),
    }

    /** The placement type of the ad, as defined by MRAID. */
    enum class PlacementType(
        val value: String,
    ) {
        INLINE("inline"),
        INTERSTITIAL("interstitial"),
    }

    private const val SHIM_ASSET = "revjet/mraid.js"

    /**
     * The script to run at document start: the environment, then the MRAID API.
     *
     * The environment is built here instead of in the asset, because its values are read at load time.
     */
    fun script(
        context: Context,
        identity: Identity,
    ): String = environment(identity) + "\n\n" + context.assets.open(SHIM_ASSET).use { it.readBytes().decodeToString() }

    /** `window.MRAID_ENV`, which provides information about the SDK and the user's privacy choices. */
    fun environment(identity: Identity): String =
        """
        window.MRAID_ENV = {
            version: '3.0',
            sdk: ${JsLiteral.string(identity.sdkName)},
            sdkVersion: ${JsLiteral.string(RevJetSDK.version)},
            appId: ${JsLiteral.string(identity.appId)},
            ifa: ${JsLiteral.string(identity.advertisingId)},
            limitAdTracking: ${identity.isAdTrackingLimited},
            coppa: ${identity.privacy.isCoppa},
            gpp: ${JsLiteral.string(identity.privacy.gppString.orEmpty())},
            gppSid: ${JsLiteral.string(identity.privacy.gppSectionIds.orEmpty())},
            gdprApplies: ${identity.privacy.gdprApplies},
            tcString: ${JsLiteral.string(identity.privacy.tcString.orEmpty())},
            usPrivacy: ${JsLiteral.string(identity.privacy.usPrivacy.orEmpty())},
            doNotSell: ${identity.privacy.doNotSell}
        };
        """.trimIndent()
}
