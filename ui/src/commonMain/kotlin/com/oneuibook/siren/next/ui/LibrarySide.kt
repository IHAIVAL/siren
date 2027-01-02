package com.oneuibook.siren.next.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Chip
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.Keeps
import com.oneuibook.siren.next.browse.Kept
import com.oneuibook.siren.next.browse.KeptArt
import com.oneuibook.siren.next.browse.KeptItem
import com.oneuibook.siren.next.browse.LikedTile
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPagesCovered
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.PlayingBars
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.Type
import com.oneuibook.siren.next.browse.keysOf
import com.oneuibook.siren.next.browse.likedCount
import com.oneuibook.siren.next.browse.likedPlace
import com.oneuibook.siren.next.browse.newPlaylist
import com.oneuibook.siren.next.browse.plays
import com.oneuibook.siren.next.browse.playsFrom
import com.oneuibook.siren.next.browse.playsRing
import com.oneuibook.siren.next.browse.rememberKept
import com.oneuibook.siren.next.browse.rememberLikes
import com.oneuibook.siren.next.browse.underName
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.look.frosted
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map

internal const val TAG_COLUMN = "library_column"
/** One of its places (홈, 탐색 …), named or as an icon; the search field at its top, and 🔍 in its place on the rail. */
internal const val TAG_COLUMN_PLACE = "library_column_place"
internal const val TAG_COLUMN_SEARCH = "library_column_search"
internal const val TAG_COLUMN_FIND = "library_column_find"
/** The button that folds it to the rail and out again ([ColumnFold]). */
internal const val TAG_COLUMN_FOLD = "library_column_fold"
/** One of the user's lists in it, the liked songs over them, and what plays of these. */
internal const val TAG_COLUMN_LIST = "library_column_list"
/** What scrolls in it, with its names or as a rail. */
internal const val TAG_COLUMN_ROWS = "library_column_rows"
internal const val TAG_COLUMN_LIKED = "library_column_liked"
internal const val TAG_COLUMN_PLAYS = "library_column_plays"

/** The room at both sides of what is in it with its names, and over that under the status bar, dp. */
private const val IN = 12f
/** From under the status bar to its first row, dp: that one's middle is the page's title's ([com.oneuibook.siren.next.browse.PageFrame]: 14 and half of 46dp; user 2027-01-02 "시작점이 홈 글자랑 안맞음"). */
private const val TOP = 11f
/** A row of it, with its names or as a rail: the button that folds it, the search, the places stand at the same height in both. */
private const val ROW = 52
/** What lies under one of them as a rail, and how far in from the named rows' left edge that begins. */
private const val SPOT = 48f
private const val SPOT_IN = 2f
/** Open over the page: what it leaves round it, dp, and its corners. */
private const val FLOATS_IN = 4f
private const val FLOATS_ROUND = 26f
private const val COVER = 44
/** Which of the user's lists it shows. */
private const val PREF_KIND = "library_column_kind"
private val KINDS = listOf(Keeps.PLAYLISTS to R.string.lib_playlists, Keeps.ALBUMS to R.string.lib_albums, Keeps.ARTISTS to R.string.lib_artists)

/** What it shows of the player: the place it plays from, whether it does, and the cover's colours in its glass. */
private data class Heard(val from: String?, val playing: Boolean, val glow: List<Int>?)
private fun PlayerState.heard() = Heard(playsFrom(), playback.playing, if (track != null) palette.glow.take(2) else null)

/** Where the user is, as a row of the column would be named: the page that is open. */
private fun BrowseModel.at(): String? = when (val r = stack().lastOrNull()) {
    is Route.Listing -> r.kind
    is Route.Detail -> r.item.uri
    is Route.Artist -> r.item.uri
    is Route.Shared -> "shared:" + r.id
    else -> null
}
private val KeptItem.place: String get() = shared?.let { "shared:$it" } ?: item.uri

