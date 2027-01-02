package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.AheadMark
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.SourceMarks
import com.oneuibook.siren.next.browse.aheadAlpha
import com.oneuibook.siren.next.browse.aheadOf
import com.oneuibook.siren.next.browse.isAway
import com.oneuibook.siren.next.browse.keyMoves
import com.oneuibook.siren.next.ci.ciMark
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ytm.YtmFallback.Ahead
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** What 이어서 재생 shows: the [rows] after [track], where they are from, the capsules' state ([autoplay]: ∞); [left] rows are the app's own queue. */
internal class QueueList(val track: Track?, val rows: List<Track>, val context: PlayContext, val shuffle: Boolean, val repeat: RepeatMode,
                         val there: Boolean, val left: Int, val autoplay: Boolean)

/**
 * The queue's list made ahead of its sheet (docs/CIDER_MOTION_PLAN.md 6, stage 1): with the player open and nothing asked
 * for, [REST_MS] after the queue last changed, a screen of rows is made [STEP] a frame. Shown, it is the queue as it is
 * now at once, at least [SCREEN] rows of it, the rest once the sheet is up. Of all these only the ones in sight are made ([QueueRows]).
 */
internal class QueueAhead {
    private var list by mutableStateOf<QueueList?>(null)
    private var made by mutableIntStateOf(0)
    /** The list's own place: shut, it goes back to the top. */
    val scroll = LazyListState()

    /** What to make now: the queue as it is while it is shown ([on]), else the one made ahead, if any. */
    fun list(on: Boolean, now: QueueList): QueueList? = if (on) now else list
    /** How many of its rows. */
    fun rows(on: Boolean): Int = if (on) maxOf(made, SCREEN) else made

    /** Runs for each queue, each opening and closing of it, and as the player comes to stand [open]; [wait] sleeps, ms; [up] returns once the sheet is. */
    suspend fun make(now: QueueList, on: Boolean, open: Boolean, wait: suspend (Long) -> Unit, up: suspend () -> Unit) {
        if (!on) {
            scroll.requestScrollToItem(0)
            // (the player is shut: let go of at a rest, not in the frame it arrives in, which has the pages to see to;
            // docs/STUTTER_ROUND4_PLAN.md V5. Opened again before that, it is still there)
            if (!open) { if (list != null) { wait(REST_MS); Moving.rest() }; list = null; made = 0; return }
            if (list !== now) { wait(REST_MS); made = 0; list = now }
        } else { list = now; made = maxOf(made, SCREEN) }
        if (on) { if (made < now.rows.size) { up(); made = now.rows.size } }
        else while (made < minOf(now.rows.size, SCREEN)) { withFrameNanos { }; made += STEP }
    }

    companion object {
        const val REST_MS = 700L
        const val SCREEN = 14
        const val STEP = 2
    }
}

/** What the user does to the app's own queue; the first [count] rows are its. */
internal class QueueEdit(val count: Int, val remove: (Int, Track) -> Unit, val move: (Int, Track, Int) -> Unit)

/** What stands over the songs in their list: one item. */
private const val HEAD = 1

/** A row of the first [rows] in [list] held: [from] its place, [to] where it goes when it is let go. */
private class Held(private val rows: Int, private val list: LazyListState) {
    var from by mutableIntStateOf(-1)
        private set
    /** Under the finger; false: let go, and on its way to its place or in it, the queue not in its new order yet. */
    var held by mutableStateOf(false)
        private set
    /** Let go of without a place to go to. */
    private var home by mutableStateOf(false)
    /** Where the finger has it, px down the list: the list may go on under it. */
    private var at by mutableFloatStateOf(0f)

    // (the rows are all of one height; one that is held far from its place stands beside those in sight, not at its own)
    private val seen get() = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index >= maxOf(HEAD, list.firstVisibleItemIndex) }
    /** The rows' height, px. */
    val row: Float get() = seen?.size?.toFloat() ?: 0f
    /** Where the first row stands, px down the list, in sight or not. */
    private val first: Float get() = seen?.let { list.layoutInfo.beforeContentPadding + it.offset - (it.index - HEAD) * it.size.toFloat() } ?: 0f

    /** Where it is, px down the list, among the rows it can go between. */
    val y: Float get() = at.coerceIn(first, first + (rows - 1).coerceAtLeast(0) * row)
    val to: Int get() = if (from < 0 || row <= 0f) -1 else if (home) from else ((y - first) / row).roundToInt().coerceIn(0, rows - 1)
    /** The place it goes to, px down the list. */
    val rest: Float get() = first + to * row

    fun take(i: Int) { from = i; home = false; at = first + i * row; held = true }
    fun move(d: Float) { at += d }
    fun leave(back: Boolean) { held = false; home = back }
    fun gone() { from = -1 }

    /** How far the [i]-th row stands from its place to make room for it. */
    fun shift(i: Int): Float = when {
        from < 0 || i >= rows || i == from -> 0f
        i in (from + 1)..to -> -row
        i in to until from -> row
        else -> 0f
    }
}

/** How much of a row's width it is swept away by. */
private const val SWEEP = 0.4f

