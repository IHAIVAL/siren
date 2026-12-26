package com.oneuibook.siren.next.browse

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.UnifiedLibrary.Kind
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFeeds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The library for the screens that are not the phone's own (the watch, the car's): read as the phone's pages read it (the
 * same requests, kept answers and rules) and played as a tap on those pages plays. A list's key says all it takes to read
 * it again, so one the phone has forgotten since (its process ended) still opens and plays. [load] blocks: off the main
 * thread. How a list looks is each screen's own.
 */
class Shelves(private val ctx: Context, private val m: BrowseModel, private val a: BrowseActions, private val ytmIn: () -> Boolean = { YtmAuth.signedIn }) {
    /** A row and what it stands for; [open]: the key of the list it opens, null: a song; [icon]: for one with no picture; [head]: the title over it and the rows after. */
    class Row(val item: BrowseItem, val title: String, val sub: String = "", val open: String? = null, val icon: BIcon? = null, val image: String? = item.image, val head: String = "") {
        fun under(head: String) = Row(item, title, sub, open, icon, image, head)
    }
    /** A list; [next]: its following rows, with what comes after them. [play] ([i], shuffled) runs on the main thread. */
    class Shelf(
        val title: String = "", val rows: List<Row> = emptyList(), val note: String = "", val next: (() -> Shelf)? = null,
        val playable: Boolean = false, val play: (List<BrowseItem>, Int, Boolean) -> Unit = { _, _, _ -> },
    )

    fun load(key: String): Shelf {
        val k = runCatching { JSONArray(key) }.getOrNull() ?: return Shelf(note = ctx.getString(R.string.load_failed))
        val s = Source.ofPrefix(k.optString(1))
        return read {
            when (k.optString(0)) {
                LIKED -> when { k.optString(1) == ALL -> mergedLiked(null); s == Source.YTM -> ytmLiked(); s == Source.LOCAL -> mergedLiked(s); else -> spotifyLiked(Listings.path("liked")) }
                LISTS -> if (k.optString(1) == ALL) merged(Kind.PLAYLISTS) else lists(s ?: m.source)
                SONGS -> localSongs(null)
                ALBUMS -> if (k.optString(1) == ALL) merged(Kind.ALBUMS) else albums(s ?: Source.LOCAL)
                ITEM -> songsOf(BrowseItem(k.optString(1), k.optString(2), k.optString(3), k.optString(4)))
                else -> Shelf(note = ctx.getString(R.string.load_failed))
            }
        }
    }

    /** [f], or why it can't be read. */
    fun read(f: () -> Shelf): Shelf = try { f() } catch (e: Exception) { Shelf(note = failedText(ctx, failedOf(e, m.spotify))) }

    // ---- a source's places

    /** Why nothing of [s] can be shown; null: it can. */
    fun shut(s: Source): String? = when (s) {
        Source.SPOTIFY -> if (m.loggedIn()) null else ctx.getString(R.string.login_needed)
        Source.YTM -> if (ytmIn()) null else ctx.getString(R.string.ytm_library_signin)
        Source.LOCAL -> null
    }

    fun place(what: String, s: Source, name: Int, icon: BIcon): Row {
        val t = ctx.getString(name)
        return Row(BrowseItem(what, "", "", t), t, open = key(what, s.prefix), icon = icon, image = null)
    }

