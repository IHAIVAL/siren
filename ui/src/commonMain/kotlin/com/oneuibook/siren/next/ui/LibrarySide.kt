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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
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
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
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
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.keysOf
import com.oneuibook.siren.next.browse.likedCount
import com.oneuibook.siren.next.browse.likedPlace
import com.oneuibook.siren.next.browse.newPlaylist
import com.oneuibook.siren.next.browse.plays
import com.oneuibook.siren.next.browse.playsFrom
import com.oneuibook.siren.next.browse.playsRing
import com.oneuibook.siren.next.browse.rememberKept
import com.oneuibook.siren.next.browse.rememberLikes
import com.oneuibook.siren.next.browse.roundTint
import com.oneuibook.siren.next.browse.underName
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.frosted
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

internal const val TAG_COLUMN = "library_column"
/** One of its places (홈, 탐색 …), named or as an icon; the search field at its top, and 🔍 in its place on the rail. */
internal const val TAG_COLUMN_PLACE = "library_column_place"
internal const val TAG_COLUMN_SEARCH = "library_column_search"
internal const val TAG_COLUMN_FIND = "library_column_find"
/** The button that folds it to the rail and out again ([ColumnFold]). */
internal const val TAG_COLUMN_FOLD = "library_column_fold"
/** One of the user's lists in it, the liked songs over them, and what plays of these. */
internal const val TAG_COLUMN_LIST = "library_column_list"
internal const val TAG_COLUMN_LIKED = "library_column_liked"
internal const val TAG_COLUMN_PLAYS = "library_column_plays"

/** The room round its card, dp: at the window's side, over it under the status bar, and to the page. */
private const val SIDE = PlayBar.SIDE
private const val TOP = 8f
private const val GAP = 6f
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
 * the way moves and fades them, and composes nothing. The user turns the one into the other too, and on a
 * foldable it leaves for the player ([ColumnFold]).
 *
 * [h]: the pages' height, dp; [page]: how wide a page is beside it, another with every frame the handle moves; [beside]: how wide one is
 * once the player stands where a column that leaves was; [song]: there is one, so that with the player down it ends
 * over the row that plays ([PlayBar]).
 */
@Composable
internal fun LibrarySide(app: SirenApp, a: BrowseActions, way: ColumnWay, win: WindowSpec, h: Float, page: () -> Float, beside: () -> Float, song: Boolean, back: HazeState, raise: () -> Int) =
    // (a step between, that reads nothing: the pages' box is composed for every width the handle gives it, and what is called
    // straight from there is composed along as soon as anything it derives a value from has moved, another value or not)
    Side(app, a, way, win, h, page, beside, song, back, raise)

