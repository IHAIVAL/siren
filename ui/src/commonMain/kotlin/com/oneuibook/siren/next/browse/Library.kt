package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Library: the user's collections as One UI rows, then the songs saved lately (old LibraryPage). */
@Composable
fun LibraryPage(m: BrowseModel, a: BrowseActions, padding: PaddingValues, refresh: Int) {
    val ctx = LocalContext.current
    val profile by m.profile.collectAsState()
    val liked by m.checks.collectAsState()
    fun open(res: Int, kind: String) = m.open(Route.Listing(ctx.getString(res), kind))
    PageFrame(stringResource(R.string.tab_library), padding, avatar = { AccountButton(m) }) {
        item(key = "rows") {
            Group(null) {
                GroupRow(stringResource(R.string.recap_spotify), BIcon.RECAP, onClick = { m.open(Route.Recap(false)) })
                // (old LibraryPage: the shared playlists second, their count as the badge)
                m.playlists?.let { SharedRow(m) }
                GroupRow(stringResource(R.string.lib_liked), BIcon.HEART, onClick = { open(R.string.lib_liked, "liked") })
                GroupRow(stringResource(R.string.lib_playlists), BIcon.QUEUE, onClick = { open(R.string.lib_playlists, "playlists") })
                GroupRow(stringResource(R.string.lib_albums), BIcon.ALBUM, onClick = { open(R.string.lib_albums, "albums") })
                GroupRow(stringResource(R.string.lib_artists), BIcon.ARTIST, onClick = { open(R.string.lib_artists, "artists") })
                GroupRow(stringResource(R.string.lib_recent), BIcon.CLOCK, onClick = { open(R.string.lib_recent, "recent") })
                GroupRow(stringResource(R.string.lib_shows), BIcon.HEADPHONES, onClick = { open(R.string.lib_shows, "shows") })
                GroupRow(stringResource(R.string.lib_episodes), BIcon.WAVE, onClick = { open(R.string.lib_episodes, "episodes") })
                GroupRow(stringResource(R.string.lib_audiobooks), BIcon.LYRICS, onClick = { open(R.string.lib_audiobooks, "audiobooks") })
            }
        }
        if (!m.loggedIn()) {
            item { SpotifyCard(m, a, R.string.lib_signin) }
            return@PageFrame
        }
        item(key = "savedHead") { SectionTitle(ctx.getString(R.string.lib_recently_saved)) }
        item(key = "saved") {
            var attempt by remember { mutableStateOf(0) }
            val got = rememberLoaded(m.spotify, Triple("lib_saved", refresh, attempt)) { Items.of(m.spotify.page("/me/tracks?limit=20")) }
            when (got) {
                Loaded.Loading -> Skeleton.TrackCard(5)
                is Loaded.Failed -> LoadFailed(got) { attempt++ }
                is Loaded.Ok -> {
                    val l = got.value
                    PageEffect(l) { m.liked.learn(l.map { it.id }) }
                    if (l.isEmpty()) Caption(stringResource(R.string.empty))
                    else TrackCard(l, liked) { i -> m.playLiked(a, l, i) }
                }
            }
        }
    }
}

/** Songs in one rounded card (old: card 26dp, 16dp in from the sides). */
@Composable
fun TrackCard(l: List<BrowseItem>, liked: Set<String>, numbered: Boolean = false, onMore: ((BrowseItem) -> Unit)? = null,
              /** The services the [Int]-th is found on ([RowLine]). */
              marks: (Int) -> List<com.oneuibook.siren.next.state.Source> = { emptyList() }, play: (Int) -> Unit) {
    val look = LocalLook.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(look.block, RoundedCornerShape(26.dp))) {
        l.forEachIndexed { i, it -> TrackRow(it, it.id in liked, { play(i) }, if (numbered) i + 1 else 0, onMore?.let { f -> { f(it) } }, marks = marks(i)) }
    }
}

/** Paths of the library lists and the most-played charts (old ListPage). */
object Listings {
    fun path(kind: String): String = when (kind) {
        "liked" -> "/me/tracks?limit=50"
        "playlists" -> "/me/playlists?limit=50"
        "albums" -> "/me/albums?limit=50"
        "artists" -> "/me/following?type=artist&limit=50"
        "recent" -> "/me/player/recently-played?limit=50"
        "shows" -> "/me/shows?limit=50"
        "episodes" -> "/me/episodes?limit=50"
        "audiobooks" -> "/me/audiobooks?limit=50"
        else -> "/me/top/tracks?limit=50&time_range=" + kind.removePrefix("top:")
    }
    fun isTracks(kind: String) = kind == "liked" || kind == "recent" || kind == "episodes" || kind.startsWith("top:")
}