    /** What was played lately of [s], at most [RECENT]. */
    fun recent(s: Source): Shelf = when (s) {
        Source.LOCAL -> local { st ->
            val seen = m.seen().mapNotNull(m::localPlace).take(RECENT)
            Shelf(ctx.getString(if (seen.isEmpty()) R.string.recently_added else R.string.home_recent),
                seen.ifEmpty { LocalPages.groups(st.songs, true, LocalLibrary.SHOW_ALL).take(RECENT) }.map(::opens))
        }
        // (what was played lately is an extra: the rest is there without it)
        Source.SPOTIFY -> Shelf(ctx.getString(R.string.home_recent), runCatching { spotifyPlaces(m.seen(), all = false) }.getOrDefault(emptyList()).map(::opens))
        Source.YTM -> {
            // (YouTube Music's own first row, "listen again" for most: Siren keeps no places of it)
            val shelf = runCatching { YtmFeeds.home(YtmPages.catalog()).shelves.firstOrNull { it.items.isNotEmpty() } }.getOrNull()
            Shelf(shelf?.title.orEmpty(), shelf?.items.orEmpty().take(RECENT).map(Ytm::item).map { if (Ytm.isYtmSong(it)) song(it) else opens(it) },
                play = { l, i, _ -> l.getOrNull(i)?.let { tapped -> val songs = l.filter(Ytm::isYtmSong); a.playYtm(songs.map(Ytm::ytmItem), songs.indexOf(tapped)) } })
        }
    }

    /** What was played lately of every source, as the unified home shows it. */
    fun recentAll(): Shelf {
        if (m.seen().any { BrowseModel.isLocalPlace(it.uri) }) readLocal()
        val l = runCatching { spotifyPlaces(m.seen(), all = true) }.getOrElse { runCatching { spotifyPlaces(m.seen(), all = true, plays = false) }.getOrDefault(emptyList()) }
        return Shelf(ctx.getString(R.string.home_recent), l.map(::opens))
    }

    private fun spotifyPlaces(seen: List<SeenPlace>, all: Boolean, plays: Boolean = true): List<BrowseItem> {
        val spotify = !all || m.loggedIn()
        return HomeRows.recentPlaces(m.spotify, if (spotify && plays) m.spotify.page(HomeRows.RECENT) else JSONArray(), seen, RECENT, ctx.getString(R.string.lib_liked),
            m::localPlace, m::sharedPlace, if (all) m::ytmPlace else ({ null }), spotify)
    }

    // ---- playlists and albums

    fun shared(): List<Row> = m.playlists?.list().orEmpty().filter { it.tracks.isNotEmpty() }.map(::sharedRow)

    /** By how many songs it has, not its description: the line is short here. */
    private fun sharedRow(p: UnifiedPlaylists.Playlist) = opens(UnifiedLibrary.shared(p).copy(subtitle = ""))

    /** The shared playlists, then the service's own. */
    private fun lists(s: Source): Shelf {
        val title = ctx.getString(R.string.lib_playlists)
        val shared = shared()
        if (s == Source.LOCAL) return Shelf(title, shared)
        val name = ctx.getString(nameOf(s))
        val first = if (s == Source.YTM) Shelf(rows = YtmLibraryPages.load(YtmLibraryPages.PLAYLISTS).map(Ytm::item).map(::opens)) else spotifyPage(Listings.path("playlists"), ::opens)
        if (shared.isEmpty()) return Shelf(title, first.rows, next = first.next)
        return Shelf(title, under(ctx.getString(R.string.upl_title), shared) + under(name, first.rows), next = first.next)
    }

    private fun albums(s: Source): Shelf {
        val title = ctx.getString(R.string.lib_albums)
        return when (s) {
            Source.LOCAL -> local { Shelf(title, LocalPages.groups(it.songs, true, LocalLibrary.SHOW_ALL).map(::opens)) }
            Source.YTM -> Shelf(title, YtmLibraryPages.load(YtmLibraryPages.ALBUMS).map(Ytm::item).map(::opens))
            Source.SPOTIFY -> spotifyPage(SavedLists.ALBUMS, ::opens).let { Shelf(title, it.rows, next = it.next) }
        }
    }

    /** Every source's playlists or albums as the unified library puts them together; one source that fails holds up none of the others. */
    private fun merged(kind: Kind): Shelf {
        val order = UnifiedLibrary.order(m)
        val on = UnifiedLibrary.sources(m, kind, order).filter { shut(it) == null }
        if (Source.LOCAL in on) readLocal()
        val got = runBlocking { on.map { s -> async(Dispatchers.IO) { runCatching { UnifiedLibrary.load(m, s, kind, now = true) } } }.awaitAll() }
        val lists = got.mapNotNull { it.getOrNull() }
        val rows = if (kind == Kind.PLAYLISTS) UnifiedLibrary.playlists(m.playlists?.list().orEmpty(), lists) { m.sync?.appPlaylistOf(it) } else UnifiedLibrary.together(lists, kind, order)
        if (rows.isEmpty()) got.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
        return Shelf(ctx.getString(if (kind == Kind.PLAYLISTS) R.string.lib_playlists else R.string.lib_albums), rows.map { r -> r.shared?.let { m.playlists?.get(it) }?.let(::sharedRow) ?: opens(r.item) })
    }

