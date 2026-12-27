package com.oneuibook.siren.next.scrobble

import android.content.SharedPreferences
import android.os.SystemClock
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.core.ffi.ScrobbleFailure
import com.oneuibook.siren.next.core.ffi.ScrobbleFollow
import com.oneuibook.siren.next.core.ffi.ScrobbleKeys
import com.oneuibook.siren.next.core.ffi.ScrobbleSong
import com.oneuibook.siren.next.core.ffi.ScrobbleStep
import com.oneuibook.siren.next.core.ffi.scrobbleCount
import com.oneuibook.siren.next.core.ffi.scrobbleQueued
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.net
import com.oneuibook.siren.next.state.Track
import java.util.concurrent.Executor

/**
 * Scrobbling to Last.fm and ListenBrainz (old Scrobbler, F1 user 12-01).
 *
 * A song counts once it has played for half its length or 4 minutes (songs over 30 s only), the services' own rule;
 * "now playing" goes out when a song starts. The device's songs (and YouTube Music's) count once a service
 * is connected; Spotify songs only with "Include Spotify songs" (off by default: Spotify can scrobble to Last.fm by
 * itself, and both would count the song twice).
 *
 * The user's own Last.fm API key and secret and ListenBrainz token are kept in [SecureVault] (CLAUDE.md: no one else's
 * keys); the Last.fm password is used once to get a session key and is never stored. Listens that couldn't be sent wait
 * (up to 500) and go with the next ones. The rules and the requests are the core's (core/siren-sources, scrobble), which
 * calls only the two services' HTTPS hosts; the keys go with each call and the core keeps none.
 */
