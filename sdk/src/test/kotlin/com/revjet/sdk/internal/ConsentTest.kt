package com.revjet.sdk.internal

import com.revjet.sdk.Option
import com.revjet.sdk.OptionValue
import com.revjet.sdk.RevJetSDK
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

/** The consent the app's CMP stored, and the app set, as the ad request carries it. */
class ConsentTest {
    private val deviceId = "38400000-8cf0-11bd-b23e-10b96e40000d"

    @After
    fun tearDown() {
        RevJetSDK.setCOPPACompliance(false)
        RevJetSDK.setDoNotSell(false)
        RevJetSDK.setGPP(null)
    }

    private fun parameters(
        stored: Map<String, Any> = emptyMap(),
        isLimitAdTrackingEnabled: Boolean = false,
        options: List<Option> = emptyList(),
        customParameters: Map<String, String> = emptyMap(),
    ): List<Pair<String, String>> {
        val url =
            AdRequest.nativeUrl(
                tag = "tag355022",
                key = "b37",
                plcId = null,
                debugMode = null,
                options = options,
                customParameters = customParameters,
                identity = Identity.of("com.example.app", deviceId, isLimitAdTrackingEnabled, stored),
            )

        return url.substringAfter("?").split("&").map { parameter ->
            URLDecoder.decode(parameter.substringBefore("="), "UTF-8") to
                URLDecoder.decode(parameter.substringAfter("=", ""), "UTF-8")
        }
    }

    private fun List<Pair<String, String>>.value(name: String): String? = firstOrNull { it.first == name }?.second

    private fun vendorConsents(vendorId: Int): String = (1..800).joinToString("") { if (it == vendorId) "1" else "0" }

    // Advertising ID

    @Test
    fun `a user who allows tracking is sent with the identifier and unrestricted`() {
        val parameters = parameters()

        assertEquals(deviceId, parameters.value("_aaid"))
        assertEquals("0", parameters.value("lmt"))
        assertEquals("0", parameters.value("coppa"))
        assertNull(parameters.value("setCookieConsent"))
        assertNull(parameters.value("dmpUserDataConsent"))
    }

    @Test
    fun `limited ad tracking limits, rather than restricts, the user`() {
        val parameters = parameters(isLimitAdTrackingEnabled = true)

        assertNull(parameters.value("_aaid"))
        assertEquals("1", parameters.value("lmt"))
        assertEquals("no personal data is used", "false", parameters.value("dmpUserDataConsent"))
        assertNull("cookies, and so frequency capping, still work", parameters.value("setCookieConsent"))
    }

    @Test
    fun `COPPA restricts the user and reports tracking as limited`() {
        RevJetSDK.setCOPPACompliance(true)

        val parameters = parameters()

        assertNull(parameters.value("_aaid"))
        assertEquals("1", parameters.value("coppa"))
        assertEquals("1", parameters.value("lmt"))
        assertEquals("false", parameters.value("setCookieConsent"))
        assertEquals("false", parameters.value("dmpUserDataConsent"))
    }

    // GPP

    @Test
    fun `the GPP string the CMP stored is sent`() {
        val parameters = parameters(mapOf("IABGPP_HDR_GppString" to "DBABMA~CPXxRfA", "IABGPP_GppSID" to "7_8"))

        assertEquals("DBABMA~CPXxRfA", parameters.value("gpp"))
        assertEquals("7,8", parameters.value("gpp_sid"))
    }

    @Test
    fun `a GPP string the app set wins over the stored one until cleared`() {
        val stored = mapOf("IABGPP_HDR_GppString" to "DBABMA~stored")

        RevJetSDK.setGPP("DBABMA~set", listOf(7))
        assertEquals("DBABMA~set", parameters(stored).value("gpp"))
        assertEquals("7", parameters(stored).value("gpp_sid"))

        RevJetSDK.setGPP("")
        assertEquals("an empty string clears it too", "DBABMA~stored", parameters(stored).value("gpp"))
    }

    @Test
    fun `no GPP is sent when nothing is stored`() {
        val parameters = parameters()

        assertNull(parameters.value("gpp"))
        assertNull(parameters.value("gpp_sid"))
    }

    // TCF

