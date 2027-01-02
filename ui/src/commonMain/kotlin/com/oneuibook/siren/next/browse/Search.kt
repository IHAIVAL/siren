package com.oneuibook.siren.next.browse

import androidx.compose.foundation.text.input.TextFieldState
import com.oneuibook.siren.next.core.CoreNet
import com.oneuibook.siren.next.core.wire
import android.content.SharedPreferences
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import com.oneuibook.siren.next.ui.put
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.computedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.state.Source
import java.util.Locale

/**
 * What the search field holds (the field itself is in the bottom bar, the shell's): [field] with the letters, the caret
 * and what the keyboard is still putting together; [text] its letters, [committed] once
 * Enter or a pick sent it. Typing shows suggestions after 120ms and a light preview of the top results ([SearchPeek],
 * b83 round item 2: one search per source after a 400 ms pause, whose answer the search sent with Enter uses again);
 * the full results only for Enter or a picked suggestion (API_MIN_PLAN C6: 0.20.0 searched in full at every 420 ms
 * pause, 2–4 Spotify searches per search typed).
 */
class SearchState(private val prefs: SharedPreferences) {
    /**
     * The field's own state. The app reads it, and writes into it only a text that differs ([put]): a write while the
     * keyboard puts a 한글 or かな letter together would break the letter off or put it in twice.
     */
    val field = TextFieldState()
    /** (told apart from [field]'s caret, which moves without a letter changing) */
    val text: String by computedStateOf { field.text.toString() }
    /**
     * The field is written in, or is to be as soon as it is there: search was opened by a touch, or the window turned into
     * one whose field stands elsewhere. Whatever else brings the field back (Back from a page, the player shut) leaves the
     * keyboard away. Read as the field comes, by nothing that is drawn.
     */
    internal var writing = false
    /** The last [text] that was taken in ([typed]). */
    private var taken = ""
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

    /** Where searches look while [mode] is what the pages show. */
    fun scope(mode: BrowseMode): SearchScope = mode.source?.let(::scope) ?: picked ?: SearchScope.ALL
    fun scope(browse: Source): SearchScope = SearchScope.effective(picked, browse)

    /** A source chip tapped: searches look there from now on (what was searched is searched there at once). */
    fun pick(s: SearchScope) {
        picked = s
        prefs.edit().putString(SearchScope.PREF, s.key).apply()
    }

    /** The settings were put in from outside (a backup): read again. */
    fun again() { picked = SearchScope.of(prefs.getString(SearchScope.PREF, null)) }

    /** 통합 was entered (3.16.0): searches start at every source, not at the one picked while the pages were one source's. */
    fun startAll() {
        if (picked == SearchScope.ALL) return
        picked = null
        prefs.edit().remove(SearchScope.PREF).apply()
    }

    /** The kind picked among the chips; null: every kind, the top result first. Gone with the term. */
    var kind by mutableStateOf<SearchKind?>(null)
    /** The sources' menu is open; where its chip is in the window. */
    var choosing by mutableStateOf(false)
    internal var chipAt by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    /** What the sources have answered: here and not in the page, so a page opened from a result comes back to the same rows. */
    internal val answers = SearchAnswers()

    /** Back on the search page: the sources' menu closes, then the picked kind goes; false: neither was there. */
    fun back(): Boolean = when {
        choosing -> { choosing = false; true }
        kind != null -> { kind = null; true }
        else -> false
    }

    /** The search sent last, told from an earlier one of the same term. */
    internal val searched: String get() = "$run:$committed"

    /** A term is in the field that was not sent. */
    val typing: Boolean get() = text.trim().let { it.isNotEmpty() && it != committed }

    /** [q] put into the field from outside it, as if typed. */
    fun type(q: String) { field.put(q); take(q) }

    /** The person changed the field's letters. */
    internal fun typed() { if (text != taken) take(text) }

    private fun take(q: String) {
        taken = q; committed = null; choosing = false
        if (q.isBlank()) { kind = null; answers.forget() }
        SearchTrace.typed(q.trim().length)
    }

    fun submit(q: String = text) {
        val t = q.trim()
        // (Enter on the field's own letters: a space at an end of them stays, nothing is written)
        if (t != text.trim()) field.put(t)
        taken = text; choosing = false
        if (t.isEmpty()) { committed = null; return }
        committed = t
        writing = false
        SearchTrace.entered(t.length)
        pushHistory(t)
        run++
    }

