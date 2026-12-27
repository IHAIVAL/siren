package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.Recomposer
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.look.CoverForm
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.look.RecordDisc
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.settings.Looks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot

/** The player with its cover as [look], for the guards that count what a frame of it does. */
internal fun PlayerRig.wear(prefs: android.content.SharedPreferences, look: CoverLook) {
    RecordDisc.inline = true; Stage.inline = true
    Looks.setCoverLook(prefs, look); Looks.set(prefs, Looks.COVER_SPIN, true)
}

/** The player's ways with the cover as a record that turns: as with the full cover, nothing is composed on them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionComposedLpTest : ComposedRig() {
    override fun hook(dir: File) = wear(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CoverLook.LP)
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun movingThePlayerComposesNothing() { drawn = false; song(391f, 960f); ways(*everyWay()) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionComposedFrameTest : ComposedRig() {
    override fun hook(dir: File) = wear(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CoverLook.FRAME)
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun movingThePlayerComposesNothing() { drawn = false; song(391f, 960f); ways(*everyWay()) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionWorkLpTest : WorkRig() {
    override fun hook(dir: File) = wear(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CoverLook.LP)
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun everyWayOnce() { drawn = false; song(391f, 960f); ways(*everyWay()) }
}

/**
 * The record turns while its song plays, by nothing but its label's own layer: the player is not composed and its stage not
 * drawn for it, and where nobody sees it turn it asks for no frame at all.
 */
