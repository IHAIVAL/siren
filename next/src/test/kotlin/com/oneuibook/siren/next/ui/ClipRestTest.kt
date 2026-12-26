package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.runtime.MonotonicFrameClock
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipPlayers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/** 12-25 (battery): a clip plays only while something of it can be seen, and its glow is worked on only when it changes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClipRestTest {
    private var frameT = 0L
    private val clock = object : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { kotlinx.coroutines.delay(16); frameT += 16_000_000L; return onFrame(frameT) }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + clock)
    private var opened: (() -> Unit)? = null
    /** As the clip was last told: playing or paused. */
    private var plays: Boolean? = null
    private val players = object : ClipPlayers {
        override val needsSurface = false
        override fun make() = object : ClipPlayer {
            override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) { opened = firstFrame }
            override fun play(on: Boolean) { plays = on }
            override val durationMs = 300L
            override fun release() { plays = null }
        }
        override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray> = listOf(IntArray(w * h) { 0xFF336699.toInt() })
    }
    private val main get() = shadowOf(Looper.getMainLooper())
    private val s = ClipShow(scope, players).also { it.grab = { Bitmap.createBitmap(4, 8, Bitmap.Config.ARGB_8888) } }

    // (the worker threads make the glow: the native graphics are first used on this one, [Frames.firstPicture])
    @org.junit.Before fun first() = Frames.firstPicture()
    @After fun end() { scope.cancel() }

    private fun idle(ms: Long = 0) { main.idle(); repeat((ms / 16).toInt()) { main.idleFor(Duration.ofMillis(16)) }; main.idle() }
    /** Lets the worker threads come back too. */
    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!ok() && System.currentTimeMillis() < end) { Thread.sleep(5); idle(16) }
        assertEquals(what, true, ok())
    }
    /** How often the main thread is woken in a second (the app's own watch looks once in one). */
    private fun wakes(): Int = (1..62).count {
        val now = android.os.SystemClock.uptimeMillis()
        (main.nextScheduledTaskTime.toMillis() in now..now + 16).also { idle(16) }
    }
    private fun set(name: String = "a", playing: Boolean = true, cover: Boolean = false) =
        s.set(Clip(File("$name.mp4"), 720, 1280), active = true, playing = playing, cover = cover)
    private fun shown() { set(); idle(); opened!!(); idle(500); assertEquals(1f, s.k, 1e-3f) }

    @Test fun underTheCoverPickedForItItWaits() {
        shown(); assertEquals(true, plays)
        set(cover = true); idle(100)
        assertEquals("going, it plays on", true, plays)
        idle(500)
        assertEquals(0f, s.k, 1e-3f); assertEquals("gone, it waits", false, plays)
        set(cover = false)
        assertEquals("it plays from the first frame it comes back in", true, plays)
        idle(500); assertEquals(1f, s.k, 1e-3f); assertEquals(true, plays)
        // (the next song's cover is picked too: its clip opens to its first picture, ready for the way back, and does not play)
        set("b", cover = true)
        assertNotNull(opened); assertEquals(false, plays)
        opened!!(); idle(500); assertEquals(false, plays)
        set("b", cover = false); assertEquals(true, plays)
    }

    @Test fun hiddenItWaits() {
        shown()
        s.hide(true); assertEquals(false, plays)
        // (whatever is told of the song meanwhile)
        set(playing = false); set(playing = true); assertEquals(false, plays)
        // (the next song's clip under the lyrics page)
        set("b"); idle(); opened!!(); idle(500); assertEquals(1f, s.k, 1e-3f); assertEquals(false, plays)
        s.hide(false); assertEquals(true, plays)
        set("b", playing = false); assertEquals(false, plays)
        s.hide(true); s.hide(false); assertEquals("paused with its song", false, plays)
    }

    @Test fun theGlowIsMadeWhenSomethingOfItChangesAndNotLookedAtInBetween() {
        shown()
        s.place(800f, 1600f, 0f, 200f, 800f, 1400f, strength = 1f)
        until("a glow") { s.glow != null && s.glowIn >= 1f }
        idle(3000)
        val was = s.glow
        assertTrue("the main thread is woken ${wakes()} times in 1 s", wakes() <= 3)
        idle(1000); assertSame(was, s.glow)
        s.place(800f, 1600f, 0f, 100f, 800f, 1300f, strength = 1f)
        until("moved with the clip") { s.glow !== was }
        val moved = s.glow
        idle(200)
        s.place(800f, 1600f, 0f, 100f, 800f, 1300f, strength = 0.5f)
        until("as strong as asked") { s.glow !== moved }
        assertNotSame(was, s.glow)
        idle(200); assertTrue("and rests again: ${wakes()}", wakes() <= 3)
        // (the next song's clip in the same place, its first picture late: a glow of its own all the same)
        val last = s.glow
        set("b"); idle(300); opened!!()
        until("the next clip's glow") { s.glow !== last && s.glow != null }
    }
}
