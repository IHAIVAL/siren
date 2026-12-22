package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmSearch
import org.json.JSONObject

/*
 * What the search page shows, worked out from what is typed and what each source has answered (search redesign S2,
 * docs/SEARCH_REDESIGN_PLAN.md). No drawing and nothing of Android here: the page draws a [SearchUi], [SearchLoads]
 * fills the [Answer]s, and the Rust core's search can take both places later (RC5).
 */

/** The kinds the page's chips filter by. */
enum class SearchKind {
    SONGS, ALBUMS, ARTISTS, PLAYLISTS, VIDEOS;

    companion object {
        /** The chips where [scope] is searched; while songs are picked for a shared playlist only what can be checked. */
        fun of(scope: SearchScope, picking: Boolean): List<SearchKind> = when {
            scope == SearchScope.LOCAL -> emptyList()
            picking -> listOfNotNull(SONGS, VIDEOS.takeIf { scope == SearchScope.YTM })
            else -> listOfNotNull(SONGS, ALBUMS, ARTISTS, PLAYLISTS, VIDEOS.takeIf { scope == SearchScope.YTM })
        }
    }
}

/** One source's songs in its order: a tapped one plays on in these. [ytm]: the same songs as YouTube Music's player takes them. */
class SearchQueue(val items: List<BrowseItem>, val ytm: List<YtmItem> = emptyList())

/** One result: whose it is, its row, and its place in the songs it plays among ([queue]; null: a tap opens it). */
class Hit(val src: Source, val item: BrowseItem, val kind: SearchKind?, val queue: SearchQueue? = null, val at: Int = -1) {
    /** A row's key in the page's list. */
    val key: String get() = src.prefix + ":" + item.uri
    /** A YouTube Music song or video as its own catalogue has it. */
    val ytm: YtmItem? get() = queue?.ytm?.getOrNull(at)
}

