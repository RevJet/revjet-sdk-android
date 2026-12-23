package com.revjet.sdk.internal

import android.graphics.RectF

/**
 * How much of a view is visible, in the form MRAID reports it.
 *
 * Uses dp, as MRAID requires. The values are converted from pixels when they are measured.
 */
internal data class ExposureData(
    /** The visible percentage, from 0 to 100. */
    val exposedPercentage: Float,
    /** The visible area relative to the view's top-left corner, or `null` if nothing is visible. */
    val visibleRectangle: RectF? = null,
) {
    val isHalfVisible: Boolean get() = exposedPercentage >= 50f

    val isInvisible: Boolean get() = exposedPercentage == 0f

    companion object {
        val ZERO = ExposureData(exposedPercentage = 0f)
    }
}
