package com.oneuibook.siren.next.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import com.oneuibook.siren.next.browse.HomeCount
import com.oneuibook.siren.next.browse.HomeRowAt
import com.oneuibook.siren.next.browse.HomeSift
import com.oneuibook.siren.next.browse.LocalHomeRow
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.CoverCard
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.HomePage
import com.oneuibook.siren.next.browse.HomePart
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalCardBack
import com.oneuibook.siren.next.browse.LocalCardGlass
import com.oneuibook.siren.next.browse.LocalHomeWash
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPageHead
import com.oneuibook.siren.next.browse.LocalPageLife
import com.oneuibook.siren.next.browse.LocalPageW
import com.oneuibook.siren.next.browse.LocalPageWNow
import com.oneuibook.siren.next.browse.LocalPicture
import com.oneuibook.siren.next.browse.LocalPillPlace
import com.oneuibook.siren.next.browse.LocalSplitMove
import com.oneuibook.siren.next.browse.LocalTileGrow
import com.oneuibook.siren.next.browse.LocalWash
import com.oneuibook.siren.next.browse.LocalWashBreath
import com.oneuibook.siren.next.browse.OnSmallGround
import com.oneuibook.siren.next.browse.PageHead
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.RECENT_STANDINS
import com.oneuibook.siren.next.browse.Rail
import com.oneuibook.siren.next.browse.SectionTitle
import com.oneuibook.siren.next.browse.Skeleton
import com.oneuibook.siren.next.browse.UnifiedHomePage
import com.oneuibook.siren.next.browse.UnifiedRow
import com.oneuibook.siren.next.browse.albumWash
import com.oneuibook.siren.next.browse.homeItems
import com.oneuibook.siren.next.browse.pageGround
import com.oneuibook.siren.next.browse.rememberHomeList
import com.oneuibook.siren.next.browse.rememberRailDp
import com.oneuibook.siren.next.browse.rememberSpotifyRows
import com.oneuibook.siren.next.browse.rememberUnifiedRows
import com.oneuibook.siren.next.look.glassSource
import com.oneuibook.siren.next.state.Source
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay

/*
 * 설정 > 홈·탐색 화면: home's rows on a board, each a card with the row itself drawn small, a handle to drag it by and an eye
 * that hides it; on a wide page home stands beside it (user 12-26 "ㅇㅇ" to the picture of it; docs/DESIGN.md §12). What is
 * drawn small is home's own ([rememberSpotifyRows], [rememberUnifiedRows], the home pages), as a picture that asks
 * nothing of a service ([LocalPicture]).
 */

/** The board's sizes, dp. */
internal object BoardSize {
    const val CARD_H = 100f
    const val GAP = 8f
    /** Between a card and the page's edge. */
    const val SIDE = 16f
    const val CARD_MAX = 560f
    /** The small row: from the card's left, from its top and foot, and what is kept free for the eye. */
    const val MINI_X = 35f
    const val MINI_Y = 6f
    const val MINI_H = CARD_H - 2 * MINI_Y
    const val EYE_ROOM = 86f
    /** Of that, for the two buttons that move the card. */
    const val WAYS = 40f
    /** How much smaller a row is drawn. */
    const val SMALLEST = 0.44f
    const val LARGEST = 0.66f
    const val HIDDEN = 0.32f
    /** A page at least this wide and high has home at its left. */
    const val WIDE_W = PlayerPreviewSize.WIDE_PAGE
    const val WIDE_H = 480f
    /** The hint's line over the first card, with the room around it. */
    const val HINT = 40f

    fun wide(pageW: Float, pageH: Float) = pageW >= WIDE_W && pageH >= WIDE_H
    /** The small row's width in a card [card] wide, for a home [pageW] wide. */
    fun mini(card: Float, pageW: Float) = minOf(card - MINI_X - EYE_ROOM, pageW * LARGEST)
    fun scale(mini: Float, pageW: Float) = (mini / pageW).coerceIn(SMALLEST, LARGEST)
}

