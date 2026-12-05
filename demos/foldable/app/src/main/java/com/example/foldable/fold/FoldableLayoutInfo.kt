package com.example.foldable.fold

import androidx.compose.ui.geometry.Rect
import androidx.window.layout.FoldingFeature

enum class HingeOrientation { VERTICAL, HORIZONTAL }

enum class HingeState { FLAT, HALF_OPENED }

enum class HingeOcclusion { NONE, FULL }

/**
 * A [FoldingFeature] copied into plain values so the resolver and layouts can be unit tested on the JVM.
 *
 * @param bounds the fold area in this window's coordinates (px). It may have zero width or height
 *   when the fold is a seam with no gap (most single-screen foldables).
 */
data class HingeInfo(
    val bounds: Rect,
    val orientation: HingeOrientation,
    val state: HingeState,
    val isSeparating: Boolean,
    val occlusion: HingeOcclusion,
)

/**
 * Everything the resolver needs about the current window.
 *
 * @param windowWidthPx width of the area the player draws in (px).
 * @param windowHeightPx height of that area (px).
 * @param density px per dp.
 * @param hinge the fold crossing this window, if any.
 * @param deviceHasHinge the device reports a hinge angle sensor (a foldable), even when no fold crosses this window.
 * @param displaySmallestDp smaller side of the largest window this display allows (dp). On a foldable's cover screen
 *   this is small; in split screen on the inner screen it is large. Used to tell "folded" from "split screen".
 */
data class FoldableLayoutInfo(
    val windowWidthPx: Int,
    val windowHeightPx: Int,
    val density: Float,
    val hinge: HingeInfo?,
    val deviceHasHinge: Boolean,
    val displaySmallestDp: Float,
) {
    val widthDp: Float get() = windowWidthPx / density
    val heightDp: Float get() = windowHeightPx / density
}

/**
 * Copies a [FoldingFeature] and moves its bounds from window coordinates into the player's own coordinates.
 *
 * @param originX left edge of the player area in window coordinates (px).
 * @param originY top edge of the player area in window coordinates (px).
 */
fun FoldingFeature.toHingeInfo(originX: Float = 0f, originY: Float = 0f): HingeInfo {
    val b = bounds
    return HingeInfo(
        bounds = Rect(b.left - originX, b.top - originY, b.right - originX, b.bottom - originY),
        orientation = if (orientation == FoldingFeature.Orientation.VERTICAL) HingeOrientation.VERTICAL else HingeOrientation.HORIZONTAL,
        state = if (state == FoldingFeature.State.HALF_OPENED) HingeState.HALF_OPENED else HingeState.FLAT,
        isSeparating = isSeparating,
        occlusion = if (occlusionType == FoldingFeature.OcclusionType.FULL) HingeOcclusion.FULL else HingeOcclusion.NONE,
    )
}
