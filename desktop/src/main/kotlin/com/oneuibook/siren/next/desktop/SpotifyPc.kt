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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** A Spotify song, or a playlist ([uri] says which). */
data class SpotifyRow(val uri: String, val title: String, val by: String, val album: String, val durationMs: Long, val art: String)

/**
 * Spotify on the PC: its own web player, hidden in this PC's WebView2 (resources/spotify.html). The sign-in is kept sealed
 * in [vault]; the access token never comes here, and neither goes into [errors]. Told by the browser's thread, read by the
 * screen's.
 */
class SpotifyPc(private val vault: PcVault, private val signInTitle: String) : WebListener, AutoCloseable {
    enum class Step { NO_ENGINE, STARTING, SIGNED_OUT, SIGNING_IN, CONNECTING, READY }

    data class Now(val song: SpotifyRow, val playing: Boolean, val positionMs: Long, val atNs: Long, val durationMs: Long) {
        fun positionMs(nowNs: Long): Long = (positionMs + if (playing) (nowNs - atNs) / 1_000_000 else 0).coerceIn(0, maxOf(durationMs, positionMs))
    }

    var step by mutableStateOf(Step.STARTING)
        private set
    var engine by mutableStateOf<String?>(null)
        private set
    /** "yes", or the browser's reason. */
    var widevine by mutableStateOf<String?>(null)
        private set
    var now by mutableStateOf<Now?>(null)
        private set
    var lastError by mutableStateOf<String?>(null)
        private set
    /** For the self test: never a token, a song or an address. */
    val errors = CopyOnWriteArrayList<String>()
    /** Told when a song starts here: whatever else plays must stop. */
    var started: () -> Unit = {}

    @Volatile private var web: WebPlayer? = null
    /** A song was asked for, and the player has not begun it. */
    @Volatile private var starting = false
    @Volatile private var wantsPause = false

    private class Ask(val rows: ArrayList<SpotifyRow>, val done: (Result<List<SpotifyRow>>, more: Boolean) -> Unit)
    private val asks = ConcurrentHashMap<Int, Ask>()
    private val asked = AtomicInteger()

    fun start(dataDir: File) {
        if (web != null) return
        engine = runCatching { webEngineVersion() }.getOrElse { note("webview2", it.message ?: "$it"); null }
        if (engine == null) { step = Step.NO_ENGINE; return }
        val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
        val page = SpotifyPc::class.java.getResource("/spotify.html")!!.readText().replace("__NONCE__", nonce)
        web = WebPlayer.open(dataDir.path, page, nonce, this)
        thread(name = "siren-web-watch", isDaemon = true) {
            // (the player tells of changes only; its place in the song drifts from the clock's when it had to wait for bytes)
            while (web != null) { if (now?.playing == true) run("window.sirenAsk()"); Thread.sleep(2000) }
        }
    }

    /** [id]: the user's own Client ID; null: the one of the last time. */
    fun signIn(id: String? = clientId) {
        val clean = id?.trim()?.takeIf(::isClientId) ?: return
        vault.set(CLIENT, clean)
        lastError = null
        step = Step.SIGNING_IN
        run("window.sirenSignIn('$clean')")
    }

    val clientId: String? get() = vault[CLIENT]?.takeIf(::isClientId)

    fun signOut() {
        vault.set(REFRESH, null)
        run("window.sirenSignOut()")
        now = null
        lastError = null
        step = Step.SIGNED_OUT
    }

    // ---- the lists: a page of at most 50 at a time, asked for by the screen and never again by itself

    fun playlists(offset: Int, done: (Result<List<SpotifyRow>>, Boolean) -> Unit) = list("/me/playlists?limit=50&offset=$offset", done)
    fun liked(offset: Int, done: (Result<List<SpotifyRow>>, Boolean) -> Unit) = list("/me/tracks?limit=50&offset=$offset", done)
    fun playlist(uri: String, offset: Int, done: (Result<List<SpotifyRow>>, Boolean) -> Unit) {
        val id = uri.takeIf(::isUri)?.removePrefix("spotify:playlist:") ?: return
        list("/playlists/$id/items?limit=50&offset=$offset", done)
    }

    private fun list(path: String, done: (Result<List<SpotifyRow>>, Boolean) -> Unit) {
        val n = asked.incrementAndGet()
        asks[n] = Ask(ArrayList(), done)
        run("window.sirenList($n, '$path')")
    }

    // ---- playing

    /** The [index]-th of [songs], and on from there; [context]: the playlist they are, so that Spotify goes on in it. */
    fun play(songs: List<SpotifyRow>, index: Int, context: String? = null) {
        val song = songs.getOrNull(index)?.takeIf { isUri(it.uri) } ?: return
        lastError = null
        wantsPause = false
        starting = true
        started()
        // (shown at once; the player's own word follows)
        now = Now(song, false, 0, System.nanoTime(), song.durationMs)
        val uris = songs.map { it.uri }.filter(::isUri)
        val from = (uris.indexOf(song.uri) - BEFORE).coerceAtLeast(0)
        val part = uris.drop(from).take(MOST)
        run("window.sirenPlay('${context?.takeIf(::isUri).orEmpty()}', [${part.joinToString(",") { "'$it'" }}], ${uris.indexOf(song.uri) - from})")
    }

