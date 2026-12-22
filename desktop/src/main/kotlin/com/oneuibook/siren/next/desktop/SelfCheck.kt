package com.oneuibook.siren.next.desktop

import androidx.compose.ui.awt.ComposeWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Rectangle
import java.awt.Robot
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

/**
 * The same probe without anybody at the PC (CI's Windows machine, .github/workflows/pc-probe.yml): plays the sound for a
 * while, asks Spotify's player to connect with a token it must refuse, writes `report.txt` and `window.png` into [out],
 * and ends with 0 when everything that needs no speaker and no account worked.
 */
class SelfCheck(private val probe: Probe, private val out: File) {
    suspend fun run(window: ComposeWindow): Unit = withContext(Dispatchers.IO) {
        out.mkdirs()
        val spotify = probe.spotify
        probe.sound.play()
        waitFor(100) { spotify.widevine == "yes" || spotify.errors.isNotEmpty() }
        spotify.askRefused()
        waitFor(30) { spotify.errors.any { "_error:" in it || it.startsWith("sdk:") } }
        waitFor(10) { probe.fps != null && spotify.visibility.isNotEmpty() }
        val wrong = buildList {
            if (probe.core == null) add("the core did not load: ${probe.coreError}")
            if (probe.fps == null) add("the window drew nothing")
            if (spotify.widevine != "yes") add("no Widevine: ${spotify.widevine}")
            if (spotify.errors.none { it.startsWith("authentication_error:") }) add("Spotify's player did not get as far as the sign-in")
            // (a CI machine may have no sound output; that is not the probe's fault)
            val s = probe.sound.stats
            if (s != null && s.framesPlayed == 0uL) add("the output took no sound")
        }
        val report = Report.text(probe) + "\n\n" + (if (wrong.isEmpty()) "OK" else wrong.joinToString("\n") { "FAIL $it" }) + "\n"
        File(out, "report.txt").writeText(report)
        runCatching {
            window.toFront()
            delay(500)
            ImageIO.write(Robot().createScreenCapture(Rectangle(window.locationOnScreen, window.size)), "png", File(out, "window.png"))
        }.onFailure { File(out, "window.txt").writeText("$it") }
        probe.close()
        exitProcess(if (wrong.isEmpty()) 0 else 1)
    }

    private suspend fun waitFor(seconds: Int, done: () -> Boolean) {
        repeat(seconds * 4) { if (done()) return; delay(250) }
    }
}
