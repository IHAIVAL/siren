package com.oneuibook.siren.next.browse

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAges
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFeed
import com.oneuibook.siren.next.ytm.YtmShelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * The rows the unified home can show, in their first order. [source]: the one it is from (its mark stands after the
 * title, and it goes while that source is signed out); null: from all of them. [on]: shown until switched off.
 */
enum class UnifiedRow(val title: Int, val icon: BIcon, val source: Source?, val on: Boolean) {
    RECENT(R.string.home_recent, BIcon.CLOCK, null, true),
    PREVIEW(R.string.preview_title, BIcon.WAVE, null, true),
    MIXES(R.string.home_mixes, BIcon.INFINITY, null, true),
    AGAIN(R.string.home_again, BIcon.REPEAT, null, true),
    MOODS(R.string.home_moods, BIcon.EXPLORE, Source.YTM, true),
    HEARD(R.string.home_heard, BIcon.NOTE, null, true),
    QUICK(R.string.home_quick_picks, BIcon.WAVE, Source.YTM, true),
    LISTS(R.string.home_lists, BIcon.LIST, null, true),
    PLAYLISTS(R.string.lib_playlists, BIcon.LIST, null, true),
    NEW_MUSIC(R.string.home_new_music, BIcon.ALBUM, null, true),
    TODAY(R.string.home_today, BIcon.ALBUM, null, true),
    LIKELY(R.string.home_likely, BIcon.ARTIST, null, true),
    RANKINGS(R.string.home_rankings, BIcon.WAVE, null, true),
    ADDED(R.string.home_device_added, BIcon.ALBUM, Source.LOCAL, true),
    NEW_FOR_YOU(R.string.home_new_for_you, BIcon.ALBUM, Source.SPOTIFY, false),
    LIKED(R.string.lib_liked, BIcon.HEART, null, false),
    SAVED_ALBUMS(R.string.exp_saved_albums, BIcon.ALBUM, Source.SPOTIFY, false),
    ARTISTS(R.string.home_artists, BIcon.ARTIST, Source.SPOTIFY, false),
    ARTIST_RECORDS(R.string.home_artist_records_rows, BIcon.ARTIST, Source.SPOTIFY, false),
    NEW_ALBUMS(R.string.exp_new_albums, BIcon.ALBUM, Source.SPOTIFY, false),
    CHARTS(R.string.home_charts, BIcon.WAVE, Source.SPOTIFY, false),
    YTM_REST(R.string.home_ytm_rest, BIcon.EXPLORE, Source.YTM, false),
    DEVICE_ALBUMS(R.string.home_device_albums, BIcon.ALBUM, Source.LOCAL, false);

    /** Its name in the settings: never to be changed. */
    val id: String get() = name.lowercase(java.util.Locale.ROOT)
}

/**
 * The unified home's rows as the user set them (apart from Spotify's home, [HomePrefs]), and what the rows of several
 * sources hold. No drawing.
 */
class UnifiedHome(private val m: BrowseModel) {
    fun on(r: UnifiedRow): Boolean = m.prefs.getBoolean(key(r), r.on)
    fun set(r: UnifiedRow, on: Boolean) = m.prefs.edit().putBoolean(key(r), on).apply()

    /** Every row, shown or not; one the kept order doesn't know (from a later version) comes after the one it follows at first. */
    fun order(): List<UnifiedRow> =
        wholeOrder(m.prefs.getString(ORDER, null)?.split(',').orEmpty().mapNotNull { id -> UnifiedRow.entries.firstOrNull { it.id == id } }, UnifiedRow.entries)
    fun setOrder(o: List<UnifiedRow>) = m.prefs.edit().putString(ORDER, o.joinToString(",") { it.id }).apply()
    fun resetOrder() = m.prefs.edit().remove(ORDER).apply()

    /** The rows to show, with only the sources [has] says can answer. */
    fun rows(has: (Source) -> Boolean): List<UnifiedRow> = m.homePrefs.picked.let { picked -> order().filter { on(it) && (picked || it !in PICKED) } }.filter { (it.source == null || has(it.source)) }

