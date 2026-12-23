package com.revjet.sdk

/** Keeps test traffic out of production statistics. Use it only during development. */
public enum class DebugMode(
    internal val value: String,
) {
    EMULATE("emulate"),
}