internal const val TAG_BOARD_CARD = "home_board_card:"
internal const val TAG_BOARD_MINI = "home_board_mini"
internal const val TAG_BOARD_EYE = "home_board_eye"
internal const val TAG_BOARD_WAYS = "home_board_ways"
internal const val TAG_HOME_PREVIEW = "home_preview"

/** What the board and the home beside it share: one for as long as the page is open, whatever its size becomes. */
@Stable
internal class HomeBoard(val scroll: DragScroll) {
    var pageW by mutableFloatStateOf(0f)
    var pageH by mutableFloatStateOf(0f)
    /** Home stands at the page's left. */
    var wide by mutableStateOf(false)
    /** The row moved or switched last, and how many times one was. */
    var touched by mutableStateOf<Pair<String, Int>?>(null)
        private set
    fun touch(id: String) { touched = id to (touched?.second ?: 0) + 1 }
}

/** The home whose rows can be set: Spotify's or the unified one. */
private fun settable(m: BrowseModel) = m.unified || m.source == Source.SPOTIFY || m.source == Source.LOCAL && m.local == null

@Composable
internal fun rememberHomeBoard(m: BrowseModel, list: LazyListState, pageW: Float, pageH: Float): HomeBoard {
    val board = remember(list) { HomeBoard(DragScroll(list)) }
    board.pageW = pageW; board.pageH = pageH; board.wide = settable(m) && BoardSize.wide(pageW, pageH)
    return board
}

/** What stands in for a row with nothing kept of it. */
private enum class Bones { TILES, SONGS, COVERS }

private class BoardRow(val id: String, val title: Int, val mark: Source?, val bones: Bones)

/** The rows of the home that is set here, by their ids. */
private class BoardRows(val of: Map<String, BoardRow>, val order: () -> List<String>, val setOrder: (List<String>) -> Unit, val on: (String) -> Boolean, val set: (String, Boolean) -> Unit,
                        val reset: () -> Unit)

private fun boardRows(m: BrowseModel): BoardRows = if (m.unified) {
    val home = m.unifiedHome
    val by = UnifiedRow.entries.associateBy { it.id }
    BoardRows(by.mapValues { (id, r) -> BoardRow(id, r.title, r.source, when (r) {
        UnifiedRow.RECENT, UnifiedRow.PREVIEW -> Bones.TILES; UnifiedRow.HEARD, UnifiedRow.QUICK, UnifiedRow.LIKED -> Bones.SONGS; else -> Bones.COVERS
    }) }, { home.order().map { it.id } }, { l -> home.setOrder(l.map(by::getValue)) }, { home.on(by.getValue(it)) }, { id, on -> home.set(by.getValue(id), on) }, home::resetOrder)
} else {
    val home = m.homePrefs
    val titles = mapOf("recent" to R.string.home_recent, "preview" to R.string.preview_title, "made" to R.string.home_mixes, "again" to R.string.home_again, "today" to R.string.home_today,
        "newforyou" to R.string.home_new_for_you, "playlists" to R.string.home_playlists, "foryou" to R.string.home_heard,
        "liked" to R.string.lib_liked, "savedalbums" to R.string.exp_saved_albums, "artists" to R.string.home_artists,
        "artistrecords" to R.string.home_artist_records_rows, "newalbums" to R.string.exp_new_albums, "charts" to R.string.home_charts)
    BoardRows(titles.mapValues { (id, t) -> BoardRow(id, t, null, when (id) { "recent", "preview" -> Bones.TILES; "foryou" -> Bones.SONGS; else -> Bones.COVERS }) },
        home::order, home::setOrder, home::on, home::set, home::resetOrder)
}

/** The board of the chosen mode's home, and what else is set for it; a home whose rows are not the user's to set says so. */
@Composable
internal fun HomeRowsSetting(m: BrowseModel, a: BrowseActions, board: HomeBoard) {
    if (settable(m)) Board(m, a, board)
    else Hint(stringResource(if (m.source == Source.YTM) R.string.home_fixed_ytm else R.string.home_fixed_local), 24.dp)
}

