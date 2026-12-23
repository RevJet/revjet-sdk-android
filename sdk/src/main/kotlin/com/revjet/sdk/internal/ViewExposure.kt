package com.revjet.sdk.internal

import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.revjet.sdk.RevJetSDK

/**
 * Calculates how much of a view the user can see.
 *
 * The visible area is the view's rectangle, clipped to the window, without the parts covered by other
 * views. The percentage is calculated from that area, so the two values always match.
 */
internal object ViewExposure {
    fun calculate(view: View): ExposureData {
        if (!view.isAttachedToWindow || !view.isShown || view.isTransparent) return ExposureData.ZERO
        if (view.windowVisibility != View.VISIBLE) return ExposureData.ZERO
        if (view.width <= 0 || view.height <= 0) return ExposureData.ZERO

        val content = view.frameInWindow()
        val onScreen = Rect(content)
        if (!onScreen.intersect(visibleWindow(view))) return ExposureData.ZERO

        val visible = subtractObstructions(view, onScreen) ?: return ExposureData.ZERO
        val percentage = (visible.area.toFloat() / content.area.toFloat() * 100f).coerceIn(0f, 100f)

        if (percentage <= 0f) return ExposureData.ZERO

        val density = view.resources.displayMetrics.density

        // MRAID expects coordinates relative to the ad's top-left corner
        return ExposureData(
            exposedPercentage = percentage,
            visibleRectangle =
                RectF(
                    (visible.left - content.left) / density,
                    (visible.top - content.top) / density,
                    (visible.right - content.left) / density,
                    (visible.bottom - content.top) / density,
                ),
        )
    }

    /** Whether any ancestor is transparent. `isShown` covers only hidden ancestors. */
    private val View.isTransparent: Boolean
        get() = generateSequence(this) { it.parent as? View }.any { it.alpha <= 0f }

    /** The visible area of the window, without the system bars. */
    private fun visibleWindow(view: View): Rect {
        val root = view.rootView
        val window = Rect(0, 0, root.width, root.height)
        val insets =
            ViewCompat
                .getRootWindowInsets(view)
                ?.getInsets(WindowInsetsCompat.Type.systemBars())
                ?: return window

        return Rect(
            window.left + insets.left,
            window.top + insets.top,
            window.right - insets.right,
            window.bottom - insets.bottom,
        )
    }

    /** Removes the areas covered by views drawn above the ad, at each level up to the root. */
    private fun subtractObstructions(
        tracked: View,
        rect: Rect,
    ): Rect? {
        var remaining: Rect? = rect
        var view: View = tracked
        var parent = view.parent

        while (parent is ViewGroup) {
            val siblings = parent.childrenInDrawOrder()
            val index = siblings.indexOfFirst { it === view }

            for (position in (index + 1) until siblings.size) {
                remaining = subtractPaintedArea(siblings[position], remaining ?: return null)
            }

            view = parent
            parent = view.parent
        }

        return remaining
    }

    /**
     * Removes the area a view covers.
     *
     * A container that draws nothing itself can't cover the ad, so its children are checked instead.
     */
    private fun subtractPaintedArea(
        view: View,
        rect: Rect,
    ): Rect? {
        if (!view.isShown || view.alpha <= 0f) return rect
        if (RevJetSDK.isFriendlyObstruction(view)) return rect

        val frame = view.frameInWindow()
        if (!Rect.intersects(frame, rect)) return rect

        if (view.paintsOverContent) return RectSubtraction.subtract(rect, frame)

        var remaining: Rect? = rect
        if (view is ViewGroup) {
            for (child in view.childrenInDrawOrder()) {
                remaining = subtractPaintedArea(child, remaining ?: return null)
            }
        }

        return remaining
    }

    /** Whether the view draws anything itself. */
    private val View.paintsOverContent: Boolean
        get() {
            background?.let { background ->
                // Containers often have a transparent background, which draws nothing
                val paints = if (background is ColorDrawable) Color.alpha(background.color) > 0 else true
                if (paints) return true
            }

            return when (this) {
                is ImageView -> drawable != null
                is TextView -> !text.isNullOrEmpty()
                is SurfaceView, is TextureView, is WebView -> true
                else -> false
            }
        }

    /** Compares drawing order: by `z` first, then by index. */
    private fun ViewGroup.childrenInDrawOrder(): List<View> =
        (0 until childCount).map { getChildAt(it) }.sortedBy { it.z }

    private fun View.frameInWindow(): Rect {
        val location = IntArray(2)
        getLocationInWindow(location)

        return Rect(location[0], location[1], location[0] + width, location[1] + height)
    }
}
