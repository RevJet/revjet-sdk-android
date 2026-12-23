package com.revjet.sdk

import android.view.ViewGroup
import androidx.core.graphics.Insets

/**
 * The position of a [RevJetTagView] in its parent.
 *
 * [Top] and [Bottom] follow the height requested by the creative if the tag has
 * `updateDynamicHeight` on.
 */
public sealed class MountPreset {
    /** Fills the parent. */
    public data class FillParent(
        public val padding: Insets = Insets.NONE,
    ) : MountPreset()

    /** Along the top edge of the parent. */
    public data class Top(
        public val padding: Insets = Insets.NONE,
    ) : MountPreset()

    /** Along the bottom edge of the parent. */
    public data class Bottom(
        public val padding: Insets = Insets.NONE,
    ) : MountPreset()

    /**
     * Your own layout parameters.
     *
     * The view doesn't follow the height requested by the creative.
     */
    public data class Custom(
        public val layoutParams: ViewGroup.LayoutParams,
    ) : MountPreset()
}