/**
 * The library's column at the pages' left on a tablet on its side ([LibraryColumn], user card 2026-12-27 10:32 KST), in place of
 * the tabs at the foot: the search field, the places the user chose for the bar, and the user's lists. As a rail it has their
 * icons and covers alone; [way] says which, and how far it is on its way from the one to the other. Both are made, and stay:
 * the way moves and fades them, and composes nothing. The button that folds it, the search and the places have their icons at the same spot in both, so
 * that only the names come out beside them (user 2027-01-02 "사이드바 서랍 열고 닫을때 메뉴 버튼 위치가 안맞음"). The user turns the one into the other too, and on a
 * foldable it is one beside the panel ([ColumnFold]).
 *
 *
 * It stands on the ground the page lies on as a card ([com.oneuibook.siren.next.browse.CardsFrame]) and has none of its own: from the window's left edge and its
 * very top down to the row that plays ([PlayBar]), and the page begins where it ends, with no line and no gap (user 12-28 "분할선 말고 ...
 * 사이드바를 위까지 올리던가"; until then a card on the page). Open over the page it is a card of its own.
 *
 * [h]: the pages' height, dp; [page]: how wide a page is beside it, another with every frame the handle moves; [song]: there is one, so that its lists end over
 * the row that plays.
 */
@Composable
internal fun LibrarySide(app: SirenApp, a: BrowseActions, way: ColumnWay, win: WindowSpec, h: Float, page: () -> Float, song: Boolean, back: HazeState, raise: () -> Int,
                         /** How far it has come in from the window's left, 0 .. 1 ([ShellWay]). */ comes: () -> Float = { 1f }) =
    // (a step between, that reads nothing: the pages' box is composed for every width the handle gives it, and what is called
    // straight from there is composed along as soon as anything it derives a value from has moved, another value or not)
    Side(app, a, way, win, h, page, song, back, raise, comes)

