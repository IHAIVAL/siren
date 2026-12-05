package com.oneuibook.siren.next.scrobble

import android.content.SharedPreferences
import android.os.SystemClock
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.Executor

/**
 * Scrobbling to Last.fm and ListenBrainz (old Scrobbler, F1 user 12-01).
 *
 * A song counts once it has played for half its length or 4 minutes (songs over 30 s only), the services' own rule;
 * "now playing" goes out when a song starts. The device's songs (and Apple Music's, YouTube Music's) count once a service
 * is connected; Spotify songs only with "Include Spotify songs" (off by default: Spotify can scrobble to Last.fm by
 * itself, and both would count the song twice).
 *
 * The user's own Last.fm API key and secret and ListenBrainz token are kept in [SecureVault] (CLAUDE.md: no one else's
 * keys); the Last.fm password is used once to get a session key and is never stored. Listens that couldn't be sent wait
 * (up to [MAX_PENDING]) and go with the next ones. Only the two services' HTTPS hosts are ever called.
 */
class Scrobbler(
    private val prefs: SharedPreferences,
    private val http: Http,
    private val io: Executor,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val wall: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val LASTFM_API = "https://ws.audioscrobbler.com/2.0/"
        const val LB_API = "https://api.listenbrainz.org/1/"

        const val K_LF_KEY = "lastfm_api_key"
        const val K_LF_SECRET = "lastfm_secret"
        const val K_LF_SESSION = "lastfm_session"
        const val P_LF_USER = "lastfm_user"
        const val K_LB_TOKEN = "listenbrainz_token"
        const val P_LB_USER = "listenbrainz_user"
        const val P_SPOTIFY = "scrobble_spotify"
        const val P_PENDING = "scrobble_pending"
        const val MAX_PENDING = 500

        /** True when a song [durationMs] long, played for [playedMs], counts as a listen. */
        fun counts(durationMs: Long, playedMs: Long): Boolean =
            durationMs > 30_000L && (playedMs >= durationMs / 2 || playedMs >= 240_000L)

        /** Songs Siren scrobbles: every source's, Spotify's only with the setting on. */
        fun eligible(id: String, includeSpotify: Boolean): Boolean =
            if (id.startsWith(Source.SPOTIFY.prefix + ":")) includeSpotify else Source.ofPrefix(id.substringBefore(':')) != null

        /** "A, B" → "A": the services want the main artist (Spotify joins them with ", "). */
        fun firstArtist(s: String): String = s.indexOf(", ").let { if (it > 0) s.substring(0, it) else s }

        /** Last.fm's request signature: every parameter but format sorted by name, names and values run together, the secret, md5. */
        fun lastfmSig(params: Map<String, String>, secret: String): String {
            val sb = StringBuilder()
            for (k in params.keys.filter { it != "format" && it != "callback" }.sorted()) sb.append(k).append(params[k])
            sb.append(secret)
            return MessageDigest.getInstance("MD5").digest(sb.toString().toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        }

        fun lbPayload(type: String, items: List<JSONObject>): JSONObject {
            val arr = JSONArray()
            for (o in items) {
                val info = JSONObject().put("media_player", "Siren").put("submission_client", "Siren")
                if (o.optLong("dur") > 0) info.put("duration_ms", o.getLong("dur") * 1000L)
                if (o.optBoolean("spotify")) info.put("music_service", "spotify.com")
                val meta = JSONObject().put("artist_name", o.getString("artist")).put("track_name", o.getString("track")).put("additional_info", info)
                if (o.optString("album").isNotEmpty()) meta.put("release_name", o.getString("album"))
                val l = JSONObject().put("track_metadata", meta)
                if (type != "playing_now") l.put("listened_at", o.getLong("ts"))
                arr.put(l)
            }
            return JSONObject().put("listen_type", type).put("payload", arr)
        }

        fun isAllowedUrl(u: String): Boolean = u.startsWith(LASTFM_API) || u.startsWith(LB_API)
    }

    fun lastfmOn() = SecureVault.has(prefs, K_LF_SESSION)
    fun listenBrainzOn() = SecureVault.has(prefs, K_LB_TOKEN)
    fun lastfmUser(): String = prefs.getString(P_LF_USER, "").orEmpty()
    fun listenBrainzUser(): String = prefs.getString(P_LB_USER, "").orEmpty()
    fun includeSpotify() = prefs.getBoolean(P_SPOTIFY, false)
    fun setIncludeSpotify(on: Boolean) = prefs.edit().putBoolean(P_SPOTIFY, on).apply()
    /** "Last.fm, ListenBrainz", or null when none is connected (the Playback page's row). */
    fun connectedNames(): String? = listOfNotNull("Last.fm".takeIf { lastfmOn() }, "ListenBrainz".takeIf { listenBrainzOn() }).joinToString(", ").ifEmpty { null }

    // ---------------------------------------------------------------- following the player
    private var cur: Track? = null
    private var startedAtSec = 0L
    private var playedMs = 0L
    private var since = 0L
    private var sent = false

    /** Called by the player on every playback state (the song, whether it plays). */
    @Synchronized
    fun onState(t: Track?, playing: Boolean) {
        if (!lastfmOn() && !listenBrainzOn()) { cur = null; return }
        val now = clock()
        if (t?.id != cur?.id) {
            cur = t
            startedAtSec = wall() / 1000L
            playedMs = 0L
            sent = false
            since = if (playing) now else 0L
            if (t != null && playing && eligible(t.id.value, includeSpotify())) nowPlaying(t)
            return
        }
        if (playing && since == 0L) since = now
        if (!playing && since > 0L) { playedMs += now - since; since = 0L }
        val total = playedMs + if (since > 0L) now - since else 0L
        val s = cur ?: return
        if (!sent && eligible(s.id.value, includeSpotify()) && counts(s.durationMs, total)) {
            sent = true
            submit(s, startedAtSec)
        }
    }

    // ---------------------------------------------------------------- sending
    private fun item(t: Track, at: Long): JSONObject = JSONObject()
        .put("artist", firstArtist(t.artist)).put("track", t.title).put("album", t.album)
        .put("dur", t.durationMs / 1000L).put("ts", at).put("spotify", t.id.value.startsWith(Source.SPOTIFY.prefix + ":"))

    private fun pending(): JSONArray = runCatching { JSONArray(prefs.getString(P_PENDING, "[]")) }.getOrDefault(JSONArray())
    fun pendingCount(): Int = pending().length()

    private fun submit(t: Track, at: Long) {
        val p = pending()
        p.put(item(t, at).put("lf", !lastfmOn()).put("lb", !listenBrainzOn()))   // true = done (or not connected)
        while (p.length() > MAX_PENDING) p.remove(0)
        prefs.edit().putString(P_PENDING, p.toString()).apply()
        flush()
    }

    @Volatile private var flushing = false

    /** Sends what waits, Last.fm in batches of 50 and ListenBrainz in imports of 100; keeps what failed. */
    fun flush() {
        if (flushing) return
        flushing = true
        io.execute {
            try {
                val all = pending().let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
                if (all.isEmpty()) return@execute
                if (lastfmOn()) {
                    for (chunk in all.filter { !it.optBoolean("lf") }.chunked(50)) if (lastfmScrobble(chunk)) chunk.forEach { it.put("lf", true) } else break
                } else all.forEach { it.put("lf", true) }
                if (listenBrainzOn()) {
                    for (chunk in all.filter { !it.optBoolean("lb") }.chunked(100))
                        if (lbSubmit(if (chunk.size == 1) "single" else "import", chunk)) chunk.forEach { it.put("lb", true) } else break
                } else all.forEach { it.put("lb", true) }
                val left = JSONArray()
                all.filter { !(it.optBoolean("lf") && it.optBoolean("lb")) }.forEach { left.put(it) }
                prefs.edit().putString(P_PENDING, left.toString()).apply()
            } catch (_: Exception) {
            } finally { flushing = false }
        }
    }

    private fun nowPlaying(t: Track) {
        val o = item(t, 0)
        io.execute {
            runCatching {
                if (lastfmOn()) lastfmCall(linkedMapOf("method" to "track.updateNowPlaying", "artist" to o.getString("artist"),
                    "track" to o.getString("track"), "album" to o.getString("album"), "duration" to o.getLong("dur").toString()))
            }
            runCatching { if (listenBrainzOn()) lbSubmit("playing_now", listOf(o)) }
        }
    }

    // ---------------------------------------------------------------- Last.fm
    /** One signed POST; the JSON answer, or throws. Error 9 (session gone) disconnects Last.fm. */
    private fun lastfmCall(extra: Map<String, String>, withSession: Boolean = true): JSONObject {
        val key = SecureVault.get(prefs, K_LF_KEY) ?: error("no key")
        val secret = SecureVault.get(prefs, K_LF_SECRET) ?: error("no secret")
        val params = LinkedHashMap(extra)
        params["api_key"] = key
        if (withSession) params["sk"] = SecureVault.get(prefs, K_LF_SESSION) ?: error("no session")
        params["api_sig"] = lastfmSig(params, secret)
        params["format"] = "json"
        val body = params.entries.joinToString("&") { URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8") }
        val o = request("POST", LASTFM_API, "application/x-www-form-urlencoded", body, null)
        if (o.has("error")) {
            if (o.optInt("error") == 9) SecureVault.remove(prefs, K_LF_SESSION)
            error("Last.fm " + o.optInt("error") + " " + o.optString("message"))
        }
        return o
    }

    private fun lastfmScrobble(items: List<JSONObject>): Boolean = runCatching {
        val m = LinkedHashMap<String, String>()
        m["method"] = "track.scrobble"
        items.forEachIndexed { i, o ->
            m["artist[$i]"] = o.getString("artist"); m["track[$i]"] = o.getString("track")
            m["timestamp[$i]"] = o.getLong("ts").toString()
            if (o.optString("album").isNotEmpty()) m["album[$i]"] = o.getString("album")
            if (o.optLong("dur") > 0) m["duration[$i]"] = o.getLong("dur").toString()
        }
        lastfmCall(m)
    }.isSuccess

    /**
     * Connects Last.fm with the user's own API key and secret, username and password (auth.getMobileSession over HTTPS).
     * [done] gets null when connected, else the reason; it runs on the [io] thread.
     */
    fun connectLastfm(apiKey: String, secret: String, user: String, password: String, done: (String?) -> Unit) = io.execute {
        val err = runCatching {
            SecureVault.put(prefs, K_LF_KEY, apiKey)
            SecureVault.put(prefs, K_LF_SECRET, secret)
            val o = lastfmCall(linkedMapOf("method" to "auth.getMobileSession", "username" to user, "password" to password), withSession = false)
            val s = o.optJSONObject("session")
            val sk = s?.optString("key").orEmpty().ifEmpty { error("no session") }
            SecureVault.put(prefs, K_LF_SESSION, sk)
            prefs.edit().putString(P_LF_USER, s?.optString("name")?.ifEmpty { null } ?: user).apply()
        }.exceptionOrNull()?.let { e -> SecureVault.remove(prefs, K_LF_KEY); SecureVault.remove(prefs, K_LF_SECRET); e.message ?: "error" }
        done(err)
    }

    fun disconnectLastfm() {
        SecureVault.remove(prefs, K_LF_SESSION); SecureVault.remove(prefs, K_LF_KEY); SecureVault.remove(prefs, K_LF_SECRET)
        prefs.edit().remove(P_LF_USER).apply()
    }

    // ---------------------------------------------------------------- ListenBrainz
    private fun lbSubmit(type: String, items: List<JSONObject>): Boolean = runCatching {
        val token = SecureVault.get(prefs, K_LB_TOKEN) ?: error("no token")
        request("POST", LB_API + "submit-listens", "application/json", lbPayload(type, items).toString(), "Token $token").optString("status") == "ok"
    }.getOrDefault(false)

    /** Checks the token with ListenBrainz and keeps it; [done] gets null when it's good, else the reason. */
    fun connectListenBrainz(token: String, done: (String?) -> Unit) = io.execute {
        val err = runCatching {
            val o = request("GET", LB_API + "validate-token", null, null, "Token $token")
            if (!o.optBoolean("valid")) error(o.optString("message", "invalid token"))
            SecureVault.put(prefs, K_LB_TOKEN, token)
            prefs.edit().putString(P_LB_USER, o.optString("user_name")).apply()
        }.exceptionOrNull()?.let { it.message ?: "error" }
        done(err)
    }

    fun disconnectListenBrainz() {
        SecureVault.remove(prefs, K_LB_TOKEN)
        prefs.edit().remove(P_LB_USER).apply()
    }

    // ---------------------------------------------------------------- HTTP (these two hosts only, HTTPS)
    private fun request(method: String, url: String, type: String?, body: String?, auth: String?): JSONObject {
        require(isAllowedUrl(url)) { "host" }
        val h = LinkedHashMap<String, String>()
        h["User-Agent"] = "Siren"
        if (auth != null) h["Authorization"] = auth
        if (type != null) h["Content-Type"] = "$type; charset=utf-8"
        val r = http.request(method, url, h, body)
        val o = runCatching { JSONObject(r.body) }.getOrDefault(JSONObject())
        if (r.code !in 200..299 && !o.has("error")) o.put("error", r.code).put("message", "HTTP ${r.code}")
        if (r.code !in 200..299 && url.startsWith(LB_API)) error(o.optString("error", "HTTP ${r.code}"))
        return o
    }
}
