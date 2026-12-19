package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.compose.runtime.MonotonicFrameClock
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.ClipOrder
import com.oneuibook.siren.next.art.StillClip
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipPlayers
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files
import java.time.Duration

/**
 * 3.3.0 E4 (docs/COVER_EDIT_PLAN.md 3, user card 12-20 01:41 KST "B. 모양 그대로도"): the user's tall cover photo is a
 * still-only clip on the Canvas path: it comes in whole, no player is opened for it, its glow is read from it, and the
 * long press turns its picture; a photo of the user's leaves no Canvas or Apple clip over it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StillClipTest {
    private var frameT = 0L
    private val clock = object : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { kotlinx.coroutines.delay(16); frameT += 16_000_000L; return onFrame(frameT) }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + clock)
    private var made = 0
    private var framesAsked = 0
    private val players = object : ClipPlayers {
        override val needsSurface = false
        override fun make(): ClipPlayer { made++; return object : ClipPlayer {
            override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) { firstFrame() }
            override fun play(on: Boolean) {}
            override val durationMs = 300L
            override fun release() {}
        } }
        override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>? { framesAsked++; return null }
    }

    @After fun end() { scope.cancel() }

    private fun idle(ms: Long = 0) {
        val l = shadowOf(Looper.getMainLooper())
        l.idle()
        repeat((ms / 16).toInt()) { l.idleFor(Duration.ofMillis(16)) }
        l.idle()
    }

    private fun photo(): File {
        val f = File(Files.createTempDirectory("still").toFile(), "my_x.jpg")
        val b = Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 40, 40)) }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return f
    }

    /** Runs the looper until [cond] holds (work on the IO threads), at most 5 s. */
    private fun until(cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!cond() && System.currentTimeMillis() < end) { Thread.sleep(5); idle(16) }
    }

    @Test fun aStillComesInWholeWithNoPlayer() {
        val s = ClipShow(scope, players)
        val c = StillClip(photo(), 90, 160)
        s.set(c, active = true, playing = true, cover = false)
        until { s.held != null }
        idle(600)
        assertEquals(0, made)
        assertEquals(1f, s.k, 1e-3f)
        assertEquals(c, s.face)
        assertNotNull(s.snapshot())
        assertEquals(90, s.snapshot()!!.width)
        // (its glow from its own picture, not the clips' frame reader)
        until { s.glow != null || s.framesRead > 0 }
        assertEquals(0, framesAsked)
        assertTrue(s.framesRead > 0)
    }

    @Test fun aPrimedStillIsThereAtOnce() {
        val s = ClipShow(scope, players)
        val c = StillClip(photo(), 90, 160)
        s.prime(listOf(c))
        until { s.still(c) != null }
        s.set(c, active = true, playing = true, cover = false)
        assertNotNull(s.held)
        assertEquals(1f, s.shown.value, 1e-3f)
        assertEquals(0, made)
    }

    @Test fun fromAClipToAStillAndBack() {
        val s = ClipShow(scope, players)
        s.grab = { Bitmap.createBitmap(4, 8, Bitmap.Config.ARGB_8888) }
        s.set(Clip(File("a.mp4"), 720, 1280), active = true, playing = true, cover = false)
        idle(500)
        assertEquals(1, made)
        val c = StillClip(photo(), 90, 160)
        s.set(c, active = true, playing = true, cover = false)
        until { s.heldClip == c }
        idle(600)
        assertEquals("never back to the cover between", 1f, s.k, 1e-3f)
        assertEquals(1, made)
        s.set(Clip(File("b.mp4"), 720, 1280), active = true, playing = true, cover = false)
        idle(500)
        assertEquals(2, made)
        assertEquals(1f, s.k, 1e-3f)
    }

    @Test fun aPhotoLeavesNoCanvasOrAppleOverIt() {
        val a = TrackId.of(Source.SPOTIFY, "a"); val b = TrackId.of(Source.SPOTIFY, "b")
        val canvas = mapOf(a to Clip(File("ca.mp4"), 720, 1280), b to Clip(File("cb.mp4"), 720, 1280))
        val apple = mapOf(a to Clip(File("aa.mp4"), 1080, 1080, onCover = true))
        val shown = ClipOrder.shown(canvas, apple, emptyMap(), appleFirst = false, phoneSide = false, hide = setOf(a))
        assertEquals(setOf(b), shown.keys)
        val side = ClipOrder.shown(canvas, apple, emptyMap(), appleFirst = false, phoneSide = true, hide = setOf(a))
        assertTrue(side.isEmpty())
        val tall = StillClip(photo(), 90, 160)
        val withTall = ClipOrder.shown(canvas, apple, mapOf(a to tall), appleFirst = false, phoneSide = false, hide = setOf(a))
        assertEquals(tall, withTall[a])
        // (a phone on its side: not the tall one, the square of it is the cover)
        assertTrue(a !in ClipOrder.shown(canvas, apple, mapOf(a to tall), appleFirst = false, phoneSide = true, hide = setOf(a)))
    }
}
