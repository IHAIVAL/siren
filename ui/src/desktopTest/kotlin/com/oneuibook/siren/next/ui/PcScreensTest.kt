package com.oneuibook.siren.next.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.Pages
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jetbrains.skiko.MainUIDispatcher
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The phone's own player and pages, whole, in a PC window of a tablet's size (layout 1): a change that breaks them there
 * fails here. Pictures in build/outputs/pc-screens.
 */
class PcScreensTest : PcRig() {
    private fun shot(name: String, w: Int, h: Int, tab: Tab = Tab.HOME, lyrics: Float = 0f, expand: Float = 0f): org.jetbrains.skia.Bitmap {
        val t = Track(TrackId("spotify:t1"), "Supernova Love", "IVE", album = "Album", durationMs = 201_000, artUrl = "https://i.scdn.co/image/al_t1")
        val next = listOf("t2" to "밤양갱", "t3" to "アイドル").map { (id, n) -> Track(TrackId("spotify:$id"), n, "비비", durationMs = 180_000, artUrl = "https://i.scdn.co/image/al_$id") }
        app.store.update { it.copy(track = t, upNext = next, playback = Playback(playing = false, positionMs = 61_000, durationMs = 201_000)) }
        app.art.follow(app.store.value); app.lyrics.follow(app.store.value)
        app.browse.select(tab)
        val m = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = true)
        runBlocking { m.lyrics.snapTo(lyrics); m.expand.snapTo(expand) }
        val win = WindowSpec(w.toFloat(), h.toFloat(), displayLong = w.toFloat(), displayShort = h.toFloat(), statusBar = false)
        val d = 1f
        val scene = onWindow { ImageComposeScene((w * d).toInt(), (h * d).toInt(), Density(d), coroutineContext = MainUIDispatcher) {
            CompositionLocalProvider(LocalContext provides app) {
                val folded = remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                    PlayerScreen(app, win, m, object : PlayerHost { override fun output() {} }, none) { mod, _ ->
                        Pages(app, mod, win, WindowKind.of(win), pages, true, folded, { false }, {}, {}, null) {}
                    }
                }
            }
        } }
        try {
            // (covers, lists and lyric lines are made on other threads and come in as they are ready)
            var ns = 0L
            repeat(14) { onWindow { scene.render(ns) }; ns += 100_000_000L; Thread.sleep(60) }
            val img = onWindow { scene.render(ns) }
            File("build/outputs/pc-screens").apply { mkdirs() }.resolve("$name.png").writeBytes(img.encodeToData()!!.bytes)
            return org.jetbrains.skia.Bitmap().apply { allocPixels(img.imageInfo); img.readPixels(this) }
        } finally { onWindow { scene.close() } }
    }

    /** Many different colours: a page and a cover, not an empty pane. */
    private fun colours(b: org.jetbrains.skia.Bitmap): Int =
        (0 until b.height step 9).flatMap { y -> (0 until b.width step 9).map { x -> b.getColor(x, y) } }.toSet().size

    @Test fun homeBesideThePlayer() = assertTrue(colours(shot("home", 1280, 720)) > 200)
    @Test fun libraryBesideTheLyrics() = assertTrue(colours(shot("library_lyrics", 1280, 720, Tab.LIBRARY, lyrics = 1f)) > 200)
    @Test fun searchPage() = assertTrue(colours(shot("search", 1280, 720, Tab.SEARCH)) > 200)
    @Test fun playerOverTheWholeWindow() = assertTrue(colours(shot("player_full", 1280, 720, expand = 1f)) > 200)
}
