package com.example.foldable.layout

import androidx.compose.ui.geometry.Rect
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.layout.HingeAwareLayout.MIRROR
import com.example.foldable.layout.HingeAwareLayout.NAV_BAR
import com.example.foldable.layout.HingeAwareLayout.PAD

/**
 * Vertical fold: artwork with its reflection on the left pane; title, progress, controls, the playlist panel and the
 * navigation bar on the right pane. Nothing is placed on the fold.
 */
object BookPlayerLayout {

    fun spec(g: LayoutGeometry, panes: Panes): PlayerLayoutSpec {
        val l = panes.first
        val r = panes.second
        val nav = Rect(r.left, r.bottom - g.dp(NAV_BAR), r.right, r.bottom)
        val (info, progress, controls) = HingeAwareLayout.block(g, r.left + g.dp(PAD), r.right - g.dp(PAD), r.top + g.dp(PAD * 2))
        val sideRoom = Rect(r.left + g.dp(PAD), controls.bottom + g.dp(PAD), r.right - g.dp(PAD), nav.top - g.dp(16f))
        val showSide = sideRoom.height >= g.dp(120f)
        return PlayerLayoutSpec(
            mode = PlayerLayoutMode.BOOK,
            artwork = HingeAwareLayout.artwork(g, l, MIRROR),
            mirrorFraction = MIRROR,
            info = info,
            progress = progress,
            controls = controls,
            contentBias = -1f,
            navigation = nav,
            navRail = 0f,
            side = if (showSide) sideRoom else HingeAwareLayout.foldedAt(r.right, r.center.y),
            sideAlpha = if (showSide) 1f else 0f,
            hinge = panes.hinge,
        )
    }
}
