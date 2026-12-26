package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLineText
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * User 12-25, two recordings of the 폴드 울트라 split ↔ full, "전환시 가사 깜빡임": after each way the preview's sung row was gone
 * for a frame or two. The lyrics library's line alone here, given another width and another size, every frame drawn: it
 * stays until the same line laid out anew has its picture (T1 of LYRICS_FLICKER_BRIEF.md).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w600dp-h400dp-xhdpi")
class LyricsWayLineTest {
    @Before fun pace() { Frames.pace(); Frames.fresh() }

    private fun root(v: android.view.View): androidx.compose.ui.node.RootForTest? =
        if (v is androidx.compose.ui.node.RootForTest) v else (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }

    @Test fun theLineStaysWhileItIsLaidOutAnew() {
        val song = Lyrics(listOf(Line(0, 8000, "夜の向こうへ駆けていく僕らは")), synced = true)
        val line = LyricsAcc.convert(LyricsTimeline.shown(song, sing = false, preview = true)).lines.single() as KaraokeLine
        var wide by mutableStateOf(540f)
        var size by mutableStateOf(32f)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                KaraokeLineText(line, { 4000 }, Modifier.width(wide.dp), normalLineTextStyle = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Bold),
                    blendMode = BlendMode.SrcOver, showTranslation = false, showPhonetic = false)
            }
        }
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((600 * d).toInt(), (160 * d).toInt(), Bitmap.Config.ARGB_8888)
        val row = IntArray(bmp.width)
        /** One frame at 120 a second, and the letters' pixels in it. */
        fun frame(): Int {
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(8))
            root(act.window.decorView)?.measureAndLayoutForTest()
            Thread.sleep(2)
            bmp.eraseColor(0)
            act.window.decorView.draw(Canvas(bmp))
            var n = 0
            for (y in 0 until bmp.height step 2) { bmp.getPixels(row, 0, bmp.width, 0, y, bmp.width, 1); for (p in row) if (p and 0xFF > 60) n++ }
            return n
        }
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(8))
        var tries = 0
        while (frame() == 0 && tries++ < 400) Thread.sleep(5)
        repeat(20) { frame() }
        LyricsHooks.blanked.set(0)
        val said = StringBuilder()
        var gone = 0
        var before = frame()
        assertTrue("the line is drawn at first: $before", before > 200)
        fun turns(what: String, change: () -> Unit) {
            change()
            val seen = List(50) { frame() }
            val least = minOf(before, seen.last())
            val lost = seen.count { it < least / 2 }
            gone += lost
            said.append("\n$what: $before → ${seen.last()}, frames without it $lost: ${seen.joinToString(" ")}")
            before = seen.last()
        }
        for (w in listOf(500f, 300f, 540f)) turns("width $w") { wide = w }
        for (s in listOf(26f, 32f, 28f)) turns("size $s") { size = s }
        // (the end of a way: its last width, then the other end's size)
        turns("both") { wide = 330f; size = 26f }
        println("LyricsWayLineTest: gave way without a picture ${LyricsHooks.blanked.get()} times, frames without the line $gone$said")
        assertEquals("frames without the line:$said", 0, gone)
        assertEquals("gave way with no picture made:$said", 0L, LyricsHooks.blanked.get())
    }
}