/** One source's answer for [q]. [top]: the uri of what the source itself puts first; [whole]: false while more of it is on its way. */
class Found(
    val q: String, val songs: List<Hit> = emptyList(), val videos: List<Hit> = emptyList(), val albums: List<Hit> = emptyList(),
    val artists: List<Hit> = emptyList(), val playlists: List<Hit> = emptyList(), val shows: List<Hit> = emptyList(),
    val episodes: List<Hit> = emptyList(), val books: List<Hit> = emptyList(), val top: String? = null, val whole: Boolean = true,
) {
    val empty: Boolean get() = listOf(songs, videos, albums, artists, playlists, shows, episodes, books).all { it.isEmpty() }
    /** Rows for the letters typed over it ([SearchPeek.ENOUGH]). */
    val size: Int get() = songs.size + albums.size + artists.size

    fun of(kind: SearchKind): List<Hit> = when (kind) {
        SearchKind.SONGS -> songs
        SearchKind.ALBUMS -> albums
        SearchKind.ARTISTS -> artists
        SearchKind.PLAYLISTS -> playlists
        SearchKind.VIDEOS -> videos
    }

    /** The top result for the term [q] typed: the source's own, else an artist or album named just so, else the first song. */
    fun best(q: String): Hit? =
        top?.let { u -> (artists + songs + albums + playlists + videos + shows + books).firstOrNull { it.item.uri == u } }
            ?: SearchPeek.order(q, songs, albums, artists, SearchPeek.Shape(1, 1, 1)) { it.item.title }.firstOrNull()
            ?: videos.firstOrNull() ?: playlists.firstOrNull() ?: shows.firstOrNull() ?: books.firstOrNull()

    /** The rows [q] is in, by title or artist (its songs a queue of their own). */
    fun fitting(q: String): Found {
        fun List<Hit>.fit(name: (Hit) -> Array<String>) = filter { SearchPeek.fits(q, *name(it)) }
        val both = { h: Hit -> arrayOf(h.item.title, h.item.artistName.ifEmpty { h.item.subtitle }) }
        val one = { h: Hit -> arrayOf(h.item.title) }
        return Found(q, queued(songs.fit(both)), queued(videos.fit(both)), albums.fit(both), artists.fit(one), playlists.fit(one), shows.fit(one), queued(episodes.fit(one)), books.fit(one),
            top)
    }

    companion object {
        val KINDS = listOf("tracks", "artists", "albums", "playlists", "shows", "episodes", "audiobooks")

        /** [items] as rows that play among each other. */
        fun songs(src: Source, items: List<BrowseItem>, kind: SearchKind? = SearchKind.SONGS): List<Hit> {
            val one = items.distinctBy { it.uri }
            val queue = SearchQueue(one)
            return one.mapIndexed { i, it -> Hit(src, it, kind, queue, i) }
        }

        fun ytm(items: List<YtmItem>, kind: SearchKind): List<Hit> {
            val one = items.distinctBy { it.id }
            val queue = SearchQueue(one.map(::ytmRow), one)
            return one.indices.map { i -> Hit(Source.YTM, queue.items[i], kind, queue, i) }
        }

        private fun queued(l: List<Hit>): List<Hit> {
            if (l.isEmpty() || l[0].queue == null) return l
            val q = SearchQueue(l.map { it.item }, l.mapNotNull { it.ytm })
            return l.mapIndexed { i, h -> Hit(h.src, h.item, h.kind, q, i) }
        }

        private fun cards(src: Source, items: List<BrowseItem>, kind: SearchKind?) = items.distinctBy { it.uri }.map { Hit(src, it, kind) }

        /** This device's songs. */
        fun ofLocal(q: String, rows: List<BrowseItem>): Found = Found(q, songs = songs(Source.LOCAL, rows))

        /** Spotify's answer to [SearchState.PATH]; its top result from the web player ([com.oneuibook.siren.next.spotify.SpotifyOpenMap.search]). */
        fun ofSpotify(q: String, o: JSONObject): Found {
            val (tracks, artists, albums, playlists, shows, episodes, books) = Sub(KINDS.map { k -> Items.of(o.optJSONObject(k)?.optJSONArray("items")) })
            val src = Source.SPOTIFY
            return Found(q, songs = songs(src, tracks), albums = cards(src, albums, SearchKind.ALBUMS), artists = cards(src, artists, SearchKind.ARTISTS),
                playlists = cards(src, playlists, SearchKind.PLAYLISTS), shows = cards(src, shows, null), episodes = cards(src, episodes, null),
                books = cards(src, books, null), top = o.optString(com.oneuibook.siren.next.spotify.SpotifyOpenMap.TOP).ifEmpty { null })
        }

        private class Sub(val l: List<List<BrowseItem>>) {
            operator fun component1() = l[0]
            operator fun component2() = l[1]
            operator fun component3() = l[2]
            operator fun component4() = l[3]
            operator fun component5() = l[4]
            operator fun component6() = l[5]
            operator fun component7() = l[6]
        }

        /** YouTube Music's answer: [rows] its songs and videos in one list, told apart here ([ytmSongs], [ytmVideos]). */
        fun ofYtm(q: String, r: YtmSearch, rows: List<YtmItem> = ytmRows(r), whole: Boolean = true): Found = Found(q,
            songs = ytm(ytmSongs(rows), SearchKind.SONGS), videos = ytm(ytmVideos(rows), SearchKind.VIDEOS),
            albums = cards(Source.YTM, r.albums.map { YtmPages.release(it, false).copy(subtitle = it.subtitle) }, SearchKind.ALBUMS),
            artists = cards(Source.YTM, r.artists.map { YtmPages.related(it) }, SearchKind.ARTISTS),
            playlists = cards(Source.YTM, r.playlists.map { Ytm.item(it) }, SearchKind.PLAYLISTS),
            top = r.top?.let { "ytm:" + it.id }, whole = whole)

        /** One kind's own list from YouTube Music's filter, after the rows of [kind] the whole answer had ([known]). */
        fun ofYtmKind(q: String, kind: SearchKind, known: List<Hit>, l: List<YtmItem>): Found = when (kind) {
            SearchKind.SONGS -> Found(q, songs = ytm(known.mapNotNull { it.ytm } + l.filter { it.playable }, kind))
            // (the Videos filter's rows are videos whatever their type says; the artist's own first)
            SearchKind.VIDEOS -> Found(q, videos = ytm(known.mapNotNull { it.ytm } + l.filter { it.playable }.let { v -> v.filter { it.official } + v.filterNot { it.official } }, kind))
            SearchKind.ALBUMS -> Found(q, albums = cards(Source.YTM, known.map { it.item } +
                l.filter { it.kind == com.oneuibook.siren.next.ytm.YtmKind.ALBUM }.map { YtmPages.release(it, false).copy(subtitle = it.subtitle) }, kind))
            SearchKind.ARTISTS -> Found(q, artists = cards(Source.YTM, known.map { it.item } + l.filter { it.kind == com.oneuibook.siren.next.ytm.YtmKind.ARTIST }.map { YtmPages.related(it) }, kind))
            SearchKind.PLAYLISTS -> Found(q, playlists = known)
        }
    }
}

