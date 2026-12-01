package com.example.foldable.fold

import androidx.compose.ui.geometry.Rect

/** How the device is physically held. Kept apart from the window width (see [PlayerLayoutMode]). */
enum class FoldPosture {
    /** Flat: an ordinary phone or tablet, or an open foldable lying flat. */
    NORMAL,

    /** A foldable showing its cover screen (no folding feature on this display, small display). */
    FOLDED,

    /** Half open, but the fold does not split this window (for example it lies outside it). */
    HALF_OPENED,

    /** Half open with a vertical fold that splits the window into left and right. */
    BOOK,

    /** Half open with a horizontal fold that splits the window into top and bottom. */
    TABLETOP,
}

/** Which player layout is shown. Posture layouts win over the width classes. */
enum class PlayerLayoutMode {
    COMPACT,
    MEDIUM,
    EXPANDED,
    BOOK,
    TABLETOP,
}

/**
 * Result of [FoldableLayoutResolver.resolve].
 *
 * @param hingeBounds fold area in this window's own coordinates (px), or null when no fold crosses the window.
 * @param screenWidth window width in px.
 * @param screenHeight window height in px.
 */
data class FoldableState(
    val posture: FoldPosture,
    val layoutMode: PlayerLayoutMode,
    val isSeparating: Boolean,
    val hingeBounds: Rect?,
    val screenWidth: Int,
    val screenHeight: Int,
)
