package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ytm.YtmFallback
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.flow.drop

internal const val TAG_TABLE_ROW = "table_row"
internal const val TAG_TABLE_NAMES = "table_names"
internal const val TAG_TABLE_MORE = "table_more"
internal const val TAG_TABLE_PLAY = "table_play"
internal const val TAG_TABLE_LIKE = "table_like"

/** The columns a table has: the number, the title with its artist, ✓, the length and ⋯ always; the others where the page is wide enough and there is something in them. */
internal class TableCols(val cover: Boolean, val artist: Boolean, val album: Boolean, val added: Boolean, val side: Dp) {
    companion object {
        /** dp of a page from where on it has the albums' column (an album's page: the artists'), and the days'. */
        const val ALBUM_FROM = 600f
        const val ADDED_FROM = 860f
        const val BIG_FROM = 900f

        /** [albumOf]: the page is an album, by this artist. */
        fun of(w: Float, songs: List<TableSong>, albumOf: String? = null) = TableCols(
            cover = albumOf == null,
            artist = albumOf != null && w >= ALBUM_FROM && songs.any { !ByLine.same(it.line, albumOf) },
            album = albumOf == null && w >= ALBUM_FROM && songs.any { it.item.albumName.isNotEmpty() },
            added = albumOf == null && w >= ADDED_FROM && songs.any { it.item.added > 0 },
            side = side(w),
        )

        /** The page's sides to the rows' ends; to what is written over them ([edge]). */
        fun side(w: Float): Dp = if (w >= ALBUM_FROM) 16.dp else 8.dp
        fun edge(w: Float): Dp = side(w) + 12.dp
    }
}

/** The quieter text on a table's page, the ground of a button there, a line. */
internal val Look.quiet: Color get() = text2
internal val Look.ground: Color get() = text.copy(alpha = if (dark) 0.10f else 0.065f)
internal val Look.line: Color get() = separator

/** What a table's rows need besides the table itself. */
internal class TableUse(val t: TrackTable, val cols: TableCols, val does: TableDoes, val liked: (TableSong) -> Boolean, val albumOf: String?,
                        /** The menu of a row, or of all that are picked where it is one of them; null: it has none. */
                        val menu: (TableSong) -> (() -> Unit)?,
                        /** The mouse's middle button on a row: it goes to the end of what plays. */
                        val middle: (TableSong) -> (() -> Unit),
                        /** The ♡ of a row; null: it can't be liked in the app. */
                        val like: (TableSong) -> (() -> Unit)?,
                        /** Something more under a row. */
                        val note: (@Composable (TableSong) -> Unit)?)

/**
 * A page with its songs in a table (docs/PC_REBUILD_PLAN.md §3.4): [head], what the page has [before] the songs, the
 * columns' names, the songs, what comes [after] them. Scrolled, the head folds into a thin row ([TableTop]).
 */
@Composable
internal fun TablePage(
    m: BrowseModel, a: BrowseActions, title: String, padding: PaddingValues, t: TrackTable, does: TableDoes, liked: (TableSong) -> Boolean, albumOf: String? = null,
    list: LazyListState = rememberLazyListState(), washed: Boolean = true, before: LazyListScope.() -> Unit = {}, after: LazyListScope.() -> Unit = {},
    head: @Composable () -> Unit,
) {
    val table = rememberTable(m, a, t, does, liked, list, albumOf)
    CompositionLocalProvider(LocalPageEdge provides TableCols.edge(pageW())) {
        TableFrame(rememberTableTop(table, title), list, padding.calculateBottomPadding(), if (!washed) 0 else if (rememberWin().h >= 760f) 360 else 280) {
            t.count(this) {
                item(key = "head") { head() }
                before()
                songs(table)
                after()
            }
        }
    }
}

/** What stands over [u] once the page's own head is gone. */
@Composable
internal fun rememberTableTop(u: TableUse, title: String): TableTop {
    val play by rememberUpdatedState { u.t.playAll(u.does) }
    return remember(u, title) { TableTop(u.t, title, u.cols.side, { play() }) { TableNames(u) } }
}

