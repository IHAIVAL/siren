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
            for ((w, h, k) in listOf(Triple(1186, 754, 1.25f), Triple(1536, 816, 1.25f), Triple(1920, 1028, 1f), Triple(853, 480, 2.25f))) {
                win(w, h, k); on("승원의 Z Fold6"); pic("${theme}_${w}_fold", 2f)
                if (theme == "light") { on(null); pic("${theme}_${w}_here", 1f) }
            }
        }
        ui { app.browse.app.setTheme("light") }
        win(1186, 754, 1.25f); on("승원의 Z Fold6"); ui { app.shell.open(PanelTab.LYRICS) }; pic("light_1186_lyrics", 2.5f)
        ui { app.shell.whole(true) }; pic("light_1186_whole", 3f)
        ui { app.shell.whole(false); app.shell.mini(true) }; win(320, 320, 1.25f); on("승원의 Z Fold6"); pic("light_mini", 2f)
    }
}
