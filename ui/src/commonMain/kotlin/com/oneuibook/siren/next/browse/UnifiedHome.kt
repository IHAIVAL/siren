package com.oneuibook.siren.next.browse

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFeed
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
    HEARD(R.string.home_heard, BIcon.NOTE, null, true),
    PLAYLISTS(R.string.lib_playlists, BIcon.LIST, null, true),
    QUICK(R.string.home_quick_picks, BIcon.WAVE, Source.YTM, true),
    TODAY(R.string.home_today, BIcon.ALBUM, Source.SPOTIFY, true),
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
    fun on(r: UnifiedRow): Boolean = m.prefs.getBoolean("uhome_${r.id}", r.on)
    fun set(r: UnifiedRow, on: Boolean) = m.prefs.edit().putBoolean("uhome_${r.id}", on).apply()

    /** Every row, shown or not; one the kept order doesn't know (from a later version) comes last. */
    fun order(): List<UnifiedRow> {
        val kept = m.prefs.getString(ORDER, null)?.split(',').orEmpty().mapNotNull { id -> UnifiedRow.entries.firstOrNull { it.id == id } }
        return (kept + UnifiedRow.entries).distinct()
    }
    fun setOrder(o: List<UnifiedRow>) = m.prefs.edit().putString(ORDER, o.joinToString(",") { it.id }).apply()
    fun resetOrder() = m.prefs.edit().remove(ORDER).apply()

    /** The rows to show, with only the sources [has] says can answer. */
    fun rows(has: (Source) -> Boolean): List<UnifiedRow> = order().filter { on(it) && (it.source == null || has(it.source)) }

    /** What a row held last, so that home opened again has it at once; [who]: the accounts it was read for. */
    internal class Kept<T> {
        private var who: String? = null
        private var list: List<T>? = null
        fun of(who: String): List<T>? = if (this.who == who) list else null
        fun put(who: String, l: List<T>) { this.who = who; list = l }
    }

    internal val heardKept = Kept<LibraryRow>()
    internal val playlistsKept = Kept<BrowseItem>()
    @Volatile private var ytmListsAt = 0L
    private val ytmLock = Any()

    /** Pull to refresh: YouTube Music's lists are asked again too. */
    fun askAgain() {
        ytmListsAt = 0L
        YtmHome.askAgain()
        m.pullRefresh()
    }

    /** One of Spotify's lists; when it can't be asked, as it was kept. [ask] false: the caller reads only what is kept. */
    private fun spotifyPage(path: String, ask: Boolean): JSONArray {
        val got = runCatching { m.spotify.page(path) }
        return (if (ask && got.isFailure) runCatching { m.spotify.fromSaved { m.spotify.page(path) } } else got).getOrDefault(JSONArray())
    }

    /**
     * 최근·많이 들은 곡: the songs the app played, what Spotify says was played, then the year's most played and the last
     * ones of the app's own history, the same song of several sources once. Off the main thread.
     */
    internal fun heard(ctx: Context, ask: Boolean): List<LibraryRow> {
        val spotify = m.loggedIn()
        val files = m.local?.songs.orEmpty().associateBy { it.trackId.value }
        val pool = LinkedHashMap<String, BrowseItem>()
        fun put(l: List<BrowseItem>) = l.forEach { x ->
            if (pool.size >= POOL) return@forEach
            val it = when (UnifiedLibrary.sourceOf(x)) {
                Source.LOCAL -> files[x.id]?.let(LocalLibrary::item)
                Source.SPOTIFY -> x.takeIf { spotify }
                Source.YTM -> x
            } ?: return@forEach
            pool.putIfAbsent(checkOf(it), it)
        }
        put(m.heardByAppAll())
        if (spotify) put(Items.tracksOf(spotifyPage(HomeRows.RECENT, ask), 50))
        put(RecapStore.summary(ctx, RecapStore.Period.YEAR, localOnly = false, most = HomeRows.HEARD_MAX).topTracks.mapNotNull(::played))
        put(RecapStore.recent(ctx, HomeRows.HEARD_MAX).mapNotNull(::played))
        return UnifiedLibrary.songs(pool.values.toList(), m.links, UnifiedLibrary.order(m))
            .filter { UnifiedPlaylists.Entry.fromItem(it.item) != null }.take(HomeRows.HEARD_MAX)
    }

    /** A song of the app's history; null for one brought in from Spotify's own history, which has no picture. */
    private fun played(e: RecapStore.Entry): BrowseItem? {
        val id = runCatching { TrackId(e.id) }.getOrNull() ?: return null
        if (e.art.isEmpty() && id.source != Source.LOCAL) return null
        return UnifiedPlaylists.Entry.fromTrack(Track(id, e.name, e.artist, e.album, e.durationMs, e.art.ifEmpty { null }), e.uri)?.toItem()
    }

    /**
     * 플레이리스트: the app's own, then each service's in its own order; Spotify's copy of one of the app's is left out.
     * Off the main thread.
     */
    internal fun playlists(sharedLine: String, ask: Boolean): List<BrowseItem> {
        val spotify = if (m.loggedIn()) Items.of(spotifyPage(SpotifyBrowse.MY_PLAYLISTS, ask)) else emptyList()
        return UnifiedLibrary.playlists(m.playlists?.list().orEmpty(), listOf(spotify, ytmPlaylists(ask))) { m.sync?.appPlaylistOf(it) }
            .map { if (it.shared != null) it.item.copy(subtitle = sharedLine) else it.item }
    }

    /** One reader at a time: the row is read again while the first answer is still on its way, and must not ask twice. */
    private fun ytmPlaylists(ask: Boolean): List<BrowseItem> = synchronized(ytmLock) {
        if (!YtmAuth.signedIn) return emptyList()
        val now = android.os.SystemClock.elapsedRealtime()
        val kept = YtmLibraryPages.kept(YtmLibraryPages.PLAYLISTS)
        val due = kept == null || ytmListsAt == 0L || now - ytmListsAt > YTM_AGAIN_MS
        val l = if (ask && due) runCatching { YtmLibraryPages.load(YtmLibraryPages.PLAYLISTS) }.onSuccess { ytmListsAt = now }.getOrNull() ?: kept else kept
        return l.orEmpty().map(Ytm::item)
    }

    /** 좋아요 표시한 곡: the app's likes, which hold every source's; off the main thread. */
    internal fun liked(): List<LibraryRow> {
        val p = m.playlists?.liked(false) ?: return emptyList()
        return UnifiedLibrary.songs(p.tracks.take(POOL).map { it.toItem() }, m.links, UnifiedLibrary.order(m)).take(LIKED_MAX)
    }

    companion object {
        private const val ORDER = "uhome_order"
        /** How many songs are put together for a row of songs. */
        private const val POOL = 90
        private const val LIKED_MAX = 30
        private const val YTM_AGAIN_MS = 30L * 60_000
        /** The place the row's songs play from. */
        const val HEARD_URI = "siren:heard"

        /** [it] as [BrowseModel.checks] has it. */
        fun checkOf(it: BrowseItem): String = if (UnifiedLibrary.sourceOf(it) == Source.YTM) "ytm:" + it.id else it.id
    }
}

