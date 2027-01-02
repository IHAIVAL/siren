package com.oneuibook.siren.next.desktop.design

import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.Desk
import com.oneuibook.siren.next.browse.LocalDesk

/**
 * A thin line that is drawn along: the song's time, the volume. [at]: 0–1, read as it is drawn, so only the line is drawn anew.
 * Pressed anywhere it goes there at once and follows; [moves] hears of the way there (null: only of its end), [done] of the end.
 * Its knob is there under the mouse. [turn]: how far a notch of the wheel moves it. [over]: what stands on the part
 * before the knob, under the line itself: up to where, at which height, and whether it is being drawn along. [tip]: what is said of a
 * place on the line, over it for as long as the mouse is there or draws along. [line]: how thick it is.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Slider(at: () -> Float, name: String, modifier: Modifier, ink: Color, rail: Color, enabled: Boolean = true, turn: Float = 0f, over: (DrawScope.(to: Float, y: Float, held: Boolean) -> Unit)? = null, tip: ((Float) -> String)? = null, line: Dp = LINE, moves: ((Float) -> Unit)? = null, done: (Float) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val near by src.collectIsHoveredAsState()
    var held by remember { mutableStateOf<Float?>(null) }
    val go by rememberUpdatedState(moves)
    val end by rememberUpdatedState(done)
    val now by rememberUpdatedState(at)
    val knob = rememberGoing(if (enabled && (near || held != null)) 1f else 0f, tween(Times.HOVER), "knob")
    Spacer(modifier.height(18.dp).then(if (tip != null && enabled) Modifier.tells(tip, line) else Modifier).semantics {
        contentDescription = name
        progressBarRangeInfo = ProgressBarRangeInfo(now().coerceIn(0f, 1f), 0f..1f)
        setProgress { end(it.coerceIn(0f, 1f)); true }
    }.then(if (!enabled) Modifier else Modifier.hoverable(src).then(if (turn == 0f) Modifier else Modifier.onPointerEvent(PointerEventType.Scroll) { e ->
        val c = e.changes.first()
        if (c.scrollDelta.y == 0f) return@onPointerEvent
        c.consume()
        end((now() - turn * c.scrollDelta.y).coerceIn(0f, 1f))
    }).pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            fun of(x: Float) = part(x, size.width, line.toPx())
            down.consume()
            held = of(down.position.x).also { go?.invoke(it) }
            try {
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val k = of(c.position.x)
                    c.consume()
                    if (!c.pressed) { end(k); break }
                    if (k != held) { held = k; go?.invoke(k) }
                }
            } finally { held = null }
        }
    }).drawBehind {
        val k = (held ?: now()).coerceIn(0f, 1f)
        val t = line.toPx()
        val y = size.height / 2f
        val x = t / 2f + (size.width - t) * k
        drawLine(rail, Offset(t / 2f, y), Offset(size.width - t / 2f, y), t, StrokeCap.Round)
        // (it begins at the line's round end)
        if (over != null) translate(left = t / 2f) { over(x - t / 2f, y, held != null) }
        if (k > 0f) drawLine(ink, Offset(t / 2f, y), Offset(x, y), t, StrokeCap.Round)
        val seen = knob()
        val r = maxOf(6.dp, line * 0.9f).toPx()
        if (seen > 0f) drawCircle(ink.copy(alpha = ink.alpha * seen), r, Offset(x.coerceIn(r, size.width - r), y))
    })
}

private val LINE = 4.dp
/** The player's own lines: the play bar's and the whole window's. */
internal val THICK = 8.dp
/** What is said of a place stands this far over the line, dp, beside the gap every tip keeps. */
private val CLEAR = 7.dp

/** Which part of a line [width] px long the pointer at [x] is at; its ends are round, [line] px thick. */
private fun part(x: Float, width: Int, line: Float) = ((x - line / 2) / (width - line)).coerceIn(0f, 1f)

/** Says [tip] of the place the mouse is at, at once and over it; a finger's place only while it draws along. */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.tells(tip: (Float) -> String, thick: Dp): Modifier = composed {
    val desk = LocalDesk.current ?: return@composed Modifier
    val says by rememberUpdatedState(tip)
    val shown = remember { arrayOfNulls<Desk.Tip>(1) }
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun quiet() { if (shown[0] != null && desk.tip === shown[0]) desk.tip = null; shown[0] = null }
    DisposableEffect(desk) { onDispose { quiet() } }
    fun AwaitPointerEventScope.tell(e: PointerEvent) {
        val c = e.changes.first()
        val inside = c.position.x in 0f..size.width.toFloat() && c.position.y in 0f..size.height.toFloat()
        if (!c.pressed && (c.type != PointerType.Mouse || !inside)) { quiet(); return }
        val on = at[0]?.takeIf { it.isAttached } ?: return
        val line = thick.toPx()
        val p = on.localToRoot(Offset(c.position.x.coerceIn(line / 2, size.width - line / 2), size.height / 2f))
        val clear = CLEAR.toPx()
        shown[0] = Desk.Tip(says(part(c.position.x, size.width, line)), Rect(p.x, p.y - clear, p.x, p.y + clear), over = true).also { desk.tip = it }
    }
    onGloballyPositioned { at[0] = it }.onPointerEvent(PointerEventType.Enter) { tell(it) }.onPointerEvent(PointerEventType.Move) { tell(it) }.onPointerEvent(PointerEventType.Press) { tell(it) }
        .onPointerEvent(PointerEventType.Release) { tell(it) }.onPointerEvent(PointerEventType.Exit) { if (!it.changes.first().pressed) quiet() }
}