    /** How many cards [r] has as the user set it, where it stops at [n] by itself. */
    fun cap(r: UnifiedRow, n: Int) = HomeCount.of(m.prefs, key(r)).cap(n)

    /** What a row held last, so that home opened again has it at once; [who]: the accounts it was read for. */
    internal class Kept<T> {
        private var who: String? = null
        private var list: List<T>? = null
        /** Why there is nothing in it: nobody answered. null: it is empty, or not read. */
        var lost by mutableStateOf<Loaded.Failed?>(null)
        fun of(who: String): List<T>? = if (this.who == who) list else null
        fun put(who: String, l: List<T>) { this.who = who; list = l }
    }

    internal val heardKept = Kept<LibraryRow>()
    internal val recentKept = Kept<LibraryRow>()
    internal val playlistsKept = Kept<BrowseItem>()
    internal val picks = UnifiedPicks(m)
    internal val mixesKept = Kept<SirenMix>()
    internal val spotifyKept = Kept<SpotifyHome>()
    internal val newKept = Kept<BrowseItem>()
    internal val exploreNewKept = Kept<BrowseItem>()
    internal val todayKept = Kept<BrowseItem>()
    internal val artistsKept = Kept<BrowseItem>()
    private val ytmLock = Any()

    /** Pull to refresh: YouTube Music's lists are asked again too. */
    fun askAgain() {
        YtmHome.askAgain()
        m.pullRefresh()
    }

    /**
     * 최근·많이 들은 곡: the songs the app played, what Spotify says was played, then the year's most played and the last
     * ones of the app's own history, the same song of several sources once. Off the main thread.
     */
    internal fun heard(ctx: Context, ask: Boolean): List<LibraryRow> {
        val spotify = m.loggedIn()
        val files = m.local?.songs.orEmpty().associateBy { it.trackId.value }
        val max = cap(UnifiedRow.HEARD, HomeRows.HEARD_MAX)
        val pool = LinkedHashMap<String, BrowseItem>()
        fun put(l: List<BrowseItem>) = l.forEach { x -> if (pool.size < maxOf(POOL, max)) here(x, files, spotify)?.let { pool.putIfAbsent(checkOf(it), it) } }
        put(m.heardByAppAll())
        if (spotify) put(Items.tracksOf(spotifyPage(m, HomeRows.RECENT, ask), 50))
        put(RecapStore.summary(ctx, RecapStore.Period.YEAR, localOnly = false, most = max).topTracks.mapNotNull { played(it, files, spotify) })
        put(RecapStore.recent(ctx, max).mapNotNull { played(it, files, spotify) })
        return UnifiedLibrary.songs(pool.values.toList(), m.links, UnifiedLibrary.order(m))
            .filter { UnifiedPlaylists.Entry.fromItem(it.item) != null }.take(max)
    }

    /**
     * 플레이리스트: the app's own, then each service's in its own order; Spotify's copy of one of the app's is left out.
     * Off the main thread.
     */
    internal fun playlists(sharedLine: String, ask: Boolean): List<BrowseItem> {
        val spotify = if (m.loggedIn()) Items.of(spotifyPage(m, SpotifyBrowse.MY_PLAYLISTS, ask)) else emptyList()
        return UnifiedLibrary.playlists(m.playlists?.list().orEmpty(), listOf(spotify, ytmPlaylists(ask))) { m.sync?.appPlaylistOf(it) }
            .map { if (it.shared != null) it.item.copy(subtitle = sharedLine) else it.item }
    }