    @Test
    fun `TCF is sent when GDPR applies, whether stored as a number or a string`() {
        for (gdprApplies in listOf<Any>(1, "1")) {
            val parameters =
                parameters(mapOf("IABTCF_gdprApplies" to gdprApplies, "IABTCF_TCString" to "CPXxRfAPXxRfA"))

            assertEquals("$gdprApplies stored", "true", parameters.value("gdpr"))
            assertEquals("CPXxRfAPXxRfA", parameters.value("gdpr_consent"))
        }
    }

    @Test
    fun `no gdpr key is sent when GDPR does not apply`() {
        val parameters = parameters(mapOf("IABTCF_gdprApplies" to 0, "IABTCF_TCString" to "CPXxRfAPXxRfA"))

        assertNull(parameters.value("gdpr"))
        assertNull(parameters.value("gdpr_consent"))
    }

    @Test
    fun `where GDPR applies the identifier needs RevJet's consent`() {
        val stored = mutableMapOf<String, Any>("IABTCF_gdprApplies" to 1)
        assertNull("no consent stored", parameters(stored).value("_aaid"))

        stored["IABTCF_PurposeConsents"] = "1111111111"
        stored["IABTCF_VendorConsents"] = vendorConsents(758)
        assertNull("consent for another vendor only", parameters(stored).value("_aaid"))

        stored["IABTCF_VendorConsents"] = vendorConsents(759)
        assertEquals(deviceId, parameters(stored).value("_aaid"))

        stored["IABTCF_PurposeConsents"] = "0111111111"
        assertNull("no consent to store information on the device", parameters(stored).value("_aaid"))
    }

    // US Privacy and do not sell

    @Test
    fun `a US Privacy opt-out restricts the user`() {
        val parameters = parameters(mapOf("IABUSPrivacy_String" to "1YYN"))

        assertEquals("1YYN", parameters.value("us_privacy"))
        assertNull(parameters.value("_aaid"))
        assertEquals("false", parameters.value("setCookieConsent"))
        assertEquals("false", parameters.value("dmpUserDataConsent"))
    }

    @Test
    fun `a US Privacy string without an opt-out leaves the user unrestricted`() {
        val parameters = parameters(mapOf("IABUSPrivacy_String" to "1YNN"))

        assertEquals(deviceId, parameters.value("_aaid"))
        assertNull(parameters.value("setCookieConsent"))
    }

    @Test
    fun `do not sell restricts the user`() {
        RevJetSDK.setDoNotSell(true)

        val parameters = parameters()

        assertEquals("1", parameters.value("dns"))
        assertNull(parameters.value("_aaid"))
        assertEquals("false", parameters.value("setCookieConsent"))
        assertEquals("false", parameters.value("dmpUserDataConsent"))
    }

    // The app's own parameters

    @Test
    fun `the app's own parameters and options win over what the SDK read`() {
        val parameters =
            parameters(
                stored = mapOf("IABTCF_gdprApplies" to 1, "IABTCF_TCString" to "stored"),
                options = listOf(Option.Custom(mapOf("lmt" to OptionValue.Integer(1)))),
                customParameters = mapOf("gdpr_consent" to "from-app", "_aaid" to ""),
            )

        assertEquals(listOf("from-app"), parameters.filter { it.first == "gdpr_consent" }.map { it.second })
        assertEquals(listOf(""), parameters.filter { it.first == "_aaid" }.map { it.second })
        assertEquals(listOf("1"), parameters.filter { it.first == "lmt" }.map { it.second })
        assertFalse(parameters.any { it.first == "_js_ifa" })
    }

    // The creative

    @Test
    fun `MRAID_ENV carries the signals, escaped`() {
        val identity =
            Identity.of(
                "com.example.app",
                deviceId,
                isLimitAdTrackingEnabled = false,
                stored = mapOf("IABGPP_HDR_GppString" to "DBABMA~env", "IABUSPrivacy_String" to "1YN'N"),
            )

        val environment = Mraid.environment(identity)

        assertTrue(environment, environment.contains("gpp: 'DBABMA~env'"))
        assertTrue(environment.contains("doNotSell: false"))
        assertFalse(environment.contains("1YN'N"))
    }
}
