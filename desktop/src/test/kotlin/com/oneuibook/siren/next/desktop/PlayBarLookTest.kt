package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Quality
import org.junit.Test

class PlayBarLookTest : PcDrawRig() {
    private fun on(name: String?) = ui {
        app.store.update { s -> s.copy(track = s.track!!.copy(title = "まぶた", durationMs = 257_000), fileQuality = Quality("FLAC", 0, 24, 44.1f),
            output = if (name == null) OutputDevice.THIS_PHONE else OutputDevice("b", name, OutputDevice.Kind.SIREN),
            playback = s.playback.copy(playing = false, positionMs = 188_000)) }
    }
    @Test fun look() {
        ready(); play()
        Thread.sleep(1500); pic("_", 1f); ui { if (app.store.value.playback.playing) app.play.toggle() }; Thread.sleep(800)
        ui { app.shell.open(null) }
        for (theme in listOf("light", "dark")) {
            ui { app.browse.app.setTheme(theme) }
            for ((w, h, k) in listOf(Triple(1186, 754, 1.25f), Triple(1920, 1028, 1f), Triple(853, 480, 2.25f))) for (name in listOf("승원의 Z Fold6", null)) {
                if (theme == "dark" && name == null) continue
                win(w, h, k); on(name); pic("${theme}_${w}_${if (name == null) "here" else "fold"}", 2f)
            }
        }
        ui { app.browse.app.setTheme("light") }
        win(853, 480, 2.25f); on("승원의 Z Fold6"); ui { app.store.update { s -> s.copy(track = s.track!!.copy(title = "My Songs Know What You Did in the Dark (Light Em Up)", artist = "Fall Out Boy")) } }; pic("light_853_long", 1f)
        ui { app.browse.app.setTheme("light"); app.shell.whole(true) }
        for ((w, h, k) in listOf(Triple(1186, 754, 1.25f), Triple(853, 480, 2.25f), Triple(1920, 1028, 1f))) for (name in listOf("승원의 Z Fold6", null)) {
            win(w, h, k); on(name); pic("whole_${w}_${if (name == null) "here" else "fold"}", 3f)
        }
        // (the user's own screen of 12-28: a long title, a tablet plays)
        for ((w, h, k) in listOf(Triple(1186, 754, 1.25f), Triple(853, 480, 2.25f))) for (tab in listOf(PanelTab.LYRICS, PanelTab.QUEUE)) {
            ui { if (app.shell.wholeTab != tab) app.shell.wholeShow(tab) }
            win(w, h, k); on("승원의 Tab S10+"); ui { app.store.update { s -> s.copy(track = s.track!!.copy(title = "ポップス (Prod. n-buna from ヨルシカ)", artist = "Jeremy Quartus, n-buna", album = "ポップス (Prod. n-buna from ヨルシカ)")) } }
            pic("whole_${w}_tab_${tab.name.lowercase()}", 3f)
        }
    }
}