/** 통합 모드's home: a short set of rows from every source ([UnifiedRow]), the others the user's to switch on. */
@Composable
fun UnifiedHomePage(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
    val ctx = LocalContext.current
    val home = m.unifiedHome
    val sq = rememberRailDp()
    val account by YtmAuth.account.collectAsState()
    val profile by m.profile.collectAsState()
    val checks by m.checks.collectAsState()
    val files = m.local?.state?.collectAsState()?.value
    val spotify = m.loggedIn()
    LaunchedEffect(Unit) {
        if (spotify) m.loadProfile()
        m.local?.let { if (!it.state.value.loaded) it.load() }
    }
    val device = files?.songs?.isNotEmpty() == true
    val rows = home.rows { when (it) { Source.SPOTIFY -> spotify; Source.YTM -> account != null; Source.LOCAL -> device } }
    val feed = if (rows.any { it == UnifiedRow.QUICK || it == UnifiedRow.YTM_REST }) YtmHome.rememberHomeFeed(m.refresh) else null
    // (what the rows of several sources were read for)
    val who = "${if (spotify) profile?.id.orEmpty() else "-"}|${account?.name ?: "-"}"
    PageFrame(stringResource(R.string.tab_home), padding, avatar = { AccountButton(m) }, onRefresh = { home.askAgain(); if (device) m.local?.reload() },
        refreshBusy = m::refreshBusy, titleExtra = { HomeTitlePill(m) }) {
        if (!spotify && account == null && !device) {
            item(key = "connect") { MessageCard(BIcon.PROFILE, ctx.getString(R.string.connect_message), ctx.getString(R.string.connect_spotify), a::login) }
        }
        if (spotify) item(key = "wait") { WaitNotice(m) }
        var n = 0
        for (r in rows) {
            val mark = r.source
            when (r) {
                UnifiedRow.RECENT -> { val k = ++n; item(key = r.id) { RecentGrid(m, k, m.refresh, all = true) } }
                UnifiedRow.HEARD -> { val k = ++n; item(key = r.id) {
                    val got = rememberRow(m, home.heardKept, who, listOf(m.refresh, m.heardAllVersion, files?.loaded)) { home.heard(ctx, it) }
                    Songs(m, a, got.orEmpty(), checks, k, r.title, UnifiedHome.HEARD_URI)
                } }
                UnifiedRow.PLAYLISTS -> { val k = ++n; item(key = r.id) {
                    val version = m.playlists?.version?.collectAsState()?.value
                    val line = stringResource(R.string.nav_shared)
                    val got = rememberRow(m, home.playlistsKept, who, listOf(m.refresh, version)) { home.playlists(line, it) }
                    if (got?.isEmpty() != true) Column {
                        SectionTitle(stringResource(r.title), k)
                        if (got == null) Rail(List(6) { it }, sq) { _, _ -> CoverCard(null, sq, null) }
                        else Rail(got, sq, key = { it.uri }) { _, it -> MarkedCard(it, sq) { m.openItem(it, a) } }
                    }
                } }
                UnifiedRow.LIKED -> { val k = ++n; item(key = r.id) {
                    val version = m.playlists?.version?.collectAsState()?.value
                    var got by remember { mutableStateOf(emptyList<LibraryRow>()) }
                    LaunchedEffect(version) { got = withContext(Dispatchers.IO) { home.liked() } }
                    Songs(m, a, got, checks, k, r.title, UnifiedPages.SONGS_URI)
                } }
                UnifiedRow.QUICK -> { val k = ++n; feed?.quick()?.let { s -> item(key = r.id) { YtmHome.ShelfRow(m, a, s, k, sq, mark, checks) } } }
                UnifiedRow.YTM_REST -> feed?.shelves.orEmpty().filter { it !== feed?.quick() }.forEachIndexed { i, s ->
                    val k = ++n
                    item(key = "${r.id}$i:${s.title}") { YtmHome.ShelfRow(m, a, s, k, sq, mark, checks) }
                }
                UnifiedRow.TODAY -> shelves(m, a, ctx, "today", sq, checks) { ++n }
                UnifiedRow.NEW_FOR_YOU -> shelves(m, a, ctx, "newforyou", sq, checks) { ++n }
                UnifiedRow.SAVED_ALBUMS -> shelves(m, a, ctx, "savedalbums", sq, checks) { ++n }
                UnifiedRow.ARTIST_RECORDS -> shelves(m, a, ctx, "artistrecords", sq, checks) { ++n }
                UnifiedRow.NEW_ALBUMS -> shelves(m, a, ctx, "newalbums", sq, checks) { ++n }
                UnifiedRow.ARTISTS -> { val k = ++n; item(key = r.id) { ApiRail(m, a, k, stringResource(r.title), HOME_ARTISTS, sq, m.refresh, scale = false, mark = mark) } }
                UnifiedRow.CHARTS -> { val k = ++n; item(key = r.id) { Charts(m, k, sq, mark) } }
                UnifiedRow.ADDED -> { val k = ++n; item(key = r.id) { Albums(m, a, files?.songs.orEmpty(), byName = false, k, r, sq) } }
                UnifiedRow.DEVICE_ALBUMS -> { val k = ++n; item(key = r.id) { Albums(m, a, files?.songs.orEmpty(), byName = true, k, r, sq) } }
            }
        }
    }
}