/** The table for a page of its own making: what [songs] lays, with the keyboard, the menu of several and the drag at work. */
@Composable
internal fun rememberTable(m: BrowseModel, a: BrowseActions, t: TrackTable, does: TableDoes, liked: (TableSong) -> Boolean, list: LazyListState, albumOf: String? = null,
                           note: (@Composable (TableSong) -> Unit)? = null): TableUse {
    val w = pageW()
    val songs = t.songs
    val cols = remember(w, songs, albumOf) { TableCols.of(w, songs, albumOf) }
    val desk = LocalDesk.current
    val scope = rememberCoroutineScope()
    val doesNow by rememberUpdatedState(does)
    val density = LocalDensity.current
    t.list = list
    SideEffect { t.px = density.density }
    val covered = LocalPagesCovered.current
    if (desk != null) DisposableEffect(desk, t, covered) {
        val keys: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { e -> covered?.invoke() != true && t.key(e, doesNow, scope) }
        desk.listen(keys)
        onDispose { desk.leave(keys) }
    }
    LaunchedEffect(t) { snapshotFlow { t.field.text.toString() }.drop(1).collect { t.toTop() } }
    // (songs in the mouse's hand at the list's edge: it goes on under them)
    val edge = t.drag?.edge ?: 0
    if (edge != 0) LaunchedEffect(t.drag, edge) {
        while (true) withFrameNanos { list.dispatchRawDelta(edge * TrackTable.ROW_DP * t.px / 7f); t.drag?.let { t.over(it.y) } }
    }
    if (desk?.toNow == true) {
        val now = LocalNowPlaying.current
        val place = remember(t.shown, now) { t.shown.indexOfFirst { i -> t.songs[i].let { s -> now?.matches(s.item) == true || s.plays !== s.item && now?.matches(s.plays) == true } } }
        if (place >= 0) LaunchedEffect(t, place) {
            // (the page has laid its rows by then, and what stands over them)
            repeat(2) { withFrameNanos {} }
            t.show(place)
            t.shown.getOrNull(place)?.let { t.press(t.songs[it].key) }
            desk.toNow = false
        }
    }
    var many by remember(t) { mutableStateOf(false) }
    if (many) SeveralMenu(m, a, t, does) { many = false }
    val itemMenu = LocalItemMenu.current
    return remember(t, cols, does, liked, albumOf, itemMenu, note) {
        TableUse(t, cols, does, liked, albumOf, { s ->
            val one: (() -> Unit)? = does.menu?.let { f -> { f(t.songs.indexOf(s)) } }
                ?: itemMenu?.takeIf { s.plays.isTrack || s.plays.type == com.oneuibook.siren.next.local.LocalLibrary.TYPE_TRACK || ItemMenu.isYtmSong(s.plays) }?.let { f -> does.rows?.let { more -> { m.menu.open(s.plays, more(t.songs.indexOf(s))) } } ?: { f(s.plays) } }
            if (one == null) null else ({
                if (s.key !in t.picked) t.press(s.key)
                if (t.picked.size > 1) many = true else one()
            })
        }, { s -> { m.menu.enqueue(a, s.plays, false) } }, { s -> UnifiedPlaylists.Entry.fromItem(s.item)?.takeIf { m.playlists != null }?.let { e -> { AppLike.toggle(m, e) } } }, note)
    }
}

/** The menu of the picked songs together. */
@Composable
private fun SeveralMenu(m: BrowseModel, a: BrowseActions, t: TrackTable, does: TableDoes, close: () -> Unit) {
    val places = t.pickedPlaces()
    val items = places.map { t.songs[it].plays }
    if (items.size < 2) { SideEffect(close); return }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    OverBars(m, "table_several") {
        val name = stringResource(R.string.upl_pick_count, items.size)
        MenuSheet("table_several:${items.size}", name, items.first().title, items.first().image, buildList {
            add(MenuEntry(stringResource(R.string.play), BIcon.PLAY_SMALL) { does.play(places, 0) })
            add(MenuEntry(stringResource(R.string.play_next), BIcon.PLAYLIST_GO) { m.menu.enqueueAll(a, items, true) })
            add(MenuEntry(stringResource(R.string.add_to_queue), BIcon.LIST) { m.menu.enqueueAll(a, items, false) })
            if (m.playlists != null) add(MenuEntry(stringResource(R.string.upl_add_track), BIcon.QUEUE) { m.menu.sharing = SharePick(items, name, items.first().image) })
            givable(ctx, items).let { l -> if (l.isNotEmpty()) add(giveEntry(ctx, m.menu, l, name, items.first().image)) }
            does.takeOut?.let { out -> add(MenuEntry(stringResource(does.outName), BIcon.CLOSE) { out(places.sorted()) }) }
        }, close)
    }
}

