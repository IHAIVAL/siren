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
import com.oneuibook.siren.next.spotify.soloist.InAppListener
import com.oneuibook.siren.next.spotify.soloist.InAppWeb
import com.oneuibook.siren.next.spotify.soloist.SkipFade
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
                private val later: (ms: Long, () -> Unit) -> Unit = { ms, f -> MAIN.postDelayed(f, ms) }) : InAppWeb, WebListener {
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

    enum class Step { NO_ENGINE, STARTING, SIGNED_OUT, SIGNING_IN, CONNECTING, READY, RESTING }

    var step by mutableStateOf(Step.STARTING)
        private set
    var engine by mutableStateOf<String?>(null)
        private set
    /** "yes", or the browser's reason. */
    var widevine by mutableStateOf<String?>(null)
        private set
    /** For the self test: never a token, a song or an address. */
    val errors = CopyOnWriteArrayList<String>()

    override var listener: InAppListener = object : InAppListener {}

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
    override val connectName: String get() = Pc.connectName

    fun start(dataDir: File) {
        if (web != null) return
        engine = runCatching { webEngineVersion() }.getOrElse { note("webview2", it.message ?: "$it"); null }
        if (engine == null) { step = Step.NO_ENGINE; return }
        val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
        val page = SpotifyPc::class.java.getResource("/spotify.html")!!.readText().replace("__NONCE__", nonce).replace("__NAME__", connectName)
        web = WebPlayer.open(dataDir.path, page, nonce, this)
    }

    /** Opens Spotify's sign-in ([address]: SpotifyAuth.authorizeUrl) in a window of its own. */
    fun signIn(address: String, title: String) {
        val w = web ?: return
        step = Step.SIGNING_IN
        w.signIn(address, title)
    }

    /** Another player of this PC's is in use ([rest]): this one is not on Spotify's list of devices. */
    override var resting = false
        private set
    override val connecting: Boolean get() = step == Step.CONNECTING

    override fun rest() {
        resting = true
        if (step == Step.CONNECTING || step == Step.READY) step = Step.RESTING
        if (web == null) return
        skips.drop()
        deviceId = null; tries = 0
        run("window.sirenSignOut()")
    }

    /** With the account that is signed in now: a new player, which Spotify gives a new id. */
    override fun connect() {
        resting = false
        // (no page yet: its first word does it, see "drm"; no account: the sign-in does)
        if (web == null || widevine == null || !backend.signedIn) return
        step = Step.CONNECTING
        failed = false
        lastError = null
        deviceId = null
        run("window.sirenConnect()")
    }

    override fun signOut() {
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
        if (fadeMs > 0) { skips.drop(); barAsked = -1 }
        run(if (fadeMs > 0) "window.sirenSoft($wasPlaying, $fadeMs)" else if (wasPlaying) "window.sirenPause()" else "window.sirenResumePlay()")
    }

    override fun next() = run("window.sirenNext()")
    override fun previous() = run("window.sirenPrevious()")
    override fun seek(ms: Long) = run("window.sirenSeek(${ms.coerceAtLeast(0)})")
    override fun askState() = run("window.sirenAsk()")
    override fun restoreVolume() = run("window.sirenRestoreVol()")

    override fun fade(to: Float, ms: Int, tag: String) {
        if (tag == "end") skips.drop()
        barAsked = -1
        run("window.sirenFade(${to.coerceIn(0f, 1f)}, ${ms.coerceAtLeast(1)}, '${tag.filter { it in 'a'..'z' }}')")
    }

    /** The app's own level over the fades, 0–1. */
    override fun setLevel(k: Float) {
        level = k.coerceIn(0f, 1f); barAsked = -1
        run("window.sirenSetMul($level)")
    }
    private var level = 1f
    /** Set from another device, as Spotify's server sets it: it holds until the next fade, which ends at [level]. -1: none. */
    private var barAsked = -1
    override val volume: Int get() = if (barAsked >= 0) barAsked else Math.round(level * 100)
    override fun setVolume(percent: Int): Boolean {
        if (!ready) return false
        barAsked = percent.coerceIn(0, 100)
        run("window.sirenSetVolume(${(barAsked / 100f).coerceAtLeast(0.0001f)})")
        return true
    }

    private val skips = SkipFade(later) { to, ms, word -> run("window.sirenFade(${to.toInt()}, $ms, '$word')") }

    override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) {
        if (ready && playingHere) return skips.skip(currentId, send)
        if (ready) restoreVolume()
        skips.drop()
        send()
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
                if (step == Step.STARTING) if (!backend.signedIn) step = Step.SIGNED_OUT else if (resting) step = Step.RESTING else connect()
            }
            "ready" -> if (isDevice(at(1)) && !resting) {
                deviceId = at(1)
                failed = false
                tries = 0
                step = Step.READY
                run("window.sirenWake()")
                listener.onReady(at(1))
            }
            "not-ready" -> {
                deviceId = null
                if (resting) return
                if (step == Step.READY) step = Step.CONNECTING
                again(DROPPED_MS, DROPPED_TRIES) { if (deviceId == null) run("window.sirenAgain()") }
            }
            "gone" -> listener.onNoState()
            "state" -> {
                val s = SdkState.parse(at(1)) ?: return
                skips.runs(s)
                listener.onState(s)
            }
            "faded" -> if (at(1) == "out" || at(1) == "cut") skips.quiet()
            "error" -> errored(at(1), at(2))
        }
    }

    /** [f] in [ms] while there is a sign-in and it was not tried too often; false: no more. */
    private fun again(ms: Long, most: Int, f: () -> Unit): Boolean {
        if (web == null || resting || !backend.signedIn || tries >= most) return false
        tries++
        later(ms) { if (web != null && !resting && backend.signedIn) f() }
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
        private val MAIN = Handler(Looper.getMainLooper())
        // ---- the phone's (SpotifyWebDevice)
        private const val DROPPED_MS = 3500L
        private const val DROPPED_TRIES = 3
        private const val REFUSED_MS = 2200L
        private const val REFUSED_TRIES = 2

        // (nothing else gets into the page's scripts)
        fun isToken(s: String) = s.length in 20..2000 && s.all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' || it in "-_.~+/=" }
        fun isDevice(s: String) = s.length in 1..128 && s.all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' }
    }
}