    /** A page of one of my Spotify lists, and the way to the one after it. */
    private fun spotifyPage(path: String, row: (BrowseItem) -> Row): Shelf {
        val o: JSONObject = m.spotify.get(path)
        val next = o.optString("next").takeIf { it.isNotEmpty() && it != "null" }?.removePrefix(SpotifyApi.API)
        return Shelf(rows = Items.of(o.optJSONArray("items")).map(row), next = next?.let { n -> { spotifyPage(n, row) } })
    }

    // ---- songs

    private fun spotifyLiked(path: String): Shelf {
        val p = spotifyPage(path, ::song)
        m.liked.learn(p.rows.map { it.item.id })
        return Shelf(ctx.getString(R.string.lib_liked), p.rows, next = p.next, playable = true) { l, i, sh ->
            if (sh) a.playUris(l.map { it.uri }.shuffled(), 0) else m.playList(a, "liked", l, i)
        }
    }

    private fun ytmLiked() = Shelf(ctx.getString(R.string.lib_liked), YtmLibraryPages.load(YtmLibraryPages.LIKED).map(Ytm::item).map(::song), playable = true) { l, i, sh ->
        val songs = l.map(Ytm::ytmItem)
        if (sh) a.playYtm(songs.shuffled(), 0) else a.playYtm(songs, i)
    }

    /** The app's likes, which hold every source's; [of]: only the songs [of] has. */
    private fun mergedLiked(of: Source?): Shelf {
        val title = ctx.getString(R.string.lib_liked)
        val all = m.playlists?.let { pls -> pls.get(UnifiedPlaylists.LIKED_ID)?.let { UnifiedLibrary.songs(it, pls.together(it.id, m.links), UnifiedLibrary.order(m)) } }.orEmpty()
        val rows = UnifiedPages.chosen(all, of?.prefix.orEmpty())
        return Shelf(title, rows.map { song(it.item) }, note = if (rows.isEmpty()) ctx.getString(R.string.empty) else "", playable = rows.isNotEmpty()) { _, i, sh ->
            UnifiedPages.play(a, rows, if (sh) rows.indices.random() else i, sh, title)
        }
    }

    /** The songs of a playlist, album or artist of any source. */
    private fun songsOf(it: BrowseItem): Shelf = when {
        it.type == "liked" -> spotifyLiked(Listings.path("liked"))
        LocalLibrary.isLocal(it) -> localSongs(it)
        BrowseModel.isSharedPlace(it.uri) -> m.playlists?.get(it.uri.removePrefix(UnifiedPlaylists.URI_PREFIX)).let { p ->
            if (p == null) Shelf(it.title, note = ctx.getString(R.string.empty))
            else Shelf(p.name, p.tracks.map { e -> song(e.toItem()) }, playable = true) { _, i, sh -> a.playShared(p.id, i, sh) }
        }
        Ytm.isYtm(it) -> YtmPages.load(it).let { p ->
            Shelf(p.head.title, p.songs.map(::song), playable = true) { l, i, sh ->
                val songs = l.map(Ytm::ytmItem)
                if (sh) a.playYtm(songs.shuffled(), 0, p.head.uri, p.head.title) else a.playYtm(songs, i, p.head.uri, p.head.title)
            }
        }
        else -> spotifySongs(it, if (it.isArtist) SongPart(ArtistLoad.top(m.spotify, it)) else DetailLoad.first(m.spotify, it), 0)
    }

