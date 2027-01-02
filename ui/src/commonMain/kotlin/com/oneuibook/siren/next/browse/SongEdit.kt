package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.look.glassSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * A playlist's songs picked, put in another place and taken out where they are the phone's rows (user's spec of 01-02, 11.2):
 * a tap picks a row instead of playing it, a row is drawn by its handle and takes along what is picked, and a bar over the
 * page's foot has the same without a drag. Which songs are picked and where they go is the PC table's ([TrackTable]); what
 * the page does with them is its [TableDoes], so a page of another kind of playlist only has to say that.
 */

/** The songs of one page being edited; [of]: which list's; [ended]: hears that it is over. [BrowseModel.songEdit]. */
@Stable
internal class SongEdit(val route: Route?, val of: String, first: String? = null, val ended: () -> Unit = {}) {
    val t = TrackTable().apply { rowDp = ROW_DP; first?.let { press(it, ctrl = true) } }

    /**
     * The row [key] under the finger, with all that goes along with it ([keys]), px on the page: [x] and [w] its place and width,
     * [grab] how far down in it the finger has it, [y] its top now. [free]: let go; it and the rows are on their [way] (0 … 1) to
     * where they belong.
     */
    @Stable
    class Hand(val key: String, val keys: Set<String>, val x: Float, val w: Float, val grab: Float, y: Float) {
        var y by mutableFloatStateOf(y)
        var free by mutableStateOf(false)
        val way = Animatable(0f)
    }

    var hand by mutableStateOf<Hand?>(null)

    fun toggle(key: String) = t.press(key, ctrl = true)

    companion object {
        /** A row's height: [RowArt.SIZE] and 10dp over and under it. */
        const val ROW_DP = 66f
        /** How long rows slide to their places. */
        const val SLIDE = 160
        const val TAG_BAR = "song_edit_bar"
        const val TAG_CLOSE = "song_edit_close"
        const val TAG_UP = "song_edit_up"
        const val TAG_DOWN = "song_edit_down"
        const val TAG_OUT = "song_edit_out"
        const val TAG_ALL = "song_edit_all"
        const val TAG_GRIP = "song_edit_grip"
        const val TAG_HAND = "song_edit_hand"
    }
}

/** A page whose songs can be edited: [t] has them, [now] while they are; [held]: a row as it is in the finger's hand. */
internal class SongEditing(val t: TrackTable, val now: SongEdit?, val does: TableDoes, val close: () -> Unit, val held: @Composable (TableSong) -> Unit)

/** What a row has while the songs are edited: [row] for the whole of it, [grip] for its handle. */
class RowEdit internal constructor(val on: Boolean, val row: Modifier, val grip: Modifier)

/** What the [i]-th row, [s], has of [e]; null: its songs play. */
@Composable
internal fun LazyItemScope.rowEdit(e: SongEdit?, s: TableSong, i: Int, last: Boolean, does: TableDoes): RowEdit? {
    if (e == null) return null
    val t = e.t
    val pin = LocalPinnableContainer.current
    val scope = rememberCoroutineScope()
    val doesNow by rememberUpdatedState(does)
    val on by remember(t, s.key) { computedStateOf { s.key in t.picked } }
    val row = remember(e, s.key) { RowSpot() }
    val grip = remember(e, s.key) { RowSpot() }
    val drag = stringResource(R.string.lyrics_order_drag, s.item.title)
    val up = stringResource(R.string.pl_move_up)
    val down = stringResource(R.string.pl_move_down)
    // (the handle without a drag: TalkBack has them on the row, which is one thing to it)
    fun goes(by: Int) = t.step(t.along(s.key), by, false, doesNow)?.let { scope.launch { t.seeStep(it) } } != null
    fun step(by: Int) = CustomAccessibilityAction(if (by < 0) up else down) { goes(by) }
    val h = e.hand
    val aside by remember(t, i) { computedStateOf { t.aside(i) } }
    val shift = animateFloatAsState(aside.toFloat(), if (h?.free == false) tween(SongEdit.SLIDE) else snap(), label = "aside")
    return RowEdit(on,
        // (let go, the rows slide from where they stand aside, [RowSpot.y]; else from where the list had them)
        Modifier.animateItem(tween(SongEdit.SLIDE), if (h == null) tween(SongEdit.SLIDE) else null, tween(SongEdit.SLIDE))
            .onPlaced { row.at = it }
            // (as it is placed, not as it is drawn: a list in its new order is never seen with the old places for a frame)
            .layout { m, c ->
                val p = m.measure(c)
                layout(p.width, p.height) {
                    val hand = e.hand
                    val at = if (hand == null) null else t.topOf(s.key)
                    if (hand == null || at == null) { row.y = Float.NaN; p.place(0, 0); return@layout }
                    val y = if (!hand.free) shift.value * p.height else if (row.y.isNaN()) 0f else (row.y - at) * (1f - hand.way.value)
                    if (!hand.free) row.y = at + y
                    p.placeWithLayer(0, y.roundToInt()) { alpha = when { s.key == hand.key -> 0f; s.key !in hand.keys -> 1f; hand.free -> FAINT + (1f - FAINT) * hand.way.value; else -> FAINT } }
                }
            }
            .semantics { selected = on; customActions = listOfNotNull(step(-1).takeIf { i > 0 }, step(1).takeIf { !last }) }
            .keyMoves { goes(it) },
        Modifier.testTag(SongEdit.TAG_GRIP)
            .semantics(mergeDescendants = true) { contentDescription = drag }
            .onPlaced { grip.at = it }
            .pointerInput(e, s.key) { carry(e, s.key, row, grip, pin) { doesNow } })
}

/** A song that goes along with the one in the hand, seen where it still stands. */
private const val FAINT = 0.4f

/** Where a part of a row is on the screen; [y]: where it was last drawn in the list while a row was in the hand, px. */
private class RowSpot { var at: LayoutCoordinates? = null; var y = Float.NaN; val live get() = at?.takeIf { it.isAttached } }

/** The row [key] and what goes along with it, drawn by its handle. */
private suspend fun PointerInputScope.carry(e: SongEdit, key: String, row: RowSpot, grip: RowSpot, pin: PinnableContainer?, does: () -> TableDoes) = awaitEachGesture {
    val t = e.t
    fun y(p: Offset): Float? = grip.live?.localToRoot(p)?.y?.minus(t.pageTop)
    val down = awaitFirstDown(requireUnconsumed = false)
    val first = awaitVerticalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() } ?: return@awaitEachGesture
    val r = row.live ?: return@awaitEachGesture
    val from = y(down.position) ?: return@awaitEachGesture
    val top = t.topOf(key) ?: return@awaitEachGesture
    t.lift(key, room = true)
    val h = SongEdit.Hand(key, t.drag!!.keys, r.positionInRoot().x - t.pageLeft, r.size.width.toFloat(), from - top, top)
    e.hand = h
    val half = r.size.height / 2f
    fun to(p: Offset) { y(p)?.let { h.y = it - h.grab; t.over(h.y + half) } }
    to(first.position)
    // (it stays while the list goes on under the finger, also out of sight)
    val hold = pin?.pin()
    var let = false
    try {
        let = verticalDrag(first.id) { to(it.position); it.consume() }
    } finally {
        hold?.release()
        h.free = true
        if (let) { t.over(h.y + half); t.drop(does()) } else t.putBack()
    }
}