    fun toggle() { val n = now ?: return; if (n.playing) pause() else { wantsPause = false; started(); run("window.sirenResumePlay()") } }
    fun pause() {
        // (paused already: nothing to wait for, or a song started from the phone later would be stopped)
        val n = now?.takeIf { it.playing || starting } ?: return
        starting = false
        wantsPause = true
        now = n.copy(playing = false, positionMs = n.positionMs(System.nanoTime()), atNs = System.nanoTime())
        run("window.sirenPause()")
    }
    fun next() = run("window.sirenNext()")
    fun previous() = run("window.sirenPrevious()")
    fun seek(ms: Long) {
        now = now?.copy(positionMs = ms, atNs = System.nanoTime())
        run("window.sirenSeek(${ms.coerceAtLeast(0)})")
    }

    /** The CI check without an account, see the page. */
    fun askRefused() = run("window.sirenRefused()")

    override fun close() {
        val w = web ?: return
        web = null
        w.end()
        w.close()
    }

    private fun run(script: String) { web?.run(script) }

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
                if (step == Step.STARTING) {
                    val (id, kept) = clientId to vault[REFRESH]?.takeIf(::isToken)
                    step = if (id != null && kept != null) Step.CONNECTING else Step.SIGNED_OUT
                    if (step == Step.CONNECTING) run("window.sirenResume('$id', '$kept')")
                }
            }
            "address" -> web?.signIn(at(1), signInTitle)
            "keep" -> if (isToken(at(1)) && !vault.set(REFRESH, at(1))) errors += "vault: the sign-in could not be kept"
            "signed-in" -> step = Step.CONNECTING
            "ready" -> step = Step.READY
            "not-ready" -> if (step == Step.READY) step = Step.CONNECTING
            "gone" -> now = null
            "state", "position" -> {
                // (another device took the song over, or nothing is loaded)
                if (at(4).isEmpty()) return
                val playing = at(1) == "playing"
                if (playing && wantsPause) {
                    // (what the player still says right after a pause was asked for; or the song asked for before it only starts now)
                    if (m.first() == "state") run("window.sirenPause()")
                    return
                }
                if (!playing) wantsPause = false else starting = false
                val song = SpotifyRow(at(4), at(5), at(6), at(7), at(3).toLongOrNull() ?: 0, at(8).takeIf { it.startsWith("https://") }.orEmpty())
                if (playing && now?.playing != true) started()
                now = Now(song, playing, at(2).toLongOrNull() ?: 0, System.nanoTime(), song.durationMs)
            }
            "row" -> asks[at(1).toIntOrNull()]?.rows?.add(SpotifyRow(at(2), at(3), at(4), at(5), at(6).toLongOrNull() ?: 0, at(7).takeIf { it.startsWith("https://") }.orEmpty()))
            "rows" -> asks.remove(at(1).toIntOrNull())?.let { it.done(Result.success(it.rows), at(3) == "more") }
            "rows-failed" -> {
                errors += "list: ${at(2)}"
                asks.remove(at(1).toIntOrNull())?.done?.invoke(Result.failure(ListFailed(at(2).toIntOrNull() ?: 0, at(3).toIntOrNull() ?: 0)), false)
            }
            "error" -> {
                note(at(1), at(2))
                if (at(1) == "play") starting = false
                when (at(1)) {
                    // (Spotify does not take the kept sign-in any more)
                    "token" -> { vault.set(REFRESH, null); step = Step.SIGNED_OUT }
                    "sign-in", "sdk", "authentication_error", "account_error", "initialization_error" -> step = Step.SIGNED_OUT
                    "offline" -> if (step != Step.READY) step = Step.SIGNED_OUT
                }
            }
        }
    }

    /** [status]: Spotify's answer, 0: none came. [waitS]: it asks for so long a wait. */
    class ListFailed(val status: Int, val waitS: Int) : Exception("$status")

    override fun signedIn(address: String) {
        // (percent-encoded by the browser; a quote or a backslash could end the script's string)
        if (address.any { it == '\'' || it == '\\' || it == '<' || it.isISOControl() }) return note("sign-in", "odd return address")
        run("window.sirenReturned('$address')")
    }

    override fun signInClosed() { if (step == Step.SIGNING_IN) step = Step.SIGNED_OUT }

    override fun hostRefused(host: String) = note("sign-in", "host not on the list: $host")

    override fun failed(reason: String) {
        note("webview2", reason)
        if (step == Step.STARTING) step = Step.NO_ENGINE
    }

    companion object {
        private const val CLIENT = "spotify_client"
        private const val REFRESH = "spotify_refresh"
        /** Songs sent along with the one to play. */
        private const val MOST = 200
        private const val BEFORE = 20

        // (nothing else gets into the page's scripts)
        fun isClientId(s: String) = s.length == 32 && s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        fun isToken(s: String) = s.length in 20..2000 && s.all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' || it in "-_.~+/=" }
        fun isUri(s: String) = URI.matches(s)
        private val URI = Regex("spotify:(track|episode|album|playlist):[0-9A-Za-z]{1,64}")
    }
}
