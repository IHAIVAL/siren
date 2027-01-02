package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PcView
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipPlayers
import com.oneuibook.siren.next.settings.pcView
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/** The panel beside the pages, its grip under the finger. */
abstract class SideGripRig : TabletRig() {
    protected val felt = ArrayList<Haptics.Kind>()
    @After fun off() { Haptics.trace = null; pcView(RuntimeEnvironment.getApplication().getSharedPreferences("siren", Context.MODE_PRIVATE), null) }

    protected fun open(p: SideTab) { motion.openAside(p); settle(1500) }
    protected fun card(): LBox? = boxes(SidePane.TAG).lastOrNull()
    protected fun take() { val g = boxes(SidePane.TAG_GRIP).last(); down(g.cx to g.cy); frame(2) }
    /** Pulls the grip until the finger has it at [width] dp of the picture, from wherever it is: [slop] is what the pull took to begin. */
    protected var slop = 0f
    protected fun pullTo(width: Float, each: (finger: Float, width: Float) -> Unit = { _, _ -> }) {
        // (a dp or two a frame, as a finger that looks for a place)
        fun at() = card()!!.r - finger.first - slop
        val dx = -(width - at()); val n = (abs(dx) / 1.5f).toInt().coerceAtLeast(1)
        move(dx, 0f, n) { frame(); each(at(), card()!!.w) }
    }
    /** From rest: the first dp are the system's, by which it knows a pull. */
    protected fun began(wider: Boolean) {
        take(); val from = card()!!; val x = finger.first; var n = 0
        while (card()!!.w == from.w && n++ < 60) { move(if (wider) -1f else 1f, 0f, 1); frame() }
        assertTrue("it goes along", n < 60)
        slop = card()!!.let { it.r - finger.first - it.w }; assertTrue("$x", abs(slop) < 30f)
    }
}

