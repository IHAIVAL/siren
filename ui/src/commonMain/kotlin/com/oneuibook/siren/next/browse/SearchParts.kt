package com.oneuibook.siren.next.browse

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.alpha
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ytm.YtmFallback
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.tap
import kotlin.math.roundToInt

const val TAG_SCOPES = "search_scopes"
const val TAG_SCOPE_MENU = "search_scope_menu"
const val TAG_TOP_CARD = "search_top_card"
const val TAG_SEARCH_FAILED = "search_failed"
const val TAG_SEARCH_OFFLINE = "search_offline"

/** The search page's pieces and how they stand by the page's width ([SearchPage] picks which). */
internal object SearchParts {
    private const val KEPT_ALPHA = 0.45f

    /** One column; from 600dp the songs beside the terms or the card; from 1000dp two columns of songs there. */
    fun cols(pageW: Float): Int = if (pageW >= 1000f) 3 else if (pageW >= 600f) 2 else 1

    // ---- the filters

    /** Where to look (a chip that opens [SourceMenu]), then the kinds. */
    @Composable
    fun Filters(s: SearchState, u: SearchUi) {
        val look = LocalLook.current
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, top = 4.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.testTag(TAG_SCOPES).onGloballyPositioned { s.chipAt = it.boundsInWindow() }
                .pressable(Press.BUTTON, { s.choosing = !s.choosing }, stringResource(R.string.search_where))
                .background(look.chip, SquircleShape).border(0.8.dp, if (look.dark) Color(0x29FFFFFF) else Color(0x1A000000), SquircleShape)
                .padding(start = 10.dp, end = 8.dp, top = 6.5.dp, bottom = 6.5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (u.ask.from.isNotEmpty()) { SourceMarks(SearchMerge.SHOWN.filter { it in u.ask.from }, 17.dp); Spacer(Modifier.width(6.dp)) }
                BasicText(stringResource(scopeName(u.ask.scope)), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = look.text))
                Icon(BIcon.CHEVRON, look.text2, Modifier.padding(start = 2.dp).size(16.dp).rotate(90f), size = 12f)
            }
            if (u.kinds.isNotEmpty()) Box(Modifier.size(1.dp, 22.dp).background(look.separator))
            for (k in u.kinds) Chip(stringResource(kindName(k)), u.kind == k) { s.kind = if (s.kind == k) null else k }
        }
    }

    internal fun kindName(k: SearchKind): Int = when (k) {
        SearchKind.SONGS -> R.string.songs
        SearchKind.ALBUMS -> R.string.albums
        SearchKind.ARTISTS -> R.string.artists
        SearchKind.PLAYLISTS -> R.string.playlists
        SearchKind.VIDEOS -> R.string.ytm_videos
    }

    // ---- while typing: one list

    fun LazyListScope.list(u: SearchUi, s: SearchState, t: SearchTaps, liked: State<Set<String>>) {
        @Composable fun terms(from: Int, n: Int) = u.terms.drop(from).take(n).forEach { q -> Term(q) { s.submit(q) } }
        @Composable fun top() { u.top?.let { HitRow(it, u, t, liked.value, big = true) } ?: if (u.topBone) Skeleton.TopRow() else Unit }
        if (u.ask.cols == 1) {
            items(u.terms.size, key = { "term:$it" }) { i -> Column(if (i == 0) Modifier.testTag(TAG_PEEK).padding(top = 4.dp) else Modifier) { terms(i, 1) } }
            items(u.liked, key = { "liked:" + it.key }) { HitRow(it, u, t, liked.value) }
            if (u.top != null || u.topBone) item(key = "top") { top() }
            items(u.songs, key = { "song:" + it.key }) { HitRow(it, u, t, liked.value) }
        } else {
            // (the terms and the top result beside the songs and the rows after them, so both stand over the keyboard)
            item(key = "head") {
                Row(Modifier.testTag(TAG_PEEK).padding(top = 4.dp)) {
                    Column(Modifier.weight(1f)) { terms(0, SearchPeek.SUGGESTIONS); if (u.top != null || u.topBone) top() }
                    Column(Modifier.weight(1f)) { (u.liked + u.songs + if (u.kind == null) u.rows else emptyList()).forEach { HitRow(it, u, t, liked.value) } }
                }
            }
        }
        if (u.ask.cols == 1 || u.kind != null) rows("row", u.rows, u, t, liked)
        if (u.songBones > 0) item(key = "bones") { Skeleton.TrackRows(u.songBones) }
    }

    /** Rows down the page, two beside each other where it is wide. */
    private fun LazyListScope.rows(name: String, l: List<Hit>, u: SearchUi, t: SearchTaps, liked: State<Set<String>>) {
        if (u.ask.cols == 1) items(l, key = { name + ":" + it.key }) { HitRow(it, u, t, liked.value) }
        else items(l.chunked(2), key = { name + ":" + it[0].key }) { two ->
            Row { for (i in 0..1) Box(Modifier.weight(1f)) { two.getOrNull(i)?.let { HitRow(it, u, t, liked.value) } } }
        }
    }

    // ---- a search sent: the top result's card, four songs, the shelves

    fun LazyListScope.results(u: SearchUi, s: SearchState, t: SearchTaps, m: BrowseModel, a: BrowseActions, liked: State<Set<String>>,
                              /** The songs' table, where "노래" is picked and the page has room for one. */
                              table: TableUse? = null) {
        if (u.nothing) { item(key = "nothing") { Caption(stringResource(R.string.no_results)); if (u.signIn) SignIn() }; return }
        if (u.kind != null) {
            item(key = "gap") { Spacer(Modifier.height(8.dp)) }
            if (table != null && u.kind == SearchKind.SONGS) songs(table) else rows("row", u.rows, u, t, liked)
            if (u.songBones > 0) item(key = "bones") { if (table != null) Skeleton.TableRows(u.songBones, table.cols.side) else Skeleton.TrackRows(u.songBones) }
            failed(u, t, late = false)
            failed(u, t, late = true)
            return
        }
        if (u.liked.isNotEmpty()) {
            item(key = "likedHead") { SectionTitle(stringResource(R.string.lib_liked)) }
            rows("liked", u.liked, u, t, liked)
        }
        val card = u.top != null || u.topBone
        val cols = u.ask.cols
        @Composable fun Card(mod: Modifier) { u.top?.let { TopCard(it, t, mod) } ?: Skeleton.TopCard(mod) }
        @Composable fun more() = ShowAll(stringResource(R.string.search_all_songs)) { s.kind = SearchKind.SONGS }
        when {
            !card -> {
                item(key = "gap") { Spacer(Modifier.height(8.dp)) }
                rows("song", u.songs, u, t, liked)
            }
            cols == 1 -> {
                item(key = "top") { Card(Modifier.padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, top = 14.dp, bottom = 8.dp).fillMaxWidth()) }
                rows("song", u.songs, u, t, liked)
            }
            else -> {
                item(key = "top") {
                    Row(Modifier.padding(top = 14.dp)) {
                        Card(Modifier.padding(start = PAGE_MARGIN.dp).width(if (cols == 3) 380.dp else 300.dp))
                        for (c in 0..cols - 2) Column(Modifier.weight(1f)) {
                            val l = u.songs.drop(c * SearchUi.CARD_SONGS).take(SearchUi.CARD_SONGS)
                            l.forEach { HitRow(it, u, t, liked.value) }
                            if (c == 0 && u.songBones > 0) Skeleton.TrackRows(minOf(u.songBones, SearchUi.CARD_SONGS - l.size))
                            if (c == 0 && u.allSongs) more()
                        }
                    }
                }
                rows("song", u.songs.drop((cols - 1) * SearchUi.CARD_SONGS), u, t, liked)
            }
        }
        if ((!card || cols == 1) && u.songBones > 0) item(key = "bones") { Skeleton.TrackRows(u.songBones) }
        if ((!card || cols == 1) && u.allSongs) item(key = "allSongs") { more() }
        failed(u, t, late = false)
        if (u.signIn) item(key = "signIn") { SignIn() }
        fun videos() {
            if (u.videos.isEmpty()) return
            item(key = "videosHead") { SectionTitle(stringResource(R.string.ytm_videos)) }
            rows("video", u.videos, u, t, liked)
            item(key = "allVideos") { ShowAll(stringResource(R.string.search_all_videos)) { s.kind = SearchKind.VIDEOS } }
        }
        val alone = u.ask.scope != SearchScope.ALL
        if (alone) videos()
        val (late, own) = u.shelves.partition { it.late }
        val (books, shelves) = own.partition { it.kind == null && !it.shows }
        // (whose a card is, where the shelves hold two services')
        val marked = Source.SPOTIFY in u.ask.from && Source.YTM in u.ask.from
        shelves.forEach { shelf(it, m, a, t, marked) }
        if (u.shelfBone) item(key = "shelfBone") { Column(Modifier.padding(top = 40.dp)) { Skeleton.ReleaseRail(SHELF) } }
        if (u.episodes.isNotEmpty()) {
            item(key = "episodesHead") { SectionTitle(stringResource(R.string.search_episodes)) }
            rows("episode", u.episodes, u, t, liked)
        }
        books.forEach { shelf(it, m, a, t, marked) }
        // (S3: what only the source that follows has stands under all of the first one's, so nothing moves when it comes)
        late.forEach { shelf(it, m, a, t, marked) }
        if (!alone) videos()
        failed(u, t, late = true)
        if (u.ask.picking && u.ask.scope == SearchScope.YTM) item(key = "pickVideos") { PickVideos(u.ask.q) }
        // (how YouTube Music's rows play, at the foot: the card and the songs come first)
        if (u.ask.scope == SearchScope.YTM && (u.songs.isNotEmpty() || u.videos.isNotEmpty())) item(key = "note") {
            Box(Modifier.padding(top = 20.dp).testTag(TAG_YTM_NOTE)) { Caption(stringResource(R.string.ytm_search_note)) }
        }
    }

    private val SHELF = 120.dp

    private fun LazyListScope.shelf(x: SearchShelf, m: BrowseModel, a: BrowseActions, t: SearchTaps, marked: Boolean) = item(key = "shelf:${x.kind}:${x.shows}") {
        SectionTitle(stringResource(x.kind?.let(::kindName) ?: if (x.shows) R.string.lib_shows else R.string.lib_audiobooks))
        Rail(x.hits, SHELF, 10, key = { it.key }) { _, h ->
            Box {
                val more = pagesMenu(h, t)
                CompositionLocalProvider(LocalHomeMenu provides more?.let { f -> { f() } }) {
                    if (h.item.isArtist) ArtistCard(h.item, SHELF) { m.openItem(h.item, a) } else SquareCard(h.item, SHELF) { m.openItem(h.item, a) }
                }
                if (marked) Box(Modifier.size(SHELF)) { SourceMarks(h.marks, 22.dp, Modifier.align(Alignment.BottomEnd).padding(if (h.item.isArtist) 4.dp else 6.dp)) }
            }
        }
    }

    @Composable
    private fun SignIn() = Box(Modifier.testTag(TAG_YTM_SIGN_IN)) { Caption(stringResource(R.string.ytm_search_sign_in)) }

    /**
     * A source that did not answer: the others' rows stay, and a line under them says which and why, with another try where
     * one helps. [late]: YouTube Music beside Spotify, whose line stands under everything so that it moves nothing.
     */
    private fun LazyListScope.failed(u: SearchUi, t: SearchTaps, late: Boolean) {
        if (u.offline && !late) item(key = "offline") { FailedLine(null, stringResource(R.string.search_offline), TAG_SEARCH_OFFLINE, t::retry) }
        u.failed.filter { (src, _) -> (src == Source.YTM && Source.SPOTIFY in u.ask.from) == late }.forEach { (src, f) ->
            item(key = "failed:" + src.prefix) { FailedLine(src, why(src, f), TAG_SEARCH_FAILED, if (mayAsk(f)) t::retry else null) }
        }
    }

    /** What [f] of [src] says. */
    @Composable
    internal fun why(src: Source, f: SearchFailure): String = when {
        f.why == SearchProblem.SIGN_IN -> stringResource(R.string.login_needed)
        f.why == SearchProblem.BUDGET -> stringResource(R.string.load_budget)
        f.why == SearchProblem.KEPT -> stringResource(R.string.search_kept)
        f.why == SearchProblem.WAIT && f.waitMs > 0 -> stringResource(R.string.search_rate_limited, ((f.waitMs + 999) / 1000).toInt())
        else -> stringResource(R.string.search_source_failed, stringResource(if (src == Source.YTM) R.string.nav_source_ytm else R.string.nav_source_spotify)) + if (f.code > 0) " (${f.code})" else ""
    }

    /** Whether another try helps. */
    internal fun mayAsk(f: SearchFailure): Boolean = f.why == SearchProblem.FAILED || f.why == SearchProblem.KEPT || (f.why == SearchProblem.WAIT && f.waitMs <= 0)

    /** Nothing will play the Spotify song [uri], as its row says ([aheadOf]). */
    internal fun cant(m: BrowseModel, uri: String): Boolean =
        uri.startsWith("spotify:track:") && YtmFallback.ahead(uri, YtmFallback.on(m.prefs), android.os.SystemClock.elapsedRealtime()) == YtmFallback.Ahead.CANT

    /** The pages of an album or an artist that several sources have ([SearchMerge.cards]); none for what one has: a tap opens it. */
    internal fun pages(h: Hit, t: SearchTaps, name: (Source) -> String): List<MenuEntry> =
        if (h.also.isEmpty() || h.queue != null) emptyList() else (h.also + h).sortedBy { it.src.ordinal }.map { x -> MenuEntry(name(x.src), run = { t.open(x) }) }

    /** A long press on a card of several sources: which one's page to open. */
    @Composable
    private fun pagesMenu(h: Hit, t: SearchTaps): (() -> Unit)? {
        if (h.also.isEmpty() || h.queue != null) return null
        val names = Source.entries.associateWith { stringResource(R.string.search_open_on, stringResource(sourceName(it))) }
        return { t.choose(h, pages(h, t, names::getValue)) }
    }

    // ---- rows

    /** A term: a suggested one, or a recent one with a ✕ that takes it off the list. */
    @Composable
    fun Term(t: String, icon: BIcon = BIcon.SEARCH, forget: (() -> Unit)? = null, onClick: () -> Unit) {
        val look = LocalLook.current
        Column {
            // (one height whatever script the term is in: a Latin line is lower than a Japanese one)
            Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).pressable(Press.ROW, onClick).padding(start = 22.dp, end = if (forget != null) 10.dp else 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, look.text2, Modifier.size(20.dp), size = 17f)
                BasicText(t, Modifier.weight(1f).padding(start = 14.dp, top = 9.dp, bottom = 9.dp), style = TextStyle(fontSize = 16.sp, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (forget != null) {
                    val say = stringResource(R.string.search_forget, t)
                    Icon(BIcon.CLOSE, look.text3, Modifier.size(40.dp, 36.dp).pressable(Press.ICON, forget, tip = say).semantics { contentDescription = say }, size = 13f)
                }
            }
            RowSeparator(56.dp, 14.dp)
        }
    }

    /** What a result is, before whose it is ("노래 · Vaundy"); a list of one kind leaves the word out. */
    @Composable
    internal fun line(h: Hit, word: Boolean): String {
        val it = h.item
        val name = when (h.kind) {
            SearchKind.SONGS -> R.string.search_kind_song
            SearchKind.ALBUMS -> CardLine.kind(it) ?: R.string.search_kind_album
            SearchKind.ARTISTS -> R.string.artist
            SearchKind.PLAYLISTS -> R.string.search_kind_playlist
            SearchKind.VIDEOS -> R.string.ytm_videos
            null -> when (it.type) { "show" -> R.string.lib_shows; "audiobook" -> R.string.lib_audiobooks; else -> null }
        }
        val who = when {
            h.kind == SearchKind.ARTISTS -> ""
            h.src == Source.YTM && h.queue != null -> ByLine.of(it)
            // (YouTube Music's line names the kind itself: "싱글 • Coda • 2013년")
            h.src == Source.YTM -> return it.subtitle.ifEmpty { name?.let { n -> stringResource(n) }.orEmpty() }
            h.kind == SearchKind.ALBUMS -> if (word) listOf(it.subtitle, CardLine.year(it)).filter { x -> x.isNotEmpty() }.joinToString(" · ") else return cardLine(it)
            else -> it.subtitle
        }
        return listOf(if ((word || who.isEmpty()) && name != null) stringResource(name) else "", who).filter { x -> x.isNotEmpty() }.joinToString(" · ")
    }

    /** The found songs [hits] in a table (docs/PC_REBUILD_PLAN.md §3.4); a row plays what it plays as a row here ([SearchTaps.tap]). */
    @Composable
    fun table(m: BrowseModel, a: BrowseActions, hits: List<Hit>, taps: SearchTaps, liked: State<Set<String>>, list: LazyListState): TableUse {
        val byKey = remember(hits) { hits.associateBy { it.key } }
        val t = rememberTrackTable(remember(hits) {
            hits.mapIndexed { i, h -> TableSong(h.item, (i + 1).toString(), h.key, ByLine.of(h.item), h.marks, h.plays.item) }
        })
        t.finds = false
        val top = with(LocalDensity.current) { (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + LocalPageHead.current.room + PageBar.SOLID_DP.dp).toPx() }
        SideEffect { t.over = top }
        val does = TableDoes({ order, i -> hits.getOrNull(order?.getOrNull(i ?: 0) ?: i ?: 0)?.let(taps::tap) })
        val ids = liked.value
        return rememberTable(m, a, t, does, { s -> byKey[s.key]?.let { isLiked(it, ids) } == true }, list) { s ->
            byKey[s.key]?.plays?.takeIf { it.src == Source.YTM }?.let { YtmTapNote(taps.ytm, it.item.id) }
        }
    }

    /** Whether one of the sources' songs of [h] is among the ✓ ([BrowseModel.checks]). */
    internal fun isLiked(h: Hit, checks: Set<String>): Boolean = UnifiedHome.checkOf(h.item) in checks || h.also.any { UnifiedHome.checkOf(it.item) in checks }

    /** One result as a row: a song is the lists' song row, a video YouTube Music's, the rest a cover, a name and what it is. */
    @Composable
    fun HitRow(h: Hit, u: SearchUi, t: SearchTaps, liked: Set<String>, big: Boolean = false) {
        val it = h.item
        val menu = LocalItemMenu.current
        val word = u.kind == null
        val plays = h.plays
        Column(if (u.isFaint(h)) Modifier.graphicsLayer { alpha = KEPT_ALPHA } else Modifier) {
            when {
                h.kind == SearchKind.VIDEOS && LocalSongPick.current == null -> h.ytm.let { y ->
                    YtmVideoRow(it, ytmVideoLine(it.subtitle, it.artistName), y?.let(::ytmLength).orEmpty(), { t.tap(h) }, menu?.let { f -> { f(it) } })
                }
                h.queue != null -> TrackRow(it, isLiked(h, liked), { t.tap(h) }, marks = h.marks, line = line(h, word), big = big, plays = plays.item)
                else -> Entity(h, line(h, word), big, pagesMenu(h, t)) { t.tap(h) }
            }
            if (plays.src == Source.YTM && h.queue != null) YtmTapNote(t.ytm, plays.item.id)
        }
    }

    @Composable
    private fun Entity(h: Hit, line: String, big: Boolean, more: (() -> Unit)?, onClick: () -> Unit) {
        val look = LocalLook.current
        val round = h.item.isArtist
        Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick, onLong = more).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Art(h.item.image, Modifier.size(if (big) RowArt.BIG else RowArt.SIZE), if (round) CircleShape else RowArt.shape(big), px = 160, glyph = if (round) BIcon.ARTIST else BIcon.NOTE)
            Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp)) {
                BasicText(h.item.title, style = RowArt.title(big).copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                RowLine(line, h.marks)
            }
        }
    }

    // ---- the top result's card

    /** The cover's own colours over the card, by the cover's address (kept: a card seen again has them at once). */
    private val tints = SearchPeek.Memo<List<Color>>(max = 32, keepMs = Long.MAX_VALUE / 2)

    @Composable
    internal fun tint(url: String?): List<Color>? {
        var c by remember(url) { mutableStateOf(url?.let { tints.get(it) }) }
        if (url != null && c == null) DisposableEffect(url) {
            var live = true
            val ticket = Images.load(url, 320) { b ->
                val p = b?.let { runCatching { CoverPalette.corners(it.asAndroidBitmap()) }.getOrNull() } ?: return@load
                val two = listOf(Color(p[0]), Color(p[3]))
                tints.put(url, two)
                if (live) c = two
            }
            onDispose { live = false; ticket?.let(Images::cancel) }
        }
        return c
    }

    /** The top result, large: its picture, name and kind over its cover's colours, and what plays it. A tap opens it (a song plays). */
    @Composable
    fun TopCard(h: Hit, t: SearchTaps, modifier: Modifier) {
        val look = LocalLook.current
        val it = h.item
        val shape = RoundedCornerShape(26.dp)
        val colours = tint(it.image)
        val on by animateFloatAsState(if (colours != null) 1f else 0f, tween(300), label = "tint")
        val menu = LocalItemMenu.current
        val song = h.queue != null
        val plays = h.plays
        // (one nothing will play is as grey here as its row would be)
        val ahead = if (song && plays.item.isTrack) aheadOf(plays.item.uri) else YtmFallback.Ahead.PLAYS
        val faint = aheadAlpha(ahead)
        val wash = colours?.let { (a, b) -> Brush.linearGradient(listOf(a.copy(alpha = 0.55f * on), b.copy(alpha = 0.30f * on), Color.Transparent)) }
        Column(modifier.testTag(TAG_TOP_CARD).pressable(Press.ROW, { t.tap(h) }, onLong = if (song && menu != null) ({ menu(plays.item) }) else pagesMenu(h, t))
            .background(look.block, shape).then(if (wash != null) Modifier.background(wash, shape) else Modifier).border(0.7.dp, look.cardRim, shape).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Art(it.image, Modifier.size(96.dp).alpha(faint), if (it.isArtist) CircleShape else RoundedCornerShape(20.dp), px = 320, glyph = if (it.isArtist) BIcon.ARTIST else BIcon.NOTE)
                Column(Modifier.weight(1f).padding(start = 16.dp).alpha(faint)) {
                    BasicText(stringResource(R.string.search_top), style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
                    BasicText(it.title, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 27.sp, fontWeight = FontWeight.Bold, color = look.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    RowLine(line(h, word = true), h.marks, h.item.explicit || plays.item.explicit)
                }
                AheadMark(ahead, look.text2)
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(BIcon.PLAY, stringResource(R.string.play), true, Modifier.weight(1f).height(46.dp)) { t.play(h, shuffle = false) }
                if (!song && h.kind != null) PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(46.dp)) { t.play(h, shuffle = true) }
            }
            if (plays.src == Source.YTM && song) YtmTapNote(t.ytm, plays.item.id)
        }
    }
}

