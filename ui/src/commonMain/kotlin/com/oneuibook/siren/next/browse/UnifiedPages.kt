package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.UnifiedLibrary.Kind
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the unified library shows, kept by the model so a page opened again stands at once where it was left. Main thread.
 */
@Stable
class UnifiedShown(private val m: BrowseModel) {
    /** The liked songs, newest first, each song once; null: not put together yet. */
    var likes by mutableStateOf<List<LibraryRow>?>(null)
        internal set
    private val lists = Kind.entries.associateWith { SourceLists(m, it) }
    fun list(kind: Kind): SourceLists = lists.getValue(kind)
}

/**
 * The services' lists of one [kind], read side by side: one that fails or is slow holds up none of the others, and what a
 * service gave before stands while it is read again.
 */
@Stable
class SourceLists(private val m: BrowseModel, val kind: Kind) {
    private val got = mutableStateMapOf<Source, List<BrowseItem>>()
    private val _failed = mutableStateMapOf<Source, Loaded.Failed>()
    val failed: Map<Source, Loaded.Failed> get() = _failed
    var loading by mutableStateOf(emptySet<Source>())
        private set
    /** Goes on with every list that came or went. */
    var version by mutableStateOf(0)
        private set
    /** Counts up to have them asked again. */
    var attempt by mutableStateOf(0)
    /** All of them together with the device's; null: nothing came yet. */
    var rows by mutableStateOf<List<LibraryRow>?>(null)
        private set

    suspend fun read() = coroutineScope {
        val on = UnifiedLibrary.sources(m, kind, UnifiedLibrary.order(m)).filter { it != Source.LOCAL }
        got.keys.toList().forEach { if (it !in on) got -= it }
        _failed.keys.toList().forEach { if (it !in on) _failed -= it }
        loading = on.toSet()
        version++
        for (s in on) launch {
            val r = withContext(Dispatchers.IO) { runCatching { UnifiedLibrary.load(m, s, kind) } }
            whenLanded {
                r.onSuccess { got[s] = it; _failed -= s }.onFailure { _failed[s] = failedOf(it, m.spotify) }
                loading = loading - s
                version++
            }
        }
    }

    suspend fun together() {
        val order = UnifiedLibrary.order(m)
        val of = got.toMap()
        val lists = order.mapNotNull { of[it] }
        // (nothing yet, and more to come: the page keeps its stand-ins)
        if (lists.isEmpty() && loading.isNotEmpty() && rows == null) return
        rows = withContext(Dispatchers.Default) {
            if (kind == Kind.PLAYLISTS) UnifiedLibrary.playlists(m.playlists?.list().orEmpty(), lists) { m.sync?.appPlaylistOf(it) }
            else UnifiedLibrary.together(lists + listOf(UnifiedLibrary.load(m, Source.LOCAL, kind)), kind, order)
        }
    }
}

/**
 * The library while every source is one (docs/UNIFIED_MODE_PLAN.md §4.4, drawn 12-23): the same first page and list pages
 * as a source's, each list every source's, a row leading its second line with the marks of those that have it (the first
 * is the one a tap plays or opens), and chips over a list to look at one source's.
 */
object UnifiedPages {
    const val KIND = "all:"
    const val LIKED = KIND + "liked"
    const val PLAYLISTS = KIND + "playlists"
    const val ALBUMS = KIND + "albums"
    const val ARTISTS = KIND + "artists"
    const val RECENT = KIND + "recent"
    /** Where the merged likes play from, as the player keeps it. */
    const val SONGS_URI = "siren:songs"
    const val TAG_CHIPS = "unified_chips"
    /** The chip of the app's own playlists. */
    internal const val SHARED = "shared"

    fun isKind(kind: String) = kind.startsWith(KIND)

    internal fun kindOf(kind: String): Kind = when (kind) { PLAYLISTS -> Kind.PLAYLISTS; ALBUMS -> Kind.ALBUMS; else -> Kind.ARTISTS }

    /** [rows] as the chip [chosen] shows them: "" all, [SHARED], or a source's prefix. */
    internal fun chosen(rows: List<LibraryRow>, chosen: String): List<LibraryRow> {
        if (chosen.isEmpty()) return rows
        if (chosen == SHARED) return rows.filter { it.shared != null }
        val s = Source.ofPrefix(chosen) ?: return rows
        return rows.filter { s in it.sources }.map { it.from(s) }
    }

