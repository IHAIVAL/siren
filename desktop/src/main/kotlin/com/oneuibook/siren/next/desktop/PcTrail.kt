package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.mutableStateListOf
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab

/**
 * Where the user was, over all places, for the row's back and forward, as a browser's. It looks at what the pages show
 * ([seen]) and leaves the phone's own way back, which closes the pages of one tab, as it is.
 */
class PcTrail(private val m: BrowseModel) {
    data class Place(val tab: Tab, val pages: List<Route>)

    private val past = mutableStateListOf<Place>()
    private val future = mutableStateListOf<Place>()
    private var now = place()

    val hasBack: Boolean get() = past.isNotEmpty()
    val hasForward: Boolean get() = future.isNotEmpty()

    fun place() = Place(m.tab, m.stack().toList())

    /** After every change of what the pages show. */
    fun seen() {
        val p = place()
        if (p == now) return
        // (the page's own way back, and the search field's ✕)
        val closed = p.tab == now.tab && p.pages == now.pages.dropLast(1)
        if (closed || now.tab == Tab.SEARCH && p == past.lastOrNull()) {
            if (past.lastOrNull() == p) past.removeAt(past.lastIndex)
            future += now
        } else {
            past += now
            if (past.size > KEPT) past.removeAt(0)
            future.clear()
        }
        now = p
    }

    fun back(): Boolean = go(past, future)
    fun forward(): Boolean = go(future, past)

    private fun go(from: MutableList<Place>, to: MutableList<Place>): Boolean {
        seen()
        val p = from.removeLastOrNull() ?: return false
        to += now
        now = p
        m.show(p.tab, p.pages)
        return true
    }

    private companion object { const val KEPT = 60 }
}
