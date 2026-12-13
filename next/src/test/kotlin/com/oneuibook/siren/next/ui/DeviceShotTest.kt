package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors

/**
 * N7 (§3.5): the player on every device the user tests on, upright and on its side, with a real cover, mirror and
 * lyrics, in its states (player, lyrics, queue up; splits also full window). Pictures in
 * build/outputs/ui-screens/n7_<device>_<state>.png for a look; the test fails when a state draws nothing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeviceShotTest {
    @Before fun pace() = Frames.pace()

    private val song = Lyrics(listOf(
        Line(0, 0, "作词 : Someone"),
        Line(8000, 11000, "夜に駆ける 君の声が", trans = "밤을 달리는 너의 목소리가", pron = "요루니 카케루"),
        Line(12000, 15000, "Second line of the song that is long enough to wrap onto two lines", trans = "두 줄로 넘어가는 긴 두 번째 줄"),
        Line(16000, 19000, "Third line"),
        Line(20000, 23000, "Fourth line", trans = "넷째 줄"),
        Line(24000, 27000, "Fifth line"),
    ), synced = true)
    private val track = Track(TrackId("spotify:n7"), "Shooting Star", "Some Artist", "An Album", 214_000, artUrl = "https://example.invalid/n7-cover.png")

    /** A cover with colour in every corner and a shape in the middle, so the mirror and glow show. */
    private fun cover(): ByteArray {
        val b = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawRect(0f, 0f, 640f, 640f, Paint().apply { shader = LinearGradient(0f, 0f, 640f, 640f, 0xFFE04060.toInt(), 0xFF3050C0.toInt(), Shader.TileMode.CLAMP) })
        c.drawRect(12f, 12f, 628f, 628f, Paint().apply { style = Paint.Style.STROKE; strokeWidth = 24f; color = 0xFFFFFFFF.toInt() })
        c.drawCircle(320f, 300f, 170f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(300f, 260f, 190f, 0xFFFFE0A0.toInt(), 0xFFE08030.toInt(), Shader.TileMode.CLAMP) })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun prepare(): SirenApp {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true } // (2.5.0 round C1: a Connect device keeps the session now; Robolectric has no service to bind)
        val bytes = cover()
        val dir = File(app.cacheDir, "n7").apply { deleteRecursively(); mkdirs() }
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { bytes }
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> song })
        app.store.update {
            it.copy(track = track, playback = Playback(playing = false, positionMs = 12_600, durationMs = 214_000),
                upNext = listOf(Track(TrackId("spotify:n7b"), "Next One", "Other Artist")),
                // a Connect speaker: no media session of our own (Robolectric cannot bind the session service)
                output = OutputDevice("tv", "Living room TV", OutputDevice.Kind.CONNECT))
        }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while ((app.art.ready.value[track.id] == null || app.lyrics.lyrics.value[track.id] !is LyricsFor.Found) && System.currentTimeMillis() < until) Thread.sleep(20)
        val art = app.art.ready.value[track.id]
        assertTrue("art made", art != null)
        app.store.update { it.copy(palette = art!!.palette) }
        return app
    }

    private data class State(val name: String, val lyrics: Float = 0f, val sheet: Float = 0f, val expand: Float = 0f)

    private fun device(name: String, w: Float, h: Float, split: Boolean) {
        val app = prepare()
        val states = listOf(State("player"), State("lyrics", lyrics = 1f)) +
            (if (split) listOf(State("full", expand = 1f), State("full_lyrics", lyrics = 1f, expand = 1f)) else if (w > h) emptyList() else listOf(State("queue", sheet = 1f)))
        for (st in states) {
            val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            // the progress is set before the first composition (a write from the test thread later is not seen)
            val m = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = true)
            runBlocking { m.lyrics.snapTo(st.lyrics); m.sheet.snapTo(st.sheet); m.expand.snapTo(st.expand) }
            act.setContent {
                PlayerScreen(app, WindowSpec(w, h, Insets(top = 24f, bottom = if (w > h) 0f else 24f)), m, object : PlayerHost { override fun output() {} }, NoActions) { mod, _ ->
                    Box(mod.background(Color(0xFF181818)))
                }
            }
            Frames.run(600)
            val d = act.resources.displayMetrics.density
            val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
            act.window.decorView.draw(Canvas(bmp))
            val out = File(File("build/outputs/ui-screens").apply { mkdirs() }, "n7_${name}_${st.name}.png")
            out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            var lit = 0
            for (y in 0 until bmp.height step 16) for (x in 0 until bmp.width step 16) { val c = bmp.getPixel(x, y); if ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255) > 120) lit++ }
            assertTrue("$name ${st.name} draws something", lit > 20)
            act.finish()
        }
    }

    @Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi") @Test fun phone() = device("phone", 411f, 891f, false)
    @Config(sdk = [35], qualifiers = "w891dp-h411dp-xhdpi") @Test fun phoneSide() = device("phone_side", 891f, 411f, false)
    @Config(sdk = [35], qualifiers = "w369dp-h905dp-xhdpi") @Test fun foldUltraCover() = device("fold_ultra_cover", 369f, 905f, false)
    @Config(sdk = [35], qualifiers = "w905dp-h369dp-xhdpi") @Test fun foldUltraCoverSide() = device("fold_ultra_cover_side", 905f, 369f, false)
    @Config(sdk = [35], qualifiers = "w707dp-h823dp-xhdpi") @Test fun foldUltraInner() = device("fold_ultra_inner", 707f, 823f, true)
    @Config(sdk = [35], qualifiers = "w823dp-h707dp-xhdpi") @Test fun foldUltraInnerSide() = device("fold_ultra_inner_side", 823f, 707f, true)
    @Config(sdk = [35], qualifiers = "w475dp-h751dp-xhdpi") @Test fun wideFoldCover() = device("wide_fold_cover", 475f, 751f, false)
    @Config(sdk = [35], qualifiers = "w751dp-h475dp-xhdpi") @Test fun wideFoldCoverSide() = device("wide_fold_cover_side", 751f, 475f, false)
    @Config(sdk = [35], qualifiers = "w704dp-h933dp-xhdpi") @Test fun wideFoldInner() = device("wide_fold_inner", 704f, 933f, true)
    @Config(sdk = [35], qualifiers = "w933dp-h704dp-xhdpi") @Test fun wideFoldInnerSide() = device("wide_fold_inner_side", 933f, 704f, true)
    @Config(sdk = [35], qualifiers = "w876dp-h1400dp-mdpi") @Test fun tablet() = device("tablet", 876f, 1400f, true)
    @Config(sdk = [35], qualifiers = "w1400dp-h876dp-mdpi") @Test fun tabletSide() = device("tablet_side", 1400f, 876f, true)
}

object NoActions : PlateauActions {
    override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
    override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}
    override fun output() {}
}
