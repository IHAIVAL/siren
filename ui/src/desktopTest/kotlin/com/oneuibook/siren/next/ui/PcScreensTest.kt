package com.oneuibook.siren.next.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.Pages
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.art.MyMotionStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricOffsets
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.spotify.UpNext
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jetbrains.skiko.MainUIDispatcher
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.Executors

/**
 * The phone's own player and pages, whole, in a PC window of a tablet's size (layout 1): a change that breaks them there
 * fails here. Pictures in build/outputs/pc-screens.
 */
class PcScreensTest {
    init { java.util.Locale.setDefault(java.util.Locale.KOREA) }
    private val fx = Fixtures("pc").apply { library() }
    private val io = Executors.newFixedThreadPool(4) { r -> Thread(r).apply { isDaemon = true } }

    private val app = object : SirenApp(kotlin.io.path.createTempDirectory("siren-pc").toFile()) {
        @Composable override fun output() = OutputLabel("이 PC", Glyph.SPEAKER)
        override fun playFromQueue(i: Int) {}
        override fun toggleSing() {}
    }.also { a ->
        val prefs = fx.prefs
        a.store = PlayerStore()
        a.local = com.oneuibook.siren.next.local.LocalPlayback()
        val art = { name: String -> TrackArtStore(File(a.cacheDir, name), io, fetch = { Fixtures.fakeImage(it) }) }
        a.art = art("art"); a.motionArt = art("motion-art")
        a.canvas = CanvasStore(File(a.cacheDir, "canvas"), io, { null }, { CanvasStore.Mode.OFF }, { false })
        a.motion = MotionStore(File(a.cacheDir, "motion"), io, { MotionStore.Look(null) }, { MotionStore.Look(null) }, asking = { false })
        a.myMotion = MyMotionStore(File(a.filesDir, "my-motion"), File(a.filesDir, "my-covers"), File(a.filesDir, "my.json"), io)
        a.lyricOffsets = LyricOffsets(prefs)
        a.lyrics = LyricsStore(File(a.cacheDir, "lyrics"), io, { _, _ -> WORDS })
        a.browse = fx.model
        a.upNext = UpNext(a.store, { org.json.JSONObject() }, { _, _, _ -> null }, { null }, { it() }, { _, _ -> }, { 0L })
        Images.dir = File(a.cacheDir, "img"); Images.fetch = Fixtures::fakeImage
    }

    private val none = object : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
        override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}; override fun output() {}
    }
    private val pages = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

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

    /**
     * On the window's thread, where the PC app's screens live: Compose puts its list of where things are in order there of
     * its own accord, and a scene drawn or closed on another thread meanwhile missed one ("not found in RectList").
     */
    private fun <T> onWindow(f: () -> T): T {
        var r: Result<T>? = null
        EventQueue.invokeAndWait { r = runCatching(f) }
        return r!!.getOrThrow()
    }

    /** Many different colours: a page and a cover, not an empty pane. */
    private fun colours(b: org.jetbrains.skia.Bitmap): Int =
        (0 until b.height step 9).flatMap { y -> (0 until b.width step 9).map { x -> b.getColor(x, y) } }.toSet().size

    @Test fun homeBesideThePlayer() = assertTrue(colours(shot("home", 1280, 720)) > 200)
    @Test fun libraryBesideTheLyrics() = assertTrue(colours(shot("library_lyrics", 1280, 720, Tab.LIBRARY, lyrics = 1f)) > 200)
    @Test fun searchPage() = assertTrue(colours(shot("search", 1280, 720, Tab.SEARCH)) > 200)
    @Test fun playerOverTheWholeWindow() = assertTrue(colours(shot("player_full", 1280, 720, expand = 1f)) > 200)

    private companion object {
        val WORDS = Lyrics(listOf(1_000L to "불을 켜고 밤을 건너", 58_000L to "Shine on me tonight", 63_000L to "별빛 아래 우리 둘이", 68_000L to "Never let it go").map { (ms, s) -> Line(ms, text = s) }, synced = true)
    }
}
