package com.oneuibook.prism

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

/**
 * Musixmatch through its official developer API with the user's own key (docs/LYRICS_DIRECTIVE_L1.md 4.3).
 *
 *  - Spotify songs are matched by ISRC (`track_isrc`), falling back to title + artist when the ISRC isn't found (C2).
 *  - The status inside the answer (`message.header.status_code`) is told apart (C3): 401 on a lyrics call = wrong key
 *    (no more calls until the key changes), 402 = quota used up (6 h pause), 401/403 on a subtitle call while the
 *    lyrics call works = the key has no synced lyrics (subtitle calls skipped for 7 days), 404 = not found.
 *    What is remembered lives in the `mxm_state` setting with the first 8 hex digits of the key's SHA-256; a new key
 *    clears it.
 *  - Call budget per song: subtitle then lyrics, each at most twice (ISRC, then title + artist on 404): at most 4,
 *    at most 2 once "no synced lyrics" is known, usually 1.
 *  - The copyright line and tracking URL of the answer go into the result (C4).
 *
 * The key is part of every request URL (the API requires it there), and request URLs are never logged or put in
 * exception messages ([LyricsNet] drops them).
 */
object Musixmatch {
    private const val BASE = "https://api.musixmatch.com/ws/1.1/"
    const val PREF_STATE = "mxm_state"
    const val LIMIT_PAUSE_MS = 6 * 60 * 60_000L
    const val NO_SUBTITLES_MS = 7 * 24 * 60 * 60_000L

    /** Replaced in tests. */
    @JvmField
    var clock: () -> Long = { System.currentTimeMillis() }

    /** Spotify track id → ISRC (null when unknown). Replaced in tests. */
    @JvmField
    var isrcLookup: (String) -> String? = { id -> spotifyIsrc(id) }

    private val isrcMemo = ConcurrentHashMap<String, String>()

    // ------------------------------------------------------------------------------------------- remembered state

    private class State(
        var keyHash: String = "",
        var badKey: Boolean = false,
        var limitUntil: Long = 0,
        var noSubUntil: Long = 0,
        var subOk: Boolean = false,
    )

    private val lock = Any()

    private fun keyHash(key: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder()
        for (i in 0 until 4) sb.append(String.format("%02x", d[i]))
        return sb.toString()
    }

    private fun loadState(c: Context, key: String): State {
        val h = keyHash(key)
        val raw = MainActivity.prefs(c).getString(PREF_STATE, null)
        val s = try {
            val o = JSONObject(raw ?: "{}")
            State(o.optString("k", ""), o.optBoolean("bad", false), o.optLong("limit", 0), o.optLong("nosub", 0), o.optBoolean("subok", false))
        } catch (e: Exception) { State() }
        if (s.keyHash != h) {
            val fresh = State(keyHash = h)
            saveState(c, fresh)
            return fresh
        }
        return s
    }

    private fun saveState(c: Context, s: State) {
        val o = JSONObject().put("k", s.keyHash).put("bad", s.badKey).put("limit", s.limitUntil).put("nosub", s.noSubUntil).put("subok", s.subOk)
        MainActivity.prefs(c).edit().putString(PREF_STATE, o.toString()).apply()
    }

    private fun update(c: Context, key: String, f: (State) -> Unit) {
        synchronized(lock) {
            val s = loadState(c, key)
            f(s)
            saveState(c, s)
        }
    }

    private fun state(c: Context, key: String): State = synchronized(lock) { loadState(c, key) }

    private fun ctxOf(c: Context?): Context? = c ?: Img.appContext

    private fun keyOf(c: Context): String? {
        val k = SecureVault.get(MainActivity.prefs(c), Lyrics.PREF_MXM_KEY)?.trim()
        return if (k.isNullOrEmpty()) null else k
    }

    /** Calls may go out now (a key, not known to be wrong, not in a quota pause). */
    private fun usable(c: Context, key: String): Boolean {
        val s = state(c, key)
        return !s.badKey && clock() >= s.limitUntil
    }

