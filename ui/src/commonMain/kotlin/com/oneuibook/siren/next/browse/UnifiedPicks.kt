package com.oneuibook.siren.next.browse

import android.content.Context
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFactsKeep
import com.oneuibook.siren.next.ytm.YtmFeed
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKeep
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmShelf
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
import org.json.JSONObject

/** The app's own mixes, made of its play history; [id] is where one plays from ("siren:mix:often"). */
enum class MixKind(val id: String) { OFTEN("often"), ARTIST("artist"), MISSED("missed"), NIGHT("night") }

/** One of them today: its songs of every source, each from the one its row leads with. */
data class SirenMix(val kind: MixKind, /** Whose, for [MixKind.ARTIST]. */ val artist: String, val songs: List<LibraryRow>) {
    val uri: String get() = URI + kind.id
    val covers: List<String> get() = songs.mapNotNull { it.item.image }.distinct().take(3)

    companion object { const val URI = "siren:mix:" }
}

/**
 * YouTube Music's home by what its cards are, not by its shelves' names, which differ by account, country and language.
 * A shelf with songs in it is what was played ("다시 듣기"), nothing to recommend.
 */
class FeedPicks private constructor(val mixes: List<YtmItem>, val lists: List<YtmItem>, val artists: List<YtmItem>) {
    /** Each of the three has something: no further page of home is needed. */
    val full: Boolean get() = mixes.isNotEmpty() && lists.isNotEmpty() && artists.isNotEmpty()

    companion object {
        val NONE = FeedPicks(emptyList(), emptyList(), emptyList())

        fun of(feed: YtmFeed?): FeedPicks {
            val shelves = feed?.shelves.orEmpty()
            val cards = shelves.filter { it.playable.isEmpty() }.flatMap { it.items }.distinctBy { it.id }
            val lists = cards.filter { it.kind == YtmKind.PLAYLIST }
            return FeedPicks(shelves.flatMap { it.items }.filter(::isMix).distinctBy { it.id }, lists.filterNot(::isMix), cards.filter { it.kind == YtmKind.ARTIST })
        }

        /** A list made for the account ("나의 슈퍼믹스", "나의 믹스 1"): YouTube Music's radios but its editors' lists (RDCLAK). */
        fun isMix(it: YtmItem): Boolean = it.kind == YtmKind.PLAYLIST && it.id.removePrefix("VL").let { id -> id.startsWith("RD") && !id.startsWith("RDCLAK") }
    }
}

/**
 * What Spotify puts forward by itself: the lists it made for the user ([made]: Daily Mix, Discover Weekly …), those of them
 * that play again what was played ([again]: On Repeat …), and its editors' ([lists]). Only the web player has them, signed
 * in with the user's own account; without it, or when it answers otherwise, there is none.
 */
class SpotifyHome(val made: List<BrowseItem>, val again: List<BrowseItem>, val lists: List<BrowseItem>) {
    /** With [o]'s after these, each once; one made for the user is no list for anyone, whichever of the two tells it. */
    operator fun plus(o: SpotifyHome): SpotifyHome {
        fun once(a: List<BrowseItem>, b: List<BrowseItem>, but: List<BrowseItem> = emptyList()) = (a + b).distinctBy { it.uri }.filter { x -> but.none { it.uri == x.uri } }
        val again = once(again, o.again)
        val made = once(made, o.made, again)
        return SpotifyHome(made, again, once(lists, o.lists, made + again))
    }

    companion object {
        /** Siren's own paths for them, never the developer API's: its home, which has some of them, and its page of all it makes for the user. */
        const val PATH = "/me/home"
        const val MADE = "/me/made"
        val NONE = SpotifyHome(emptyList(), emptyList(), emptyList())
        fun of(o: JSONObject?): SpotifyHome = if (o == null) NONE else SpotifyHome(list(o, "made"), list(o, "again"), list(o, "lists"))
        private fun list(o: JSONObject, name: String) = Items.of(o.optJSONObject(name)?.optJSONArray("items"))
    }
}