@Composable
private fun Hint(text: String, start: Dp) {
    BasicText(text, Modifier.padding(start = start, end = 24.dp, top = 8.dp, bottom = 12.dp), style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = LocalLook.current.text3))
}

@Composable
private fun Board(m: BrowseModel, a: BrowseActions, board: HomeBoard) {
    val rows = remember(m, m.unified) { boardRows(m) }
    var version by remember { mutableIntStateOf(0) }
    val order = remember(rows, version) { rows.order() }
    val shown = remember(rows, version) { order.filter(rows.on) }
    // (home is made anew once the card is in its place, or as the page is left before that)
    var dropped by remember { mutableStateOf<String?>(null) }
    fun fresh() { val id = dropped ?: return; dropped = null; m.refresh++; board.touch(id) }
    LaunchedEffect(dropped) { if (dropped != null) { delay(SETTLE_MS); fresh() } }
    DisposableEffect(Unit) { onDispose { if (dropped != null) m.refresh++ } }

    val side = if (board.wide) 0.dp else BoardSize.SIDE.dp
    Hint(stringResource(R.string.home_edit_hint), side + 8.dp)
    BoxWithConstraints(Modifier.padding(start = side, end = BoardSize.SIDE.dp).widthIn(max = BoardSize.CARD_MAX.dp).onPlaced { board.scroll.item = it.parentLayoutCoordinates ?: it }) {
        val mini = BoardSize.mini(maxWidth.value, board.pageW)
        val scale = BoardSize.scale(mini, board.pageW)
        CompositionLocalProvider(LocalPicture provides true, LocalPageW provides mini / scale, LocalPageWNow provides null, LocalSplitMove provides null, LocalTileGrow provides null) {
            // (read once for the board: nothing on it is read again as a row is moved or hidden)
            val parts: (String) -> List<HomePart> = if (m.unified) rememberUnifiedRows(m, a, all = true, refresh = 0).parts.let { p -> { id -> p(UnifiedRow.entries.first { it.id == id }) } }
                else rememberSpotifyRows(m, a, 0, all = true)
            val numbers = homeItems(shown, parts).groupBy({ it.row }, { it.number }).mapValues { it.value.first() }
            val near = rememberNear(board.scroll.list, order)
            DragColumn(order, BoardSize.CARD_H.dp, { stringResource(rows.of.getValue(it).title) }, { l, id ->
                com.oneuibook.siren.next.browse.HomeMeter.move()
                rows.setOrder(l); version++; dropped = id
            }, gap = BoardSize.GAP.dp, cards = true, shape = CARD, scroll = board.scroll) { id, _, _, _, handle ->
                val row = rows.of.getValue(id)
                val on = remember(version) { rows.on(id) }
                Card(row, on, mini.dp, handle, up, down, { rows.set(id, !on); version++; m.refresh++; board.touch(id) }) {
                    if (near[id] == true) Miniature(row, parts(id).firstOrNull { it.draw != null }, numbers[id] ?: 0, mini, scale, board.pageH)
                }
            }
        }
    }
    Group(null) { GroupRow(stringResource(R.string.home_order_reset), BIcon.REPEAT, onClick = { rows.reset(); version++; m.refresh++ }) }
    var recap by remember { mutableStateOf(m.homePrefs.on("recap")) }
    Group(null) { Toggle(BIcon.RECAP, stringResource(R.string.home_recap), recap) { recap = it; m.homePrefs.set("recap", it); m.refresh++ } }
    var picked by remember { mutableStateOf(m.homePrefs.picked) }
    Group(null) {
        Toggle(BIcon.PROFILE, stringResource(R.string.home_picked), picked) { picked = it; m.homePrefs.picked = it; m.refresh++ }
        GroupRow(stringResource(R.string.home_counts), BIcon.SLIDERS, onClick = { m.open(com.oneuibook.siren.next.browse.Route.Settings(PAGE_HOME_COUNTS)) })
        GroupRow(stringResource(R.string.home_hidden), BIcon.EYE_OFF, m.homeHides.all.size.takeIf { it > 0 }?.toString(), { m.open(com.oneuibook.siren.next.browse.Route.Settings(PAGE_HOME_HIDDEN)) })
    }
    com.oneuibook.siren.next.browse.Caption(stringResource(R.string.home_picked_note))
}