    /** One reader at a time: the row is read again while the first answer is still on its way, and must not ask twice. */
    private fun ytmPlaylists(ask: Boolean): List<BrowseItem> = synchronized(ytmLock) {
        if (!YtmAuth.signedIn) return emptyList()
        val kept = YtmLibraryPages.kept(YtmLibraryPages.PLAYLISTS)
        val l = if (ask) runCatching { YtmLibraryPages.current(YtmLibraryPages.PLAYLISTS, YtmAges.AGAIN_MS) }.onFailure(::miss).getOrNull() ?: kept else kept
        return l.orEmpty().map(Ytm::item)
    }

    /** 좋아요 표시한 곡: the app's likes, which hold every source's; off the main thread. */
    internal fun liked(): List<LibraryRow> {
        val p = m.playlists?.liked(false) ?: return emptyList()
        return UnifiedLibrary.songs(p.tracks.take(POOL).map { it.toItem() }, m.links, UnifiedLibrary.order(m)).take(cap(UnifiedRow.LIKED, LIKED_MAX))
    }

    /**
     * The library's 최근 재생: what the app played of every source, and what Spotify says was played on other devices, by when;
     * the same song of several sources once. Off the main thread.
     */
    internal fun recent(ctx: Context, ask: Boolean): List<LibraryRow> {
        val spotify = m.loggedIn()
        val files = m.local?.songs.orEmpty().associateBy { it.trackId.value }
        val at = RecapStore.recent(ctx, RECENT_MAX).mapNotNullTo(ArrayList()) { e -> played(e, files, spotify, pictured = false)?.let { e.lastPlayedAt to it } }
        if (spotify) spotifyPage(m, HomeRows.RECENT, ask).let { l ->
            for (i in 0 until l.length()) {
                val o = l.optJSONObject(i) ?: continue
                val t = runCatching { java.time.Instant.parse(o.optString("played_at")).toEpochMilli() }.getOrNull() ?: continue
                o.optJSONObject("track")?.let(Items::item)?.let { at += t to it }
            }
        }
        // (a song played many times, or that both tell of, where it was played last; with its picture, which the app's own note may lack)
        val once = LinkedHashMap<String, BrowseItem>()
        for ((_, it) in at.sortedByDescending { it.first }) once.merge(checkOf(it), it) { a, b -> if (a.image == null) b else a }
        return UnifiedLibrary.songs(once.values.toList(), m.links, UnifiedLibrary.order(m))
            .filter { UnifiedPlaylists.Entry.fromItem(it.item) != null }
    }

    companion object {
        const val ORDER = "uhome_order"
        /** The rows picked for the user by what was heard, which go all at once ([HomePrefs.picked]). */
        private val PICKED = setOf(UnifiedRow.HEARD, UnifiedRow.MIXES, UnifiedRow.AGAIN, UnifiedRow.LISTS, UnifiedRow.LIKELY, UnifiedRow.TODAY, UnifiedRow.NEW_FOR_YOU, UnifiedRow.ARTISTS, UnifiedRow.ARTIST_RECORDS, UnifiedRow.CHARTS,
            UnifiedRow.QUICK, UnifiedRow.YTM_REST)
        /** What went wrong while the row this thread reads was put together ([rememberRowState]): a row with nothing in it says so. */
        private val missed = ThreadLocal<Throwable?>()
        internal fun miss(e: Throwable) { if (e !is kotlinx.coroutines.CancellationException) missed.set(e) }
        internal fun missed(): Throwable? = missed.get().also { missed.set(null) }
        /** What says whether [r] shows. */
        fun key(r: UnifiedRow) = "uhome_${r.id}"
        private const val RECENT_MAX = 200
        /** How many songs are put together for a row of songs. */
        private const val POOL = 90
        private const val LIKED_MAX = 30
        /** The place the row's songs play from. */
        const val HEARD_URI = "siren:heard"
        /** How many of the phone's albums [UnifiedRow.ADDED] shows. */
        internal const val ADDED_MAX = 20

        /** One of Spotify's lists; when it can't be asked, as it was kept. [ask] false: the caller reads only what is kept. */
        internal fun spotifyPage(m: BrowseModel, path: String, ask: Boolean): JSONArray {
            val got = runCatching { m.spotify.page(path) }
            return (if (ask && got.isFailure) runCatching { m.spotify.fromSaved { m.spotify.page(path) } } else got).onFailure { if (ask) miss(it) }.getOrDefault(JSONArray())
        }

        /** [x] as it can be played now: a file by what the phone says of it; null when it is gone, or its service signed out. */
        private fun here(x: BrowseItem, files: Map<String, LocalSong>, spotify: Boolean): BrowseItem? = when (UnifiedLibrary.sourceOf(x)) {
            Source.LOCAL -> files[x.id]?.let(LocalLibrary::item)
            Source.SPOTIFY -> x.takeIf { spotify }
            Source.YTM -> x
        }

        /** A song of the app's history as it can be played now. One brought in with Spotify's own history has no picture: null when [pictured]. */
        internal fun played(e: RecapStore.Entry, files: Map<String, LocalSong>, spotify: Boolean, pictured: Boolean = true): BrowseItem? {
            val id = runCatching { TrackId(e.id) }.getOrNull() ?: return null
            if (pictured && e.art.isEmpty() && id.source != Source.LOCAL) return null
            return UnifiedPlaylists.Entry.fromTrack(Track(id, e.name, e.artist, e.album, e.durationMs, e.art.ifEmpty { null }), e.uri)?.toItem()?.let { here(it, files, spotify) }
        }

        /** [it] as [BrowseModel.checks] has it. */
        fun checkOf(it: BrowseItem): String = if (UnifiedLibrary.sourceOf(it) == Source.YTM) "ytm:" + it.id else it.id
    }
}

