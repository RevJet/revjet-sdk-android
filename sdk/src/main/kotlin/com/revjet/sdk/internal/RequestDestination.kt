package com.revjet.sdk.internal

import com.revjet.sdk.RevJetError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.URI

/**
 * Decides whether the SDK can send a request to a URL.
 *
 * Creatives choose the URL of a click, so the SDK only connects to publicly routable addresses. Hosts
 * are resolved before they are checked, which also covers alternative forms of an address, such as
 * `127.1` or `2130706433`.
 */
internal object RequestDestination {
    private val allowedSchemes = setOf("http", "https")

    /** Whether the SDK can send a request to the URL. */
    suspend fun isAllowed(url: String): Boolean =
        try {
            check(url)
            true
        } catch (_: RevJetError) {
            false
        }

    /**
     * Checks that the SDK can send a request to the URL.
     *
     * @throws RevJetError.BlockedDestination if the URL isn't allowed.
     * @throws RevJetError.NoRedirectURL if its host can't be resolved, as when the device is offline.
     */
    suspend fun check(url: String) {
        withContext(Dispatchers.IO) {
            val uri = runCatching { URI(url) }.getOrNull()
            val host = uri?.host
            if (host.isNullOrEmpty() || uri.scheme?.lowercase() !in allowedSchemes) {
                throw RevJetError.BlockedDestination(url)
            }

            val addresses =
                runCatching { InetAddress.getAllByName(host) }
                    .getOrElse { throw RevJetError.NoRedirectURL(it) }

            if (addresses.isEmpty() || !addresses.all { isPubliclyRoutable(it) }) {
                throw RevJetError.BlockedDestination(url)
            }
        }
    }

    private fun isPubliclyRoutable(address: InetAddress): Boolean {
        val bytes = address.address

        return when (bytes.size) {
            4 -> isPubliclyRoutable(bytes.toIPv4())
            16 -> isPubliclyRoutable(bytes)
            else -> false
        }
    }

    private fun ByteArray.toIPv4(): Long {
        var value = 0L
        for (byte in this) {
            value = (value shl 8) or (byte.toLong() and 0xFF)
        }

        return value
    }

    private fun isPubliclyRoutable(value: Long): Boolean {
        when ((value ushr 24).toInt()) {
            0, 10, 127 -> return false // this network, private, loopback
        }

        when ((value ushr 28).toInt()) {
            0xE, 0xF -> return false // multicast, reserved, broadcast
        }

        if (value and 0xFFC0_0000L == 0x6440_0000L) return false // 100.64/10, carrier grade NAT
        if (value and 0xFFF0_0000L == 0xAC10_0000L) return false // 172.16/12, private
        if (value and 0xFFFF_0000L == 0xC0A8_0000L) return false // 192.168/16, private
        if (value and 0xFFFF_0000L == 0xA9FE_0000L) return false // 169.254/16, link local
        if (value and 0xFFFE_0000L == 0xC612_0000L) return false // 198.18/15, benchmarking

        return true
    }

    private fun isPubliclyRoutable(bytes: ByteArray): Boolean {
        // IPv4-mapped and IPv4-compatible addresses store the IPv4 address in the last four bytes
        val prefix = bytes.take(12)
        val isMapped =
            prefix.take(10).all { it == 0.toByte() } &&
                prefix[10] == 0xFF.toByte() &&
                prefix[11] == 0xFF.toByte()

        if (isMapped || prefix.all { it == 0.toByte() }) {
            val value = bytes.copyOfRange(12, 16).toIPv4()

            // `::` is the unspecified address, and `::1` is the loopback address
            return if (value <= 1L) false else isPubliclyRoutable(value)
        }

        val first = bytes[0].toInt() and 0xFF
        val second = bytes[1].toInt() and 0xFF

        if (first == 0xFF) return false // multicast
        if (first and 0xFE == 0xFC) return false // unique local
        if (first == 0xFE && second and 0xC0 == 0x80) return false // link local

        return true
    }
}