/** Why a source gave nothing for a search sent, and how long it asked to wait. */
class SearchFailure(val why: SearchProblem, val code: Int = 0, val waitMs: Long = 0)

/**
 * What a source has for the page now. [asking]: its answer for the term on the page is on its way; [sent]: [found] came
 * for a search sent, not for letters typed; [old]: [found] is an earlier term's, kept until the new one's comes and
 * drawn faint (search speed plan R1).
 */
data class Answer(val found: Found?, val asking: Boolean = false, val sent: Boolean = false, val old: Boolean = false, val failed: SearchFailure? = null) {
    /** This answer while the source is asked for [q]: its rows stay, faint once a search sent stands between them and [q]. */
    fun waiting(q: String, asking: Boolean, forSent: Boolean): Answer =
        Answer(found, asking = asking, sent = sent, old = found != null && found.q != q && (old || sent || forSent))
}

/** What was typed and where it is looked for. [sent]: Enter (or a picked term) sent it. [cols]: how many columns the page is wide. */
data class SearchAsk(val q: String, val sent: Boolean, val scope: SearchScope, val from: List<Source>, val kind: SearchKind? = null,
                     val picking: Boolean = false, val cols: Int = 1)

/** A shelf of cards under the songs; [kind] null: podcasts and audiobooks ([shows]). */
class SearchShelf(val kind: SearchKind?, val shows: Boolean, val hits: List<Hit>)

