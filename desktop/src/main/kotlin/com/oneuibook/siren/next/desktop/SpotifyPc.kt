package com.oneuibook.siren.next.desktop

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.desktop.ffi.WebListener
import com.oneuibook.siren.next.desktop.ffi.WebPlayer
import com.oneuibook.siren.next.desktop.ffi.webEngineVersion
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor

/**
 * Spotify's own web player on the PC, hidden in this PC's WebView2 (resources/spotify.html): what the phone's
 * SpotifyWebDevice is there. It obeys and tells ([listener]); what is played and shown is the phone's SpotifyPlayback's to
 * decide. The sign-in is the phone's too (SpotifyAuth): the page gets an access token when its player asks for one and keeps
 * nothing. No token goes into [errors]. Told by the browser's thread, which must not wait: what asks the network runs on [io],
 * all else through [later] on the window's thread.
 */
class SpotifyPc(private val io: Executor, private val backend: Backend,
                private val later: (ms: Long, () -> Unit) -> Unit = { ms, f -> MAIN.postDelayed(f, ms) }) : SpotifyWebDevice(), WebListener, AutoCloseable {
    /** The account behind the player. */
    interface Backend {
        val signedIn: Boolean
        /** Asks the network when the one it has is old; throws [ApiError]. */
        fun token(): String
        /** The player was refused with the token it has: the next one is to be new. */
        fun expire()
        /** Spotify does not take the kept sign-in any more. */
        fun refused()
        /** The sign-in window came back with [address]. */
        fun returned(address: String)
    }

    interface Listener {
        fun onReady(deviceId: String) {}
        fun onState(state: SdkState) {}
        /** Another device took the song over, or nothing is loaded. */
        fun onNoState() {}
        /** Something the user may have to know: what ("playback_error", "offline", …) and why. */
        fun onError(kind: String, message: String) {}
    }

    enum class Step { NO_ENGINE, STARTING, SIGNED_OUT, SIGNING_IN, CONNECTING, READY }

    var step by mutableStateOf(Step.STARTING)
        private set
    var engine by mutableStateOf<String?>(null)
        private set
    /** "yes", or the browser's reason. */
    var widevine by mutableStateOf<String?>(null)
        private set
    /** For the self test: never a token, a song or an address. */
    val errors = CopyOnWriteArrayList<String>()

    var listener: Listener = object : Listener {}

    /** The browser engine, for the pages beside the player's too. */
    @Volatile var web: WebPlayer? = null
        private set
    @Volatile override var deviceId: String? = null
        private set
    @Volatile override var failed = false
        private set
    @Volatile override var lastError: String? = null
        private set
    override val ready: Boolean get() = deviceId != null
    override val running: Boolean get() = web != null && backend.signedIn
    override val connectName: String get() = NAME

    fun start(dataDir: File) {
        if (web != null) return
        engine = runCatching { webEngineVersion() }.getOrElse { note("webview2", it.message ?: "$it"); null }
        if (engine == null) { step = Step.NO_ENGINE; return }
        val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
        val page = SpotifyPc::class.java.getResource("/spotify.html")!!.readText().replace("__NONCE__", nonce).replace("__NAME__", NAME)
        web = WebPlayer.open(dataDir.path, page, nonce, this)
    }

    /** Opens Spotify's sign-in ([address]: SpotifyAuth.authorizeUrl) in a window of its own. */
    fun signIn(address: String, title: String) {
        val w = web ?: return
        step = Step.SIGNING_IN
        w.signIn(address, title)
    }

    /** With the account that is signed in now: a new player, which Spotify gives a new id. */
    fun connect() {
        step = Step.CONNECTING
        failed = false
        lastError = null
        deviceId = null
        run("window.sirenConnect()")
    }

    fun signOut() {
        run("window.sirenSignOut()")
        deviceId = null; tries = 0
        if (step != Step.NO_ENGINE) step = Step.SIGNED_OUT
    }

    // ---- what the phone's rules ask of it, on the window's thread

    /** Connections tried again since the player was last there. */
    private var tries = 0

    override fun wake() { if (web != null && failed && backend.signedIn) { tries = 0; connect() } }
    override fun restart() { if (web != null) connect() }

    override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) {
        if (fadeMs > 0) fadeInPending = false
        run(if (fadeMs > 0) "window.sirenSoft($wasPlaying, $fadeMs)" else if (wasPlaying) "window.sirenPause()" else "window.sirenResumePlay()")
    }

    override fun next() = run("window.sirenNext()")
    override fun previous() = run("window.sirenPrevious()")
    override fun seek(ms: Long) = run("window.sirenSeek(${ms.coerceAtLeast(0)})")
    override fun askState() = run("window.sirenAsk()")
    override fun restoreVolume() = run("window.sirenRestoreVol()")

    override fun fade(to: Float, ms: Int, tag: String) {
        if (tag == "end") fadeInPending = false
        run("window.sirenFade(${to.coerceIn(0f, 1f)}, ${ms.coerceAtLeast(1)}, '${tag.filter { it in 'a'..'z' }}')")
    }

    /** The app's own level over the fades, 0–1. */
    fun setLevel(k: Float) = run("window.sirenSetMul(${k.coerceIn(0f, 1f)})")

    private var fadeInPending = false
    private var fadeSeq = 0
    private var fadeFromId = ""
    /** The skip that waits for the song playing to be quiet. */
    private var pendingSend: (() -> Unit)? = null

    /** Another song without a click (the phone's): out, [send], and in again once the new song runs, or after a while. */
    override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) {
        if (!ready || !playingHere) {
            if (ready) restoreVolume()
            fadeInPending = false
            return send()
        }
        val seq = ++fadeSeq
        fadeFromId = currentId
        fadeInPending = true
        pendingSend?.invoke()
        pendingSend = send
        run("window.sirenFade(0, $SWITCH_FADE_MS, 'out')")
        later(SWITCH_WAIT_MS) { if (seq == fadeSeq) sendPending() }
        later(SWITCH_WAIT_MS + 900) { if (seq == fadeSeq) fadeIn() }
    }

    private fun sendPending() { pendingSend.also { pendingSend = null }?.invoke() }

    private fun fadeIn() {
        if (!fadeInPending) return
        fadeInPending = false
        run("window.sirenFade(1, $SWITCH_FADE_IN_MS, 'in')")
    }

    override fun close() {
        val w = web ?: return
        web = null
        w.end()
        w.close()
    }

    private fun run(script: String) { web?.run(script) }

    fun note(where: String, what: String) {
        errors += "$where: $what"
        while (errors.size > 40) errors.removeAt(0)
    }

    // ---- told by the browser's thread

    override fun said(message: String) = heard(message.split('\t'))

    internal fun heard(m: List<String>) {
        if (m.first() == "token") io.execute { hand() } else later(0) { told(m) }
    }

    private fun told(m: List<String>) {
        fun at(i: Int) = m.getOrElse(i) { "" }
        when (m.first()) {
            "drm" -> {
                widevine = at(1)
                if (step == Step.STARTING) if (backend.signedIn) connect() else step = Step.SIGNED_OUT
            }
            "ready" -> if (isDevice(at(1))) {
                deviceId = at(1)
                failed = false
                tries = 0
                step = Step.READY
                run("window.sirenWake()")
                listener.onReady(at(1))
            }
            "not-ready" -> {
                deviceId = null
                if (step == Step.READY) step = Step.CONNECTING
                again(DROPPED_MS, DROPPED_TRIES) { if (deviceId == null) run("window.sirenAgain()") }
            }
            "gone" -> listener.onNoState()
            "state" -> {
                val s = SdkState.parse(at(1)) ?: return
                // (the new song runs, another one or the same from its top: the level comes back)
                if (fadeInPending && !s.paused && (s.trackId != fadeFromId || s.positionMs < 2000)) later(40, ::fadeIn)
                listener.onState(s)
            }
            "faded" -> if (at(1) == "out" || at(1) == "cut") sendPending()
            "error" -> errored(at(1), at(2))
        }
    }

    /** [f] in [ms] while there is a sign-in and it was not tried too often; false: no more. */
    private fun again(ms: Long, most: Int, f: () -> Unit): Boolean {
        if (web == null || !backend.signedIn || tries >= most) return false
        tries++
        later(ms) { if (web != null && backend.signedIn) f() }
        return true
    }

    private fun errored(kind: String, why: String) {
        note(kind, why)
        lastError = "$kind: $why"
        // (an old token: once more with a new one before it counts)
        if (kind == "authentication_error") {
            backend.expire()
            if (again(REFUSED_MS, REFUSED_TRIES) { connect() }) return
        }
        // (the next play tries once more)
        if (kind in setOf("sdk", "account_error", "initialization_error", "authentication_error")) { failed = true; step = Step.SIGNED_OUT }
        listener.onError(kind, why)
    }

    /** The page's player asked for a token. */
    private fun hand() {
        try {
            val t = backend.token()
            if (isToken(t)) run("window.sirenToken('$t')") else note("token", "odd")
        } catch (e: ApiError) {
            note("token", "${e.code}")
            // (401: the kept sign-in is over; else Spotify only did not answer, or not for a reason of the user's)
            if (e.code == 401) { step = Step.SIGNED_OUT; backend.refused(); tell("token", "${e.code}") } else tell("offline", "${e.code}")
        } catch (e: Exception) {
            note("token", e.javaClass.simpleName)
            tell("offline", "")
        }
    }

    private fun tell(kind: String, why: String) = later(0) { listener.onError(kind, why) }

    override fun signedIn(address: String) = io.execute { backend.returned(address) }

    override fun signInClosed() { if (step == Step.SIGNING_IN) step = Step.SIGNED_OUT }

    override fun hostRefused(host: String) {
        note("sign-in", "host not on the list: $host")
        tell("sign-in", host)
    }

    override fun failed(reason: String) {
        note("webview2", reason)
        if (step == Step.STARTING) step = Step.NO_ENGINE
    }

    companion object {
        /** On Spotify Connect; the phone knows another Siren by its first word. */
        const val NAME = "Siren PC"
        private val MAIN = Handler(Looper.getMainLooper())
        // ---- the phone's (SpotifyWebDevice)
        private const val SWITCH_FADE_MS = 110
        private const val SWITCH_FADE_IN_MS = 180
        /** The longest a skip waits for the song playing to be quiet. */
        private const val SWITCH_WAIT_MS = SWITCH_FADE_MS + 140L
        private const val DROPPED_MS = 3500L
        private const val DROPPED_TRIES = 3
        private const val REFUSED_MS = 2200L
        private const val REFUSED_TRIES = 2

        // (nothing else gets into the page's scripts)
        fun isToken(s: String) = s.length in 20..2000 && s.all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' || it in "-_.~+/=" }
        fun isDevice(s: String) = s.length in 1..128 && s.all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' }
    }
}
