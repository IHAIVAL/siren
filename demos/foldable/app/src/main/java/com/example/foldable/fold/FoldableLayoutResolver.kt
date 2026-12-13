package com.example.foldable.fold

/**
 * Picks the posture and the player layout.
 *
 * The layout follows the window width only (official window size classes):
 *
 * | window width | layout   |
 * |--------------|----------|
 * | 0–599dp      | COMPACT  |
 * | 600–839dp    | MEDIUM   |
 * | 840dp+       | EXPANDED |
 *
 * Unfolding a foldable widens the window, so COMPACT → MEDIUM is the single-screen → left/right split morph.
 * Half-open postures (book, tabletop) do not change the layout; the posture is only reported.
 */
object FoldableLayoutResolver {

    const val MEDIUM_MIN_DP = 600f
    const val EXPANDED_MIN_DP = 840f

    fun resolve(info: FoldableLayoutInfo): FoldableState = FoldableState(
        posture = posture(info),
        layoutMode = widthClass(info.widthDp),
        hingeBounds = info.hinge?.bounds,
        screenWidth = info.windowWidthPx,
        screenHeight = info.windowHeightPx,
    )

    fun posture(info: FoldableLayoutInfo): FoldPosture {
        val hinge = info.hinge
        if (hinge != null) return if (hinge.state == HingeState.HALF_OPENED) FoldPosture.HALF_OPENED else FoldPosture.NORMAL
        // No fold in this window. On a foldable that is either the cover screen (small display) or split screen on
        // the inner screen (large display): only the first one is "folded".
        return if (info.deviceHasHinge && info.displaySmallestDp < MEDIUM_MIN_DP) FoldPosture.FOLDED else FoldPosture.NORMAL
    }

    fun widthClass(widthDp: Float): PlayerLayoutMode = when {
        widthDp >= EXPANDED_MIN_DP -> PlayerLayoutMode.EXPANDED
        widthDp >= MEDIUM_MIN_DP -> PlayerLayoutMode.MEDIUM
        else -> PlayerLayoutMode.COMPACT
    }
}