internal const val PAGE_HOME_COUNTS = "home_counts"
internal const val PAGE_HOME_HIDDEN = "home_hidden"
internal const val TAG_HIDDEN_ROW = "home_hidden_row"

/** 줄마다 개수: how many cards each row of the chosen mode's home has, in home's order. */
@Composable
internal fun HomeCountsPage(m: BrowseModel) {
    val rows = remember(m, m.unified) { boardRows(m) }
    fun key(id: String) = if (m.unified) "uhome_$id" else com.oneuibook.siren.next.browse.HomePrefs.key(id)
    var version by remember { mutableIntStateOf(0) }
    Group(null) {
        for (id in rows.order()) {
            val choices = HomeCount.choices(key(id))
            if (choices.isEmpty()) continue
            val now = remember(version) { HomeCount.of(m.prefs, key(id)) }
            val name = stringResource(rows.of.getValue(id).title)
            val words = choices.map { stringResource(it.label) }
            GroupRow(name, null, stringResource(now.label), {
                m.menu.choosing = com.oneuibook.siren.next.browse.ItemMenu.Choice(name, "", null, choices.mapIndexed { i, c ->
                    com.oneuibook.siren.next.ui.MenuEntry(words[i], if (c == now) BIcon.CHECK else BIcon.LIST, run = { HomeCount.set(m.prefs, key(id), c); version++; m.refresh++ })
                })
            })
        }
    }
}

/** 숨긴 것: what the user keeps off home; each comes back by its own word, or all at once. */
@Composable
internal fun HomeHiddenPage(m: BrowseModel) {
    val look = LocalLook.current
    com.oneuibook.siren.next.browse.Caption(stringResource(R.string.home_hidden_note))
    val all = m.homeHides.all
    if (all.isEmpty()) { Hint(stringResource(R.string.home_hidden_none), 24.dp); return }
    Group(null) {
        for (h in all) Row(Modifier.fillMaxWidth().testTag(TAG_HIDDEN_ROW).padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            com.oneuibook.siren.next.browse.Art(h.image, Modifier.size(44.dp), if (h.artist) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(8.dp), px = 160, glyph = if (h.artist) BIcon.ARTIST else BIcon.NOTE)
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                BasicText(h.title, style = TextStyle(fontSize = 15.sp, color = look.text), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                val line = if (h.artist) stringResource(R.string.home_hidden_artist) else h.line
                if (line.isNotEmpty()) BasicText(line, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 13.sp, color = look.text2), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            BasicText(stringResource(R.string.home_undo), Modifier.pressable(Press.BUTTON, { m.homeHides.remove(h) }).padding(horizontal = 12.dp, vertical = 12.dp),
                style = TextStyle(fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = look.accent))
        }
    }
    Group(null) { GroupRow(stringResource(R.string.home_hidden_all), BIcon.REPEAT, onClick = { m.homeHides.clear() }) }
}

/** How long a card let go takes to its place, at most about. */
private const val SETTLE_MS = 220L

/** Which rows' cards have their small row: those in sight at once, the others one in a frame as they come near, while no page is on its way; one made stays. */
@Composable
private fun rememberNear(list: LazyListState, order: List<String>): Map<String, Boolean> {
    val d = LocalDensity.current.density
    val life = LocalPageLife.current
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val step = (BoardSize.CARD_H + BoardSize.GAP) * d
    val near = remember { mutableStateMapOf<String, Boolean>().apply { order.take((conf.screenHeightDp / (BoardSize.CARD_H + BoardSize.GAP)).toInt()).forEach { put(it, true) } } }
    LaunchedEffect(list, order) {
        snapshotFlow {
            if (life?.moves == true) null else list.layoutInfo.let { i ->
                val top = -(i.visibleItemsInfo.firstOrNull()?.offset ?: 0)
                val h = i.viewportSize.height
                order.filterIndexed { n, id -> id !in near && n * step in top - 1f * h..top + 2f * h }
            }
        }.collect { l -> l?.forEach { near[it] = true; withFrameNanos { } } }
    }
    return near
}

private val CARD = RoundedCornerShape(26.dp)
private val MINI = RoundedCornerShape(11.dp)

/** One row's card: its handle, the row itself ([mini]) and its eye. */
@Composable
private fun Card(row: BoardRow, on: Boolean, width: Dp, handle: Modifier, up: (() -> Unit)?, down: (() -> Unit)?, eye: () -> Unit, mini: @Composable () -> Unit) {
    val look = LocalLook.current
    val name = stringResource(row.title)
    Box(Modifier.fillMaxSize().testTag(TAG_BOARD_CARD + row.id).background(look.block, CARD).border(0.6.dp, if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000), CARD)) {
        Row(Modifier.fillMaxSize().padding(start = BoardSize.MINI_X.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width, BoardSize.MINI_H.dp).graphicsLayer { alpha = if (on) 1f else BoardSize.HIDDEN; shape = MINI; clip = true }.background(look.bg)) { mini() }
            // (user's spec 24.2: a step at a time too, for who cannot drag)
            Column(Modifier.width(BoardSize.WAYS.dp).fillMaxHeight().testTag(TAG_BOARD_WAYS), verticalArrangement = Arrangement.Center) {
                Way(BIcon.CHEVRON_UP, stringResource(R.string.home_row_up, name), 0f, up)
                Way(BIcon.CHEVRON_UP, stringResource(R.string.home_row_down, name), 180f, down)
            }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                val label = stringResource(if (on) R.string.home_row_hide else R.string.home_row_show, name)
                Box(Modifier.size(48.dp).testTag(TAG_BOARD_EYE).pressable(Press.ICON, eye).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                    Icon(if (on) BIcon.EYE else BIcon.EYE_OFF, if (on) look.text2 else look.text3, Modifier.size(26.dp), size = 24f)
                }
            }
        }
        DragHandle(Modifier.offset(x = (-6).dp).then(handle))
    }
}

