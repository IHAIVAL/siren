package com.oneuibook.prism

import android.content.Context
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Scrobbling to Last.fm and ListenBrainz (F1, user 2026-12-01).
 *
 * A song counts once it has played for half its length or 4 minutes (songs over 30 s only), the services' own rule;
 * "now playing" goes out when a song starts. Songs on the device always count once a service is connected; Spotify
 * songs only with "Include Spotify songs" (off by default: Spotify can scrobble to Last.fm by itself, and both would
 * count the song twice). Podcasts don't count.
 *
 * The user's own Last.fm API key and secret and ListenBrainz token are kept in SecureVault (CLAUDE.md: no one else's
 * keys); the Last.fm password is used once to get a session key and isn't stored. Listens that couldn't be sent wait
 * (up to [MAX_PENDING]) and go with the next ones.
 */
object Scrobbler {
    const val LASTFM_API = "https://ws.audioscrobbler.com/2.0/"
    const val LB_API = "https://api.listenbrainz.org/1/"

    const val K_LF_KEY = "lastfm_api_key"
    const val K_LF_SECRET = "lastfm_secret"
    const val K_LF_SESSION = "lastfm_session"
    const val P_LF_USER = "lastfm_user"
    const val K_LB_TOKEN = "listenbrainz_token"
    const val P_LB_USER = "listenbrainz_user"
    const val P_SPOTIFY = "scrobble_spotify"
    private const val P_PENDING = "scrobble_pending"
    const val MAX_PENDING = 500

    private var app: Context? = null

    @JvmStatic
    fun init(c: Context) {
        if (app != null) return
        app = c.applicationContext
        Player.listeners.add(Runnable { observe() })
        Player.trackListeners.add(Runnable { observe() })
        if (pendingCount(c) > 0) flush(c)
    }

    @JvmStatic fun lastfmOn(c: Context): Boolean = SecureVault.has(MainActivity.prefs(c), K_LF_SESSION)
    @JvmStatic fun listenBrainzOn(c: Context): Boolean = SecureVault.has(MainActivity.prefs(c), K_LB_TOKEN)
    @JvmStatic fun includeSpotify(c: Context): Boolean = MainActivity.prefs(c).getBoolean(P_SPOTIFY, false)

    // ---------------------------------------------------------------- the rule
    /** True when a song [durationMs] long, played for [playedMs], counts as a listen. Pure, for tests. */
    @JvmStatic
    fun counts(durationMs: Long, playedMs: Long): Boolean =
        durationMs > 30_000L && (playedMs >= durationMs / 2 || playedMs >= 240_000L)

    /** Songs Siren scrobbles: on-device ones, and Spotify songs with the setting on; never episodes. */
    @JvmStatic
    fun eligible(uri: String?, includeSpotify: Boolean): Boolean = when {
        uri == null -> false
        uri.startsWith("content://") -> true
        uri.startsWith("spotify:track:") -> includeSpotify
        else -> false
    }

    // ---------------------------------------------------------------- following the player
    private var curId: String? = null
    private var cur: Player.Track? = null
    private var startedAtSec = 0L
    private var playedMs = 0L
    private var since = 0L
    private var sent = false

    private fun observe() {
        val c = app ?: return
        if (!lastfmOn(c) && !listenBrainzOn(c)) { curId = null; return }
        val t = Player.track
        val now = SystemClock.elapsedRealtime()
        if (t?.id != curId) {
            curId = t?.id
            cur = t
            startedAtSec = System.currentTimeMillis() / 1000L
            playedMs = 0L
            sent = false
            since = if (Player.playing) now else 0L
            if (t != null && Player.playing && eligible(t.uri, includeSpotify(c))) nowPlaying(c, t)
            return
        }
        if (Player.playing && since == 0L) since = now
        if (!Player.playing && since > 0L) { playedMs += now - since; since = 0L }
        val total = playedMs + if (since > 0L) now - since else 0L
        val s = cur ?: return
        if (!sent && eligible(s.uri, includeSpotify(c)) && counts(s.duration, total)) {
            sent = true
            submit(c, s, startedAtSec)
        }
    }