    /** The key is known to get synced lyrics (a subtitle call worked, and no "no synced lyrics" since). */
    @JvmStatic
    fun syncConfirmed(ctx: Context?): Boolean {
        val c = ctxOf(ctx) ?: return false
        val key = keyOf(c) ?: return false
        val s = state(c, key)
        return s.subOk && clock() >= s.noSubUntil && !s.badKey
    }

    /** The key is known to get no synced lyrics (for the next 7 days at most). */
    @JvmStatic
    fun syncMissing(ctx: Context?): Boolean {
        val c = ctxOf(ctx) ?: return false
        val key = keyOf(c) ?: return false
        return clock() < state(c, key).noSubUntil
    }

    // ------------------------------------------------------------------------------------------- requests

    /** `message.header.status_code` and `message.body`; status 0 when there was no usable answer. */
    class Reply(@JvmField val status: Int, @JvmField val body: JSONObject?)

    private fun call(method: String, params: String, key: String): Reply {
        val text = try {
            LyricsNet.get(BASE + method + "?" + params + "&apikey=" + Spotify.enc(key), 5500)
        } catch (e: Exception) {
            return Reply(0, null)
        } ?: return Reply(0, null)
        return try {
            val msg = JSONObject(text).optJSONObject("message") ?: return Reply(0, null)
            val st = msg.optJSONObject("header")?.optInt("status_code", 0) ?: 0
            Reply(st, msg.opt("body") as? JSONObject)
        } catch (e: Exception) {
            Reply(0, null)
        }
    }

    /** matcher.* by ISRC, then by title + artist only when the ISRC wasn't found (404). */
    private fun matcher(method: String, key: String, isrc: String?, artist: String, title: String, extra: String): Reply {
        if (!isrc.isNullOrEmpty()) {
            val r = call(method, "track_isrc=" + Spotify.enc(isrc) + extra, key)
            if (r.status != 404 || artist.isEmpty() || title.isEmpty()) return r
        }
        if (artist.isEmpty() || title.isEmpty()) return Reply(404, null)
        return call(method, "q_track=" + Spotify.enc(title) + "&q_artist=" + Spotify.enc(artist) + extra, key)
    }

    /** ISRC of a Spotify song: from the track, else one Web API call per song while the app runs. */
    @JvmStatic
    fun isrcOf(t: Player.Track?): String? {
        if (t == null) return null
        if (!t.isrc.isNullOrEmpty()) return t.isrc
        val id = t.id ?: return null
        if (LocalMusic.isLocal(t) || id.startsWith("local:") || id.isEmpty()) return null
        isrcMemo[id]?.let { return it.ifEmpty { null } }
        val got = try { isrcLookup(id)?.trim().orEmpty() } catch (e: Exception) { "" }
        isrcMemo[id] = got
        return got.ifEmpty { null }
    }

    private fun spotifyIsrc(id: String): String? =
        Spotify.callCached("/tracks/" + Spotify.enc(id)).optJSONObject("external_ids")?.optString("isrc", "")

    // ------------------------------------------------------------------------------------------- the lookup

    /** L1-C: the automatic lookup for one song. Worker thread. */
    @JvmStatic
    fun lookup(ctx: Context?, t: Player.Track?, artist: String, title: String, durMs: Long): Lyrics.Result? {
        val c = ctxOf(ctx) ?: return null
        val key = keyOf(c) ?: return null
        if (!usable(c, key)) return null
        val isrc = isrcOf(t)
        if (isrc == null && (artist.isEmpty() || title.isEmpty())) return null
        var subStatus = 0
        if (clock() >= state(c, key).noSubUntil) {
            val len = if (durMs > 0) "&f_subtitle_length=" + (durMs / 1000L) + "&f_subtitle_length_max_deviation=4" else ""
            val sub = matcher("matcher.subtitle.get", key, isrc, artist, title, "&subtitle_format=lrc$len")
            subStatus = sub.status
            if (sub.status == 402) { update(c, key) { it.limitUntil = clock() + LIMIT_PAUSE_MS }; return null }
            if (sub.status == 200) {
                val r = fromSubtitle(sub.body)
                if (r != null) { update(c, key) { it.subOk = true }; return r }
            }
        }
        val ly = matcher("matcher.lyrics.get", key, isrc, artist, title, "")
        return handleLyrics(c, key, ly, subStatus)
    }