/**
 * The songs of 이어서 재생 (old queueRow + tapToPlay) under [head]: a tap plays from that song. In the app's own queue ([edit])
 * a row is taken by its grip, or held anywhere, and put in another place, and swept to the left it goes out (UNIFIED_MODE_PLAN
 * §4.3). [there]: another device plays, which has Spotify's songs only: the others are faint, and passed over. The list is
 * the first [made] rows long ([QueueAhead]).
 *
 * Only the rows in sight are made (a queue has up to 500; audit PERF-1), and a row that is held is drawn over the list, so
 * nothing but that is done as the finger moves.
 */
@Composable
internal fun QueueRows(rows: List<Track>, now: Track?, edit: QueueEdit, there: Boolean, list: LazyListState, modifier: Modifier = Modifier, made: Int = Int.MAX_VALUE,
                       padding: PaddingValues = PaddingValues(), head: @Composable () -> Unit = {}, play: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var turn by remember { mutableIntStateOf(0) }
    // (the rows are the queue's again: what was held belongs to the ones before)
    val held = remember(rows, turn) { Held(edit.count, list) }
    val latest by rememberUpdatedState(held)
    val focus = LocalFocusManager.current
    // (the rows a key has moved a song of: until the queue is there in its new order, the next key would take the wrong one)
    val sent = remember { arrayOfNulls<List<Track>>(1) }
    val keyed: (Int, Int) -> Unit = { i, by ->
        if (i + by in 0 until edit.count && sent[0] !== rows) {
            sent[0] = rows
            edit.move(i, rows[i], i + by)
            // (the rows are told by their places: the song's new one is the next)
            focus.moveFocus(if (by < 0) FocusDirection.Up else FocusDirection.Down)
            scope.launch { delay(700); if (sent[0] === rows) sent[0] = null }
        }
    }
    // nothing came of what was asked: the row is back in its place (a queue that changed has it where it belongs)
    val putBack: (Held) -> Unit = { was -> scope.launch { delay(700); if (latest === was) turn++ } }
    // (each row says where it is from once they are not all from one)
    val mixed = remember(rows, now?.id) { (rows.map { it.id.source } + listOfNotNull(now?.id?.source)).distinct().size > 1 }

    // a row held at the list's edge: the list goes on under it, until it is at its end
    val edge by remember(held) {
        derivedStateOf {
            if (!held.held || held.row <= 0f) 0 else if (held.y < held.row / 2f) -1 else if (held.y > list.layoutInfo.viewportSize.height - held.row * 1.5f) 1 else 0
        }
    }
    if (edge != 0) LaunchedEffect(held, edge) {
        do { val by = withFrameNanos { list.dispatchRawDelta(edge * held.row / 6f) } } while (by != 0f)
    }

    Box(modifier) {
        LazyColumn(Modifier.fillMaxSize().softEdges(list), list, contentPadding = padding) {
            item(contentType = "head") { head() }
            items(minOf(made, rows.size), contentType = { "song" }) { i ->
                QueueRow(i, rows[i], edit, held, scope, mixed, there, putBack, keyed, play)
            }
        }
        val taken = held.from
        if (taken in rows.indices) Box(Modifier.matchParentSize().clipToBounds().clearAndSetSemantics { }) {
            val back = remember(held) { Animatable(0f) }
            val up = held.held
            LaunchedEffect(held, up) {
                if (up) back.snapTo(0f) else {
                    back.animateTo(1f, tween(160))
                    if (!held.held && held.to == held.from) held.gone()
                }
            }
            Row(Modifier.fillMaxWidth().graphicsLayer {
                translationY = if (up) held.y else held.y + (held.rest - held.y) * back.value
                if (up) { scaleX = 1.02f; scaleY = 1.02f }
            }.rowFace().then(if (up) Modifier.background(if (LocalInk.current.dark) Color(0xF0F4F4F6) else Color(0xF0303036)) else Modifier).rowInside(), verticalAlignment = Alignment.CenterVertically) {
                Song(rows[taken], mixed, there && taken < edit.count, LocalInk.current.copy(alpha = 0.6f), Modifier)
            }
        }
    }
}

private fun Modifier.rowFace() = padding(horizontal = PANEL_SIDE.dp, vertical = 2.dp).clip(RoundedCornerShape(14.dp))
private fun Modifier.rowInside() = padding(horizontal = 14.dp, vertical = 8.dp)

