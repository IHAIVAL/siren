package com.oneuibook.siren.next.look

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.LocalPagesCovered
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.min

/**
 * What is scrolled is not cut at its ends (user 2027-01-02 "모든 스크롤 바닥에 블러", "잘리는 건 뭐든 보기 싫어"): over the last
 * [bottom] dp it goes out of focus and away, into whatever is really behind it, and so at its head over [top] dp. Of an end it goes on
 * past by less there is only as much, and at the very end nothing: the last row is as clear as any. The one way for everything that
 * scrolls up and down; SoftEdgesEverywhereTest finds what has none. It goes before the scrolling in the chain.
 *
 * What it costs is a strip, not the list: the list is drawn as it is but for its strips, and only they are drawn again, out of focus at
 * half their size. That picture is kept: a list that is moved as a whole, or stands, has no blur made for it.
 *
 * [under], [covered]: how much of its head and of its foot, dp, is under something that is no glass, which is where its end is seen; read
 * as it is drawn.
 */
fun Modifier.softEdges(list: LazyListState, top: Dp = SoftEdges.TOP, bottom: Dp = SoftEdges.BOTTOM, under: (() -> Float)? = null, covered: (() -> Float)? = null): Modifier =
    graphicsLayer().then(EdgesElement(list, top, bottom, under, covered, false))

/** [fits]: what is seen before it is scrolled ends at the foot of its own accord, and is not cut there; that goes as it is scrolled. */
fun Modifier.softEdges(scroll: ScrollState, top: Dp = SoftEdges.TOP, bottom: Dp = SoftEdges.BOTTOM, fits: Boolean = false): Modifier =
    graphicsLayer().then(EdgesElement(scroll, top, bottom, null, null, fits))

object SoftEdges {
    val BOTTOM = 56.dp
    val TOP = 28.dp
    /** Each of them at most this much of what is seen of the list. */
    const val MOST = 0.25f
    /** How far out of focus, dp. */
    const val BLUR = 9f
    /** The blurred picture's size, a side. */
    private const val SMALL = 0.5f

    /** Sharp to [SHARP_TO] of the strip, gone at [SHARP_END]; the blurred one over it is whole by then and gone at the edge. */
    private const val SHARP_TO = 0.22f
    private const val SHARP_END = 0.62f
    private const val SOFT_FROM = 0.42f

    internal val ramp = { k: Float -> k * k * (3f - 2f * k) }
    private fun stops(at: (Float) -> Float) = Array(13) { i -> (i / 12f).let { it to Color.Black.copy(alpha = at(it).coerceIn(0f, 1f)) } }
    private fun way(x: Float, from: Float, to: Float) = ramp(((x - from) / (to - from)).coerceIn(0f, 1f))
    /** From where the strip begins (0) to the edge (1). */
    internal val SHARP = stops { 1f - way(it, SHARP_TO, SHARP_END) }
    internal val SOFT = stops { min(way(it, 0f, SHARP_TO + 0.06f), 1f - way(it, SOFT_FROM, 1f)) }
    /** Where a phone makes no blur of what moves ([Glass.movingBlurOk]): the list goes away alone. */
    internal val ALONE = stops { 1f - way(it, 0f, 1f) }

    /** Strips blurred since the app began, for the tests and the frame record. */
    @Volatile var blurred = 0; internal set

    /** px of [s] out of sight above ([foot] false) or below. */
    internal fun past(s: Any, foot: Boolean): Float = when (s) {
        is ScrollState -> if (foot) (s.maxValue - s.value).toFloat() else s.value.toFloat()
        is LazyListState -> if (!foot) { if (s.firstVisibleItemIndex > 0) Float.MAX_VALUE else s.firstVisibleItemScrollOffset.toFloat() }
            else s.layoutInfo.let { i ->
                val l = i.visibleItemsInfo.lastOrNull()
                if (l == null) 0f else if (l.index < i.totalItemsCount - 1) Float.MAX_VALUE else (l.offset + l.size + i.afterContentPadding - i.viewportEndOffset).toFloat()
            }
        else -> 0f
    }

    internal fun GraphicsLayer.blurOf(list: GraphicsLayer, scope: DrawScope, from: Float, high: Float, r: Float) = with(scope) {
        val w = ceil(size.width * SMALL).toInt(); val h = ceil(high * SMALL).toInt()
        record(this, layoutDirection, IntSize(w, h)) { scale(SMALL, SMALL, Offset.Zero) { translate(0f, -from) { drawLayer(list) } } }
        renderEffect = BlurEffect(r * SMALL, r * SMALL, TileMode.Clamp)
    }
    internal fun DrawScope.large(blur: GraphicsLayer, at: Float) = translate(0f, at) { scale(1f / SMALL, 1f / SMALL, Offset.Zero) { drawLayer(blur) } }
}

private data class EdgesElement(val of: Any, val top: Dp, val bottom: Dp, val under: (() -> Float)?, val covered: (() -> Float)?, val fits: Boolean) : ModifierNodeElement<EdgesNode>() {
    override fun create() = EdgesNode(of, top, bottom, under, covered, fits)
    override fun update(node: EdgesNode) { node.of = of; node.top = top; node.bottom = bottom; node.under = under; node.covered = covered; node.fits = fits }
}

