package com.oneuibook.siren.next.desktop.screens.library

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.LibraryRow
import com.oneuibook.siren.next.browse.Loaded
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.NameRow
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.PlaylistForm
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Sheet
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedLibrary
import com.oneuibook.siren.next.browse.UnifiedPages
import com.oneuibook.siren.next.browse.YtmLibraryPages
import com.oneuibook.siren.next.browse.ytmLost
import com.oneuibook.siren.next.browse.rememberListing
import com.oneuibook.siren.next.browse.rememberSourceLists
import com.oneuibook.siren.next.browse.sharedLine
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** What of the user's own there are lists of, and the pages of them in each mode. */
internal object Keeps {
    const val LIKED = "liked"
    const val PLAYLISTS = "playlists"
    const val ALBUMS = "albums"
    const val ARTISTS = "artists"
    private const val MINE = LocalPages.KIND + PLAYLISTS

    /** The [Route.Listing] kind of [kind] while the pages show [mode]. */
    fun of(mode: BrowseMode, kind: String): String = when (mode) {
        BrowseMode.UNIFIED -> UnifiedPages.KIND + kind
        // (what is liked and put together in the app holds this PC's songs too)
        BrowseMode.LOCAL -> when (kind) { LIKED -> UnifiedPages.LIKED; PLAYLISTS -> MINE; ALBUMS -> LocalPages.ALBUMS; else -> LocalPages.ARTISTS }
        else -> YtmLibraryPages.kindFor(mode.source!!, kind)
    }

    fun route(app: PcApp, kind: String): Route.Listing {
        val mode = app.browse.mode
        return Route.Listing(app.getString(if (kind == LIKED) R.string.lib_liked else NavTabs.label(kind, mode)), of(mode, kind))
    }

    /** The lists that Spotify alone has beside those, while its account is there: each opens as a page of songs or rows. */
    fun more(app: PcApp, mode: BrowseMode): List<Route.Listing> =
        if (mode != BrowseMode.SPOTIFY && mode != BrowseMode.UNIFIED || app.browse.refresh < 0 || !app.browse.loggedIn()) emptyList()
        // (what was heard lately is every source's where the pages are)
        else listOf(R.string.lib_recent to if (mode == BrowseMode.UNIFIED) UnifiedPages.RECENT else "recent", R.string.lib_shows to "shows", R.string.lib_episodes to "episodes", R.string.lib_audiobooks to "audiobooks")
            .map { (title, kind) -> Route.Listing(app.getString(title), kind) }

    /** Which list the page [kind] shows, and whose; null: it is none of the three that stand as covers. */
    fun parse(kind: String): Pair<String, BrowseMode>? {
        for (mode in BrowseMode.entries) for (k in listOf(PLAYLISTS, ALBUMS, ARTISTS)) if (of(mode, k) == kind) return k to mode
        return null
    }

    fun open(app: PcApp, kind: String) { app.shell.leave(); app.browse.show(Tab.LIBRARY, listOf(route(app, kind))) }
}

/** One of the user's lists. [rows] null: nothing of it is here yet. [over]: nor will be, the sign-in to YouTube Music has ended. */
internal class Kept(val rows: List<KeptItem>?, val loading: Boolean = false, val failed: Loaded.Failed? = null, val lost: Boolean = false, val signIn: Source? = null, val over: Boolean = false, val again: () -> Unit = {})

/** [shared]: a playlist of the app's own, by its id. */
internal class KeptItem(val item: BrowseItem, val line: String = item.subtitle, val marks: List<Source> = emptyList(), val shared: String? = null) {
    /** Whether it is one of [chip]'s: "" all, [UnifiedPages.SHARED], or a source's prefix. */
    fun of(chip: String) = when (chip) { "" -> true; UnifiedPages.SHARED -> shared != null; else -> marks.any { it.prefix == chip } }
}

/** What stands under [x]'s name in the left menu: which of the three [kind] it is, and whose. */
@Composable
internal fun underName(x: KeptItem, kind: String): String {
    if (x.shared != null) return x.line
    val it = x.item
    val word = stringResource(when (kind) { Keeps.ALBUMS -> R.string.search_kind_album; Keeps.ARTISTS -> R.string.sort_artist; else -> R.string.search_kind_playlist })
    val whose = when {
        kind == Keeps.ARTISTS -> ""
        // (its own line begins with the same word, in the account's language: "앨범 • 아이유 • 2021")
        UnifiedLibrary.sourceOf(it) == Source.YTM -> it.subtitle.split('•', '·').map { p -> p.trim() }.filter { p -> p.isNotEmpty() && !p.matches(YEAR) }.let { l -> if (l.size > 1) l.drop(1) else l }.joinToString(" · ")
        kind == Keeps.PLAYLISTS -> it.ownerName.ifEmpty { it.subtitle }
        else -> it.subtitle
    }
    return if (whose.isEmpty()) word else "$word · $whose"
}
private val YEAR = Regex("\\d{4}")

/** [rows] as the left menu lists them: those with [find] in their name, in the order they came or [byName]. */
internal fun listed(rows: List<KeptItem>, find: String, byName: Boolean): List<KeptItem> {
    val q = find.trim().lowercase()
    val l = if (q.isEmpty()) rows else rows.filter { q in it.item.title.lowercase() }
    if (!byName) return l
    val col = Collator.getInstance()
    return l.map { col.getCollationKey(it.item.title) to it }.sortedBy { it.first }.map { it.second }
}