    /** Plays the songs of [rows] from the [index]-th. */
    internal fun play(a: BrowseActions, rows: List<LibraryRow>, index: Int, shuffle: Boolean, title: String, uri: String = SONGS_URI) {
        val songs = rows.map { UnifiedPlaylists.Entry.fromItem(it.item) }
        if (songs.all { it == null }) return
        a.playSongs(songs.filterNotNull(), songs.take(index).count { it != null }, uri, title, shuffle)
    }
}

/** The merged likes; the services are asked for likes given in their own apps while they are on the screen ([shown]). */
@Composable
internal fun rememberLikes(m: BrowseModel, shown: Boolean = true): List<LibraryRow>? {
    val pls = m.playlists ?: return emptyList()
    val v by pls.version.collectAsState()
    val order = UnifiedLibrary.order(m)
    LaunchedEffect(v, order) {
        m.shown.likes = withContext(Dispatchers.Default) {
            pls.get(UnifiedPlaylists.LIKED_ID)?.let { UnifiedLibrary.songs(it, pls.together(it.id, m.links), order) }.orEmpty()
        }
    }
    if (shown) PageEffect(m.refresh) {
        m.takeYtmLikes(shown = true)
        if (m.loggedIn()) m.liked.check(emptyList())
    }
    return m.shown.likes
}

/** The songs played last ([UnifiedHome.recent]): as they were at once, then with what Spotify says. */
@Composable
private fun rememberRecentSongs(m: BrowseModel): List<LibraryRow>? {
    val ctx = LocalContext.current
    val home = m.unifiedHome
    val profile by m.profile.collectAsState()
    val files = m.local?.state?.collectAsState()?.value
    PageEffect(Unit) { if (files?.loaded == false) m.local?.load() }
    val v = rememberRow(m, home.recentKept, "${m.loggedIn()}", listOf(m.refresh, m.heardAllVersion, files?.loaded, profile != null)) { home.recent(ctx, it) }
    PageEffect(v) { if (m.loggedIn()) m.liked.check(emptyList()) }
    return v
}

/** The list of [kind], read and kept up to date for as long as it is on the screen. */
@Composable
internal fun rememberSourceLists(m: BrowseModel, kind: Kind): SourceLists {
    val list = m.shown.list(kind)
    val ytm by YtmAuth.account.collectAsState()
    val shared = m.playlists?.version?.collectAsState()?.value
    val songs = m.local?.state?.collectAsState()?.value
    PageEffect(list, ytm, list.attempt, m.refresh, m.made.takeIf { kind == Kind.PLAYLISTS }) { list.read() }
    LaunchedEffect(list, list.version, shared.takeIf { kind == Kind.PLAYLISTS }, songs?.songs.takeIf { kind != Kind.PLAYLISTS }) { list.together() }
    if (kind != Kind.PLAYLISTS) PageEffect(Unit) { if (songs?.loaded == false) m.local?.load() }
    // (Spotify asked to wait: asked again by itself once the wait is over, for as long as the page is open)
    val waits = list.failed.values.firstOrNull { it.waiting }
    PageEffect(waits) { if (waits != null) { delay(maxOf(waits.waitMs, 5_000L) + 500); list.attempt++ } }
    return list
}

