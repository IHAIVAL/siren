package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.AppShell
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * N8: the whole app — browse pages, bottom bar, player — on a phone and a split, and the bottom bar folded (pending bug
 * 8: the music pill as tall as the home and search buttons). Pictures in build/outputs/ui-screens/n8_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppShellShotTest {
    @Before fun pace() = Frames.pace()

    private fun playing(app: SirenApp) = app.store.update {
        it.copy(track = Track(TrackId("spotify:n8"), "A Rather Long Song Title That Goes On", "Some Artist", "An Album", 214_000),
            playback = Playback(playing = false, positionMs = 61_000, durationMs = 214_000),
            // a Connect speaker: no media session of our own (Robolectric cannot bind the session service)
            output = OutputDevice("tv", "Living room TV", OutputDevice.Kind.CONNECT))
    }

    private fun save(act: ComponentActivity, name: String, w: Float, h: Float): Bitmap {
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(bmp))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "n8_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun lit(b: Bitmap): Int {
        var n = 0
        for (y in 0 until b.height step 16) for (x in 0 until b.width step 16) { val c = b.getPixel(x, y); if ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255) > 200) n++ }
        return n
    }

    @Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
    @Test fun phone() {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true } // (2.5.0 round C1: a Connect device keeps the session now; Robolectric has no service to bind)
        playing(app)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { AppShell(app) }
        Frames.run(800)
        assertTrue(lit(save(act, "phone", 411f, 891f)) > 20)
    }

    @Config(sdk = [35], qualifiers = "w411dp-h300dp-xhdpi")
    @Test fun barFolded() {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true } // (2.5.0 round C1: a Connect device keeps the session now; Robolectric has no service to bind)
        playing(app)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF303040))) {
                BottomBar(app, app.browse, 411f, 300f, fold = rememberBarFold(true), bottomInset = 24f, tablet = false, onOpenPlayer = {}, modifier = Modifier.fillMaxSize())
            }
        }
        Frames.run(800)
        val b = save(act, "bar_folded", 411f, 300f)
        // the home button's column and the music pill's column: the same top and bottom (pending bug 8)
        val d = act.resources.displayMetrics.density
        fun span(xDp: Float): Pair<Int, Int> {
            val x = (xDp * d).toInt()
            val rows = (0 until b.height).filter { y -> val c = b.getPixel(x, y); (c and 0xFFFFFF) != 0x303040 }
            return (rows.minOrNull() ?: -1) to (rows.maxOrNull() ?: -1)
        }
        val button = span(10f + 24f)
        val pill = span(205f)
        assertTrue("button $button pill $pill", kotlin.math.abs(button.first - pill.first) <= 2 && kotlin.math.abs(button.second - pill.second) <= 2)
    }

    @Config(sdk = [35], qualifiers = "w823dp-h707dp-xhdpi")
    @Test fun foldUltraSplit() {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true } // (2.5.0 round C1: a Connect device keeps the session now; Robolectric has no service to bind)
        playing(app)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { AppShell(app) }
        Frames.run(1200)
        assertTrue(lit(save(act, "fold_ultra_split", 823f, 707f)) > 20)
    }
}
