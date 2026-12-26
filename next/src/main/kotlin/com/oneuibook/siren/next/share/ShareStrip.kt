package com.oneuibook.siren.next.share

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.fingerDrag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Where the pictures stand beside each other (docs/SHARE_POPUP_PLAN.md 3), dp. Each has its own width, so a place in the row
 * is a number between two of them: 1.5 is half way from the second to the third, under 0 and past the last one are the
 * ends pulled further.
 */
internal class StripRow(val widths: List<Float>) {
    private val last = widths.lastIndex
    /** Each one's middle, from the first one's. */
    private val mid = FloatArray(widths.size).also { m -> for (i in 1..last) m[i] = m[i - 1] + widths[i - 1] / 2 + GAP + widths[i] / 2 }

    /** How far the row goes to the left for [p] to be in the middle. */
    fun way(p: Float): Float {
        if (last < 0) return 0f
        if (p <= 0f) return p * widths[0]
        if (p >= last) return mid[last] + (p - last) * widths[last]
        val i = p.toInt()
        return mid[i] + (mid[i + 1] - mid[i]) * (p - i)
    }

    /** The place that is in the middle [way] along. */
    fun place(way: Float): Float {
        if (last < 0) return 0f
        if (way <= 0f) return way / widths[0]
        if (way >= mid[last]) return last + (way - mid[last]) / widths[last]
        val i = (1..last).first { way <= mid[it] } - 1
        return i + (way - mid[i]) / (mid[i + 1] - mid[i])
    }

    /** The left edge of picture [i] from the middle of the room, with [p] there. */
    fun left(i: Int, p: Float) = mid[i] - widths[i] / 2 - way(p)

    /** Where a finger [way] along takes the row: with it, and past an end less and less, never over half that picture. */
    fun give(way: Float): Float = when {
        last < 0 -> 0f
        way < 0f -> -rubber(-way, widths[0] / 2)
        way > mid[last] -> mid[last] + rubber(way - mid[last], widths[last] / 2)
        else -> way
    }

    /** The finger's place when it takes the row at [way]: [give] the other way round. */
    fun taken(way: Float): Float = when {
        last < 0 -> 0f
        way < 0f -> -pulled(-way, widths[0] / 2)
        way > mid[last] -> mid[last] + pulled(way - mid[last], widths[last] / 2)
        else -> way
    }

    companion object {
        /** Between two pictures. */
        const val GAP = 12f
        /** So much of the sides is the neighbours'. */
        const val PEEK = 44f

        /** The width of a picture [h] tall at [ShareCard.W] in a room [room] wide and [tall] high. */
        fun width(room: Float, tall: Float, h: Int) = minOf(room - 2 * PEEK, tall * ShareCard.W / h)

        private fun rubber(x: Float, most: Float) = most * (1f - exp(-x / most))
        private fun pulled(x: Float, most: Float) = -most * ln(1f - (x / most).coerceAtMost(0.999f))
    }
}

/**
 * The row of pictures under the finger: it goes with it, and let go the nearest one comes to the middle, or after a flick the
 * next one its way, on the panel's spring at the finger's speed and never past its place (docs/DESIGN.md 1, 4 and 5).
 */
@Stable
internal class StripSlide(at: Int) {
    var row = StripRow(emptyList())
    /** What is in the middle: a picture, or a place between two ([StripRow]). */
    var p by mutableFloatStateOf(at.toFloat())
        private set
    /** The picture that plays: the one the row last stood still on, so that no video is opened while it moves. */
    var plays by mutableIntStateOf(at)
        private set
    private var goal = at
    private var from = at
    private var finger = 0f
    private var job: Job? = null

    fun grab() {
        job?.also { job = null }?.cancel()
        from = goal
        finger = row.taken(row.way(p))
    }

    /** The finger went [dx] to the right. */
    fun drag(dx: Float) {
        finger -= dx
        p = row.place(row.give(finger))
    }

    /** It let go at [speed], dp a second to the right; null: the touch was taken away. [pick]: the picture that comes to the middle. */
    fun land(scope: CoroutineScope, speed: Float?, pick: (Int) -> Unit) {
        val v = -(speed ?: 0f)
        val to = when {
            speed == null -> from
            abs(v) < FLICK -> p.roundToInt()
            v > 0f -> (floor(p).toInt() + 1).coerceAtMost(from + 1)
            else -> (ceil(p).toInt() - 1).coerceAtLeast(from - 1)
        }
        settle(scope, to.coerceIn(0, row.widths.lastIndex.coerceAtLeast(0)), v, pick)
    }

    /** Picture [i] was tapped. */
    fun go(scope: CoroutineScope, i: Int, pick: (Int) -> Unit) { if (i != goal) { job?.also { job = null }?.cancel(); settle(scope, i, 0f, pick) } }