    /** A result of the preview was picked: [q] goes to the recent searches, as a search sent would. */
    fun keep(q: String) { q.trim().takeIf { it.isNotEmpty() }?.let(::pushHistory) }

    fun history(): List<String> = prefs.getString("search_history", "").orEmpty().split("\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    fun clearHistory() { prefs.edit().remove("search_history").apply(); run++ }
    /** One recent term taken off the list. */
    fun forget(q: String) { prefs.edit().putString("search_history", history().filter { it != q }.joinToString("\n")).apply(); run++ }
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

        /** Suggested terms from the search engine's suggest feed (old SearchSuggest): up to 8 distinct. [get]: a test's answer. */
        fun suggest(q: String, get: ((String) -> String?)? = null): List<String> =
            CoreNet.pictures(get?.let { g -> { url -> g(url)?.toByteArray() } }).suggest(q.wire(), Locale.getDefault().language.ifEmpty { "ko" }.wire())
    }
}

/**
 * The search page (redesign S2, user 12-22 "검색중에만 한 목록. 완료후에는 큰 카드", card "B · 가로 선반"): the field is the
 * bottom bar's; here one row of filters (where to look, which kind), then by what is typed ([SearchUi]) the recent
 * terms and the genres, one list, or the top result's large card with the songs and the shelves under it. The rows are
 * the list's own items, so only what is on the screen is made (R9).
 */
@Composable
fun SearchPage(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
    val s = m.search
    val liked = m.checks.collectAsState()
    val scope = s.scope(m.mode)
    val got = s.answers
    remember(scope) { got.scoped(scope) }
    val device = m.local?.state?.collectAsState()
    val ytmIn = com.oneuibook.siren.next.ytm.YtmAuth.account.collectAsState().value != null
    val sections: () -> List<Source> = { SearchPlan.sections(scope, SearchAvail(local = device?.value?.permitted == true, spotify = m.loggedIn(), ytm = ytmIn)) }
    SearchLoads(m, s, scope, sections)
    val win = rememberWin()
    val cols = byPageW { SearchParts.cols(it.takeIf { w -> w > 0f } ?: win.w) }
    val tiles = byPageW { Genres.cols(it.takeIf { w -> w > 0f } ?: win.w) }
    val picking = LocalSongPick.current != null
    // (read by the list and not by the page's frame: a letter typed composes neither the frame nor the bar, R10)
    val ui by remember(s, scope, cols, picking, ytmIn) {
        computedStateOf {
            val q = s.text.trim()
            val ask = SearchAsk(q, sent = q.isNotEmpty() && !s.typing, scope, SearchPlan.order(sections(), got.ytmFirst == s.searched), s.kind, picking, cols)
            SearchUi.of(ask, got.terms, ytmIn, got.kindList, got.liked) { got.of(it).value }
        }
    }
    // (not remembered by [a]: what the tapped rows say would go whenever the screen around the page is composed again)
    if (AuMock.on) remember(s) { AuMock.page.value = s to { ui }; 0 }
    val taps = remember(s) { mutableStateOf(SearchTaps(m, a, s)) }
    val state = rememberLazyListState()
    // another term, scope, kind or shape starts at the top; a page opened from here comes back to where it was
    var top by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state, taps) {
        snapshotFlow { ui.let { "${it.ask.scope.key} ${it.view} ${it.kind} ${it.ask.q}" } }.collect { k ->
            if (k != top) { if (top.isNotEmpty()) { state.requestScrollToItem(0); taps.value = SearchTaps(m, a, s) }; top = k }
        }
    }
    // (the songs alone, where there is room for a table: composed anew as they come, not as letters do)
    val room = tabled()
    val found by remember(room) { computedStateOf { if (room) ui.takeIf { it.view == SearchUi.View.RESULTS && it.kind == SearchKind.SONGS }?.rows?.takeIf { it.isNotEmpty() } else null } }
    val table = found?.let { SearchParts.table(m, a, it, taps.value, liked, state) }
    Box(Modifier.fillMaxSize()) {
        PageFrame(stringResource(R.string.search), padding, state = state, titleStart = TITLE_START.dp) page@{
            val u = ui
            val t = taps.value
            if (table != null && u.view == SearchUi.View.RESULTS) {
                table.t.count(this, before = 1) { if (!AuMock.on) item(key = "filters") { SearchParts.Filters(s, u) }; with(SearchParts) { results(u, s, t, m, a, liked, table) } }
                return@page
            }
            if (!AuMock.on) item(key = "filters") { SearchParts.Filters(s, u) }
            when (u.view) {
                // (no genres where Spotify isn't searched: its tiles are Spotify searches)
                SearchUi.View.EMPTY -> { browse(s, m.genreCovers.takeIf { SearchPlan.genres(scope) }, cols, tiles); SearchPlan.begin(scope, u.ask.from).forEach { b -> item(key = "begin:" + b.name) { SearchBegins.Row(m, a, b) } } }
                SearchUi.View.NO_SOURCE -> item(key = "none") { Caption(stringResource(R.string.search_no_source)) }
                SearchUi.View.LIST -> with(SearchParts) { list(u, s, t, liked) }
                SearchUi.View.RESULTS -> with(SearchParts) { results(u, s, t, m, a, liked) }
            }
        }
        SourceMenu(s, scope)
    }
    DisposableEffect(s) { onDispose { s.choosing = false } }
}

