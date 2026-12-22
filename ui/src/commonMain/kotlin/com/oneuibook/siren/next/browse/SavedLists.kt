package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import org.json.JSONObject

/**
 * (API_MIN_PLAN C2) Whether an album is saved or an artist followed, read from the user's own kept lists (the library
 * reads the same ones) instead of asking Spotify about each one (`/me/library/contains` on every artist page and every
 * cover back). Off the main thread. A save or follow changed on another device shows when those lists are read again.
 */
object SavedLists {
    /** At most this many pages (50 each) of a list are read. */
    private const val PAGES = 20
    const val ALBUMS = "/me/albums?limit=50"
    const val ARTISTS = "/me/following?type=artist&limit=50"

    fun albumSaved(s: SpotifyBrowse, id: String): Boolean = has(s, ALBUMS, null, "album", id)

    fun artistFollowed(s: SpotifyBrowse, id: String): Boolean = has(s, ARTISTS, "artists", null, id)

    /** [id] among the items of the list at [first] and its next pages ([wrap]: the list is one object down; [inner]: each item holds the thing under this key). */
    private fun has(s: SpotifyBrowse, first: String, wrap: String?, inner: String?, id: String): Boolean {
        var path: String? = first
        var n = 0
        while (path != null && n++ < PAGES) {
            var o = s.get(path)
            if (wrap != null) o = o.optJSONObject(wrap) ?: return false
            val a = o.optJSONArray("items") ?: return false
            for (i in 0 until a.length()) {
                val it = a.optJSONObject(i) ?: continue
                val x: JSONObject = if (inner != null) it.optJSONObject(inner) ?: continue else it
                if (x.optString("id") == id) return true
            }
            path = o.optString("next").takeIf { it.isNotEmpty() && it != "null" }?.removePrefix(SpotifyApi.API)
        }
        return false
    }
}
