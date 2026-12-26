package com.oneuibook.siren.next.watch

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Shelves
import com.oneuibook.siren.next.browse.SourceMark
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
import org.json.JSONArray

/**
 * The lists the watch looks through (docs/WATCH_PLAN.md 7): [Shelves] as the watch shows them, under a first list for each
 * source. [load] blocks: off the main thread.
 */
class WatchShelf(private val ctx: Context, private val m: BrowseModel, a: BrowseActions, ytmIn: () -> Boolean = { YtmAuth.signedIn }) {
    /** A row and what it stands for; [image]: its picture's address. */
    class Row(val item: BrowseItem, val shown: WatchList.Row, val image: String? = item.image)
    /** A list; [next]: its following rows, with what comes after them. [play] ([i], shuffled) runs on the main thread. */
    class Shelf(
        val title: String = "", val rows: List<Row> = emptyList(), val sources: List<WatchList.Source> = emptyList(), val note: String = "",
        val next: (() -> Shelf)? = null, val playable: Boolean = false, val play: (List<BrowseItem>, Int, Boolean) -> Unit = { _, _, _ -> },
    )

    private val shelves = Shelves(ctx, m, a, ytmIn)

    /** The key of the list a watch opens first: the source the phone's own pages show. */
    fun first(): String = key(ROOT, m.source.prefix)

    fun load(key: String): Shelf {
        val k = runCatching { JSONArray(key) }.getOrNull()
        if (k?.optString(0) != ROOT) return of(shelves.load(key))
        val s = Source.ofPrefix(k.optString(1)) ?: m.source
        return of(shelves.read { root(s) }, sources(s))
    }

    private fun of(s: Shelves.Shelf, sources: List<WatchList.Source> = emptyList()): Shelf =
        Shelf(s.title, s.rows.map(::row), sources, s.note, s.next?.let { n -> { of(n()) } }, s.playable, s.play)

    private fun row(r: Shelves.Row) = Row(r.item, WatchList.Row(r.title, r.sub, r.open.orEmpty(), r.icon?.name.orEmpty(), head = r.head), r.image)

    private fun root(s: Source): Shelves.Shelf {
        val shared = shelves.shared()
        val shut = shelves.shut(s)
        val of = if (shut != null) Shelves.Shelf(note = shut) else {
            val recent = shelves.recent(s)
            val own = if (s == Source.LOCAL) listOfNotNull(shelves.place(Shelves.SONGS, s, R.string.all_songs, BIcon.NOTE), shelves.place(Shelves.ALBUMS, s, R.string.lib_albums, BIcon.ALBUM),
                    if (shared.isEmpty()) null else shelves.place(Shelves.LISTS, s, R.string.lib_playlists, BIcon.LIST))
                else listOf(shelves.place(Shelves.LIKED, s, R.string.a11y_like, BIcon.HEART), shelves.place(Shelves.LISTS, s, R.string.lib_playlists, BIcon.LIST))
            if (recent.note.isNotEmpty()) recent else Shelves.Shelf(rows = own + Shelves.under(recent.title, recent.rows), play = recent.play)
        }
        // (nothing to show of this source but the shared playlists: those are the phone's own)
        return if (of.note.isNotEmpty() && shared.isNotEmpty()) Shelves.Shelf(rows = listOf(shelves.place(Shelves.LISTS, Source.LOCAL, R.string.upl_title, BIcon.LIST)), note = of.note, play = of.play) else of
    }

    private fun sources(on: Source) = m.sources.map { x ->
        val mark = SourceMark.of(x)
        WatchList.Source(ctx.getString(Shelves.nameOf(x)), key(ROOT, x.prefix), mark.icon.name, mark.bg.toArgb(), mark.ink.toArgb(), x == on)
    }

    companion object {
        private const val ROOT = "root"
        internal fun key(vararg s: String) = Shelves.key(*s)
    }
}