    private fun settle(scope: CoroutineScope, to: Int, v: Float, pick: (Int) -> Unit) {
        goal = to
        pick(to)
        // (undispatched: the sheet may be going away with the finger still down)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val me = coroutineContext[Job]
            job = me
            animate(p, to.toFloat(), startSpeed(row, p, to, v), PlayerMotion.PANEL_SPRING) { x, _ -> if (job === me) p = x }
            if (job === me) { job = null; p = to.toFloat(); plays = to }
        }
    }

    companion object {
        /** A flick, dp a second. */
        const val FLICK = 300f

        /**
         * [v] (dp a second along the row) in places a second, as the spring from [p] to [to] starts with it: none away from
         * there, and no more than it takes in without going past (a spring without a bounce still does if it is thrown).
         */
        fun startSpeed(row: StripRow, p: Float, to: Int, v: Float): Float {
            val way = to - p
            val dp = row.way(to.toFloat()) - row.way(p)
            if (way == 0f || dp == 0f || v * dp <= 0f) return 0f
            val most = abs(way) * sqrt(PlayerMotion.PANEL_SPRING.stiffness)
            return (v * way / dp).coerceIn(-most, most)
        }
    }
}

/**
 * The finished pictures in one row (user 12-26 "가로 슬라이드로 선택"), [tall] dp high: the one in the middle is the one chosen
 * and shared, its neighbours look in from the sides, smaller and fainter. It alone plays its film in [moving].
 */
@Composable
internal fun Strip(s: Shots?, moving: Map<ShareCard.Look, ShareMotion>, chosen: ShareCard.Look?, slide: StripSlide, tall: Float, modifier: Modifier, pick: (ShareCard.Look) -> Unit) {
    val scope = rememberCoroutineScope()
    val looks = s?.plans.orEmpty().map { it.look }
    val film = moving[looks.getOrNull(slide.plays)]
    val clock = remember { mutableIntStateOf(0) }
    LaunchedEffect(film) {
        clock.intValue = 0
        val n = film?.frames ?: return@LaunchedEffect
        val from = withFrameNanos { it }
        while (true) withFrameNanos { clock.intValue = ((it - from) * ShareMotion.FPS.toLong() / 1_000_000_000L % n).toInt() }
    }
    val picked by rememberUpdatedState { i: Int -> looks.getOrNull(i)?.let(pick) ?: Unit }
    BoxWithConstraints(modifier.clipToBounds().pointerInput(slide) {
        fingerDrag(Orientation.Horizontal, grab = slide::grab, move = { slide.drag(it / density) }, letGo = { v -> slide.land(scope, v?.let { it / density }) { picked(it) } })
    }) {
        val room = maxWidth.value
        val row = remember(s?.plans?.map { it.h }, room, tall) { StripRow(s?.plans.orEmpty().map { StripRow.width(room, tall, it.h) }) }
        SideEffect { slide.row = row }
        if (s != null) for ((i, p) in s.plans.withIndex()) {
            val w = row.widths[i]
            val h = w * p.h / ShareCard.W
            val name = nameOf(p.look)
            val on = p.look == chosen
            Box(Modifier.offset { IntOffset((room / 2 + row.left(i, slide.p)).dp.roundToPx(), ((tall - h) / 2).dp.roundToPx()) }.size(w.dp, h.dp)
                .graphicsLayer {
                    val far = (i - slide.p).coerceIn(-1f, 1f)
                    val k = 1f - (1f - SMALL) * abs(far)
                    scaleX = k; scaleY = k; alpha = 1f - (1f - FAINT) * abs(far)
                    transformOrigin = TransformOrigin(if (far < 0f) 1f else 0f, 0.5f)
                }
                .testTag("$TAG_SHARE_SHOT:${p.look.name.lowercase()}").pressable(Press.ROW, { slide.go(scope, i) { picked(it) } }.takeIf { !on })
                .semantics { contentDescription = name; selected = on }) {
                val here = i == slide.plays
                Face(s, p, film.takeIf { here }, here) { clock.intValue }
            }
        }
    }
}

/** The pictures' place while no line is chosen: its frame, and in it [text], where to choose one; null: the first picture is on its way. */
@Composable
internal fun StripEmpty(tall: Float, text: String?, modifier: Modifier) {
    val look = LocalLook.current
    Box(modifier, contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(CORNER.dp)
        Box(Modifier.padding(horizontal = StripRow.PEEK.dp).width((tall * 1.25f).dp).fillMaxHeight().background(look.placeholder, shape).border(0.8.dp, look.coverRim, shape).padding(20.dp),
            contentAlignment = Alignment.Center) {
            if (text != null) BasicText(text, style = TextStyle(fontSize = 15.sp, color = look.text2, textAlign = TextAlign.Center))
        }
    }
}

/** A dot for each of [n] pictures, the one in the middle bright and a little larger; it goes over with the row. */
@Composable
internal fun Dots(n: Int, slide: StripSlide, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Box(modifier.fillMaxWidth().drawBehind {
        val step = (DOT + DOT_GAP).dp.toPx()
        for (i in 0 until n) {
            val k = (1f - abs(i - slide.p)).coerceIn(0f, 1f)
            drawCircle(lerp(look.text3, look.text, k), (DOT + (DOT_ON - DOT) * k).dp.toPx() / 2, Offset(size.width / 2 + (i - (n - 1) / 2f) * step, size.height / 2))
        }
    })
}

private const val SMALL = 0.9f
private const val FAINT = 0.5f
private const val DOT = 6f
private const val DOT_ON = 7f
private const val DOT_GAP = 7f
