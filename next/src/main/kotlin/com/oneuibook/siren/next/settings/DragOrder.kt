package com.oneuibook.siren.next.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * [rows] in an order the user drags them into (old ProviderOrder), each [name]d and with its own [end]: 58dp high; a row is dragged by its handle (it lifts, 1.02×), the rows
 * it passes slide out of the way in 160ms, and the order is kept when it is let go.
 */
@Composable
internal fun DragOrder(rows: List<String>, name: @Composable (String) -> String, moved: (List<String>) -> Unit, end: @Composable (String) -> Unit = {}) {
    val look = LocalLook.current
    DragColumn(rows, 58.dp, name, { l, _ -> moved(l) }) { id, i, held, lift, handle ->
        val up by remember(lift) { derivedStateOf { lift() > 0f } }
        Box(Modifier.fillMaxSize().then(if (up) Modifier.background(look.card) else Modifier)) {
            if (i > 0 && !held) Box(Modifier.padding(start = 56.dp, end = 22.dp).fillMaxWidth().height(0.5.dp).background(look.separator))
            Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                DragHandle(handle)
                BasicText(name(id), Modifier.weight(1f), style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = look.text),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                end(id)
            }
        }
    }
}

/** The six dots a row is dragged by, 48dp wide over the row's height. */
@Composable
internal fun DragHandle(modifier: Modifier) {
    Box(modifier.width(48.dp).fillMaxHeight(), contentAlignment = Alignment.Center) { Icon(BIcon.DRAG, LocalLook.current.text3, Modifier.size(22.dp), size = 20f) }
}

/**
 * The page's list under a [DragColumn] longer than the screen: while a row is held within [EDGE_DP] of the list's top or
 * bottom the list goes along, the faster the nearer the edge. The column stands in the list's only item.
 */
@Stable
internal class DragScroll(val list: LazyListState) {
    /** That item's place on the screen. */
    var item: LayoutCoordinates? = null

    /** The list's top on the screen, as a row is taken up (while the list goes, the item is placed a frame after the list knows where it is). */
    private var top = 0f
    fun take() { top = (item?.takeIf { it.isAttached }?.positionInRoot()?.y ?: 0f) - (list.layoutInfo.visibleItemsInfo.firstOrNull()?.offset ?: 0) }

    /** How fast the list is to go with the finger at [y] (root px), px/s. */
    fun speed(y: Float, density: Float): Float {
        val info = list.layoutInfo
        val finger = y - top
        val edge = EDGE_DP * density
        val foot = (info.viewportEndOffset - info.afterContentPadding).toFloat()
        fun near(d: Float) = ((edge - d) / edge).coerceIn(0f, 1f).let { if (it <= 0f) 0f else (SLOW_DP + (FAST_DP - SLOW_DP) * it * it) * density }
        return if (finger < foot / 2) -near(finger) else near(foot - finger)
    }

    companion object {
        const val EDGE_DP = 56f
        private const val SLOW_DP = 90f
        private const val FAST_DP = 1100f
    }
}

/** One step up or down for a row, as its handle tells TalkBack; null: it is the first, or the last. */
internal class DragWays(val up: (() -> Unit)?, val down: (() -> Unit)?)

/**
 * The one place rows are dragged into an order: [rows], each [height] high and [gap] apart, drawn by [row] (its id, where
 * it stands, whether it is held, how far it has lifted, and what its handle needs). The held one follows the finger and
 * lifts, those it passes slide out of the way in 160ms, and [moved] has the order once it is let go. [cards]: rows that
 * stand apart, of this [shape]; the held one is over the others and goes on to its place with the finger's speed.
 * [scroll]: the list goes along at its edges.
 */
