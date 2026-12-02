package com.oneuibook.prism

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.view.animation.PathInterpolator

/**
 * Shared motion values (user 2026-12-02, "폴더블 UI 애니메이션 자연스럽게"): everything that moves when the window changes
 * size (fold / unfold, rotation, split-screen resize) runs on one timeline with one curve, so the cover, the dock, the
 * header and the controls start and arrive together. The split dividers settle with one spring.
 */
object Motion {
    /** One timeline for a window-size change: cover, dock, header (Material 3: about 300-400ms for size and place). */
    const val RESIZE_MS = 400L

    /** The controls (and an open lyrics / queue pane with them) fade in at their new places over the end of [RESIZE_MS]. */
    const val RESIZE_FADE_MS = 250L

    /** Spatial curve of those moves (Material 3 standard: quick start, long settle). */
    @JvmField val SPATIAL: TimeInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)

    /** A let-go divider glides to its stop on this spring (px, px/s); damped enough not to swing past it visibly. */
    const val SNAP_STIFFNESS = 520f
    const val SNAP_DAMPING = 0.9f

    /** A split handle's grip swelling under the finger and settling back: quick, with a slight bounce. */
    const val PRESS_STIFFNESS = 700f
    const val PRESS_DAMPING = 0.6f

    /** A divider let go this fast (dp/s) between two stops goes on to the next stop in that direction. */
    const val FLING_DP_PER_S = 1000f

    /** Let go within this distance (dp) of a stop, it stays at that stop whatever the speed (a deliberate placement). */
    const val ON_STOP_DP = 24f

    /** A shelf card opens its page growing out of the card (ShelfMotion, MainActivity.openItemFrom). */
    const val OPEN_MS = 450L

    /** Animations are on (developer options' animator scale is not 0, battery saver has not turned them off). */
    @JvmStatic fun enabled(): Boolean = ValueAnimator.areAnimatorsEnabled()
}
