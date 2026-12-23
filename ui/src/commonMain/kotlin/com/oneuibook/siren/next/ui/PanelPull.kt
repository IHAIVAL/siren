package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Velocity

/**
 * The list on the phone's queue / song info sheet under a finger (docs/CIDER_MOTION_PLAN.md 8-4). Pulled up, the sheet first
 * goes on to its second rest, 1:1, and then the list is scrolled; pulled down, the list first goes to its top, and then
 * the sheet comes down. One of the sheet's two ways a gesture ([PlayerMotion.tall] or [PlayerMotion.sheet]), let go as its head is.
 */
internal class PanelPull(private val motion: PlayerMotion) : NestedScrollConnection {
    /** What a whole way of each is, px; 0: there is no such way (the queue beside the cover). */
    var tallSpan = 0f
    var sheetSpan = 0f
    /** Only a finger moves the sheet, not a wheel or a screen reader's scroll, which nothing lets go of. */
    internal var finger = false

    private var way: Animatable<Float, *>? = null
    /** Where the finger has it (what is asked of [way] is there a frame later). */
    private var at = 0f

    private fun take(a: Animatable<Float, *>) { way = a; at = a.value }

    private fun move(dy: Float): Offset {
        val span = if (way === motion.tall) tallSpan else sheetSpan
        val from = at
        at = (at - dy / span).coerceIn(0f, 1f)
        if (at != from) way?.let { motion.dragTo(it, at) }
        return Offset(0f, (from - at) * span)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val dy = available.y
        if (dy == 0f || !finger || source != NestedScrollSource.UserInput) return Offset.Zero
        if (way == null && dy < 0f && tallSpan > 1f && motion.sheet.targetValue >= 1f && motion.tall.value < 1f) take(motion.tall)
        // (between its rests the sheet is what the finger has, both ways; at the lower one it goes up first)
        return if (way != null && at < 1f && (dy < 0f || at > 0f)) move(dy) else Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val dy = available.y
        if (dy <= 0f || !finger || source != NestedScrollSource.UserInput) return Offset.Zero
        if (way == null && sheetSpan > 1f && motion.sheet.targetValue >= 1f) take(if (motion.tall.targetValue > 0f) motion.tall else motion.sheet)
        return if (way != null && at > 0f) move(dy) else Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val a = way ?: return Velocity.Zero
        val span = if (a === motion.tall) tallSpan else sheetSpan
        way = null
        // (all the way up: what is left of the finger's speed is the list's)
        if (at >= 1f) return Velocity.Zero
        motion.release(a, -available.y / span)
        return available
    }

    /** The finger's sheet is gone from under it (the window changed): to its nearer rest, as a let-go without speed. */
    fun settle() { way?.let { way = null; motion.release(it, 0f) } }

    /**
     * The room under a list's last row, px: the list is laid out for the upper rest, and at the lower one its foot is out of
     * the window ([under]), so there it has as much more to scroll. It changes only while nothing moves, and at the upper rest
     * goes no faster than the list leaves it, so no row ever jumps.
     */
    class Foot {
        var px by mutableIntStateOf(0)
            private set

        suspend fun follow(motion: PlayerMotion, scroll: ScrollState, under: () -> Float) {
            snapshotFlow { if (motion.tall.isRunning || scroll.isScrollInProgress) null else Triple(motion.tall.value, under(), scroll.maxValue) }.collect { rest ->
                val (tall, out, max) = rest ?: return@collect
                if (tall <= 0f) px = Math.round(out)
                else if (tall >= 1f) px = minOf(px, maxOf(0, scroll.value - (max - px)))
            }
        }
    }
}

/** [PanelPull.Foot] of the list scrolled by [scroll], [under] px of which are under the window's foot now. */
@Composable
internal fun panelFoot(motion: PlayerMotion, scroll: ScrollState, under: () -> Float): () -> Int {
    val foot = remember(motion, scroll) { PanelPull.Foot() }
    val now by rememberUpdatedState(under)
    LaunchedEffect(foot) { foot.follow(motion, scroll) { now() } }
    return remember(foot) { { foot.px } }
}

/** What [pull] moves the sheet by: this holds the scrolled list. */
internal fun Modifier.panelPull(pull: PanelPull): Modifier = pointerInput(pull) {
    awaitPointerEventScope { while (true) pull.finger = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed } }
}.nestedScroll(pull)

/** [px] more under what is scrolled, only as far as it does not fit without. */
internal fun Modifier.footRoom(px: () -> Int): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0))
    layout(p.width, maxOf(c.minHeight, p.height + px())) { p.place(0, 0) }
}
