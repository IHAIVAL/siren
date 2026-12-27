package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Progress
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
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * 3.8.0 (user 12-22 "가운데 분할선이 걍 직선이네. 라운딩이 없어"): on the real player screen both panes are cut by the band's
 * corners, at the head and the foot, at rest and with the handle on its way; the full window has none.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SplitCornersShotTest {
    private val track = Track(TrackId("spotify:corner"), "Corner", "Artist", "Album", 210_000, artUrl = "https://example.invalid/corner.png")

    @Before fun pace() = Frames.pace()

    private fun light(c: Int) = ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3f

    private fun shot(w: Float, h: Float, expand: Float, lyrics: Float, corner: Float = 0f): Bitmap {
        // (each picture has its own screen: what the one before left waiting on Compose's dispatcher holds this one's state
        // back. tabletSide's second picture so missed the player widening for its lyrics, except now and then in a full run)
        Frames.fresh()
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val dir = File(app.cacheDir, "corner").apply { deleteRecursively(); mkdirs() }
        val cover = java.io.ByteArrayOutputStream().also {
            Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFE0B0D0.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { cover }
        app.store.update { it.copy(track = track, playback = Playback(playing = false, positionMs = 12_000, durationMs = 210_000)) }
        app.art.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while (app.art.ready.value[track.id] == null && System.currentTimeMillis() < until) Thread.sleep(20)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val m = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = true)
        runBlocking { m.expand.snapTo(expand); m.lyrics.snapTo(lyrics) }
        val win = WindowSpec(w, h, INSETS, corner = corner)
        act.setContent {
            PlayerScreen(app, win, m, object : PlayerHost { override fun output() {} }, NoActions) { mod, _ -> Box(mod.background(Color(0xFFD8C8F0))) }
        }
        Frames.run(600)
        val d = act.resources.displayMetrics.density
        val b = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(b))
        act.finish()
        return b
    }

    private fun check(w: Float, h: Float, d: Float, expand: Float, lyrics: Float = 0f, corner: Float = 0f) {
        val win = WindowSpec(w, h, INSETS, corner = corner)
        // (the tablet's player beside the pages goes from its own place to two thirds for its lyrics, item 27)
        val kind = WindowKind.of(win)
        val share = SplitShare.snaps(kind, win, panel = lyrics > 0.5f).ifEmpty { null }?.get(if (lyrics > 0.5f) 1 else 0) ?: SplitShare.default(kind, win)
        val lay = Layout.compute(win, Progress(open = 1f, expand = expand, lyrics = lyrics), share)
        val b = shot(w, h, expand, lyrics, corner)
        val r = lay.bandR
        // (a point [k] of the way from the corner to the arc's middle and past it: the arc is at 0.293 of the radius)
        for ((side, x, dir) in listOf(Triple("pages", lay.band!!.l, -1), Triple("player", lay.pane.l, 1))) for (end in listOf("head", "foot")) {
            fun at(k: Float): Float {
                val px = kotlin.math.floor((x * d).roundToInt() + dir * (r * k * d + 0.5f)).toInt().coerceIn(0, b.width - 1)
                val off = r * k * d + 0.5f
                val py = kotlin.math.floor(if (end == "head") off else b.height - off).toInt().coerceIn(0, b.height - 1)
                return light(b.getPixel(px, py))
            }
            val what = "$w x $h, corner $corner, expand $expand, lyrics $lyrics, $side $end"
            if (r > 4f) for (k in listOf(0.08f, 0.2f)) assertTrue("$what: black in the corner, ${at(k)}", at(k) < 3f)
            assertTrue("$what: the pane inside the arc, ${at(0.42f)}", at(0.42f) > 12f)
        }
    }

    @Config(sdk = [35], qualifiers = "w750dp-h872dp-xhdpi") @Test fun foldUltra() {
        check(750f, 872f, 2f, 0f); check(750f, 872f, 2f, 0f, lyrics = 1f); check(750f, 872f, 2f, 0.5f)
    }
    /** The device's own screen corners (user 12-22 22:29 KST "지금 20dp는 폰이랑 엄청 다름"). */
    @Config(sdk = [35], qualifiers = "w750dp-h872dp-xhdpi") @Test fun theScreensOwnRadius() {
        check(750f, 872f, 2f, 0f, corner = 40f)
        // (a screen of small corners: past them the pane shows, where 20dp ones would be black)
        val b = shot(750f, 872f, 0f, 0f, corner = 8f)
        val x = Layout.compute(WindowSpec(750f, 872f, INSETS), Progress(open = 1f)).pane.l
        assertTrue("4dp in from the corner is the player's", light(b.getPixel(((x + 4f) * 2f).toInt(), 8)) > 12f)
    }
    @Config(sdk = [35], qualifiers = "w933dp-h704dp-xhdpi") @Test fun wideFoldSide() { check(933f, 704f, 2f, 0f); check(933f, 704f, 2f, 0.9f) }
    @Config(sdk = [35], qualifiers = "w1400dp-h876dp-mdpi") @Test fun tabletSide() { check(1400f, 876f, 1f, 0f); check(1400f, 876f, 1f, 0f, lyrics = 1f) }

    @Config(sdk = [35], qualifiers = "w750dp-h872dp-xhdpi") @Test fun noneInTheFullWindow() {
        val b = shot(750f, 872f, 1f, 0f)
        for (y in listOf(1, b.height - 2)) assertTrue("the window's own corner shows the player at $y", light(b.getPixel(1, y)) > 12f)
    }

    private companion object { val INSETS = Insets(top = 24f, bottom = 16f) }
}
