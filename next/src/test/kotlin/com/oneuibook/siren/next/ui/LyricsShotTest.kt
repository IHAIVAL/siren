package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** N5: the lyrics page and the preview drawn by the one renderer (pictures in build/outputs/ui-screens). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LyricsShotTest {
    private val song = Lyrics(listOf(
        Line(0, 0, "作词 : Someone"),
        Line(8000, 11000, "夜に駆ける 君の声が", trans = "밤을 달리는 너의 목소리가", pron = "요루니 카케루"),
        Line(12000, 15000, "Second line of the song that is long enough to wrap onto two lines", trans = "두 줄로 넘어가는 긴 두 번째 줄"),
        Line(16000, 19000, "Third line"),
        Line(20000, 23000, "Fourth line", trans = "넷째 줄"),
        Line(24000, 27000, "Fifth line"),
    ), synced = true)

    private fun shot(name: String, w: Int, h: Int, content: @androidx.compose.runtime.Composable () -> Unit): Pair<Bitmap, Float> {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.fillMaxSize().background(Color(0xFF26303F))) { content() } }
        ShadowLooper.idleMainLooper()
        ShadowLooper.idleMainLooper()
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(bmp))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "n5_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp to d
    }

    private fun bright(b: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int, min: Int = 235): Int {
        var n = 0
        for (y in y0.coerceAtLeast(0) until y1.coerceAtMost(b.height)) for (x in x0.coerceAtLeast(0) until x1.coerceAtMost(b.width)) {
            val c = b.getPixel(x, y)
            if ((c shr 16 and 255) > min && (c shr 8 and 255) > min && (c and 255) > min) n++
        }
        return n
    }

    @Test
    fun pageWithSing() {
        val lines = LyricsTimeline.shown(song, sing = true, preview = false)
        val (b, d) = shot("lyrics_page", 411, 700) {
            LyricsPage(lines, { 12_600L }, {}, Modifier.padding(horizontal = 24.dp).size(363.dp, 700.dp), anchor = 200.dp)
        }
        // the sung line (the second, half sung) is bright around the anchor; the lines are dimmed elsewhere
        assertTrue(bright(b, (24 * d).toInt(), (200 * d).toInt(), (387 * d).toInt(), (260 * d).toInt()) > 200)
        assertTrue(bright(b, 0, (600 * d).toInt(), b.width, b.height) < 50)
    }

    @Test
    fun previewSungLineNeverCut() {
        val lines = LyricsTimeline.shown(song, sing = true, preview = true)
        // room for little more than two lines: the long wrapped line with its translation is drawn smaller, all of it
        val (b, d) = shot("lyrics_preview", 411, 160) {
            LyricsPreview(lines, { 13_000L }, Modifier.offset(24.dp, 20.dp).size(363.dp, 110.dp))
        }
        // nothing is drawn below the preview's bottom (130dp) and the line reaches it
        assertTrue(bright(b, 0, (131 * d).toInt(), b.width, b.height, min = 150) == 0)
        assertTrue(bright(b, (24 * d).toInt(), (100 * d).toInt(), (387 * d).toInt(), (130 * d).toInt(), min = 200) > 50)
        // the text starts at the preview's left edge (pending bug: preview left alignment)
        assertTrue(bright(b, (24 * d).toInt(), (20 * d).toInt(), (34 * d).toInt(), (130 * d).toInt()) > 0)
        assertTrue(bright(b, 0, 0, (23 * d).toInt(), b.height) == 0)
    }
}
