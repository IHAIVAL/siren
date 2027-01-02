package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import org.json.JSONArray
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

    /** The whole list at [first] ([wrap] and [pages] as in [walk]). */
    fun all(s: SpotifyBrowse, first: String, wrap: String? = null, pages: Int = PAGES): List<BrowseItem> {
        val out = ArrayList<BrowseItem>()
        walk(s, first, wrap, pages) { out += Items.of(it); true }
        return out.distinctBy { it.uri }
    }

    /** Things of a list; [whole]: all of them, not up to a page that did not come. */
    class Rows<T>(private val rows: List<T>, val whole: Boolean) : List<T> by rows {
        fun <R> of(f: (List<T>) -> List<R>) = Rows(f(rows), whole)
    }

    /** My playlists as Spotify tells of them, to the end of the list; throws when not even its first page can be read. */
    fun playlists(s: SpotifyBrowse): Rows<JSONObject> {
        val out = LinkedHashMap<String, JSONObject>()
        val read = runCatching { walk(s, SpotifyBrowse.MY_PLAYLISTS, null) { a -> (0 until a.length()).mapNotNull(a::optJSONObject).forEach { out.putIfAbsent(it.optString("id"), it) }; true } }
        if (out.isEmpty()) read.getOrThrow()
        return Rows(out.values.toList(), read.getOrDefault(false))
    }

    /** My playlist [id] as Spotify tells of it in my list; null: it is not in it. */
    fun playlist(s: SpotifyBrowse, id: String): JSONObject? {
        var it: JSONObject? = null
        walk(s, SpotifyBrowse.MY_PLAYLISTS, null) { a -> it = (0 until a.length()).firstNotNullOfOrNull { i -> a.optJSONObject(i)?.takeIf { o -> o.optString("id") == id } }; it == null }
        return it
    }

    /** [id] among the items of the list at [first] and its next pages ([inner]: each item holds the thing under this key). */
    private fun has(s: SpotifyBrowse, first: String, wrap: String?, inner: String?, id: String): Boolean {
        var found = false
        walk(s, first, wrap) { a ->
            found = (0 until a.length()).any { i ->
                val it = a.optJSONObject(i)
                (if (inner != null) it?.optJSONObject(inner) else it)?.optString("id") == id
            }
            !found
        }
        return found
    }

    /** The pages of the list at [first], at most [pages], for as long as [page] says so ([wrap]: the list is one object down); true: to its end. */
    private fun walk(s: SpotifyBrowse, first: String, wrap: String?, pages: Int = PAGES, page: (JSONArray) -> Boolean): Boolean {
        var path: String? = first
        var n = 0
        while (path != null && n++ < pages) {
            var o = s.get(path)
            if (wrap != null) o = o.optJSONObject(wrap) ?: return false
            if (!page(o.optJSONArray("items") ?: return false)) return false
            path = o.optString("next").takeIf { it.isNotEmpty() && it != "null" }?.removePrefix(SpotifyApi.API)
        }
        return path == null
    }
}
