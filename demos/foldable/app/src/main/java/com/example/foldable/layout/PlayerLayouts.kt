package com.example.foldable.layout

import com.example.foldable.fold.PlayerLayoutMode

/** Picks the layout spec for a mode. */
object PlayerLayouts {

    fun spec(mode: PlayerLayoutMode, g: LayoutGeometry, sidePanel: Boolean): PlayerLayoutSpec = when (mode) {
        PlayerLayoutMode.COMPACT -> CompactPlayerLayout.spec(g, sidePanel)
        PlayerLayoutMode.MEDIUM -> ExpandedPlayerLayout.spec(g, expanded = false, sidePanel = sidePanel)
        PlayerLayoutMode.EXPANDED -> ExpandedPlayerLayout.spec(g, expanded = true, sidePanel = sidePanel)
    }
}