/** The row's end while the songs are edited, in place of its ⋯ ([more]): the check box, which makes its room as the editing starts, and the handle. */
@Composable
internal fun EditTail(edit: RowEdit?, more: @Composable () -> Unit) {
    val k = animateFloatAsState(if (edit != null) 1f else 0f, tween(SongEdit.SLIDE), label = "edit")
    val there by remember { computedStateOf { k.value > 0f } }
    if (there || edit != null) Box(Modifier.layout { m, c ->
        val p = m.measure(c)
        layout((p.width * k.value).roundToInt(), p.height) { p.place(0, 0) }
    }.graphicsLayer { alpha = k.value }) { PickBox(edit?.on == true, false) }
    if (edit == null) more()
    else Box(edit.grip.size(40.dp, 46.dp), contentAlignment = Alignment.Center) { Icon(BIcon.DRAG, LocalLook.current.text2, Modifier.size(22.dp), size = 19f) }
}

/** The room the bar takes at a page's foot, 0 … 1 as it comes and goes. */
@Composable
internal fun rememberEditRoom(on: Boolean): State<Float> = animateFloatAsState(if (on) 1f else 0f, tween(if (on) 180 else 150), label = "edit room")

/** [padding] and the bar's [room]. */
@Composable
internal fun rememberEditPadding(padding: PaddingValues, room: State<Float>): PaddingValues =
    remember(padding, room) { FootPadding(padding) { padding.calculateBottomPadding() + (SongPick.ROOM_DP * room.value).dp } }