const val TAG_PEEK = "search_peek"

/** The sources to choose from, dropped down from their chip over the page (in split view it stays in the left pane); a tap beside it closes it. */
@Composable
internal fun SourceMenu(s: SearchState, on: SearchScope) {
    val k by animateFloatAsState(if (s.choosing) 1f else 0f, tween(if (s.choosing) 220 else 140, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)), label = "sources")
    if (!s.choosing && k <= 0f) return
    val look = LocalLook.current
    var at by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { at = it.positionInWindow() }) {
        if (s.choosing) Box(Modifier.fillMaxSize().tap(Mark.NONE, stringResource(R.string.close)) { s.choosing = false })
        val chip: Rect = s.chipAt
        val shape = RoundedCornerShape(22.dp)
        Column(Modifier.offset { IntOffset((chip.left - at.x).roundToInt(), (chip.bottom - at.y + 6.dp.toPx()).roundToInt()) }.testTag(TAG_SCOPE_MENU)
            .graphicsLayer { val z = 0.8f + 0.2f * k; scaleX = z; scaleY = z; alpha = k; transformOrigin = TransformOrigin(0.1f, 0f) }
            .width(MENU_W).background(if (look.dark) Color(0xFF161618) else Color(0xFFFAFAFC), shape)
            .border(1.dp, if (look.dark) Color(0x33FFFFFF) else Color(0x24000000), shape).padding(vertical = 6.dp)) {
            // (what "all" is made of: YouTube Music only while signed in to it)
            val everywhere = SearchMerge.SHOWN.filter { it != Source.YTM || com.oneuibook.siren.next.ytm.YtmAuth.signedIn }
            for (x in SearchScope.entries) {
                val picked = x == on
                Row(Modifier.fillMaxWidth().pressable(Press.ROW, { s.choosing = false; s.pick(x) }).semantics { selected = picked }
                    .padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.widthIn(min = (20 + 16 * (everywhere.size - 1) + 2).dp)) { SourceMarks(x.source?.let { listOf(it) } ?: everywhere, 20.dp) }
                    BasicText(stringResource(scopeName(x)), Modifier.weight(1f).padding(start = 8.dp), style = TextStyle(fontSize = 16.sp,
                        fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal, color = if (picked) look.accent else look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (picked) Icon(BIcon.CHECK, look.accent, Modifier.size(22.dp), size = 16f)
                }
            }
        }
    }
}

private val MENU_W = 232.dp

/** The services a result is found on, their marks overlapping. */
@Composable
internal fun SourceMarks(src: List<Source>, size: Dp = 15.dp, modifier: Modifier = Modifier) {
    val step = size - 4.dp
    val names = src.map { stringResource(when (it) { Source.LOCAL -> R.string.source_local; Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm }) }.joinToString(", ")
    Box(modifier.size(size + step * (src.size - 1).coerceAtLeast(0), size).semantics { contentDescription = names }) {
        src.forEachIndexed { i, s -> SourceBadge(s, Modifier.offset(x = step * i).size(size)) }
    }
}