    private fun handleLyrics(c: Context, key: String, ly: Reply, subStatus: Int): Lyrics.Result? {
        when (ly.status) {
            200 -> {
                if (subStatus == 401 || subStatus == 403) update(c, key) { it.noSubUntil = clock() + NO_SUBTITLES_MS; it.subOk = false }
                return fromLyrics(ly.body)
            }
            401 -> update(c, key) { it.badKey = true }
            402 -> update(c, key) { it.limitUntil = clock() + LIMIT_PAUSE_MS }
        }
        return null
    }

    private fun fromSubtitle(body: JSONObject?): Lyrics.Result? {
        val st = body?.optJSONObject("subtitle") ?: return null
        val r = Lyrics.parse(st.optString("subtitle_body", ""), "") ?: return null
        if (!r.synced) return null
        r.source = "Musixmatch"
        notes(st, r)
        return r
    }

    /** matcher/track.lyrics.get answer. The free plan's partial lyrics lose their notice lines: "Musixmatch (일부)". */
    private fun fromLyrics(body: JSONObject?): Lyrics.Result? {
        val ly = body?.optJSONObject("lyrics") ?: return null
        val text = ly.optString("lyrics_body", "")
        val partial = text.contains("NOT for Commercial use") || text.contains("*******")
        val sb = StringBuilder()
        for (line in text.split("\n")) {
            val s = line.trim()
            if (s.startsWith("*******") || s.matches(Regex("^\\(\\d+\\)$"))) continue
            sb.append(line).append('\n')
        }
        val r = Lyrics.parse("", sb.toString().trim()) ?: return null
        r.source = if (partial) "Musixmatch (일부)" else "Musixmatch"
        notes(ly, r)
        return r
    }

    /** C4: copyright line and tracking URL (made https: the app allows no cleartext traffic). */
    private fun notes(o: JSONObject, r: Lyrics.Result) {
        val cr = o.optString("lyrics_copyright", "").trim()
        if (cr.isNotEmpty()) r.copyright = cr
        var tk = o.optString("pixel_tracking_url", "").trim()
        if (tk.startsWith("http://")) tk = "https://" + tk.substring(7)
        if (tk.startsWith("https://")) r.trackingUrl = tk
    }

    // ------------------------------------------------------------------------------------------- candidates (C5)

    /** track.search candidates (needs a key). [freeQuery] replaces title + artist when given. Worker thread. */
    @JvmStatic
    fun candidates(ctx: Context?, artist: String, title: String, freeQuery: String?): List<LyricsCandidate> {
        val c = ctxOf(ctx) ?: return emptyList()
        val key = keyOf(c) ?: return emptyList()
        if (!usable(c, key)) return emptyList()
        val q = if (freeQuery != null) "q=" + Spotify.enc(freeQuery)
        else "q_track=" + Spotify.enc(title) + "&q_artist=" + Spotify.enc(artist)
        val r = call("track.search", "$q&page_size=10&f_has_lyrics=1", key)
        when (r.status) {
            401 -> { update(c, key) { it.badKey = true }; return emptyList() }
            402 -> { update(c, key) { it.limitUntil = clock() + LIMIT_PAUSE_MS }; return emptyList() }
            200 -> {}
            else -> return emptyList()
        }
        val list = r.body?.optJSONArray("track_list") ?: return emptyList()
        val out = ArrayList<LyricsCandidate>()
        for (i in 0 until list.length()) {
            val t = list.optJSONObject(i)?.optJSONObject("track") ?: continue
            val id = t.optLong("commontrack_id", 0)
            if (id <= 0) continue
            out.add(LyricsCandidate(Lyrics.SRC_MUSIXMATCH, id.toString(), t.optString("track_name", ""), t.optString("artist_name", ""),
                t.optString("album_name", ""), t.optLong("track_length", 0) * 1000L,
                if (t.optInt("has_subtitles", 0) == 1) LyricsCandidate.SYNC_YES else LyricsCandidate.SYNC_NO))
        }
        return out
    }

