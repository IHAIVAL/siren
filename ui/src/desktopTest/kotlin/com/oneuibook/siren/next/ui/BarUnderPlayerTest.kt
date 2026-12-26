package com.oneuibook.siren.next.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.look.glassSource
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import dev.chrisbanes.haze.HazeLogger
import dev.chrisbanes.haze.HazeState
import org.jetbrains.skiko.MainUIDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 3.17.1 (the user's sample of 3.17.0's main thread, docs/PLAYER_STUTTER_PLAN.md §10, T3): the bottom bar was drawn anew on every
 * step of the player's way (10 % of the main thread, every word measured and every icon made again), and its glasses looked
 * again at what lies behind them though nobody saw them (12 % with the strip's). The bar now goes down as the picture it is,
 * and a glass out of sight does nothing.
 */
class BarUnderPlayerTest {
    private val w = 391; private val h = 960
    /** How far the player is out, and by it how far the tabs are down and whether the music bar is under it. */
    private var open by mutableFloatStateOf(0f)
    private var covered by mutableStateOf(false)
    private val fx = Fixtures("bar").apply { library() }
    private val io = Executors.newFixedThreadPool(2) { r -> Thread(r).apply { isDaemon = true } }
    private val app = object : com.oneuibook.siren.next.SirenApp(kotlin.io.path.createTempDirectory("siren-bar").toFile()) {
        @androidx.compose.runtime.Composable override fun output() = OutputLabel("이 PC", Glyph.SPEAKER)
        override fun playFromQueue(i: Int) {}
        override fun toggleSing() {}
    }.also { a ->
        a.store = PlayerStore()
        a.art = com.oneuibook.siren.next.art.TrackArtStore(java.io.File(a.cacheDir, "art"), io, fetch = { Fixtures.fakeImage(it) })
        a.browse = fx.model
        a.store.update { it.copy(track = Track(TrackId("spotify:t1"), "Supernova Love", "IVE", durationMs = 201_000), playback = Playback(playing = false, positionMs = 61_000, durationMs = 201_000)) }
    }

    private fun <T> onWindow(f: () -> T): T {
        var r: Result<T>? = null
        EventQueue.invokeAndWait { r = runCatching(f) }
        return r!!.getOrThrow()
    }
    private val scene = onWindow { ImageComposeScene(w, h, Density(1f), coroutineContext = MainUIDispatcher) {
        CompositionLocalProvider(LocalContext provides app) {
            val back = remember { HazeState() }
            val fold = remember { mutableFloatStateOf(0f) }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                // (the pages, one colour, a little smaller with each step: the glass has something that moves behind it)
                Box(Modifier.fillMaxSize().glassSource(back).background(Color(0xFF305070))) {
                    Box(Modifier.fillMaxSize().graphicsLayer { scaleX = 1f - 0.08f * open; scaleY = scaleX }.background(Color(0xFF305070)))
                }
                BottomBar(app, app.browse, w.toFloat(), h.toFloat(), fold, 0f, tablet = false, onOpenPlayer = {}, backdrop = back,
                    miniCovered = { covered }, sink = { (open / 0.35f).coerceIn(0f, 1f) })
            }
        }
    } }
    private var ns = 0L
    private fun step(): org.jetbrains.skia.Bitmap = onWindow {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        ns += 8_000_000L
        val img = scene.render(ns)
        org.jetbrains.skia.Bitmap().apply { allocPixels(img.imageInfo); img.readPixels(this) }
    }
    /** What the glass library says it did while [f] ran: [what] of it. */
    private fun glass(what: String, f: () -> Unit): Int {
        val was = System.out; val said = ByteArrayOutputStream()
        System.setOut(PrintStream(said, true)); HazeLogger.enabled = true
        try { f() } finally { HazeLogger.enabled = false; System.setOut(was) }
        return said.toString().split(what).size - 1
    }

    @Test fun itGoesDownAsAPictureAndItsGlassRestsOutOfSight() {
        try {
            repeat(12) { step(); Thread.sleep(30); ns += 90_000_000L }
            val rest = step()
            val pill = Dock.drawn!!.pill; val mini = Dock.drawn!!.mini!!
            assertTrue("the glass is looked at here at all", glass("start draw()") { open = 0.01f; step() } > 0)
            open = 0f; step(); step()

            // out of its bar: the music bar is under the player, the tabs go down, and nothing of the two is drawn anew
            covered = true
            val drawn = Composed.barsDrawn
            for (i in 1..14) { open = i * 0.02f; step() }
            // (36 px down: a whole number of them, so that the two pictures lie on each other)
            val gone = 36
            open = 0.35f * gone / (h - pill.t)
            val low = step()
            assertEquals("the bar drawn on its way down", 0, Composed.barsDrawn - drawn)
            var off = 0; var n = 0
            for (y in pill.t.roundToInt() + 6 until h - gone - 1) for (x in pill.l.roundToInt() + 8 until pill.r.roundToInt() - 8) {
                val a = rest.getColor(x, y); val b = low.getColor(x, y + gone)
                off += listOf(16, 8, 0).sumOf { abs((a shr it and 255) - (b shr it and 255)) }; n++
            }
            assertTrue("the tabs as they were, ${gone} px lower: ${off / (3f * n)} apart", off / (3f * n) < 0.5f)
            assertTrue("the music bar is not seen", low.getColor(mini.cx.roundToInt(), mini.t.roundToInt() + 6).let { c -> abs((c shr 16 and 255) - 0x30) < 3 })

            // and once out of the window its glass does nothing either, while the pages behind go on
            open = 0.4f; step(); step()
            val busy = glass("HazeEffect") { for (i in 1..20) { open = 0.4f + i * 0.02f; step() } }
            assertEquals("a glass out of sight was looked at", 0, busy)
            assertEquals("the bar drawn under the player", 0, Composed.barsDrawn - drawn)

            // back again: as it was, to the pixel
            open = 0f; covered = false; step(); val again = step()
            for (y in 0 until h) for (x in 0 until w) assertEquals("($x, $y)", rest.getColor(x, y), again.getColor(x, y))
        } finally { onWindow { scene.close() } }
    }
}
