package com.revjet.sdk.internal

private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

/**
 * Percent-encodes the string for a URL query parameter.
 *
 * Encodes everything except unreserved characters. A space becomes `%20`, because `+` is valid only in
 * form bodies.
 */
internal fun String.percentEncoded(): String {
    val encoded = StringBuilder(length)

    for (byte in toByteArray(Charsets.UTF_8)) {
        val character = byte.toInt().toChar()
        if (byte >= 0 && UNRESERVED.indexOf(character) >= 0) {
            encoded.append(character)
        } else {
            encoded.append('%').append("%02X".format(byte.toInt() and 0xFF))
        }
    }

    return encoded.toString()
}
