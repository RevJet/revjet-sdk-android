package com.revjet.sdk

import android.view.View
import androidx.annotation.MainThread
import java.util.Collections
import java.util.WeakHashMap

/** SDK-wide configuration. */
public object RevJetSDK {
    /** The SDK version. */
    public val version: String = "2.3.0"

    /** The SDK name reported to the ad server. It differs from the iOS SDK's name. */
    internal val name: String = "RevJetSDK-Android"

    @Volatile
    internal var isDebugEnabled: Boolean = false
        private set

    /** Read when each request is built, so it must be set before any tag loads. */
    @Volatile
    internal var isCOPPACompliant: Boolean = false
        private set

    @Volatile
    internal var doNotSell: Boolean = false
        private set

    @Volatile
    internal var clickTimeoutMillis: Long = 10_000
        private set

    /** A GPP string set by the app. It replaces the stored one. */
    internal data class Gpp(
        val string: String,
        val sectionIds: List<Int>,
    )

    @Volatile
    internal var gpp: Gpp? = null
        private set

    /** Registered views, held weakly. */
    private val friendlyObstructions: MutableSet<View> =
        Collections.newSetFromMap(WeakHashMap<View, Boolean>())

    /**
     * Excludes a view that overlays ads from viewability measurement.
     *
     * Use it for controls that must sit on top of an ad, such as a floating action button. The view's
     * children are excluded too.
     *
     * @param view the view overlaying the ad. The SDK keeps a weak reference to it.
     */
    @MainThread
    public fun registerFriendlyObstruction(view: View) {
        friendlyObstructions.add(view)
        logDebug { "Registered friendly obstruction: ${view.javaClass.simpleName}" }
    }

    /** Includes a registered view in viewability measurement again. */
    @MainThread
    public fun unregisterFriendlyObstruction(view: View) {
        friendlyObstructions.remove(view)
    }

    /** Includes all registered views in viewability measurement again. */
    @MainThread
    public fun clearFriendlyObstructions() {
        friendlyObstructions.clear()
    }

    /** Whether the view is registered as a friendly obstruction. */
    internal fun isFriendlyObstruction(view: View): Boolean = friendlyObstructions.contains(view)

    /**
     * Turns debug mode on or off.
     *
     * In debug mode, the SDK logs its activity to Logcat under the tag `RevJetSDK`, and every WebView in
     * the app can be inspected at `chrome://inspect`. Don't enable it in release builds.
     */
    public fun setDebugEnabled(enabled: Boolean) {
        isDebugEnabled = enabled
    }

    /**
     * Sets the time limit for resolving a click's destination. The default is 10 seconds.
     *
     * A click that takes longer ends in `onError` with [RevJetError.ClickTimedOut].
     *
     * @param milliseconds the time limit. Values of zero or less are ignored.
     */
    public fun setClickTimeoutMillis(milliseconds: Long) {
        if (milliseconds <= 0) {
            logDebug { "Ignoring a click timeout of $milliseconds ms" }
            return
        }

        clickTimeoutMillis = milliseconds
    }

    /**
     * Records whether the user opted out of the sale or sharing of their personal information.
     *
     * Use this method if your app doesn't have a consent management platform (CMP) that stores the IAB
     * strings. After an opt-out, the SDK doesn't send the advertising identifier, and the ad server
     * doesn't set cookies or use personal data. Changes apply from the next ad request.
     */
    public fun setDoNotSell(doNotSell: Boolean) {
        this.doNotSell = doNotSell
        logDebug { "Do not sell ${if (doNotSell) "enabled" else "disabled"}" }
    }

    /**
     * Sets the IAB GPP string and the IDs of the sections that apply.
     *
     * Use this method if your consent management platform (CMP) doesn't store them under
     * `IABGPP_HDR_GppString` and `IABGPP_GppSID`. These values replace the stored ones, including the
     * section IDs. Pass `null` or an empty string to use the stored values again.
     */
    @JvmOverloads
    public fun setGPP(
        string: String?,
        sectionIds: List<Int> = emptyList(),
    ) {
        gpp = string?.takeIf { it.isNotEmpty() }?.let { Gpp(it, sectionIds) }
    }

    /**
     * Marks the app as directed to children under COPPA, the Children's Online Privacy Protection Act.
     *
     * When enabled, the SDK withholds the advertising identifier, reports ad tracking as limited, and
     * tells the ad server and the creative that the app is child-directed. Call this method before any
     * tag loads.
     *
     * @param enabled `true` for a child-directed app.
     */
    public fun setCOPPACompliance(enabled: Boolean) {
        isCOPPACompliant = enabled
        logDebug {
            if (enabled) {
                "COPPA compliance enabled - restricted data collection activated"
            } else {
                "COPPA compliance disabled"
            }
        }
    }
}
