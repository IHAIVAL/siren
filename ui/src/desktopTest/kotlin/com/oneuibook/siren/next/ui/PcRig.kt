package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composable
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.art.MyMotionStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricOffsets
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.spotify.UpNext
import com.oneuibook.siren.next.state.PlayerStore
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.Executors

/** The phone's own app in a PC window, with made-up songs and pages: what [PcScreensTest] and the tests of the player's way stand on. */
abstract class PcRig {
    init { java.util.Locale.setDefault(java.util.Locale.KOREA) }
    protected val fx = Fixtures("pc").apply { library() }
    private val io = Executors.newFixedThreadPool(4) { r -> Thread(r).apply { isDaemon = true } }

    protected val app: SirenApp = object : SirenApp(kotlin.io.path.createTempDirectory("siren-pc").toFile()) {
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

    protected val none: PlateauActions = object : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
        override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}; override fun output() {}
    }
    protected val pages: BrowseActions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    /**
     * On the window's thread, where the PC app's screens live: Compose puts its list of where things are in order there of
     * its own accord, and a scene drawn or closed on another thread meanwhile missed one ("not found in RectList").
     */
    protected fun <T> onWindow(f: () -> T): T {
        var r: Result<T>? = null
        EventQueue.invokeAndWait { r = runCatching(f) }
        return r!!.getOrThrow()
    }

    private companion object {
        val WORDS = Lyrics(listOf(1_000L to "불을 켜고 밤을 건너", 58_000L to "Shine on me tonight", 63_000L to "별빛 아래 우리 둘이", 68_000L to "Never let it go").map { (ms, s) -> Line(ms, text = s) }, synced = true)
    }
}
