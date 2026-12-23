package com.revjet.sdk

/** How a creative is scaled to its container. The aspect ratio is always preserved. */
public enum class ScaleMode(
    internal val value: String,
) {
    /** Fits the entire creative inside the container. */
    BEST_FIT("best-fit"),

    /** Matches the container's width. The height follows. */
    FIT_TO_WIDTH("fit-to-width"),

    /** Matches the container's height. The width follows. */
    FIT_TO_HEIGHT("fit-to-height"),
}
