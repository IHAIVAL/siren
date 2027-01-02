package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
        // (what is liked and put together in the app holds the device's songs too)
        BrowseMode.LOCAL -> when (kind) { LIKED -> UnifiedPages.LIKED; PLAYLISTS -> MINE; ALBUMS -> LocalPages.ALBUMS; else -> LocalPages.ARTISTS }
        else -> YtmLibraryPages.kindFor(mode.source!!, kind)
    }

    /** The page of [kind] as the pages are now; [word]: a text of the app's by its number. */
    fun route(m: BrowseModel, kind: String, word: (Int) -> String): Route.Listing =
        Route.Listing(word(if (kind == LIKED) R.string.lib_liked else NavTabs.label(kind, m.mode)), of(m.mode, kind))

    /** The lists that Spotify alone has beside those, while its account is there: each opens as a page of songs or rows. */
    fun more(m: BrowseModel, mode: BrowseMode, word: (Int) -> String): List<Route.Listing> =
        if (mode != BrowseMode.SPOTIFY && mode != BrowseMode.UNIFIED || m.refresh < 0 || !m.loggedIn()) emptyList()
        // (what was heard lately is every source's where the pages are)
        else listOf(R.string.lib_recent to if (mode == BrowseMode.UNIFIED) UnifiedPages.RECENT else "recent", R.string.lib_shows to "shows", R.string.lib_episodes to "episodes", R.string.lib_audiobooks to "audiobooks")
            .map { (title, kind) -> Route.Listing(word(title), kind) }

    /** Which list the page [kind] shows, and whose; null: it is none of the three that stand as covers. */
    fun parse(kind: String): Pair<String, BrowseMode>? {
        for (mode in BrowseMode.entries) for (k in listOf(PLAYLISTS, ALBUMS, ARTISTS)) if (of(mode, k) == kind) return k to mode
        return null
    }
}

/** One of the user's lists. [rows] null: nothing of it is here yet. [over]: nor will be, the sign-in to YouTube Music has ended. */
internal class Kept(val rows: List<KeptItem>?, val loading: Boolean = false, val failed: Loaded.Failed? = null, val lost: Boolean = false, val signIn: Source? = null, val over: Boolean = false, val again: () -> Unit = {})

/** [shared]: a playlist of the app's own, by its id. */
internal class KeptItem(val item: BrowseItem, val line: String = item.subtitle, val marks: List<Source> = emptyList(), val shared: String? = null) {
    /** Whether it is one of [chip]'s: "" all, [UnifiedPages.SHARED], or a source's prefix. */
    fun of(chip: String) = when (chip) { "" -> true; UnifiedPages.SHARED -> shared != null; else -> marks.any { it.prefix == chip } }
}

/** What stands under [x]'s name in the column at the left (the PC's menu, the tablet's [LibraryColumn]): which of the three [kind] it is, and whose. */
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

/** [rows] as the PC's left menu lists them: those with [find] in their name, in the order they came or [byName]. */
internal fun listed(rows: List<KeptItem>, find: String, byName: Boolean): List<KeptItem> {
    val q = find.trim().lowercase()
    val l = if (q.isEmpty()) rows else rows.filter { q in it.item.title.lowercase() }
    if (!byName) return l
    val col = Collator.getInstance()
    return l.map { col.getCollationKey(it.item.title) to it }.sortedBy { it.first }.map { it.second }
}

