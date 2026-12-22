package com.oneuibook.siren.next.browse

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.state.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * What the search field holds (the field itself is in the bottom bar, the shell's): [text] as typed, [committed] once
 * Enter or a pick sent it. Typing shows suggestions after 120ms and a light preview of the top results ([SearchPeek],
 * b83 round item 2: one search per source after a 400 ms pause, whose answer the search sent with Enter uses again);
 * the full results only for Enter or a picked suggestion (API_MIN_PLAN C6: 0.20.0 searched in full at every 420 ms
 * pause, 2–4 Spotify searches per search typed).
 */
class SearchState(private val prefs: SharedPreferences) {
    var text by mutableStateOf("")
        private set
    var committed by mutableStateOf<String?>(null)
        private set
    /** Bumped for each search to run (typing pause or Enter). */
    var run by mutableStateOf(0)
        private set

    /**
     * The source chip picked on the search page (null: none yet, so the browse source's: [SearchScope.following]); kept
     * across starts. Apart from [BrowseModel.source] (roadmap P1).
     */
    var picked by mutableStateOf(SearchScope.of(prefs.getString(SearchScope.PREF, null)))
        private set

    /** Where searches look while [browse] is the browse source. */
    fun scope(browse: Source): SearchScope = SearchScope.effective(picked, browse)

    /** A source chip tapped: searches look there from now on (what was searched is searched there at once). */
    fun pick(s: SearchScope) {
        picked = s
        prefs.edit().putString(SearchScope.PREF, s.key).apply()
    }

    fun type(q: String) { text = q; committed = null; SearchTrace.typed(q.trim().length) }
    fun submit(q: String = text) {
        text = q.trim()
        if (text.isEmpty()) { committed = null; return }
        committed = text
        SearchTrace.entered(text.length)
        pushHistory(text)
        run++
    }

    /** A result of the preview was picked: [q] goes to the recent searches, as a search sent would. */
    fun keep(q: String) { q.trim().takeIf { it.isNotEmpty() }?.let(::pushHistory) }

    fun history(): List<String> = prefs.getString("search_history", "").orEmpty().split("\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    fun clearHistory() { prefs.edit().remove("search_history").apply(); run++ }
    private fun pushHistory(q: String) {
        val h = (listOf(q.replace("\n", " ")) + history().filter { it != q }).take(10)
        prefs.edit().putString("search_history", h.joinToString("\n")).apply()
    }

    companion object {
        /** One search for every kind the page shows. */
        const val PATH = "/search?type=track,artist,album,playlist,show,episode,audiobook&limit=8&q="
        val GENRE_COLORS = listOf(0xFFFF375F to 0xFFFF9F0A, 0xFF5E5CE6 to 0xFFBF5AF2, 0xFF30B0C7 to 0xFF32D74B, 0xFFFF9F0A to 0xFFFFD60A,
            0xFF0A84FF to 0xFF64D2FF, 0xFFBF5AF2 to 0xFFFF375F, 0xFF8E8E93 to 0xFF3A3A3C, 0xFF34C759 to 0xFF30D158,
            0xFFAC8E68 to 0xFF5E4B3C, 0xFF1C1C1E to 0xFF5E5CE6, 0xFFFF6482 to 0xFFFFB3C1, 0xFF00C7BE to 0xFF0A84FF)
        /** What a genre tile searches (old ExplorePage.QUERIES). */
        val QUERIES = listOf("top hits", "k-pop", "pop", "hip hop", "r&b", "j-pop", "rock", "indie", "jazz", "classical", "ballad", "electronic")

        /** Suggested terms from the search engine's suggest feed (old SearchSuggest): up to 8 distinct. */
        fun suggest(q: String, get: (String) -> String? = ::httpGet): List<String> = runCatching {
            val hl = Locale.getDefault().language.ifEmpty { "ko" }
            val body = get("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=" +
                URLEncoder.encode(hl, "UTF-8") + "&q=" + URLEncoder.encode(q, "UTF-8")) ?: return emptyList()
            val a = JSONArray(body).optJSONArray(1) ?: return emptyList()
            (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotEmpty() }.distinct().take(8)
        }.getOrDefault(emptyList())

        private fun httpGet(url: String): String? {
            val h = URL(url).openConnection() as HttpURLConnection
            h.instanceFollowRedirects = false
            h.connectTimeout = 3500
            h.readTimeout = 4500
            return try { if (h.responseCode == 200) h.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } else null } finally { h.disconnect() }
        }
    }
}

private class Results(val tracks: List<BrowseItem>, val artists: List<BrowseItem>, val albums: List<BrowseItem>, val playlists: List<BrowseItem>,
    val shows: List<BrowseItem>, val episodes: List<BrowseItem>, val books: List<BrowseItem>) {
    val empty get() = listOf(tracks, artists, albums, playlists, shows, episodes, books).all { it.isEmpty() }
}

@Composable
fun SearchPage(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
    val ctx = LocalContext.current
    val s = m.search
    val liked by m.checks.collectAsState()
    val q = s.text.trim()
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    // typing: suggestions after 120ms; Enter or a pick searches (C6)
    LaunchedEffect(q, s.committed) {
        if (q.isEmpty() || s.committed == q) { suggestions = emptyList(); return@LaunchedEffect }
        delay(120)
        val low = q.lowercase()
        val instant = s.history().filter { it.lowercase().contains(low) }.take(3)
        suggestions = instant
        val remote = withContext(Dispatchers.IO) { SearchState.suggest(q) }
        suggestions = (instant + remote).distinct().take(7)
        if (suggestions.isNotEmpty()) SearchTrace.suggested()
    }
    val typing = q.isNotEmpty() && s.committed != q
    var shownQ by remember { mutableStateOf("") }
    // (while a new term is typed, the last results stay)
    LaunchedEffect(q, s.run) {
        if (q.isEmpty()) { shownQ = ""; return@LaunchedEffect }
        if (s.committed == q) shownQ = q
    }
    val scope = s.scope(m.source)
    PageFrame(stringResource(R.string.search), padding) {
        // (roadmap P1: where to search, apart from the browse source; the field is the bottom bar's)
        item(key = "scopes") { ScopeChips(scope) { s.pick(it) } }
        val avail = SearchAvail(local = m.local?.let { it.state.value.permitted } == true, spotify = m.loggedIn())
        val sections = SearchPlan.sections(scope, avail)
        // (b83 round item 2: while a term is typed, the suggestions as rows and the top results, Apple Music's way)
        if (typing) { peek(m, a, s, q, scope, sections, suggestions); return@PageFrame }
        // (no genre grid where Spotify isn't searched: its tiles are Spotify searches)
        if (shownQ.isEmpty()) { browse(m, s, genres = SearchPlan.genres(scope)); return@PageFrame }
        if (sections.isEmpty()) { item(key = "search:none") { Caption(ctx.getString(R.string.search_no_source)) }; return@PageFrame }
        val rows = SearchPlan.rows(scope)
        // (each source loads on its own, all at once; one that fails says so in its place and the others' results stay.
        // Its key holds the term, the search and the scope: what a former search still loads is dropped with it)
        for (src in sections) item(key = SearchPlan.key(scope, src, shownQ, s.run)) {
            Column {
                if (scope == SearchScope.ALL) SourceHead(src)
                when (src) {
                    Source.LOCAL -> if (m.local == null) Caption(ctx.getString(R.string.no_results)) else LocalPages.SearchResults(m, a, shownQ, rows)
                    Source.SPOTIFY -> SpotifySearch(m, a, shownQ, s.run, liked)
                    Source.YTM -> {
                        val alone = scope == SearchScope.YTM
                        YtmSearchResults(m, a, shownQ, rows, tabs = alone)
                        // (songs picked for a shared playlist: the term's videos, checkable; a kind's tab lists its own)
                        if (LocalSongPick.current != null && (!alone || ytmTab.value == YtmTab.ALL)) PickVideos(shownQ)
                    }
                }
            }
        }
    }
}

/** Spotify's answer for [q] (all kinds in one search, C6); a failure says why in its place. */
@Composable
private fun SpotifySearch(m: BrowseModel, a: BrowseActions, q: String, run: Int, liked: Set<String>) {
    val ctx = LocalContext.current
    // (asked again when Spotify's wait ends: here only, the other sources' results stay as they are)
    var again by remember { mutableStateOf(0) }
    val got = rememberLoaded(m.spotify, Triple(q, run, again)) {
        val o = m.spotify.get(SearchState.PATH + com.oneuibook.siren.next.spotify.SpotifyBrowse.enc(q))
        fun sub(k: String) = Items.of(o.optJSONObject(k)?.optJSONArray("items"))
        Results(sub("tracks"), sub("artists"), sub("albums"), sub("playlists"), sub("shows"), sub("episodes"), sub("audiobooks"))
    }
    when (got) {
        Loaded.Loading -> Skeleton.TrackRows(8)
        is Loaded.Failed -> {
            val wait = m.spotify.browseWaitMs()
            Caption(when (SearchPlan.problem(got.code, got.reason, m.loggedIn())) {
                SearchProblem.SIGN_IN -> ctx.getString(R.string.login_needed)
                SearchProblem.BUDGET -> ctx.getString(R.string.load_budget)
                SearchProblem.WAIT -> if (wait > 0) ctx.getString(R.string.search_rate_limited, ((wait + 999) / 1000).toInt())
                    else ctx.getString(R.string.load_failed) + " (${got.code})"
                SearchProblem.FAILED -> ctx.getString(R.string.load_failed) + if (got.code > 0) " (${got.code})" else ""
            })
            if (got.code == 429 && got.reason != "budget" && wait > 0) LaunchedEffect(Unit) { delay(wait + 500); again++ }
        }
        is Loaded.Ok -> { LaunchedEffect(Unit) { if (!got.value.empty) SearchTrace.shown(Source.SPOTIFY) }; SearchResults(m, a, got.value, liked) }
    }
}

/** The search's source chips: all, then each source that has a search (roadmap P1; YouTube Music last, integration 12-11). */
@Composable
private fun ScopeChips(on: SearchScope, pick: (SearchScope) -> Unit) {
    // (b105 item 9, card option A: one segmented track, the picked one's capsule sliding to the next; was a row of chips)
    val all = SearchScope.entries.toList()
    SegmentedPicker(all.map { stringResource(scopeName(it)) }, all.indexOf(on),
        Modifier.testTag(TAG_SCOPES).padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, top = 6.dp, bottom = 2.dp).fillMaxWidth()) { pick(all[it]) }
}