@Composable
private fun Side(app: SirenApp, a: BrowseActions, way: ColumnWay, win: WindowSpec, h: Float, page: () -> Float, song: Boolean, back: HazeState, raise: () -> Int, comes: () -> Float) {
    val m = app.browse
    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val rgb by m.app.rgb.collectAsState()
    val dark = m.app.dark(isSystemInDarkTheme()).also { theme.length }
    val look = Look(dark, m.app.accent(LocalContext.current, dark, accentKey, m.coverAccent).also { rgb.hashCode() })
    // (the rest of the player's state is another with every second)
    val heard by remember(app) { app.store.state.map { it.heard() }.distinctUntilChanged() }.collectAsState(app.store.value.heard())
    val pen = rememberSearchPen(m, dark, look.accent)
    val searchOn = m.tab == Tab.SEARCH
    // (the one field is at the column's top, and by a rail in a pill at the page's foot, while that is there)
    val foot by remember(m, way) { computedStateOf { m.searching && way.rail } }
    val searchNow = animateFloatAsState(if (foot) 1f else 0f, tween(Dock.SEARCH_MS, easing = EMPHASIZED), label = "search")
    val fades by remember { computedStateOf { searchNow.value > 0.01f } }
    val low = fades || foot
    val fold = way.fold
    pen.Comes(searchOn, { app.store.value.playback.playing }, stays = true)
    Moves(pen, low)
    var kind by remember { mutableStateOf(m.prefs.getString(PREF_KIND, null)?.takeIf { k -> KINDS.any { it.first == k } } ?: Keeps.PLAYLISTS) }
    val names = rememberLazyListState()
    val icons = rememberLazyListState()
    val mode = m.mode
    val kept = key(kind) { rememberKept(m, kind, mode, { if (way.rail && !fold.over) icons else names }) }
    if (mode == BrowseMode.UNIFIED || mode == BrowseMode.LOCAL) rememberLikes(m, shown = false)
    val word = LocalContext.current.let { c -> { id: Int -> c.getString(id) } }
    val liked = Keeps.route(m, Keeps.LIKED, word)
    val at = m.at()
    val listed = at != null && (at == liked.kind || kept.rows.orEmpty().any { it.place == at })
    val places by m.nav.places.collectAsState()
    val view = LocalView.current
    val side = ColumnShows(m, look, kind, kept, liked, heard, at.takeIf { listed }, places.filter { it != NavTabs.LIBRARY },
        foot = if (song) 0f else win.insets.bottom,
        // (open over the page it goes with what is picked in it)
        go = { p -> fold.shut(); if (NavTabs.tabOf(p) != m.tab) Haptics.play(view, Haptics.Kind.TAB); m.go(p) },
        open = { x -> fold.shut(); m.show(Tab.LIBRARY, emptyList()); m.openItem(x.item, null) },
        turn = { over(names, icons, places.count { it != NavTabs.LIBRARY }, to = way.rail && !fold.over); fold.turn() }, turns = { way.turns }, gone = fold::shut, names = way::names)
    val glow = heard.glow
    CompositionLocalProvider(LocalLook provides look) {
        androidx.compose.runtime.SideEffect { m.cards.glow = glow }
        if (fold.over) Shuts(fold, end = way.pane, foot = PlayBar.room(win))
        val foots = if (song) PlayBar.room(win) else win.insets.bottom
        // (its lists end over the row that plays: they ran on behind it, through its buttons. User 12-29 "플레이리스트가 재생바 아래 침범")
        val ends = (if (song) foots else 0f).dp
        Box(Modifier.offset { IntOffset(-((1f - comes()) * way.width()).dp.roundToPx(), 0) }.place { way.width() }.testTag(TAG_COLUMN).pointerInput(Unit) { }
            .drawWithContent { if (fold.floats() > 0f) clipRect(bottom = size.height - (foots + FLOATS_IN).dp.toPx()) { this@drawWithContent.drawContent() }
                // (its names come out from under the page's edge, and go back there)
                else if (way.names().let { it > 0f && it < 1f }) clipRect(right = minOf(size.width, way.stood().dp.toPx())) { this@drawWithContent.drawContent() } else drawContent() }) {
            // (over the page it has a glass of its own: beside it, it stands on the ground)
            if (fold.leaves) Box(Modifier.fillMaxSize().padding(start = FLOATS_IN.dp, top = (win.insets.top + FLOATS_IN).dp, end = FLOATS_IN.dp, bottom = (foots + FLOATS_IN).dp)
                .frosted(back, RoundedCornerShape(FLOATS_ROUND.dp), dark, alpha = { fold.floats() }, wash = glow))
            WhileSeen({ way.names() > 0f }, Modifier.wide(LibraryColumn.NAMED_W)) {
                Column(Modifier.fillMaxSize().padding(start = IN.dp, end = IN.dp, top = (win.insets.top + TOP + ROW).dp, bottom = ends)) {
                    Field(pen, look, searchOn, field = !low, names = way::names, went = fold::shut)
                    Names(side, a, names, Modifier.weight(1f)) { k -> kind = k; m.prefs.edit().putString(PREF_KIND, k).apply() }
                }
            }
            WhileSeen({ way.names() < 1f }, Modifier.wide(LibraryColumn.RAIL_W).padding(bottom = ends)) {
                Icons(side, icons, searchOn, win.insets.top + TOP + ROW) { if (searchOn && m.stack().isEmpty()) pen.write() else { if (!searchOn) Haptics.play(view, Haptics.Kind.TAB); m.show(Tab.SEARCH, emptyList()) } }
            }
            Box(Modifier.padding(top = (win.insets.top + TOP).dp).size(LibraryColumn.RAIL_W.dp, ROW.dp)) { Turns(side, named = { !way.rail || fold.over }) }
        }
        // (it stands over the row that plays, in the middle of the page as the panel comes and goes)
        if (low) {
            val at = Dock.footField(LibraryColumn.RAIL_W, page(), h, win.insets.bottom)
            SearchPill(pen, at, searchNow, back, glow, Modifier.offset {
                val x = if (way.over) (win.w + LibraryColumn.RAIL_W - way.pane * fold.beside()) / 2f - at.cx else 0f
                IntOffset(x.dp.roundToPx(), -maxOf(raise(), way.lift(win, song).dp.roundToPx())) })
        }
    }
}

