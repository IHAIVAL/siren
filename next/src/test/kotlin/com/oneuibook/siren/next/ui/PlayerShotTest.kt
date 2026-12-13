package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
 * N6: the whole player screen composed from the layout (phone, 폴드 울트라 inner split), closed lyrics and open lyrics,
 * so a change that breaks the composition fails here. Pictures in build/outputs/ui-screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerShotTest {
    @Before fun pace() = Frames.pace()

    private val host = object : PlayerHost { override fun output() {} }
    private val none = object : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
        override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}
        override fun output() {}
    }

    private fun shot(name: String, wDp: Float, hDp: Float, lyrics: Float, expand: Float = 0f): Bitmap {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true } // (2.5.0 round C1: a Connect device keeps the session now; Robolectric has no service to bind)
        app.store.update {
            it.copy(track = Track(TrackId("spotify:abc"), "Shooting Star", "Some Artist", durationMs = 214_000),
                playback = Playback(playing = false, positionMs = 61_000, durationMs = 214_000),
                // a Connect speaker: no media session of our own (Robolectric cannot bind the session service)
                output = OutputDevice("tv", "Living room TV", OutputDevice.Kind.CONNECT))
        }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        // the progress is set before the first composition (a write from the test thread later is not seen)
        val m = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = true)
        runBlocking { m.lyrics.snapTo(lyrics); m.expand.snapTo(expand) }
        act.setContent {
            PlayerScreen(app, WindowSpec(wDp, hDp, Insets(top = 24f, bottom = 24f)), m, host, none) { mod, _ ->
                Box(mod.background(Color(0xFF181818)))
            }
        }
        Frames.run()
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((wDp * d).toInt(), (hDp * d).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(bmp))
        val dir = File("build/outputs/ui-screens").apply { mkdirs() }
        File(dir, "n6_player_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun drawn(b: Bitmap): Boolean {
        var n = 0
        for (y in 0 until b.height step 8) for (x in 0 until b.width step 8) if (b.getPixel(x, y) ushr 24 != 0) n++
        return n > 0
    }

    @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun phone() {
        assertTrue(drawn(shot("phone", 411f, 891f, 0f)))
        assertTrue(drawn(shot("phone_lyrics", 411f, 891f, 1f)))
    }

    @Config(sdk = [35], qualifiers = "w707dp-h823dp-xhdpi")
    @Test fun foldUltraInnerSplit() {
        assertTrue(drawn(shot("fold_ultra_split", 707f, 823f, 0f)))
        assertTrue(drawn(shot("fold_ultra_split_lyrics_half_expanded", 707f, 823f, 1f, 0.5f)))
    }
}