/** One of [Listings] as far as it was read. */
class Listing(private val m: BrowseModel, private val kind: String) {
    val all = mutableStateListOf<BrowseItem>()
    private var next by mutableStateOf<String?>(Listings.path(kind))
    /** All of it is here. */
    val whole: Boolean get() = next == null
    // (0.0.12 feedback D+: why it failed, asked again when Spotify's wait ends, or by the button)
    var failed by mutableStateOf<Loaded.Failed?>(null)
    var loading by mutableStateOf(false)
        private set
    var attempt by mutableStateOf(0)

    suspend fun more() {
        val p = next ?: return
        if (loading || failed != null) return
        loading = true
        try {
            val res = read(p)
            whenLanded { res.onSuccess { (l, then) -> next = then; all += l; learn(l) }.onFailure { failed = failedOf(it, m.spotify) }; loading = false }
        } finally { loading = false }
    }

    /**
     * The page of this list stands on top again after another one: its first songs or places are looked up once more (what
     * is kept answers where it still holds), and where they are others now the list starts over; else it stays as far as it was read.
     */
    suspend fun again() {
        if (all.isEmpty() || failed != null) { failed = null; more(); return }
        val (l, then) = read(Listings.path(kind)).getOrNull() ?: return
        if (l.map { it.uri } == all.take(l.size).map { it.uri }) return
        whenLanded { all.clear(); all += l; next = then; learn(l) }
    }

    /** What is at [p], and where the next page is. */
    private suspend fun read(p: String): Result<Pair<List<BrowseItem>, String?>> = withContext(Dispatchers.IO) { runCatching { m.spotify.get(p) } }.map { o ->
        val src = o.optJSONObject("artists") ?: o
        Items.of(src.optJSONArray("items")) to src.optString("next").takeIf { it.isNotEmpty() && it != "null" }?.removePrefix("https://api.spotify.com/v1")
    }

    private fun learn(l: List<BrowseItem>) { if (kind == "liked") m.liked.learn(l.map { it.id }) else if (Listings.isTracks(kind)) m.liked.check(l.map { it.id }) }
}

/** The list [kind], a page read now and the next ones as [state] nears its end; read anew for another [key]. */
@Composable
fun rememberListing(m: BrowseModel, kind: String, /** The list on the screen that shows it. */ state: () -> androidx.compose.foundation.lazy.LazyListState, key: Any = kind, /** Nothing more is asked for: what [state] shows is only a part of the list. */ resting: Boolean = false): Listing {
    val l = remember(key) { Listing(m, kind) }
    val asked = remember(l) { intArrayOf(-1) }
    PageEffect(l, l.attempt, m.made.takeIf { kind == "playlists" }) { if (asked[0] == l.attempt) l.again() else { asked[0] = l.attempt; l.failed = null; l.more() } }
    // (Spotify asked to wait: the page asks again by itself once the wait is over, for as long as it is open)
    PageEffect(l, l.failed) {
        val f = l.failed ?: return@PageEffect
        if (!f.waiting) return@PageEffect
        kotlinx.coroutines.delay(maxOf(f.waitMs, 5_000L) + 500)
        l.attempt++
    }
    val nearEnd by remember(state) { computedStateOf { state().layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 8 } } }
    PageEffect(l, nearEnd && !resting, l.all.size) { if (nearEnd && !resting && l.all.isNotEmpty()) l.more() }
    return l
}

/** A library list or chart: play / shuffle for songs, rows of songs or entities, the next page when near the end. */
@Composable
fun ListingPage(m: BrowseModel, a: BrowseActions, r: Route.Listing, padding: PaddingValues, root: Boolean = false) {
    // (YouTube Music's library lists, docs/YTM_MODE.md K3)
    if (YtmLibraryPages.isYtmKind(r.kind)) { YtmListingPage(m, a, r, padding, root); return }
    if (UnifiedPages.isKind(r.kind)) { UnifiedListingPage(m, a, r, padding, root); return }
    val ctx = LocalContext.current
    val liked by m.checks.collectAsState()
    val title = r.title.ifEmpty { if (r.kind == "liked") ctx.getString(R.string.lib_liked) else "" }
    val state = rememberLazyListState()
    val tracks = Listings.isTracks(r.kind)
    val list = rememberListing(m, r.kind, { state }, r)
    val all = list.all
    if (tracks && tabled()) { ListingTable(m, a, r.kind, title, padding, list, state, liked); return }
    // (a bottom-bar place: the tab's first page, big title and the account button, no back)
    PageFrame(title, padding, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null, state = state) {
        if (tracks) item(key = "buttons") {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
                PillButton(BIcon.PLAY_SMALL, stringResource(R.string.play), true, Modifier.weight(1f).height(48.dp)) { if (all.isNotEmpty()) m.playList(a, r.kind, all, 0) }
                Spacer(Modifier.width(12.dp))
                PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(48.dp)) {
                    if (all.isNotEmpty()) a.playUris(all.map { it.uri }.shuffled(), 0)
                }
            }
        }
        itemsIndexed(all, key = { i, it -> "$i:${it.uri}" }) { i, it ->
            if (tracks) TrackRow(it, it.id in liked, { m.playList(a, r.kind, all, i) }, cols = if (r.kind == Keeps.LIKED) songCols() else SongCols.NONE)
            else EntityRow(it) { m.openItem(it, a) }
        }
        val f = list.failed
        if (list.loading) item { if (tracks) Skeleton.TrackRows(if (all.isEmpty()) DETAIL_STANDINS else 3) else Skeleton.EntityRows(if (all.isEmpty()) DETAIL_STANDINS else 3, r.kind == "artists") }
        else if (f != null && r.kind == "episodes" && (f.code == 401 || f.code == 403) && all.isEmpty()) item { Caption(stringResource(R.string.lib_episodes_scope)) }
        else if (f != null) item { LoadFailed(f) { list.attempt++ } }
        else if (all.isEmpty()) item { Caption(stringResource(R.string.empty)) }
    }
}