/** On the page the column is open over, clear of what is [end] at its side and [foot] under it, dp: a finger there shuts it and does nothing else, and so does Back. */
@Composable
private fun Shuts(fold: ColumnFold, end: Float, foot: Float) {
    val menu = LocalMenus.current
    val name = stringResource(R.string.column_fold)
    BackHandler(enabled = menu?.open != true) { fold.shut() }
    Box(Modifier.fillMaxSize().padding(end = end.dp, bottom = foot.dp).testTag(TAG_COLUMN_SHUTS).semantics { contentDescription = name; onClick { fold.shut(); true } }
        .pointerInput(fold) { awaitEachGesture { awaitFirstDown().consume(); fold.shut() } })
}
internal const val TAG_COLUMN_SHUTS = "library_column_shuts"

/** What both of its forms show. [at]: which of its rows is the page that is open; [foot]: the room its lists leave under their last row, dp; [go]: to a place; [open]: one of the lists; [turn]: folds it and unfolds it, where that does something ([turns]); [gone]: something was picked. */
private class ColumnShows(val m: BrowseModel, val look: Look, val kind: String, val kept: Kept, val liked: Route.Listing, val heard: Heard, val at: String?,
                   val places: List<String>, val foot: Float, val go: (String) -> Unit, val open: (KeptItem) -> Unit, val turn: () -> Unit, val turns: () -> Boolean, val gone: () -> Unit,
                   /** How much of its names there is now, 0 .. 1: read as it is drawn. */ val names: () -> Float) {
    /** What only its form with names has, and only its rail. */
    fun Modifier.named(): Modifier = graphicsLayer { alpha = ((names() - 0.3f) / 0.7f).coerceIn(0f, 1f) }
    fun Modifier.railed(): Modifier = graphicsLayer { alpha = (1f - names() / 0.6f).coerceIn(0f, 1f) }
    /** What both have at one spot: the rail's own is there while there is nothing of the names. */
    fun Modifier.still(): Modifier = graphicsLayer { alpha = if (names() > 0f) 0f else 1f }
    /** The rail's 🔍: it goes over into the field's. */
    fun Modifier.found(): Modifier = graphicsLayer { alpha = (1f - names() / 0.3f).coerceIn(0f, 1f) }
    fun on(place: String) = at == null && NavTabs.tabOf(place) == m.tab
    fun liked() { gone(); m.show(Tab.LIBRARY, listOf(liked)) }
    val likedPlays: Boolean get() = heard.from?.let(::likedPlace) == true
    /** The ground under where the user is. */
    val here: Color get() = look.accent.copy(alpha = if (look.dark) 0.24f else 0.14f)
    val under: Color get() = ground(look)
}

/** What lies under a row's icon as a rail, and grows out to the whole row with the names ([k]). */
private fun DrawScope.widens(k: Float, color: Color, round: Float) {
    val l = SPOT_IN.dp.toPx() * (1f - k)
    val r = (SPOT_IN + SPOT).dp.toPx().let { it + (size.width - it) * k }
    val h = SPOT.dp.toPx().coerceAtMost(size.height)
    drawRoundRect(color, Offset(l, (size.height - h) / 2f), Size(r - l, h), CornerRadius(round.dp.toPx()))
}

/** As the one form goes over into the other ([to] its names) the places stand as far scrolled in it: past them it keeps the place it was left at. */
private fun over(names: LazyListState, icons: LazyListState, places: Int, to: Boolean) {
    val (from, on) = if (to) icons to names else names to icons
    if (from.firstVisibleItemIndex < places) on.requestScrollToItem(from.firstVisibleItemIndex, from.firstVisibleItemScrollOffset)
}

private fun ground(look: Look) = look.text.copy(alpha = if (look.dark) 0.10f else 0.06f)

/** At the window's left edge from its top to its foot, [w] dp wide: asked as it is laid out. */
private fun Modifier.place(w: () -> Float): Modifier = layout { m, c ->
    val p = m.measure(Constraints.fixed(w().dp.roundToPx(), c.maxHeight))
    layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
}

/** As wide as that whatever room its parent has now, from its left edge. */
private fun Modifier.wide(w: Float): Modifier = layout { m, c ->
    val p = m.measure(Constraints.fixed(w.dp.roundToPx(), c.maxHeight))
    layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
}

/** The field goes from the column's top to the page's foot ([foot]) or back; written in there, it is written in here too. */
@Composable
private fun Moves(pen: SearchPen, foot: Boolean) {
    val was = remember { booleanArrayOf(foot) }
    val wrote = was[0] != foot && pen.typing.on
    LaunchedEffect(foot) {
        was[0] = foot
        if (wrote && pen.m.tab == Tab.SEARCH) { withFrameNanos { }; pen.write() }
    }
}

