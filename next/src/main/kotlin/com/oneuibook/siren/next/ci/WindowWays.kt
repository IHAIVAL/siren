package com.oneuibook.siren.next.ci

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.BlurBitmapCache
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.ui.PlayerMotion
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * docs of the adaptive mode, stage 2a: a fold, an unfold, a turn and a resize of the window as movements of the frame record, from
 * where the shell is first composed for the new size to [FRAMES] frames after the last change, each with what had to be made for it
 * ([note]). Sizes, kinds, counts and times only. Test builds alone, as the record.
 *
 * A window at rest draws nothing: a refresh without a frame here may also be one that had nothing to draw.
 */
internal class WindowWays {
    /** How the window stood: its size in dp, its display's two sides in px, whether that lies on its side. */
    data class Stood(val w: Float, val h: Float, val long: Float, val short: Float, val sideways: Boolean, val kind: WindowKind) {
        override fun toString() = "${kind.name.lowercase()} ${Math.round(w)} x ${Math.round(h)}"
    }

    /** What is counted over a change, as it stands now. */
    private class Counts {
        val pages = Composed.pages; val made = Composed.made; val player = Composed.player
        val backdrops = BlurBitmapCache.blurBuilds; val poured = Stage.pouredMade.get(); val here = Stage.pouredHere.get(); val lines = LyricsHooks.laidOut.get()
    }

    private var last: Stood? = null
    private var from: Stood? = null
    private var counts: Counts? = null
    private var name = ""
    private var id = 0L
    private var steps = 0
    /** One more with each change: what the frames after it are counted from. */
    var changes = 0
        private set

    /** The window stands like [now] (main thread, before anything is composed for it). A change like the one going on is part of that one. */
    fun seen(now: Stood, state: () -> String) {
        val was = last
        last = now
        val what = (if (was == null) null else nameOf(was, now)) ?: return
        changes++
        // (the display and the window's size can come a frame apart, either first: both are the one fold)
        if (id != 0L && (name == what || folds(name))) { steps++; return }
        if (id != 0L && folds(what)) { name = nameOf(from!!, now) ?: what; steps++; id = FrameStats.movedAs(id, name); return }
        ended(state)
        counts = Counts(); from = was; name = what; steps = 1
        id = FrameStats.besideBegan(what)
    }

    /** What goes on is over. */
    fun ended(state: () -> String) {
        val c = counts ?: return
        val now = last ?: return
        if (id != 0L) { FrameStats.moveNoted(id, note(c, now, state())); FrameStats.moveEnded(id) }
        id = 0L; counts = null
    }

    private fun note(c: Counts, now: Stood, state: String): String {
        fun since(a: Int, b: Int) = (b - a).coerceAtLeast(0)
        return "$from → $now dp" + (if (steps > 1) " in $steps steps" else "") + ", $state, " + first(FrameStats.shownAfter(id)) + ", " +
            backdrop(id, Stage.backDrawn, Stage.backMissing, Stage.backThere) +
            ", pages composed ${since(c.pages, Composed.pages)} (new ${since(c.made, Composed.made)}), player ${since(c.player, Composed.player)}" +
            ", backdrops made ${since(c.backdrops, BlurBitmapCache.blurBuilds)}, poured ${since(c.poured, Stage.pouredMade.get())} (in a drawing ${since(c.here, Stage.pouredHere.get())})" +
            ", lyric lines laid out ${(LyricsHooks.laidOut.get() - c.lines).coerceAtLeast(0L)}"
    }

    companion object {
        /** So many frames after a change it is over. */
        const val FRAMES = 30
        /** With the screen off no frame comes: it is over after this long all the same. */
        const val LONGEST_MS = 2_000L

        /** What came between [was] and [now]; null: the window is as large as it was. */
        fun nameOf(was: Stood, now: Stood): String? = when {
            abs(was.long - now.long) > 1f || abs(was.short - now.short) > 1f -> if (now.long * now.short > was.long * was.short) "window unfold" else "window fold"
            abs(was.w - now.w) < 0.5f && abs(was.h - now.h) < 0.5f -> null
            was.sideways != now.sideways -> "window turn"
            else -> "window resize"
        }

        private fun folds(name: String) = name == "window fold" || name == "window unfold"
        private fun ms(ns: Long) = "${ns / 1_000_000L} ms"
        fun first(shown: Long?) = if (shown == null) "first frame not told" else "first frame after ${ms(shown)}"

        /** From when a background was last drawn at all, last drawn in place of the one asked for, and the right one first after that. */
        fun backdrop(at: Long, drawn: Long, missing: Long, there: Long) = when {
            drawn < at -> "no backdrop drawn"
            missing < at -> "its backdrop there at once"
            there > missing -> "its backdrop after ${ms(there - at)}"
            else -> "its backdrop not there yet"
        }
    }
}

/** The shell's window [win] of [kind], on a display lying on its [sideways] side or not, told to the frame record when it changes. */
@Composable
internal fun WindowWatch(win: WindowSpec, kind: WindowKind, sideways: Boolean, motion: PlayerMotion) {
    if (!FrameStats.enabled) return
    val ways = remember { WindowWays() }
    val state = remember(motion, kind.split) { { if (motion.open.value <= 0f) "player shut" else if (motion.lyrics.value > 0f) "lyrics open" else if (kind.split && motion.expand.value < 1f) "player open beside the pages" else "player open over all of it" } }
    ways.seen(WindowWays.Stood(win.w, win.h, win.displayLong * win.density, win.displayShort * win.density, sideways, kind), state)
    LaunchedEffect(ways.changes) {
        if (ways.changes == 0) return@LaunchedEffect
        withTimeoutOrNull(WindowWays.LONGEST_MS) { repeat(WindowWays.FRAMES) { withFrameNanos { } } }
        ways.ended(state)
    }
    DisposableEffect(ways) { onDispose { ways.ended(state) } }
}