@Composable
private fun Way(icon: BIcon, label: String, turn: Float, go: (() -> Unit)?) {
    val look = LocalLook.current
    Box(Modifier.size(BoardSize.WAYS.dp, 48.dp).then(if (go != null) Modifier.pressable(Press.ICON, go).semantics { contentDescription = label } else Modifier), contentAlignment = Alignment.Center) {
        Icon(icon, if (go != null) look.text2 else look.text3.copy(alpha = 0.35f), Modifier.size(22.dp).graphicsLayer { rotationZ = turn }, size = 18f)
    }
}

/** Nothing in it is told to TalkBack or takes the keys, and a finger goes nowhere: the page scrolls under it. */
@Composable
private fun Untouched(modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier) {
        Box(Modifier.clearAndSetSemantics { }.focusProperties { onEnter = { cancelFocusChange() } }.focusGroup()) { content() }
        Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
    }
}

/** A row as home draws it ([part]), [scale] as large, on home's own wash; with nothing kept of it its title over bare shapes. */
@Composable
private fun Miniature(row: BoardRow, part: HomePart?, number: Int, width: Float, scale: Float, pageH: Float) {
    val look = LocalLook.current
    val d = LocalDensity.current
    // (without what the user keeps off home, as home has it)
    val alone = remember(row.id) { HomeRowAt(HomeSift(), row.id, emptyList(), whole = true, most = null) }
    val back = if (row.bones != Bones.COVERS && !look.sheer) rememberHazeState() else null
    Untouched(Modifier.fillMaxSize().testTag(TAG_BOARD_MINI)) {
        // (as large as home's page is at this size, its top seen: the same colours in the same places)
        OnSmallGround(scale) { Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(width.dp, (pageH * scale).dp).then(if (back != null) Modifier.glassSource(back) else Modifier)
            .pageGround(look).albumWash(LocalHomeWash.current, look.dark)) }
        CompositionLocalProvider(LocalDensity provides Density(d.density * scale, d.fontScale), LocalCardBack provides back) {
            SubcomposeLayout { c ->
                // (a pixel over, never under home's width: a part of a dp less and a column of songs is gone)
                val room = Constraints.fixedWidth((width / scale * density).toInt() + 1)
                val drawn = part?.draw?.let { draw -> subcompose("row") { CompositionLocalProvider(LocalHomeRow provides alone) { Column { draw(number) } } }.map { it.measure(room) } }.orEmpty().filter { it.height > 0 }
                val all = drawn.ifEmpty { subcompose("bones") { Column { StandIn(row, number) } }.map { it.measure(room) } }
                layout(c.maxWidth, c.maxHeight) { all.forEach { it.place(0, 0) } }
            }
        }
    }
}