/** The search field at the column's top: to go into it opens the search page. [field]: it is here now; [went]: it is gone into. */
@Composable
private fun Field(pen: SearchPen, look: Look, searchOn: Boolean, field: Boolean, names: () -> Float, went: () -> Unit) {
    val m = pen.m
    val then by rememberUpdatedState(went)
    fun page() { then(); m.show(Tab.SEARCH, emptyList()) }
    val input = LocalInputModeManager.current
    // (a keyboard's Tab on its way through the window opens nothing; the first letter does)
    LaunchedEffect(pen) { snapshotFlow { pen.typing.focused }.collect { if (it && m.tab != Tab.SEARCH && input.inputMode != InputMode.Keyboard) page() } }
    LaunchedEffect(pen) { snapshotFlow { m.search.text }.drop(1).collect { if (it.isNotEmpty() && pen.typing.focused) page() } }
    val typed by remember(m) { computedStateOf { m.search.text.isNotEmpty() } }
    val close = animateFloatAsState(if (searchOn || typed) 1f else 0f, tween(Dock.SEARCH_MS, easing = EMPHASIZED), label = "close")
    // (its 🔍, 25dp in, over the rail's own)
    val at = LBox(0f, 0f, LibraryColumn.NAMED_W - 2 * IN - 1f, 46f)
    Box(Modifier.padding(start = 1.dp, top = 3.dp, bottom = 3.dp).fillMaxWidth().height(46.dp).testTag(TAG_COLUMN_SEARCH).graphicsLayer { alpha = (names() / 0.3f).coerceIn(0f, 1f) }
        .drawBehind { widens(names(), ground(look), Dock.CARD_R) }
        // (on its letters while it is written in already, over a page opened from the results)
        .pointerInput(pen) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); if (pen.typing.focused && m.tab == Tab.SEARCH) page() } }
        .pointerInput(pen) { detectTapGestures {
            val x = it.x / density
            if (x >= at.r - Dock.SEARCH_CLOSE_W && close.value > 0.5f) pen.tap(x, at) else { page(); pen.write() }
        } }) {
        Canvas(Modifier.fillMaxSize()) { with(pen) { marks(at, close.value, glyph = 1f) } }
        if (field) pen.Field(at, SHOWN, Modifier) { 0f }
        val closes by remember(close) { computedStateOf { close.value > 0.5f } }
        if (field && closes) pen.Close(at)
    }
}
private val SHOWN = mutableStateOf(1f)

private fun ink(size: Float, color: Color, weight: FontWeight = FontWeight.Normal) = TextStyle(fontSize = size.sp, color = color, fontWeight = weight)