private class EdgesNode(var of: Any, var top: Dp, var bottom: Dp, var under: (() -> Float)?, var covered: (() -> Float)?, var fits: Boolean) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var list: GraphicsLayer? = null
    private val head = Strip(); private val foot = Strip()
    private var watch: Job? = null
    private var told: ObserverHandle? = null
    /** When the list last moved, and whether the next drawing is only [follow]'s. */
    private var moved = 0L
    private var again = false

    /** The strip's blurred picture, and it within the strip's mask. */
    private class Strip { var blur: GraphicsLayer? = null; var masked: GraphicsLayer? = null }

    override fun ContentDrawScope.draw() {
        val end = size.height - (covered?.invoke() ?: 0f) * density
        val begin = (under?.invoke() ?: 0f) * density
        val most = (end - begin) * SoftEdges.MOST
        val t = if (top > 0.dp) minOf(SoftEdges.past(of, false), top.toPx(), most) else 0f; val b = if (bottom > 0.dp) minOf(SoftEdges.past(of, true), if (fits) SoftEdges.past(of, false) else Float.MAX_VALUE, minOf(bottom.toPx(), most)) else 0f
        if (size.width < 1f || t < 1f && b < 1f) { rest(); drawContent(); return }
        val g = requireGraphicsContext()
        val all = list ?: g.createGraphicsLayer().also { list = it }
        all.record { this@draw.drawContent() }
        // (to the sides it goes on past its own: a row taken up is a little wider than the list)
        val side = SIDE.dp.toPx()
        clipRect(-side, if (t < 1f) -side else begin + t, size.width + side, if (b < 1f) size.height + side else end - b) { drawLayer(all) }
        val blurs = Glass.movingBlurOk && !Without.BLUR.now
        if (t >= 1f) edge(all, head, begin, t, false, blurs)
        if (b >= 1f) edge(all, foot, end - b, b, true, blurs)
        if (again) again = false else moved = Moving.clock()
        if (blurs) follow() else unfollow()
    }

    private fun ContentDrawScope.edge(all: GraphicsLayer, s: Strip, from: Float, high: Float, foot: Boolean, blurs: Boolean) {
        val side = SIDE.dp.toPx()
        fun mask(stops: Array<Pair<Float, Color>>, y: Float) = if (foot) Brush.verticalGradient(*stops, startY = y, endY = y + high) else Brush.verticalGradient(*stops, startY = y + high, endY = y)
        // (the letters themselves, in the very frame they change in)
        val box = Rect(-side, from, size.width + side, from + high)
        drawContext.canvas.saveLayer(box, PAINT)
        clipRect(box.left, box.top, box.right, box.bottom) { drawLayer(all) }
        drawRect(mask(if (blurs) SoftEdges.SHARP else SoftEdges.ALONE, from), box.topLeft, box.size, blendMode = BlendMode.DstIn)
        drawContext.canvas.restore()
        if (!blurs) return
        val g = requireGraphicsContext()
        val blur = s.blur ?: g.createGraphicsLayer().also { s.blur = it }
        val r = SoftEdges.BLUR.dp.toPx()
        // (what is beside the strip comes into it)
        val more = minOf(2 * r, size.height - high)
        val start = if (foot) from - more else 0f
        with(SoftEdges) { blur.blurOf(all, this@edge, start, high + more, r) }
        SoftEdges.blurred++
        val masked = s.masked ?: g.createGraphicsLayer().also { s.masked = it; it.compositingStrategy = CompositingStrategy.Offscreen }
        masked.record(IntSize(ceil(size.width).toInt(), ceil(high).toInt())) {
            with(SoftEdges) { large(blur, start - from) }
            drawRect(mask(SoftEdges.SOFT, 0f), Offset.Zero, Size(this.size.width, high), blendMode = BlendMode.DstIn)
        }
        translate(0f, from) { drawLayer(masked) }
    }

    /**
     * The blurred picture is kept, and a cover that comes in on a list that stands does not touch it: whatever changes in the app, it is
     * made again a moment after, seldom once the list has stood for a while, and not while the player or a page is on its way or the
     * pages are covered.
     */
    private fun follow() {
        if (watch != null || !isAttached) return
        val changes = Channel<Unit>(Channel.CONFLATED)
        told = Snapshot.registerApplyObserver { _, _ -> changes.trySend(Unit) }
        watch = coroutineScope.launch {
            for (c in changes) {
                do delay(if (Moving.clock() - moved < NEW_MS) SOON_MS else LATE_MS) while (!Moving.resting || covered())
                changes.tryReceive()
                again = true
                invalidateDraw()
            }
        }
    }
    private fun covered() = currentValueOf(LocalPagesCovered)?.invoke() == true
    private fun unfollow() { told?.dispose(); told = null; watch?.cancel(); watch = null }

    private fun rest() {
        unfollow()
        if (list == null) return
        val g = requireGraphicsContext()
        for (s in listOf(head, foot)) { s.masked?.let(g::releaseGraphicsLayer); s.blur?.let(g::releaseGraphicsLayer); s.masked = null; s.blur = null }
        list?.let(g::releaseGraphicsLayer); list = null
    }
    override fun onDetach() = rest()

    private companion object {
        val PAINT = Paint()
        const val SIDE = 30
        const val NEW_MS = 4_000L
        const val SOON_MS = 250L
        const val LATE_MS = 1_000L
    }
}
