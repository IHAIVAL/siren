package com.oneuibook.siren.next.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.UnderPlayer
import com.oneuibook.siren.next.browse.PAGES_AS_PICTURES
import com.oneuibook.siren.next.layout.Cards
import com.oneuibook.siren.next.layout.PlayerLayout
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Without
import kotlinx.coroutines.flow.first

/**
 * docs/CIDER_MOTION_PLAN.md 6, stage 1, 3 (docs/ALBUM_STUTTER_PLAN.md S6): a movement of the player is read where a thing is
 * placed or drawn, not where the screen is composed. Read there it made the whole screen anew at every step (about 200
 * composables a frame, 9–19 ms on the 폴드 울트라, more than the 8.3 ms a frame has).
 *
 * What of the way out of the music bar ([way], [Layout.opening]) the screen is composed from after all: each of these turns
 * once on the way, and only what reads it is composed for it.
 */
internal class OpenSteps(way: State<PlayerLayout>, open: () -> Float, win: WindowSpec, private val lives: Lives? = null, ahead: () -> Boolean) : RememberObserver {
    private val mine = ArrayList<Live<*>>()
    private fun <T> step(what: () -> T): State<T> = if (lives == null) derivedStateOf(what) else Live(lives, what).also { mine += it }
    override fun onRemembered() = mine.forEach { it.onRemembered() }
    override fun onForgotten() = mine.forEach { it.onForgotten() }
    override fun onAbandoned() {}

    /** Where the pages are, or none: under the player standing open over the whole window, but for the moment before it leaves it ([PlayerMotion.ahead]). */
    val pages: LBox? by step { way.value.pages ?: if (ahead()) win.box else null }
    val shut: Boolean by step { open() <= 0f }
    val begun: Boolean by step { open() > 0.001f }
    /** On its way. */
    val moves: Boolean by step { open().let { it > 0f && it < 1f } }
    /** All but there: what it can do open it does from here on. */
    val near: Boolean by step { open() >= 0.95f }
    /** The pane has the status bar: all of it, or its end beside the pages. */
    val fullTop: Boolean by step { top(way.value, open(), win) && way.value.pane.l <= 0.5f }
    val beside: Boolean by step { way.value.let { top(it, open(), win) && standsBeside(it) } }
    /** Of what is behind the status bar more is the black the pages, made smaller, leave free than they ([UnderPlayer]). */
    val gap: Boolean by step { way.value.pages != null && UnderPlayer.blackAtBar(open(), win.h, win.insets.top) }
    /** The music bar's names are still there. */
    val text: Boolean by step { way.value.let { it.bar != null && it.barText > 0.01f } }
    /** The band and the grip are composed: with the pane, though they show only as it comes to rest (nothing is made at that moment); the grip can be taken. */
    val band: Boolean by step { way.value.paneAlpha > 0.004f }
    val touch: Boolean by step { way.value.handleTouch }

    companion object {
        private fun top(l: PlayerLayout, k: Float, win: WindowSpec) = k >= 0.5f && l.pane.t <= maxOf(0.5f, Cards.top(win) / 2f) && l.pane.r >= win.w - 0.5f - Cards.side(win)
        /** [l] has the pages at its left. */
        fun standsBeside(l: PlayerLayout) = l.pages != null && l.pane.l > 0.5f
    }
}

/**
 * The widths of the pages under the player or beside it, dp: [beside] once it stands beside them (0: it never does), [now] on
 * this frame. The lyrics opening take the handle along, so both are others on every frame then: they are read where things are
 * laid out, or through a step that turns once or twice (docs/STUTTER_ROUND5_PLAN.md W4).
 */
class PagesRoom(val beside: () -> Float, val now: () -> Float)

/**
 * Whether nobody can see what is composed here: the shut player, which stays made under the window's foot. What moves by itself
 * there rests then (12-25, battery: a song playing on asked for a frame at every refresh of the screen for the shut player's
 * bar, wave and lyric line).
 */
internal val LocalUnseen = androidx.compose.runtime.staticCompositionLocalOf<() -> Boolean> { { false } }

/** Comes back once it is seen ([LocalUnseen]). */
internal suspend fun untilSeen(unseen: () -> Boolean) { if (unseen()) androidx.compose.runtime.snapshotFlow(unseen).first { !it } }