    /** The songs of [of] after its first [had], and the way to the page after them. */
    private fun spotifySongs(of: BrowseItem, part: SongPart, had: Int): Shelf =
        Shelf(of.title, part.songs.drop(had).map(::song), next = if (part.whole) null else ({ spotifySongs(of, part.more(), part.songs.size) }), playable = true) { l, i, sh ->
            val uris = l.map { x -> x.uri }
            if (!sh) a.playContext(of.uri, uris.getOrNull(i), uris, i)
            else if (part.whole) a.playUris(SongPart.shuffled(l), 0)
            // (a shuffle is of all the songs; of those that are here when the rest can't be read: there is nobody to tell it to)
            else m.ui.launch { a.playUris(SongPart.shuffled(withContext(Dispatchers.IO) { runCatching { part.all().songs } }.getOrDefault(l)), 0) }
        }

    /** One source's songs that a search for [q] found, as a tap on one of the search page's rows plays them. */
    fun found(q: String, s: Source, songs: List<BrowseItem>) = Shelf(q, songs.map(::song), playable = true) { l, i, sh ->
        val from = if (sh) l.shuffled() else l
        val at = if (sh) 0 else i
        when (s) {
            Source.LOCAL -> a.playLocal(from.map { it.id }, at)
            Source.SPOTIFY -> a.playUris(from.map { it.uri }, at)
            Source.YTM -> a.playYtm(from.map(Ytm::ytmItem), at)
        }
    }

    /** The phone's music is read (once). */
    fun readLocal() {
        val lib = m.local ?: return
        if (!lib.state.value.loaded) CountDownLatch(1).let { read -> lib.load { read.countDown() }; read.await(LOCAL_WAIT_S, TimeUnit.SECONDS) }
    }

    /** The phone's music with [f], or why there is none of it. */
    fun local(f: (LocalLibrary.State) -> Shelf): Shelf {
        val lib = m.local ?: return Shelf(note = ctx.getString(R.string.local_empty))
        readLocal()
        val st = lib.state.value
        return if (st.songs.isNotEmpty()) f(st) else Shelf(note = ctx.getString(if (st.permitted) R.string.local_empty else R.string.local_permission))
    }

    /** In the order the phone's own list has them (its sort choice). */
    private fun localSongs(of: BrowseItem?): Shelf = local { st ->
        val album = of != null && LocalLibrary.isAlbumKey(of.uri)
        val sort = m.prefs.getString(if (album) "lsort_album" else "lsort_list", null) ?: if (album) "track" else "added"
        val songs = LocalLibrary.sorted(if (of == null) LocalLibrary.shown(st.songs) else st.songs.filter { it.albumKey == of.uri || it.artistKey == of.uri && !it.twin }, sort)
        Shelf(of?.title ?: ctx.getString(R.string.all_songs), songs.map { song(LocalLibrary.item(it)) }, playable = true) { l, i, sh -> a.playLocal(l.map { it.id }, i, of?.uri, of?.title, sh) }
    }

    private fun song(it: BrowseItem) = Row(it, it.title, it.artistName.ifEmpty { it.subtitle })

    fun opens(it: BrowseItem) = Row(it, it.title, it.subtitle.ifEmpty { if (it.count >= 0) ctx.getString(R.string.n_tracks, it.count) else "" }, key(ITEM, it.type, it.id, it.uri, it.title))

    companion object {
        const val LIKED = "liked"
        const val LISTS = "lists"
        const val SONGS = "songs"
        const val ALBUMS = "albums"
        const val ITEM = "item"
        /** In a source's place: every source's as one ([BrowseMode.UNIFIED]). */
        const val ALL = "all"
        /** What was played lately, at most. */
        const val RECENT = 12
        private const val LOCAL_WAIT_S = 20L

        fun key(vararg s: String) = JSONArray(s.toList()).toString()

        fun under(head: String, l: List<Row>) = l.mapIndexed { i, r -> if (i > 0) r else r.under(head) }

        fun nameOf(s: Source): Int = when (s) { Source.LOCAL -> R.string.nav_source_local; Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm }
    }
}
