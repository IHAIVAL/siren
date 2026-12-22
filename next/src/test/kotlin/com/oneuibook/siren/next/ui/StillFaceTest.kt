package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.CanvasFit
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipPlayers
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * 3.6.0 item 4 (user 12-20 "플래토 껐을때 전환효과 이상", recording: a flat purple face with a hard top edge slid in under a
 * tall photo cover on ⏭ ⏮ with the plateau's face off): a picture standing in for its clip ([StillFace]: the still coming
 * in on a slide, the landing frame's, the leaving face, the turned picture) stands as the clip stands: its glow under it
 * where the card is, not the album's flat ground, and the same soft foot. The standing clip's first glow is the still's
 * own ([ClipShow] seeds it), so nothing changes colour when the song lands.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi")
class StillFaceTest {
    private var frameT = 0L
    private val clock = object : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { kotlinx.coroutines.delay(16); frameT += 16_000_000L; return onFrame(frameT) }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main + clock)
    private val players = object : ClipPlayers {
        override val needsSurface = false
        override fun make() = object : ClipPlayer {
            override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) {}
            override fun play(on: Boolean) {}
            override val durationMs = 300L
            override fun release() {}
        }
        override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>? = null
    }

    @After fun end() { scope.cancel() }

    private val ground = 0xFF402060.toInt()
    private val orange = 0xFFF09020.toInt()
    private val green = 0xFF30C070.toInt()
    /** The user's tall photo: orange over green. */
    private val photo = Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it); val p = android.graphics.Paint()
        p.color = orange; c.drawRect(0f, 0f, 90f, 80f, p)
        p.color = green; c.drawRect(0f, 80f, 90f, 160f, p)
    }.asImageBitmap()
    private val pane = LBox(0f, 0f, 400f, 800f)
    /** The photo's place: the cover's width from its top, its foot well above the pane's (where the card stands). */
    private val pc = CanvasFit.Placed(LBox(40f, 40f, 360f, 609f), LBox(40f, 40f, 360f, 609f))

    private class Still(f: File) : Clip(f, 900, 1600) {
        override val still: File get() = file
        override val stillOnly: Boolean get() = true
    }

    private fun idle(ms: Long = 0) {
        val l = shadowOf(Looper.getMainLooper())
        l.idle()
        repeat((ms / 16).toInt()) { l.idleFor(Duration.ofMillis(16)) }
        l.idle()
    }

    private fun show(c: Clip): ClipShow {
        val s = ClipShow(scope, players)
        s.readStill = { photo }
        s.prime(listOf(c))
        val until = System.currentTimeMillis() + 5_000
        while (s.still(c) == null && System.currentTimeMillis() < until) { Thread.sleep(5); idle() }
        assertNotNull("still read", s.still(c))
        return s
    }

    private fun render(content: @androidx.compose.runtime.Composable () -> Unit): Bitmap {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.fillMaxSize().background(Color(ground))) { content() } }
        // (the glow is made off the main thread: the looper and the clock run until it is drawn)
        repeat(40) { Thread.sleep(10); idle(32) }
        val b = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(b))
        return b
    }

    private fun lum(c: Int) = 0.299f * (c shr 16 and 255) + 0.587f * (c shr 8 and 255) + 0.114f * (c and 255)

    @Test fun aStillComingInHasItsGlowUnderIt() {
        val c = Still(File(System.getProperty("java.io.tmpdir"), "stillface_tall.jpg"))
        val s = show(c)
        val b = render { StillFace(s, c, s.still(c)!!, pc, pane, pane, { 1f }, glow = true) }
        // (where the card is with its face off: the glow of the photo's foot (green), not the album's flat ground)
        val under = b.getPixel(200, 700)
        assertTrue("under the foot: ${Integer.toHexString(under)}", under != ground && (under shr 8 and 255) > (under shr 16 and 255))
        // (no hard edge at the foot: the step across the foot line is soft, as the clip's soft band makes it)
        val above = b.getPixel(200, 600); val below = b.getPixel(200, 612)
        assertTrue("soft foot: ${Integer.toHexString(above)} / ${Integer.toHexString(below)}", kotlin.math.abs(lum(above) - lum(below)) < 40f)
        assertEquals("the photo itself", orange and 0xFFFFFF, b.getPixel(200, 120) and 0xFFFFFF)
    }

    @Test fun itStandsAsTheClipStandsOnceLanded() {
        val c = Still(File(System.getProperty("java.io.tmpdir"), "stillface_tall2.jpg"))
        val s = show(c)
        val coming = render { StillFace(s, c, s.still(c)!!, pc, pane, pane, { 1f }, glow = true) }
        s.set(c, active = true, playing = true, cover = false, slid = true)
        val standing = render {
            CanvasAmbient(s, pane, pc.pic, { 1f }, crop = pc)
            CanvasClip(s, pc.pic, { 1f }, pane, pane, file = pc.file, soft = pc.soft, foot = pc.foot, top = pc.top)
        }
        assertNotNull("the standing clip's glow, from its still", s.glow)
        for (y in listOf(560, 590, 600, 605, 612, 640, 700, 780)) {
            val a = coming.getPixel(200, y); val z = standing.getPixel(200, y)
            for (sh in listOf(16, 8, 0)) assertEquals("y=$y ${Integer.toHexString(a)} vs ${Integer.toHexString(z)}",
                (a shr sh and 255).toFloat(), (z shr sh and 255).toFloat(), 8f)
        }
    }

    /**
     * 3.6.1 (user 12-20 "블러랑 커버 사이 선 보여?", 폴드 울트라 split: a light hairline at a tall photo's foot, and at a
     * clip's over the strip): every soft band reaches past the picture's edge, so the picture's last row of pixels, rounded
     * apart from the band's, is under the band's whole glow; a side on the stage's edge is not reached past.
     */
    @Test fun theSoftBandsReachPastThePictureEdges() {
        val fit = LBox(40.4f, 40.3f, 360.2f, 609.7f)
        val bands = edgeBands(fit, pane, 19f, 34f)
        val foot = bands.single { it.side == Side.FOOT }.at
        assertTrue("foot band past the foot ${foot}", foot.b >= fit.b + 1f && foot.t <= fit.b - 34f + 0.01f)
        assertTrue("foot band round the side bands' corners", foot.l <= fit.l - 1f && foot.r >= fit.r + 1f)
        assertTrue(bands.single { it.side == Side.LEFT }.at.l <= fit.l - 1f)
        assertTrue(bands.single { it.side == Side.RIGHT }.at.r >= fit.r + 1f)
        val top = bands.single { it.side == Side.TOP }.at
        assertTrue("top band past the top ${top}", top.t <= fit.t - 1f && top.b >= fit.t + 19f - 0.01f)
        // (a picture as wide as the stage from its top: only the foot, not past the stage's sides)
        val wide = edgeBands(LBox(0f, 0f, 400f, 600f), pane, 19f, 34f)
        assertEquals(listOf(Side.FOOT), wide.map { it.side })
        assertEquals(0f, wide[0].at.l, 0f); assertEquals(400f, wide[0].at.r, 0f)
    }

    /** 3.6.1 (user 12-20 "위쪽 미러도 있어야할듯"): a photo standing under the pane's top has the glow above it and a soft top. */
    @Test fun aPhotoUnderThePanesTopMeltsIntoTheGlowAbove() {
        val c = Still(File(System.getProperty("java.io.tmpdir"), "stillface_top.jpg"))
        val s = show(c)
        val b = render { StillFace(s, c, s.still(c)!!, pc, pane, pane, { 1f }, glow = true) }
        val over = b.getPixel(200, 20)
        assertTrue("the glow above the photo: ${Integer.toHexString(over)}", over != ground && (over shr 16 and 255) > (over and 255))
        val a = b.getPixel(200, 38); val z = b.getPixel(200, 44)
        assertTrue("soft top: ${Integer.toHexString(a)} / ${Integer.toHexString(z)}", kotlin.math.abs(lum(a) - lum(z)) < 40f)
    }
}