@Composable
private fun Words(text: String, style: TextStyle, modifier: Modifier = Modifier) = BasicText(text, modifier, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** The column with its names, under the search field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Names(s: ColumnShows, a: BrowseActions, list: LazyListState, modifier: Modifier, pick: (String) -> Unit) {
    val m = s.m
    val look = s.look
    val covered = LocalPagesCovered.current
    val hidden by remember(covered) { computedStateOf { covered?.invoke() == true } }
    val bars = s.heard.playing && !hidden
    val rows = s.kept.rows.orEmpty()
    val keys = remember(rows) { keysOf(rows) }
    with(s) { LazyColumn(modifier.fillMaxWidth().testTag(TAG_COLUMN_ROWS).softEdges(list), list, PaddingValues(bottom = (12f + s.foot).dp)) {
        items(s.places.size, key = { "place:" + s.places[it] }, contentType = { "place" }) { i ->
            val p = s.places[i]
            val on = s.on(p)
            val ink = if (on) look.accent else look.text
            Row(Modifier.fillMaxWidth().height(ROW.dp).testTag(TAG_COLUMN_PLACE).pressable(Press.ROW, { s.go(p) }).semantics { selected = on }
                .drawBehind { if (on) widens(s.names(), s.here, 16f) }.padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(NavTabs.icon(p, m.mode), ink, Modifier.size(24.dp), size = 20f)
                Words(stringResource(NavTabs.label(p, m.mode)), ink(Type.SIDE, ink, if (on) FontWeight.SemiBold else FontWeight.Medium), Modifier.padding(start = 14.dp).named())
            }
        }
        item(key = "head") {
            val root = m.tab == Tab.LIBRARY && m.stack().isEmpty()
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp).named(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(48.dp).pressable(Press.ROW, { m.show(Tab.LIBRARY, emptyList()) }).semantics { selected = root }.padding(start = 12.dp), contentAlignment = Alignment.CenterStart) {
                    Words(stringResource(R.string.tab_library), ink(16f, if (root) look.accent else look.text, FontWeight.Bold))
                }
                val make = stringResource(R.string.upl_create)
                Box(Modifier.size(48.dp).pressable(Press.ICON, { newPlaylist(m) }, make).semantics { contentDescription = make }, contentAlignment = Alignment.Center) { Icon(BIcon.PLUS, look.text2, Modifier.size(24.dp), size = 16f) }
            }
        }
        item(key = "kinds") {
            FlowRow(Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 8.dp).named(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((k, name) in KINDS) Chip(stringResource(name), k == s.kind, 10.dp) { pick(k) }
            }
        }
        if (s.kind == Keeps.PLAYLISTS) item(key = Keeps.LIKED, contentType = "list") {
            val n = likedCount(m, m.mode)
            val under = listOfNotNull(stringResource(R.string.search_kind_playlist), n?.let { stringResource(R.string.n_tracks, it) }).joinToString(" · ")
            Listed(s, s.liked.title, under, s.at == s.liked.kind, s.likedPlays, bars, { s.liked() }, null, TAG_COLUMN_LIKED) { LikedTile(Modifier.size(COVER.dp).clip(RoundedCornerShape((COVER / 4).dp)), COVER / 2) }
        }
        items(rows.size, key = { keys[it] }, contentType = { "list" }) { i ->
            val x = rows[i]
            Listed(s, x.item.title, underName(x, s.kind), s.at == x.place, x.plays(s.heard.from), bars, { s.open(x) }, { m.menu.open(x.item) }, TAG_COLUMN_LIST) { KeptArt(x, s.kind, COVER, (COVER / 4).dp) }
        }
        if (s.kept.failed != null || s.kept.lost) item(key = "again") { Link(look, R.string.retry, Modifier.named()) { s.kept.again() } }
        s.kept.signIn?.let { from ->
            item(key = "signIn") { Link(look, if (from == Source.YTM) R.string.ytm_signin else R.string.connect_spotify, Modifier.named()) { if (from == Source.YTM) a.signIn(from) else a.login() } }
        }
    } }
}

@Composable
private fun Link(look: Look, text: Int, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.fillMaxWidth().height(48.dp).pressable(Press.ROW, onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) { Words(stringResource(text), ink(Type.SIDE, look.accent, FontWeight.Medium)) }

/** One of the user's lists: its cover, its name and under it what it is. */
@Composable
private fun Listed(s: ColumnShows, name: String, under: String, on: Boolean, plays: Boolean, bars: Boolean, onClick: () -> Unit, onLong: (() -> Unit)?, tag: String, art: @Composable () -> Unit) {
    val look = s.look
    with(s) { Row(Modifier.fillMaxWidth().height(58.dp).testTag(tag).named().pressable(Press.ROW, onClick, onLong = onLong).semantics { selected = on }
        .background(if (on) s.under else Color.Transparent, RoundedCornerShape(16.dp)).padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        art()
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Words(name, ink(Type.SIDE, if (plays) look.accent else look.text, if (on) FontWeight.SemiBold else FontWeight.Medium))
            Words(under, ink(12.5f, look.text2), Modifier.padding(top = 2.dp))
        }
        // (ten pictures a second, as in the PC's table: it is there for as long as the music is)
        if (plays) Box(Modifier.padding(start = 6.dp).testTag(TAG_COLUMN_PLAYS)) { PlayingBars(bars, look.accent, Modifier.size(20.dp), step = 100) }
    } }
}

