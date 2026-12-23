package com.revjet.sdk

/** How a creative's width or height is determined. */
public enum class ResponsiveDimension(
    internal val value: String,
) {
    /** A predefined size that doesn't depend on the container. */
    FIXED("fixed"),

    /** The size follows the creative's content. */
    DYNAMIC("dynamic"),

    /** The size follows the container. */
    FIT("fit"),
}
