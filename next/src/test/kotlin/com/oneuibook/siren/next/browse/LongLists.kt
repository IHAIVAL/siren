package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.spotify.SpotifyApi
import org.json.JSONArray
import org.json.JSONObject

/** The songs "$id-1" to "$id-[n]" as Spotify gives a list [at] of them: 50 a page, each page saying where the next one is. */
internal fun Fixtures.longList(at: String, songs: List<JSONObject>, page: Int = 50, entry: (JSONObject) -> JSONObject = { JSONObject().put("item", it) }): JSONObject {
    fun part(offset: Int) = JSONObject().put("items", JSONArray(songs.drop(offset).take(page).map(entry))).put("total", songs.size).put("offset", offset).put("limit", page)
        .put("next", if (offset + page < songs.size) "${SpotifyApi.API}$at?offset=${offset + page}&limit=$page" else JSONObject.NULL)
    for (o in page until songs.size step page) ok("$at?offset=$o&limit=$page", part(o).toString())
    ok("$at?limit=$page", part(0).toString())
    return part(0)
}

internal fun longSongs(id: String, n: Int) = (1..n).map { Fixtures.track("$id-$it", "곡 $it", "가수") }

/** A playlist of [songs], the user's own. */
internal fun Fixtures.longPlaylist(id: String, songs: List<JSONObject>): BrowseItem {
    val o = Fixtures.playlist(id, "긴 목록")
    ok("/playlists/$id", o.put("items", longList("/playlists/$id/items", songs)).toString())
    return BrowseItem("playlist", id, "spotify:playlist:$id", "긴 목록")
}
