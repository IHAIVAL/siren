package com.oneuibook.prism

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

/** One lyrics candidate from a provider's search (L1-B2). */
class LyricsCandidate(
    /** A `Lyrics.SRC_*` provider id. */
    @JvmField val provider: String,
    /** The provider's own id (NetEase song id, QQ songmid, Kugou id, Musixmatch commontrack_id, LRCLIB id). */
    @JvmField val id: String,
    @JvmField val title: String,
    @JvmField val artist: String,
    @JvmField val album: String,
    /** Length in ms, 0 when unknown. */
    @JvmField val durationMs: Long,
    /** [SYNC_YES], [SYNC_NO] or [SYNC_UNKNOWN]. */
    @JvmField val synced: Int,
) {
    /** Kugou: the accesskey the download needs. */
    @JvmField var accessKey: String? = null
    /** LRCLIB: the lyrics come with the search answer. */
    @JvmField var syncedText: String? = null
    @JvmField var plainText: String? = null

    companion object {
        const val SYNC_UNKNOWN = -1
        const val SYNC_NO = 0
        const val SYNC_YES = 1
    }
}

/**
 * Lyrics search outside the automatic lookup: NetEase search with its fallback endpoint (L1-A3).
 */
object LyricsSearch {
    private const val TAG = "SirenLyrics"

    /**
     * NetEase song search. `api/search/get/web` first; when its `result` is not an object (it sometimes comes back as
     * an encrypted string) or has no `songs`, `api/cloudsearch/pc` once. Both answer shapes are read
     * (`duration`/`dt`, `artists`/`ar`). A request that got no answer is not repeated. Empty list when nothing.
     */
    @JvmStatic
    fun netEaseSongs(keyword: String): List<LyricsCandidate> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return emptyList()
        val first = try {
            LyricsNet.get("https://music.163.com/api/search/get/web?s=" + Spotify.enc(kw) + "&type=1&limit=10", 5500)
        } catch (e: Exception) {
            return emptyList()
        }
        parseNetEaseSongs(first)?.let {
            debugLog("netease search: web")
            return it
        }
        val second = try {
            LyricsNet.get("https://music.163.com/api/cloudsearch/pc?s=" + Spotify.enc(kw) + "&type=1&limit=10", 5500)
        } catch (e: Exception) {
            return emptyList()
        }
        val songs = parseNetEaseSongs(second) ?: return emptyList()
        debugLog("netease search: cloudsearch")
        return songs
    }

    /** Songs from either NetEase answer shape; null when the body has no `result` object with a `songs` array. */
    @JvmStatic
    fun parseNetEaseSongs(body: String?): List<LyricsCandidate>? {
        if (body == null) return null
        val o = try { JSONObject(body) } catch (e: Exception) { return null }
        val res = o.opt("result") as? JSONObject ?: return null
        val songs = res.optJSONArray("songs") ?: return null
        val out = ArrayList<LyricsCandidate>(songs.length())
        for (i in 0 until songs.length()) {
            val s = songs.optJSONObject(i) ?: continue
            val id = s.optLong("id", -1)
            if (id <= 0) continue
            val dur = if (s.has("duration")) s.optLong("duration", 0) else s.optLong("dt", 0)
            val artists = s.optJSONArray("artists") ?: s.optJSONArray("ar")
            val album = (s.optJSONObject("album") ?: s.optJSONObject("al"))?.optString("name", "") ?: ""
            out.add(LyricsCandidate(Lyrics.SRC_NETEASE, id.toString(), s.optString("name", ""), names(artists), album,
                dur, LyricsCandidate.SYNC_UNKNOWN))
        }
        return out
    }

    /** "A, B" from `[{"name": "A"}, {"name": "B"}]`. */
    internal fun names(a: JSONArray?): String {
        if (a == null) return ""
        val sb = StringBuilder()
        for (i in 0 until a.length()) {
            val n = a.optJSONObject(i)?.optString("name", "")?.trim().orEmpty()
            if (n.isEmpty()) continue
            if (sb.isNotEmpty()) sb.append(", ")
            sb.append(n)
        }
        return sb.toString()
    }

    /** Debug builds only; never the search words, a URL or lyrics. */
    private fun debugLog(msg: String) {
        if (BuildConfig.DEBUG) try { Log.d(TAG, msg) } catch (_: Throwable) {}
    }
}