@Composable
private fun Side(app: SirenApp, a: BrowseActions, way: ColumnWay, win: WindowSpec, h: Float, page: () -> Float, beside: () -> Float, song: Boolean, back: HazeState, raise: () -> Int) {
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
    val foot by remember(m, way) { computedStateOf { m.tab == Tab.SEARCH && way.rail } }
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
        foot = if (song) PlayBar.room(win) - PlayBar.foot(win) else 0f,
        // (open over the page it goes with what is picked in it)
        go = { p -> fold.shut(); if (NavTabs.tabOf(p) != m.tab) Haptics.play(view, Haptics.Kind.TAB); m.go(p) },
        open = { x -> fold.shut(); m.show(Tab.LIBRARY, emptyList()); m.openItem(x.item, null) },
        turn = fold::turn, turns = { way.turns }, gone = fold::shut)
    val glow = heard.glow
    CompositionLocalProvider(LocalLook provides look) {
        if (fold.leaves) {
            if (fold.over) Shuts(fold)
            ColumnButton(fold, high = m.previewing)
        }
        // (laid out as high as it is without the row, and cut by its shape alone: no list and no blur is made anew on the player's way)
        val played = animateFloatAsState(if (song) 1f else 0f, tween(280), label = "row")
        val shape = remember(win, way) { CutCard(PlayBar.ROUND) { (PlayBar.room(win) - PlayBar.foot(win)) * way.foot() * played.value } }
        Box(Modifier.layout { p, c ->
            val top = (win.insets.top + TOP).dp.roundToPx()
            val foot = PlayBar.foot(win).dp.roundToPx()
            val o = p.measure(Constraints.fixed((way.width() - SIDE - GAP).dp.roundToPx(), (c.maxHeight - top - foot).coerceAtLeast(0)))
            layout(c.maxWidth, c.maxHeight) { way.gone().let { if (it < 1f) o.place((SIDE.dp.toPx() - (SIDE.dp.toPx() + o.width) * it).roundToInt(), top) } }
        }.testTag(TAG_COLUMN).semantics { set(ColumnFoot) { shape.cut() } }.frosted(back, shape, dark, wash = glow).pointerInput(Unit) { }) {
            WhileSeen({ way.names() > 0f }, Modifier.wide(LibraryColumn.NAMED_W - SIDE - GAP).graphicsLayer { alpha = ((way.names() - 0.4f) / 0.6f).coerceIn(0f, 1f) }) {
                Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 12.dp)) {
                    Field(pen, look, searchOn, field = !low, went = fold::shut)
                    Spacer(Modifier.height(8.dp))
                    Names(side, a, names, Modifier.weight(1f)) { k -> kind = k; m.prefs.edit().putString(PREF_KIND, k).apply() }
                }
            }
            WhileSeen({ way.names() < 1f }, Modifier.wide(LibraryColumn.RAIL_W - SIDE - GAP).graphicsLayer { alpha = (1f - way.names() / 0.6f).coerceIn(0f, 1f) }) {
                Icons(side, icons, searchOn) { if (searchOn && m.stack().isEmpty()) pen.write() else { if (!searchOn) Haptics.play(view, Haptics.Kind.TAB); m.show(Tab.SEARCH, emptyList()) } }
            }
        }
        // (folded with the player down it stands over the row that plays)
        // (where the column leaves, it goes to the middle of what will be the page's half as that has gone)
        if (low) {
            val rail = Dock.footField(LibraryColumn.RAIL_W, page(), h, win.insets.bottom)
            val at = if (fold.away) Dock.footField(0f, beside(), h, win.insets.bottom) else rail
            val from = if (!fold.folded) at.cx else if (fold.away) LibraryColumn.RAIL_W + (win.w - LibraryColumn.RAIL_W) / 2f else rail.cx
            val to = if (fold.leaves) beside() / 2f else from
            SearchPill(pen, at, searchNow, back, glow,
                Modifier.offset { IntOffset((from + (to - from) * fold.cleared() - at.cx).dp.roundToPx(), -maxOf(raise(), way.lift(win, song).dp.roundToPx())) })
        }
    }
}

/**
 * The button at the page's head that opens the column a foldable's player has sent away ([ColumnFold.over]), as large as the
 * page's own back button and on its line: the page's title and that button make room for it ([PageHead.lead]). It comes as
 * the column goes. [high]: the page is the previews', whose head stands a little higher.
 */
internal object ColumnButton {
    const val X = 16f
    const val SIZE = 44f
    /** What it takes of a page's head, dp. */
    const val ROOM = SIZE + 4f
    const val TAG = "library_column_button"

    @Composable
    operator fun invoke(fold: ColumnFold, high: Boolean) {
        val look = LocalLook.current
        val name = stringResource(R.string.column_unfold)
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + (if (high) 10 else 15).dp
        Box(Modifier.layout { m, c -> m.measure(c.copy(minWidth = 0, minHeight = 0)).let { p -> layout(c.maxWidth, c.maxHeight) { if (fold.cleared() > 0f) p.place(X.dp.roundToPx(), top.roundToPx()) } } }
            .graphicsLayer { alpha = fold.cleared() }.size(SIZE.dp).testTag(TAG).pressable(Press.ICON, fold::show, name).semantics { contentDescription = name }
            .background(roundTint(look), SquircleShape), contentAlignment = Alignment.Center) { Icon(BIcon.COLUMN, look.text, Modifier.size(24.dp), size = 20f) }
    }
}