/** How many songs the user likes, where it is known without asking. */
@Composable
internal fun likedCount(m: BrowseModel, mode: BrowseMode): Int? = when (mode) {
    BrowseMode.UNIFIED, BrowseMode.LOCAL -> m.shown.likes?.size
    BrowseMode.SPOTIFY -> { val whole by m.liked.whole.collectAsState(); val ids by m.liked.ids.collectAsState(); ids.size.takeIf { whole && m.loggedIn() } }
    BrowseMode.YTM -> null
}

/** The user's playlists, albums or artists as [mode] has them; more is read as [state] nears its end, but not while it is [resting]. */
@Composable
internal fun rememberKept(app: PcApp, kind: String, mode: BrowseMode, state: LazyListState, resting: Boolean = false): Kept = when (mode) {
    BrowseMode.UNIFIED -> every(app.browse, kind)
    BrowseMode.LOCAL -> if (kind == Keeps.PLAYLISTS) mine(app.browse) else here(app, kind)
    BrowseMode.YTM -> ytm(app.browse, kind)
    BrowseMode.SPOTIFY -> spotify(app, kind, state, resting)
}

@Composable
private fun shown(m: BrowseModel, rows: List<LibraryRow>): List<KeptItem> = rows.map { r ->
    if (r.shared != null) KeptItem(r.item, sharedLine(m, r).subtitle, shared = r.shared) else KeptItem(r.item, marks = r.sources)
}

@Composable
private fun every(m: BrowseModel, kind: String): Kept {
    val list = rememberSourceLists(m, UnifiedPages.kindOf(UnifiedPages.KIND + kind))
    return Kept(list.rows?.let { shown(m, it) }, list.loading.isNotEmpty(), list.failed.values.firstOrNull()) { list.attempt++ }
}

/** The app's own playlists: with this PC's music alone there are no others. */
@Composable
private fun mine(m: BrowseModel): Kept {
    val pls = m.playlists ?: return Kept(emptyList())
    val v by pls.version.collectAsState()
    return Kept(shown(m, remember(v) { UnifiedLibrary.playlists(pls.list(), emptyList()) { null } }))
}

@Composable
private fun here(app: PcApp, kind: String): Kept {
    val st by app.folders.state.collectAsState()
    val l = remember(st.songs, kind) { LocalPages.groups(st.songs, kind == Keeps.ALBUMS).map { KeptItem(it) } }
    return Kept(l, !st.loaded)
}

@Composable
private fun spotify(app: PcApp, kind: String, state: LazyListState, resting: Boolean): Kept {
    val m = app.browse
    if (!m.loggedIn()) return Kept(emptyList(), signIn = Source.SPOTIFY)
    // (read once: again when home is pulled down, a playlist is made here, or someone else signs in)
    val who by m.profile.collectAsState()
    val list = rememberListing(m, kind, state, Triple(kind, m.refresh to app.shell.made, who?.id), resting)
    val n = list.all.size
    val rows = remember(list, n) { list.all.map { KeptItem(it) } }
    return Kept(rows.takeIf { n > 0 || list.whole }, list.loading, list.failed) { list.attempt++ }
}

/** YouTube Music's, as the phone's library page reads them ([YtmLibraryPages]). */
@Composable
private fun ytm(m: BrowseModel, kind: String): Kept {
    val account by YtmAuth.account.collectAsState()
    if (account == null) return Kept(emptyList(), signIn = Source.YTM)
    val of = YtmLibraryPages.kindFor(Source.YTM, kind)
    var rows by remember(of) { mutableStateOf(YtmLibraryPages.kept(of)) }
    var failed by remember(of) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(of, attempt, m.refresh) {
        failed = false
        withContext(Dispatchers.IO) { runCatching { YtmLibraryPages.load(of) } }.onSuccess { rows = it }.onFailure { failed = rows == null }
    }
    val l = remember(rows) { rows?.map { KeptItem(Ytm.item(it)) } }
    val over = ytmLost() && l.isNullOrEmpty() && (failed || rows != null)
    return Kept(l, rows == null && !failed, lost = failed, over = over) { attempt++ }
}

/** ＋ makes a playlist where the pages' music is from: Spotify's own, or one of the app's that takes every source's songs. */
internal fun newPlaylist(app: PcApp) {
    val m = app.browse
    if (m.mode != BrowseMode.SPOTIFY || !m.loggedIn()) {
        m.menu.portal[NEW] = { PlaylistForm(m, null, created = { m.show(Tab.LIBRARY, listOf(Route.Shared(it.id))) }) { m.menu.portal.remove(NEW) } }
        return
    }
    m.menu.portal[NEW] = {
        val name = remember { TextFieldState() }
        Sheet(NEW, stringResource(R.string.pl_create), "", null, { m.menu.portal.remove(NEW) }) { dismiss ->
            NameRow(name) {
                val n = name.text.trim().toString()
                if (n.isNotEmpty()) { dismiss(); app.io.execute { make(app, n) } }
            }
        }
    }
}

/** A playlist of the user's own on Spotify, empty and private; it opens once it is there. */
private fun make(app: PcApp, name: String) {
    val m = app.browse
    runCatching { m.spotify.change("POST", "/me/playlists", JSONObject().put("name", name).put("public", false).toString()).optString("id").also { check(it.isNotEmpty()) } }
        .onSuccess { id -> app.main.post {
            app.shell.made++
            m.menu.say(R.string.pl_created)
            m.show(Tab.LIBRARY, listOf(Route.Detail(BrowseItem("playlist", id, "spotify:playlist:$id", name))))
        } }
        .onFailure { e -> m.menu.say(if ((e as? ApiError)?.code in setOf(401, 403)) R.string.pl_relogin_scope else R.string.action_failed) }
}

private const val NEW = "pc_new_playlist"
