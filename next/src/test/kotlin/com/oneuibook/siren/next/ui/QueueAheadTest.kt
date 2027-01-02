@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)

package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Duration
import java.util.concurrent.Executors

/**
 * docs/CIDER_MOTION_PLAN.md stage 1 (user 12-23 "애니메이션 쫀쫀함이 너무 달라"): the queue's sheet stood still twice on its
 * way up on the user's recording. Its whole list was made on the first frame of the way (1,372 composables against 733 a
 * frame after, about seven times the work, and four times on the second frame). It is made ahead now: the first frame of
 * the way makes no text and no picture, whatever the queue holds; and what is made ahead is not there for anyone until
 * it shows. Of a queue of any length only the rows in sight are made (audit PERF-1, 12-25).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-mdpi")
class QueueAheadTest {
    private val made = HashMap<String, Int>()
    /** What is being composed, the innermost last. */
    private val under = ArrayList<String>()
    /** Whether the row being composed has asked for words already. */
    private var asked = false
    /** Whose texts and pictures a frame made, for a failure to say. */
    private val whose = ArrayList<String>()
    private val fetch = Images.fetch
    private lateinit var app: SirenApp
    private lateinit var act: ComponentActivity
    private lateinit var motion: PlayerMotion
    private val track = Track(TrackId("spotify:qa"), "지금 곡", "가수", "앨범", 220_000, artUrl = "https://example.invalid/qa.png")
    private fun queue(n: Int, name: String = "다음") = (0 until n).map { Track(TrackId("spotify:$name$it"), "$name $it", "가수 $it", durationMs = 180_000L, artUrl = "https://example.invalid/$it.png") }

    /** (the plateau's plate as a new install has it: left on by a test before, the strip's four texts change colour on the way) */
    @Before fun pace() { Frames.pace(); Frames.fresh(); com.oneuibook.siren.next.look.Moving.clearForTest(); Looks.load(RuntimeEnvironment.getApplication().getSharedPreferences("looks_new", Context.MODE_PRIVATE)) }
    /** (each laid out as the device's frame is, which makes the rows of a list: Robolectric's own pass does not come after another test's) */
    private fun frames(ms: Long) = repeat(maxOf(1, (ms / 16).toInt())) { Frames.run(16); lay() }
    private fun lay() { root(act.window.decorView)?.measureAndLayoutForTest() }
    @After fun quiet() { trace(false); Images.fetch = fetch; com.oneuibook.siren.next.look.Moving.clearForTest() }

    private fun trace(on: Boolean) = under.clear().also { Composer.setTracer(object : CompositionTracer {
        override fun isTraceInProgress() = on
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            val what = info.substringBefore(" (").substringAfterLast('.')
            made[what] = (made[what] ?: 0) + 1
            if (what == "BasicText" || what == "Image" || what == "Art") whose += what + " < " + under.takeLast(8).reversed().joinToString(" < ") { it.substringBefore(" (").substringAfterLast('.') + it.substringAfterLast(" (", "").let { at -> if (at.isEmpty()) "" else "($at" } }
            // (each row's body asks for its words, and nothing else in its file asks for any: a row is one, however many it asks for)
            if (A_ROW.containsMatchIn(info) && under.none { A_ROW.containsMatchIn(it) }) asked = false
            if (what == "stringResource" && !asked && under.lastOrNull()?.contains("(QueueRows.kt") == true) { asked = true; made[ROW] = (made[ROW] ?: 0) + 1 }
            under += info
        }
        override fun traceEventEnd() { under.removeLastOrNull() }
    }) }

    private fun open(rows: List<Track>, win: WindowSpec = WindowSpec(391f, 960f, Insets(top = 30f, bottom = 16f), density = 1f)) {
        app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val pic = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF406080.toInt()) }
        val png = ByteArrayOutputStream().also { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        Images.fetch = { png }
        Looks.setCanvas(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CanvasStore.Mode.OFF)
        app.art = TrackArtStore(File(app.cacheDir, "qa").apply { deleteRecursively(); mkdirs() }, Executors.newSingleThreadExecutor()) { png }
        app.lyrics = LyricsStore(File(app.cacheDir, "qa_lyrics").apply { deleteRecursively(); mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> null })
        app.store.update { it.copy(track = track, playback = Playback(playing = false, durationMs = 220_000), upNext = rows, context = PlayContext(ContextKind.ALBUM, "앨범", count = 11)) }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            val scope = rememberCoroutineScope()
            motion = remember { PlayerMotion(scope, open = true) }
            PlayerScreen(app, win, motion, object : PlayerHost { override fun output() {} }, NoActions) { m, _ ->
                Box(m.background(Color(0xFF101012)))
            }
        }
        frames(600); Frames.work(6)
        // (the app's own start empties the queue once)
        app.store.update { it.copy(upNext = rows) }
        // (the playing song's own cover with its whole mirror, and the answer to its lyrics: each is composed for as it comes, which
        // was on the finger's first frames now and then, 12-26)
        val until = System.currentTimeMillis() + 10_000
        fun here() = app.art.ready.value[track.id]?.whole == true && app.lyrics.lyrics.value[track.id].let { it != null && it != LyricsFor.Looking }
        while (!here() && System.currentTimeMillis() < until) { Thread.sleep(5); Frames.run(8) }
        assertTrue("the song is all there: ${app.art.ready.value[track.id]?.whole} ${app.lyrics.lyrics.value[track.id]}", here())
    }

    private fun frame(): Map<String, Int> {
        made.clear(); whose.clear()
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(8))
        lay()
        return HashMap(made)
    }

    private fun root(v: View): RootForTest? = if (v is RootForTest) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    // (the merged tree, as TalkBack reads it: the other one also holds what was cleared)
    private fun nodes() = all(root(act.window.decorView)!!.also { it.measureAndLayoutForTest() }.semanticsOwner.rootSemanticsNode)
    private fun texts() = nodes()
        .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
    private fun topOf(t: String) = nodes()
        .first { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == t } }.positionInRoot.y

    /** The finger's first frames on the way up: none makes more texts or pictures than one in the middle of the way. */
    @Test fun theFirstFrameOfTheWayUpMakesNoRows() {
        open(queue(35))
        frames(1500)
        assertTrue("made ahead, but there for no one: ${texts()}", texts().none { it.startsWith("다음 ") })
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(8))
        trace(true)
        motion.info = false
        val by = ArrayList<List<String>>()
        val way = (1..14).map { motion.drag(motion.sheet, 0.03f); frame().also { by += whose.toList() } }
        val end = way.last()
        // (until 3.18.0 the whole player was composed on every one of them: docs/STUTTER_ROUND3_PLAN.md U1)
        assertTrue("the trace sees what is composed on the way: $way", way.sumOf { it.values.sum() } > 0)
        assertTrue("and the player is not: $way", way.none { "PlayerScreen" in it })
        for ((i, f) in way.withIndex()) for (what in listOf("BasicText", "Image", "Art"))
            assertTrue("frame $i makes ${f[what]} $what, the last ${end[what]}: ${by[i]}", (f[what] ?: 0) <= (end[what] ?: 0) + 2)
        val onTheWay = rows()
        assertTrue("a screen of rows on the way: $onTheWay", onTheWay.size >= 8 && onTheWay == onTheWay.indices.toList())
        motion.release(motion.sheet, 3f)
        trace(false)
        frames(1500)
        assertEquals(1f, motion.sheet.value)
        assertTrue("the same once it is up: ${rows()}", rows().containsAll(onTheWay) && rows() == rows().indices.toList())
        // (and all of them as it is scrolled)
        val seen = rows().toMutableSet()
        repeat(8) { swipeUp(400f); seen += rows() }
        assertEquals("all of them, one by one", (0 until 35).toSet(), seen)
    }

    private fun rows() = texts().filter { it.startsWith("다음 ") }.map { it.substring(3).toInt() }

    private fun swipeUp(d: Float, x: Float = 200f, y: Float = 800f) {
        val t0 = android.os.SystemClock.uptimeMillis()
        fun touch(a: Int, at: Float, dt: Long) = act.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + dt, a, x, at, 0))
        touch(android.view.MotionEvent.ACTION_DOWN, y, 0)
        for (i in 1..10) { touch(android.view.MotionEvent.ACTION_MOVE, y - d / 10f * i, 30L * i); frames(16) }
        // (held still before it is let go: no fling)
        for (i in 1..5) { touch(android.view.MotionEvent.ACTION_MOVE, y - d, 300L + 30L * i); frames(16) }
        touch(android.view.MotionEvent.ACTION_UP, y - d, 480)
        frames(300)
    }

    /** The queue as it is when it opens, not as it was when it was made ahead; shut and opened again it is at its top. */
    @Test fun itOpensOnTheQueueOfThatMomentAndAtItsTop() {
        open(queue(20))
        frames(1500)
        app.store.update { it.copy(upNext = queue(20, "새")) }
        frames(32)
        motion.toggleSheet()
        frames(64)
        assertTrue("the new queue at once: ${texts()}", "새 0" in texts() && texts().none { it.startsWith("다음 ") })
        frames(1500)
        val top = topOf("새 0")
        val y = 700f
        val t0 = android.os.SystemClock.uptimeMillis()
        fun touch(a: Int, at: Float, dt: Long) = act.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + dt, a, 200f, at, 0))
        touch(android.view.MotionEvent.ACTION_DOWN, y, 0)
        for (i in 1..10) { touch(android.view.MotionEvent.ACTION_MOVE, y - 30f * i, 16L * i); frames(16) }
        touch(android.view.MotionEvent.ACTION_UP, y - 300f, 200)
        frames(1200)
        assertTrue("scrolled: ${texts()}", "새 0" !in texts() && texts().any { it.startsWith("새 ") })
        motion.toggleSheet(); frames(1500)
        assertTrue("gone", texts().none { it.startsWith("새 ") })
        motion.toggleSheet(); frames(1500)
        assertEquals("at its top again", top, topOf("새 0"), 1f)
    }

    /** docs/STUTTER_ROUND4_PLAN.md V5: the rows made ahead are not let go of in the frame in which the player ends shut, but at a rest. */
    @Test fun theRowsMadeAheadGoAtARest() {
        open(queue(20))
        frames(1500)
        com.oneuibook.siren.next.look.Moving.clock = { android.os.SystemClock.uptimeMillis() }
        fun there() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).any { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "다음 0" } }
        assertTrue("made ahead", there())
        fun shut() { motion.run(motion.open, 0f); var n = 0; while (motion.open.value > 0f && n++ < 200) frames(16); assertEquals(0f, motion.open.value) }
        shut(); frames(QueueAhead.REST_MS / 2)
        assertTrue("shut, and still there", there())
        // (opened again before they went: the same rows)
        motion.run(motion.open, 1f); frames(1500); assertTrue("open again", there())
        shut(); frames(QueueAhead.REST_MS + 800)
        // (whether all rests is looked for by the wall clock)
        var n = 0; while (there() && n++ < 200) { Thread.sleep(10); frames(16) }
        assertTrue("gone", !there())
    }

    /** The most rows a frame makes, and how many in all, as the queue of [n] comes up in [win]. */
    private fun up(n: Int, win: WindowSpec, name: String): Pair<Int, Int> {
        open(queue(n), win)
        // (over the whole window, where a tablet has the queue as a pane beside the lyrics)
        val tablet = win.w > 600f
        if (tablet) { motion.run(motion.expand, 1f); frames(1500); motion.toggleLyrics() }
        frames(1500)
        trace(true)
        motion.toggleSheet()
        var all = 0; var most = 0; var ms = 0.0
        repeat(400) {
            val t = System.nanoTime()
            val f = frame()[ROW] ?: 0
            ms = maxOf(ms, (System.nanoTime() - t) / 1e6)
            all += f; most = maxOf(most, f)
        }
        trace(false)
        println("MEASURE PERF-1 $name, a queue of $n: rows gone through in all $all, most in one frame $most, longest frame %.0f ms, rows there ${rows().size}".format(ms))
        if (tablet) assertEquals(Panel.QUEUE, motion.second) else assertEquals(1f, motion.sheet.value)
        return all to most
    }

    @Test @Config(qualifiers = "ko-w391dp-h960dp-mdpi") fun onAPhoneALongQueueCostsNoMoreThanAScreenOfIt() {
        val (all, _) = up(500, WindowSpec(391f, 960f, Insets(top = 30f, bottom = 16f), density = 1f), "phone")
        assertTrue("$all rows", all <= 4 * QueueAhead.SCREEN)
        assertTrue("${rows()}", rows().size in 8..20)
    }

    @Test @Config(qualifiers = "ko-w1400dp-h876dp-mdpi") fun onATabletALongQueueCostsNoMoreThanAScreenOfIt() {
        val (all, most) = up(500, WindowSpec(1400f, 876f, Insets(top = 30f, bottom = 16f), density = 1f), "tablet")
        assertTrue("$all rows, $most in one frame", all <= 4 * QueueAhead.SCREEN && most <= 2 * QueueAhead.SCREEN)
        assertTrue("${rows()}", rows().size in 8..20)
    }

    private companion object { const val ROW = "a row of the queue"; val A_ROW = Regex("\\.QueueRow[ .]") }
}
