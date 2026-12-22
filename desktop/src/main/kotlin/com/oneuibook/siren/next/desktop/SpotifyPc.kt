package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.desktop.ffi.WebListener
import com.oneuibook.siren.next.desktop.ffi.WebPlayer
import com.oneuibook.siren.next.desktop.ffi.webEngineVersion
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.SdkState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * Spotify's own web player on the PC, hidden in this PC's WebView2 (resources/spotify.html): the phone's SpotifyWebDevice
 * and the part of its SpotifyPlayback that plays here. The sign-in is the phone's too (SpotifyAuth): the page gets an
 * access token when its player asks for one and keeps nothing. No token goes into [errors]. Told by the browser's thread,
 * which must not wait: what asks the network runs on [io].
 */
class SpotifyPc(private val io: Executor, private val backend: Backend) : WebListener, AutoCloseable {
    /** The account behind the player; both ask the network and throw [ApiError]. */
    interface Backend {
        val signedIn: Boolean
        fun token(): String
        fun call(method: String, path: String, json: String?): JSONObject
        /** Spotify does not take the kept sign-in any more. */
        fun refused()
        /** The sign-in window came back with [address]. */
        fun returned(address: String)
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

    /** What the player says; [asked]: at [SdkState]'s regular check, not because something changed. */
    var onState: (s: SdkState, asked: Boolean) -> Unit = { _, _ -> }
    /** Another device took the song over, or nothing is loaded. */
    var onGone: () -> Unit = {}
    /** Something the user should know: what ("play", "account_error", …) and why. */
    var onError: (where: String, why: String) -> Unit = { _, _ -> }

    /** The browser engine, for the pages beside the player's too. */
    @Volatile var web: WebPlayer? = null
        private set
    @Volatile private var device: String? = null
    /** A song was asked for, and the player has not begun it. */
    @Volatile private var starting = false
    @Volatile private var wantsPause = false
    @Volatile private var playing = false
    /** A play that waits for the player to be there. */
    @Volatile private var waiting: (() -> Unit)? = null
    private val plays = AtomicInteger()

    fun start(dataDir: File) {
        if (web != null) return
        engine = runCatching { webEngineVersion() }.getOrElse { note("webview2", it.message ?: "$it"); null }
        if (engine == null) { step = Step.NO_ENGINE; return }
        val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
        val page = SpotifyPc::class.java.getResource("/spotify.html")!!.readText().replace("__NONCE__", nonce)
        web = WebPlayer.open(dataDir.path, page, nonce, this)
        thread(name = "siren-web-watch", isDaemon = true) {
            // (the player tells of changes only; its place in the song drifts from the clock's when it had to wait for bytes)
            while (web != null) { if (playing) run("window.sirenAsk()"); Thread.sleep(CHECK_MS) }
        }
    }

    /** Opens Spotify's sign-in ([address]: SpotifyAuth.authorizeUrl) in a window of its own. */
    fun signIn(address: String, title: String) {
        val w = web ?: return
        step = Step.SIGNING_IN
        w.signIn(address, title)
    }

    /** With the account that is signed in now. */
    fun connect() {
        step = Step.CONNECTING
        run("window.sirenConnect()")
    }

    fun signOut() {
        run("window.sirenSignOut()")
        device = null; playing = false; starting = false; waiting = null
        if (step != Step.NO_ENGINE) step = Step.SIGNED_OUT
    }

    // ---- playing

    /**
     * Plays the album, playlist or artist [context] from [song] (null: from its start), else [songs] from the [at]-th;
     * these too when Spotify refuses the place.
     */
    fun play(context: String?, song: String?, songs: List<String>, at: Int, positionMs: Long) {
        val my = plays.incrementAndGet()
        wantsPause = false
        starting = true
        run("window.sirenWake()")
        val go = { io.execute { ask(my, context, song, songs, at, positionMs) } }
        if (device != null) go() else waiting = go
        if (step == Step.SIGNED_OUT && backend.signedIn) connect()
    }

    private fun ask(my: Int, context: String?, song: String?, songs: List<String>, at: Int, positionMs: Long) {
        val asks = listOfNotNull(context?.takeIf(::isUri)?.let { inPlace(it, song, positionMs) }, songs(songs, at, positionMs))
        var last: ApiError? = null
        for (body in asks) for (n in 1..TRIES) {
            val id = device ?: break
            if (my != plays.get()) return
            try {
                backend.call("PUT", "/me/player/play?device_id=$id", body)
                return
            } catch (e: ApiError) {
                last = e
                // (a device just registered is not known everywhere yet)
                if (e.code != 404 || n == TRIES) break
                Thread.sleep(AGAIN_MS)
            } catch (e: Exception) {
                last = ApiError(0, e.message ?: "$e")
                break
            }
        }
        if (my != plays.get()) return
        starting = false
        note("play", last?.let { "${it.code} ${it.reason}" } ?: "nothing to play")
        onError("play", last?.let { if (it.code == 0) "0" else "${it.code} ${it.reason.ifEmpty { it.message.orEmpty() }}" }.orEmpty())
    }

    fun resume() { wantsPause = false; starting = true; run("window.sirenWake()"); run("window.sirenResumePlay()") }