/** Around [page], whose songs are [list]'s rows: the row in the finger's hand and the bar over it ([padding]: the page's own, without the bar's [room]). */
@Composable
internal fun EditFrame(edit: SongEditing, list: LazyListState, padding: PaddingValues, room: State<Float>, side: SideForm?, page: @Composable () -> Unit) {
    val back = rememberHazeState()
    val now = edit.now
    val seen by remember(room) { computedStateOf { room.value > 0f } }
    // (the bar goes out with what it had)
    val last = remember { arrayOfNulls<SongEdit>(1) }
    if (now != null) last[0] = now
    val density = LocalDensity.current.density
    val over = (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + LocalPageHead.current.room).value + PageBar.SOLID_DP
    // (the page's head, and the row before the songs)
    edit.t.list = list
    edit.t.head = 1
    SideEffect { edit.t.px = density; edit.t.over = over * density }
    Box(Modifier.fillMaxSize().then(if (now == null) Modifier else Modifier.onGloballyPositioned { it.positionInRoot().let { p -> now.t.pageTop = p.y; now.t.pageLeft = p.x } })) {
        Box(Modifier.fillMaxSize().then(if (now != null || seen) Modifier.glassSource(back) else Modifier)) { page() }
        if (now != null) InHand(now, list, edit.held)
        (now ?: last[0].takeIf { seen })?.let { e ->
            EditBar(e, now != null, edit, back, Modifier.align(Alignment.BottomCenter).pageStart(LocalPageHead.current).besideHead(side)
                .padding(remember(padding) { FootPadding(PaddingValues(horizontal = 12.dp)) { padding.calculateBottomPadding() + 10.dp } })
                .graphicsLayer { alpha = room.value; translationY = (1f - room.value) * 16.dp.toPx() })
        }
    }
}

/** Under the songs alone, where the page's head stands beside them. */
private fun Modifier.besideHead(side: SideForm?): Modifier = if (side == null) this else layout { m, c ->
    val x = side.listX().dp.roundToPx()
    val w = side.listW().dp.roundToPx().coerceAtMost(c.maxWidth)
    val p = m.measure(Constraints(minWidth = w, maxWidth = w, maxHeight = c.maxHeight))
    layout(c.maxWidth, p.height) { p.place(x, 0) }
}

/** The row drawn by its handle, over the list: with the finger, and then on to its place. The list goes on under it at its edges. */
@Composable
private fun InHand(e: SongEdit, list: LazyListState, held: @Composable (TableSong) -> Unit) {
    val t = e.t
    val look = LocalLook.current
    val density = LocalDensity.current.density
    val d = t.drag
    if (d != null) LaunchedEffect(d) {
        var was = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val info = list.layoutInfo
            val by = EdgeScroll.speed(d.y, t.over, (info.viewportSize.height - info.afterContentPadding).toFloat(), density) * ((now - was) / 1e9f).coerceAtMost(0.05f)
            was = now
            if (by != 0f && list.dispatchRawDelta(by) != 0f) t.over(d.y)
        }
    }
    val h = e.hand ?: return
    val s = remember(h) { t.songs.firstOrNull { it.key == h.key } } ?: return
    val lift = animateFloatAsState(if (h.free) 0f else 1f, tween(SongEdit.SLIDE), label = "lift")
    if (h.free) LaunchedEffect(h) {
        // (the list has its new order by then)
        withFrameNanos {}
        h.way.animateTo(1f, tween(SongEdit.SLIDE))
        if (e.hand === h) e.hand = null
    }
    Box(Modifier.testTag(SongEdit.TAG_HAND).clearAndSetSemantics {}.layout { m, _ ->
        val w = h.w.roundToInt()
        val p = m.measure(Constraints(minWidth = w, maxWidth = w))
        layout(p.width, p.height) { p.place(0, 0) }
    }.graphicsLayer {
        val to = if (h.free) t.topOf(h.key) else null
        translationX = h.x
        translationY = if (to == null) h.y else h.y + (to - h.y) * h.way.value
        // (its place is out of sight: it goes out where it is)
        if (h.free && to == null) alpha = 1f - h.way.value
        scaleX = 1f + 0.02f * lift.value; scaleY = scaleX
    }) {
        Box(Modifier.matchParentSize().padding(horizontal = 8.dp).graphicsLayer { alpha = lift.value; shadowElevation = 6.dp.toPx(); shape = SquircleShape; clip = true }
            .background(look.bg).background(look.text.copy(alpha = if (look.dark) 0.12f else 0.06f)))
        held(s)
        if (h.keys.size > 1) Box(Modifier.offset(50.dp, 4.dp).graphicsLayer { alpha = lift.value }.height(20.dp).widthIn(min = 20.dp).background(look.accent, SquircleShape).padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center) {
            BasicText("${h.keys.size}", style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = look.onAccent), maxLines = 1)
        }
    }
}