/** Beside the column that is open over the page: a finger there shuts it and does nothing else, and so does Back. */
@Composable
private fun Shuts(fold: ColumnFold) {
    val menu = LocalMenus.current
    val name = stringResource(R.string.column_fold)
    BackHandler(enabled = menu?.open != true) { fold.shut() }
    Box(Modifier.fillMaxSize().testTag(TAG_COLUMN_SHUTS).semantics { contentDescription = name; onClick { fold.shut(); true } }
        .pointerInput(fold) { awaitEachGesture { awaitFirstDown().consume(); fold.shut() } })
}
internal const val TAG_COLUMN_SHUTS = "library_column_shuts"

/** What both of its forms show. [at]: which of its rows is the page that is open; [foot]: the room its lists leave for the row under them, dp; [go]: to a place; [open]: one of the lists; [turn]: folds it and unfolds it, where that does something ([turns]); [gone]: something was picked. */
private class ColumnShows(val m: BrowseModel, val look: Look, val kind: String, val kept: Kept, val liked: Route.Listing, val heard: Heard, val at: String?,
                   val places: List<String>, val foot: Float, val go: (String) -> Unit, val open: (KeptItem) -> Unit, val turn: () -> Unit, val turns: () -> Boolean, val gone: () -> Unit) {
    fun on(place: String) = at == null && NavTabs.tabOf(place) == m.tab
    fun liked() { gone(); m.show(Tab.LIBRARY, listOf(liked)) }
    val likedPlays: Boolean get() = heard.from?.let(::likedPlace) == true
    /** The ground under where the user is. */
    val here: Color get() = look.accent.copy(alpha = if (look.dark) 0.24f else 0.14f)
    val under: Color get() = ground(look)
}

/** A card with round corners, [cut] dp of whose foot are not there now: asked as it is drawn. */
private class CutCard(val round: Float, val cut: () -> Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        Outline.Rounded(RoundRect(0f, 0f, size.width, (size.height - cut().dp.toPx()).coerceAtLeast(0f), CornerRadius(round.dp.toPx())))
    }
}
/** That, dp, for the checks. */
internal val ColumnFoot = SemanticsPropertyKey<() -> Float>("ColumnFoot")

