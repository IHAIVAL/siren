package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAges
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The library while the source is YouTube Music (YTM mode, docs/YTM_MODE.md K3): the same rows, list pages and song
 * rows as Spotify's library, filled from the signed-in account ([com.oneuibook.siren.next.ytm.YtmLibrary]).
 * Listing kinds: [LIKED], [PLAYLISTS], [ALBUMS], [ARTISTS].
 */
object YtmLibraryPages {
    const val LIKED = "ytm_liked"
    const val PLAYLISTS = "ytm_playlists"
    const val ALBUMS = "ytm_albums"
    const val ARTISTS = "ytm_artists"

    fun isYtmKind(kind: String) = kind.startsWith("ytm_")

    /** A library tab's kind for the chosen source ("liked" → [LIKED] while the source is YouTube Music). */
    fun kindFor(source: Source, kind: String): String = if (source != Source.YTM) kind else when (kind) {
        "liked" -> LIKED; "playlists" -> PLAYLISTS; "albums" -> ALBUMS; "artists" -> ARTISTS; else -> kind
    }

    /** The lists read this run (kind → rows): a list opened again shows at once and, once it is old ([YtmAges]), is read again behind it. */
    private val kept = HashMap<String, List<YtmItem>>()

    init { YtmAuth.whenGone(::forget) }

    internal fun kept(kind: String): List<YtmItem>? = synchronized(kept) { kept[kind] }

    /** [kind] asked for now. */
    internal fun load(kind: String): List<YtmItem> = YtmAges.ask(kind, { it.isNotEmpty() }) {
        val lib = Ytm.library
        when (kind) {
            LIKED -> lib.likedSongs(); PLAYLISTS -> lib.playlists(); ALBUMS -> lib.albums(); ARTISTS -> lib.artists()
            else -> emptyList()
        }.also { synchronized(kept) { kept[kind] = it } }
    }

    /** [kind] as it was read last while that is new enough ([YtmAges]), else asked for now. */
    internal fun current(kind: String, forMs: Long = YtmAges.againMs): List<YtmItem> = kept(kind)?.takeIf { YtmAges.fresh(kind, forMs) } ?: load(kind)

    /** Signed out, or another account: everything kept goes. */
    fun forget() = synchronized(kept) { kept.clear() }
}

/** The library tab's first page for YouTube Music. */
@Composable
fun YtmLibraryRoot(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
    val ctx = LocalContext.current
    val acc by YtmAuth.account.collectAsState()
    fun open(res: Int, kind: String) = m.open(Route.Listing(ctx.getString(res), kind))
    PageFrame(stringResource(R.string.tab_library), padding, avatar = { AccountButton(m) }) {
        item(key = "rows") {
            Group(null) {
                GroupRow(stringResource(R.string.lib_liked), BIcon.HEART, onClick = { open(R.string.lib_liked, YtmLibraryPages.LIKED) })
                GroupRow(stringResource(R.string.lib_playlists), BIcon.QUEUE, onClick = { open(R.string.lib_playlists, YtmLibraryPages.PLAYLISTS) })
                GroupRow(stringResource(R.string.lib_albums), BIcon.ALBUM, onClick = { open(R.string.lib_albums, YtmLibraryPages.ALBUMS) })
                GroupRow(stringResource(R.string.lib_artists), BIcon.ARTIST, onClick = { open(R.string.lib_artists, YtmLibraryPages.ARTISTS) })
            }
        }
        if (acc == null) item(key = "signin") {
            MessageCard(BIcon.PROFILE, ctx.getString(R.string.ytm_library_signin), ctx.getString(R.string.ytm_signin)) { a.signIn(Source.YTM) }
        }
    }
}

/** One YouTube Music library list (liked songs, playlists, albums, artists) in the same rows as Spotify's. */
@Composable
fun YtmListingPage(m: BrowseModel, a: BrowseActions, r: Route.Listing, padding: PaddingValues, root: Boolean = false) {
    val ctx = LocalContext.current
    val acc by YtmAuth.account.collectAsState()
    var rows by remember(r, acc) { mutableStateOf(YtmLibraryPages.kept(r.kind)) }
    var failed by remember(r, acc) { mutableStateOf(false) }
    var attempt by remember(r) { mutableStateOf(0) }
    PageEffect(r, acc, attempt, m.refresh) {
        if (acc == null) return@PageEffect
        failed = false
        val got = withContext(Dispatchers.IO) { runCatching { YtmLibraryPages.current(r.kind) } }
        whenLanded { got.onSuccess { rows = it }.onFailure { if (rows == null) failed = true } }
    }
    val items = remember(rows) { rows.orEmpty().map(Ytm::item) }
    val lost = ytmLost()
    val tracks = r.kind == YtmLibraryPages.LIKED
    fun play(i: Int, shuffle: Boolean = false) {
        val l = rows.orEmpty()
        if (l.isEmpty()) return
        if (shuffle) a.playYtm(l.shuffled(), 0) else a.playYtm(l, i)
    }
    if (tracks && acc != null && tabled()) {
        val t = rememberTrackTable(remember(items) { TableSong.of(items) })
        val songs = rows.orEmpty()
        val does = TableDoes({ order, i -> if (order == null) play(i ?: 0) else a.playYtm(order.map { songs[it] }, i ?: 0) },
            { order -> if (order == null) play(0, shuffle = true) else a.playYtm(order.map { songs[it] }.shuffled(), 0) })
        ListTable(m, a, r.title, stringResource(R.string.nav_source_ytm), BIcon.HEART_FILL, padding, t, does, { false }) {
            when {
                rows == null && !failed -> item(key = "wait") { Skeleton.TableRows(DETAIL_STANDINS, TableCols.side(pageW())) }
                lost && items.isEmpty() -> item(key = "lost") { YtmNothingCard(YtmNothing.LOST, m, a) { attempt++ } }
                failed -> item(key = "failed") { MessageCard(BIcon.INFO, ctx.getString(R.string.ytm_library_failed), ctx.getString(R.string.retry)) { attempt++ } }
                items.isEmpty() -> item(key = "empty") { Caption(stringResource(R.string.ytm_library_empty)) }
            }
        }
        return
    }
    PageFrame(r.title, padding, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null) {
        if (acc == null) {
            item(key = "signin") { MessageCard(BIcon.PROFILE, ctx.getString(R.string.ytm_library_signin), ctx.getString(R.string.ytm_signin)) { a.signIn(Source.YTM) } }
            return@PageFrame
        }
        if (tracks && items.isNotEmpty()) item(key = "buttons") {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
                PillButton(BIcon.PLAY_SMALL, stringResource(R.string.play), true, Modifier.weight(1f).height(48.dp)) { play(0) }
                Spacer(Modifier.width(12.dp))
                PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(48.dp)) { play(0, shuffle = true) }
            }
        }
        itemsIndexed(items, key = { i, it -> "$i:${it.uri}" }) { i, it ->
            if (tracks) TrackRow(it, false, { play(i) }, cols = songCols())
            else EntityRow(it, round = it.type == Ytm.TYPE_ARTIST) { m.openItem(it, a) }
        }
        when {
            rows == null && !failed -> item { Spinner(90) }
            lost && items.isEmpty() -> item { YtmNothingCard(YtmNothing.LOST, m, a) { attempt++ } }
            failed -> item { MessageCard(BIcon.INFO, ctx.getString(R.string.ytm_library_failed), ctx.getString(R.string.retry)) { attempt++ } }
            items.isEmpty() -> item { Caption(stringResource(R.string.ytm_library_empty)) }
        }
    }
}
