package com.oneuibook.siren.next.desktop

import androidx.compose.ui.awt.ComposeWindow
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Keeps
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.desktop.meter.StartTimes
import com.oneuibook.siren.next.desktop.screens.library.open
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.ui.PlayerMotion
import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Through every page and panel once, with nobody looking (`--tour <folder>`): Java writes down which classes that takes, and
 * the build puts them ready-made beside the app (build.gradle.kts, `classArchive`), so the user's window and pages do not wait
 * for them. No account, and nothing here is waited for that the network has to answer.
 */
class Tour(private val app: PcApp, private val out: File) {
    suspend fun run(window: ComposeWindow): Unit = withContext(Dispatchers.IO) {
        while (Meter.start[StartTimes.SCREEN] == null) delay(20)
        File(out, "start.txt").writeText("first picture after ${Meter.start[StartTimes.SCREEN]} ms (${Meter.start.line()})")
        MadeUp.into(app, out, 5)
        val songs = app.folders.state.value.songs
        for (m in BrowseMode.entries - BrowseMode.LOCAL + BrowseMode.LOCAL) step { app.browse.pickMode(m); app.browse.select(Tab.HOME) }
        for (t in Tab.entries) step { app.browse.select(t) }
        step { app.browse.show(Tab.LIBRARY, listOf(ThisPc.route(app))) }
        for (k in listOf(Keeps.ALBUMS, Keeps.ARTISTS, Keeps.LIKED)) step { Keeps.open(app, k) }
        step { app.browse.select(Tab.HOME); app.shell.search() }
        step { app.browse.search.type("Song") }
        step { app.browse.closeSearch(); app.browse.select(Tab.HOME); app.play.playLocal(songs, 0) }
        for (t in PanelTab.entries) step(1500) { app.shell.open(t) }
        step { app.shell.whole(true) }
        step { app.shell.queue() }
        step { app.shell.lyrics() }
        step { app.shell.whole(false); app.shell.open(null) }
        step { app.play.next() }
        for (p in listOf("guide", "general", "net", "playback", "sound", "lyrics", "appearance", "look_home", "window", "storage", "about")) {
            step { app.browse.open(Route.Settings(p)) }
            step(100) { app.browse.back() }
        }
        step { app.shell.setup = true }
        step { app.shell.setup = false }
        step { app.shell.fold(true) }
        step { app.shell.fold(false); app.shell.open(PanelTab.NOW) }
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