/** 통합 모드's home: thirteen rows by what they are for, from every source ([UnifiedRow]; user 12-23 "그림대로 열두 줄", 12-25 "믹스 두 줄") and the preview feed's card, the others the user's to switch on. */
@Composable
fun UnifiedHomePage(m: BrowseModel, a: BrowseActions, padding: PaddingValues) = UnifiedHomePage(m, a, padding, rememberHomeList())

@Composable
internal fun UnifiedHomePage(m: BrowseModel, a: BrowseActions, padding: PaddingValues, list: HomeList) {
    val home = m.unifiedHome
    val rows = rememberUnifiedRows(m, a)
    PageEffect(Unit) {
        if (rows.spotify) m.loadProfile()
        m.local?.let { if (!it.state.value.loaded) it.load() }
    }
    PageFrame(stringResource(R.string.tab_home), padding, avatar = { AccountButton(m) }, onSearch = { m.select(Tab.SEARCH) }, state = list.state, onRefresh = { home.askAgain(); if (rows.device) m.local?.reload() },
        refreshBusy = m::refreshBusy, titleExtra = { HomeTitlePill(m) }) {
        // (a sign-in that Spotify ended is said also where the other sources fill the page: its rows would only be gone)
        if (!rows.spotify && (!rows.ytm && !rows.device || m.auth?.lapsed == true)) {
            item(key = "connect") { SpotifyCard(m, a, R.string.connect_message) }
        }
        if (rows.spotify) item(key = "wait") { WaitNotice(m) }
        list.show(this, m, homeItems(rows.shown, rows.parts), UnifiedHome::key) { it.id }
    }
}

/** The unified home's rows now: the ones it shows, which sources can answer, and what each row is made of. */
internal class UnifiedRows(val shown: List<UnifiedRow>, val spotify: Boolean, val ytm: Boolean, val device: Boolean, val parts: (UnifiedRow) -> List<HomePart>)

/**
 * [UnifiedRows] for the unified home and for its picture in the settings, which reads the rows switched off too ([all]).
 * A row has no parts while its source is signed out or nothing is in it.
 */