class Scrobbler(
    private val prefs: SharedPreferences,
    http: Http,
    private val io: Executor,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val wall: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val K_LF_KEY = "lastfm_api_key"
        const val K_LF_SECRET = "lastfm_secret"
        const val K_LF_SESSION = "lastfm_session"
        const val P_LF_USER = "lastfm_user"
        const val K_LB_TOKEN = "listenbrainz_token"
        const val P_LB_USER = "listenbrainz_user"
        const val P_SPOTIFY = "scrobble_spotify"
        const val P_PENDING = "scrobble_pending"
    }

    private val net by lazy { http.net() }

    fun lastfmOn() = SecureVault.has(prefs, K_LF_SESSION)
    fun listenBrainzOn() = SecureVault.has(prefs, K_LB_TOKEN)
    fun lastfmUser(): String = prefs.getString(P_LF_USER, "").orEmpty()
    fun listenBrainzUser(): String = prefs.getString(P_LB_USER, "").orEmpty()
    fun includeSpotify() = prefs.getBoolean(P_SPOTIFY, false)
    fun setIncludeSpotify(on: Boolean) = prefs.edit().putBoolean(P_SPOTIFY, on).apply()
    /** "Last.fm, ListenBrainz", or null when none is connected (the Playback page's row). */
    fun connectedNames(): String? = listOfNotNull("Last.fm".takeIf { lastfmOn() }, "ListenBrainz".takeIf { listenBrainzOn() }).joinToString(", ").ifEmpty { null }

    // ---------------------------------------------------------------- following the player
    private val follow = ScrobbleFollow()

    /** Called by the player on every playback state (the song, whether it plays). */
    @Synchronized
    fun onState(t: Track?, playing: Boolean) {
        if (!lastfmOn() && !listenBrainzOn()) { follow.stop(); return }
        val song = t?.let { ScrobbleSong(it.id.value.wire(), it.title.wire(), it.artist.wire(), it.album.wire(), it.durationMs) }
        for (s in follow.onState(song, playing, includeSpotify(), clock(), wall())) when (s) {
            is ScrobbleStep.NowPlaying -> io.execute { runCatching { if (net.scrobbleNowPlaying(s.v1, keys())) lastfmGone() } }
            is ScrobbleStep.Listened -> {
                prefs.edit().putString(P_PENDING, queued(prefs.getString(P_PENDING, null), s.v1)).apply()
                if (flushing) late += s.v1
                flush()
            }
        }
    }

    // ---------------------------------------------------------------- sending
    fun pendingCount(): Int = scrobbleCount(prefs.getString(P_PENDING, null)).toInt()

    private fun keys() = ScrobbleKeys(
        lastfmOn(), SecureVault.get(prefs, K_LF_KEY), SecureVault.get(prefs, K_LF_SECRET), SecureVault.get(prefs, K_LF_SESSION),
        listenBrainzOn(), SecureVault.get(prefs, K_LB_TOKEN))

    /** Last.fm ended the session: disconnected. */
    private fun lastfmGone() = SecureVault.remove(prefs, K_LF_SESSION)

    private var flushing = false
    /** Listens that came while the others were being sent: what is left of those is written without them. */
    private val late = ArrayList<String>()

    private fun queued(waiting: String?, listen: String) = scrobbleQueued(waiting, listen, lastfmOn(), listenBrainzOn())

    /** Sends what waits; keeps what failed, and what came meanwhile. */
    fun flush() {
        synchronized(this) { if (flushing) return; flushing = true }
        io.execute {
            try {
                val waiting = synchronized(this) { late.clear(); prefs.getString(P_PENDING, null) }
                val sent = net.scrobbleWaiting(waiting, keys())
                if (sent.signedOut) lastfmGone()
                synchronized(this) { sent.left?.let { prefs.edit().putString(P_PENDING, late.fold(it, ::queued)).apply() } }
            } catch (_: Exception) {
            } finally { synchronized(this) { flushing = false } }
        }
    }

    // ---------------------------------------------------------------- Last.fm
    /**
     * Connects Last.fm with the user's own API key and secret, username and password (auth.getMobileSession over HTTPS).
     * [done] gets null when connected, else the reason; it runs on the [io] thread.
     */
    fun connectLastfm(apiKey: String, secret: String, user: String, password: String, done: (String?) -> Unit) = io.execute {
        val err = runCatching {
            SecureVault.put(prefs, K_LF_KEY, apiKey)
            SecureVault.put(prefs, K_LF_SECRET, secret)
            val s = net.lastfmSession(apiKey.wire(), secret.wire(), user.wire(), password.wire())
            SecureVault.put(prefs, K_LF_SESSION, s.session)
            prefs.edit().putString(P_LF_USER, s.user).apply()
        }.exceptionOrNull()?.let { e ->
            if ((e as? ScrobbleFailure.Refused)?.signedOut == true) lastfmGone()
            SecureVault.remove(prefs, K_LF_KEY); SecureVault.remove(prefs, K_LF_SECRET)
            why(e)
        }
        done(err)
    }

    private fun why(e: Throwable): String = (e as? ScrobbleFailure.Refused)?.why ?: e.message ?: "error"

    fun disconnectLastfm() {
        SecureVault.remove(prefs, K_LF_SESSION); SecureVault.remove(prefs, K_LF_KEY); SecureVault.remove(prefs, K_LF_SECRET)
        prefs.edit().remove(P_LF_USER).apply()
    }

    /** What the user connected on another of their devices, and is used here from now on. False: it could not be kept. */
    fun takeLastfm(apiKey: String, secret: String, session: String, user: String): Boolean {
        val kept = SecureVault.put(prefs, K_LF_KEY, apiKey) && SecureVault.put(prefs, K_LF_SECRET, secret) && SecureVault.put(prefs, K_LF_SESSION, session)
        if (kept) prefs.edit().putString(P_LF_USER, user).apply() else disconnectLastfm()
        return kept
    }

    fun takeListenBrainz(token: String, user: String): Boolean {
        val kept = SecureVault.put(prefs, K_LB_TOKEN, token)
        if (kept) prefs.edit().putString(P_LB_USER, user).apply() else disconnectListenBrainz()
        return kept
    }

    // ---------------------------------------------------------------- ListenBrainz
    /** Checks the token with ListenBrainz and keeps it; [done] gets null when it's good, else the reason. */
    fun connectListenBrainz(token: String, done: (String?) -> Unit) = io.execute {
        val err = runCatching {
            val user = net.listenbrainzUser(token.wire())
            SecureVault.put(prefs, K_LB_TOKEN, token)
            prefs.edit().putString(P_LB_USER, user).apply()
        }.exceptionOrNull()?.let(::why)
        done(err)
    }

    fun disconnectListenBrainz() {
        SecureVault.remove(prefs, K_LB_TOKEN)
        prefs.edit().remove(P_LB_USER).apply()
    }
}
