package com.example.foldable.fold

/**
 * Picks the posture and the player layout.
 *
 * | window width | layout   |
 * |--------------|----------|
 * | 0–599dp      | COMPACT  |
 * | 600–839dp    | MEDIUM   |
 * | 840dp+       | EXPANDED |
 * | vertical fold that splits the window   | BOOK     |
 * | horizontal half-open fold that splits it | TABLETOP |
 *
 * A posture layout wins over the width classes, but only when the fold really splits the content: it must be
 * separating (or fully occluding) and leave usable room on both sides.
 */
object FoldableLayoutResolver {

    const val MEDIUM_MIN_DP = 600f
    const val EXPANDED_MIN_DP = 840f

    /** Each side of the fold needs at least this much room before a split layout is used. */
    const val MIN_PANE_DP = 200f

    fun resolve(info: FoldableLayoutInfo): FoldableState {
        val posture = posture(info)
        val splits = info.hinge?.let { splitsContent(it, info) } ?: false
        return FoldableState(
            posture = posture,
            layoutMode = layoutMode(info, posture),
            isSeparating = splits,
            hingeBounds = info.hinge?.bounds,
            screenWidth = info.windowWidthPx,
            screenHeight = info.windowHeightPx,
        )
    }

    fun posture(info: FoldableLayoutInfo): FoldPosture {
        val hinge = info.hinge
        if (hinge != null) {
            if (hinge.state == HingeState.FLAT) return FoldPosture.NORMAL
            if (!splitsContent(hinge, info)) return FoldPosture.HALF_OPENED
            return if (hinge.orientation == HingeOrientation.VERTICAL) FoldPosture.BOOK else FoldPosture.TABLETOP
        }
        // No fold in this window. On a foldable that is either the cover screen (small display) or split screen on
        // the inner screen (large display): only the first one is "folded".
        return if (info.deviceHasHinge && info.displaySmallestDp < MEDIUM_MIN_DP) FoldPosture.FOLDED else FoldPosture.NORMAL
    }

    fun layoutMode(info: FoldableLayoutInfo, posture: FoldPosture = posture(info)): PlayerLayoutMode {
        val hinge = info.hinge
        if (hinge != null && splitsContent(hinge, info)) {
            // A vertical separating fold always splits left/right (book, or a flat dual screen).
            if (hinge.orientation == HingeOrientation.VERTICAL) return PlayerLayoutMode.BOOK
            // A horizontal fold: tabletop when half open, or a flat dual screen with a real gap.
            if (posture == FoldPosture.TABLETOP || hinge.isSeparating) return PlayerLayoutMode.TABLETOP
        }
        return widthClass(info.widthDp)
    }

    fun widthClass(widthDp: Float): PlayerLayoutMode = when {
        widthDp >= EXPANDED_MIN_DP -> PlayerLayoutMode.EXPANDED
        widthDp >= MEDIUM_MIN_DP -> PlayerLayoutMode.MEDIUM
        else -> PlayerLayoutMode.COMPACT
    }

    /** The fold separates (or hides) content and both sides of it have room for a pane. */
    fun splitsContent(hinge: HingeInfo, info: FoldableLayoutInfo): Boolean {
        if (!hinge.isSeparating && hinge.occlusion != HingeOcclusion.FULL) return false
        val minPane = MIN_PANE_DP * info.density
        val b = hinge.bounds
        return if (hinge.orientation == HingeOrientation.VERTICAL) {
            b.left >= minPane && info.windowWidthPx - b.right >= minPane
        } else {
            b.top >= minPane && info.windowHeightPx - b.bottom >= minPane
        }
    }
}