@OptIn(InternalComposeTracingApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-mdpi")
class CiderMotionComposedRecordTest : PlayerRig() {
    override fun hook(dir: File) = wear(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CoverLook.LP)

    /** Its right half light, its left one dark: the label tells how far it is turned. */
    override fun cover(): Bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.rgb(20, 40, 90))
        Canvas(this).drawRect(128f, 0f, 256f, 256f, android.graphics.Paint().apply { color = Color.rgb(250, 230, 200) })
    }

    private var composed = 0; private var on = false
    private fun trace() = Composer.setTracer(object : CompositionTracer {
        override fun isTraceInProgress() = on
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { composed++ }
        override fun traceEventEnd() {}
    })

    private fun opened() {
        drawn = false
        open(40, 391f, 960f, 1f, at = 20 * 60_000L + 2_000, ms = 40 * 60_000L)
        rest()
    }
    private fun plays(yes: Boolean) = app.store.update { it.copy(playback = it.playback.copy(playing = yes)) }

    /** How far the label is turned, degrees clockwise. */
    private fun angle(): Float {
        draw()
        val b = com.oneuibook.siren.next.layout.Layout.compute(window.value!!, com.oneuibook.siren.next.state.Progress(open = 1f), 0.5f).cover
        val top = CoverForm.top(b.t, 30f)
        val cx = b.cx; val cy = (top + b.b) / 2f; val r = CoverForm.disc(b.w, b.b - top) / 2f * CoverForm.LABEL * 0.8f
        var x = 0f; var y = 0f; var n = 0
        for (py in (cy - r).toInt()..(cy + r).toInt()) for (px in (cx - r).toInt()..(cx + r).toInt()) {
            val dx = px + 0.5f - cx; val dy = py + 0.5f - cy
            if (hypot(dx, dy) > r || Color.red(bmp.getPixel(px, py)) < 140) continue
            x += dx; y += dy; n++
        }
        assertTrue("the label is seen: $n", n > 200)
        return Math.toDegrees(atan2(y, x).toDouble()).toFloat()
    }
    /** From [a] on to [b], clockwise, 0..360. */
    private fun on(a: Float, b: Float) = ((b - a) % 360f + 360f) % 360f
    private fun apart(a: Float, b: Float) = on(a, b).let { minOf(it, 360f - it) }

    /** Frames of [n] somebody waited for: nothing on the screen asks for one where the record stands. */
    private fun asked(n: Int = 120): Int = (1..n).count { step(); Recomposer.runningRecomposers.value.any { it.hasPendingWork } }

    /** How often the stage was drawn until now, as the frame record counts it. */
    @Suppress("UNCHECKED_CAST")
    private fun stages(): Long = (FrameStats::class.java.getDeclaredField("sections").apply { isAccessible = true }.get(FrameStats) as Map<String, LongArray>)["stage"]?.get(1) ?: 0L

    @Test fun onlyTheLabelTurns() {
        opened(); trace()
        var was = stages()
        motion.toggleLyrics(); settle(80); motion.toggleLyrics(); settle(160)
        assertTrue("a way draws the stage, and is seen to: ${stages() - was}", stages() - was > 10)
        rest()
        val from = angle()
        was = stages()
        val n = List(60) { composed = 0; on = true; step(); Thread.sleep(9); on = false; composed }
        val drawn = stages() - was
        val to = angle()
        println("CiderMotionComposedRecordTest: from $from to $to, composed $n, the stage drawn $drawn times")
        // (0.48 s of a turn in 8)
        assertEquals("it turns", 21.6f, on(from, to), 4f)
        // (the seconds beside the bar are another text once in that time)
        assertTrue("composed: $n", n.count { it > 0 } <= 1)
        assertEquals("the stage is not drawn for it", 0L, drawn)
    }

    @Test fun pausedItRunsOutAndRests() {
        opened()
        plays(false)
        val a = angle()
        settle(38)
        val b = angle()
        assertTrue("it runs out: ${on(a, b)}", on(a, b) in 4f..14f)
        settle(140)
        val c = angle()
        assertTrue("and stands: ${on(b, c)}", on(b, c) < 22f)
        assertEquals("nobody asks for frames", 0, asked())
        assertEquals(0f, apart(c, angle()), 0.2f)
        // from there on, slowly at first
        plays(true); step()
        settle(20)
        val d = angle()
        assertTrue("from where it stood: ${on(c, d)}", on(c, d) in 0f..6f)
        settle(230)
        assertEquals("a turn in 8 s", 45f * 230 * 0.008f, on(d, angle()), 12f)
    }

    /** Four seconds of [hidden], half a turn, and back: what it turned is what it had on the ways. */
    private fun rests(what: String, hide: () -> Unit, show: () -> Unit, ways: Float) {
        val a = angle()
        hide(); settle(500); show(); settle(80)
        val by = on(a, angle())
        println("CiderMotionComposedRecordTest $what: turned $by")
        assertTrue("$what: it went on, $by", by < ways)
    }

    @Test fun whereNobodySeesItItStands() {
        opened()
        rests("the lyrics open", { motion.toggleLyrics() }, { motion.toggleLyrics() }, 75f)
        rests("the player shut", { motion.run(motion.open, 0f) }, { motion.run(motion.open, 1f) }, 75f)
        // (the queue comes up from below; the cover stands above it)
        ctl!!.pause().stop(); settle(400)
        val at = angle()
        ctl!!.start().resume(); settle(6)
        assertTrue("the app was away", apart(at, angle()) < 6f)
    }

    @Test fun theSwitchOffItStands() {
        opened()
        Looks.set(app.getSharedPreferences("siren", Context.MODE_PRIVATE), Looks.COVER_SPIN, false)
        settle(5)
        val a = angle(); settle(200)
        assertEquals(0f, apart(a, angle()), 0.2f)
    }

    @Test fun savingPowerItStands() {
        shadowOf(org.robolectric.RuntimeEnvironment.getApplication().getSystemService(android.os.PowerManager::class.java)).setIsPowerSaveMode(true)
        opened()
        val a = angle(); settle(200)
        assertEquals(0f, apart(a, angle()), 0.2f)
    }

    @Test fun aSongChangeGoesOnFromTheSameAngle() {
        opened()
        // (a change that needs no GPU to be drawn)
        Looks.setArtChange(app.getSharedPreferences("siren", Context.MODE_PRIVATE), false, ArtChange.Style.FADE)
        val a = angle()
        app.store.update { it.copy(track = track(7, 40 * 60_000L)) }
        val seen = List(12) { settle(12); angle() }
        // (the leaving song's stands as it stood while this one, turning on under it, comes in)
        assertEquals("as far on as without a change: $a, $seen", 45f * 144 * 0.008f, on(a, seen.last()), 6f)
    }

}