/** The same songs in a table: put in another order or looked through, the rest of the list is read too. */
@Composable
private fun ListingTable(m: BrowseModel, a: BrowseActions, kind: String, title: String, padding: PaddingValues, list: Listing, state: androidx.compose.foundation.lazy.LazyListState, liked: Set<String>) {
    val n = list.all.size
    val all = remember(list, n) { list.all.toList() }
    val t = rememberTrackTable(remember(all) { TableSong.of(all) })
    LaunchedEffect(t.own, n, list.loading) { if (!t.own && n > 0) list.more() }
    fun of(order: List<Int>) = order.map { all[it].uri }
    val does = TableDoes({ order, i -> if (order != null) a.playUris(of(order), i ?: 0) else if (all.isNotEmpty()) m.playList(a, kind, all, i ?: 0) },
        { order -> if (all.isNotEmpty()) a.playUris((if (order != null) of(order) else all.map { it.uri }).shuffled(), 0) })
    ListTable(m, a, title, stringResource(R.string.nav_source_spotify), if (kind == "liked") BIcon.HEART_FILL else if (kind == "recent") BIcon.CLOCK else BIcon.NOTE, padding, t, does, { it.item.id in liked },
        whole = list.whole, list = state) {
        val f = list.failed
        if (list.loading) item(key = "wait") { Skeleton.TableRows(if (all.isEmpty()) DETAIL_STANDINS else 3, TableCols.side(pageW())) }
        else if (f != null && kind == "episodes" && (f.code == 401 || f.code == 403) && all.isEmpty()) item(key = "scope") { Caption(stringResource(R.string.lib_episodes_scope)) }
        else if (f != null) item(key = "failed") { LoadFailed(f) { list.attempt++ } }
        else if (all.isEmpty()) item(key = "empty") { Caption(stringResource(R.string.empty)) }
    }
}

/** A playlist, album, artist or show row: picture (round for artists), name, its line and song count, chevron (old entityRow). */
@Composable
fun EntityRow(it: BrowseItem, round: Boolean = it.isArtist,
              /** The services it is found on, leading its second line as a song row's. */
              marks: List<com.oneuibook.siren.next.state.Source> = emptyList(), onClick: () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(it.image, Modifier.size(58.dp), if (round) CircleShape else RoundedCornerShape(8.dp), px = 160, glyph = if (round) BIcon.ARTIST else BIcon.NOTE)
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 6.dp)) {
            BasicText(it.title, style = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, color = look.text), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            val sub = when {
                it.isArtist -> stringResource(R.string.artist)
                it.count >= 0 -> listOf(it.subtitle, stringResource(R.string.n_tracks, it.count)).filter { s -> s.isNotEmpty() }.joinToString(" · ")
                else -> it.subtitle
            }
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                if (marks.isNotEmpty()) { SourceMarks(marks); Spacer(Modifier.width(6.dp)) }
                BasicText(sub, style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = look.text2), maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
        Icon(BIcon.CHEVRON, look.text3, Modifier.size(18.dp), size = 15f)
    }
}

/** The library's shared-playlists row, how many there are at its end (old uplBadge). */
@Composable
fun SharedRow(m: BrowseModel) {
    val pls = m.playlists ?: return
    val v by pls.version.collectAsState()
    val n = remember(v) { pls.list().size }
    GroupRow(stringResource(R.string.upl_title), BIcon.LIST, if (n > 0) n.toString() else null, onClick = { m.open(Route.Shared(null)) })
}