@Composable
internal fun rememberUnifiedRows(m: BrowseModel, a: BrowseActions, all: Boolean = false, refresh: Int = m.refresh): UnifiedRows {
    val ctx = LocalContext.current
    val home = m.unifiedHome
    val sq = rememberRailDp()
    val account by YtmAuth.account.collectAsState()
    val profile by m.profile.collectAsState()
    val checks by m.checks.collectAsState()
    val files = m.local?.state?.collectAsState()?.value
    // (read again when Spotify is signed in or out)
    val spotify = m.refresh >= 0 && m.loggedIn()
    val device = files?.songs?.isNotEmpty() == true
    fun has(s: Source) = when (s) { Source.SPOTIFY -> spotify; Source.YTM -> account != null; Source.LOCAL -> device }
    val rows = home.rows(::has)
    val read = if (all) UnifiedRow.entries else rows
    val fed = if (account != null && read.any { it in FROM_FEED }) YtmHome.rememberHomeFeedState(refresh) else null
    val feed = fed?.feed
    val put = remember(feed) { FeedPicks.of(feed) }
    // (what the rows of several sources were read for)
    val who = "${if (spotify) profile?.id.orEmpty() else "-"}|${account?.name ?: "-"}"
    val picks = home.picks
    // (read here and not in their rows: one with nothing in it takes no number)
    val mixes = if (UnifiedRow.AGAIN in read) rememberRow(m, home.mixesKept, who, listOf(refresh, files?.loaded, UnifiedPicks.day())) { picks.mixes(ctx) } else null
    val theirs = if (spotify && read.any { it in FROM_SPOTIFY }) rememberSpotifyHome(m, who) else SpotifyHome.NONE
    val explore = if (account != null && UnifiedRow.NEW_MUSIC in read) YtmHome.rememberNewMusic(refresh).feed else null
    val fresh = if (UnifiedRow.NEW_MUSIC in read) rememberRow(m, home.newKept, who, listOf(refresh, explore)) { picks.newMusic(explore) } else null
    val likely = if (UnifiedRow.LIKELY in read) rememberRow(m, home.artistsKept, who, listOf(refresh, put, feed == null)) { picks.artists(ctx, put, it && (account == null || feed != null)) } else null
    var mine by remember { mutableStateOf(false) }
    if (UnifiedRow.RANKINGS in read) PageEffect(refresh, asks = false) { val any = withContext(Dispatchers.IO) { RecapStore.recent(ctx, 1).isNotEmpty() }; whenLanded { mine = any } }
    // (a row of Spotify's own home ([homeShelves]) with Spotify's mark)
    fun shelves(id: String) = homeShelves(m.spotify, ctx, id, m.homePrefs::cap).map { s -> HomePart(s.key) { k -> ShelfRow(m, a, s, k, sq, refresh, checks, mark = Source.SPOTIFY) } }
    fun parts(r: UnifiedRow): List<HomePart> {
        val mark = r.source
        if (mark != null && !has(mark)) return emptyList()
        fun one(draw: @Composable (Int) -> Unit) = listOf(HomePart(r.id, draw))
        fun lost(f: Loaded.Failed) = one { k -> HomeFailed(stringResource(r.title), k, mark, f, home::askAgain) }
        /** [l] of [kept] as [draw] draws it; nobody having answered, that is said in its place. */
        fun <T> row(kept: UnifiedHome.Kept<T>, l: List<T>?, k: Int, draw: @Composable () -> Unit): @Composable () -> Unit =
            { val f = kept.lost; if (l?.isEmpty() == true && f != null) HomeFailed(stringResource(r.title), k, mark, f, home::askAgain) else draw() }
        // (YouTube Music's home did not come: said once, in the first of its rows)
        if (fed?.failed == true && feed == null && r == rows.firstOrNull { it in FROM_FEED }) return lost(Loaded.Failed(0, ""))
        return when (r) {
            UnifiedRow.RECENT -> one { k -> RecentGrid(m, k, refresh, all = true) }
            UnifiedRow.PREVIEW -> previewPart(m)
            UnifiedRow.HEARD -> one { k ->
                val got = rememberRow(m, home.heardKept, who, listOf(refresh, m.heardAllVersion, files?.loaded)) { home.heard(ctx, it) }
                row(home.heardKept, got, k) { Songs(m, a, got.orEmpty(), checks, k, r.title, UnifiedHome.HEARD_URI) }()
            }
            UnifiedRow.PLAYLISTS -> one { k ->
                val version = m.playlists?.version?.collectAsState()?.value
                val line = stringResource(R.string.nav_shared)
                val got = rememberRow(m, home.playlistsKept, who, listOf(refresh, version, m.made)) { home.playlists(line, it) }
                row(home.playlistsKept, got, k) { MarkedRail(m, a, r.title, k, got, sq) }()
            }
            UnifiedRow.MIXES -> if (put.mixes.isNotEmpty() || theirs.made.isNotEmpty()) one { k -> MixesRow(m, a, r.title, k, emptyList(), remember(put, theirs) { picks.mixesOf(put, theirs) }, sq) } else emptyList()
            UnifiedRow.AGAIN -> if (mixes?.isEmpty() != true || theirs.again.isNotEmpty()) one { k -> MixesRow(m, a, r.title, k, mixes, remember(theirs) { listOf(theirs.again) }, sq) } else emptyList()
            UnifiedRow.MOODS -> feed?.chips?.takeIf { it.isNotEmpty() }?.let { l -> one { k -> MoodsRow(m, r.title, k, l) } }.orEmpty()
            UnifiedRow.LISTS -> picks.lists(put, theirs).takeIf { it.isNotEmpty() }?.let { l -> one { k -> MarkedRail(m, a, r.title, k, l, sq) } }.orEmpty()
            UnifiedRow.NEW_MUSIC -> if (fresh?.isNotEmpty() == true) one { k -> MarkedRail(m, a, r.title, k, fresh, sq) } else home.newKept.lost?.takeIf { fresh != null }?.let(::lost).orEmpty()
            UnifiedRow.LIKELY -> if (likely?.isNotEmpty() == true) one { k -> MarkedRail(m, a, r.title, k, likely, sq) } else home.artistsKept.lost?.takeIf { likely != null }?.let(::lost).orEmpty()
            UnifiedRow.RANKINGS -> one { k -> RankingsRow(m, r.title, k, mine, sq) }
            UnifiedRow.LIKED -> one { k ->
                val version = m.playlists?.version?.collectAsState()?.value
                var got by remember { mutableStateOf(emptyList<LibraryRow>()) }
                PageEffect(version, asks = false) { val l = withContext(Dispatchers.IO) { home.liked() }; whenLanded { got = l } }
                Songs(m, a, got, checks, k, r.title, UnifiedPages.SONGS_URI)
            }
            UnifiedRow.QUICK -> listOf(HomePart(r.id, feed?.quick()?.let { s -> { k -> YtmHome.ShelfRow(m, a, s, k, sq, mark, checks) } }))
            UnifiedRow.YTM_REST -> feed?.rest(put, rows).orEmpty().mapIndexed { i, s ->
                HomePart("${r.id}$i:${s.title}") { k -> YtmHome.ShelfRow(m, a, s, k, sq, mark, checks) }
            }
            UnifiedRow.TODAY -> one { k ->
                val songs = files?.songs.orEmpty()
                val got = rememberRow(m, home.todayKept, who, listOf(refresh, files?.loaded, UnifiedPicks.day())) {
                    picks.today(it, songs, if (UnifiedRow.ADDED in rows) LocalPages.groups(songs, true).take(UnifiedHome.ADDED_MAX).mapTo(HashSet()) { x -> x.uri } else emptySet())
                }
                row(home.todayKept, got, k) { MarkedRail(m, a, r.title, k, got, sq) }()
            }
            UnifiedRow.NEW_FOR_YOU -> shelves("newforyou")
            UnifiedRow.SAVED_ALBUMS -> shelves("savedalbums")
            UnifiedRow.ARTIST_RECORDS -> shelves("artistrecords")
            UnifiedRow.NEW_ALBUMS -> shelves("newalbums")
            UnifiedRow.ARTISTS -> one { k -> ApiRail(m, a, k, stringResource(r.title), HOME_ARTISTS, sq, refresh, scale = false, mark = mark) }
            UnifiedRow.CHARTS -> one { k -> Charts(m, k, sq, mark) }
            UnifiedRow.ADDED -> one { k -> Albums(m, a, files?.songs.orEmpty(), byName = false, k, r, sq) }
            UnifiedRow.DEVICE_ALBUMS -> one { k -> Albums(m, a, files?.songs.orEmpty(), byName = true, k, r, sq) }
        }
    }
    return UnifiedRows(rows, spotify, account != null, device, ::parts)
}

