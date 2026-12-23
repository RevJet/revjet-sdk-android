package com.revjet.sdk

/**
 * Configures how the ad server and the creative behave.
 *
 * Options apply to native and web-based tags. They are sent as query parameters of the ad request, or
 * in the tag script's options object.
 */
public sealed class Option {
    /** The creative size to request, such as 300x250. */
    public data class ImpBannerSize(
        public val width: Int,
        public val height: Int,
    ) : Option()

    /** Hides the ad slot when no creative is served. */
    public data class Autohide(
        public val enabled: Boolean,
    ) : Option()

    /** Scales the creative to its container. */
    public data class Autoscale
        @JvmOverloads
        constructor(
            public val enabled: Boolean,
            public val mode: ScaleMode = ScaleMode.FIT_TO_WIDTH,
        ) : Option()

    /** Serves the ad from this domain instead of [Constants.ADS_DOMAIN]. */
    public data class CustomDomain(
        public val domain: String,
    ) : Option()

    /** The delivery format of the ad. */
    public data class Delivery(
        public val method: DeliveryMethod,
    ) : Option()

    /** Lets the creative adapt to the size of its container. */
    public data class Responsive(
        public val enabled: Boolean,
    ) : Option()

    /** How the creative's height is determined. */
    public data class ResponsiveHeight(
        public val dimension: ResponsiveDimension,
    ) : Option()

    /** How the creative's width is determined. */
    public data class ResponsiveWidth(
        public val dimension: ResponsiveDimension,
    ) : Option()

    /** Sizes the ad server can choose from, such as `300x250`. */
    public data class AdaptiveSizes(
        public val sizes: List<String>,
    ) : Option()

    /** Identifies your app to the ad server. */
    public data class InApp(
        public val value: String,
    ) : Option()

    /** Excludes the request from session tracking. */
    public data class NoSession(
        public val enabled: Boolean,
    ) : Option()

    /** Contextual content to pass to the creative. */
    public data class Content(
        public val value: String,
    ) : Option()

    /** Any other options the ad server supports. */
    public data class Custom(
        public val values: Map<String, OptionValue>,
    ) : Option()
}

/** The option's request parameters, in the order the ad server expects. */
internal val Option.queryItems: List<Pair<String, OptionValue>>
    get() =
        when (this) {
            is Option.ImpBannerSize -> listOf("_imp_banner_size" to OptionValue.Text("${width}x$height"))
            is Option.Autohide -> listOf("autohide" to OptionValue.Flag(enabled))
            is Option.Autoscale ->
                listOf(
                    "autoscale" to OptionValue.Flag(enabled),
                    "autoscale_mode" to OptionValue.Text(mode.value),
                )
            is Option.CustomDomain -> listOf("custom_domain" to OptionValue.Text(domain))
            is Option.Delivery -> listOf("delivery_method" to OptionValue.Text(method.value))
            is Option.Responsive -> listOf("responsive" to OptionValue.Flag(enabled))
            is Option.ResponsiveHeight -> listOf("responsive_height" to OptionValue.Text(dimension.value))
            is Option.ResponsiveWidth -> listOf("responsive_width" to OptionValue.Text(dimension.value))
            is Option.AdaptiveSizes -> listOf("adaptive_sizes" to OptionValue.Text(sizes.joinToString(",")))
            is Option.InApp -> listOf("in_app" to OptionValue.Text(value))
            is Option.NoSession -> listOf("no_session" to OptionValue.Flag(enabled))
            is Option.Content -> listOf("content" to OptionValue.Text(value))
            is Option.Custom -> values.map { it.key to it.value }
        }

/** The domain to request ads from. */
internal val List<Option>.domain: String
    get() = filterIsInstance<Option.CustomDomain>().firstOrNull()?.domain ?: Constants.ADS_DOMAIN

/** Whether a custom domain is set. */
internal val List<Option>.hasCustomDomain: Boolean
    get() = any { it is Option.CustomDomain }
