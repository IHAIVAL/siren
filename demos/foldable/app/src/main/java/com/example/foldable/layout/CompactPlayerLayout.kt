package com.example.foldable.layout

import androidx.compose.ui.geometry.Rect
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.layout.HingeAwareLayout.BLOCK
import com.example.foldable.layout.HingeAwareLayout.MIRROR
import com.example.foldable.layout.HingeAwareLayout.NAV_BAR
import com.example.foldable.layout.HingeAwareLayout.PAD

/**
 * Cover screen / phone: artwork on top, centered title and controls below, navigation as a bottom bar.
 * With [sidePanel] the queue or library covers the player area (navigation stays).
 */
object CompactPlayerLayout {

    fun spec(g: LayoutGeometry, sidePanel: Boolean): PlayerLayoutSpec {
        val s = g.safe
        val nav = Rect(s.left, s.bottom - g.dp(NAV_BAR), s.right, s.bottom)
        val content = Rect(s.left, s.top, s.right, nav.top)
        val blockTop = content.bottom - g.dp(16f) - g.dp(BLOCK)
        val (info, progress, controls) = HingeAwareLayout.block(g, content.left + g.dp(PAD), content.right - g.dp(PAD), blockTop)
        val art = HingeAwareLayout.artwork(g, Rect(content.left, content.top, content.right, blockTop), MIRROR)
        return PlayerLayoutSpec(
            mode = PlayerLayoutMode.COMPACT,
            artwork = art,
            mirrorFraction = MIRROR,
            info = info,
            progress = progress,
            controls = controls,
            contentBias = 0f,
            navigation = nav,
            navRail = 0f,
            side = if (sidePanel) content else HingeAwareLayout.foldedAt(content.center.x, content.bottom),
            sideAlpha = if (sidePanel) 1f else 0f,
            hinge = null,
        )
    }
}