/**
 * What the unified home's rows of recommendations hold (docs/UNIFIED_GAPS_PLAN.md §3.2): the play history, YouTube Music,
 * and what Spotify answered before; none of it is a request to Spotify's developer API. No drawing; off the main thread.
 */
class UnifiedPicks(private val m: BrowseModel) {
    companion object {
        private const val DAY_MS = 24L * 60 * 60_000
        private const val ALBUMS = "albums"
        private fun dailyKey(name: String) = "$name|" + YtmHome.account()

        /** The account saved an album, or let one go: today's list is asked for again. */
        fun albumsChanged() = YtmKeep.forget(dailyKey(ALBUMS))

        /** About two hours of songs. */
        const val MIX_SONGS = 30
        /** Fewer songs than this make no mix. */
        const val MIX_LEAST = 5
        /** What a day's [MIX_SONGS] are picked from; of one source alone, the first of so many of every source's. */
        private const val POOL = 60
        private const val POOL_OF_ALL = 600
        /** "오랜만에 듣는 곡": played this often once, and not for this long. */
        private const val MISSED_PLAYS = 5
        private const val MISSED_MS = 60L * DAY_MS
        private const val OFTEN_MONTHS = 3
        /** Whose mix it is changes by the day among the artists heard most. */
        private const val MIX_ARTISTS = 3
        /** The most a row holds, and how much of it is Spotify's in the new music. */
        private const val ROW = 20
        private const val SPOTIFY_NEW = 8
        /** How new "새로 나온" is, for what Spotify answered. */
        private const val NEW_MS = 60L * DAY_MS
        private const val MY_ARTISTS = 20

        /** Today, by the app's history's clock: what changes by the day changes with it. */
        fun day(): Long = Instant.ofEpochMilli(RecapStore.now()).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

        /** [n] of [l] for [day]: others tomorrow, the same ones all day long even when a few come or go. */
        internal fun <T> handful(l: List<T>, day: Long, n: Int, id: (T) -> String): List<T> =
            l.sortedBy { Random(id(it).hashCode() * 31L + day).nextInt() }.take(n)

        /** One of each of [lists] in turn, each once; one that ends leaves its turns to the others. */
        internal fun <T> inTurn(lists: List<List<T>>, id: (T) -> Any): List<T> {
            val out = LinkedHashMap<Any, T>()
            for (i in 0 until (lists.maxOfOrNull { it.size } ?: 0)) for (l in lists) l.getOrNull(i)?.let { out.putIfAbsent(id(it), it) }
            return out.values.toList()
        }
    }

    // ---- 나를 위한 믹스, 다시 듣기 믹스

    /** The app's own mixes today; one too short, or nearly another one again, is left out. [only]: of that source's songs alone. */
    internal fun mixes(ctx: Context, only: Source? = null): List<SirenMix> {
        val most = if (only == null) POOL else POOL_OF_ALL
        fun List<RecapStore.Entry>.mine() = if (only == null) this else filter { sourceOf(it) == only }.take(POOL)
        val often = RecapStore.often(ctx, RecapStore.months(OFTEN_MONTHS), most).mine()
        val out = ArrayList<SirenMix>()
        fun add(kind: MixKind, pool: List<RecapStore.Entry>, artist: String = "") {
            val songs = rows(pool).let { l -> handful(l, day(), MIX_SONGS) { kind.id + it.item.uri } }
            if (songs.size < MIX_LEAST) return
            val uris = songs.mapTo(HashSet()) { it.item.uri }
            if (out.none { o -> o.songs.count { it.item.uri in uris } * 5 > maxOf(o.songs.size, uris.size) * 4 }) out += SirenMix(kind, artist, songs)
        }
        add(MixKind.OFTEN, often)
        add(MixKind.MISSED, RecapStore.missed(ctx, RecapStore.now() - MISSED_MS, MISSED_PLAYS, most).mine())
        val artists = often.map { it.artist.substringBefore(", ") }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(MIX_ARTISTS).map { it.key }
        // (the day's artist, else the next one with songs enough)
        for (i in artists.indices) {
            val n = out.size
            val who = artists[((day() + i) % artists.size).toInt()]
            add(MixKind.ARTIST, RecapStore.byArtist(ctx, who, most).mine(), who)
            if (out.size > n) break
        }
        add(MixKind.NIGHT, RecapStore.atNight(ctx, most).mine())
        return out
    }

