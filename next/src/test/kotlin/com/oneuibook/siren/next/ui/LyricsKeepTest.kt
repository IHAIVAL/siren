package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
 * docs/CIDER_MOTION_PLAN.md §7 step 1 (frame record of 3.13.0, 폴드 울트라): each time the lyrics page opened, or the queue
 * came down over it, every line picture of the song up to the sung one and past it was made again (42–45 of a 44-line
 * song, 47–58 MB), one a frame through the whole movement. The real player here, the pictures counted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsKeepTest {
    private lateinit var app: SirenApp
    private lateinit var act: ComponentActivity
    private var ctl: org.robolectric.android.controller.ActivityController<ComponentActivity>? = null
    /** The frames are drawn too, now and then (not where the cover changes: its shader needs a GPU). */
    private var drawn = true
    private lateinit var motion: PlayerMotion
    private lateinit var bmp: Bitmap
    private val window = mutableStateOf<WindowSpec?>(null)
    private var count = LyricsHooks.rasterized.get()
    private val said = StringBuilder()
    private val words = listOf("ドリブルして歩いていく", "夜の向こうへ駆けていく僕らは", "まだ知らない歌を歌っている", "晴れた日の午後に君を思い出す")

    @Before fun pace() { Frames.pace(); Frames.fresh() }

    @After fun quiet() { watch(false); ctl?.pause()?.stop()?.destroy(); ctl = null; Frames.run(100) }

    private fun song(n: Int, ms: Long) = Lyrics(List(n) { i ->
        Line(i * (ms / n), (i + 1) * (ms / n), words[i % words.size] + " " + i, trans = "드리블하며 걸어가 " + i)
    }, synced = true)

    private fun track(n: Int, ms: Long) = Track(TrackId("spotify:keep$n"), "곡 $n", "가수", "앨범", ms, artUrl = "https://example.invalid/k.png")

    /** The player at rest with a song of [n] lines playing at [at] ms, its lyrics found. */
    private fun open(n: Int, w: Float, h: Float, density: Float, at: Long = 99_000, ms: Long = 220_000) {
        app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val dir = File(app.cacheDir, "keep").apply { deleteRecursively(); mkdirs() }
        val pic = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF406080.toInt()) }
        val png = ByteArrayOutputStream().also { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        Images.fetch = { png }
        Looks.setCanvas(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CanvasStore.Mode.OFF)
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { png }
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { q, _ ->
            song(q.title.substringAfter(" ").toInt(), ms) })
        play(n, at, ms)
        window.value = WindowSpec(w, h, Insets(top = 30f, bottom = 16f), density = density)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().also { ctl = it }.get()
        act.setContent {
            val scope = rememberCoroutineScope()
            motion = remember { PlayerMotion(scope, open = true) }
            PlayerScreen(app, window.value!!, motion,
                object : PlayerHost { override fun output() {} }, NoActions) { m, _ -> Box(m.background(Color(0xFF101012))) }
        }
        bmp = Bitmap.createBitmap((w * density).toInt(), (h * density).toInt(), Bitmap.Config.ARGB_8888)
        Frames.run(600)
        Frames.work(20)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(8))
        settle(120)
        made("at rest")
    }

    private fun play(n: Int, at: Long, ms: Long) {
        val t = track(n, ms)
        app.store.update {
            it.copy(track = t, playback = Playback(playing = true, positionMs = at, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = ms),
                upNext = emptyList(), context = PlayContext(ContextKind.ALBUM, "앨범", count = 11))
        }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while (app.lyrics.lyrics.value[t.id] !is LyricsFor.Found && System.currentTimeMillis() < until) Thread.sleep(20)
    }

    /** One frame at 120 a second. */
    private fun step() {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(8))
        // (laid out as the device's frame does: Robolectric's own pass does not come after another test's)
        root(act.window.decorView)?.measureAndLayoutForTest()
    }

    private fun draw() { bmp.eraseColor(0); act.window.decorView.draw(Canvas(bmp)) }

    /** [frames] frames, the workers given time to finish what they make. */
    private fun settle(frames: Int = 200) = repeat(frames) { step(); Thread.sleep(2); if (drawn && it % 25 == 0) draw() }

    /** Line pictures made since last asked. */
    private fun made(what: String): Long {
        val now = LyricsHooks.rasterized.get()
        val n = if (now >= count) now - count else now
        count = now
        said.append(what).append(": ").append(n).append(" (held ").append(LyricsHooks.heldBytes.get() / 1_000_000).append(" MB)\n")
        File("build/outputs").mkdirs()
        File("build/outputs/lyrics_keep.txt").writeText(said.toString())
        return n
    }

    private fun toggleLyrics(what: String): Long { motion.toggleLyrics(); settle(); return made(what) }
    private fun toggleSheet(what: String): Long { motion.toggleSheet(); settle(); return made(what) }

    /** Times the library went through [what] ("Lyrics.measure", "Lyrics.drawMesh"). */
    private val went = HashMap<String, Int>()
    private fun watch(on: Boolean) { went.clear(); LyricsHooks.begin = if (on) { n -> synchronized(went) { went.merge(n, 1, Int::plus) }; 0L } else null }

    private fun root(v: View): RootForTest? = if (v is RootForTest) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun page() = all(root(act.window.decorView)!!.semanticsOwner.rootSemanticsNode).firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PAGE }
    /** Where the lines stand, px from the first at its place; null: no page on screen. */
    private fun place(): Float? = page()?.let { p -> all(p).firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }?.value?.invoke() }

    private fun position(at: Long, playing: Boolean = true) = app.store.update {
        it.copy(playback = it.playback.copy(playing = playing, positionMs = at, reportedAtMs = android.os.SystemClock.elapsedRealtime()))
    }

    /** 폴드 울트라's cover screen, a song of 44 lines (5 s each): opened, shut, and the queue up and down over them. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theLinesAreNotMadeAgain() {
        open(44, 391f, 960f, 2.5f)
        val first = toggleLyrics("first open")
        val shut = toggleLyrics("close")
        val again = listOf(toggleLyrics("open 2"), toggleLyrics("close 2"), toggleLyrics("open 3"))
        val over = listOf(toggleSheet("queue up over the lyrics"), toggleSheet("queue down"), toggleSheet("queue up 2"), toggleSheet("queue down 2"))
        assertTrue("the first open makes about a screen of lines\n$said", first in 1..FIRST)
        assertTrue("nor any on the way\n$said", (again + over + shut).all { it <= AGAIN })
        // (the song goes on: a line sung is one new line ahead. As published a whole view of lines either side was made
        // each time the lines moved up, 17 here)
        val on = (1..4).map { settle(625); made("a line on") }
        assertTrue("one line on, one more made\n$said", on.all { it <= AGAIN })
    }

    /** The page is there, hidden: the player moves, and nothing of the lyrics is measured, drawn or read out. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun hiddenItTakesNoPart() {
        open(44, 391f, 960f, 2.5f)
        toggleLyrics("open"); toggleLyrics("close")
        position(101_000, playing = false)
        settle(60)
        watch(true)
        toggleSheet("queue up"); toggleSheet("queue down")
        motion.run(motion.open, 0f); settle(); motion.run(motion.open, 1f); settle()
        val seen = synchronized(went) { HashMap(went) }
        watch(false)
        assertEquals("measured: $seen", 0, seen["Lyrics.measure"] ?: 0)
        assertNull("not there for anyone", page())
        assertEquals("made", 0L, made("still"))
    }

    /** Shown again it stands at the line sung now, from its first frame to its last: no scroll, nothing to catch up with. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun itComesBackAtTheSungLine() {
        open(44, 391f, 960f, 2.5f)
        toggleLyrics("open")
        val before = place()!!
        toggleLyrics("close")
        settle(2300)
        fun opens(what: String): Float {
            // (in the middle of a line, so that none ends while it opens)
            motion.toggleLyrics()
            val at = ArrayList<Float>()
            repeat(200) { step(); if (it % 10 == 0) Thread.sleep(5); place()?.let { p -> at += p } }
            assertTrue("$what: on screen for most of it, ${at.size}", at.size > 100)
            assertTrue("$what: it stands still while it opens: ${at.distinct()}", at.all { kotlin.math.abs(it - at.last()) <= 1f })
            return at.last()
        }
        position(121_500)
        val later = opens("after a while")
        assertTrue("further on: $before, then $later", later > before + 300f)
        toggleLyrics("close")
        // (a seek while it is hidden, and opened at once)
        position(41_500)
        val back = opens("after a seek")
        assertTrue("back: $later, then $back", back < before - 300f)
    }

    /** What it holds goes with the song, with another letter size or window, and when the system asks. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun itLetsGo() {
        drawn = false
        open(44, 391f, 960f, 2.5f)
        // (what the preview over the plateau holds: the sung line)
        val rest = held()
        fun opened(what: String) { toggleLyrics("open, $what"); assertTrue("$what: ${held()}\n$said", held() > rest + 5_000_000); toggleLyrics("close") }
        fun gone(what: String) { settle(60); assertTrue("$what: ${held()} of $rest\n$said", held() < rest + 2_500_000) }
        opened("song")
        play(43, 99_000, 220_000)
        gone("another song")
        opened("memory")
        LyricsMemory.letGo()
        gone("the system asks")
        opened("window")
        window.value = WindowSpec(400f, 900f, Insets(top = 30f, bottom = 16f), density = 2.5f)
        gone("another window")
        // (and with the page on screen, some lines sung since: those on it stay, and it goes on)
        toggleLyrics("open")
        settle(1900)
        val on = held()
        LyricsMemory.letGo()
        val kept = held()
        assertTrue("the lines on screen stay: $kept of $on", kept in 4_000_000 until on)
        made("the lines on")
        settle(20)
        assertTrue("those on screen are not made again\n$said", made("after it") <= AGAIN)
        assertTrue("still on screen", place() != null)
    }

    /** A long song to its end: what is held stays within the limit and the lines on screen. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun aLongSongStaysWithinTheLimit() {
        open(84, 391f, 960f, 2.5f, at = 500, ms = 84_000)
        toggleLyrics("open")
        var most = 0L
        repeat(60) { settle(125); most = maxOf(most, held()) }
        made("60 lines on")
        assertTrue("held ${most / 1_000_000} MB\n$said", most in 10_000_000..32_000_000)
    }

    private fun held() = LyricsHooks.heldBytes.get()

    private companion object {
        /** The lines on screen and the warm-up's six ahead of the sung one; the whole song was 42–45 of 44. */
        const val FIRST = 20L
        /** The song has moved on by a line meanwhile: the one ahead, the preview's, and what the springs reach. */
        const val AGAIN = 4L
    }
}
