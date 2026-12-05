package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * N4: the plateau drawn in its forms on a phone-wide window (pictures in build/outputs/ui-screens for a look), and the
 * pixels where its parts should be.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PlateauShotTest {
    private val state = PlayerState(
        track = Track(TrackId("spotify:abc"), "Shooting Star", "Some Artist", durationMs = 214_000, liked = true),
        palette = Palette(0xFF101010.toInt(), listOf(0xFFE04050.toInt()), corners = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt(), 0xFF8040A0.toInt(), 0xFFE0A030.toInt())),
        playback = Playback(playing = false, positionMs = 61_000, durationMs = 214_000),
        shuffle = true, repeat = RepeatMode.ONE, bpm = 128f,
        output = OutputDevice.THIS_PHONE,
    )
    private val none = object : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
        override fun shuffle() {}; override fun repeat() {}; override fun like() {}; override fun add() {}; override fun more() {}
        override fun output() {}
    }

    private fun shot(name: String, compact: Float, sheet: Float, dark: Boolean = true): Pair<Bitmap, Float> {
        val w = 395f
        val h = PlateauRows.height(compact, sheet)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF202838))) {
                Plateau(state, LBox(8f, 8f, 8f + w, 8f + h), compact, sheet, PlateauRows.Form(), OutputLabel("Galaxy Buds3 Pro", Glyph.EARBUDS), none, "Lyric line here", dark)
            }
        }
        ShadowLooper.idleMainLooper()
        val v: View = act.window.decorView
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap(((w + 16) * d).toInt(), ((h + 16) * d).toInt(), Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/outputs/ui-screens").apply { mkdirs() }
        File(dir, "n4_plateau_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp to d
    }

    private fun bright(b: Bitmap, d: Float, part: LBox, dx: Float = 8f, dy: Float = 8f): Int {
        var n = 0
        for (y in ((part.t + dy) * d).toInt() until ((part.b + dy) * d).toInt()) for (x in ((part.l + dx) * d).toInt() until ((part.r + dx) * d).toInt()) {
            if (x !in 0 until b.width || y !in 0 until b.height) continue
            val c = b.getPixel(x, y)
            if ((c shr 16 and 255) > 220 && (c shr 8 and 255) > 220 && (c and 255) > 220) n++
        }
        return n
    }

    @Test fun outputPicker() {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val buds = com.oneuibook.siren.next.output.Outputs.Route(7, "Galaxy Buds3 Pro", OutputDevice.Kind.BLUETOOTH)
        val rows = com.oneuibook.siren.next.output.Outputs.rows(OutputDevice.THIS_PHONE, listOf(buds), buds,
            listOf(com.oneuibook.siren.next.spotify.Device("pc", "DESKTOP-1", "Computer"), com.oneuibook.siren.next.spotify.Device("tv", "Living room TV", "TV")), "me")
        act.setContent { Box(Modifier.fillMaxSize().background(Color(0xFF202838))) { OutputPicker(rows, {}, {}, dark = true) } }
        ShadowLooper.idleMainLooper()
        val v = act.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File("build/outputs/ui-screens").apply { mkdirs() }.let { File(it, "n4_output_picker.png") }.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(bmp.width > 0)
    }

    @Test fun lightTheme() {
        val (b, d) = shot("full_light", 0f, 0f, dark = false)
        val rows = PlateauRows.of(395f, 0f, 0f)
        // ink on a light face: the play button's middle is dark, its surroundings light
        val p = rows[Part.PLAY].box
        val c = b.getPixel(((p.cx + 8f - 3f) * d).toInt(), ((p.cy + 8f) * d).toInt())
        assertTrue("ink", (c shr 16 and 255) < 80)
    }

    @Test fun formsDrawTheirParts() {
        for ((name, cs) in listOf("full" to (0f to 0f), "compact" to (1f to 0f), "raised" to (0f to 1f), "half_compact" to (0.5f to 0f))) {
            val (b, d) = shot(name, cs.first, cs.second)
            val rows = PlateauRows.of(395f, cs.first, cs.second)
            // the play glyph is white where the play button is
            assertTrue("$name play", bright(b, d, rows[Part.PLAY].box) > 20)
            if (rows[Part.TITLE].alpha > 0.9f) assertTrue("$name title", bright(b, d, rows[Part.TITLE].box) > 20)
            // the face is not the backdrop: the glow tints it
            val mid = b.getPixel(b.width / 2, (b.height * 0.5f).toInt())
            assertTrue("$name face", mid != 0xFF202838.toInt())
        }
    }
}