    private fun sourceOf(e: RecapStore.Entry): Source? = runCatching { TrackId(e.id).source }.getOrNull()

    /** The songs of the history that can be played now, the same one of several sources once, those with a cover first. */
    private fun rows(l: List<RecapStore.Entry>): List<LibraryRow> {
        val files = m.local?.songs.orEmpty().associateBy { it.trackId.value }
        val spotify = m.loggedIn()
        val songs = l.mapNotNull { UnifiedHome.played(it, files, spotify, pictured = false) }.distinctBy { it.uri }
        val rows = UnifiedLibrary.songs(songs, m.links, UnifiedLibrary.order(m)).filter { UnifiedPlaylists.Entry.fromItem(it.item) != null }
        val (with, without) = rows.partition { it.item.image != null }
        // (songs brought in with Spotify's own history have none: they only fill a mix up)
        return if (with.size >= MIX_SONGS) with else with + without.take(MIX_SONGS - with.size)
    }

    /**
     * What the services made for the user, each service's apart, in the user's order of the sources. (YouTube Music's mix of
     * what was played again is among them: nothing but its name tells it.)
     */
    fun mixesOf(p: FeedPicks, s: SpotifyHome): List<List<BrowseItem>> = inOrder(mapOf(Source.SPOTIFY to s.made, Source.YTM to p.mixes.map(Ytm::item)))

    private fun inOrder(l: Map<Source, List<BrowseItem>>): List<List<BrowseItem>> = UnifiedLibrary.order(m).mapNotNull { l[it] }

    /**
     * What Spotify's web player tells of its home and of its page made for the user (6 h each), that page's own order first
     * (Daily Mix 1, 2 …); [ask]: which of the two is asked for now, the other as it was kept. It may take as long as the web
     * player takes to start.
     */
    fun spotifyHome(ask: String? = null): SpotifyHome = told(SpotifyHome.MADE, ask) + told(SpotifyHome.PATH, ask)

    private fun told(path: String, ask: String?): SpotifyHome = SpotifyHome.of(runCatching {
        // (one at a time, as in [daily]: the user's name comes while the first answer is on its way, and the row is read again)
        if (ask == path) synchronized(asking.getOrPut(path) { Any() }) { m.spotify.web(path, true) } else m.spotify.fromSaved { m.spotify.web(path, false) }
    }.getOrNull())

    // ---- 추천 플레이리스트

    /** The lists the services put forward, in turn, but for the user's own, which have a row. */
    fun lists(p: FeedPicks, s: SpotifyHome): List<BrowseItem> {
        val own = YtmLibraryPages.kept(YtmLibraryPages.PLAYLISTS).orEmpty().mapTo(HashSet()) { it.id }
        val ytm = p.lists.filter { it.id !in own }.map(Ytm::item)
        return inTurn(inOrder(mapOf(Source.SPOTIFY to s.lists, Source.YTM to ytm))) { it.uri }.take(m.unifiedHome.cap(UnifiedRow.LISTS, ROW))
    }

    // ---- 새로 나온 음악

