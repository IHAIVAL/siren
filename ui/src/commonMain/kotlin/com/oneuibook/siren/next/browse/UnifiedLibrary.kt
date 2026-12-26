package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.core.ffi.Item
import com.oneuibook.siren.next.core.ffi.SongLinkFile
import com.oneuibook.siren.next.core.ffi.libraryAlbums
import com.oneuibook.siren.next.core.ffi.libraryArtists
import com.oneuibook.siren.next.core.ffi.librarySongs
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmError

/**
 * A row of the unified library: one song, album, artist or playlist, as each source that has it lists it, in the user's
 * play order. [item] is what the row shows and opens.
 */
data class LibraryRow(val all: List<BrowseItem>, /** The app's own playlist. */ val shared: String? = null) {
    val item: BrowseItem get() = all[0]
    val sources: List<Source> = if (shared != null) emptyList() else all.map(UnifiedLibrary::sourceOf).distinct()

    /** The row as [source]'s list has it: that one shown and opened, the others after it. */
    fun from(source: Source): LibraryRow = if (sources.firstOrNull() == source) this else copy(all = all.sortedBy { UnifiedLibrary.sourceOf(it) != source })
}

/**
 * The sources' libraries put together (docs/UNIFIED_MODE_PLAN.md §4.4). Which rows are the same is the core's to say
 * (siren-match, library.rs); here each source's list is read and turned into what it asks for. No drawing.
 */
object UnifiedLibrary {
    enum class Kind { PLAYLISTS, ALBUMS, ARTISTS }

    fun sourceOf(it: BrowseItem): Source = when {
        Ytm.isYtm(it) || it.uri.startsWith(UnifiedPlaylists.YTM_URI) -> Source.YTM
        LocalLibrary.isLocal(it) || it.type == LocalLibrary.TYPE_TRACK -> Source.LOCAL
        else -> Source.SPOTIFY
    }

    /** The mark of [it] in a row of several sources; the app's own playlists wear none. */
    fun markOf(it: BrowseItem): Source? = if (BrowseModel.isSharedPlace(it.uri)) null else sourceOf(it)

    /** The user's play order; Spotify, which plays only signed in, last while it is not. */
    fun order(m: BrowseModel): List<Source> = PlayOrder.of(m.prefs).sortedBy { it == Source.SPOTIFY && !m.loggedIn() }

    /** The sources whose lists of [kind] can be read now, in [order]. */
    fun sources(m: BrowseModel, kind: Kind, order: List<Source>): List<Source> = order.filter {
        when (it) {
            Source.SPOTIFY -> m.loggedIn()
            Source.YTM -> YtmAuth.signedIn
            Source.LOCAL -> kind != Kind.PLAYLISTS && m.local != null
        }
    }

    /** [source]'s list of [kind], whole; off the main thread. [now]: YouTube Music's asked for, however new the one kept is. */
    fun load(m: BrowseModel, source: Source, kind: Kind, now: Boolean = false): List<BrowseItem> = when (source) {
        Source.SPOTIFY -> when (kind) {
            Kind.PLAYLISTS -> SavedLists.all(m.spotify, Listings.path("playlists"))
            Kind.ALBUMS -> SavedLists.all(m.spotify, SavedLists.ALBUMS)
            Kind.ARTISTS -> SavedLists.all(m.spotify, SavedLists.ARTISTS, "artists")
        }
        Source.YTM -> when (kind) {
            Kind.PLAYLISTS -> YtmLibraryPages.PLAYLISTS
            Kind.ALBUMS -> YtmLibraryPages.ALBUMS
            Kind.ARTISTS -> YtmLibraryPages.ARTISTS
        }.let { if (now) YtmLibraryPages.load(it) else YtmLibraryPages.current(it) }.map(Ytm::item)
        Source.LOCAL -> if (kind == Kind.PLAYLISTS) emptyList() else LocalPages.groups(m.local?.songs.orEmpty(), kind == Kind.ALBUMS)
    }

    /** The albums (or artists) of several sources, each once, by name. */
    fun together(lists: List<List<BrowseItem>>, kind: Kind, order: List<Source>): List<LibraryRow> {
        val all = lists.flatten()
        return byName(groups(all, kind).map { g -> row(g.map { all[it] }, order) })
    }

    /** The places in [all] of each album (or artist). */
    fun groups(all: List<BrowseItem>, kind: Kind): List<List<Int>> {
        val rows = all.map(::wire)
        return (if (kind == Kind.ALBUMS) libraryAlbums(rows) else libraryArtists(rows)).map { g -> g.map { it.toInt() } }
    }