@Composable
internal fun DragColumn(rows: List<String>, height: Dp, name: @Composable (String) -> String, moved: (order: List<String>, id: String) -> Unit, modifier: Modifier = Modifier, gap: Dp = 0.dp,
                        cards: Boolean = false, shape: Shape = RectangleShape, scroll: DragScroll? = null,
                        row: @Composable DragWays.(id: String, at: Int, held: Boolean, lift: () -> Float, handle: Modifier) -> Unit) {
    val dens = LocalDensity.current
    val step = with(dens) { (height + gap).toPx() }
    val ids = remember(rows) { mutableStateListOf<String>().apply { addAll(rows) } }
    val kept by rememberUpdatedState(moved)
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf<String?>(null) }
    // (the last one held: over the others until it is in its place)
    var last by remember { mutableStateOf<String?>(null) }
    var from by remember { mutableIntStateOf(0) }
    var dy by remember { mutableFloatStateOf(0f) }
    var finger by remember { mutableFloatStateOf(0f) }
    fun top() = (from * step + dy).coerceIn(0f, (ids.size - 1) * step)
    fun pass(id: String) {
        val to = (top() / step).roundToInt().coerceIn(0, ids.size - 1)
        val at = ids.indexOf(id)
        if (at >= 0 && to != at) { ids.removeAt(at); ids.add(to, id) }
    }
    val held = dragging
    if (scroll != null && held != null) LaunchedEffect(held, ids) {
        var t = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val want = scroll.speed(finger, dens.density) * ((now - t) / 1e9f).coerceAtMost(0.05f)
            t = now
            // (not past the first and the last place)
            val room = if (want > 0f) (ids.size - 1) * step - (from * step + dy) else -(from * step + dy)
            if (want == 0f || want * room <= 0f) continue
            dy += scroll.list.dispatchRawDelta(want)
            pass(held)
        }
    }
    Box(modifier.fillMaxWidth().height(height * ids.size + gap * (ids.size - 1).coerceAtLeast(0))) {
        ids.forEachIndexed { i, id ->
            key(id) {
                val isHeld = dragging == id
                val place = remember { Animatable(i * step) }
                var thrown by remember { mutableFloatStateOf(0f) }
                // (let go or passed: slides to its place)
                LaunchedEffect(isHeld, i * step) {
                    if (isHeld) return@LaunchedEffect
                    val to = i * step
                    val d = to - place.value
                    val v = thrown.takeIf { it * d > 0f } ?: 0f
                    thrown = 0f
                    if (!cards || last != id) { place.animateTo(to, tween(160)); return@LaunchedEffect }
                    // (it stops where it belongs, however fast it was let go)
                    place.updateBounds(minOf(to, place.value), maxOf(to, place.value))
                    try { place.animateTo(to, spring(1f, 700f), v) } finally { place.updateBounds(null, null) }
                }
                val lift = animateFloatAsState(if (isHeld) 1f else 0f, tween(180), label = "lift")
                val drag = stringResource(R.string.lyrics_order_drag, name(id))
                val up = stringResource(R.string.nav_move_up); val down = stringResource(R.string.nav_move_down)
                fun by(n: Int): Boolean {
                    val at = ids.indexOf(id)
                    if (at + n !in ids.indices) return false
                    ids.removeAt(at); ids.add(at + n, id); kept(ids.toList(), id); return true
                }
                val spot = remember { arrayOfNulls<LayoutCoordinates>(1) }
                val handle = Modifier.semantics {
                    contentDescription = drag
                    customActions = listOfNotNull(CustomAccessibilityAction(up) { by(-1) }.takeIf { i > 0 }, CustomAccessibilityAction(down) { by(1) }.takeIf { i < ids.size - 1 })
                }.onPlaced { spot[0] = it }.pointerInput(id, ids, step) {
                    val speed = VelocityTracker()
                    var begun = false
                    // (where the finger is on the screen: the row under it moves, and is drawn larger)
                    fun at(p: Offset) = spot[0]?.takeIf { it.isAttached }?.localToRoot(p)?.y ?: finger
                    fun drop() { place.also { p -> scope.launch(start = CoroutineStart.UNDISPATCHED) { p.snapTo(top()) } } }
                    detectDragGestures(
                        onDragStart = { p -> speed.resetTracking(); finger = at(p); from = ids.indexOf(id); dy = 0f; begun = false; last = id; scroll?.take(); dragging = id },
                        onDrag = { c, d ->
                            c.consume()
                            val y = at(c.position)
                            speed.addPosition(c.uptimeMillis, Offset(0f, y))
                            // (the first step only by what is past the little that makes it a drag)
                            dy += if (begun) y - finger else d.y
                            begun = true; finger = y
                            pass(id)
                        },
                        onDragEnd = {
                            drop(); thrown = speed.calculateVelocity().y
                            val elsewhere = ids.indexOf(id) != from
                            dragging = null
                            if (elsewhere) kept(ids.toList(), id)
                        },
                        onDragCancel = { drop(); dragging = null; ids.remove(id); ids.add(from.coerceIn(0, ids.size), id) },
                    )
                }
                Box(Modifier.zIndex(if (cards && last == id) 1f else 0f).fillMaxWidth().height(height).offset { IntOffset(0, (if (isHeld) top() else place.value).roundToInt()) }
                    .graphicsLayer { scaleX = 1f + .02f * lift.value; scaleY = scaleX; shadowElevation = 6.dp.toPx() * lift.value; this.shape = shape }) {
                    DragWays(if (i > 0) ({ last = id; by(-1); Unit }) else null, if (i < ids.size - 1) ({ last = id; by(1); Unit }) else null).row(id, i, isHeld, { lift.value }, handle)
                }
            }
        }
    }
}
