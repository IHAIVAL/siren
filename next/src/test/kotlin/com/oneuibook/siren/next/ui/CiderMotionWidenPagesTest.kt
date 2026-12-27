@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)

package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.SplitShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import kotlin.math.abs

/**
 * What the tablet's steps ([CiderMotionWidenTest]) cost beside the player: the pages were made anew for another width on
 * every frame of one, and the lyrics' lines as the window went to the full player (user 12-27, "자동전개할때 너무 팍팍 바뀌는데").
 * They are laid out once a step, and nobody sees when ([PagesStep]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-320dpi")
class CiderMotionWidenPagesTest : SmallMotionRig() {
    private var pages = 0; private var lines = 0
    private val faults = ArrayList<String>()
    private fun must(ok: Boolean, what: () -> String) { if (!ok) faults += what() }
    private fun trace() = Composer.setTracer(object : CompositionTracer {
        override fun isTraceInProgress() = true
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            if (info.startsWith("com.oneuibook.siren.next.browse.") || info.startsWith("com.oneuibook.siren.next.Pages")) pages++
            if ("mocharealm" in info) lines++
        }
        override fun traceEventEnd() {}
    })
    private fun goBack() = act.onBackPressedDispatcher.onBackPressed()
    /** The status bar, told after the first layout as every device tells it: the player's window is another one from then on. */
    private fun statusBar(top: Float) {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(act.window, false)
        val bars = android.view.WindowInsets.Type.statusBars()
        act.window.decorView.dispatchApplyWindowInsets(android.view.WindowInsets.Builder().setInsets(bars, android.graphics.Insets.of(0, Math.round(top * act.resources.displayMetrics.density), 0, 0)).setVisible(bars, true).build())
        settle(600)
    }

    /** How far the pages' picture changes most from one frame to the next, in a square of 16dp. */
    private fun jump(a: Look, b: Look): Float {
        val p = IntArray(a.b.width * a.b.height); a.b.getPixels(p, 0, a.b.width, 0, 0, a.b.width, a.b.height)
        val q = IntArray(p.size); b.b.getPixels(q, 0, b.b.width, 0, 0, b.b.width, b.b.height)
        val cols = a.b.width / CELL + 1; val sum = LongArray(cols * (a.b.height / CELL + 1))
        for (i in p.indices) sum[i / a.b.width / CELL * cols + i % a.b.width / CELL] += (apart(p[i], q[i])).toLong()
        return sum.max() / (3f * CELL * CELL)
    }

    /** [start], and what each frame of what follows composes: the pages at most [most] times. [covers]: the player goes over them. */
    private fun step(name: String, most: Int, covers: Boolean = false, start: () -> Unit) {
        val made = ArrayList<Pair<Int, Int>>(); val jumps = ArrayList<Float>()
        fun beside() = look(LBox(0f, 0f, SplitShare.lines(kind(), spec()).let { (w - SplitShare.BAND) * (1f - it[1]) - 1f }, h))
        var last = beside()
        pages = 0; lines = 0; start()
        repeat(64) { frame(); made += pages to lines; pages = 0; lines = 0; if (!covers) { val now = beside(); pages = 0; lines = 0; jumps += jump(last, now); last = now } }
        settle(600)
        println("MEASURE $name: the pages compose ${made.map { it.first }}, the lines ${made.map { it.second }}, the picture changes by ${jumps.map { "%.1f".format(it) }}")
        val laid = made.count { it.first > 40 }
        must(laid <= most) { "$name: the pages are laid out $laid times, in frames ${made.indices.filter { made[it].first > 40 }}" }
        // (the player's rounded corner going along their edge is 14; a row of a page elsewhere from one frame to the next over 60)
        if (!covers) must(jumps.max() <= 20f) { "$name: the pages' picture changes by ${jumps.max()} in frame ${jumps.indexOf(jumps.max())}" }
        // (the lines are laid out as they come, and not again when the window goes to the full player)
        if (covers) must(made.all { it.second == 0 }) { "$name: the lyrics' lines are composed in frames ${made.indices.filter { made[it].second > 0 }}" }
    }

    /**
     * As the pane comes over them the pages go on up to it, as they were: laid out for the narrower place at once, they end there,
     * and from there to the pane it is the picture of them.
     */
    private fun besideThePane() {
        val (own, two) = SplitShare.lines(kind(), spec()).map { (w - SplitShare.BAND) * (1f - it) }
        val was = look(LBox(0f, 0f, own, h)); var seen = 0
        fun lit(l: Look, x: Float, y: Float) = l.at(x, y).let { ((it shr 16 and 255) + (it shr 8 and 255) + (it and 255)) / 3f }
        motion.toggleLyrics()
        repeat(40) {
            frame()
            val edge = com.oneuibook.siren.next.selftest.SelfTest.playerNow!!().lines().first { l -> l.startsWith("pane: ") }.removePrefix("pane: ").substringBefore(',').toFloat() - SplitShare.BAND
            if (edge < two + 60f) return@repeat
            val now = look(LBox(0f, 0f, own, h)); seen++
            var off = 0f; var n = 0; var x = two + 8f
            while (x < edge - 40f) { var y = 8f; while (y < h - 8f) { off += abs(lit(was, x, y) - lit(now, x, y)); n++; y += 12f }; x += 12f }
            if (n > 0) must(off / n <= 4f) { "frame $it: beside the pane the pages are another by ${off / n}, from $two to $edge" }
        }
        must(seen >= 8) { "only $seen frames of the way are seen" }
        settle(1500); goBack(); settle(1500)
    }

    // (one test: a UI test after another in one JVM gets no more frames of its own, next/build.gradle.kts)
    @Test fun thePagesAreLaidOutOnceAStep() {
        boot(1400f, 876f)
        device("tablet", 1400f, 876f)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        val prefs = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        com.oneuibook.siren.next.settings.Looks.set(prefs, com.oneuibook.siren.next.settings.Looks.PANEL_EXPAND, true)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        at(1f); settle(1500)
        statusBar(24f)
        assertEquals("the status bar", 24f, spec().insets.top, 0.01f)
        assertEquals("in its own place at first", SplitShare.lines(kind(), spec())[0], share(), 1e-3f)
        motion.toggleLyrics(); settle(1500); goBack(); settle(1500)
        trace()
        try {
            step("the lyrics", 1) { motion.toggleLyrics() }
            step("Back", 1) { goBack() }
            motion.toggleLyrics(); settle(1500)
            step("the queue", 0, covers = true) { motion.toggleSheet() }
            step("Back from the queue", 0, covers = true) { goBack() }
            goBack(); settle(1500)
            // (turned round: what they were is still there, and laid out again once it is reached)
            motion.toggleLyrics(); repeat(12) { frame() }
            must(motion.lyrics.value in 0.2f..0.9f) { "turned round at ${motion.lyrics.value}" }
            step("turned round", 1) { goBack() }
        } finally { Composer.setTracer(null) }
        settle(1500); besideThePane()
        assertTrue("${faults.size} faults:\n" + faults.joinToString("\n"), faults.isEmpty())
    }

    private companion object { const val CELL = 32 }
}
