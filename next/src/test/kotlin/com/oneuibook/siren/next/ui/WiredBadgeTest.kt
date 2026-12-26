package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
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
 * The capsule "유선 무손실" after the player's quality line (docs/WIRED_LOSSLESS_PLAN.md 13.3), drawn by the app's own
 * player. When it may be shown is WiredLosslessTest's. Pictures: build/outputs/ui-screens/wired_badge_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WiredBadgeTest {
    @Before fun pace() { Frames.pace(); Frames.fresh() }
    @After fun end() { QualityBadge.wired = false }

    private val out = File("build/outputs/ui-screens").apply { mkdirs() }
    private val cover: ByteArray by lazy {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        Canvas(b).drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 300f, 300f, 0xFF8A6D4B.toInt(), 0xFF3E5C76.toInt(), android.graphics.Shader.TileMode.CLAMP) })
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    /** The player open at [w] x [h] dp; answers what the quality line is called. */
    private fun player(name: String, w: Float, h: Float, density: Float, quality: Quality, to: OutputDevice = OutputDevice("usb", "USB DAC", OutputDevice.Kind.USB)): List<String> {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val dir = File(app.cacheDir, "wired_badge").apply { deleteRecursively(); mkdirs() }
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { cover }
        // (no lyrics: nothing is looked up on the network for a picture)
        app.lyrics = com.oneuibook.siren.next.lyrics.LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> null })
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val track = Track(TrackId.of(Source.LOCAL, "wired_badge"), "Strobo", "Sample Artist", "Sample Album", 242_000, artUrl = "https://example.invalid/wired-cover.png")
        app.store.update {
            it.copy(track = track, playback = Playback(playing = true, positionMs = 61_000, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = 242_000),
                context = PlayContext(ContextKind.ALBUM, "Sample Album", count = 11), fileQuality = quality, output = to)
        }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while (app.art.ready.value[track.id] == null && System.currentTimeMillis() < until) Thread.sleep(20)
        app.art.ready.value[track.id]?.let { a -> app.store.update { it.copy(palette = a.palette) } }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val m = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = true)
        runBlocking { m.lyrics.snapTo(0f); m.expand.snapTo(0f) }
        act.setContent {
            PlayerScreen(app, WindowSpec(w, h, Insets(top = 30f, bottom = 16f), density = density), m, object : PlayerHost { override fun output() {} }, NoActions) { mod, _ ->
                Box(mod.background(Color(0xFF101012)))
            }
        }
        Frames.run(600)
        // (the app's own look at what plays put it out: nothing was measured here)
        QualityBadge.wired = true
        Frames.work(20)
        Frames.run(1500)
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(bmp))
        File(out, "wired_badge_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val said = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        act.finish()
        return said
    }

    private val cd = Quality("FLAC", 0, 16, 44.1f)
    private val badge get() = RuntimeEnvironment.getApplication().getString(R.string.wired_lossless)

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun onTheCoverScreen() { val t = player("cover", 391f, 960f, 2.5f, cd); assertTrue("$t", t.any { it.endsWith(", $badge") }) }

    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun unfolded() { val t = player("fold", 750f, 872f, 2.5f, Quality("FLAC", 0, 24, 96f)); assertTrue("$t", t.any { it.endsWith(", $badge") }) }

    @Config(sdk = [35], qualifiers = "en-w391dp-h960dp-400dpi")
    @Test fun inEnglish() { val t = player("en", 391f, 960f, 2.5f, Quality("FLAC", 0, 24, 192f)); assertTrue("$t", t.any { it.endsWith(", $badge") }) }

    /** The remote of another device: what that one's output does is not known here. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun neverOnARemote() { val t = player("remote", 391f, 960f, 2.5f, cd, OutputDevice("tab", "Tab S10+", OutputDevice.Kind.SIREN)); assertFalse("$t", t.any { badge in it }) }
}
