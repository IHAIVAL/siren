package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.settings.Looks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import kotlin.math.abs

/**
 * The player opening on a song with a Canvas (U1's own frame-by-frame look, 12-25): the clip is put on the stage after the
 * way's first frame is composed, so it is laid one frame later. Read while that frame is drawn, "the clip shows" took the
 * cover away with nothing in its place yet.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionClipTest : PlayerRig() {
    /** Squares of 32, cover and clip alike: what lies under them is a soft blur without an edge. */
    private fun squares(w: Int, h: Int, a: Int, b: Int, of: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until h) for (x in 0 until w) setPixel(x, y, if ((x / of + y / of) % 2 == 0) a else b)
    }
    override fun cover(): Bitmap = squares(256, 256, 0xFFF0E060.toInt(), 0xFF2030A0.toInt(), 32)

    override fun hook(dir: File) {
        Looks.setCanvas(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CanvasStore.Mode.ALWAYS)
        app.clips = object : com.oneuibook.siren.next.playback.ClipPlayers {
            override val needsSurface = false
            override fun make() = object : com.oneuibook.siren.next.playback.ClipPlayer {
                override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) {}
                override fun play(on: Boolean) {}
                override val durationMs = 300L
                override fun release() {}
            }
            override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray> = listOf(IntArray(w * h) { 0xFFC85AA0.toInt() })
        }
        app.canvas = CanvasStore(File(dir, "canvas").apply { mkdirs() }, { it.run() }, { CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") },
            { CanvasStore.Mode.ALWAYS }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(720, 1280) },
            judge = { null },
            firstPicture = { _, o -> o.outputStream().use { squares(180, 320, 0xFFC85AA0.toInt(), 0xFF30A0C0.toInt(), 20).compress(Bitmap.CompressFormat.PNG, 100, it) } })
        app.canvas.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while (app.canvas.ready.value.isEmpty() && System.currentTimeMillis() < until) Thread.sleep(20)
    }

    /** The hardest edge between two points of the picture's left foot, where the music bar's cover grows from. */
    private fun edge(): Int {
        draw()
        fun apart(a: Int, b: Int) = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))
        // (in from the window's and the bar's own round corner, and left of the title)
        return (FROM until TO step 3).maxOf { y -> (LEFT until RIGHT).maxOf { x -> apart(bmp.getPixel(x + 2, y), bmp.getPixel(x, y)) } }
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-240dpi")
    @Test fun theCoverStaysUntilItsClipIsThere() {
        drawn = false; openAtFirst = false
        open(40, 391f, 960f, 1.5f)
        // (its picture is read beside the screen's thread)
        kotlinx.coroutines.runBlocking { motion.open.snapTo(1f) }
        var n = 0
        while (ClipTrace.shownK < 0.99f && n++ < 100) { Frames.run(96); Thread.sleep(20) }
        ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(8))
        assertEquals("the clip shows on the open player", 1f, ClipTrace.shownK, 0.01f)
        motion.run(motion.open, 0f); settle(120)
        motion.run(motion.open, 1f)
        val seen = List(12) { step(); motion.open.value to edge() }
        println(seen)
        val way = seen.filter { it.first > 0f }
        assertTrue("the way's frames: $seen", way.size >= 5)
        assertTrue("a frame with neither the cover nor its clip: $seen", way.all { it.second > EDGE })
    }

    private companion object { const val LEFT = 50; const val RIGHT = 90; const val FROM = 1175; const val TO = 1255; const val EDGE = 24 }
}