/** YouTube Music's quick picks: its home's shelf of songs. */
private fun YtmFeed.quick() = shelves.firstOrNull { it.rows && it.playable.isNotEmpty() }

/** A row of Spotify's own home ([homeShelves]) with Spotify's mark. */
private fun LazyListScope.shelves(m: BrowseModel, a: BrowseActions, ctx: Context, id: String, size: Dp, checks: Set<String>, number: () -> Int) {
    for (s in homeShelves(m.spotify, ctx, id)) {
        val k = number()
        item(key = s.key) { ShelfRow(m, a, s, k, size, m.refresh, checks, mark = Source.SPOTIFY) }
    }
}

/** Songs of any sources in card columns; a tap plays them all from there, each from the source its row leads with. */
@Composable
private fun Songs(m: BrowseModel, a: BrowseActions, rows: List<LibraryRow>, checks: Set<String>, number: Int, title: Int, uri: String) {
    if (rows.isEmpty()) return
    val name = stringResource(title)
    val liked = remember(rows, checks) { rows.filter { r -> r.all.any { UnifiedHome.checkOf(it) in checks } }.mapTo(HashSet()) { it.item.uri } }
    LaunchedEffect(rows) { m.liked.check(rows.flatMap { it.all }.filter { UnifiedLibrary.sourceOf(it) == Source.SPOTIFY }.map { it.id }) }
    Column {
        SectionTitle(name, number)
        TrackColumns(rows.map { it.item }, { it.uri in liked }) { i ->
            val songs = rows.map { UnifiedPlaylists.Entry.fromItem(it.item) }
            if (songs.none { it == null }) a.playSongs(songs.filterNotNull(), i, uri, name, false)
        }
    }
}

