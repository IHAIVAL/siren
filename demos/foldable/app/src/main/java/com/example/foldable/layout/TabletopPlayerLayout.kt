package com.example.foldable.layout

import androidx.compose.ui.geometry.Rect
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.layout.HingeAwareLayout.BLOCK
import com.example.foldable.layout.HingeAwareLayout.NAV_RAIL
import com.example.foldable.layout.HingeAwareLayout.PAD

/**
 * Horizontal fold: artwork alone on the upper half (no reflection, it would cross the fold); title, progress and
 * controls on the lower half with a navigation rail, and the queue beside them when there is room.
 */
object TabletopPlayerLayout {

    const val SIDE_MIN_DP = 720f

    fun spec(g: LayoutGeometry, panes: Panes): PlayerLayoutSpec {
        val top = panes.first
        val bottom = panes.second
        val nav = Rect(bottom.left, bottom.top, bottom.left + g.dp(NAV_RAIL), bottom.bottom)
        val rest = Rect(nav.right, bottom.top, bottom.right, bottom.bottom)
        val showSide = rest.width >= g.dp(SIDE_MIN_DP)
        val sideW = minOf(g.dp(320f), rest.width * 0.35f)
        val side = if (showSide) Rect(rest.right - g.dp(PAD) - sideW, rest.top + g.dp(16f), rest.right - g.dp(PAD), rest.bottom - g.dp(16f))
        else HingeAwareLayout.foldedAt(rest.right, rest.center.y)
        val blockRight = if (showSide) side.left - g.dp(PAD) else rest.right - g.dp(PAD)
        val blockTop = maxOf(bottom.top + g.dp(8f), bottom.center.y - g.dp(BLOCK) / 2f)
        val (info, progress, controls) = HingeAwareLayout.block(g, rest.left + g.dp(PAD), blockRight, blockTop)
        return PlayerLayoutSpec(
            mode = PlayerLayoutMode.TABLETOP,
            artwork = HingeAwareLayout.artwork(g, top, 0f),
            mirrorFraction = 0f,
            info = info,
            progress = progress,
            controls = controls,
            contentBias = 0f,
            navigation = nav,
            navRail = 1f,
            side = side,
            sideAlpha = if (showSide) 1f else 0f,
            hinge = panes.hinge,
        )
    }
}
