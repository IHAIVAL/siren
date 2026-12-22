package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.core.ffi.coreVersion
import java.io.File
import kotlin.concurrent.thread

/** Stage PC0 (docs/RUST_PC_PLAN.md): three questions this PC answers before the PC version is built. */
class Probe(val version: String) {
    val sound = SoundCheck()
    val spotify = SpotifyCheck("Spotify 로그인")
    var system by mutableStateOf("…")
        private set
    var core by mutableStateOf<String?>(null)
        private set
    var coreError by mutableStateOf<String?>(null)
        private set
    /** How Compose draws the window (Direct3D, or software when the PC has nothing better). */
    var renderer by mutableStateOf("")
    var fps by mutableStateOf<Int?>(null)
    var scale by mutableStateOf(1f)
    var soundHeard by mutableStateOf<Heard?>(null)
    var spotifyHeard by mutableStateOf<Heard?>(null)

    fun start() {
        thread(name = "siren-probe", isDaemon = true) {
            system = Pc.system()
            // (a library that is not there is an Error, not an Exception)
            try { core = coreVersion() } catch (e: Throwable) { coreError = e.message ?: "$e" }
            try { spotify.start(dataDir) } catch (e: Throwable) { spotify.failed(e.message ?: "$e") }
        }
    }

    fun close() {
        sound.stop()
        spotify.close()
    }

    companion object {
        /** WebView2's own files (its cache and Widevine); the sign-in window leaves nothing here. */
        val dataDir: File get() = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "Siren PC test")
    }
}
