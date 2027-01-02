package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import org.json.JSONArray
import org.json.JSONObject

/**
 * A playlist on Spotify that does what its editing endpoints are documented to do (developer.spotify.com, read 01-02): a song
 * goes out everywhere it is, a range goes before a place counted in the list as it is now, a version comes back. [songs]: their
 * numbers, "곡 n"; 0: one Spotify does not describe any more; under 0: a file of the user's.
 */
internal class SpotifyListFake(val id: String, songs: List<Int>, private val owner: String = "me", private val name: String = "드라이브") {
    var songs = songs
        private set
    private var version = 1
    /** What was asked to be changed. */
    val changes = ArrayList<String>()
    /** How many times its songs or its version were read. */
    var reads = 0
    /** In place of the next answers to a change; [lost]: the change is made all the same. */
    var refuse: (() -> HttpResponse)? = null
    var lost = false

    /** Changed by another app. */
    @Synchronized fun elsewhere(to: List<Int>) { songs = to; version++ }

    private fun entry(n: Int): JSONObject = JSONObject().put("item", when {
        n == 0 -> JSONObject.NULL
        n < 0 -> track("x", "곡 ${-n}", "나").put("id", JSONObject.NULL).put("uri", uri(n)).put("is_local", true)
        else -> track("s$n", "곡 $n", "가수 $n")
    })

    private fun pic(id: String) = JSONArray().put(JSONObject().put("url", "https://i.scdn.co/image/$id").put("width", 300).put("height", 300))
    private fun track(id: String, name: String, artist: String) = JSONObject().put("type", "track").put("id", id).put("uri", "spotify:track:$id").put("name", name).put("duration_ms", 201_000)
        .put("artists", JSONArray().put(JSONObject().put("name", artist).put("id", "ar_$artist").put("uri", "spotify:artist:ar_$artist")))
        .put("album", JSONObject().put("type", "album").put("id", "al_$id").put("uri", "spotify:album:al_$id").put("name", "Album $name").put("images", pic("al_$id"))
            .put("artists", JSONArray().put(JSONObject().put("name", artist))).put("release_date", "2024-03-01"))

    /** As it stands in the list of the user's playlists. */
    val card: JSONObject get() = JSONObject().put("type", "playlist").put("id", id).put("uri", "spotify:playlist:$id").put("name", name).put("description", "").put("images", pic(id))
        .put("owner", JSONObject().put("id", owner).put("display_name", owner)).put("items", JSONObject().put("total", songs.size))

    private fun page(offset: Int, limit: Int) = JSONObject().put("offset", offset).put("limit", limit).put("total", songs.size)
        .put("items", JSONArray(songs.drop(offset).take(limit).map(::entry)))
        .put("next", if (offset + limit < songs.size) "https://api.spotify.com/v1/playlists/$id/items?offset=${offset + limit}&limit=$limit" else JSONObject.NULL)

    /** Its answer to a request, null: not about it. */
    @Synchronized fun answer(method: String, path: String, body: String?): HttpResponse? {
        val at = "/playlists/$id"
        if (path != at && !path.startsWith("$at?") && !path.startsWith("$at/items")) return null
        val asked = path.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        fun ok(o: JSONObject) = HttpResponse(200, o.toString())
        fun bad(why: String) = HttpResponse(400, """{"error":{"status":400,"message":"$why"}}""")
        if (method == "GET") {
            reads++
            if (path.startsWith("$at/items")) return ok(page(asked["offset"]?.toInt() ?: 0, asked["limit"]?.toInt() ?: 20))
            if (asked["fields"] == "snapshot_id") return ok(JSONObject().put("snapshot_id", "v$version"))
            return ok(card.put("snapshot_id", "v$version").put("items", page(0, 100)))
        }
        val b = JSONObject(body!!)
        changes += "$method " + if (method == "DELETE") b.getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("uri").substringAfterLast(':') } }
            else "${b.getInt("range_start")}+${b.getInt("range_length")}>${b.getInt("insert_before")}"
        val no = refuse?.invoke()
        if (no != null && !lost) return no
        if (method == "DELETE") {
            val a = b.getJSONArray("items")
            val out = (0 until a.length()).map { a.getJSONObject(it).getString("uri") }.toSet()
            if (out.size > 100 || out.any { it.startsWith("spotify:local:") }) return bad("uris")
            songs = songs.filter { uri(it) !in out }
        } else {
            val from = b.getInt("range_start"); val n = b.getInt("range_length"); val to = b.getInt("insert_before")
            if (from < 0 || n < 1 || from + n > songs.size || to < 0 || to > songs.size) return bad("range")
            val held = songs.subList(from, from + n)
            songs = songs.subList(0, minOf(to, from)) + (if (to <= from) held + songs.subList(to, from) + songs.subList(from + n, songs.size)
                else songs.subList(from + n, maxOf(to, from + n)) + held + songs.subList(maxOf(to, from + n), songs.size))
        }
        version++
        return no ?: ok(JSONObject().put("snapshot_id", "v$version"))
    }

    companion object {
        fun uri(n: Int) = when { n == 0 -> ""; n < 0 -> "spotify:local:me::f${-n}:200"; else -> "spotify:track:s$n" }
    }
}