/**
 * The panel beside the pages under the finger, every frame of it: its grip catches at the widths that show a tall clip whole and at the
 * widest (user 2027-01-02 17:34 KST "몇몇 주류 사이즈에 달라 붙었으면 좋겠는데", 17:36 "미디어 화면비를 보라고"), and pulled down it is shut (17:35 "슬라이드로
 * 내여서 끌수도 있게").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionSideGripTest : SideGripRig() {

    /** The song has a Canvas of [size], px. */
    private fun canvas(size: IntArray) {
        Looks.setCanvas(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CanvasStore.Mode.ALWAYS)
        app.clips = object : ClipPlayers {
            override val needsSurface = false
            override fun make() = object : ClipPlayer {
                override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) {}
                override fun play(on: Boolean) {}
                override val durationMs = 300L
                override fun release() {}
            }
            override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray> = listOf(IntArray(w * h) { 0xFF30A0C0.toInt() })
        }
        app.canvas = CanvasStore(File(app.cacheDir, "canvas_grip").apply { deleteRecursively(); mkdirs() }, { it.run() }, { CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") }, { CanvasStore.Mode.ALWAYS }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); CanvasStore.Fetched.OK }, strip = { a, b -> a.copyTo(b, true); size }, judge = { null },
            firstPicture = { _, o -> o.outputStream().use { Bitmap.createBitmap(size[0] / 8, size[1] / 8, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF30A0C0.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, it) } })
        app.canvas.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while (app.canvas.ready.value.isEmpty() && System.currentTimeMillis() < until) Thread.sleep(20)
        assertTrue("the song's Canvas is there", app.canvas.ready.value.isNotEmpty())
    }

    private fun users() { tablet(); resize(1244f, 779f); device("tablet", 1244f, 779f); at(0f); settle(900); Haptics.trace = { felt += it } }
    /** One pull from the widest to the narrowest and back: it stands still at each stop, with a light tick, is at the finger between them, and never jumps. */
    @Test fun itCatchesOnTheWay() {
        users(); open(SideTab.QUEUE)
        val h = card()!!.h; val start = card()!!.w
        val stops = listOf(h * 9f / 16f, h * 3f / 4f, SidePane.caught(spec(), 9000f) - (SidePane.room(spec()) - start))
        fun way(to: Float, past: List<Float>) {
            felt.clear(); val seen = ArrayList<Pair<Float, Float>>()
            pullTo(to) { f, w -> seen += f to w }
            assertTrue("one way: $seen", seen.zipWithNext().all { (a, b) -> if (to > seen.first().first) b.second >= a.second - 0.1f else b.second <= a.second + 0.1f })
            assertTrue("no jump: $seen", seen.zipWithNext().all { (a, b) -> abs(a.second - b.second) < 4.5f })
            for (s in past) assertTrue("held at $s: $seen", seen.count { abs(it.second - s) < 0.6f } >= 6)
            for ((f, w) in seen) if (stops.all { abs(it - f) > 29f } && f in 302f..stops.last()) assertEquals("at the finger", f, w, 1.1f)
            assertEquals("a light tick for each of $past", List(past.size) { Haptics.Kind.STOP }, felt)
        }
        began(true)
        way(stops[2] + 20f, listOf(stops[1], stops[2]))
        way(310f, listOf(stops[1], stops[0]))
        way(440f, listOf(stops[0]))
        up(); settle(900); assertEquals("free between them", 440f, card()!!.w, 1.5f)
        done()
    }

    /** Let go near a stop it goes there, one way, and is kept so; the first width is none of them. */
    @Test fun itSettlesOnTheStop() {
        users(); open(SideTab.LYRICS)
        val h = card()!!.h; val first = card()!!.w
        began(true); pullTo(h * 3f / 4f - 11f); pullTo(h * 3f / 4f - 11.5f); up(); settle(900)
        assertEquals(h * 3f / 4f, card()!!.w, 0.6f)
        // (taken from a stop it goes with the finger from the first, and back to it from near by)
        began(false); pullTo(h * 3f / 4f - 8f); assertEquals("the finger has it", h * 3f / 4f - 8f, card()!!.w, 1.1f)
        up(); val ws = ArrayList<Float>(); repeat(30) { frame(); ws += card()!!.w }
        assertTrue("back, one way, and not at once: $ws", ws.zipWithNext().all { (a, b) -> b >= a - 0.1f } && ws.map { it.toInt() }.distinct().size >= 4)
        assertEquals(h * 3f / 4f, card()!!.w, 0.6f); assertEquals("the page with it", w - SidePane.room(spec()), pageEnd(), 1f)
        motion.shutAside(); settle(900); open(SideTab.QUEUE); assertEquals("the queue too, and the next time", h * 3f / 4f, card()!!.w, 0.6f)
        began(false); pullTo(first + 3f); up(); settle(900); assertEquals("where it was at first it does not catch", first + 3f, card()!!.w, 1.1f)
        done()
    }

    /** With a 9:18 Canvas playing the narrow stop is where that one is whole; the panel does not move for it by itself. */
    @Test fun theStopIsTheClips() {
        users(); canvas(intArrayOf(720, 1440)); open(SideTab.NOW); settle(900)
        val h = card()!!.h; val was = card()!!.w
        assertEquals("shown", 0.5f, SidePane.clip, 0.001f)
        began(false); pullTo(h / 2f + 9f); up(); settle(900)
        assertEquals(h / 2f, card()!!.w, 0.6f); assertTrue("$was", was > h / 2f + 40f)
        open(SideTab.QUEUE); assertEquals("another tab: it stays", h / 2f, card()!!.w, 0.6f)
        began(true); pullTo(h * 9f / 16f + 9f); up(); settle(900); assertEquals("and 9:16 again", h * 9f / 16f, card()!!.w, 0.6f)
        done()
    }

    // ---- pulled down

    private fun face(): LBox? = boxes(TAG_SIDE_FACE).lastOrNull()
    /** Every frame from the let-go on: where [what] is, where the page ends. */
    private fun watch(what: () -> LBox?): List<Pair<Float, Float>> = List(70) { frame(); (what()?.t ?: Float.NaN) to pageEnd() }

    /** The cover goes down with the finger under the row that plays and, let go past the middle, is shut; the page comes over its room, all in one way. */
    @Test fun theCoverIsPulledDown() {
        users(); val wide = pageEnd(); open(SideTab.NOW)
        val c = card()!!; val beside = pageEnd(); val foot = boxes(PlayBar.TAG).single()
        down(c.cx to c.t + 100f); frame(2); var last = c.t
        move(0f, c.h * 0.6f, 24) { frame(); val f = face()!!; assertTrue("down: $last -> ${f.t}", f.t >= last - 0.1f); last = f.t
            assertEquals("the page waits", beside, pageEnd(), 0.5f); assertEquals(foot, boxes(PlayBar.TAG).single()); assertEquals("its place stays", c, card()!!) }
        frame(2); assertEquals("with the finger", c.t + c.h * 0.6f, face()!!.t, 26f)
        assertEquals("not shut before it is let go", SideTab.NOW, motion.asideOpen)
        up(); val seen = watch(::face); assertEquals("shut", null, motion.asideOpen)
        val tops = seen.map { it.first }.filter { !it.isNaN() }; val ends = seen.map { it.second }
        assertTrue("down, one way: $tops", tops.size >= 5 && tops.first() >= last - 1f && tops.zipWithNext().all { (x, y) -> y >= x - 0.5f })
        assertTrue("never out at the side", seen.size == 70)
        assertTrue("the page takes its room, one way: $ends", ends.zipWithNext().all { (x, y) -> y >= x - 1f } && ends.map { it.toInt() }.distinct().size >= 6)
        settle(600); assertEquals(null, card()); assertEquals(wide, pageEnd(), 1f); assertEquals("the player", 0f, motion.open.value, 0f)
        assertEquals("kept shut", false, m.prefs.getBoolean("side_panel", true))
        // (the next time it comes in from the side as ever)
        motion.openAside(SideTab.NOW); var n = 0
        repeat(60) { frame(); face()?.let { assertEquals("level", c.t, it.t, 0.5f); if (it.l > c.l + 8f) n++ } }
        assertTrue("from the side: $n", n >= 4); settle(600); assertEquals(c, card()!!)
        done()
    }

    /** A little is not enough and it goes back up; a fast one is. */
    @Test fun aLittleOrAFastOne() {
        users(); open(SideTab.NOW); val c = card()!!
        down(c.cx to c.cy); frame(2); move(0f, c.h * 0.3f, 30); frame(20); assertTrue(face()!!.t > c.t + 60f); up()
        val tops = watch(::face).map { it.first }
        assertTrue("back up, one way: $tops", tops.zipWithNext().all { (x, y) -> y <= x + 0.5f }); assertEquals(c.t, tops.last(), 0.5f); assertEquals(SideTab.NOW, motion.asideOpen)
        // (one pull moves one of the two: down and up again is not the song's info)
        down(c.cx to c.cy); frame(2); move(0f, c.h * 0.2f, 10); move(0f, -c.h * 0.45f, 20); frame(2)
        assertEquals("only back to its place", 0f, motion.asideInfoUp.value, 0f); assertEquals(c.t, face()!!.t, 0.5f); up(); settle(900)
        down(c.cx to c.cy); frame(2); move(0f, c.h * 0.25f, 5); up(); settle(1200)
        assertEquals("a fast one shuts it", null, motion.asideOpen); assertEquals(null, card())
        done()
    }

    /** Asked for again while it still goes down it comes back up from there. */
    @Test fun askedForOnItsWayDown() {
        users(); open(SideTab.NOW); val c = card()!!
        down(c.cx to c.cy); frame(2); move(0f, c.h * 0.45f, 8); up(); frame(6)
        val at = face()!!.t; assertTrue("$at", at > c.t + 40f && motion.asideOpen == null)
        motion.toggleAside(SideTab.NOW)
        val tops = watch(::face).map { it.first }
        assertTrue("no jump from $at: $tops", tops.none { it.isNaN() } && abs(tops.first() - at) < c.h * 0.25f && tops.zipWithNext().all { (x, y) -> abs(x - y) < c.h * 0.25f })
        assertEquals(c.t, tops.last(), 0.5f); assertEquals(SideTab.NOW, motion.asideOpen); assertEquals(w - SidePane.room(spec()), pageEnd(), 1f)
        done()
    }

    /** With the song's info over it a pull down takes that away, and no more, however far; the next one is the panel's. */
    @Test fun theInfoGoesFirst() {
        users(); open(SideTab.NOW); motion.showAsideInfo(true); settle(900); val c = card()!!
        down(c.l + 60f to c.t + 30f); frame(2); move(0f, c.h * 0.95f, 24); frame(2); up(); settle(1200)
        assertEquals("the info alone", 0f, motion.asideInfoUp.value, 0f); assertEquals(SideTab.NOW, motion.asideOpen); assertEquals(c.t, face()!!.t, 0.5f)
        down(c.cx to c.t + 100f); frame(2); move(0f, c.h * 0.7f, 24); up(); settle(1200); assertEquals(null, motion.asideOpen)
        done()
    }

    /** The queue and the lyrics are scrolled, and go down off the cover only by a pull that began at their very top; the panel stays. */
    @Test fun theListsAreScrolled() {
        users()
        app.store.update { it.copy(upNext = (1..40).map { i -> Track(TrackId("local:$i"), "다음 $i", "가수", durationMs = 180_000L) }) }; open(SideTab.QUEUE); val c = card()!!
        fun row(t: String) = nodes().lastOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true }?.let(::box)
        down(c.cx to c.b - 60f); move(0f, -c.h * 0.7f, 12); frame(10); up(); settle(1500)
        val some = (1..40).first { row("다음 $it")?.let { r -> r.t > c.t + 120f } == true }; val was = row("다음 $some")!!.t
        down(c.cx to c.t + 120f); move(0f, 150f, 20); frame(2); assertTrue("scrolled", (row("다음 $some")?.t ?: 9999f) > was + 60f); assertEquals("and nothing else", 1f, motion.asideLayerUp.value, 0f)
        move(0f, c.h * 0.6f, 8); up(); settle(1500); assertEquals("one pull to its top does not take it down", SideTab.QUEUE, motion.asideOpen); assertEquals(1f, motion.asideLayerUp.value, 0f)
        repeat(3) { down(c.cx to c.t + 120f); move(0f, 250f, 20); frame(20); up(); settle(900); if (motion.asideOpen != SideTab.QUEUE) return@repeat }
        assertEquals("little pulls at its top neither", SideTab.QUEUE, motion.asideOpen); assertTrue("at its top", row("다음 1") != null)
        down(c.cx to c.t + 100f); move(0f, c.h * 0.7f, 24); frame(2); assertTrue("with the finger from there: ${motion.asideLayerUp.value}", motion.asideLayerUp.value < 0.5f); assertEquals("lit until it is let go", SideTab.QUEUE, motion.asideOpen)
        up(); settle(1200); assertEquals("back at the cover", SideTab.NOW, motion.asideOpen); assertEquals("and no further", 1f, motion.asideUp.value, 0f); assertEquals(c.t, face()!!.t, 0.5f)
        open(SideTab.LYRICS)
        // (on past the first lines, then back up to them under one finger)
        down(c.cx to c.b - 90f); move(0f, -c.h * 0.6f, 12); frame(6); up(); settle(300)
        down(c.cx to c.t + 80f); move(0f, c.h * 0.85f, 24); frame(2); up(); settle(900); assertEquals("the lyrics are scrolled", SideTab.LYRICS, motion.asideOpen); assertEquals(1f, motion.asideLayerUp.value, 0f)
        down(c.cx to c.t + 80f); move(0f, c.h * 0.7f, 24); frame(2); up(); settle(1200); assertEquals("from their top they go", SideTab.NOW, motion.asideOpen); assertEquals(1f, motion.aside.value, 0f)
        done()
    }
}