    /** YouTube Music's new albums ([explore]: its explore page) in turn with the ones Spotify told of the user's artists. */
    fun newMusic(explore: YtmFeed?): List<BrowseItem> {
        val ytm = explore?.shelves?.firstOrNull { s -> s.items.isNotEmpty() && s.items.all { it.kind == YtmKind.ALBUM } }?.items.orEmpty().map(Ytm::item)
        val lists = mapOf(Source.YTM to ytm, Source.SPOTIFY to spotifyNew())
        return once(inTurn(UnifiedLibrary.order(m).mapNotNull { lists[it] }) { it.uri }).take(m.unifiedHome.cap(UnifiedRow.NEW_MUSIC, ROW))
    }

    /** The newest releases of the user's artists among the pages Spotify answered before (the artists' pages): nothing is asked. */
    private fun spotifyNew(): List<BrowseItem> {
        if (!m.loggedIn()) return emptyList()
        val since = Instant.ofEpochMilli(RecapStore.now() - NEW_MS).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        return myArtists().take(MY_ARTISTS).flatMap { a -> Items.of(kept(ArtistLoad.allPath(a.id, 0))) }
            .filter { it.releaseDate.length == since.length && it.releaseDate >= since }.distinctBy { it.title.lowercase() }.sortedByDescending { it.releaseDate }.take(SPOTIFY_NEW)
    }

    private fun kept(path: String, key: String? = null) = runCatching { m.spotify.fromSaved { m.spotify.page(path, key) } }.getOrNull()

    /** The artists played most and followed on Spotify, as far as it answered before. */
    private fun myArtists(): List<BrowseItem> = HomeRows.MY_ARTISTS.flatMap { (path, key) -> kept(path, key)?.let { Items.of(it) }.orEmpty() }.filter { it.isArtist }.distinctBy { it.id }

    /** [l] with an album of two sources once, where the first one stands. */
    private fun once(l: List<BrowseItem>): List<BrowseItem> = UnifiedLibrary.groups(l, UnifiedLibrary.Kind.ALBUMS).map { it.first() }.sorted().map { l[it] }

    // ---- 오늘의 추천

    /**
     * Saved albums of the three sources and, of the app's own history, albums played before: a handful by the day, in turn.
     * [ask] false: only what is kept. [but]: albums another row shows.
     */
    fun today(ask: Boolean, files: List<LocalSong>, but: Set<String>): List<BrowseItem> {
        val played = m.seen().drop(RECENT_HOME).mapNotNull { m.ytmPlace(it)?.takeIf { x -> x.type == Ytm.TYPE_ALBUM } ?: m.localPlace(it)?.takeIf { x -> UnifiedPlaces.isAlbum(x) } }
        val lists = mapOf(
            Source.SPOTIFY to if (m.loggedIn()) HomeRows.todayPool { UnifiedHome.spotifyPage(m, it, ask) } else emptyList(),
            Source.YTM to savedAlbums(ask).map(Ytm::item) + played.filter(Ytm::isYtm),
            Source.LOCAL to LocalPages.groups(files, true) + played.filterNot(Ytm::isYtm),
        )
        val by = UnifiedLibrary.order(m).mapNotNull { s -> lists[s]?.filter { it.uri !in but && it.title.isNotEmpty() }?.distinctBy { it.uri }?.let { l -> handful(l, day(), ROW) { it.uri } } }
        return once(inTurn(by) { it.uri }).take(m.unifiedHome.cap(UnifiedRow.TODAY, 12))
    }

    /** The account's saved albums, asked for once a day. */
    private fun savedAlbums(ask: Boolean): List<YtmItem> = daily(ALBUMS, ask) { Ytm.library.albums() }