    // ---------------------------------------------------------------- sending
    private fun item(t: Player.Track, at: Long): JSONObject = JSONObject()
        .put("artist", firstArtist(t.artist)).put("track", t.name ?: "").put("album", t.album ?: "")
        .put("dur", t.duration / 1000L).put("ts", at).put("spotify", t.uri?.startsWith("spotify:") == true)

    /** "A, B" → "A": the services want the main artist (Spotify joins them with ", "). */
    @JvmStatic
    fun firstArtist(s: String?): String {
        val a = s ?: return ""
        val i = a.indexOf(", ")
        return if (i > 0) a.substring(0, i) else a
    }

    private fun submit(c: Context, t: Player.Track, at: Long) {
        val p = MainActivity.prefs(c)
        val pending = try { JSONArray(p.getString(P_PENDING, "[]")) } catch (_: Exception) { JSONArray() }
        val o = item(t, at)
        o.put("lf", !lastfmOn(c)).put("lb", !listenBrainzOn(c))   // true = done (or not connected)
        pending.put(o)
        while (pending.length() > MAX_PENDING) pending.remove(0)
        p.edit().putString(P_PENDING, pending.toString()).apply()
        flush(c)
    }

    @Volatile private var flushing = false

    /** Sends what waits, Last.fm in batches of 50 and ListenBrainz in one import; keeps what failed. */
    @JvmStatic
    fun flush(c: Context) {
        if (flushing) return
        flushing = true
        val app = c.applicationContext
        Spotify.IO.execute {
            try {
                val p = MainActivity.prefs(app)
                val pending = try { JSONArray(p.getString(P_PENDING, "[]")) } catch (_: Exception) { JSONArray() }
                if (pending.length() == 0) return@execute
                val all = (0 until pending.length()).map { pending.getJSONObject(it) }
                if (lastfmOn(app)) {
                    val todo = all.filter { !it.optBoolean("lf") }
                    for (chunk in todo.chunked(50)) {
                        if (lastfmScrobble(app, chunk)) chunk.forEach { it.put("lf", true) } else break
                    }
                } else all.forEach { it.put("lf", true) }
                if (listenBrainzOn(app)) {
                    val todo = all.filter { !it.optBoolean("lb") }
                    for (chunk in todo.chunked(100)) {
                        if (lbSubmit(app, if (chunk.size == 1) "single" else "import", chunk)) chunk.forEach { it.put("lb", true) } else break
                    }
                } else all.forEach { it.put("lb", true) }
                val left = JSONArray()
                all.filter { !(it.optBoolean("lf") && it.optBoolean("lb")) }.forEach { left.put(it) }
                p.edit().putString(P_PENDING, left.toString()).apply()
            } catch (_: Exception) {
            } finally { flushing = false }
        }
    }

    @JvmStatic fun pendingCount(c: Context): Int =
        try { JSONArray(MainActivity.prefs(c).getString(P_PENDING, "[]")).length() } catch (_: Exception) { 0 }

    private fun nowPlaying(c: Context, t: Player.Track) {
        val app = c.applicationContext
        val o = item(t, 0)
        Spotify.IO.execute {
            try {
                if (lastfmOn(app)) {
                    lastfmCall(app, linkedMapOf("method" to "track.updateNowPlaying", "artist" to o.getString("artist"),
                        "track" to o.getString("track"), "album" to o.getString("album"), "duration" to o.getLong("dur").toString()))
                }
                if (listenBrainzOn(app)) lbSubmit(app, "playing_now", listOf(o))
            } catch (_: Exception) {}
        }
    }