/** The same on a foldable's inner screen on its side, each in a class of its own: the panel is one in the whole app, and the cases of a class are one app after another. */
abstract class SideGripFoldCases(private val a: Float, private val b: Float) : SideGripRig() {
    private fun folded() {
        pcView(RuntimeEnvironment.getApplication().getSharedPreferences("siren", Context.MODE_PRIVATE), null)
        boot(a, b); device("fold", a, b); pcView(m.prefs, PcView.AUTO); settle(900); at(0f); motion.shutAside(); settle(900); Haptics.trace = { felt += it }
    }

    /** The folds: 9:16 and the widest, which is all there is room for. */
    @Test fun nineBySixteenAndTheWidest() {
        folded(); open(SideTab.QUEUE)
        val h = card()!!.h; val most = card()!!.w
        fun go(wider: Boolean, by: Float, to: Float) {
            began(wider); pullTo(by); up()
            // (let go it is not for one frame as wide as it was before)
            repeat(40) { frame(); assertEquals("$a: on its way to $to", to, card()!!.w, 9.5f) }
            settle(900); assertEquals("$a: $to", to, card()!!.w, 0.6f); assertEquals("the page beside it", w - SidePane.room(spec()), pageEnd(), 1f)
        }
        go(false, h * 9f / 16f + 9f, h * 9f / 16f)
        go(true, most - 9f, most)
        done()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionSideGripWideFoldTest : SideGripFoldCases(933f, 704f)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionSideGripFoldTest : SideGripFoldCases(873f, 750f)