/** The items laid before the table's, counted: it finds its own rows by it. */
private class Counted(private val to: LazyListScope, var n: Int) : LazyListScope by to {
    override fun item(key: Any?, contentType: Any?, content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit) { n++; to.item(key, contentType, content) }
    override fun items(count: Int, key: ((index: Int) -> Any)?, contentType: (index: Int) -> Any?, itemContent: @Composable androidx.compose.foundation.lazy.LazyItemScope.(index: Int) -> Unit) {
        n += count
        to.items(count, key, contentType, itemContent)
    }
}

/** Lays [content], with a table's [songs] somewhere in it; [before]: items the list has already. */
internal fun TrackTable.count(to: LazyListScope, before: Int = 0, content: LazyListScope.() -> Unit) { head = -1; Counted(to, before).content() }

/** The columns' names and the songs under them; within [count]. */
internal fun LazyListScope.songs(u: TableUse) {
    val t = u.t
    if (t.songs.isEmpty()) return
    if (this is Counted) t.head = n
    item(key = TrackTable.HEAD) {
        Column(Modifier.padding(bottom = 4.dp)) { TableNames(u) }
    }
    val shown = t.shown
    itemsIndexed(shown, key = { _, i -> TrackTable.rowKey(t.songs[i].key) }, contentType = { _, _ -> TAG_TABLE_ROW }) { p, i ->
        // (a list that has just got shorter still asks for its last rows once)
        val s = t.songs.getOrNull(i) ?: return@itemsIndexed
        TableRow(u, s, p, p == shown.lastIndex)
    }
    if (t.finding) {
        if (shown.isEmpty()) item(key = "table_none") { Caption(stringResource(R.string.table_none)) }
        // (few songs left: the names stay where they are while a word is typed)
        item(key = "table_room") {
            Spacer(Modifier.fillParentMaxHeight().layout { x, c ->
                val h = (c.maxHeight - ((TrackTable.ROW_DP * shown.size + 80f) * density).toInt()).coerceAtLeast(0)
                val p = x.measure(c.copy(minHeight = h, maxHeight = h))
                layout(p.width, h) { p.place(0, 0) }
            })
        }
    }
}

private val NUMBER = 40.dp
private val ADDED = 100.dp
private val CHECK = 32.dp
private val LENGTH = 44.dp
private val MORE = 40.dp
/** The album's part of the row's room to the title's one. */
private const val ALBUM_PART = 0.52f

