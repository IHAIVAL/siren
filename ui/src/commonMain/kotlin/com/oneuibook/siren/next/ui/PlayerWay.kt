package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.UnderPlayer
import com.oneuibook.siren.next.layout.PlayerLayout
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.layout.Box as LBox

/**
 * docs/CIDER_MOTION_PLAN.md 6, stage 1, 3 (docs/ALBUM_STUTTER_PLAN.md S6): a movement of the player is read where a thing is
 * placed or drawn, not where the screen is composed. Read there it made the whole screen anew at every step (about 200
 * composables a frame, 9–19 ms on the 폴드 울트라, more than the 8.3 ms a frame has).
 *
 * What of the way out of the music bar ([way], [Layout.opening]) the screen is composed from after all: each of these turns
 * once on the way, and only what reads it is composed for it.
 */
internal class OpenSteps(way: State<PlayerLayout>, open: () -> Float, win: WindowSpec) {
    /** Where the pages are, or none: under the player standing open over the whole window. */
    val pages: LBox? by derivedStateOf { way.value.pages }
    val shut: Boolean by derivedStateOf { open() <= 0f }
    val begun: Boolean by derivedStateOf { open() > 0.001f }
    /** All but there: what it can do open it does from here on. */
    val near: Boolean by derivedStateOf { open() >= 0.95f }
    /** The pane has the status bar: all of it, or its end beside the pages. */
    val fullTop: Boolean by derivedStateOf { top(way.value, open(), win) && way.value.pane.l <= 0.5f }
    val beside: Boolean by derivedStateOf { way.value.let { top(it, open(), win) && standsBeside(it) } }
    /** Of what is behind the status bar more is the black the pages, made smaller, leave free than they ([UnderPlayer]). */
    val gap: Boolean by derivedStateOf { way.value.pages != null && UnderPlayer.blackAtBar(open(), win.h, win.insets.top) }
    /** The music bar's names are still there. */
    val text: Boolean by derivedStateOf { way.value.let { it.bar != null && it.barText > 0.01f } }
    /** The band and the grip are there; the grip can be taken. */
    val band: Boolean by derivedStateOf { way.value.bandAlpha > 0.004f }
    val touch: Boolean by derivedStateOf { way.value.handleTouch }

    companion object {
        private fun top(l: PlayerLayout, k: Float, win: WindowSpec) = k >= 0.5f && l.pane.t <= 0.5f && l.pane.r >= win.w - 0.5f
        /** [l] has the pages at its left. */
        fun standsBeside(l: PlayerLayout) = l.pages != null && l.pane.l > 0.5f
    }
}

/** A scope of its own: what [content] reads composes it again, and nothing round it. */
@Composable
internal fun Own(content: @Composable () -> Unit) = content()

/** [place] at a place on its way: read as it is laid out, so a movement composes nothing for it. */
fun Modifier.placed(at: () -> LBox): Modifier = this.layout { m, _ ->
    val b = at()
    val w = b.w.coerceAtLeast(0f).dp.roundToPx(); val h = b.h.coerceAtLeast(0f).dp.roundToPx()
    val p = m.measure(Constraints.fixed(w, h))
    layout(w, h) { at().let { p.placeRelative(it.l.dp.roundToPx(), it.t.dp.roundToPx()) } }
}