    fun pause() {
        plays.incrementAndGet()
        waiting = null
        // (paused already: nothing to wait for, or a song started from the phone later would be stopped)
        if (!playing && !starting) return
        starting = false
        playing = false
        wantsPause = true
        run("window.sirenPause()")
    }

    fun next() = run("window.sirenNext()")
    fun previous() = run("window.sirenPrevious()")
    fun seek(ms: Long) = run("window.sirenSeek(${ms.coerceAtLeast(0)})")
    fun level(k: Float) = run("window.sirenLevel(${k.coerceIn(0f, 1f)})")

    fun shuffle(on: Boolean) = set("shuffle?state=$on")
    /** [to]: "off", "context", "track". */
    fun repeat(to: String) = set("repeat?state=$to")

    private fun set(what: String) {
        val id = device ?: return
        io.execute { runCatching { backend.call("PUT", "/me/player/$what&device_id=$id", null) }.onFailure { errors += "$what: ${(it as? ApiError)?.code}" } }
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
        fun at(i: Int) = m.getOrElse(i) { "" }
        when (m.first()) {
            "drm" -> {
                widevine = at(1)
                if (step == Step.STARTING) if (backend.signedIn) connect() else step = Step.SIGNED_OUT
            }
            "token" -> io.execute { hand() }
            "ready" -> if (isDevice(at(1))) {
                device = at(1)
                step = Step.READY
                waiting?.let { waiting = null; it() }
            }
            "not-ready" -> { device = null; if (step == Step.READY) step = Step.CONNECTING }
            "gone" -> { playing = false; onGone() }
            "state", "position" -> {
                val s = SdkState.parse(at(1))?.takeIf { it.trackId.isNotEmpty() } ?: return
                if (!s.paused && wantsPause) {
                    // (what the player still says right after a pause was asked for; or the song asked for before it only starts now)
                    if (m.first() == "state") run("window.sirenPause()")
                    return
                }
                if (s.paused) {
                    wantsPause = false
                    // (the song before, while the one asked for is on its way)
                    if (starting) return
                } else starting = false
                playing = !s.paused
                onState(s, m.first() == "position")
            }
            "error" -> {
                note(at(1), at(2))
                when (at(1)) {
                    // (the next play tries once more)
                    "sdk", "account_error", "initialization_error", "authentication_error" -> { step = Step.SIGNED_OUT; starting = false; waiting = null }
                    "autoplay_failed", "playback_error" -> starting = false
                }
                onError(at(1), at(2))
            }
        }
    }

    /** The page's player asked for a token. */
    private fun hand() {
        try {
            val t = backend.token()
            if (isToken(t)) run("window.sirenToken('$t')") else note("token", "odd")
        } catch (e: ApiError) {
            note("token", "${e.code}")
            // (400 and 401: the kept sign-in is over; else Spotify only did not answer)
            if (e.code == 400 || e.code == 401) { step = Step.SIGNED_OUT; backend.refused(); onError("token", "${e.code}") } else onError("offline", "${e.code}")
        } catch (e: Exception) {
            note("token", e.javaClass.simpleName)
            onError("offline", "")
        }
    }

    override fun signedIn(address: String) = io.execute { backend.returned(address) }

    override fun signInClosed() { if (step == Step.SIGNING_IN) step = Step.SIGNED_OUT }

    override fun hostRefused(host: String) {
        note("sign-in", "host not on the list: $host")
        onError("sign-in", host)
    }

    override fun failed(reason: String) {
        note("webview2", reason)
        if (step == Step.STARTING) step = Step.NO_ENGINE
    }

    companion object {
        private const val CHECK_MS = 2000L
        private const val TRIES = 5
        private const val AGAIN_MS = 1000L
        /** Songs sent along with the one to play. */
        private const val MOST = 100
        private const val BEFORE = 20

        // (nothing else gets into the page's scripts and Spotify's addresses)
        fun isToken(s: String) = s.length in 20..2000 && s.all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' || it in "-_.~+/=" }
        fun isDevice(s: String) = s.length in 1..128 && s.all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' }
        fun isUri(s: String) = URI.matches(s)
        private val URI = Regex("spotify:(track|episode|album|playlist|artist):[0-9A-Za-z]{1,64}|spotify:user:[^:/?#\\s]{1,128}:collection")

        internal fun inPlace(context: String, song: String?, positionMs: Long): String = JSONObject().put("context_uri", context)
            .apply { if (song != null && isUri(song)) put("offset", JSONObject().put("uri", song)) }.put("position_ms", positionMs).toString()

        /** null: there is none to play. */
        internal fun songs(songs: List<String>, at: Int, positionMs: Long): String? {
            val song = songs.getOrNull(at)?.takeIf(::isUri) ?: return null
            // (an odd one among them would have Spotify refuse them all)
            val before = songs.take(at).filter(::isUri).takeLast(BEFORE)
            val part = before + song + songs.drop(at + 1).filter(::isUri).take(MOST - 1 - before.size)
            return JSONObject().put("uris", JSONArray(part)).put("offset", JSONObject().put("position", before.size)).put("position_ms", positionMs).toString()
        }
    }
}