/** The columns' names; one pressed puts the songs in its order. */
@Composable
internal fun TableNames(u: TableUse) {
    val t = u.t
    val look = LocalLook.current
    val quiet = look.quiet
    val style = TextStyle(fontSize = 12.sp, color = quiet)
    @Composable fun name(by: TableSort, label: String, modifier: Modifier, end: Boolean = false, artistToo: Boolean = false, icon: BIcon? = null) {
        val on = t.sort == by || (artistToo && t.sort == TableSort.ARTIST)
        Row(modifier.fillMaxHeight().semantics { selected = on }, horizontalArrangement = if (end) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
            // (its light reaches a little out of its column, so its letters stand over the rows')
            Row(Modifier.offset(x = if (end) 0.dp else (-6).dp).height(24.dp).pressable(Press.ROW, { t.press(by, artistToo) }, tip = label.takeIf { icon != null }, mark = Mark.TABLE).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Icon(icon, if (on) look.text else quiet, Modifier.size(14.dp).semantics { contentDescription = label })
                else BasicText(label, style = if (on) style.copy(color = look.text) else style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (on) Icon(BIcon.CHEVRON_UP, look.text, Modifier.padding(start = 3.dp).size(11.dp).rotate(if (t.down) 180f else 0f))
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = u.cols.side).testTag(TAG_TABLE_NAMES)) {
        Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(NUMBER), contentAlignment = Alignment.Center) { BasicText("#", style = style) }
            val byArtist = t.sort == TableSort.ARTIST && !u.cols.artist
            name(TableSort.TITLE, stringResource(if (byArtist) R.string.sort_artist else R.string.sort_title), Modifier.weight(1f), artistToo = !u.cols.artist)
            if (u.cols.artist) name(TableSort.ARTIST, stringResource(R.string.sort_artist), Modifier.weight(ALBUM_PART))
            if (u.cols.album) name(TableSort.ALBUM, stringResource(R.string.search_kind_album), Modifier.weight(ALBUM_PART))
            if (u.cols.added) name(TableSort.ADDED, stringResource(R.string.table_added), Modifier.width(ADDED))
            name(TableSort.LENGTH, stringResource(R.string.sort_duration), Modifier.width(CHECK + LENGTH + 6.dp), end = true, icon = BIcon.CLOCK)
            Spacer(Modifier.width(MORE - 6.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(look.line))
    }
}

private val ROW = RoundedCornerShape(8.dp)

/** dp the mouse goes with a row before it is taken along, and ms between a double click's two. */
private val LIFT = 5.dp
private const val TWICE_MS = 500L

/**
 * A song: the mouse's press picks it and the second one plays it, its right button and ⋯ open its menu, and drawn aside it
 * goes to another place where the list is the user's own. A finger's tap plays it, held it opens the menu.
 */
@Composable
private fun TableRow(u: TableUse, s: TableSong, place: Int, last: Boolean) {
    val t = u.t
    val look = LocalLook.current
    val desk = LocalDesk.current
    val now = LocalNowPlaying.current
    val it = s.item
    val pick = LocalSongPick.current
    val entry = if (pick != null) remember(it) { UnifiedPlaylists.Entry.fromItem(it) } else null
    val picking = pick != null && entry != null
    val on = if (picking) pick!!.has(entry!!.uri) else s.key in t.picked
    val active = now?.matches(it) == true || (s.plays !== it && now?.matches(s.plays) == true)
    val ahead = if (s.plays.isTrack) aheadOf(s.plays.uri) else YtmFallback.Ahead.PLAYS
    val faint = if (!active && isAway(s.plays.id)) aheadAlpha(YtmFallback.Ahead.CANT) else aheadAlpha(ahead)
    val mouse = remember { MouseOver() }
    val over = isOver(mouse)
    var focusIn by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (held) Press.ROW else 1f, tween(if (held) 100 else 260), label = "row")
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val pin = LocalPinnableContainer.current
    val menu = if (picking) null else u.menu(s)
    val play = { t.play(s.key, u.does) }
    val playSays = stringResource(R.string.a11y_play)
    val press by rememberUpdatedState { if (picking) { pick!!.toggle(entry!!); Unit } else play() }
    val menuNow by rememberUpdatedState(menu)
    val picksNow by rememberUpdatedState(picking)
    val moves by rememberUpdatedState(u.does.move != null && t.own)
    var at by remember { mutableStateOf<LayoutCoordinates?>(null, androidx.compose.runtime.neverEqualPolicy()) }
    val quiet = look.quiet
    // (played from the user's other device right now: it does play)
    val gone = s.gone && !active
    val ink = if (gone) look.text3 else look.text
    val soft = if (gone) look.text3 else quiet
    val says = stringResource(R.string.play)

    if (t.focusAt == s.key) LaunchedEffect(Unit) { runCatching { focus.requestFocus() }; t.focusAt = null }

    Column(Modifier.padding(horizontal = u.cols.side)) {
        s.over?.takeIf { t.own }?.let { BasicText(it, Modifier.padding(start = 8.dp, top = if (place == 0) 4.dp else 16.dp, bottom = 6.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = quiet)) }
        Row(Modifier.fillMaxWidth().height(TrackTable.ROW_DP.dp).testTag(TAG_TABLE_ROW)
            .drawWithContent {
                drawContent()
                val gap = t.drag?.gap ?: -1
                if (gap == place || (last && gap == place + 1)) {
                    val h = 2.dp.toPx()
                    drawRoundRect(look.accent, Offset(0f, if (gap == place) -h / 2 else size.height - h / 2), Size(size.width, h), CornerRadius(h / 2))
                }
            }
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (t.drag?.keys?.contains(s.key) == true) 0.4f else 1f }
            .onGloballyPositioned { c -> at = c }
            .overWith(mouse)
            .background(if (on) look.accent.copy(alpha = if (look.dark) 0.24f else 0.13f) else Color.Transparent, ROW)
            .mark(Mark.TABLE, menu = menu, middle = if (picking) null else u.middle(s))
            .semantics(mergeDescendants = true) { selected = on; onClick(says) { press(); true } }
            .focusRequester(focus).onFocusChanged { f ->
                focusIn = f.hasFocus
                if (f.isFocused) { t.at(s.key); t.focused = true } else if (t.cursor == s.key && !f.hasFocus) t.focused = false
            }.focusable()
            .pointerInput(t, s.key) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val buttons = currentEvent.buttons
                    if (down.type != PointerType.Mouse) { finger({ held = it }, { menuNow }) { press() }; return@awaitEachGesture }
                    if (!buttons.isPrimaryPressed) return@awaitEachGesture
                    down.consume()
                    // (the keys are the table's from here, not the button's that was pressed before)
                    focusManager.clearFocus()
                    if (picksNow) { press(); return@awaitEachGesture }
                    val ctrl = currentEvent.keyboardModifiers.isCtrlPressed
                    val shift = currentEvent.keyboardModifiers.isShiftPressed
                    if (!ctrl && !shift && t.twice(s.key, down.uptimeMillis, TWICE_MS)) { press(); return@awaitEachGesture }
                    // (one of several, pressed to take them all along: it is the only one once the mouse is let go in its place)
                    val later = !ctrl && !shift && s.key in t.picked && t.picked.size > 1
                    if (!later) t.press(s.key, ctrl, shift)
                    var lifted = false
                    var hold: androidx.compose.ui.layout.PinnableContainer.PinnedHandle? = null
                    fun carry(c: PointerInputChange) {
                        val p = at?.takeIf { x -> x.isAttached }?.localToRoot(c.position) ?: return
                        desk?.carried?.at = p
                        t.over(p.y - t.pageTop)
                    }
                    try {
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { x -> x.id == down.id } ?: break
                            if (!c.pressed) {
                                c.consume()
                                if (lifted) t.drop(u.does) else if (later) t.press(s.key)
                                break
                            }
                            if (!lifted && moves && (c.position - down.position).getDistance() > LIFT.toPx()) {
                                lifted = true
                                hold = pin?.pin()
                                t.lift(s.key)
                                desk?.carried = Desk.Carried(it.title, t.drag?.keys?.size ?: 1)
                            }
                            if (lifted) { c.consume(); carry(c) }
                        }
                    } finally {
                        if (lifted) { t.putBack(); desk?.carried = null; hold?.release() }
                    }
                }
            }
            , verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(NUMBER), contentAlignment = Alignment.Center) {
                when {
                    over && !picking && t.drag == null -> Icon(BIcon.PLAY_SMALL, look.text, Modifier.size(32.dp).testTag(TAG_TABLE_PLAY).semantics { contentDescription = playSays }.pressable(Press.ICON, play, mark = Mark.NONE), size = 15f)
                    active -> PlayingBars(now!!.playing, look.accent, Modifier.size(20.dp), step = 100)
                    // (an album's songs keep their track numbers; any other list is counted as it is shown)
                    else -> BasicText(if (u.albumOf != null) s.number else (place + 1).toString(), style = TextStyle(fontSize = 13.sp, color = soft), maxLines = 1)
                }
            }
            Row(Modifier.weight(1f).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (u.cols.cover) Art(if (active) now!!.lentArt ?: it.image else it.image, Modifier.padding(end = 10.dp).size(32.dp).alpha(faint), RoundedCornerShape(5.dp), px = 96)
                Column(Modifier.weight(1f).alpha(faint)) {
                    BasicText(it.title, style = TextStyle(fontSize = 14.sp, lineHeight = 17.5.sp, color = if (active) look.accent else ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = if (u.albumOf != null && (u.cols.artist || remember(s.line, u.albumOf) { ByLine.same(s.line, u.albumOf) })) "" else s.line
                    if (line.isNotEmpty() || s.marks.isNotEmpty() || it.explicit) Row(verticalAlignment = Alignment.CenterVertically) {
                        if (s.marks.isNotEmpty()) SourceMarks(s.marks, 13.dp, Modifier.padding(end = 5.dp))
                        if (it.explicit) ExplicitMark(Modifier.padding(end = 5.dp))
                        BasicText(line, style = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, color = soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                AheadMark(ahead, quiet)
                NetMark(it.id)
            }
            if (u.cols.artist) Cell(s.line, soft, Modifier.weight(ALBUM_PART))
            if (u.cols.album) Cell(it.albumName, soft, Modifier.weight(ALBUM_PART))
            if (u.cols.added) Cell(if (it.added > 0) dayOf(it.added) else "", soft, Modifier.width(ADDED))
            // (what the row's own buttons are is there all the time, for the keyboard to go to)
            val more = over || on || focusIn || desk?.mouse != true
            Box(Modifier.width(CHECK), contentAlignment = Alignment.Center) {
                val has = u.liked(s)
                val like = if (picking || s.gone) null else u.like(s)
                if (has || like != null) {
                    val name = stringResource(if (has) R.string.unlike else R.string.a11y_like)
                    Icon(if (has) BIcon.HEART_FILL else BIcon.HEART, if (has) look.accent else quiet, Modifier.size(28.dp).testTag(TAG_TABLE_LIKE).graphicsLayer { alpha = if (has || (over && !picking)) 1f else 0f }
                        .then(if (like != null) Modifier.pressable(Press.ICON, like, tip = name) else Modifier).semantics { if (has && like == null) contentDescription = name }, size = 15f)
                }
            }
            BasicText(if (it.durationMs > 0) AlbumHead.length(it.durationMs) else "", Modifier.width(LENGTH), style = TextStyle(fontSize = 13.sp, color = soft, textAlign = TextAlign.End), maxLines = 1)
            if (picking) PickBox(on, pick!!.inPlaylist(entry!!.uri))
            else Box(Modifier.width(MORE), contentAlignment = Alignment.CenterEnd) {
                if (menu != null) Icon(BIcon.MORE, look.text, Modifier.size(32.dp).testTag(TAG_TABLE_MORE).graphicsLayer { alpha = if (more) 1f else 0f }
                    .pressable(Press.ICON, menu, tip = stringResource(R.string.a11y_more)), size = 16f)
            }
        }
        u.note?.invoke(s)
    }
}

@Composable
private fun RowScope.Cell(text: String, color: Color, modifier: Modifier) =
    BasicText(text, modifier.padding(end = 12.dp), style = TextStyle(fontSize = 13.sp, color = color), maxLines = 1, overflow = TextOverflow.Ellipsis)

/** A finger on a row: a tap plays, a hold opens the menu, and drawn away the list goes with it. */
private suspend fun AwaitPointerEventScope.finger(held: (Boolean) -> Unit, menu: () -> (() -> Unit)?, tap: () -> Unit) {
    held(true)
    try {
        val up = try {
            withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
        } catch (_: PointerEventTimeoutCancellationException) {
            val open = menu() ?: return
            open()
            held(false)
            while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break }
            return
        } ?: return
        up.consume()
        tap()
    } finally { held(false) }
}

/** The day of [ms] as a list says it: "오늘", "3일 전", "12월 9일", "2024. 3. 5.". */
@Composable
internal fun dayOf(ms: Long): String {
    val day = remember(ms) { Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate() }
    val today = LocalDate.now()
    val ago = ChronoUnit.DAYS.between(day, today)
    return when {
        ago <= 0 -> stringResource(R.string.day_today)
        ago == 1L -> stringResource(R.string.day_yesterday)
        ago < 7 -> stringResource(R.string.days_ago, ago.toInt())
        else -> {
            val how = stringResource(if (day.year == today.year) R.string.day_date else R.string.day_date_year)
            remember(day, how) { day.format(DateTimeFormatter.ofPattern(how, Locale.getDefault())) }
        }
    }
}