/** The rows made of YouTube Music's home. */
internal val FROM_FEED = setOf(UnifiedRow.MIXES, UnifiedRow.MOODS, UnifiedRow.QUICK, UnifiedRow.LISTS, UnifiedRow.LIKELY, UnifiedRow.YTM_REST)

/** The rows with something of what Spotify puts forward by itself. */
internal val FROM_SPOTIFY = setOf(UnifiedRow.MIXES, UnifiedRow.AGAIN, UnifiedRow.LISTS)

/** YouTube Music's quick picks: its home's shelf of songs. */
internal fun YtmFeed.quick() = shelves.firstOrNull { it.rows && it.playable.isNotEmpty() }

/** Its other shelves, without the cards that [rows] show already ([put]). */
internal fun YtmFeed.rest(put: FeedPicks, rows: List<UnifiedRow>): List<YtmShelf> {
    val shown = listOf(UnifiedRow.MIXES to put.mixes, UnifiedRow.LISTS to put.lists, UnifiedRow.LIKELY to put.artists).filter { it.first in rows }.flatMapTo(HashSet()) { (_, l) -> l.map { it.id } }
    return shelves.filter { it !== quick() }.map { s -> s.copy(items = s.items.filter { it.id !in shown }) }.filter { it.items.isNotEmpty() }
}