/** The library's first page. */
@Composable
fun UnifiedLibraryRoot(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
    val ctx = LocalContext.current
    val ytm by YtmAuth.account.collectAsState()
    // (read again when Spotify is signed in or out)
    val profile by m.profile.collectAsState()
    val spotify = remember(profile, m.refresh) { m.loggedIn() }
    val likes = rememberLikes(m)
    val liked = stringResource(R.string.lib_liked)
    fun open(res: Int, kind: String) = m.open(Route.Listing(ctx.getString(res), kind))
    PageFrame(stringResource(R.string.tab_library), padding, avatar = { AccountButton(m) }) {
        item(key = "rows") {
            Group(null) {
                GroupRow(stringResource(R.string.recap_title), BIcon.RECAP, onClick = { m.open(Route.Recap(!spotify)) })
                GroupRow(liked, BIcon.HEART, onClick = { open(R.string.lib_liked, UnifiedPages.LIKED) })
                GroupRow(stringResource(R.string.lib_playlists), BIcon.QUEUE, onClick = { open(R.string.lib_playlists, UnifiedPages.PLAYLISTS) })
                GroupRow(stringResource(R.string.lib_albums), BIcon.ALBUM, onClick = { open(R.string.lib_albums, UnifiedPages.ALBUMS) })
                GroupRow(stringResource(R.string.lib_artists), BIcon.ARTIST, onClick = { open(R.string.lib_artists, UnifiedPages.ARTISTS) })
                GroupRow(stringResource(R.string.lib_recent), BIcon.CLOCK, onClick = { open(R.string.lib_recent, UnifiedPages.RECENT) })
            }
        }
        if (m.local != null) item(key = "device") {
            Group(stringResource(R.string.source_local)) {
                GroupRow(stringResource(R.string.all_songs), BIcon.NOTE, onClick = { open(R.string.all_songs, LocalPages.SONGS) })
                GroupRow(stringResource(R.string.lib_folders), BIcon.LIST, onClick = { open(R.string.lib_folders, LocalShelves.FOLDERS) })
                if (com.oneuibook.siren.next.settings.netMusic() != null) GroupRow(stringResource(R.string.net_title), BIcon.STORAGE, onClick = { m.open(Route.Settings("net")) })
            }
        }
        if (spotify) item(key = "spotify") {
            Group(stringResource(R.string.nav_source_spotify)) {
                GroupRow(stringResource(R.string.lib_shows), BIcon.HEADPHONES, onClick = { open(R.string.lib_shows, "shows") })
                GroupRow(stringResource(R.string.lib_episodes), BIcon.WAVE, onClick = { open(R.string.lib_episodes, "episodes") })
                GroupRow(stringResource(R.string.lib_audiobooks), BIcon.LYRICS, onClick = { open(R.string.lib_audiobooks, "audiobooks") })
            }
        } else if (ytm == null || m.auth?.lapsed == true) item(key = "signin") {
            SpotifyCard(m, a, R.string.lib_signin)
        }
        if (likes == null || likes.isNotEmpty()) {
            item(key = "savedHead") { SectionTitle(ctx.getString(R.string.lib_recently_saved)) }
            item(key = "saved") {
                val first = remember(likes) { likes.orEmpty().take(20).map { it.item } }
                if (likes == null) Skeleton.TrackCard(5)
                else TrackCard(first, first.mapTo(HashSet()) { it.id }, marks = { likes[it].sources }) { i -> UnifiedPages.play(a, likes, i, false, liked) }
            }
        }
    }
}