@Composable
private fun StandIn(row: BoardRow, number: Int) {
    SectionTitle(stringResource(row.title), number, mark = row.mark)
    when (row.bones) {
        Bones.TILES -> Skeleton.RecentTiles(RECENT_STANDINS)
        Bones.SONGS -> Skeleton.TrackCard(3)
        Bones.COVERS -> rememberRailDp().let { sq -> Rail(List(6) { it }, sq) { _, _ -> CoverCard(null, sq, null) } }
    }
}

/**
 * Home itself at the board's left, drawn smaller: the page of the chosen mode with what is kept, as the rows are set
 * now; the row touched last comes into sight.
 */
@Composable
internal fun HomePreview(m: BrowseModel, a: BrowseActions, board: HomeBoard) {
    val look = LocalLook.current
    val d = LocalDensity.current
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val list = rememberHomeList()
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = BoardSize.SIDE.dp, end = 14.dp, top = BoardSize.HINT.dp, bottom = PlayerPreviewSize.PAD.dp)) {
        val k = PlayerPreviewSize.scale(board.pageW, board.pageH, maxWidth.value, maxHeight.value, pad = 0f)
        if (k <= 0f) return@BoxWithConstraints
        LaunchedEffect(board.touched) {
            val id = board.touched?.first ?: return@LaunchedEffect
            // (home has its rows anew first)
            repeat(2) { withFrameNanos { } }
            val order = if (m.unified) m.unifiedHome.order().map { it.id } else m.homePrefs.order()
            // (a row that is not there: where it would be, under the one before it)
            val room = BRING_DP * k * d.density
            for (x in order.take(order.indexOf(id) + 1).asReversed()) if (list.bring(x, room)) return@LaunchedEffect
            list.bring(order.drop(order.indexOf(id) + 1).firstOrNull { list.has(it) } ?: return@LaunchedEffect, room)
        }
        Untouched(Modifier.size((board.pageW * k).dp, (board.pageH * k).dp).testTag(TAG_HOME_PREVIEW).clip(PAGE).border(0.6.dp, if (look.dark) Color(0x30FFFFFF) else Color(0x20000000), PAGE)) {
            CompositionLocalProvider(LocalDensity provides Density(d.density * k, d.fontScale), LocalPicture provides true, LocalPageW provides board.pageW, LocalPageWNow provides null, LocalSplitMove provides null,
                // (the status bar's room as large as the rest)
                LocalPageHead provides PageHead(room = status - status / k), LocalPillPlace provides null, LocalTileGrow provides null,
                LocalWash provides LocalHomeWash.current, LocalWashBreath provides null, LocalCardGlass provides true) {
                // (a pixel over, as in [Miniature])
                OnSmallGround(k) { Box(Modifier.requiredSize((board.pageW + 1f / LocalDensity.current.density).dp, board.pageH.dp).then(if (look.sheer) Modifier.pageGround(look) else Modifier)) {
                    if (m.unified) UnifiedHomePage(m, a, NONE, list) else HomePage(m, a, NONE, m.refresh, list)
                } }
            }
        }
    }
}

/** How far under the page's bar the row touched last comes to stand, dp of home. */
private const val BRING_DP = 40f
private val PAGE = RoundedCornerShape(17.dp)
private val NONE = PaddingValues()