/** What each of [rows] is known by in a list: its place's name alone, that a row keeps the keyboard and the list its place as others come and go; one may be there twice. */
internal fun keysOf(rows: List<KeptItem>): List<String> {
    val seen = HashMap<String, Int>()
    return rows.map { r -> r.item.uri.let { u -> seen.merge(u, 1, Int::plus)!!.let { n -> if (n == 1) u else "$u#$n" } } }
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
internal fun rememberKept(m: BrowseModel, kind: String, mode: BrowseMode, state: () -> LazyListState, resting: Boolean = false): Kept = when (mode) {
    BrowseMode.UNIFIED -> every(m, kind)
    BrowseMode.LOCAL -> if (kind == Keeps.PLAYLISTS) mine(m) else here(m, kind)
    BrowseMode.YTM -> ytm(m, kind)
    BrowseMode.SPOTIFY -> spotify(m, kind, state, resting)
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

/** The app's own playlists: with the device's music alone there are no others. */
@Composable
private fun mine(m: BrowseModel): Kept {
    val pls = m.playlists ?: return Kept(emptyList())
    val v by pls.version.collectAsState()
    return Kept(shown(m, remember(v) { UnifiedLibrary.playlists(pls.list(), emptyList()) { null } }))
}

@Composable
private fun here(m: BrowseModel, kind: String): Kept {
    val files = m.local ?: return Kept(emptyList())
    val st by files.state.collectAsState()
    // (a phone reads them as they are first asked for, and not before it may)
    PageEffect(Unit) { if (!st.loaded) files.load() }
    val l = remember(st.songs, kind) { LocalPages.groups(st.songs, kind == Keeps.ALBUMS).map { KeptItem(it) } }
    return Kept(l, st.permitted && !st.loaded)
}

@Composable
private fun spotify(m: BrowseModel, kind: String, state: () -> LazyListState, resting: Boolean): Kept {
    if (!m.loggedIn()) return Kept(emptyList(), signIn = Source.SPOTIFY)
    // (read once: again when home is pulled down, a playlist is made here, or someone else signs in)
    val who by m.profile.collectAsState()
    val list = rememberListing(m, kind, state, Triple(kind, m.refresh to m.made, who?.id), resting)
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
internal fun newPlaylist(m: BrowseModel) {
    if (m.mode != BrowseMode.SPOTIFY || !m.loggedIn()) {
        m.menu.portal[NEW] = { PlaylistForm(m, null, created = { m.show(Tab.LIBRARY, listOf(Route.Shared(it.id))) }) { m.menu.portal.remove(NEW) } }
        return
    }
    m.menu.portal[NEW] = {
        val name = remember { TextFieldState() }
        Sheet(NEW, stringResource(R.string.pl_create), "", null, { m.menu.portal.remove(NEW) }) { dismiss ->
            NameRow(name) {
                val n = name.text.trim().toString()
                if (n.isNotEmpty()) { dismiss(); m.ui.launch { make(m, n) } }
            }
        }
    }
}

/** A playlist of the user's own on Spotify, empty and private; it opens once it is there. */
private suspend fun make(m: BrowseModel, name: String) {
    withContext(Dispatchers.IO) { runCatching { m.spotify.change("POST", "/me/playlists", JSONObject().put("name", name).put("public", false).toString()).optString("id").also { check(it.isNotEmpty()) } } }
        .onSuccess { id ->
            m.made++
            m.menu.say(R.string.pl_created)
            m.show(Tab.LIBRARY, listOf(Route.Detail(BrowseItem("playlist", id, "spotify:playlist:$id", name))))
        }
        .onFailure { e -> m.menu.say(if ((e as? ApiError)?.code in setOf(401, 403)) R.string.pl_relogin_scope else R.string.action_failed) }
}

/** The place the playing song is from; null: nothing plays, or it says none. */
internal fun PlayerState.playsFrom(): String? = context.uri?.takeIf { track != null && it.isNotEmpty() }

/** Whether the place [uri] is the liked songs, whoever's list it is. */
internal fun likedPlace(uri: String) = uri == Keeps.LIKED || uri.endsWith(":collection") || uri == UnifiedPlaylists.URI_PREFIX + UnifiedPlaylists.LIKED_ID

/** Whether what plays is from this list. */
internal fun KeptItem.plays(from: String?): Boolean = from != null && (item.uri == from || shared != null && UnifiedPlaylists.URI_PREFIX + shared == from)

/** The cover of [x], [size] dp with corners of [corner]; an artist's is round. The services that have it stand on it where every source is shown, as on the library's page ([marked]). */
@Composable
internal fun KeptArt(x: KeptItem, kind: String, size: Int, corner: Dp, modifier: Modifier = Modifier, marked: Boolean = true) = Box(modifier) {
    val artist = kind == Keeps.ARTISTS
    Art(x.item.image, Modifier.size(size.dp), if (artist) CircleShape else RoundedCornerShape(corner), px = 160, glyph = if (artist) BIcon.ARTIST else BIcon.NOTE)
    if (marked && x.marks.isNotEmpty()) SourceMarks(x.marks, 14.dp, Modifier.align(Alignment.BottomStart).offset((-2).dp, 2.dp))
}

/** Round a cover that stands alone: it is what plays. */
internal fun Modifier.playsRing(ink: Color, corner: Dp) = drawWithContent {
    drawContent()
    val w = 2.dp.toPx()
    drawRoundRect(ink, Offset(-w * 1.5f, -w * 1.5f), Size(size.width + 3 * w, size.height + 3 * w), CornerRadius(corner.toPx()), style = Stroke(w))
}

/** The liked songs' picture: a white heart on red. */
@Composable
internal fun LikedTile(modifier: Modifier, heart: Int) =
    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFFE92D44), Color(0xFFFF7A50)))), contentAlignment = Alignment.Center) { Icon(BIcon.HEART_FILL, Color.White, Modifier.size(heart.dp)) }

private const val NEW = "new_playlist"