/** Songs of any sources in card columns; a tap plays them all from there, each from the source its row leads with. */
@Composable
private fun Songs(m: BrowseModel, a: BrowseActions, all: List<LibraryRow>, checks: Set<String>, number: Int, title: Int, uri: String) {
    val rows = homeCards(m, all) { it.item }.orEmpty()
    if (rows.isEmpty()) return
    val name = stringResource(title)
    val liked = remember(rows, checks) { rows.filter { r -> r.all.any { UnifiedHome.checkOf(it) in checks } }.mapTo(HashSet()) { it.item.uri } }
    PageEffect(rows) { m.liked.check(rows.flatMap { it.all }.filter { UnifiedLibrary.sourceOf(it) == Source.SPOTIFY }.map { it.id }) }
    Column {
        SectionTitle(name, number)
        TrackColumns(rows.map { it.item }, { it.uri in liked }) { i ->
            val songs = rows.map { UnifiedPlaylists.Entry.fromItem(it.item) }
            if (songs.none { it == null }) a.playSongs(songs.filterNotNull(), i, uri, name, false)
        }
    }
}

/** The phone's albums, the ones added last first or by name. */
@Composable
private fun Albums(m: BrowseModel, a: BrowseActions, songs: List<LocalSong>, byName: Boolean, number: Int, row: UnifiedRow, size: Dp) {
    var albums by remember { mutableStateOf<List<BrowseItem>?>(null) }
    LaunchedEffect(songs, m.refresh) {
        albums = withContext(Dispatchers.Default) {
            val all = LocalPages.groups(songs, true)
            if (!byName) all.take(m.unifiedHome.cap(row, UnifiedHome.ADDED_MAX)) else {
                val col = java.text.Collator.getInstance()
                all.sortedWith { x, y -> col.compare(x.title, y.title) }.take(m.unifiedHome.cap(row, 40))
            }
        }
    }
    val l = homeCards(m, albums) { it }
    if (l?.isEmpty() == true) return
    Column {
        SectionTitle(stringResource(row.title), number, mark = row.source)
        if (l == null) Rail(List(6) { it }, size, scaled = true) { _, _ -> CoverCard(null, size, null) }
        else Rail(l, size, key = { it.uri }, scaled = true) { _, it -> CoverCard(it, size) { m.openItem(it, a) } }
    }
}

