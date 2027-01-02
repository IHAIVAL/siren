package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.ci.LyricsProbe
import com.oneuibook.siren.next.ci.WayTrial
import com.oneuibook.siren.next.ci.WayTrialLayer
import com.oneuibook.siren.next.look.Trial
import com.oneuibook.siren.next.look.Without
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

/**
 * docs/STUTTER_ROUND5_PLAN.md W5, "가사 길 진단" ([WayTrial]) over the real player: it opens and closes the lyrics by itself, twice under
 * each of its conditions; the record gets a line of each and nothing of it anywhere else; and all done or stopped by a touch in the
 * middle, every switch is what it was before, those the user had set too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-240dpi")
class CiderMotionDiagnosisTest : PlayerRig() {
    private lateinit var over: ComposeView

    @After fun back() {
        WayTrial.stop(); if (::over.isInitialized) repeat(4) { tick() }
        Trial.set(emptySet()); LyricsHooks.off = 0; LyricsProbe.reset(); LyricsProbe.withAll(); FrameStats.report(true); WayTrial.reset()
    }

    /** Everything that can be switched, as it is now. */
    private fun switches() = listOf(Without.entries.filter { it.now }, Trial.entries.filter { it.now }, LyricsHooks.off, LyricsHooks.probe, LyricsProbe.now)

    /** A frame at 25 a second: what is asked here is what is switched and moved, not how it looks. */
    private fun tick() { Snapshot.sendApplyNotifications(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP)); root(act.window.decorView)?.measureAndLayoutForTest() }

    private fun setUp(open: Boolean) {
        drawn = false; openAtFirst = open
        open(40, 391f, 960f, 1.5f)
        over = ComposeView(act).apply { setContent { WayTrialLayer(app, motion) } }
        act.addContentView(over, ViewGroup.LayoutParams(-1, -1))
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(STEP))
        repeat(20) { tick() }
        // (what the user has switched off in Settings > Debug: not there for the diagnosis, and there again after it)
        LyricsProbe.without(Without.BLUR, true); LyricsProbe.set(LyricsHooks.PROBE_NO_GLOW)
        FrameStats.report(true)
    }

    private fun said(): List<String> = root(over)?.let { r -> all(r.semanticsOwner.rootSemanticsNode).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } } }.orEmpty()

    @Test fun everyConditionTwiceThenAllAsItWas() {
        setUp(open = false)
        val before = switches()
        assertTrue(WayTrial.ready(app))
        assertEquals("nothing on the screen without it", emptyList<String>(), said())
        WayTrial.start()
        val opened = IntArray(WayTrial.CONDITIONS.size); val set = arrayOfNulls<List<Any>>(WayTrial.CONDITIONS.size); val pills = HashSet<String>()
        var up = false; var n = 0
        do {
            tick()
            val i = WayTrial.at.intValue
            val now = motion.lyrics.value > 0.99f
            if (i >= 0 && now && !up) { opened[i]++; set[i] = switches(); pills += said() }
            up = now
        } while (WayTrial.on && n++ < LONGEST / STEP)
        println("CiderMotionDiagnosisTest: ${n * STEP / 1000} s of the phone's time")
        assertEquals(WayTrial.End.DONE, WayTrial.ended)
        assertEquals("each one's openings", List(opened.size) { WayTrial.TIMES }, opened.toList())
        for ((i, c) in WayTrial.CONDITIONS.withIndex()) assertEquals(c.name, listOf(Without.entries.filter { it in c.without }, Trial.entries.filter { it in c.trial },
            c.lyrics.sumOf { 1 shl it }, LyricsHooks.PROBE_NONE, LyricsHooks.PROBE_NONE), set[i])
        assertEquals("how far it is, over the app", WayTrial.CONDITIONS.indices.map { "진단 ${it + 1}/${opened.size} · 누르면 멈춤" }.toSet(), pills)

        assertEquals("all as it was before", before, switches())
        assertNull(FrameStats.trial)
        repeat(60) { tick() }
        assertEquals("the player is shut again", 0f, motion.open.value, 0f)
        assertEquals(emptyList<String>(), said())
        assertTrue("under four minutes: ${n * STEP}", n * STEP < 240_000)

        val r = FrameStats.report(false)
        val own = r.lines().dropWhile { !it.startsWith("the lyrics way's diagnosis: ") }
        assertTrue(r, own.first().startsWith("the lyrics way's diagnosis: ${opened.size} of ${opened.size} conditions, 2 times open and closed each"))
        val rows = own.drop(1).filter { !it.startsWith("  from here on: ") }.take(opened.size)
        for ((i, c) in WayTrial.CONDITIONS.withIndex()) assertTrue("$i: ${rows[i]}", rows[i].startsWith("  ${c.name}: lyrics open x2: ") && rows[i].contains("; lyrics close x2: "))
        assertTrue("nothing of it in the record's own movements\n$r", r.contains("movements: none"))
        assertFalse("no word of the song\n$r", words.any { it.take(4) in r } || "곡 40" in r)
        FrameStats.report(true)
        assertEquals("a new record begins without it", "", WayTrial.lines())
        assertEquals(WayTrial.End.NONE, WayTrial.ended)
    }

    /** docs/PROGRESS.md "그래픽 확인": the graphics room's two halves by the same machinery; the frame comes between them, in neither's numbers. */
    @Test fun theGraphicsRoomsTwoHalves() {
        setUp(open = false)
        val before = switches()
        val made = ArrayList<Pair<Int, String?>>()
        val plan = com.oneuibook.siren.next.ci.GraphicsCheck.plan { made += WayTrial.at.intValue to FrameStats.trial }
        WayTrial.start(plan)
        val opened = IntArray(plan.conditions.size); val set = arrayOfNulls<Set<Trial>>(plan.conditions.size)
        var up = false; var n = 0
        do {
            tick()
            val i = WayTrial.at.intValue; val now = motion.lyrics.value > 0.99f
            if (i >= 0 && now && !up) { opened[i]++; set[i] = Trial.entries.filter { it.now }.toSet() }
            up = now
        } while (WayTrial.on && n++ < LONGEST / STEP)
        println("CiderMotionDiagnosisTest: the two halves, ${n * STEP / 1000} s of the phone's time")
        assertEquals(WayTrial.End.DONE, WayTrial.ended)
        assertEquals("the other row does not say it is done", WayTrial.End.NONE, WayTrial.endedWhole)
        assertEquals(List(opened.size) { plan.times }, opened.toList())
        assertEquals(plan.conditions.map { it.trial }, set.toList())
        assertEquals("once, in no condition's numbers", listOf<Pair<Int, String?>>(7 to ""), made)
        assertEquals("all as it was before", before, switches())
        assertNull(FrameStats.trial)
        val l = WayTrial.lines()
        assertTrue(l, l.startsWith("the graphics room, before and after in one process: 13 of 13 conditions, 3 times open and closed each"))
        assertTrue(l, l.endsWith("\n  no verdict: the frame was not drawn (not yet)\n"))
        assertTrue("under three minutes: ${n * STEP}", n * STEP < 180_000)
    }

    @Test fun aTouchEndsItInTheMiddle() {
        setUp(open = true)
        val before = switches()
        WayTrial.start()
        var n = 0
        // (in the middle of a way, with something left out)
        while (!(WayTrial.at.intValue == 7 && motion.lyrics.value in 0.2f..0.8f) && n++ < LONGEST / STEP) tick()
        assertEquals(7, WayTrial.at.intValue)
        assertTrue(switches() != before)
        val t = SystemClock.uptimeMillis()
        MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, 200f, 700f, 0).let { act.window.decorView.dispatchTouchEvent(it); it.recycle() }
        repeat(2) { tick() }
        assertFalse(WayTrial.on)
        assertEquals(WayTrial.End.STOPPED, WayTrial.ended)
        assertEquals("all as it was before", before, switches())
        assertNull(FrameStats.trial)
        MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, 200f, 700f, 0).let { act.window.decorView.dispatchTouchEvent(it); it.recycle() }
        repeat(60) { tick() }
        assertTrue("the lyrics' way is ended, not left where it was: ${motion.lyrics.value}", motion.lyrics.value == 0f || motion.lyrics.value == 1f)
        val l = WayTrial.lines()
        assertTrue(l, l.startsWith("the lyrics way's diagnosis: 8 of ${WayTrial.CONDITIONS.size} conditions, stopped"))
        // (and again from the start)
        WayTrial.start(); repeat(3) { tick() }
        assertTrue(WayTrial.on && WayTrial.ended == WayTrial.End.NONE && WayTrial.lines() == "")
    }

    /** What is new for it and seen does leave out what it says (that the others change nothing seen: [CiderMotionLayersTest]). */
    @Test fun whatIsLeftOutIsGone() {
        drawn = false
        open(40, 391f, 960f, 1.5f)
        val whole = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        // ([frame]: what follows while composing takes one)
        fun apart(frame: Boolean = false, set: () -> Unit): Int {
            Trial.set(emptySet()); LyricsHooks.off = 0
            repeat(2) { Snapshot.sendApplyNotifications(); root(act.window.decorView)?.measureAndLayoutForTest() }
            draw(); android.graphics.Canvas(whole).drawBitmap(bmp, 0f, 0f, android.graphics.Paint().apply { blendMode = android.graphics.BlendMode.SRC })
            set(); Snapshot.sendApplyNotifications(); if (frame) step() else root(act.window.decorView)?.measureAndLayoutForTest()
            draw()
            val n = bmp.width * bmp.height
            val a = IntArray(n).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }; val b = IntArray(n).also { whole.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
            return a.indices.count { a[it] != b[it] }
        }
        assertEquals("the same frame twice", 0, apart {})
        motion.toggleLyrics()
        while (motion.lyrics.value < 0.35f) { step(); Thread.sleep(2) }
        val stage = apart { Trial.set(setOf(Trial.STAGE_AT_ONCE)) }
        while (motion.lyrics.value < 0.6f) { step(); Thread.sleep(2) }
        val page = apart { Trial.set(setOf(Trial.PAGE_AT_ONCE)) }
        settle(120)
        val sung = apart(frame = true) {}
        val lines = apart(frame = true) { LyricsHooks.off = 1 shl LyricsHooks.OFF_LINES }
        println("CiderMotionDiagnosisTest: pixels others, stage $stage, page $page, lines $lines (a frame of the song: $sung)")
        assertTrue("the mirror goes at once: $stage", stage > 10_000)
        assertTrue("the page is there at once: $page", page > 5_000)
        assertTrue("no lines: $lines", lines > sung + 5_000)
    }

    private companion object { const val STEP = 40L; const val LONGEST = 400_000L }
}