const val TAG_SCOPES = "search_scopes"

private fun scopeName(s: SearchScope): Int = when (s) {
    SearchScope.ALL -> R.string.search_all
    SearchScope.LOCAL -> R.string.nav_source_local
    SearchScope.SPOTIFY -> R.string.nav_source_spotify
    SearchScope.YTM -> R.string.nav_source_ytm
}

/** In all: whose results follow (the source's mark and name, small, as a group's label). */
@Composable
internal fun SourceHead(src: Source) {
    val look = LocalLook.current
    val (icon, name) = when (src) {
        Source.SPOTIFY -> BIcon.SPOTIFY to R.string.nav_source_spotify
        else -> BIcon.NOTE to R.string.source_local
    }
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 26.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, look.text2, Modifier.size(16.dp), size = 14f)
        BasicText(stringResource(name), Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
    }
}

@Composable
private fun SearchResults(m: BrowseModel, a: BrowseActions, r: Results, liked: Set<String>) {
    val ctx = LocalContext.current
    if (r.empty) { Caption(ctx.getString(R.string.no_results)); return }
    LaunchedEffect(r) { m.liked.check(r.tracks.map { it.id }) }
    Column {
        if (r.tracks.isNotEmpty()) {
            SectionTitle(ctx.getString(R.string.songs))
            r.tracks.forEachIndexed { i, t -> TrackRow(t, t.id in liked, { a.playUris(r.tracks.map { it.uri }, i) }) }
        }
        ResultRail(ctx.getString(R.string.artists), r.artists, m, a)
        ResultRail(ctx.getString(R.string.albums), r.albums, m, a)
        ResultRail(ctx.getString(R.string.playlists), r.playlists, m, a)
        ResultRail(ctx.getString(R.string.lib_shows), r.shows, m, a)
        if (r.episodes.isNotEmpty()) {
            SectionTitle(ctx.getString(R.string.search_episodes))
            r.episodes.take(5).forEach { e -> TrackRow(e, false, { m.openItem(e, a) }) }
        }
        ResultRail(ctx.getString(R.string.lib_audiobooks), r.books, m, a)
    }
}

