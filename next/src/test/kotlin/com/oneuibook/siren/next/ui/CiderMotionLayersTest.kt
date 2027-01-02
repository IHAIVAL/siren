package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.runtime.snapshots.Snapshot
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.look.Trial
import com.oneuibook.siren.next.lyrics.Lyrics
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/STUTTER_ROUND5_PLAN.md §10-4: from half of the lyrics' way on each frame drew 17 layers off the screen, 5.6 windows' worth of
 * pixels, and some of them held nothing but another as large. Those are one now: the real player, frame by frame, is the same
 * picture to the pixel as with the layers of 3.22.0 (the diagnosis' own switches, [Trial]), and draws no more of them than this.
 * §11-5 F1: the mirror is drawn without a layer since. That one is the same but for the last figure of a colour, as a layer rounds what is
 * in it and one paint does not ([com.oneuibook.siren.next.look.StageLayerTest] has both unrounded).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionLayersTest : PlayerRig() {
    /** The layers off the screen a drawing asks for, and their pixels. */
    private class Counting(b: Bitmap) : Canvas(b) {
        var layers = 0; var px = 0.0
        private fun one(l: Float, t: Float, r: Float, b: Float) { val m = Matrix(); @Suppress("DEPRECATION") getMatrix(m); val d = RectF(l, t, r, b).also { m.mapRect(it) }; layers++; px += d.width().toDouble() * d.height() }
        override fun saveLayer(left: Float, top: Float, right: Float, bottom: Float, paint: Paint?, saveFlags: Int): Int { one(left, top, right, bottom); return super.saveLayer(left, top, right, bottom, paint, saveFlags) }
        override fun saveLayerAlpha(left: Float, top: Float, right: Float, bottom: Float, alpha: Int, saveFlags: Int): Int { one(left, top, right, bottom); return super.saveLayerAlpha(left, top, right, bottom, alpha, saveFlags) }
    }

    /** A cover with something at every place of it, as a mirror and a melting edge show the least difference by. */
    override fun cover(): Bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
        val c = Canvas(this)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 256f, 256f, intArrayOf(Color.rgb(240, 190, 60), Color.rgb(180, 30, 80), Color.rgb(20, 60, 160)), null, Shader.TileMode.CLAMP) })
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 40) { p.color = Color.HSVToColor(floatArrayOf(i * 47f % 360f, 0.7f, 0.4f + (i % 5) * 0.12f)); c.drawCircle((i * 61 % 256).toFloat(), (i * 97 % 256).toFloat(), 6f + i % 9, p) }
    }

    private var timed = true
    override fun song(n: Int, ms: Long): Lyrics = super.song(n, ms).let { if (timed) it else it.copy(lines = it.lines.map { l -> l.copy(startMs = -1L, endMs = 0L) }, synced = false) }

    @After fun back() { Trial.set(emptySet()); LyricsHooks.probe = LyricsHooks.PROBE_NONE }

    private val was by lazy { bmp.copy(Bitmap.Config.ARGB_8888, true) }
    private val lately by lazy { bmp.copy(Bitmap.Config.ARGB_8888, true) }
    private fun picture(to: Bitmap): Counting = Counting(to).also { to.eraseColor(0); act.window.decorView.draw(it) }
    private fun switch(all: Set<Trial>) { Trial.set(all); Snapshot.sendApplyNotifications(); root(act.window.decorView)?.measureAndLayoutForTest() }
    private fun apart(one: Bitmap, two: Bitmap, by: Int): Int {
        val n = bmp.width * bmp.height
        val a = IntArray(n).also { one.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }; val b = IntArray(n).also { two.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
        return a.indices.count { a[it] != b[it] && (0..16 step 8).any { c -> kotlin.math.abs((a[it] shr c and 255) - (b[it] shr c and 255)) > by } }
    }

    /** How far a channel may be off: not at all. */
    private var rounding = 0
    private val wrong = ArrayList<String>()
    /** The most layers and pixels of one frame of a way. */
    private class Most(var layers: Int = 0, var px: Double = 0.0, var layersWas: Int = 0, var pxWas: Double = 0.0)

    /** The lyrics opened or closed; every [each]th frame is drawn both ways. */
    private fun way(what: String, frames: Int = 60, each: Int = 3): Most {
        rest()
        motion.toggleLyrics()
        val most = Most()
        for (f in 0 until frames) {
            step(); Thread.sleep(2)
            if (f % each != 0) continue
            val now = picture(bmp)
            most.layers = maxOf(most.layers, now.layers); most.px = maxOf(most.px, now.px)
            fun off(d: Int, than: Any) { if (d > 0) wrong += "$what, frame $f, lyrics %.3f: %d pixels are others than %s".format(motion.lyrics.value, d, than) }
            // the mirror in its layer, as in 26.1227.1: two of 255 off, three at one place in ten thousand
            switch(setOf(Trial.MIRROR_LAYER))
            picture(lately)
            off(apart(bmp, lately, 3), "with the mirror's layer, by more than 3")
            off(apart(bmp, lately, 2).let { if (it <= bmp.width * bmp.height / 10_000) 0 else it }, "with the mirror's layer, by more than 2")
            for (t in Trial.AS_IT_WAS.map { setOf(it) } + setOf(Trial.AS_IT_WAS)) {
                switch(t + Trial.MIRROR_LAYER)
                val old = picture(was)
                most.layersWas = maxOf(most.layersWas, old.layers); most.pxWas = maxOf(most.pxWas, old.px)
                off(apart(lately, was, rounding), "with $t")
            }
            switch(emptySet())
        }
        println("CiderMotionLayersTest %s: %d layers, %.2f M px at the most; as in 3.22.0 %d, %.2f".format(what, most.layers, most.px / 1e6, most.layersWas, most.pxWas / 1e6))
        return most
    }

    private fun ways(what: String): List<Most> {
        val l = listOf(way("$what, lyrics open"), way("$what, lyrics close"))
        assertTrue(wrong.joinToString("\n", limit = 12), wrong.isEmpty())
        return l
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun aCoverScreen() {
        drawn = false
        open(40, 391f, 960f, 2.5f, at = 20 * 60_000L + 2_000, ms = 40 * 60_000L)
        for (m in ways("cover screen")) {
            // (the plan counted 17 and 13.1 in 3.22.0; since the lyrics page has no handle (user 12-27) the strip fades on this way, one
            // layer of its own size more, before and after alike)
            assertEquals("the old ones are counted as the plan has them", listOf(18, 13.3), listOf(m.layersWas, Math.round(m.pxWas / 1e5) / 10.0))
            // (16 and 9.1 in 26.1227.1, with the mirror's as large as the window)
            assertTrue("${m.layers} layers, ${m.px} px", m.layers <= 15 && m.px <= 6.8e6)
        }
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun lyricsWithoutTimes() {
        drawn = false; timed = false
        open(40, 391f, 960f, 2.5f)
        ways("cover screen, no times")
    }

    /** The library has no layer of its own then (a device measuring without it): the page's strength is not lost with it. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun withoutTheLibrarysLayer() {
        drawn = false
        // (not by [com.oneuibook.siren.next.ci.LyricsProbe]: that has the page say so in letters of its own, which are not the lines')
        assertEquals(LyricsHooks.PROBE_NONE, com.oneuibook.siren.next.ci.LyricsProbe.now)
        LyricsHooks.probe = LyricsHooks.PROBE_NO_FADE
        // (the sung line's strength and the page's are multiplied in another order: one of 255 here and there)
        rounding = 1
        open(40, 391f, 960f, 2.5f, at = 20 * 60_000L + 2_000, ms = 40 * 60_000L)
        ways("cover screen, no fade")
    }

    @Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-land-160dpi")
    @Test fun aTabletBesideAndWhole() {
        drawn = false
        open(40, 1400f, 876f, 1f, at = 20 * 60_000L + 2_000, ms = 40 * 60_000L)
        ways("tablet, beside")
        fresh(1f)
        ways("tablet, whole")
    }
}
