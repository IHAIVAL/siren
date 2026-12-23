package com.oneuibook.siren.next.desktop

import androidx.compose.ui.awt.ComposeWindow
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.ui.PlayerMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.Executors
import javax.imageio.ImageIO
import kotlin.system.exitProcess

/**
 * Through every page and panel once, with nobody looking (`--tour <folder>`): Java writes down which classes that takes, and
 * the build puts them ready-made beside the app (build.gradle.kts, `classArchive`), so the user's window and pages do not wait
 * for them. No account, and nothing here is waited for that the network has to answer.
 */
class Tour(private val app: PcApp, private val motion: PlayerMotion, private val out: File) {
    suspend fun run(window: ComposeWindow): Unit = withContext(Dispatchers.IO) {
        while (app.startMs == 0L) delay(20)
        File(out, "start.txt").writeText("first picture after ${app.startMs} ms")
        for (n in 1..5) File(out, "songs/Siren/Album $n").run {
            mkdirs()
            writeTestWav(File(this, "0$n - Song $n.wav").path)
            ImageIO.write(cover(n / 5f), "png", File(this, "cover.png"))
        }
        onWindow { app.lyrics = LyricsStore(File(out, "lyrics"), Executors.newSingleThreadExecutor { r -> Thread(r).apply { isDaemon = true } }, { _, _ ->
            Lyrics(List(40) { i -> Line(i * 1500L, i * 1500L + 1400, "Line $i of the song", trans = "노래의 $i 번째 줄") }, true, "tour")
        }) }
        app.folders.useFolders(listOf(File(out, "songs").path))
        repeat(100) { if (app.folders.state.value.songs.size < 5) delay(100) }
        val songs = app.folders.state.value.songs
        for (m in BrowseMode.entries - BrowseMode.LOCAL + BrowseMode.LOCAL) step { app.browse.pickMode(m); app.browse.select(Tab.HOME) }
        for (t in Tab.entries) step { app.browse.select(t) }
        step { app.browse.select(Tab.HOME); app.layout.search(app.browse); app.browse.search.type("Song") }
        step { app.browse.closeSearch(); app.browse.select(Tab.HOME); app.play.playLocal(songs, 0) }
        for (p in Panel.entries) { step(1500) { motion.show(p) }; step { motion.show(p) } }
        step { app.browse.accountOpen = true }
        step { app.browse.accountOpen = false; motion.run(motion.expand, 1f) }
        step(1500) { motion.show(Panel.LYRICS) }
        step { motion.show(Panel.LYRICS); motion.run(motion.expand, 0f) }
        step { app.play.next() }
        for (p in listOf("main", "account", "ytm_account", "guide", "appearance", "look_home", "playback", "lyrics", "about")) {
            step { app.browse.open(Route.Settings(p)) }
            step(100) { app.browse.back() }
        }
        for (k in listOf(1, 3, 2)) step { app.layout.choose(k) }
        step { app.visible = false }
        step { app.visible = true }
        runCatching { UrlHttp.request("GET", "https://api.spotify.com/v1/me", emptyMap(), null) }
        File(out, "done.txt").writeText("${songs.size} songs, window ${window.width}x${window.height}")
        onWindow { app.close() }
        exitProcess(0)
    }

    private suspend fun step(ms: Long = 600, f: () -> Unit) { onWindow(f); delay(ms) }
    private suspend fun onWindow(f: () -> Unit) = withContext(Dispatchers.Main) { f() }

    private fun cover(hue: Float) = BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB).also { b ->
        b.createGraphics().apply {
            paint = GradientPaint(0f, 0f, Color.getHSBColor(hue, 0.7f, 0.9f), 600f, 600f, Color.getHSBColor(hue + 0.15f, 0.8f, 0.4f))
            fillRect(0, 0, 600, 600)
        }
    }
}