/**
 * A finger on the player: where it came down goes into [at] (px, in this box), and while it may yet pull the player down what
 * goes with the player is made the picture it is on its way ([PlayerMotion.hold]). Where that is so is the player's drag's own
 * rule: nothing raised over it, and not the full window of a split ([beside]: it stands beside the pages). Lifted, or once
 * another has taken the finger up (the seek bar, a list, the cover's swipe, a pull up), they are let go of.
 */
internal fun Modifier.playerTouch(motion: PlayerMotion, at: FloatArray, beside: Boolean): Modifier = pointerInput(motion, beside) {
    awaitEachGesture {
        val dn = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        at[0] = dn.position.x; at[1] = dn.position.y
        if (motion.progress.let { it.lyrics > 0f || it.sheet > 0f || beside && it.expand > 0.001f }) return@awaitEachGesture
        motion.hold()
        try {
            do {
                val e = awaitPointerEvent(PointerEventPass.Final)
                val elses = !motion.has(motion.open) && e.changes.any { it.pressed && it.previousPressed && it.isConsumed }
            } while (!elses && e.changes.any { it.pressed })
        } finally { motion.letGo() }
    }
}

/** A scope of its own: what [content] reads composes it again, and nothing round it. */
@Composable
internal fun Own(content: @Composable () -> Unit) = content()

/**
 * What does not change by itself while the player comes out of the music bar or goes back ([moves]; and as it is drawn ahead,
 * [PlayerMotion.ahead]) is one picture then, made smaller with the pane: its letters and signs were cut anew for each size on
 * the way (docs/CIDER_MOTION_PLAN.md 6, stage 1, 4; docs/ALBUM_STUTTER_PLAN.md S6). [what] takes this one out of a frame record.
 */
internal fun Modifier.pictureWhile(what: Without, moves: () -> Boolean): Modifier = graphicsLayer {
    compositingStrategy = if (PAGES_AS_PICTURES && moves() && !what.now) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}

/**
 * [place] at a place on its way: read as it is laid out, so a movement composes nothing for it. To its parent it is as large as
 * the room it was given, whatever it is on the way: another size on each step had the parent laid out again, and everything
 * beside this one (the pages under the player, with home's glass) told its place anew (docs/PLAYER_STUTTER_PLAN.md T3).
 */
fun Modifier.placed(at: () -> LBox): Modifier = this.layout { m, room ->
    val b = at()
    val w = b.w.coerceAtLeast(0f).dp.roundToPx(); val h = b.h.coerceAtLeast(0f).dp.roundToPx()
    val p = m.measure(Constraints.fixed(w, h))
    layout(if (room.hasBoundedWidth) room.maxWidth else w, if (room.hasBoundedHeight) room.maxHeight else h) { at().let { p.placeRelative(it.l.dp.roundToPx(), it.t.dp.roundToPx()) } }
}

/**
 * What [what] says now, of a thing that goes with the player (docs/STUTTER_ROUND3_PLAN.md U1: the lyrics', the queue's and the
 * full window's ways made the whole player anew on every frame, about 500 composables of it). Read where a thing is laid out or
 * drawn it is as it is on that frame, and nothing is composed for it. Read where the screen is composed, that is composed again
 * only as this turns to another value: there it has to be something that turns once or twice on a way (there or not, a size of
 * letters), never a place or a strength. All of a screen's are gone through once a frame, in one go ([Lives]).
 */
@Composable
internal fun <T> live(what: () -> T): State<T> {
    val lives = LocalLives.current ?: return remember(what) { derivedStateOf(structuralEqualityPolicy(), what) }
    return remember(lives, what) { Live(lives, what) }
}

/** [placed], for a place given in a composition: told to its own one alone, and only when it is another place. */
@Composable
internal fun Modifier.goes(at: () -> LBox): Modifier {
    val box = live(at)
    return this.then(remember(box) { Modifier.placed { box.value } })
}

/** As large as [at] says, whatever room there is, from the room's own top left corner; its place is its parent's. */
internal fun Modifier.sized(at: () -> LBox): Modifier = this.layout { m, room ->
    val b = at()
    val p = m.measure(Constraints.fixed(b.w.coerceAtLeast(0f).dp.roundToPx(), b.h.coerceAtLeast(0f).dp.roundToPx()))
    layout(room.constrainWidth(p.width), room.constrainHeight(p.height)) { p.placeRelative(0, 0) }
}

/** Its own size, [x] and [y] dp off its place. */
internal fun Modifier.off(x: () -> Float, y: () -> Float): Modifier = this.layout { m, room ->
    val p = m.measure(room)
    layout(p.width, p.height) { p.placeRelative(x().dp.roundToPx(), y().dp.roundToPx()) }
}
