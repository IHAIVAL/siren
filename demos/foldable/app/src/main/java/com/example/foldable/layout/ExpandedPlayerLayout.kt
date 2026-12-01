package com.example.foldable.layout

import androidx.compose.ui.geometry.Rect
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.layout.HingeAwareLayout.BLOCK
import com.example.foldable.layout.HingeAwareLayout.MIRROR
import com.example.foldable.layout.HingeAwareLayout.NAV_RAIL
import com.example.foldable.layout.HingeAwareLayout.PAD

/**
 * Unfolded / tablet (MEDIUM and EXPANDED): navigation rail on the start side, artwork and info side by side with the
 * text start-aligned. EXPANDED (and MEDIUM when the queue or library is chosen) adds a side panel at the end.
 */
object ExpandedPlayerLayout {

    /** Below this content width the artwork stacks above the info, as in the compact layout. */
    const val TWO_COLUMN_MIN_DP = 520f

    fun spec(g: LayoutGeometry, expanded: Boolean, sidePanel: Boolean): PlayerLayoutSpec {
        val s = g.safe
        val nav = Rect(s.left, s.top, s.left + g.dp(NAV_RAIL), s.bottom)
        val content = Rect(nav.right, s.top, s.right, s.bottom)
        val showSide = expanded || sidePanel
        val sideW = if (expanded) (content.width * 0.3f).coerceIn(g.dp(280f), g.dp(400f))
        else (content.width * 0.38f).coerceIn(g.dp(240f), g.dp(320f))
        val side = if (showSide) Rect(content.right - g.dp(PAD) - sideW, content.top + g.dp(PAD), content.right - g.dp(PAD), content.bottom - g.dp(PAD))
        else HingeAwareLayout.foldedAt(content.right, content.center.y)
        val main = if (showSide) Rect(content.left, content.top, side.left, content.bottom) else content
        val mode = if (expanded) PlayerLayoutMode.EXPANDED else PlayerLayoutMode.MEDIUM

        if (main.width < g.dp(TWO_COLUMN_MIN_DP)) {
            val blockTop = main.bottom - g.dp(PAD) - g.dp(BLOCK)
            val (info, progress, controls) = HingeAwareLayout.block(g, main.left + g.dp(PAD), main.right - g.dp(PAD), blockTop)
            return PlayerLayoutSpec(
                mode, HingeAwareLayout.artwork(g, Rect(main.left, main.top, main.right, blockTop), MIRROR), MIRROR,
                info, progress, controls, 0f, nav, 1f, side, if (showSide) 1f else 0f, null,
            )
        }

        val split = main.left + main.width * 0.5f
        val art = HingeAwareLayout.artwork(g, Rect(main.left, main.top, split, main.bottom), MIRROR)
        val left = split + g.dp(8f)
        val right = minOf(main.right - g.dp(PAD), left + g.dp(440f))
        val (info, progress, controls) = HingeAwareLayout.block(g, left, right, main.center.y - g.dp(BLOCK) / 2f)
        return PlayerLayoutSpec(
            mode = mode,
            artwork = art,
            mirrorFraction = MIRROR,
            info = info,
            progress = progress,
            controls = controls,
            contentBias = -1f,
            navigation = nav,
            navRail = 1f,
            side = side,
            sideAlpha = if (showSide) 1f else 0f,
            hinge = null,
        )
    }
}