    /** One candidate's lyrics: track.subtitle.get unless the key is known to have no synced lyrics, else track.lyrics.get. */
    @JvmStatic
    fun load(ctx: Context?, cand: LyricsCandidate): Lyrics.Result? {
        val c = ctxOf(ctx) ?: return null
        val key = keyOf(c) ?: return null
        if (!usable(c, key)) return null
        val id = "commontrack_id=" + Spotify.enc(cand.id)
        var subStatus = 0
        if (clock() >= state(c, key).noSubUntil) {
            val sub = call("track.subtitle.get", "$id&subtitle_format=lrc", key)
            subStatus = sub.status
            if (sub.status == 402) { update(c, key) { it.limitUntil = clock() + LIMIT_PAUSE_MS }; return null }
            if (sub.status == 200) fromSubtitle(sub.body)?.let { r -> update(c, key) { it.subOk = true }; return r }
        }
        return handleLyrics(c, key, call("track.lyrics.get", id, key), subStatus)
    }

    // ------------------------------------------------------------------------------------------- key check

    enum class Check { OK_SYNC, OK_NO_SYNC, OK_SYNC_UNKNOWN, BAD_KEY, LIMIT, FAILED }

    /** [checkNow] on a worker thread; [cb] runs on the main thread. */
    @JvmStatic
    fun check(ctx: Context?, playing: Player.Track?, cb: Consumer<Check>) {
        Spotify.IO.execute {
            val r = try { checkNow(ctx, playing) } catch (e: Exception) { Check.FAILED }
            Spotify.MAIN.post { cb.accept(r) }
        }
    }

    /**
     * For the settings' "check key": one track.search (key and quota), and with a song playing one subtitle call for
     * it (synced lyrics allowed?). At most 2 calls. Worker thread.
     */
    @JvmStatic
    fun checkNow(ctx: Context?, playing: Player.Track?): Check {
        val c = ctxOf(ctx) ?: return Check.FAILED
        val key = keyOf(c) ?: return Check.FAILED
        val title = Lyrics.cleanTitle(playing?.name?.trim() ?: "")
        val artist = Lyrics.primaryArtist(playing?.artist)
        val s = call("track.search", "q_track=" + Spotify.enc(title.ifEmpty { "love" }) + "&page_size=1", key)
        when (s.status) {
            401 -> { update(c, key) { it.badKey = true }; return Check.BAD_KEY }
            402 -> { update(c, key) { it.limitUntil = clock() + LIMIT_PAUSE_MS }; return Check.LIMIT }
            200 -> update(c, key) { it.badKey = false; it.limitUntil = 0 }
            else -> return Check.FAILED
        }
        if (playing == null) return Check.OK_SYNC_UNKNOWN
        val isrc = isrcOf(playing)
        val q = if (isrc != null) "track_isrc=" + Spotify.enc(isrc)
        else if (title.isNotEmpty() && artist.isNotEmpty()) "q_track=" + Spotify.enc(title) + "&q_artist=" + Spotify.enc(artist)
        else return Check.OK_SYNC_UNKNOWN
        val sub = call("matcher.subtitle.get", "$q&subtitle_format=lrc", key)
        return when (sub.status) {
            200 -> { update(c, key) { it.subOk = true; it.noSubUntil = 0 }; Check.OK_SYNC }
            401, 403 -> { update(c, key) { it.subOk = false; it.noSubUntil = clock() + NO_SUBTITLES_MS }; Check.OK_NO_SYNC }
            402 -> { update(c, key) { it.limitUntil = clock() + LIMIT_PAUSE_MS }; Check.LIMIT }
            else -> Check.OK_SYNC_UNKNOWN
        }
    }
}
