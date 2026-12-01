package com.example.foldable.layout

import com.example.foldable.fold.PlayerLayoutMode

/** Picks the layout spec for a mode. BOOK / TABLETOP fall back to the width layout if the fold vanished meanwhile. */
object PlayerLayouts {

    fun spec(mode: PlayerLayoutMode, g: LayoutGeometry, sidePanel: Boolean): PlayerLayoutSpec {
        val panes = HingeAwareLayout.panes(g)
        return when (mode) {
            PlayerLayoutMode.COMPACT -> CompactPlayerLayout.spec(g, sidePanel)
            PlayerLayoutMode.MEDIUM -> ExpandedPlayerLayout.spec(g, expanded = false, sidePanel = sidePanel)
            PlayerLayoutMode.EXPANDED -> ExpandedPlayerLayout.spec(g, expanded = true, sidePanel = sidePanel)
            PlayerLayoutMode.BOOK ->
                if (panes != null) BookPlayerLayout.spec(g, panes) else ExpandedPlayerLayout.spec(g, expanded = true, sidePanel = sidePanel)
            PlayerLayoutMode.TABLETOP ->
                if (panes != null) TabletopPlayerLayout.spec(g, panes) else ExpandedPlayerLayout.spec(g, expanded = true, sidePanel = sidePanel)
        }
    }
}
