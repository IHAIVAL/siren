package com.example.foldable.fold

import androidx.compose.ui.geometry.Rect

/** How the device is physically held. Kept apart from the window width (see [PlayerLayoutMode]). */
enum class FoldPosture {
    /** Flat: an ordinary phone or tablet, or an open foldable lying flat. */
    NORMAL,

    /** A foldable showing its cover screen (no folding feature on this display, small display). */
    FOLDED,

    /** Half open. Shown in the status chip only: the layout still follows the window width. */
    HALF_OPENED,
}

/** Which player layout is shown. Chosen from the window width only. */
enum class PlayerLayoutMode {
    COMPACT,
    MEDIUM,
    EXPANDED,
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
    val hingeBounds: Rect?,
    val screenWidth: Int,
    val screenHeight: Int,
)
