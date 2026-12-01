package com.example.foldable.layout

import androidx.compose.ui.geometry.Rect
import com.example.foldable.fold.PlayerLayoutMode

/**
 * What a layout needs to place the player (all px, in the player's own coordinates).
 *
 * @param safe the area free of system bars and cutouts (and of the status chip at the top).
 */
data class LayoutGeometry(
    val width: Float,
    val height: Float,
    val density: Float,
    val safe: Rect,
) {
    fun dp(v: Float): Float = v * density
}

/**
 * Where every shared element of the player goes in one layout. The morph animates each value from the old spec to
 * the new one, so the elements themselves are never re-created.
 *
 * @param mirrorFraction reflection height as a fraction of the artwork height (0 hides it).
 * @param contentBias horizontal alignment of title, artist, progress labels and controls: 0 centered, -1 start.
 * @param navRail 0 = bottom bar, 1 = side rail. In between, the items glide between the two arrangements.
 * @param side the side panel (queue / library). [sideAlpha] 0 means it is folded away at [side].
 */
data class PlayerLayoutSpec(
    val mode: PlayerLayoutMode,
    val artwork: Rect,
    val mirrorFraction: Float,
    val info: Rect,
    val progress: Rect,
    val controls: Rect,
    val contentBias: Float,
    val navigation: Rect,
    val navRail: Float,
    val side: Rect,
    val sideAlpha: Float,
)

/** Sizes shared by the layouts, and helpers that place the shared elements. */
object LayoutMetrics {

    // Shared sizes (dp)
    const val PAD = 24f
    const val NAV_BAR = 72f
    const val NAV_RAIL = 88f
    const val INFO = 72f
    const val PROGRESS = 40f
    const val CONTROLS = 80f
    const val GAP_INFO = 16f
    const val GAP_PROGRESS = 8f
    const val BLOCK = INFO + GAP_INFO + PROGRESS + GAP_PROGRESS + CONTROLS
    const val MIRROR = 0.2f
    /** Title, progress and controls stacked from [top] between [left] and [right]. */
    fun block(g: LayoutGeometry, left: Float, right: Float, top: Float): Triple<Rect, Rect, Rect> {
        val info = Rect(left, top, right, top + g.dp(INFO))
        val progress = Rect(left, info.bottom + g.dp(GAP_INFO), right, info.bottom + g.dp(GAP_INFO + PROGRESS))
        val controls = Rect(left, progress.bottom + g.dp(GAP_PROGRESS), right, progress.bottom + g.dp(GAP_PROGRESS + CONTROLS))
        return Triple(info, progress, controls)
    }

    /** Largest square (plus its reflection) that fits [area] after padding, centered in it. */
    fun artwork(g: LayoutGeometry, area: Rect, mirror: Float): Rect {
        val pad = g.dp(PAD)
        val availW = (area.width - 2 * pad).coerceAtLeast(0f)
        val availH = (area.height - 2 * pad).coerceAtLeast(0f)
        // The reflection may run half its height under the next element.
        val reserve = 1f + mirror * 0.5f
        val size = minOf(availW, availH / reserve)
        val left = area.left + pad + (availW - size) / 2f
        val top = area.top + pad + (availH - size * reserve) / 2f
        return Rect(left, top, left + size, top + size)
    }

    /** Zero-size rect the side panel folds into when hidden. */
    fun foldedAt(x: Float, y: Float) = Rect(x, y, x, y)
}
