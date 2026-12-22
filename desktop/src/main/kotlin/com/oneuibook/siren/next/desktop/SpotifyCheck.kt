package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.desktop.ffi.WebListener
import com.oneuibook.siren.next.desktop.ffi.WebPlayer
import com.oneuibook.siren.next.desktop.ffi.webEngineVersion
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * PC0 ③: Spotify's own web player, hidden in this PC's WebView2 (resources/spotify.html). Its answer decides question 5
 * of docs/RUST_PC_PLAN.md. The Client ID and the sign-in are kept in memory only and never enter [errors] or the report.
 */
class SpotifyCheck(private val signInTitle: String) : WebListener {
    enum class Step { OFF, STARTING, SIGNED_OUT, SIGNING_IN, CONNECTING, READY, ASKED, PLAYING, PAUSED }

    var step by mutableStateOf(Step.OFF)
        private set
    var engine by mutableStateOf<String?>(null)
        private set
    /** "yes", or the browser's reason. */
    var widevine by mutableStateOf<String?>(null)
        private set
    var playReady by mutableStateOf<String?>(null)
        private set
    /** Seconds from the page's start until Widevine was there. */
    var widevineAfterS by mutableStateOf<Int?>(null)
        private set
    var song by mutableStateOf("")
        private set
    /** From asking for the song to hearing it start, as the player reports it. */
    var startMs by mutableStateOf<Int?>(null)
        private set
    var positionMs by mutableStateOf(0)
        private set
    /** The engine's own word that sound comes out; null when it does not say. */
    var sounding by mutableStateOf<Boolean?>(null)
        private set
    /** The hidden page's longest stand-still in ms, and what it thinks of its own visibility. */
    var longestPauseMs by mutableStateOf(0)
        private set
    var visibility by mutableStateOf("")
        private set
    val errors = CopyOnWriteArrayList<String>()
    var lastError by mutableStateOf<String?>(null)
        private set

    @Volatile private var web: WebPlayer? = null

    fun start(dataDir: File) {
        if (web != null) return
        step = Step.STARTING
        engine = runCatching { webEngineVersion() }.getOrElse { note("webview2", it.message ?: "$it"); null }
        if (engine == null) { step = Step.OFF; return }
        val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
        val page = SpotifyCheck::class.java.getResource("/spotify.html")!!.readText().replace("__NONCE__", nonce)
        web = WebPlayer.open(dataDir.path, page, nonce, this)
        thread(name = "siren-web-watch", isDaemon = true) {
            while (web != null) {
                if (step == Step.PLAYING || step == Step.PAUSED) {
                    sounding = web?.sounding()
                    web?.run("window.sirenAsk()")
                }
                Thread.sleep(1000)
            }
        }
    }

    /** [id]: the user's own Client ID, 32 letters and digits (nothing else gets into the page's script). */
    fun signIn(id: String) {
        val clean = id.trim()
        if (!isClientId(clean)) return
        lastError = null
        step = Step.SIGNING_IN
        web?.run("window.sirenSignIn('$clean')")
    }

    fun play() {
        lastError = null
        startMs = null
        longestPauseMs = 0
        step = Step.ASKED
        web?.run("window.sirenPlay()")
    }

    fun pause() { web?.run("window.sirenPause()") }

    /** The CI check without an account, see the page. */
    fun askRefused() { web?.run("window.sirenRefused()") }

    fun close() {
        val w = web ?: return
        web = null
        w.end()
        w.close()
    }

    private fun note(where: String, what: String) {
        errors += "$where: $what"
        lastError = "$where: $what"
    }

    // ---- told by the browser's thread

    override fun said(message: String) = heard(message.split('\t'))

    internal fun heard(m: List<String>) {
        fun at(i: Int) = m.getOrElse(i) { "" }
        when (m.first()) {
            "drm" -> {
                widevine = at(1)
                playReady = at(2)
                if (at(1) == "yes") widevineAfterS = at(3).toIntOrNull()
                if (step == Step.STARTING) step = Step.SIGNED_OUT
            }
            "beat" -> {
                longestPauseMs = maxOf(longestPauseMs, at(1).toIntOrNull() ?: 0)
                visibility = at(2)
            }
            "address" -> web?.signIn(at(1), signInTitle)
            "signed-in" -> step = Step.CONNECTING
            "ready" -> if (step == Step.CONNECTING) step = Step.READY
            "started" -> { startMs = at(1).toIntOrNull(); step = Step.PLAYING }
            "state", "position" -> {
                positionMs = at(2).toIntOrNull() ?: positionMs
                if (m.first() == "state") song = listOf(at(3), at(4)).filter(String::isNotEmpty).joinToString(" · ")
                if (startMs != null) step = if (at(1) == "playing") Step.PLAYING else Step.PAUSED
            }
            "error" -> {
                note(at(1), at(2))
                step = when (at(1)) {
                    "sign-in", "token", "sdk", "authentication_error", "account_error", "initialization_error" -> Step.SIGNED_OUT
                    "play" -> Step.READY
                    else -> step
                }
            }
        }
    }

    override fun signedIn(address: String) {
        // (percent-encoded by the browser; a quote or a backslash could end the script's string)
        if (address.any { it == '\'' || it == '\\' || it == '<' || it.isISOControl() }) return note("sign-in", "odd return address")
        web?.run("window.sirenReturned('$address')")
    }

    override fun signInClosed() { if (step == Step.SIGNING_IN) step = Step.SIGNED_OUT }

    override fun hostRefused(host: String) = note("sign-in", "host not on the list: $host")

    override fun failed(reason: String) {
        note("webview2", reason)
        if (step == Step.STARTING) step = Step.OFF
    }

    companion object {
        fun isClientId(s: String) = s.length == 32 && s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }
}