/**
 * What Spotify puts forward for the user, once it is there; nothing on the screen waits for it (its web player may only be
 * starting). Its home first, which answers at once: the page made for the user may have to be learned.
 */
@Composable
internal fun rememberSpotifyHome(m: BrowseModel, who: String): SpotifyHome = rememberSpotifyHomeState(m, who).value ?: SpotifyHome.NONE

/** As [rememberSpotifyHome], for a page that reads it where its rows are listed: an answer then composes the rows, not the page. */
@Composable
internal fun rememberSpotifyHomeState(m: BrowseModel, who: String): State<SpotifyHome?> {
    val home = m.unifiedHome
    val state = remember(who) { mutableStateOf(home.spotifyKept.of(who)?.firstOrNull()) }
    var v by state
    if (LocalPicture.current) LaunchedEffect(who) { if (v == null) v = withContext(Dispatchers.IO) { home.picks.spotifyHome() } }
    PageEffect(who, m.refresh) {
        if (v == null) withContext(Dispatchers.IO) { home.picks.spotifyHome() }.let { whenLanded { v = it } }
        for (path in listOf(SpotifyHome.PATH, SpotifyHome.MADE))
            withContext(Dispatchers.IO) { home.picks.spotifyHome(path) }.let { home.spotifyKept.put(who, listOf(it)); whenLanded { v = it } }
    }
    return state
}

/**
 * A row of several sources read off the main thread: as it was last ([kept]) at once, then what is on the phone, then
 * asked for ([load] true); while Spotify asks the app to wait, again when that ends. Null: not read yet.
 */
@Composable
internal fun <T> rememberRow(m: BrowseModel, kept: UnifiedHome.Kept<T>, who: String, key: Any, load: (ask: Boolean) -> List<T>): List<T>? =
    rememberRowState(m, kept, who, key, load).value

/** As [rememberRow], for a page that reads it where its rows are listed ([rememberSpotifyHomeState]). */
@Composable
internal fun <T> rememberRowState(m: BrowseModel, kept: UnifiedHome.Kept<T>, who: String, key: Any, load: (ask: Boolean) -> List<T>): State<List<T>?> {
    val state = remember(who) { mutableStateOf(kept.of(who)) }
    var v by state
    if (LocalPicture.current) LaunchedEffect(who, key) {
        (kept.of(who) ?: withContext(Dispatchers.IO) { runCatching { m.spotify.fromSaved { load(false) } }.getOrNull() })?.takeIf { it.isNotEmpty() }?.let { v = it }
    }
    PageEffect(who, key) {
        if (v == null) withContext(Dispatchers.IO) { runCatching { m.spotify.fromSaved { load(false) } }.getOrNull() }?.takeIf { it.isNotEmpty() }?.let { whenLanded { v = it } }
        while (true) {
            val got = withContext(Dispatchers.IO) {
                m.spotify.pageLoads.incrementAndGet()
                UnifiedHome.missed()
                try { runCatching { load(true) }.onFailure(UnifiedHome::miss).getOrNull().also { l -> val e = UnifiedHome.missed(); kept.lost = if (l.isNullOrEmpty() && e != null) failedOf(e, m.spotify) else null } } finally { m.spotify.pageLoads.decrementAndGet() }
            }
            if (got != null) kept.put(who, got)
            whenLanded { v = got ?: v.orEmpty() }
            val wait = if (m.loggedIn()) m.spotify.browseWaitMs() else 0L
            if (wait <= 0L) break
            delay(maxOf(wait, 5_000L) + 500)
        }
    }
    return state
}