private fun ground(look: Look) = look.text.copy(alpha = if (look.dark) 0.10f else 0.06f)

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
private fun Field(pen: SearchPen, look: Look, searchOn: Boolean, field: Boolean, went: () -> Unit) {
    val m = pen.m
    val then by rememberUpdatedState(went)
    fun page() { then(); m.show(Tab.SEARCH, emptyList()) }
    val input = LocalInputModeManager.current
    // (a keyboard's Tab on its way through the window opens nothing; the first letter does)
    LaunchedEffect(pen) { snapshotFlow { pen.typing.focused }.collect { if (it && m.tab != Tab.SEARCH && input.inputMode != InputMode.Keyboard) page() } }
    LaunchedEffect(pen) { snapshotFlow { m.search.text }.drop(1).collect { if (it.isNotEmpty() && pen.typing.focused) page() } }
    val typed by remember(m) { computedStateOf { m.search.text.isNotEmpty() } }
    val close = animateFloatAsState(if (searchOn || typed) 1f else 0f, tween(Dock.SEARCH_MS, easing = EMPHASIZED), label = "close")
    val at = LBox(0f, 0f, LibraryColumn.NAMED_W - SIDE - GAP - 20f, 46f)
    Box(Modifier.fillMaxWidth().height(46.dp).testTag(TAG_COLUMN_SEARCH).background(ground(look), RoundedCornerShape(Dock.CARD_R.dp))
        // (on its letters while it is written in already, over a page opened from the results)
        .pointerInput(pen) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); if (pen.typing.focused && m.tab == Tab.SEARCH) page() } }
        .pointerInput(pen) { detectTapGestures {
            val x = it.x / density
            if (x >= at.r - Dock.SEARCH_CLOSE_W && close.value > 0.5f) pen.tap(x, at) else { page(); pen.write() }
        } }) {
        Canvas(Modifier.fillMaxSize()) { with(pen) { marks(at, close.value, glyph = 1f) } }
        if (field) pen.Field(at, SHOWN, Modifier) { 0f }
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
    LazyColumn(modifier.fillMaxWidth(), list, PaddingValues(bottom = (12f + s.foot).dp)) {
        items(s.places.size, key = { "place:" + s.places[it] }, contentType = { "place" }) { i ->
            val p = s.places[i]
            val on = s.on(p)
            val ink = if (on) look.accent else look.text
            Row(Modifier.fillMaxWidth().height(48.dp).testTag(TAG_COLUMN_PLACE).pressable(Press.ROW, { s.go(p) }).semantics { selected = on }
                .background(if (on) s.here else Color.Transparent, RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(NavTabs.icon(p, m.mode), ink, Modifier.size(24.dp), size = 20f)
                Words(stringResource(NavTabs.label(p, m.mode)), ink(15f, ink, if (on) FontWeight.SemiBold else FontWeight.Medium), Modifier.padding(start = 14.dp))
            }
        }
        item(key = "head") {
            val root = m.tab == Tab.LIBRARY && m.stack().isEmpty()
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(48.dp).pressable(Press.ROW, { m.show(Tab.LIBRARY, emptyList()) }).semantics { selected = root }.padding(start = 12.dp), contentAlignment = Alignment.CenterStart) {
                    Words(stringResource(R.string.tab_library), ink(16f, if (root) look.accent else look.text, FontWeight.Bold))
                }
                val make = stringResource(R.string.upl_create)
                Box(Modifier.size(48.dp).pressable(Press.ICON, { newPlaylist(m) }, make).semantics { contentDescription = make }, contentAlignment = Alignment.Center) { Icon(BIcon.PLUS, look.text2, Modifier.size(24.dp), size = 16f) }
                val fold = stringResource(R.string.column_fold)
                Box(Modifier.size(48.dp).testTag(TAG_COLUMN_FOLD).pressable(Press.ICON, s.turn, fold).semantics { contentDescription = fold }, contentAlignment = Alignment.Center) { Icon(BIcon.COLUMN, look.text2, Modifier.size(24.dp), size = 19f) }
            }
        }
        item(key = "kinds") {
            FlowRow(Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        if (s.kept.failed != null || s.kept.lost) item(key = "again") { Link(look, R.string.retry) { s.kept.again() } }
        s.kept.signIn?.let { from ->
            item(key = "signIn") { Link(look, if (from == Source.YTM) R.string.ytm_signin else R.string.connect_spotify) { if (from == Source.YTM) a.signIn(from) else a.login() } }
        }
    }
}

@Composable
private fun Link(look: Look, text: Int, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().height(48.dp).pressable(Press.ROW, onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) { Words(stringResource(text), ink(14.5f, look.accent, FontWeight.Medium)) }

/** One of the user's lists: its cover, its name and under it what it is. */
@Composable
private fun Listed(s: ColumnShows, name: String, under: String, on: Boolean, plays: Boolean, bars: Boolean, onClick: () -> Unit, onLong: (() -> Unit)?, tag: String, art: @Composable () -> Unit) {
    val look = s.look
    Row(Modifier.fillMaxWidth().height(58.dp).testTag(tag).pressable(Press.ROW, onClick, onLong = onLong).semantics { selected = on }
        .background(if (on) s.under else Color.Transparent, RoundedCornerShape(16.dp)).padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        art()
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Words(name, ink(14.5f, if (plays) look.accent else look.text, if (on) FontWeight.SemiBold else FontWeight.Medium))
            Words(under, ink(12.5f, look.text2), Modifier.padding(top = 2.dp))
        }
        // (ten pictures a second, as in the PC's table: it is there for as long as the music is)
        if (plays) Box(Modifier.padding(start = 6.dp).testTag(TAG_COLUMN_PLAYS)) { PlayingBars(bars, look.accent, Modifier.size(20.dp), step = 100) }
    }
}

/** The column as a rail: 🔍, the places' icons, and the covers. */
@Composable
private fun Icons(s: ColumnShows, list: LazyListState, searchOn: Boolean, find: () -> Unit) {
    val m = s.m
    val look = s.look
    val rows = s.kept.rows.orEmpty()
    val keys = remember(rows) { keysOf(rows) }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = 6.dp, bottom = (8f + s.foot).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "unfold") { Unfold(s) }
        item(key = "find") { Spot(s, BIcon.SEARCH, stringResource(R.string.search), searchOn && s.at == null, TAG_COLUMN_FIND, find) }
        items(s.places.size, key = { "place:" + s.places[it] }, contentType = { "place" }) { i ->
            val p = s.places[i]
            Spot(s, NavTabs.icon(p, m.mode), stringResource(NavTabs.label(p, m.mode)), s.on(p), TAG_COLUMN_PLACE) { s.go(p) }
        }
        item(key = "line") { Box(Modifier.padding(vertical = 8.dp).size(26.dp, 1.dp).background(look.text.copy(alpha = 0.16f))) }
        if (s.kind == Keeps.PLAYLISTS) item(key = Keeps.LIKED, contentType = "list") {
            Cover(s, s.liked.title, s.at == s.liked.kind, s.likedPlays, { s.liked() }, null, TAG_COLUMN_LIKED) { mod -> LikedTile(mod.size(COVER.dp).clip(RoundedCornerShape((COVER / 4).dp)), COVER / 2) }
        }
        items(rows.size, key = { keys[it] }, contentType = { "list" }) { i ->
            val x = rows[i]
            Cover(s, x.item.title, s.at == x.place, x.plays(s.heard.from), { s.open(x) }, { m.menu.open(x.item) }, TAG_COLUMN_LIST) { mod -> KeptArt(x, s.kind, COVER, (COVER / 4).dp, mod, marked = false) }
        }
    }
}

