package com.oneuibook.siren.next.car

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Hit
import com.oneuibook.siren.next.browse.SearchKind
import com.oneuibook.siren.next.browse.Shelves
import com.oneuibook.siren.next.browse.UnifiedLibrary
import com.oneuibook.siren.next.browse.failedOf
import com.oneuibook.siren.next.browse.failedText
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import org.json.JSONArray

/**
 * What the car shows (docs/ANDROID_AUTO_PLAN.md 6): four tabs by kind over [Shelves], each of the source the phone's own
 * pages show. A row's id says all it takes to open or play it, so one the phone has forgotten since (its process ended)
 * still does. [page] and [pick] may read: off the main thread.
 */
class CarShelf(
    private val ctx: Context, private val m: BrowseModel, private val shelves: Shelves, private val search: CarSearch,
    /** A music server's song that can't be played where the car is (plan 4): not listed. */
    private val away: (BrowseItem) -> Boolean = { false },
    private val resume: () -> Resume? = { null },
) {
    /** What "이어서 듣기" goes on with: a place or a song, and the song it starts at. */
    class Resume(val title: String, val song: String, val image: String?)
    /** [open]: it opens a list, else it plays; [head]: the title it stands under; [grid]: a picture with its name under it; [song]: the track it is. */
    class Row(
        val id: String, val title: String, val sub: String = "", val open: Boolean = false, val image: String? = null, val icon: BIcon? = null,
        val head: String = "", val grid: Boolean = false, val song: String = "",
    )
    /** [note]: why there is nothing. */
    class Page(val rows: List<Row>, val note: String = "")
    /** What a row plays; [row]: as the car showed it. */
    class Pick(val row: Row, val play: () -> Unit)
    /** A pick that comes to nothing, and why, for the car's screen. */
    class NoPlay(val why: String) : Exception(why)

    /** The lists read last, for a pick in one of them. */
    private val kept = object : LinkedHashMap<String, Shelves.Shelf>(16, 0.75f, true) {
        override fun removeEldestEntry(e: Map.Entry<String, Shelves.Shelf>) = size > KEPT
    }

    fun tabs(): List<Row> = listOf(
        tab(HOME, R.string.tab_home, BIcon.HOME), tab(Shelves.LIKED, R.string.a11y_like, BIcon.HEART),
        tab(Shelves.LISTS, R.string.lib_playlists, BIcon.LIST), tab(Shelves.ALBUMS, R.string.lib_albums, BIcon.ALBUM),
    )

    private fun tab(what: String, name: Int, icon: BIcon) = Row(key(TAB, what), ctx.getString(name), open = true, icon = icon)

    /** The list under the row [id]; an unknown one is empty. */
    fun page(id: String): Page {
        val k = parts(id) ?: return Page(emptyList())
        return when (k.optString(0)) {
            TAB -> when (val what = k.optString(1)) {
                HOME -> home()
                Shelves.LIKED, Shelves.LISTS, Shelves.ALBUMS -> list(Shelves.key(what, if (m.unified) Shelves.ALL else m.source.prefix))
                else -> Page(emptyList())
            }
            SOURCE -> Source.ofPrefix(k.optString(1))?.let { Page(places(it)) } ?: Page(emptyList())
            OPEN -> list(k.optString(1))
            else -> Page(emptyList())
        }
    }

    /** The row [id] alone, for one who asks what it is; null: none of the car's. */
    fun row(id: String): Row? {
        val k = parts(id) ?: return null
        return when (k.optString(0)) {
            TAB -> tabs().firstOrNull { it.id == id }
            SOURCE, OPEN -> Row(id, k.optString(2), open = true)
            else -> null
        }
    }

    // ---- home

    private fun home(): Page {
        val rows = ArrayList<Row>()
        resume()?.let { r ->
            rows += Row(key(RESUME), r.title, if (r.song == r.title) "" else ctx.getString(R.string.car_resume_from, r.song), image = r.image,
                icon = BIcon.PLAY, head = ctx.getString(R.string.car_resume))
        }
        val s = if (m.unified) null else m.source
        val shut = s?.let(shelves::shut)
        val recent = if (shut != null) null else keep(key(RECENT, s?.prefix ?: Shelves.ALL)) { if (s == null) shelves.recentAll() else shelves.recent(s) }
        recent?.let { (k, l) -> rows += shown(k, l, l.title.ifEmpty { ctx.getString(R.string.home_recent) }, grid = true, marks = s == null) }
        // (one mode's own songs have no tab of their own)
        if (s == Source.LOCAL && recent?.second?.note?.isEmpty() == true)
            rows += Row(open(Shelves.key(Shelves.SONGS, s.prefix), ctx.getString(R.string.all_songs)), ctx.getString(R.string.all_songs), open = true, icon = BIcon.NOTE, head = ctx.getString(R.string.tab_library))
        // (the merged lists hold the streaming sources' already; the phone's own songs are in none of them)
        val others = if (s == null) listOf(Source.LOCAL) else m.sources.filter { it != s && shelves.shut(it) == null }
        others.forEach { rows += source(it) }
        return Page(rows, if (rows.isEmpty()) shut ?: recent?.second?.note.orEmpty() else "")
    }

    private fun source(s: Source): Row {
        val name = ctx.getString(Shelves.nameOf(s))
        val what = listOfNotNull(if (s == Source.LOCAL) R.string.all_songs else null, R.string.a11y_like, R.string.lib_playlists, R.string.lib_albums)
        return Row(key(SOURCE, s.prefix, name), name, what.joinToString(" · ") { ctx.getString(it) }, open = true,
            icon = if (s == Source.LOCAL) BIcon.STORAGE else BIcon.NOTE, head = ctx.getString(R.string.car_other_sources))
    }

    private fun places(s: Source): List<Row> = listOfNotNull(
        if (s == Source.LOCAL) shelves.place(Shelves.SONGS, s, R.string.all_songs, BIcon.NOTE) else null,
        shelves.place(Shelves.LIKED, s, R.string.a11y_like, BIcon.HEART), shelves.place(Shelves.LISTS, s, R.string.lib_playlists, BIcon.LIST),
        shelves.place(Shelves.ALBUMS, s, R.string.lib_albums, BIcon.ALBUM),
    ).map { Row(open(it.open!!, it.title), it.title, open = true, icon = it.icon) }

    // ---- lists

    private fun list(k: String): Page {
        val (at, l) = keep(k) { full(shut(k) ?: shelves.load(k)) }
        // (a merged list says which source each of its rows is of)
        val rows = shown(at, l, "", grid = !l.playable, marks = part(k, 1) == Shelves.ALL)
        if (rows.isEmpty() && l.rows.isNotEmpty()) return Page(rows, ctx.getString(R.string.net_away))
        if (!l.playable || rows.size < 2) return Page(rows, if (rows.isEmpty()) l.note.ifEmpty { ctx.getString(R.string.empty) } else "")
        val all = Row(key(SHUFFLE, k), ctx.getString(R.string.car_shuffle), if (l.next == null) ctx.getString(R.string.n_tracks, l.rows.size) else "", icon = BIcon.SHUFFLE)
        return Page(listOf(all) + rows)
    }

    /** A signed-out source's list: nothing is asked of it. Its playlists are still the shared ones. */
    private fun shut(k: String): Shelves.Shelf? {
        val s = Source.ofPrefix(part(k, 1)) ?: return null
        val why = if (part(k, 0) in listOf(Shelves.LIKED, Shelves.LISTS, Shelves.ALBUMS)) shelves.shut(s) else null
        return why?.let { Shelves.Shelf(rows = if (part(k, 0) == Shelves.LISTS) shelves.shared() else emptyList(), note = it) }
    }

    /** [l] with its next pages, as far as the car shows. */
    private fun full(l: Shelves.Shelf): Shelves.Shelf {
        var rows = l.rows
        var next = l.next
        while (rows.size < SHOWN) {
            // (a page that fails: what is there already is shown)
            val more = next?.let { n -> runCatching { n() }.getOrNull() }?.takeIf { it.rows.isNotEmpty() } ?: break
            rows = rows + more.rows
            next = more.next
        }
        return Shelves.Shelf(l.title, rows, l.note, next, l.playable, l.play)
    }

    private fun keep(k: String, read: () -> Shelves.Shelf): Pair<String, Shelves.Shelf> {
        val l = read()
        synchronized(kept) { if (l.rows.isEmpty()) kept.remove(k) else kept[k] = l }
        return k to l
    }

    /** The first [SHOWN] rows of [l], the list [k]; [first]: the title over those with none of their own. */
    private fun shown(k: String, l: Shelves.Shelf, first: String, grid: Boolean, marks: Boolean): List<Row> {
        var head = first
        return l.rows.asSequence().mapIndexedNotNull { i, r ->
            if (r.head.isNotEmpty()) head = r.head
            if (r.open == null && away(r.item)) null else row(k, i, r, head, grid, marks)
        }.take(SHOWN).toList()
    }

    private fun row(k: String, i: Int, r: Shelves.Row, head: String, grid: Boolean, marks: Boolean): Row {
        val mark = if (marks) UnifiedLibrary.markOf(r.item)?.let { ctx.getString(Shelves.nameOf(it)) } else null
        val sub = listOfNotNull(r.sub.ifEmpty { null } ?: kindOf(r.item), mark).joinToString(" · ")
        return if (r.open != null) Row(open(r.open, r.title), r.title, sub, open = true, image = r.image, icon = r.icon ?: iconOf(r.item), head = head, grid = grid)
            else Row(key(PLAY, k, i.toString(), r.item.uri), r.title, sub, image = r.image, icon = BIcon.NOTE, head = head, grid = grid, song = trackOf(r.item))
    }

    private fun kindOf(it: BrowseItem): String? = when {
        it.type == "playlist" -> ctx.getString(R.string.search_kind_playlist)
        it.isArtist -> ctx.getString(R.string.artist)
        else -> null
    }

    private fun iconOf(it: BrowseItem) = when { it.type == "liked" -> BIcon.HEART; it.type == "playlist" -> BIcon.LIST; it.isArtist -> BIcon.ARTIST; else -> BIcon.ALBUM }

    // ---- a search

    /** What a search for [q] shows: the top result, then the songs and the rest under their names, as on the phone's page. */
    fun found(q: String): Page {
        shelves.readLocal()
        val r = search.find(q)
        if (r.nowhere) return Page(emptyList(), ctx.getString(R.string.search_no_source))
        val rows = ArrayList<Row>()
        val u = r.ui
        fun put(name: Int, l: List<Hit>) { for (h in l) row(r.q, h, ctx.getString(name))?.let { n -> if (rows.none { it.id == n.id }) rows += n } }
        put(R.string.search_top, listOfNotNull(u.top))
        put(R.string.search_kind_song, u.songs)
        put(R.string.ytm_videos, u.videos)
        for ((k, name) in PLACES) put(name, u.shelves.filter { it.kind == k }.flatMap { it.hits })
        return Page(rows, if (rows.isNotEmpty()) "" else r.failed?.let(::whyFailed) ?: ctx.getString(R.string.car_not_found, r.q))
    }

    /** A result; null: the car can't show it (a podcast), or it can't be played now. */
    private fun row(q: String, h: Hit, head: String): Row? {
        val p = h.plays
        if (p.queue == null) return if (p.kind == null) null else shelves.opens(p.item).let { row("", 0, it, head, grid = false, marks = true) }
        if (p.kind == null || away(p.item)) return null
        val (k, l) = keepFound(q, p)
        return row(k, p.at, l.rows[p.at], head, grid = false, marks = true)
    }

    private fun keepFound(q: String, h: Hit) = keep(key(FOUND, h.src.prefix, q, h.kind!!.name)) { shelves.found(q, h.src, h.queue!!.items) }

    /**
     * What words said to the car play: the first result of the kind asked for, one named just so before the others; else
     * the search's top result. A playlist is looked for among the user's own first. An artist, album or playlist plays
     * from its first song, as the same song tapped on its page. Throws [NoPlay] with the reason when nothing does.
     */
    fun said(w: Said): Pick {
        var why: String? = null
        val sad = { note: String -> if (why == null && note.isNotEmpty()) why = note }
        if (w.kind == SearchKind.PLAYLISTS) mine(w.name, sad)?.let { return it }
        shelves.readLocal()
        val r = search.find(w.words)
        if (r.nowhere) throw NoPlay(ctx.getString(R.string.search_no_source))
        val u = r.ui
        val top = listOfNotNull(u.top)
        val all = top + u.songs + u.videos + u.shelves.filter { it.kind != null }.flatMap { it.hits }
        val named = if (w.kind == null) emptyList() else all.filter { it.kind == w.kind }.let { l -> l.filter { it.item.title.equals(w.name, ignoreCase = true) } + l }
        for (h in (named + top + u.songs + u.videos).distinct().take(TRIED))
            (if (h.queue != null) song(r.q, h) else if (h.kind != null) place(shelves.opens(h.item).open!!, sad) else null)?.let { return it }
        throw NoPlay(why ?: r.failed?.let(::whyFailed) ?: ctx.getString(R.string.car_not_found, w.words))
    }

    private fun song(q: String, h: Hit): Pick? = row(q, h, "")?.let { pick(it.id) }

    /** The playlist of the user's own named [name], of the sources the phone shows. */
    private fun mine(name: String, sad: (String) -> Unit): Pick? {
        val k = Shelves.key(Shelves.LISTS, if (m.unified) Shelves.ALL else m.source.prefix)
        val l = lately(k) ?: keep(k) { full(shut(k) ?: shelves.load(k)) }.second
        return l.rows.firstOrNull { it.title.equals(name, ignoreCase = true) }?.open?.let { place(it, sad) }
    }

    /** The first song that can be played of the place [k]; null: it has none, or could not be read ([sad] is told why). */
    private fun place(k: String, sad: (String) -> Unit): Pick? {
        val l = lately(k) ?: keep(k) { full(shelves.load(k)) }.second
        val i = l.rows.indexOfFirst { it.open == null && !away(it.item) }
        if (i < 0) sad(if (l.rows.isEmpty()) l.note else ctx.getString(R.string.net_away))
        return if (i < 0) null else pick(key(PLAY, k, i.toString(), l.rows[i].item.uri))
    }

    private fun whyFailed(e: Throwable): String = failedText(ctx, failedOf(e, m.spotify))

    // ---- a pick

    /** What the row [id] plays; null: it is not there any more, or it plays nothing. Read again when forgotten. */
    fun pick(id: String): Pick? {
        val k = parts(id) ?: return null
        val list = k.optString(1)
        val l = when (k.optString(0)) { PLAY, SHUFFLE -> lately(list) ?: again(list) else -> null } ?: return null
        val items = l.rows.map { it.item }
        if (k.optString(0) == SHUFFLE) return if (!l.playable || items.all(away)) null else
            Pick(Row(id, l.title.ifEmpty { ctx.getString(R.string.car_shuffle) }, ctx.getString(R.string.car_shuffle), image = l.rows.firstNotNullOfOrNull { it.image })) { l.play(items.filterNot(away), 0, true) }
        // (the list may have changed since: the song is what was picked, not its place)
        val uri = k.optString(3)
        val was = k.optString(2).toIntOrNull() ?: -1
        val i = if (items.getOrNull(was)?.uri == uri) was else items.indexOfFirst { it.uri == uri }
        val r = l.rows.getOrNull(i)?.takeIf { it.open == null } ?: return null
        return Pick(row(list, i, r, "", grid = false, marks = false)) { l.play(items, i, false) }
    }

    /** Whether [pick] answers without reading anything. */
    fun has(id: String): Boolean = lately(part(id, 1)) != null

    private fun lately(k: String): Shelves.Shelf? = synchronized(kept) { kept[k] }

    private fun again(k: String): Shelves.Shelf? {
        val s = part(k, 1)
        if (part(k, 0) == FOUND) { found(part(k, 2)); return lately(k) }
        val l = keep(k) {
            if (part(k, 0) == RECENT) shelves.read { if (s == Shelves.ALL) shelves.recentAll() else shelves.recent(Source.ofPrefix(s) ?: m.source) } else full(shut(k) ?: shelves.load(k))
        }.second
        // (signed out since, or Spotify asks to wait: said as the list itself says it; "couldn't load" is said of any row that is gone)
        if (l.rows.isEmpty() && l.note.isNotEmpty() && l.note != ctx.getString(R.string.load_failed)) throw NoPlay(l.note)
        return l.takeIf { it.rows.isNotEmpty() }
    }

    /** The row of the song [track] in the list picked from last ([id]: the row picked), as the car shows it: its "now playing" mark is by the id. */
    fun rowOf(track: String, id: String): String? {
        val list = part(id, 1)
        val l = lately(list) ?: return null
        val i = l.rows.indexOfFirst { it.open == null && trackOf(it.item) == track }
        return if (i < 0) null else key(PLAY, list, i.toString(), l.rows[i].item.uri)
    }

    companion object {
        const val ROOT = "root"
        /** As many rows of a list as the car is sent (it pages nothing, and cuts long ones itself while driving). */
        const val SHOWN = 100
        private const val KEPT = 12
        private const val TAB = "tab"
        private const val HOME = "home"
        private const val SOURCE = "source"
        private const val OPEN = "open"
        private const val PLAY = "play"
        private const val SHUFFLE = "shuffle"
        private const val RESUME = "resume"
        private const val RECENT = "recent"
        private const val FOUND = "found"
        /** Results tried in turn when the first can't be played. */
        private const val TRIED = 4
        private val PLACES = listOf(SearchKind.ALBUMS to R.string.search_kind_album, SearchKind.ARTISTS to R.string.artist, SearchKind.PLAYLISTS to R.string.search_kind_playlist)

        internal fun key(vararg s: String) = JSONArray(s.toList()).toString()
        private fun parts(id: String): JSONArray? = runCatching { JSONArray(id) }.getOrNull()
        private fun part(id: String, i: Int): String = parts(id)?.optString(i).orEmpty()
        private fun open(list: String, title: String) = key(OPEN, list, title)

        val HOME_TAB = key(TAB, HOME)
        val TABS = listOf(HOME, Shelves.LIKED, Shelves.LISTS, Shelves.ALBUMS).map { key(TAB, it) }
        val GO_ON = key(RESUME)

        /** The player's id of a song of a list ([com.oneuibook.siren.next.state.TrackId]); "": none. */
        internal fun trackOf(it: BrowseItem): String = when {
            it.uri.startsWith("spotify:track:") -> Source.SPOTIFY.prefix + ":" + it.uri.substringAfterLast(':')
            Ytm.isYtmSong(it) -> LocalSong.ofYtm(Ytm.ytmItem(it)).trackId.value
            else -> it.id
        }
    }
}