/** The column as a rail: 🔍, the places' icons, and the covers. */
@Composable
private fun Icons(s: ColumnShows, list: LazyListState, searchOn: Boolean, top: Float, find: () -> Unit) {
    val m = s.m
    val look = s.look
    val rows = s.kept.rows.orEmpty()
    val keys = remember(rows) { keysOf(rows) }
    with(s) { Column(Modifier.fillMaxSize().padding(top = top.dp)) {
    Spot(s, BIcon.SEARCH, stringResource(R.string.search), searchOn && s.at == null, TAG_COLUMN_FIND, Modifier.found(), find)
    LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag(TAG_COLUMN_ROWS).softEdges(list), list, PaddingValues(bottom = (8f + s.foot).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        items(s.places.size, key = { "place:" + s.places[it] }, contentType = { "place" }) { i ->
            val p = s.places[i]
            Spot(s, NavTabs.icon(p, m.mode), stringResource(NavTabs.label(p, m.mode)), s.on(p), TAG_COLUMN_PLACE, Modifier.still()) { s.go(p) }
        }
        item(key = "line") { Box(Modifier.railed().padding(vertical = 8.dp).size(26.dp, 1.dp).background(look.text.copy(alpha = 0.16f))) }
        if (s.kind == Keeps.PLAYLISTS) item(key = Keeps.LIKED, contentType = "list") {
            Cover(s, s.liked.title, s.at == s.liked.kind, s.likedPlays, { s.liked() }, null, TAG_COLUMN_LIKED) { mod -> LikedTile(mod.size(COVER.dp).clip(RoundedCornerShape((COVER / 4).dp)), COVER / 2) }
        }
        items(rows.size, key = { keys[it] }, contentType = { "list" }) { i ->
            val x = rows[i]
            Cover(s, x.item.title, s.at == x.place, x.plays(s.heard.from), { s.open(x) }, { m.menu.open(x.item) }, TAG_COLUMN_LIST) { mod -> KeptArt(x, s.kind, COVER, (COVER / 4).dp, mod, marked = false) }
        }
    }
    } }
}

/** A finger's room on the rail: all of its width. */
@Composable
private fun Spot(s: ColumnShows, icon: BIcon, name: String, on: Boolean, tag: String, way: Modifier, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().height(ROW.dp).testTag(tag).then(way).pressable(Press.ICON, onClick, name).semantics { contentDescription = name; selected = on }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(SPOT.dp).background(if (on) s.here else Color.Transparent, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, if (on) s.look.accent else s.look.text, Modifier.size(24.dp), size = 20f)
        }
    }

/** The one button that folds it and takes it out again, at the top of both. Faint, and nothing to press, where the player beside it leaves no room for its names. */
@Composable
private fun Turns(s: ColumnShows, named: () -> Boolean) {
    val name = stringResource(if (named()) R.string.column_fold else R.string.column_unfold)
    if (s.turns()) Spot(s, BIcon.COLUMN, name, false, TAG_COLUMN_FOLD, Modifier, s.turn)
    else Box(Modifier.fillMaxWidth().height(ROW.dp).testTag(TAG_COLUMN_FOLD).semantics { contentDescription = name; disabled() }, contentAlignment = Alignment.Center) {
        Icon(BIcon.COLUMN, s.look.text.copy(alpha = 0.3f), Modifier.size(24.dp), size = 20f)
    }
}

@Composable
private fun Cover(s: ColumnShows, name: String, on: Boolean, plays: Boolean, onClick: () -> Unit, onLong: (() -> Unit)?, tag: String, art: @Composable (Modifier) -> Unit) =
    Box(Modifier.fillMaxWidth().height(56.dp).testTag(tag).then(with(s) { Modifier.railed() }).pressable(Press.ICON, onClick, name, onLong).semantics { contentDescription = name; selected = on }, contentAlignment = Alignment.Center) {
        if (on) Box(Modifier.size(54.dp).background(s.under, RoundedCornerShape(16.dp)))
        art(if (plays) Modifier.testTag(TAG_COLUMN_PLAYS).playsRing(s.look.accent, if (s.kind == Keeps.ARTISTS) (COVER / 2 + 3).dp else (COVER / 4 + 3).dp) else Modifier)
    }
