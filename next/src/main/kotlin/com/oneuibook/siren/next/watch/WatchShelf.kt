package com.oneuibook.siren.next.watch

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.ArtistLoad
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.DetailLoad
import com.oneuibook.siren.next.browse.HomeRows
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.Listings
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.SourceMark
import com.oneuibook.siren.next.browse.YtmLibraryPages
import com.oneuibook.siren.next.browse.YtmPages
import com.oneuibook.siren.next.browse.failedOf
import com.oneuibook.siren.next.browse.failedText
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFeeds
import org.json.JSONArray
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The lists the watch looks through (docs/WATCH_PLAN.md 7), read as the phone's own pages read them (the same requests,
 * kept answers and rules) and played as a tap on those pages plays. A list's key says all it takes to read it again, so
 * one the phone has forgotten since (its process ended) still opens and plays. [load] blocks: off the main thread.
 */
class WatchShelf(private val ctx: Context, private val m: BrowseModel, private val a: BrowseActions, private val ytmIn: () -> Boolean = { YtmAuth.signedIn }) {
    /** A row and what it stands for; [image]: its picture's address. */
    class Row(val item: BrowseItem, val shown: WatchList.Row, val image: String? = item.image)
    /** A list; [next]: its following rows, with what comes after them. [play] ([i], shuffled) runs on the main thread. */
    class Shelf(
        val title: String = "", val rows: List<Row> = emptyList(), val sources: List<WatchList.Source> = emptyList(), val note: String = "",
        val next: (() -> Shelf)? = null, val playable: Boolean = false, val play: (List<BrowseItem>, Int, Boolean) -> Unit = { _, _, _ -> },
    )

    /** The key of the list a watch opens first: the source the phone's own pages show. */
    fun first(): String = key(ROOT, m.source.prefix)

    fun load(key: String): Shelf {
        val k = runCatching { JSONArray(key) }.getOrNull() ?: return Shelf(note = ctx.getString(R.string.load_failed))
        return try {
            when (k.optString(0)) {
                ROOT -> root(Source.ofPrefix(k.optString(1)) ?: m.source)
                LIKED -> if (k.optString(1) == Source.YTM.prefix) ytmLiked() else spotifyLiked(Listings.path("liked"))
                LISTS -> lists(Source.ofPrefix(k.optString(1)) ?: m.source)
                SONGS -> localSongs(null)
                ALBUMS -> local { Shelf(ctx.getString(R.string.lib_albums), LocalPages.groups(it.songs, true, LocalLibrary.SHOW_ALL).map(::opens)) }
                ITEM -> songsOf(BrowseItem(k.optString(1), k.optString(2), k.optString(3), k.optString(4)))
                else -> Shelf(note = ctx.getString(R.string.load_failed))
            }
        } catch (e: Exception) { Shelf(note = failedText(ctx, failedOf(e, m.spotify))) }
    }

    // ---- the first list

    private fun root(s: Source): Shelf {
        val shared = shared()
        val rows = when (s) {
            Source.LOCAL -> local { st ->
                val seen = m.seen().mapNotNull(m::localPlace).take(RECENT)
                val head = if (seen.isEmpty()) R.string.recently_added else R.string.home_recent
                Shelf(rows = listOfNotNull(place(SONGS, s, R.string.all_songs, BIcon.NOTE), place(ALBUMS, s, R.string.lib_albums, BIcon.ALBUM), if (shared.isEmpty()) null else place(LISTS, s, R.string.lib_playlists, BIcon.LIST)) +
                    under(ctx.getString(head), seen.ifEmpty { LocalPages.groups(st.songs, true, LocalLibrary.SHOW_ALL).take(RECENT) }.map(::opens)))
            }
            Source.SPOTIFY -> if (!m.loggedIn()) Shelf(note = ctx.getString(R.string.login_needed)) else {
                // (what was played lately is an extra: the rest is there without it)
                val seen = runCatching { HomeRows.recentPlaces(m.spotify, m.spotify.page(HomeRows.RECENT), m.seen(), RECENT, ctx.getString(R.string.lib_liked), m::localPlace, m::sharedPlace) }.getOrDefault(emptyList())
                Shelf(rows = own(s) + under(ctx.getString(R.string.home_recent), seen.map(::opens)))
            }
            Source.YTM -> if (!ytmIn()) Shelf(note = ctx.getString(R.string.ytm_library_signin)) else {
                // (YouTube Music's own first row, "listen again" for most: Siren keeps no places of it)
                val shelf = runCatching { YtmFeeds.home(YtmPages.catalog()).shelves.firstOrNull { it.items.isNotEmpty() } }.getOrNull()
                Shelf(rows = own(s) + under(shelf?.title.orEmpty(), shelf?.items.orEmpty().take(RECENT).map(Ytm::item).map { if (Ytm.isYtmSong(it)) song(it) else opens(it) }),
                    play = { l, i, _ -> l.getOrNull(i)?.let { tapped -> val songs = l.filter(Ytm::isYtmSong); a.playYtm(songs.map(Ytm::ytmItem), songs.indexOf(tapped)) } })
            }
        }
        // (nothing to show of this source but the shared playlists: those are the phone's own)
        val own = if (rows.note.isNotEmpty() && shared.isNotEmpty()) listOf(place(LISTS, Source.LOCAL, R.string.upl_title, BIcon.LIST)) else rows.rows
        return Shelf(rows = own, note = rows.note, play = rows.play, sources = m.sources.map { x ->
            val mark = SourceMark.of(x)
            WatchList.Source(ctx.getString(when (x) { Source.LOCAL -> R.string.nav_source_local; Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm }),
                key(ROOT, x.prefix), mark.icon.name, mark.bg.toArgb(), mark.ink.toArgb(), x == s)
        })
    }