/** A finger's room on the rail: all of its card's width. */
@Composable
private fun Spot(s: ColumnShows, icon: BIcon, name: String, on: Boolean, tag: String, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().height(52.dp).testTag(tag).pressable(Press.ICON, onClick, name).semantics { contentDescription = name; selected = on }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(48.dp).background(if (on) s.here else Color.Transparent, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, if (on) s.look.accent else s.look.text, Modifier.size(24.dp), size = 20f)
        }
    }

/** Faint, and nothing to press, where the player beside it leaves no room for its names. */
@Composable
private fun Unfold(s: ColumnShows) {
    val name = stringResource(R.string.column_unfold)
    if (s.turns()) Spot(s, BIcon.COLUMN, name, false, TAG_COLUMN_FOLD, s.turn)
    else Box(Modifier.fillMaxWidth().height(52.dp).testTag(TAG_COLUMN_FOLD).semantics { contentDescription = name; disabled() }, contentAlignment = Alignment.Center) {
        Icon(BIcon.COLUMN, s.look.text.copy(alpha = 0.3f), Modifier.size(24.dp), size = 20f)
    }
}

@Composable
private fun Cover(s: ColumnShows, name: String, on: Boolean, plays: Boolean, onClick: () -> Unit, onLong: (() -> Unit)?, tag: String, art: @Composable (Modifier) -> Unit) =
    Box(Modifier.fillMaxWidth().height(56.dp).testTag(tag).pressable(Press.ICON, onClick, name, onLong).semantics { contentDescription = name; selected = on }, contentAlignment = Alignment.Center) {
        if (on) Box(Modifier.size(54.dp).background(s.under, RoundedCornerShape(16.dp)))
        art(if (plays) Modifier.testTag(TAG_COLUMN_PLAYS).playsRing(s.look.accent, if (s.kind == Keeps.ARTISTS) (COVER / 2 + 3).dp else (COVER / 4 + 3).dp) else Modifier)
    }