/** Over the page's foot while its songs are edited: ✕, how many are picked, one place up and down (held: all the way), and out of the list. */
@Composable
private fun EditBar(e: SongEdit, on: Boolean, edit: SongEditing, back: dev.chrisbanes.haze.HazeState, modifier: Modifier) {
    val t = e.t
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val n = t.picked.size
    val size = t.songs.size
    val places = remember(t.picked, t.songs) { t.pickedPlaces() }
    fun move(by: Int, far: Boolean) { if (on) t.step(t.picked, by, far, edit.does)?.let { scope.launch { t.seeStep(it) } } }
    FootBar(back, null, modifier, SongEdit.TAG_BAR, SongEdit.TAG_CLOSE, stringResource(R.string.close), edit.close,
        if (n == 0) stringResource(R.string.upl_edit) else stringResource(R.string.upl_pick_count, n), stringResource(R.string.upl_edit_hint), false) {
        for (by in intArrayOf(-1, 1)) {
            val can = TrackTable.stepped(places, size, by, false) != null
            Box(Modifier.size(42.dp).testTag(if (by < 0) SongEdit.TAG_UP else SongEdit.TAG_DOWN).alpha(if (can) 1f else 0.35f)
                .pressable(Press.ICON, { move(by, false) }, stringResource(if (by < 0) R.string.pl_move_up else R.string.pl_move_down), onLong = { move(by, true) }),
                contentAlignment = Alignment.Center) { Icon(BIcon.CHEVRON_UP, look.text, Modifier.size(22.dp).rotate(if (by < 0) 0f else 180f), size = 17f) }
        }
        Box(Modifier.padding(start = 4.dp).height(42.dp).testTag(SongEdit.TAG_OUT).alpha(if (n == 0) 0.45f else 1f)
            .pressable(Press.BUTTON, { if (on) t.pickedPlaces().takeIf { it.isNotEmpty() }?.let { edit.does.takeOut?.invoke(it) } }, stringResource(R.string.pl_remove_track))
            .background(look.accent, SquircleShape).padding(horizontal = 17.dp), contentAlignment = Alignment.Center) {
            BasicText(stringResource(R.string.upl_edit_out), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.onAccent), maxLines = 1)
        }
    }
}

/** [PickAllRow] on a page that has nothing else before its songs: it makes its room as the editing starts. */
@Composable
internal fun PickAllRoom(e: SongEdit?) {
    val k = animateFloatAsState(if (e != null) 1f else 0f, tween(SongEdit.SLIDE), label = "pick all")
    val there by remember { computedStateOf { k.value > 0f } }
    val last = remember { arrayOfNulls<SongEdit>(1) }
    if (e != null) last[0] = e
    Box(Modifier.fillMaxWidth().clipToBounds().layout { m, c ->
        val p = m.measure(c)
        layout(p.width, (p.height * k.value).roundToInt()) { p.place(0, 0) }
    }) { (e ?: last[0].takeIf { there })?.let { PickAllRow(it.t) } }
}

/** In place of what stands before the songs: all of them picked, or none any more. */
@Composable
internal fun PickAllRow(t: TrackTable) {
    val all by remember(t) { computedStateOf { t.songs.isNotEmpty() && t.picked.size == t.songs.size } }
    LeadRow(if (all) BIcon.CLOSE else BIcon.CHECK, stringResource(if (all) R.string.upl_edit_none else R.string.upl_edit_all), SongEdit.TAG_ALL) { if (all) t.none() else t.all() }
}
