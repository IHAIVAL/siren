package com.oneuibook.siren.next.ytm

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * A YouTube Music song's Lyrics tab (upstream Prism YouTubeMusic.lyricsText, MIT, 2787891): the song's `next` answer
 * names the tab's page (browse id "MPLY…" and its params); that page holds the lines, timed (`timedLyricsData`, given
 * back as LRC) or as plain text (`musicDescriptionShelfRenderer`). The account's headers go along when signed in, as
 * with every [YtmCatalog] call. Blocking: call from a worker thread. Null when the song has no lyrics or a call failed.
 */
object YtmLyrics {
    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

    fun read(catalog: YtmCatalog, videoId: String): String? {
        if (!VIDEO_ID.matches(videoId)) return null
        val next = runCatching { catalog.call("next", JSONObject().put("videoId", videoId).put("isAudioOnly", true)) }.getOrNull() ?: return null
        val (browseId, params) = tab(next) ?: return null
        val body = JSONObject().put("browseId", browseId)
        if (!params.isNullOrEmpty()) body.put("params", params)
        val page = runCatching { catalog.call("browse", body) }.getOrNull() ?: return null
        return text(page)
    }

    /** The Lyrics tab's browse id and params in a `next` answer, or null when the song has none. */
    fun tab(next: JSONObject): Pair<String, String?>? {
        val tabs = ArrayList<JSONObject>()
        collect(next, "tabRenderer", tabs)
        for (t in tabs) {
            val be = first(t, "browseEndpoint") ?: continue
            val id = be.optString("browseId", "")
            if (id.startsWith("MPLY")) return id to be.optString("params", "").ifEmpty { null }
        }
        return null
    }

    /** The lyrics page's lines: LRC when timed, else the plain text; null when it has none. */
    fun text(page: JSONObject): String? {
        val td = array(page, "timedLyricsData")
        if (td != null && td.length() > 0) {
            val lrc = StringBuilder()
            for (i in 0 until td.length()) {
                val l = td.optJSONObject(i) ?: continue
                val line = l.optString("lyricLine", "").trim()
                val ms = l.optJSONObject("cueRange")?.optLong("startTimeMilliseconds", -1) ?: -1
                if (line.isEmpty() || ms < 0) continue
                lrc.append(String.format(Locale.US, "[%02d:%02d.%02d]%s\n", ms / 60000, (ms / 1000) % 60, (ms % 1000) / 10, line))
            }
            if (lrc.isNotEmpty()) return lrc.toString()
        }
        val runs = first(page, "musicDescriptionShelfRenderer")?.optJSONObject("description")?.optJSONArray("runs") ?: return null
        val plain = (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }.trim()
        return plain.ifEmpty { null }
    }

    private fun collect(node: Any?, key: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> node.keys().forEach { k -> val v = node.opt(k); if (k == key && v is JSONObject) out += v; collect(v, key, out) }
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), key, out)
        }
    }

    private fun first(node: Any?, key: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                (node.opt(key) as? JSONObject)?.let { return it }
                node.keys().forEach { k -> first(node.opt(k), key)?.let { return it } }
            }
            is JSONArray -> for (i in 0 until node.length()) first(node.opt(i), key)?.let { return it }
        }
        return null
    }

    private fun array(node: Any?, key: String): JSONArray? {
        when (node) {
            is JSONObject -> {
                (node.opt(key) as? JSONArray)?.let { return it }
                node.keys().forEach { k -> array(node.opt(k), key)?.let { return it } }
            }
            is JSONArray -> for (i in 0 until node.length()) array(node.opt(i), key)?.let { return it }
        }
        return null
    }
}
