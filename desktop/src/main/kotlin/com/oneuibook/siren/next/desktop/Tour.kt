package com.oneuibook.siren.next.desktop

import androidx.compose.ui.awt.ComposeWindow
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.desktop.meter.StartTimes
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.ui.PlayerMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.system.exitProcess

/**
 * Through every page and panel once, with nobody looking (`--tour <folder>`): Java writes down which classes that takes, and
 * the build puts them ready-made beside the app (build.gradle.kts, `classArchive`), so the user's window and pages do not wait
 * for them. No account, and nothing here is waited for that the network has to answer.
 */
class Tour(private val app: PcApp, private val motion: PlayerMotion, private val out: File) {
    suspend fun run(window: ComposeWindow): Unit = withContext(Dispatchers.IO) {
        while (Meter.start[StartTimes.SCREEN] == null) delay(20)
        File(out, "start.txt").writeText("first picture after ${Meter.start[StartTimes.SCREEN]} ms (${Meter.start.line()})")
        MadeUp.into(app, out, 5)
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
}