/** One list of the library: the sources' chips, then the rows. */
@Composable
fun UnifiedListingPage(m: BrowseModel, a: BrowseActions, r: Route.Listing, padding: PaddingValues, root: Boolean = false) {
    var chip by rememberSaveable { mutableStateOf("") }
    val back = if (root) null else ({ m.back(); Unit })
    val avatar: (@Composable () -> Unit)? = if (root) ({ AccountButton(m) }) else null
    if (r.kind == UnifiedPages.LIKED || r.kind == UnifiedPages.RECENT) {
        val recent = r.kind == UnifiedPages.RECENT
        val all = if (recent) rememberRecentSongs(m) else rememberLikes(m)
        val checks by m.checks.collectAsState()
        val from = if (recent) UnifiedHome.HEARD_URI else UnifiedPages.SONGS_URI
        val rows = remember(all, chip) { all?.let { UnifiedPages.chosen(it, chip) } }
        if (tabled()) {
            val l = rows.orEmpty()
            val t = rememberTrackTable(remember(rows) { l.mapIndexed { i, it -> TableSong(it.item, (i + 1).toString(), "$i:${it.item.uri}", marks = it.sources) } })
            fun of(order: List<Int>?) = order?.map { l[it] } ?: l
            ListTable(m, a, r.title, stringResource(R.string.nav_source_all), if (recent) BIcon.CLOCK else BIcon.HEART_FILL, padding, t,
                TableDoes({ order, i -> UnifiedPages.play(a, of(order), i ?: 0, false, r.title, from) }, { order -> of(order).let { UnifiedPages.play(a, it, (Math.random() * it.size).toInt(), true, r.title, from) } }),
                { !recent || UnifiedHome.checkOf(it.item) in checks }, before = { chips(sourceChips(), chip) { chip = it } }) {
                if (rows == null) item(key = "wait") { Skeleton.TableRows(DETAIL_STANDINS, TableCols.side(pageW())) }
                else if (rows.isEmpty()) item(key = "empty") { Caption(stringResource(R.string.empty)) }
            }
            return
        }
        PageFrame(r.title, padding, onBack = back, avatar = avatar) {
            chips(sourceChips(), chip) { chip = it }
            if (!rows.isNullOrEmpty()) item(key = "buttons") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
                    PillButton(BIcon.PLAY_SMALL, stringResource(R.string.play), true, Modifier.weight(1f).height(48.dp)) { UnifiedPages.play(a, rows, 0, false, r.title, from) }
                    Spacer(Modifier.width(12.dp))
                    PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(48.dp)) {
                        UnifiedPages.play(a, rows, (Math.random() * rows.size).toInt(), true, r.title, from)
                    }
                }
            }
            if (rows == null) item { Skeleton.TrackRows(DETAIL_STANDINS) }
            else if (rows.isEmpty()) item { Caption(stringResource(R.string.empty)) }
            else itemsIndexed(rows, key = { i, it -> "$i:${it.item.uri}" }) { i, it ->
                TrackRow(it.item, !recent || UnifiedHome.checkOf(it.item) in checks, { UnifiedPages.play(a, rows, i, false, r.title, from) }, marks = it.sources, cols = if (recent) SongCols.NONE else songCols())
            }
        }
        return
    }
    val kind = UnifiedPages.kindOf(r.kind)
    val list = rememberSourceLists(m, kind)
    val rows = remember(list.rows, chip) { list.rows?.let { UnifiedPages.chosen(it, chip) } }
    val round = kind == Kind.ARTISTS
    PageFrame(r.title, padding, onBack = back, avatar = avatar) {
        chips(if (kind == Kind.PLAYLISTS) listOf(UnifiedPages.SHARED to R.string.nav_shared) + sourceChips(local = false) else sourceChips(), chip) { chip = it }
        if (rows != null) itemsIndexed(rows, key = { i, it -> "$i:${it.item.uri}" }) { _, it ->
            EntityRow(if (it.shared != null) sharedLine(m, it) else it.item, round, it.sources) { m.openItem(it.item, a) }
        }
        for ((s, f) in list.failed) if (chip.isEmpty() || chip == s.prefix) item(key = "failed:" + s.prefix) { SourceFailed(s, f) { list.attempt++ } }
        if (list.loading.any { chip.isEmpty() || chip == it.prefix }) { if (rows.isNullOrEmpty()) item { Skeleton.EntityRows(DETAIL_STANDINS, round) } }
        else if (rows != null && rows.isEmpty() && list.failed.isEmpty()) item { Caption(stringResource(R.string.empty)) }
    }
}

/** A shared playlist's row says so in words, no service being its own: "공용 · Spotify 12 · YouTube Music 5". */
@Composable
internal fun sharedLine(m: BrowseModel, it: LibraryRow): BrowseItem {
    val counts = m.playlists?.get(it.shared)?.let { p -> UnifiedLibrary.counts(p, stringResource(R.string.source_local)) }
    return it.item.copy(subtitle = listOfNotNull(stringResource(R.string.nav_shared), counts).joinToString(" · "), count = -1)
}

private fun sourceChips(local: Boolean = true) = listOfNotNull(Source.SPOTIFY.prefix to R.string.nav_source_spotify, Source.YTM.prefix to R.string.nav_source_ytm,
    if (local) Source.LOCAL.prefix to R.string.nav_source_local else null)

/** 전체, then [of]. */
private fun androidx.compose.foundation.lazy.LazyListScope.chips(of: List<Pair<String, Int>>, chosen: String, pick: (String) -> Unit) = item(key = "chips") {
    val edge = LocalPageEdge.current ?: 16.dp
    LazyRow(Modifier.testTag(UnifiedPages.TAG_CHIPS), contentPadding = PaddingValues(start = edge, end = edge, top = 2.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((k, label) in listOf("" to R.string.search_all) + of) item(key = k) { Chip(stringResource(label), k == chosen) { pick(k) } }
    }
}

/** One service's list did not come: which one, what it said, and the way to ask again. */
@Composable
private fun SourceFailed(s: Source, f: Loaded.Failed, retry: () -> Unit) {
    if (f.code == 429) { LoadFailed(f, retry); return }
    Caption(stringResource(R.string.lib_source_failed, stringResource(if (s == Source.YTM) R.string.nav_source_ytm else R.string.nav_source_spotify)))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        PillButton(BIcon.REPEAT, stringResource(R.string.retry), false, Modifier.height(44.dp).width(160.dp), retry)
    }
}
