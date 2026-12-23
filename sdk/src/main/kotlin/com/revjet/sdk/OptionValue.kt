package com.revjet.sdk

import com.revjet.sdk.internal.JsLiteral

/**
 * The value of an [Option.Custom] entry.
 *
 * The type is preserved because it affects the output: `true` is a string in a URL, but a boolean in
 * JavaScript.
 */
public sealed interface OptionValue {
    public data class Text(
        public val value: String,
    ) : OptionValue

    public data class Integer(
        public val value: Int,
    ) : OptionValue

    public data class Decimal(
        public val value: Double,
    ) : OptionValue

    public data class Flag(
        public val value: Boolean,
    ) : OptionValue

    public companion object {
        @JvmStatic
        public fun of(value: String): OptionValue = Text(value)

        @JvmStatic
        public fun of(value: Int): OptionValue = Integer(value)

        @JvmStatic
        public fun of(value: Double): OptionValue = Decimal(value)

        @JvmStatic
        public fun of(value: Boolean): OptionValue = Flag(value)
    }
}

/** The value as a string, for a URL query parameter. */
internal val OptionValue.stringValue: String
    get() =
        when (this) {
            is OptionValue.Text -> value
            is OptionValue.Integer -> value.toString()
            is OptionValue.Decimal -> value.toString()
            is OptionValue.Flag -> value.toString()
        }

/** The value as a JavaScript literal, for the tag script. */
internal val OptionValue.jsLiteral: String
    get() =
        when (this) {
            is OptionValue.Text -> JsLiteral.string(value)
            is OptionValue.Integer -> value.toString()
            is OptionValue.Decimal -> value.toString()
            is OptionValue.Flag -> value.toString()
        }