/** The search page as it is drawn. */
class SearchUi(
    val ask: SearchAsk, val view: View,
    /** The kinds' chips, and the one picked. */
    val kinds: List<SearchKind>, val kind: SearchKind?,
    val terms: List<String> = emptyList(),
    /** The top result; [topBone]: its place is kept, the source that names it hasn't answered. */
    val top: Hit? = null, val topBone: Boolean = false,
    val songs: List<Hit> = emptyList(), val songBones: Int = 0, val allSongs: Boolean = false,
    val videos: List<Hit> = emptyList(),
    /** While typing: the album and artist after the songs; with a kind picked: that kind's rows. */
    val rows: List<Hit> = emptyList(),
    val shelves: List<SearchShelf> = emptyList(), val shelfBone: Boolean = false, val episodes: List<Hit> = emptyList(),
    /** The sources whose rows are an earlier term's. */
    val faint: Set<Source> = emptySet(),
    val failed: List<Pair<Source, SearchFailure>> = emptyList(),
    /** Every source has answered and none has anything. */
    val nothing: Boolean = false,
    /** YouTube Music, signed out, gave no song: where to sign in. */
    val signIn: Boolean = false,
) {
    /** [LIST]: while typing, and until a search sent has something new to show; [RESULTS]: the card, the songs and the shelves. */
    enum class View { EMPTY, LIST, RESULTS, NO_SOURCE }

    companion object {
        /** Song rows while typing, and beside or under the top result's card. */
        const val TYPED_SONGS = 3
        const val PICK_SONGS = 4
        const val CARD_SONGS = 4
        /** Videos under YouTube Music's songs. */
        const val VIDEOS = 3
        const val EPISODES = 5
        /** This device's rows at most (an old bound of its list). */
        const val LOCAL_ROWS = 100

        /**
         * [n] rows of the sources' songs: this device's first, at most half beside another source's, unless that one has
         * too few; while it is still asked ([waiting]) its half stays free, so no row changes place when it answers.
         */
        fun mix(n: Int, lists: List<List<Hit>>, waiting: Boolean): List<Hit> {
            if (lists.size < 2) return lists.firstOrNull().orEmpty().take(n)
            val first = lists[0]
            val share = n / 2
            val rest = lists.drop(1).flatten().take(n - minOf(share, first.size))
            return first.take(if (waiting && rest.isEmpty()) share else maxOf(share, n - rest.size)) + rest
        }

        /** [signedIn]: to YouTube Music. [kindList]: the picked kind's own list from YouTube Music, when it has come. */
        fun of(ask: SearchAsk, terms: List<String>, signedIn: Boolean = true, kindList: Found? = null, answer: (Source) -> Answer?): SearchUi {
            val kinds = SearchKind.of(ask.scope, ask.picking)
            val kind = ask.kind?.takeIf { it in kinds }
            val got = ask.from.associateWith { answer(it) ?: Answer(null, asking = ask.sent) }
            val faint = ask.from.filterTo(HashSet()) { got.getValue(it).let { a -> a.old && a.found != null } }
            val view = when {
                ask.q.isEmpty() -> View.EMPTY
                ask.from.isEmpty() -> View.NO_SOURCE
                !ask.sent -> View.LIST
                // (a search sent over rows still waits: they stay as they were, faint, and the card comes in one step)
                got.values.any { it.asking && it.old && it.found != null } -> View.LIST
                else -> View.RESULTS
            }
            if (view == View.EMPTY || view == View.NO_SOURCE) return SearchUi(ask, view, kinds, kind)
            val found = ask.from.mapNotNull { got.getValue(it).found }
            // whose top result leads: the last source's (Spotify before this device), once it can say
            val lead = got.getValue(ask.from.last())
            val unnamed = lead.asking && (lead.found == null || (!lead.found.whole && lead.found.top == null))
            val listed = if (view == View.LIST) SearchPeek.suggestions(ask.q, terms) else emptyList()
            if (kind != null) {
                val rows = ask.from.flatMap { s ->
                    val a = got.getValue(s)
                    (kindList?.takeIf { s == Source.YTM && it.q == ask.q } ?: a.found)?.of(kind).orEmpty().let { if (s == Source.LOCAL) it.take(LOCAL_ROWS) else it }
                }
                val asking = got.values.any { it.asking && it.found == null } || (view == View.RESULTS && ask.scope == SearchScope.YTM && kindList == null && kind != SearchKind.PLAYLISTS && lead.asking)
                return SearchUi(ask, view, kinds, kind, listed, rows = rows, songBones = if (asking) 6 else 0, faint = faint, failed = failures(ask, got),
                    nothing = ask.sent && rows.isEmpty() && got.values.none { it.asking || it.failed != null })
            }
            val top = if (ask.picking || unnamed) null else found.reversed().firstNotNullOfOrNull { it.best(ask.q) }
            val songs = ask.from.map { s -> got.getValue(s).found?.songs.orEmpty().filter { it !== top } }
            val waiting = got.values.any { it.asking && it.found == null }
            if (view == View.LIST) {
                val shape = SearchPeek.shape(ask.scope)
                fun next(l: (Found) -> List<Hit>, n: Int) = found.flatMap { f -> l(f).filter { it !== top }.take(n) }
                return SearchUi(ask, view, kinds, null, listed, top, topBone = unnamed && !ask.picking && SearchPeek.asks(ask.q),
                    songs = mix(if (ask.picking) PICK_SONGS else TYPED_SONGS, songs, waiting),
                    rows = next({ it.albums }, shape.albums) + next({ it.artists }, shape.artists), faint = faint)
            }
            val whole = ask.scope == SearchScope.LOCAL || ask.picking
            val n = if (ask.cols >= 3) CARD_SONGS * 2 else CARD_SONGS
            val shown = when {
                ask.picking && found.size > 1 -> found.flatMap { f -> f.songs.let { l -> if (l.firstOrNull()?.src == Source.LOCAL) l.take(SearchPlan.ALL_ROWS) else l } }
                whole -> songs.flatten().take(LOCAL_ROWS)
                else -> mix(n, songs, waiting)
            }
            val youtube = ask.scope == SearchScope.YTM
            fun shelf(k: SearchKind?, shows: Boolean, l: (Found) -> List<Hit>) = found.flatMap(l).takeIf { it.isNotEmpty() }?.let { SearchShelf(k, shows, it) }
            return SearchUi(ask, view, kinds, null, emptyList(), top, topBone = unnamed && !ask.picking,
                songs = shown, songBones = if (waiting) maxOf(0, n - shown.size) else 0,
                allSongs = !whole && !waiting && shown.isNotEmpty() && (youtube || songs.sumOf { it.size } > shown.size),
                // (songs picked for a shared playlist: the term's videos are listed whole under the results, [PickVideos])
                videos = if (ask.picking) emptyList() else found.flatMap { it.videos }.filter { it !== top }.take(VIDEOS),
                shelves = listOfNotNull(shelf(SearchKind.ALBUMS, false) { it.albums }, shelf(SearchKind.ARTISTS, false) { it.artists }, shelf(SearchKind.PLAYLISTS, false) { it.playlists },
                    shelf(null, true) { it.shows }, shelf(null, false) { it.books }),
                shelfBone = waiting, episodes = found.flatMap { it.episodes }.take(EPISODES), faint = faint, failed = failures(ask, got),
                nothing = found.all { it.empty } && got.values.none { it.asking || it.failed != null },
                signIn = youtube && !signedIn && lead.found?.let { it.whole && it.songs.isEmpty() && it.videos.isEmpty() } == true)
        }

        private fun failures(ask: SearchAsk, got: Map<Source, Answer>) = if (!ask.sent) emptyList() else ask.from.mapNotNull { s -> got.getValue(s).failed?.let { s to it } }
    }
}