/** A cover of a row of several sources: its source's mark at the top corner (an artist's round picture and the app's own have none). */
@Composable
private fun MarkedCard(it: BrowseItem, size: Dp, onClick: () -> Unit) {
    val from = if (it.isArtist) null else UnifiedLibrary.markOf(it)
    if (from == null) { CoverCard(it, size, onClick); return }
    val tile = rememberTile(it, COVER_CARD_ROUND)
    Box(Modifier.tile(tile)) {
        CoverCard(it, size, tile, onClick)
        Box(Modifier.size(size)) {
            Box(Modifier.align(Alignment.TopEnd).padding(7.dp).testTag(TAG_CARD_MARK)) { SourceMarks(listOf(from), 20.dp) }
        }
    }
}

internal const val TAG_CARD_MARK = "card_mark"

/** The phone's albums, the ones added last first or by name. */
@Composable
private fun Albums(m: BrowseModel, a: BrowseActions, songs: List<LocalSong>, byName: Boolean, number: Int, row: UnifiedRow, size: Dp) {
    var albums by remember { mutableStateOf<List<BrowseItem>?>(null) }
    LaunchedEffect(songs) {
        albums = withContext(Dispatchers.Default) {
            val all = LocalPages.groups(songs, true)
            if (!byName) all.take(20) else {
                val col = java.text.Collator.getInstance()
                all.sortedWith { x, y -> col.compare(x.title, y.title) }.take(40)
            }
        }
    }
    val l = albums
    if (l?.isEmpty() == true) return
    Column {
        SectionTitle(stringResource(row.title), number, mark = row.source)
        if (l == null) Rail(List(6) { it }, size) { _, _ -> CoverCard(null, size, null) }
        else Rail(l, size, key = { it.uri }) { _, it -> CoverCard(it, size) { m.openItem(it, a) } }
    }
}

/**
 * A row of several sources read off the main thread: as it was last ([kept]) at once, then what is on the phone, then
 * asked for ([load] true); while Spotify asks the app to wait, again when that ends. Null: not read yet.
 */
@Composable
private fun <T> rememberRow(m: BrowseModel, kept: UnifiedHome.Kept<T>, who: String, key: Any, load: (ask: Boolean) -> List<T>): List<T>? {
    var v by remember(who) { mutableStateOf(kept.of(who)) }
    LaunchedEffect(who, key) {
        if (v == null) withContext(Dispatchers.IO) { runCatching { m.spotify.fromSaved { load(false) } }.getOrNull() }?.takeIf { it.isNotEmpty() }?.let { v = it }
        while (true) {
            val got = withContext(Dispatchers.IO) {
                m.spotify.pageLoads.incrementAndGet()
                try { runCatching { load(true) }.getOrNull() } finally { m.spotify.pageLoads.decrementAndGet() }
            }
            if (got != null) kept.put(who, got)
            v = got ?: v.orEmpty()
            val wait = if (m.loggedIn()) m.spotify.browseWaitMs() else 0L
            if (wait <= 0L) break
            delay(maxOf(wait, 5_000L) + 500)
        }
    }
    return v
}