    private fun own(s: Source) = listOf(place(LIKED, s, R.string.a11y_like, BIcon.HEART), place(LISTS, s, R.string.lib_playlists, BIcon.LIST))

    private fun place(what: String, s: Source, name: Int, icon: BIcon): Row {
        val t = ctx.getString(name)
        return Row(BrowseItem(what, "", "", t), WatchList.Row(t, open = key(what, s.prefix), icon = icon.name), null)
    }

    private fun under(head: String, l: List<Row>) = l.mapIndexed { i, r -> if (i > 0) r else Row(r.item, r.shown.copy(head = head), r.image) }

    // ---- playlists

    private fun shared(): List<Row> = m.playlists?.list().orEmpty().filter { it.tracks.isNotEmpty() }.map { p ->
        opens(BrowseItem("playlist", p.id, UnifiedPlaylists.URI_PREFIX + p.id, p.name, image = p.coverArt().ifEmpty { null }, count = p.tracks.size))
    }

    /** The shared playlists, then the service's own. */
    private fun lists(s: Source): Shelf {
        val title = ctx.getString(R.string.lib_playlists)
        val shared = shared()
        if (s == Source.LOCAL) return Shelf(title, shared)
        val name = ctx.getString(if (s == Source.YTM) R.string.nav_source_ytm else R.string.nav_source_spotify)
        val first = if (s == Source.YTM) Shelf(rows = YtmLibraryPages.load(YtmLibraryPages.PLAYLISTS).map(Ytm::item).map(::opens)) else spotifyPage(Listings.path("playlists"), ::opens)
        if (shared.isEmpty()) return Shelf(title, first.rows, next = first.next)
        return Shelf(title, under(ctx.getString(R.string.upl_title), shared) + under(name, first.rows), next = first.next)
    }

    /** A page of one of my Spotify lists, and the way to the one after it. */
    private fun spotifyPage(path: String, row: (BrowseItem) -> Row): Shelf {
        val o = m.spotify.get(path)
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
        else -> Shelf(it.title, (if (it.isArtist) ArtistLoad.top(m.spotify, it) else DetailLoad.tracks(m.spotify, it)).map(::song), playable = true) { l, i, sh ->
            val uris = l.map { x -> x.uri }
            if (sh) a.playUris(uris.shuffled(), 0) else a.playContext(it.uri, uris.getOrNull(i), uris, i)
        }
    }

    /** The phone's music with [f], or why there is none of it. */
    private fun local(f: (LocalLibrary.State) -> Shelf): Shelf {
        val lib = m.local ?: return Shelf(note = ctx.getString(R.string.local_empty))
        if (!lib.state.value.loaded) CountDownLatch(1).let { read -> lib.load { read.countDown() }; read.await(LOCAL_WAIT_S, TimeUnit.SECONDS) }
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

    private fun song(it: BrowseItem) = Row(it, WatchList.Row(it.title, it.artistName.ifEmpty { it.subtitle }))

    private fun opens(it: BrowseItem) = Row(it, WatchList.Row(it.title, it.subtitle.ifEmpty { if (it.count >= 0) ctx.getString(R.string.n_tracks, it.count) else "" }, open = key(ITEM, it.type, it.id, it.uri, it.title)))

    companion object {
        private const val ROOT = "root"
        private const val LIKED = "liked"
        private const val LISTS = "lists"
        private const val SONGS = "songs"
        private const val ALBUMS = "albums"
        private const val ITEM = "item"
        /** What was played lately, at most. */
        private const val RECENT = 12
        private const val LOCAL_WAIT_S = 20L

        internal fun key(vararg s: String) = JSONArray(s.toList()).toString()
    }
}
