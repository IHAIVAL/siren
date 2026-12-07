package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.graphics.asImageBitmap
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/**
 * b67 N1 (user "넘길때 이건 어케 못하나벼", recording 483fc58b: old clip → cover → new clip at every skip): from a
 * clip to the next song's clip the cover never shows; the last clip's picture is held until the new one's first
 * picture, which then comes in over it. No first picture in time, or no clip for the new song: the held picture goes
 * to the cover over the switch's length.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClipHoldTest {
    private var frameT = 0L
    private val clock = object : MonotonicFrameClock {
        // (a frame every 16 ms of the looper's clock, as the tests move it)
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { kotlinx.coroutines.delay(16); frameT += 16_000_000L; return onFrame(frameT) }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + clock)
    /** Each player's first picture, run when the test says. */
    private val firsts = ArrayList<() -> Unit>()
    private val players = object : ClipPlayers {
        override val needsSurface = false
        override fun make() = object : ClipPlayer {
            override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) { firsts += firstFrame }
            override fun play(on: Boolean) {}
            override val durationMs = 300L
            override fun release() {}
        }
        override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>? = null
    }

    @After fun end() { scope.cancel() }

    private fun idle(ms: Long = 0) {
        val l = shadowOf(Looper.getMainLooper())
        l.idle()
        repeat((ms / 16).toInt()) { l.idleFor(Duration.ofMillis(16)) }
        l.idle()
    }

    /** Runs the looper until [c]'s still is read (the read is on the IO threads). */
    private fun primed(s: ClipShow, c: Clip) {
        s.prime(listOf(c))
        val until = System.currentTimeMillis() + 5_000
        while (s.still(c) == null && System.currentTimeMillis() < until) { Thread.sleep(5); idle() }
        assertNotNull("still read", s.still(c))
    }

    private fun show(): ClipShow {
        val s = ClipShow(scope, players)
        s.grab = { Bitmap.createBitmap(4, 8, Bitmap.Config.ARGB_8888) }
        s.set(Clip(File("a.mp4"), 720, 1280), active = true, playing = true, cover = false)
        idle()
        firsts.removeAt(0)()
        idle(500)
        assertEquals("the first clip whole", 1f, s.k, 1e-3f)
        return s
    }

    @Test fun clipToClipNeverShowsTheCover() {
        val s = show()
        s.set(Clip(File("b.mp4"), 720, 1280), active = true, playing = true, cover = false)
        idle(100)
        // (waiting for the new clip's first picture: the held one where the clip was, the cover not)
        assertNotNull("held picture", s.held)
        assertEquals("still whole: no cover", 1f, s.k, 1e-3f)
        assertEquals(0f, s.fresh.value, 1e-3f)
        assertEquals(1, s.holds)
        firsts.removeAt(0)()
        idle(500)
        assertEquals("new clip whole", 1f, s.fresh.value, 1e-3f)
        assertEquals(1f, s.k, 1e-3f)
        assertNull("held picture let go", s.held)
        assertEquals("b.mp4", s.clip?.file?.name)
    }

    /**
     * b68 item 5 J1 (user "캔버스 전환 프레임 튀는거 여전함", recordings 86565890 / abf08caf): a song reached by a slide
     * starts from what slid in; the old clip's picture never comes back, with or without a clip for the new song.
     */
    @Test fun afterASlideTheOldClipIsNeverHeld() {
        val s = show()
        s.set(Clip(File("b.mp4"), 720, 1280), active = true, playing = true, cover = false, slid = true)
        // (J2: in this call, no frame later)
        assertNull("no held picture", s.held)
        assertEquals("from the cover that slid in", 0f, s.k, 1e-3f)
        assertEquals(0, s.holds)
        firsts.removeAt(0)()
        idle(500)
        assertEquals("then the new clip", 1f, s.k, 1e-3f)
        // (to a song without a clip: the cover that slid in, at once, not the old clip fading to it)
        s.set(null, active = true, playing = true, cover = false, slid = true)
        assertNull(s.held)
        assertEquals(0f, s.k, 1e-3f)
    }

    @Test fun afterASlideTheStillThatSlidInStays() {
        val s = show()
        val still = Bitmap.createBitmap(9, 16, Bitmap.Config.ARGB_8888).asImageBitmap()
        s.readStill = { still }
        primed(s, StillClip(File("b.mp4")))
        s.set(Clip(File("b.mp4"), 720, 1280), active = true, playing = true, cover = false, slid = true)
        assertTrue("the still that slid in, in this call", s.held === still)
        assertEquals(1f, s.k, 1e-3f)
        assertEquals(0f, s.fresh.value, 1e-3f)
        firsts.removeAt(0)()
        idle(500)
        assertNull(s.held)
        assertEquals(1f, s.fresh.value, 1e-3f)
    }

    @Test fun noFirstPictureInTimeGoesToTheCover() {
        val s = show()
        s.set(Clip(File("c.mp4"), 720, 1280), active = true, playing = true, cover = false)
        idle(ClipShow.HOLD_MS - 100)
        assertEquals("held in the hold time", 1f, s.k, 1e-3f)
        idle(ClipShow.SWITCH_MS + 300L)
        assertEquals("then the cover", 0f, s.k, 1e-3f)
        assertNull(s.held)
        // (the clip there late: up as a clip comes)
        firsts.removeAt(0)()
        idle(500)
        assertEquals(1f, s.k, 1e-3f)
    }

    /** b67 N2: the new clip's still is on the stage the moment its song comes, before its player opens; then the clip. */
    @Test fun theNewClipsStillShowsAtOnce() {
        val s = show()
        val still = Bitmap.createBitmap(9, 16, Bitmap.Config.ARGB_8888).asImageBitmap()
        s.readStill = { still }
        // (no still file on disk in the test: the store's Clip finds none; a test clip says it has one)
        primed(s, StillClip(File("b.mp4")))
        s.set(Clip(File("b.mp4"), 720, 1280), active = true, playing = true, cover = false)
        idle(16)
        assertTrue("the new clip's still, not the old picture", s.held === still)
        assertEquals("b.mp4", s.face?.file?.name)
        assertEquals("no cover", 1f, s.k, 1e-3f)
        idle(ClipShow.HOLD_MS + ClipShow.SWITCH_MS + 300L)
        assertEquals("the still stays until the clip is there, never the cover", 1f, s.k, 1e-3f)
        firsts.removeAt(0)()
        idle(500)
        assertNull(s.held)
        assertEquals(1f, s.k, 1e-3f)
    }

    /** b67 N2: from a song without a clip to one with a still: the still at once, not the cover then a fade. */
    @Test fun fromTheCoverTheStillIsThereAtOnce() {
        val s = ClipShow(scope, players)
        val still = Bitmap.createBitmap(9, 16, Bitmap.Config.ARGB_8888).asImageBitmap()
        s.readStill = { still }
        primed(s, StillClip(File("d.mp4")))
        s.set(Clip(File("d.mp4"), 720, 1280), active = true, playing = true, cover = false)
        idle(16)
        assertEquals(1f, s.k, 1e-3f)
        assertTrue(s.held === still)
    }

    /** A clip that says it has a still (the store's [Clip.still] looks on disk). */
    private class StillClip(f: File) : Clip(f, 720, 1280) { override val still: File get() = file }

    @Test fun aSongWithoutAClipFadesToTheCover() {
        val s = show()
        s.set(null, active = true, playing = true, cover = false)
        idle(50)
        assertTrue("fading, not cut: ${s.k}", s.k > 0.5f && s.held != null && s.face != null)
        idle(ClipShow.SWITCH_MS + 200L)
        assertEquals(0f, s.k, 1e-3f)
        assertNull(s.held)
        assertNull(s.face)
    }
}