    /**
     * The playlists: the app's own on top, then each service's, all in their own order. Spotify's copy of one of the app's
     * ([copyOf]: a Spotify playlist's id to that one's) is not listed, and nor are the app's likes: they are the songs' list.
     */
    fun playlists(shared: List<UnifiedPlaylists.Playlist>, lists: List<List<BrowseItem>>, copyOf: (String) -> String?): List<LibraryRow> {
        val own = shared.mapTo(HashSet()) { it.id }
        return shared.filter { !it.liked }.map { LibraryRow(listOf(shared(it)), it.id) } +
            lists.flatten().filter { sourceOf(it) != Source.SPOTIFY || copyOf(it.id) !in own }.map { LibraryRow(listOf(it)) }
    }

    /** "Spotify 3 · YouTube Music 1 · 내 기기 음악 4": how many songs of [p] each source plays; null when empty. */
    fun counts(p: UnifiedPlaylists.Playlist, localName: String): String? {
        val lo = p.tracks.count { it.local }
        val yt = p.tracks.count { it.ytm }
        val sp = p.tracks.size - lo - yt
        val l = buildList { if (sp > 0) add("Spotify $sp"); if (yt > 0) add("YouTube Music $yt"); if (lo > 0) add("$localName $lo") }
        return l.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /**
     * Every song of a service's playlist, for a shared copy of it; off the main thread. Throws when it can't be read to
     * its end: a copy with songs missing would pass for the whole one.
     */
    fun songsOf(m: BrowseModel, playlist: BrowseItem): List<UnifiedPlaylists.Entry> {
        val rows = if (sourceOf(playlist) == Source.YTM) {
            val r = Ytm.library.playlist(YtmPages.playlistId(playlist.id))
            if (!r.whole) throw YtmError(0, "not whole")
            r.rows.map { YtmPages.song(it) }
        } else SavedLists.all(m.spotify, "/playlists/${playlist.id}/items?limit=50", pages = WHOLE_PAGES)
        return rows.mapNotNull { UnifiedPlaylists.Entry.fromItem(it) }.ifEmpty { throw IllegalStateException("no songs") }
    }

    /** The most a Spotify playlist holds is 10,000 songs. */
    private const val WHOLE_PAGES = 200

    fun shared(p: UnifiedPlaylists.Playlist) =
        BrowseItem("playlist", p.id, UnifiedPlaylists.URI_PREFIX + p.id, p.name, p.desc, p.coverArt().ifEmpty { null }, count = p.tracks.size)

    /** The songs of [p] with each one's sources in one row; [groups] as [UnifiedPlaylists.together] gives them. */
    fun songs(p: UnifiedPlaylists.Playlist, groups: List<List<Int>>, order: List<Source>): List<LibraryRow> =
        groups.map { g -> row(g.mapNotNull { p.tracks.getOrNull(it)?.toItem() }, order) }

    /** [items], songs of any sources, each once, where its first one stands; [links]: the pairs already found. */
    fun songs(items: List<BrowseItem>, links: SongLinkFile?, order: List<Source>): List<LibraryRow> =
        librarySongs(items.map(::wire), links).map { g -> row(g.map { items[it.toInt()] }, order) }

    private fun row(of: List<BrowseItem>, order: List<Source>) = LibraryRow(of.sortedBy { order.indexOf(sourceOf(it)) })

    private fun byName(l: List<LibraryRow>): List<LibraryRow> {
        val col = java.text.Collator.getInstance()
        return l.map { col.getCollationKey(it.item.title) to it }.sortedBy { it.first }.map { it.second }
    }

    private val YEAR = Regex("\\d{4}")

    /** A song, an album or an artist as the core compares them. */
    internal fun wire(it: BrowseItem): Item {
        val s = sourceOf(it)
        // (YouTube Music's line of an album: "앨범 • 아이유 • 2021", the first word in the account's language)
        val artist = if (s == Source.YTM) it.artistName.ifEmpty { it.subtitle.split('•', '·').map { p -> p.trim() }
            .filter { p -> p.isNotEmpty() && !p.matches(YEAR) }.let { l -> if (l.size > 1) l.drop(1) else l }.joinToString(", ") } else it.subtitle.ifEmpty { it.artistName }
        // (a song on the phone has its source in its id already)
        val id = if (it.type == LocalLibrary.TYPE_TRACK) it.id else "${s.prefix}:${it.id}"
        return Item(id.wire(), it.title.wire(), artist.wire(), it.albumName.wire(), "", it.durationMs)
    }
}