    /** [load]'s items kept a day for this account; while [ask] is false, or it fails, those of before. */
    private fun daily(name: String, ask: Boolean, load: () -> List<YtmItem>): List<YtmItem> {
        if (!YtmAuth.signedIn) return emptyList()
        val key = dailyKey(name)
        fun kept() = YtmKeep.saved(key)?.shelves?.firstOrNull()?.items
        if (!ask) return kept().orEmpty()
        // (one reader of each at a time: a row is read again while the first answer is still on its way, and must not ask twice)
        return synchronized(asking.getOrPut(name) { Any() }) {
            val was = kept()
            if (was != null && System.currentTimeMillis() - YtmKeep.at(key) < DAY_MS) return@synchronized was
            val got = runCatching(load).onFailure(UnifiedHome::miss).getOrNull() ?: return@synchronized was.orEmpty()
            // (a stranger's answer is not the account's: not for a day)
            if (com.oneuibook.siren.next.ytm.Ytm.lost) return@synchronized was.orEmpty()
            YtmKeep.put(key, YtmFeed(listOf(YtmShelf(name, got))))
            got
        }
    }
    private val asking = java.util.concurrent.ConcurrentHashMap<String, Any>()

    // ---- 좋아할 만한 아티스트

    /**
     * The artists YouTube Music puts forward; without them, those like the ones the user played most: as told before by
     * YouTube Music (a song's facts) or Spotify's web player (an artist's page), else asked for one of them, once a day.
     */
    fun artists(ctx: Context, p: FeedPicks, ask: Boolean): List<BrowseItem> {
        val mine = RecapStore.summary(ctx, RecapStore.Period.YEAR, localOnly = false, most = 30)
        val known = mine.topArtists.mapTo(HashSet()) { it.name.lowercase() }
        // (their names alone: one source counts listeners, another writes "아티스트")
        fun row(l: List<BrowseItem>) = l.distinctBy { it.title.lowercase() }.take(m.unifiedHome.cap(UnifiedRow.LIKELY, ROW)).map { it.copy(subtitle = "") }
        fun of(l: List<BrowseItem>) = row(l.filter { it.title.lowercase() !in known })
        if (p.artists.isNotEmpty()) return row(p.artists.map(Ytm::item))
        val facts = YtmFactsKeep.of(ctx.cacheDir)
        val told = mine.topTracks.mapNotNull { e -> facts.kept(ytmIdOf(e) ?: return@mapNotNull null)?.alike?.map(Ytm::item) }
        if (told.isNotEmpty()) of(inTurn(told) { it.id }).ifEmpty { null }?.let { return it }
        if (m.loggedIn()) {
            val ids = myArtists().associateBy { it.title.lowercase() }
            val top = mine.topArtists.mapNotNull { ids[it.name.lowercase()] }.ifEmpty { ids.values.toList() }.take(8)
            fun like(a: BrowseItem, wait: Boolean) = ArtistLoad.overviewPath(a.id)?.let { path -> runCatching { if (wait) m.spotify.web(path, true) else m.spotify.fromSaved { m.spotify.web(path, false) } }.getOrNull() }
                ?.optJSONArray("artists")?.let { Items.of(it) }?.takeIf { it.isNotEmpty() }
            top.mapNotNull { like(it, false) }.ifEmpty { if (ask) listOfNotNull(top.firstOrNull()?.let { like(it, true) }) else emptyList() }
                .takeIf { it.isNotEmpty() }?.let { l -> return of(inTurn(l) { it.id }) }
        }
        val who = mine.topArtists.firstOrNull { it.name.isNotEmpty() }?.name ?: return emptyList()
        return of(daily("alike", ask) {
            val page = Ytm.catalog.artistId(who).ifEmpty { return@daily emptyList() }
            Ytm.catalog.detail(page, YtmKind.ARTIST).shelves.values.firstOrNull { s -> s.isNotEmpty() && s.all { it.kind == YtmKind.ARTIST } }.orEmpty()
        }.map(Ytm::item))
    }

    /** The YouTube Music song [e] is, or was taken for. */
    private fun ytmIdOf(e: RecapStore.Entry): String? = if (e.id.startsWith("ytm:")) e.id.removePrefix("ytm:") else m.links?.on(e.id, Source.YTM.prefix, System.currentTimeMillis())?.removePrefix("ytm:")
}
