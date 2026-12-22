package com.oneuibook.siren.next.desktop

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Tab

/** How the window is laid out (docs/RUST_PC_PLAN.md §11 Q8), the user's choice in 설정 > 테마와 색 > 창 배치. A window under [WIDE] dp is a phone's in each. */
class PcLayout(private val prefs: SharedPreferences) {
    /**
     * 1: a tablet's, the places in the bar below; 2: the places and the search field in a row above, the library at the left, the player at the right (the first choice);
     * 3: the same row and library, the player as a row along the foot, its lyrics and queue in a panel at the right. */
    var kind by mutableIntStateOf(prefs.getInt("pc_layout", 2).coerceIn(1, 3))
        private set
    /** The library's column shows its covers only, by the user's hand. */
    var narrow by mutableStateOf(prefs.getBoolean("pc_library_narrow", false))
        private set
    /** Counts the asks for the search field (Ctrl+K). */
    var searchAsked by mutableIntStateOf(0)
        private set
    /** Counts the playlists made in the library's column, for its list to be read again. */
    var made by mutableIntStateOf(0)

    fun choose(k: Int) { kind = k.coerceIn(1, 3); prefs.edit().putInt("pc_layout", kind).apply() }
    fun narrow(on: Boolean) { narrow = on; prefs.edit().putBoolean("pc_library_narrow", on).apply() }
    fun search(m: BrowseModel) { if (m.tab != Tab.SEARCH) m.select(Tab.SEARCH); searchAsked++ }

    companion object {
        const val WIDE = 840f
        const val OPEN_FROM = 1200f
        const val LIBRARY = 280f
        const val COVERS = 76f
        /** The pages keep this much beside an open library, or it goes down to its covers. */
        const val PAGES_MIN = 420f
        const val ROW = 60f
        const val GAP = 8f
        /** Under this many dp the row keeps the search field's glass only, and the field takes the places' room while something is searched for. */
        const val FIELD_FROM = 450f
        /** What the row keeps over the pages. */
        const val HEAD = ROW + GAP

        /** Layout 3's panel at the right, its margins with it, in a window [window] dp wide. */
        fun panel(window: Float): Float = (window * 0.28f).coerceIn(320f, 400f)

        /** The library's width beside pages that have [pane] dp with it, in a window [window] dp wide. */
        fun library(window: Float, pane: Float, narrow: Boolean): Float =
            if (narrow || window < OPEN_FROM || pane - LIBRARY < PAGES_MIN) COVERS else LIBRARY
    }
}