@Composable
internal fun ResultRail(title: String, l: List<BrowseItem>, m: BrowseModel, a: BrowseActions) {
    if (l.isEmpty()) return
    SectionTitle(title)
    Rail(l, 120.dp, 10, key = { it.uri }) { _, it ->
        if (it.isArtist || it.type == com.oneuibook.siren.next.ytm.Ytm.TYPE_ARTIST) ArtistCard(it, 120.dp) { m.openItem(it, a) } else SquareCard(it, 120.dp) { m.openItem(it, a) }
    }
}

/** Cover with the title, its line and the song count under it (old Widgets.squareCard). */
@Composable
fun SquareCard(it: BrowseItem, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    // (b105 item 6: in a folding rail the words keep the full card's layout and are cut at its edge)
    val fold = LocalRailCard.current
    Column(Modifier.width(size).pressable(Press.ROW, onClick).then(if (fold != null) Modifier.clipToBounds() else Modifier)) {
        Art(it.image, Modifier.size(size), RoundedCornerShape(20.dp), rim = true)
        BasicText(it.title, Modifier.keepRailText(fold).fillMaxWidth().padding(top = 8.dp), style = Type.cardTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (it.subtitle.isNotEmpty()) BasicText(it.subtitle, Modifier.keepRailText(fold).padding(top = 2.dp), style = Type.cardSub.copy(color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (it.count >= 0) Row(Modifier.keepRailText(fold).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.HEADPHONES, look.text2, Modifier.size(12.dp), size = 10f)
            BasicText(ctx.getString(R.string.n_tracks, it.count), Modifier.padding(start = 3.dp), style = Type.cardSub.copy(color = look.text2))
        }
    }
}

/** Nothing typed: recent searches as chips, then the genre grid (old showBrowse). */
private fun androidx.compose.foundation.lazy.LazyListScope.browse(m: BrowseModel, s: SearchState, genres: Boolean = true) {
    val hist = s.history()
    if (hist.isNotEmpty()) item(key = "hist") {
        val look = LocalLook.current
        Row(verticalAlignment = Alignment.Bottom) {
            BasicText(stringResource(R.string.search_recent), Modifier.weight(1f).padding(start = 18.dp, top = 20.dp, end = 8.dp, bottom = 10.dp),
                style = Type.section.copy(color = look.text))
            BasicText(stringResource(R.string.search_clear), Modifier.pressable(Press.BUTTON, { s.clearHistory() }).padding(start = 16.dp, top = 18.dp, end = 18.dp, bottom = 8.dp),
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
        }
        LazyRow(contentPadding = PaddingValues(horizontal = PAGE_MARGIN.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(hist) { t -> Chip(t, false) { s.submit(t) } }
        }
    }
    if (!genres) return
    item(key = "genresHead") { SectionTitle(stringResource(R.string.browse_genres)) }
    item(key = "genres") {
        val names = LocalContext.current.resources.getStringArray(R.array.genres)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            val cols = (maxWidth.value / 200f).toInt().coerceIn(2, 4)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                (1 until names.size).chunked(cols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { i -> GenreTile(m, names[i], i, Modifier.weight(1f)) { s.submit(SearchState.QUERIES[i]) } }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** A genre's colours, its name at the bottom left and, tilted into the corner, a cover from that genre (user 12-02). */
@Composable
private fun GenreTile(m: BrowseModel, label: String, i: Int, modifier: Modifier, onClick: () -> Unit) {
    val (c1, c2) = SearchState.GENRE_COLORS[i % SearchState.GENRE_COLORS.size]
    val shape = RoundedCornerShape(12.dp)
    val art = if (i < ExploreRows.GENRE_QUERY.size && m.loggedIn())
        (rememberLoaded(m.spotify, "genre$i") { Items.of(m.spotify.search("track", ExploreRows.GENRE_QUERY[i])).firstNotNullOfOrNull { it.image } } as? Loaded.Ok)?.value
    else null
    Box(modifier.height(96.dp).pressable(Press.BUTTON, onClick).background(Brush.linearGradient(listOf(Color(c1), Color(c2))), shape)
        .clip(shape)) {
        if (art != null) Art(art, Modifier.align(Alignment.BottomEnd).offset(x = 10.dp, y = 8.dp).size(72.dp).rotate(25f).shadow(4.dp, RoundedCornerShape(6.dp)),
            RoundedCornerShape(6.dp), px = 160)
        BasicText(label, Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 68.dp, bottom = 12.dp),
            style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, shadow = Shadow(Color(0x40000000), Offset(0f, 3f), 12f)))
    }
}