internal fun scopeName(s: SearchScope): Int = when (s) {
    SearchScope.ALL -> R.string.search_all
    SearchScope.LOCAL -> R.string.source_local
    SearchScope.SPOTIFY -> R.string.nav_source_spotify
    SearchScope.YTM -> R.string.nav_source_ytm
}

/** Cover with the title, its line and the song count under it (old Widgets.squareCard). */
@Composable
fun SquareCard(it: BrowseItem, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    // (b105 item 6: in a folding rail the words keep the full card's layout and are cut at its edge)
    val fold = LocalRailCard.current
    val tile = rememberTile(it, 20.dp)
    Column(Modifier.width(size).pressable(Press.ROW, tile.tap(onClick), onLong = cardMenu(it)).then(if (fold != null) Modifier.clipToBounds() else Modifier)) {
        Art(it.image, Modifier.size(size).tile(tile), RoundedCornerShape(20.dp), rim = true)
        BasicText(it.title, Modifier.keepRailText(fold).fillMaxWidth().padding(top = 8.dp), style = Type.cardTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val line = cardLine(it)
        if (line.isNotEmpty()) BasicText(line, Modifier.keepRailText(fold).padding(top = 2.dp), style = Type.cardSub.copy(color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (it.count >= 0) Row(Modifier.keepRailText(fold).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.HEADPHONES, look.text2, Modifier.size(12.dp), size = 10f)
            BasicText(ctx.getString(R.string.n_tracks, it.count), Modifier.padding(start = 3.dp), style = Type.cardSub.copy(color = look.text2))
        }
    }
}

/** Nothing typed: the recent terms as rows, each with its own ✕, then the genres. */
private fun androidx.compose.foundation.lazy.LazyListScope.browse(s: SearchState, genres: GenreCovers?, cols: Int, tiles: Int) {
    s.run // (the list is cleared, or one is taken off it: read again)
    // (a phone: the newest few, so the genres are on the first screen too; the older ones come up as those go)
    val hist = s.history().take(if (cols > 1) 10 else RECENTS)
    if (hist.isNotEmpty()) item(key = "hist") {
        val look = LocalLook.current
        Row(verticalAlignment = Alignment.Bottom) {
            BasicText(stringResource(R.string.search_recent), Modifier.weight(1f).padding(start = 22.dp, top = 22.dp, end = 8.dp, bottom = 10.dp),
                style = Type.section.copy(color = look.text))
            BasicText(stringResource(R.string.search_clear_all), Modifier.pressable(Press.BUTTON, { s.clearHistory() }).padding(start = 16.dp, top = 18.dp, end = 22.dp, bottom = 12.dp),
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
        }
    }
    val rows = if (cols > 1) (hist.size + 1) / 2 else hist.size
    items(rows, key = { "recent:" + hist[it] }) { i ->
        if (cols == 1) SearchParts.Term(hist[i], BIcon.CLOCK, { s.forget(hist[i]) }) { s.submit(hist[i]) }
        else Row {
            for (j in listOf(i, i + rows)) Box(Modifier.weight(1f)) { hist.getOrNull(j)?.let { t -> SearchParts.Term(t, BIcon.CLOCK, { s.forget(t) }) { s.submit(t) } } }
        }
    }
    if (genres == null) return
    item(key = "genresHead") { SectionTitle(stringResource(R.string.browse_genres)) }
    // (user 12-22 "여기 왜 한줄이지": rows that fill the page, not the one sideways row they were in 3.8.1)
    items((1 until SearchState.QUERIES.size).chunked(tiles), key = { "genres:" + it[0] }) { row ->
        val names = LocalContext.current.resources.getStringArray(R.array.genres)
        val covers by genres.shown.collectAsState()
        Row(Modifier.testTag(TAG_GENRES).padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, bottom = Genres.GAP.dp), horizontalArrangement = Arrangement.spacedBy(Genres.GAP.dp)) {
            for (i in row) GenreTile(names[i], i, covers[i], Modifier.weight(1f)) { s.submit(SearchState.QUERIES[i]) }
            repeat(tiles - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The genres' grid: two beside each other on a phone, on a wider page as many as stay about that wide. */
internal object Genres {
    const val GAP = 10
    /** A tile's width with two on a phone. */
    private const val TILE = 180f

    fun cols(pageW: Float): Int = maxOf(2, ((pageW - PAGE_MARGIN * 2 + GAP) / (TILE + GAP)).roundToInt())
}

/** The big title's letters stand about 1.3dp further in from its start than a section heading's do from its own (22dp). */
private const val TITLE_START = 20.7f

const val TAG_GENRES = "search_genres"
private const val RECENTS = 6

/** A genre's colours, its name at the bottom left and, tilted into the corner beside it, a cover from that genre (user 12-02). */
@Composable
private fun GenreTile(label: String, i: Int, cover: String?, modifier: Modifier, onClick: () -> Unit) {
    val (c1, c2) = SearchState.GENRE_COLORS[i % SearchState.GENRE_COLORS.size]
    val shape = RoundedCornerShape(12.dp)
    // (where the name ends, from the tile's left)
    var nameEnd by remember { mutableFloatStateOf(0f) }
    Box(modifier.height(84.dp).pressable(Press.BUTTON, onClick).background(Brush.linearGradient(listOf(Color(c1), Color(c2))), shape).clip(shape)) {
        GenreCover(cover, Modifier.matchParentSize()) { nameEnd }
        BasicText(label, Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 10.dp, bottom = 12.dp).onPlaced { nameEnd = it.boundsInParent().right },
            style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, shadow = Shadow(Color(0x40000000), Offset(0f, 3f), 12f)),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The cover in its tile: nothing until its picture is there, then faded in; clear of the name, which ends at [nameEnd]. */
@Composable
internal fun GenreCover(url: String?, modifier: Modifier, nameEnd: () -> Float) {
    val img = rememberPicture(url, 320)
    val seen = remember { Animatable(if (img != null) 1f else 0f) }
    LaunchedEffect(img != null) { if (img != null) seen.animateTo(1f, tween(250)) }
    if (img == null) return
    Box(modifier.graphicsLayer { alpha = seen.value }.drawWithContent {
        // (a long name reaches the cover's lowest corner, 74dp from the tile's right: the cover gives way to the tile's colour there)
        val from = nameEnd()
        if (from <= size.width - 74.dp.toPx()) { drawContent(); return@drawWithContent }
        val canvas = drawContext.canvas
        canvas.saveLayer(Rect(Offset.Zero, size), Paint())
        drawContent()
        drawRect(Brush.horizontalGradient(listOf(Color(0x26000000), Color.Black), startX = from + 2.dp.toPx(), endX = from + 22.dp.toPx()), blendMode = BlendMode.DstIn)
        canvas.restore()
    }) {
        val shape = RoundedCornerShape(6.dp)
        Image(img, null, Modifier.align(Alignment.BottomEnd).offset(x = 10.dp, y = 8.dp).size(72.dp)
            .graphicsLayer { rotationZ = 25f; shadowElevation = 4.dp.toPx(); this.shape = shape; clip = true }, contentScale = ContentScale.Crop)
    }
}


/** MOCK of 01-02, never merge: the filters are handed to the bottom bar's box. */
object AuMock {
    val on = System.getenv("AU") != null
    val page = androidx.compose.runtime.mutableStateOf<Pair<SearchState, () -> SearchUi>?>(null)
    val tick = androidx.compose.runtime.mutableIntStateOf(0)
    const val ROW = 50f
    @Composable fun Row() { page.value?.let { (s, u) -> SearchParts.Filters(s, u()) } }
}