/** The [i]-th song's row, [t]. */
@Composable
private fun QueueRow(i: Int, t: Track, edit: QueueEdit, held: Held, scope: CoroutineScope, mixed: Boolean, there: Boolean, putBack: (Held) -> Unit, keyed: (Int, Int) -> Unit, play: (Int) -> Unit) {
    val mine = i < edit.count
    val to by remember(held, i) { derivedStateOf { held.shift(i) } }
    // (one that comes in sight while another is held stands where it is to stand)
    val shift = remember(held, i) { Animatable(Snapshot.withoutReadObservation { held.shift(i) }) }
    LaunchedEffect(shift, to) { if (shift.value != to) shift.animateTo(to, tween(160)) }
    val swept = remember(held) { Animatable(0f) }
    val up by remember(held, i) { derivedStateOf { held.held && held.from == i } }
    // (the finger is this row's: it stays while the list goes on, also out of sight)
    val pin = LocalPinnableContainer.current
    if (up) DisposableEffect(pin) { val on = pin?.pin(); onDispose { on?.release() } }
    val grab = if (!mine || edit.count < 2) null else Grab(
        start = { held.take(i) },
        by = held::move,
        end = {
            val at = held.to
            held.leave(back = false)
            if (at != i) { edit.move(i, t, at); putBack(held) }
        },
        cancel = { held.leave(back = true) },
    )
    var width by remember { mutableFloatStateOf(0f) }
    val away = stringResource(R.string.nav_remove_tab); val upward = stringResource(R.string.nav_move_up); val downward = stringResource(R.string.nav_move_down)
    Row(Modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat() }
        .graphicsLayer {
            translationY = shift.value
            translationX = swept.value
            alpha = if (held.from == i) 0f else if (swept.value < 0f) (1f + swept.value / width.coerceAtLeast(1f)).coerceIn(0f, 1f) else 1f
        }
        .rowFace()
        .then(if (!mine) Modifier else Modifier.keyMoves { keyed(i, it) })
        .ciMark("queue_row_$i").tap { play(i) }
        // (what a finger does by sweeping it aside and by its grip, for who has no finger on it)
        .then(if (!mine) Modifier else Modifier.semantics {
            customActions = listOfNotNull(
                CustomAccessibilityAction(away) { edit.remove(i, t); true },
                if (i > 0) CustomAccessibilityAction(upward) { edit.move(i, t, i - 1); true } else null,
                if (i < edit.count - 1) CustomAccessibilityAction(downward) { edit.move(i, t, i + 1); true } else null)
        })
        .then(if (!mine) Modifier else Modifier.pointerInput(held, i) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    scope.launch {
                        if (swept.value < -width * SWEEP) { swept.animateTo(-width, tween(120)); edit.remove(i, t); putBack(held) }
                        else swept.animateTo(0f, tween(160))
                    }
                },
                onDragCancel = { scope.launch { swept.animateTo(0f, tween(160)) } },
            ) { c, d -> c.consume(); scope.launch { swept.snapTo((swept.value + d).coerceAtMost(0f)) } }
        })
        .then(if (grab == null) Modifier else Modifier.pointerInput(held, i) { grab.run { long() } })
        .rowInside(),
        verticalAlignment = Alignment.CenterVertically) {
        val drag = stringResource(R.string.lyrics_order_drag, t.title)
        Song(t, mixed, there && mine, LocalInk.current.copy(alpha = if (grab == null) 0.2f else 0.6f),
            if (grab == null) Modifier else Modifier.ciMark("queue_grip_$i").semantics { contentDescription = drag }.pointerInput(held, i) { grab.run { now() } })
    }
}

/** What a row says of [t], and its [grip]; [passed]: only Spotify's songs play there. */
@Composable
private fun RowScope.Song(t: Track, mixed: Boolean, passed: Boolean, gripInk: Color, grip: Modifier) {
    // (2.8.2, user 12-13 "그럼 재생 안되는 곡좀 미리 표기해주라니까", "풀백 작동도 미리 표기": as the lists' rows)
    val ahead = if (t.id.source == Source.SPOTIFY) aheadOf("spotify:track:" + t.id.local) else Ahead.PLAYS
    val faint = aheadAlpha(if (isAway(t.id.value) || passed && t.id.source != Source.SPOTIFY) Ahead.CANT else ahead)
    Box(Modifier.size(44.dp)) {
        Art(t.artUrl, Modifier.size(44.dp).graphicsLayer { alpha = faint }, RoundedCornerShape(7.dp), px = 132)
        if (mixed) Box(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp)) { SourceMarks(listOf(t.id.source), 18.dp) }
    }
    Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp).graphicsLayer { alpha = faint }) {
        BasicText(t.title, style = TextStyle(color = LocalInk.current, fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(t.artist, style = TextStyle(color = LocalInk.current.copy(alpha = 0.6f), fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    AheadMark(ahead, LocalInk.current.copy(alpha = 0.6f))
    Box(Modifier.size(26.dp).then(grip), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.DRAG, gripInk, Modifier.size(20.dp)) }
}

/** A row taken: at once by its grip, or after it was held. */
private class Grab(val start: () -> Unit, val by: (Float) -> Unit, val end: () -> Unit, val cancel: () -> Unit) {
    suspend fun PointerInputScope.now() = detectDragGestures({ start() }, { end() }, { cancel() }) { c, d -> c.consume(); by(d.y) }
    /** Its end is this one's alone: put back where it was, the row is not played. */
    suspend fun PointerInputScope.long() = awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
        start()
        var done = false
        try {
            done = drag(held.id) { by(it.positionChange().y); it.consume() }
            if (done) currentEvent.changes.forEach { if (it.changedToUp()) it.consume() }
        } finally {
            if (done) end() else cancel()
        }
    }
}