    // ---------------------------------------------------------------- Last.fm
    /** The request signature: every parameter (but format) sorted by name, names and values run together, the secret, md5. */
    @JvmStatic
    fun lastfmSig(params: Map<String, String>, secret: String): String {
        val sb = StringBuilder()
        for (k in params.keys.filter { it != "format" && it != "callback" }.sorted()) sb.append(k).append(params[k])
        sb.append(secret)
        val d = MessageDigest.getInstance("MD5").digest(sb.toString().toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }
    }

    /** One signed POST; returns the JSON answer, or throws. Error 9 (session gone) disconnects Last.fm. */
    private fun lastfmCall(c: Context, extra: Map<String, String>, withSession: Boolean = true): JSONObject {
        val p = MainActivity.prefs(c)
        val key = SecureVault.get(p, K_LF_KEY) ?: throw IllegalStateException("no key")
        val secret = SecureVault.get(p, K_LF_SECRET) ?: throw IllegalStateException("no secret")
        val params = LinkedHashMap<String, String>()
        params.putAll(extra)
        params["api_key"] = key
        if (withSession) params["sk"] = SecureVault.get(p, K_LF_SESSION) ?: throw IllegalStateException("no session")
        params["api_sig"] = lastfmSig(params, secret)
        params["format"] = "json"
        val body = params.entries.joinToString("&") { URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8") }
        val o = post(LASTFM_API, "application/x-www-form-urlencoded", body, null)
        if (o.has("error")) {
            if (o.optInt("error") == 9) { SecureVault.remove(p, K_LF_SESSION) }
            throw IllegalStateException("lastfm " + o.optInt("error") + " " + o.optString("message"))
        }
        return o
    }

    private fun lastfmScrobble(c: Context, items: List<JSONObject>): Boolean = try {
        val m = LinkedHashMap<String, String>()
        m["method"] = "track.scrobble"
        items.forEachIndexed { i, o ->
            m["artist[$i]"] = o.getString("artist"); m["track[$i]"] = o.getString("track")
            m["timestamp[$i]"] = o.getLong("ts").toString()
            if (o.optString("album").isNotEmpty()) m["album[$i]"] = o.getString("album")
            if (o.optLong("dur") > 0) m["duration[$i]"] = o.getLong("dur").toString()
        }
        lastfmCall(c, m); true
    } catch (_: Exception) { false }

    /**
     * Connects Last.fm with the user's own API key and secret and their username and password (auth.getMobileSession,
     * over HTTPS). Runs [done] on the main thread with null when connected, else the reason.
     */
    @JvmStatic
    fun connectLastfm(c: Context, apiKey: String, secret: String, user: String, password: String, done: java.util.function.Consumer<String?>) {
        val app = c.applicationContext
        Spotify.IO.execute {
            var err: String? = null
            try {
                val p = MainActivity.prefs(app)
                SecureVault.put(p, K_LF_KEY, apiKey)
                SecureVault.put(p, K_LF_SECRET, secret)
                val o = lastfmCall(app, linkedMapOf("method" to "auth.getMobileSession", "username" to user, "password" to password), withSession = false)
                val sk = o.optJSONObject("session")?.optString("key").orEmpty()
                if (sk.isEmpty()) throw IllegalStateException("no session")
                SecureVault.put(p, K_LF_SESSION, sk)
                p.edit().putString(P_LF_USER, o.optJSONObject("session")?.optString("name") ?: user).apply()
            } catch (e: Exception) {
                err = e.message ?: "error"
                val p = MainActivity.prefs(app)
                SecureVault.remove(p, K_LF_KEY); SecureVault.remove(p, K_LF_SECRET)
            }
            Spotify.MAIN.post { done.accept(err) }
        }
    }

    @JvmStatic
    fun disconnectLastfm(c: Context) {
        val p = MainActivity.prefs(c)
        SecureVault.remove(p, K_LF_SESSION); SecureVault.remove(p, K_LF_KEY); SecureVault.remove(p, K_LF_SECRET)
        p.edit().remove(P_LF_USER).apply()
    }

    // ---------------------------------------------------------------- ListenBrainz
    @JvmStatic
    fun lbPayload(type: String, items: List<JSONObject>): JSONObject {
        val arr = JSONArray()
        for (o in items) {
            val info = JSONObject().put("media_player", "Siren").put("submission_client", "Siren")
            if (o.optLong("dur") > 0) info.put("duration_ms", o.getLong("dur") * 1000L)
            if (o.optBoolean("spotify")) info.put("music_service", "spotify.com")
            val meta = JSONObject().put("artist_name", o.getString("artist")).put("track_name", o.getString("track"))
                .put("additional_info", info)
            if (o.optString("album").isNotEmpty()) meta.put("release_name", o.getString("album"))
            val l = JSONObject().put("track_metadata", meta)
            if (type != "playing_now") l.put("listened_at", o.getLong("ts"))
            arr.put(l)
        }
        return JSONObject().put("listen_type", type).put("payload", arr)
    }

    private fun lbSubmit(c: Context, type: String, items: List<JSONObject>): Boolean = try {
        val token = SecureVault.get(MainActivity.prefs(c), K_LB_TOKEN) ?: throw IllegalStateException()
        val o = post(LB_API + "submit-listens", "application/json", lbPayload(type, items).toString(), "Token $token")
        o.optString("status") == "ok"
    } catch (_: Exception) { false }

    /** Checks the token with ListenBrainz and keeps it; [done] gets null when it's good, else the reason. */
    @JvmStatic
    fun connectListenBrainz(c: Context, token: String, done: java.util.function.Consumer<String?>) {
        val app = c.applicationContext
        Spotify.IO.execute {
            var err: String? = null
            try {
                val o = get(LB_API + "validate-token", "Token $token")
                if (!o.optBoolean("valid")) throw IllegalStateException(o.optString("message", "invalid token"))
                val p = MainActivity.prefs(app)
                SecureVault.put(p, K_LB_TOKEN, token)
                p.edit().putString(P_LB_USER, o.optString("user_name")).apply()
            } catch (e: Exception) { err = e.message ?: "error" }
            Spotify.MAIN.post { done.accept(err) }
        }
    }

    @JvmStatic
    fun disconnectListenBrainz(c: Context) {
        val p = MainActivity.prefs(c)
        SecureVault.remove(p, K_LB_TOKEN)
        p.edit().remove(P_LB_USER).apply()
    }

    // ---------------------------------------------------------------- HTTP (these two hosts only, HTTPS)
    @JvmStatic
    fun isAllowedUrl(u: String): Boolean = u.startsWith(LASTFM_API) || u.startsWith(LB_API)

    private fun post(url: String, type: String, body: String, auth: String?): JSONObject = request("POST", url, type, body, auth)
    private fun get(url: String, auth: String?): JSONObject = request("GET", url, null, null, auth)

    private fun request(method: String, url: String, type: String?, body: String?, auth: String?): JSONObject {
        require(isAllowedUrl(url)) { "host" }
        val h = URL(url).openConnection() as HttpURLConnection
        try {
            h.requestMethod = method
            h.connectTimeout = 10_000
            h.readTimeout = 15_000
            h.setRequestProperty("User-Agent", "Siren")
            if (auth != null) h.setRequestProperty("Authorization", auth)
            if (body != null) {
                h.doOutput = true
                h.setRequestProperty("Content-Type", "$type; charset=utf-8")
                h.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = h.responseCode
            val s = (if (code in 200..299) h.inputStream else h.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val o = try { JSONObject(s) } catch (_: Exception) { JSONObject() }
            if (code !in 200..299 && !o.has("error")) o.put("error", code).put("message", "HTTP $code")
            if (code !in 200..299 && url.startsWith(LB_API)) throw IllegalStateException(o.optString("error", "HTTP $code"))
            return o
        } finally { h.disconnect() }
    }
}
