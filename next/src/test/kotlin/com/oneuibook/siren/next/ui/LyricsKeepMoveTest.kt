package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.layout.LyricsIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * User 12-23, recording "가사 복귀 야니메이션 어색": opening, the page stood empty for 0.15 s and then rolled from the song's
 * first line to the sung one; closing, the line over the plateau came in late and whole. The real player here, every frame of
 * both ways drawn: whatever is on screen of the lyrics has its lines, as bright as layout/LyricsIn says, at their place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsKeepMoveTest : PlayerRig() {
    /** A frame: the lyrics' progress, how bright the words of the page and of the preview are (0..255), where the lines stand. */
    private class Seen(val k: Float, val page: Int?, val preview: Int?, val at: Float?, val made: Long) {
        override fun toString() = "%.3f page %s preview %s at %s made %d".format(k, page, preview, at, made)
    }

    private val px by lazy { Bitmap.createBitmap(bmp.width / SHRINK, bmp.height / SHRINK, Bitmap.Config.ARGB_8888) }

    private fun node(tag: String) = all(root(act.window.decorView)!!.semanticsOwner.rootSemanticsNode).firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

    /** The brightest of the words in [n] (white on the test's dark cover and ground), [from] of its height down. */
    private fun bright(n: SemanticsNode, from: Float, to: Float): Int {
        val b = n.boundsInRoot
        val t = (b.top + b.height * from).toInt() / SHRINK; val e = (b.top + b.height * to).toInt() / SHRINK
        var most = 0
        for (y in t.coerceAtLeast(0) until e.coerceAtMost(px.height)) for (x in (b.left / SHRINK).toInt().coerceAtLeast(0) until ((b.left + b.width * 0.8f) / SHRINK).toInt().coerceAtMost(px.width))
            px.getPixel(x, y).let { c -> most = maxOf(most, minOf(Color.red(c), Color.green(c), Color.blue(c))) }
        return most
    }

    private fun moves(frames: Int = 60): List<Seen> {
        val from = LyricsHooks.rasterized.get()
        motion.toggleLyrics()
        return List(frames) {
            step(); Thread.sleep(4)
            px.eraseColor(0)
            Canvas(px).let { c -> c.scale(1f / SHRINK, 1f / SHRINK); act.window.decorView.draw(c) }
            val page = node(TAG_PAGE)
            Seen(motion.progress.lyrics, page?.let { bright(it, 0.12f, 0.45f) }, node(TAG_PREVIEW)?.let { bright(it, 0f, 1f) },
                page?.let { p -> all(p).firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }?.value?.invoke() },
                LyricsHooks.rasterized.get() - from)
        }
    }

    /** The song at [ms], the start of a line (5 s each), and a rest: still in the middle of that line. */
    private fun restsAt(ms: Long) {
        app.store.update { it.copy(playback = it.playback.copy(positionMs = ms, reportedAtMs = android.os.SystemClock.elapsedRealtime())) }
        rest()
    }

    /** [now], the words' brightness, is that of words at [strength] that are [full] at rest (told from the ground only where there is enough of it). */
    private fun shows(now: Int?, strength: Float, full: Int) = strength < 0.35f || (now ?: 0) > GROUND + 0.7f * strength * (full - GROUND)

    private fun opens(what: String, seen: List<Seen>) {
        val said = "$what\n" + seen.joinToString("\n")
        for (s in seen) {
            assertTrue("the page is there with its lines at ${s.k}: $said", shows(s.page, LyricsIn.page(s.k), seen.last().page!!))
        }
        val at = seen.mapNotNull { it.at }
        assertTrue("it stands at the sung line from its first frame: $said", at.isNotEmpty() && at.all { abs(it - at.last()) < 2f })
        assertTrue("its lines were made before: $said", seen.last().made <= MADE)
    }

    private fun closes(what: String, seen: List<Seen>) {
        val said = "$what\n" + seen.joinToString("\n")
        for (s in seen) {
            assertTrue("the line over the plateau is there at ${s.k}: $said", shows(s.preview, 1f - LyricsIn.previewOut(s.k), seen.last().preview!!))
        }
        assertTrue("shut: $said", seen.last().page == null)
        assertTrue("nothing made on the way: $said", seen.last().made <= MADE)
    }

    /** A song's first opening, shut again, and opened with the song some lines on. */
    private fun bothWays(w: Float, h: Float, density: Float) {
        drawn = false
        open(44, w, h, density, at = 101_000)
        restsAt(101_000)
        assertEquals("shut", 0f, motion.progress.lyrics)
        opens("first", moves())
        restsAt(121_000)
        closes("close", moves())
        // (some lines on)
        restsAt(161_000)
        opens("later", moves())
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun coverScreen() = bothWays(391f, 960f, 2.5f)

    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun uprightMainScreen() = bothWays(750f, 872f, 2.5f)

    @Config(sdk = [35], qualifiers = "ko-w872dp-h750dp-land-400dpi")
    @Test fun mainScreenOnItsSide() = bothWays(872f, 750f, 2.5f)

    @Config(sdk = [35], qualifiers = "ko-w891dp-h411dp-land-400dpi")
    @Test fun phoneOnItsSide() = bothWays(891f, 411f, 2.5f)

    @Config(sdk = [35], qualifiers = "ko-w876dp-h1400dp-xhdpi")
    @Test fun tabletUpright() = bothWays(876f, 1400f, 2f)

    @Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-land-xhdpi")
    @Test fun tabletOnItsSide() = bothWays(1400f, 876f, 2f)

    private companion object {
        const val SHRINK = 4
        /** The line after next, and where the column's width changes the preview's; a page not made before was 6 to 12. */
        const val MADE = 2L
        /** The ground under the words, of 255 (it is 40 to 90 of its darkest colour as the cover goes by). */
        const val GROUND = 50f
    }
}
