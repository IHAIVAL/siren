package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity

/**
 * The list on the phone's queue / song info sheet under a finger. Up, it is scrolled and nothing else; the sheet has one rest
 * (user 12-25 "위로 추가 전개 필요없을지도...스크롤이랑 겹쳐"). Pulled down while it is at its top, the sheet comes down with the
 * finger, 1:1, and is let go as its head is. A gesture that began further down the list is the list's to its end: the flick
 * that brings it to its top does not take the sheet down with it.
 */
internal class PanelPull(
    private val motion: PlayerMotion,
    /** How far the sheet's whole way is, px; 0: there is no such way (the queue beside the cover). */
    private val span: () -> Float,
    /** A list left this little under its top is at its top, px. */
    private val slack: Float,
    /** What it moves: the sheet, or the info over the panel beside a tablet's page. */
    private val sheet: Animatable<Float, *> = motion.sheet,
) : NestedScrollConnection {
    /** Only a finger moves the sheet, not a wheel or a screen reader's scroll, which nothing lets go of. */
    private var finger = false
    /** How much further down the list is scrolled than when the finger came down, px. */
    private var gone = 0f
    /** The finger has the sheet, and where (what is asked of it is there a frame later). */
    private var has = false
    private var at = 0f

    fun touched(down: Boolean) {
        if (down && !finger) { settle(); gone = 0f }
        finger = down
    }

    private fun move(dy: Float): Offset {
        val from = at; val way = span()
        if (way <= 1f) return Offset.Zero // (gone from under the finger: [settle] comes)
        at = (at - dy / way).coerceIn(0f, 1f)
        if (at != from) motion.dragTo(sheet, at)
        return Offset(0f, (from - at) * way)
    }

    /** While the finger has the sheet it has it both ways, up to its rest; from there on the list is scrolled again. */
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (has && finger && source == NestedScrollSource.UserInput && at < 1f) move(available.y) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!finger || source != NestedScrollSource.UserInput) return Offset.Zero
        gone -= consumed.y
        if (available.y <= 0f) return Offset.Zero
        if (!has) {
            if (gone < -slack || span() <= 1f || sheet.targetValue < 1f) return Offset.Zero
            has = true; at = motion.at(sheet)
        }
        return move(available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!has) return Velocity.Zero
        has = false
        // (back at its rest: the finger's speed is the list's)
        val back = at >= 1f; val way = span()
        motion.release(sheet, if (back || way <= 1f) 0f else -available.y / way)
        return if (back) Velocity.Zero else available
    }

    /** The sheet is gone from under the finger (the window changed): to its nearer end, as a let-go without speed. */
    fun settle() { if (has) { has = false; motion.release(sheet, 0f) } }

    companion object {
        const val SLACK_DP = 8f
    }
}

/** What [pull] moves the sheet by: this holds the scrolled list. */
internal fun Modifier.panelPull(pull: PanelPull): Modifier = pointerInput(pull) {
    awaitPointerEventScope { while (true) pull.touched(awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }) }
}.nestedScroll(pull)
