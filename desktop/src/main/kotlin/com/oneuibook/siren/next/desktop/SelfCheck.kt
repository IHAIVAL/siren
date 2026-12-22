package com.oneuibook.siren.next.desktop

import androidx.compose.ui.awt.ComposeWindow
import com.oneuibook.siren.next.core.ffi.writeTestWav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Rectangle
import java.awt.Robot
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

/**
 * The app without anybody at the PC (CI's Windows machine, .github/workflows/pc-probe.yml): reads a folder with one song in
 * it, plays it as far as the machine has an output, asks Spotify's player to connect with a token it must refuse, writes
 * `report.txt` and `window.png` into [out], and ends with 0 when everything that needs no speaker and no account worked.
 */
class SelfCheck(private val app: PcApp, private val out: File) {
    suspend fun run(window: ComposeWindow): Unit = withContext(Dispatchers.IO) {
        out.mkdirs()
        val songs = File(out, "songs/Siren/시험").apply { mkdirs() }
        writeTestWav(File(songs, "01 - 시험 소리.wav").path)
        val wrong = ArrayList<String>()
        app.useFolders(listOf(File(out, "songs").path))
        waitFor(20) { app.music.songs.size == 1 && app.music.reading == null }
        val song = app.music.songs.singleOrNull()
        if (song?.title != "시험 소리" || song.album != "시험" || song.track != 1) wrong += "the folder was not read"
        val spotify = app.spotify
        if (song != null) {
            app.player.play(app.music.songs, 0)
            // (a CI machine may have no sound output; that is not the app's fault)
            waitFor(20) { app.player.positionMs() > 500 || app.player.now.error != null }
            if (app.player.now.error !in setOf(null, PcPlayer.NO_OUTPUT)) wrong += "the song did not play"
            if (app.player.now.error == null && app.player.positionMs() <= 500) wrong += "the song stands still"
        }
        waitFor(100) { spotify.widevine == "yes" || spotify.errors.isNotEmpty() }
        spotify.askRefused()
        waitFor(30) { spotify.errors.any { "_error:" in it || it.startsWith("sdk:") } }
        if (spotify.widevine != "yes") wrong += "no Widevine: ${spotify.widevine}"
        if (spotify.errors.none { it.startsWith("authentication_error:") }) wrong += "Spotify's player did not get as far as the sign-in"
        app.tryLabel()   // (there is no Spotify app here: only that Windows answers)
        waitFor(20) { !app.label.isNullOrEmpty() }
        if (app.label != "no Spotify window") wrong += "the look for Spotify's window: ${app.label}"
        val vault = PcVault(File(out, "vault"))
        if (!vault.set("check", "봄") || vault["check"] != "봄") wrong += "Windows did not seal a secret"
        runCatching {
            window.toFront()
            delay(500)
            ImageIO.write(Robot().createScreenCapture(Rectangle(window.locationOnScreen, window.size)), "png", File(out, "window.png"))
        }.onFailure { File(out, "window.txt").writeText("$it") }
        File(out, "report.txt").writeText(app.report() + "\n\n" + (if (wrong.isEmpty()) "OK" else wrong.joinToString("\n") { "FAIL $it" }) + "\n")
        app.close()
        exitProcess(if (wrong.isEmpty()) 0 else 1)
    }

    private suspend fun waitFor(seconds: Int, done: () -> Boolean) {
        repeat(seconds * 4) { if (done()) return; delay(250) }
    }
}
