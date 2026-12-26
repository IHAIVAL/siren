package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.look.BlurBitmapCache
import com.oneuibook.siren.next.state.Progress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * docs/STUTTER_ROUND3_PLAN.md §9 (U6-a), seen in the user's recording of 12-25 16:07 KST: the split's handle dragged to the
 * full window, and the background right of the cover took another colour twice, each time in one frame. It was made anew for
 * every shape the pane went through (AlbumBlurGenerator: one for each 5 % of width to height) and put on as it came. Now the
 * way shows the backgrounds of the two places the pane rests in, the one crossing into the other. The real player, frame by
 * frame, its pane's two edges read off each. (Upright there was a third: beside the cover the mirror melts out where there is
 * room enough, and it did so whole in the frame in which there came to be.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionBackdropTest : PlayerRig() {
    /** The recording's cover, about: cream, pink at its right, a dark red flower in its middle and its stem. */
    override fun cover(): Bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
        val c = Canvas(this)
        c.drawColor(Color.rgb(226, 220, 204))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.rgb(214, 108, 128); c.drawRect(190f, 0f, 256f, 256f, p)
        p.color = Color.rgb(70, 90, 170); c.drawRect(0f, 0f, 40f, 256f, p)
        p.color = Color.rgb(120, 14, 34); c.drawCircle(128f, 110f, 62f, p)
        p.color = Color.rgb(24, 30, 26); c.drawRect(116f, 150f, 136f, 256f, p)
    }

    private val strip by lazy { Bitmap.createBitmap(STRIP, bmp.height, Bitmap.Config.ARGB_8888) }

    /** The pane's left and right edge now, one colour of each for every [EACH]th of the window's height. */
    private fun edges(): IntArray {
        val at = Layout.compute(window.value!!, Progress(open = 1f, expand = motion.expand.value), 0.5f).content
        return listOf(at.l * DENSITY, at.r * DENSITY - STRIP).flatMap { l ->
            strip.eraseColor(0)
            Canvas(strip).let { it.translate(-l, 0f); act.window.decorView.draw(it) }
            List(EACH) { strip.getPixel(STRIP / 2, (it * 2 + 1) * strip.height / (2 * EACH)) }
        }.toIntArray()
    }
    private fun apart(a: IntArray, b: IntArray) = a.indices.maxOf { i ->
        maxOf(abs(Color.red(a[i]) - Color.red(b[i])), abs(Color.green(a[i]) - Color.green(b[i])), abs(Color.blue(a[i]) - Color.blue(b[i]))) }

    private fun frame(): IntArray { step(); Thread.sleep(4); return edges() }

    /** A finger's way to [to], [STEPS] frames of one pace, and the frames after it. */
    private fun way(what: String, to: Float) {
        rest()
        val before = BlurBitmapCache.stateBuilds
        val from = motion.expand.value
        var last = edges()
        val steps = ArrayList<Pair<Float, Int>>()
        for (i in 1..STEPS + 20) {
            val e = if (i >= STEPS) to else from + (to - from) * i / STEPS
            runBlocking { motion.expand.snapTo(e) }
            val now = frame()
            steps += e to apart(last, now); last = now
        }
        println("CiderMotionBackdropTest $what: at most ${steps.maxOf { it.second }} in one frame, ${BlurBitmapCache.stateBuilds - before} backgrounds made")
        wrong += steps.filter { it.second > MOST }.map { "$what: at %.3f an edge of the pane changes by %d in one frame".format(it.first, it.second) }
        if (BlurBitmapCache.stateBuilds != before) wrong += "$what: ${BlurBitmapCache.stateBuilds - before} backgrounds made on the way"
    }
    private val wrong = ArrayList<String>()

    private fun split(w: Float, h: Float) {
        drawn = false
        open(20, w, h, DENSITY)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        way("${w.toInt()}x${h.toInt()} to the full window", 1f)
        way("${w.toInt()}x${h.toInt()} to the split", 0f)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Config(sdk = [35], qualifiers = "ko-w823dp-h707dp-land-240dpi")
    @Test fun onItsSide() = split(823f, 707f)

    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-240dpi")
    @Test fun upright() = split(707f, 823f)

    private companion object {
        const val DENSITY = 1.5f
        const val STRIP = 8
        const val EACH = 12
        const val STEPS = 60
        /** Of 255 in any colour. Before: 80 on its side, 97 upright. */
        const val MOST = 9
    }
}
