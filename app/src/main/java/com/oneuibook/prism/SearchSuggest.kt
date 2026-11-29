package com.oneuibook.prism

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.function.Consumer

/**
 * Remote search-box suggestions, independent of the music source (moved out of the removed YouTube Music code).
 * Uses Google's public suggest endpoint with the music-video dataset (`ds=yt`), which gives song and artist names.
 */
object SearchSuggest {
    private const val MAX = 8

    /** Replaced in tests; returns the response body or null. */
    @JvmField
    var transport: (String) -> String? = ::httpGet

    @JvmStatic
    fun fetch(query: String?, cb: Consumer<List<String>>) {
        val q = query?.trim().orEmpty()
        if (q.isEmpty()) {
            Spotify.MAIN.post { cb.accept(emptyList()) }
            return
        }
        Spotify.IO.execute {
            val out = try {
                val hl = Locale.getDefault().language.ifEmpty { "ko" }
                val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=" +
                    Spotify.enc(hl) + "&q=" + Spotify.enc(q)
                transport(url)?.let { parse(it) } ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
            Spotify.MAIN.post { cb.accept(out) }
        }
    }

    /** `["query", ["suggestion 1", "suggestion 2", ...], ...]` → up to 8 distinct, non-blank suggestions. */
    @JvmStatic
    fun parse(body: String): List<String> {
        val arr = JSONArray(body).optJSONArray(1) ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "").trim()
            if (s.isNotEmpty() && s !in out) out.add(s)
            if (out.size >= MAX) break
        }
        return out
    }

    private fun httpGet(url: String): String? {
        val h = URL(url).openConnection() as HttpURLConnection
        h.instanceFollowRedirects = false
        h.connectTimeout = 3500
        h.readTimeout = 4500
        return try {
            if (h.responseCode == 200) Spotify.read(h.inputStream) else null
        } finally {
            h.disconnect()
        }
    }
}
