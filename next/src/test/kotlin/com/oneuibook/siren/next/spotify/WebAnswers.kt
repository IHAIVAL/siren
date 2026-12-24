package com.oneuibook.siren.next.spotify

import org.json.JSONArray
import org.json.JSONObject

/** The web player's answers read one at a time, each through the plan of the path that asks for it. */
object WebAnswers {
    private const val ANY = "0000000000000000000000"

    private fun read(path: String, vararg parts: JSONObject) = SpotifyOpenMap.plan(path)!!.build(parts.asList())
    private fun at(limit: Int, offset: Int) = "limit=$limit&offset=$offset"

    fun artist(o: JSONObject) = read("/artists/$ANY", o)
    fun topTracks(o: JSONObject) = read("/artists/$ANY/top-tracks", o)
    fun related(o: JSONObject) = read("/artists/$ANY/related-artists", o)
    fun overview(o: JSONObject) = read("/artists/$ANY/overview", o)
    fun appearsOn(o: JSONObject, limit: Int, offset: Int) = read("/artists/$ANY/albums?include_groups=appears_on&${at(limit, offset)}", o)
    fun releases(parts: List<JSONObject>, id: String, limit: Int, offset: Int, kinds: Set<String> = setOf("album", "single", "compilation")) =
        read("/artists/$id/albums?include_groups=${kinds.joinToString(",")}&${at(limit, offset)}", *parts.toTypedArray())
    fun album(o: JSONObject, id: String) = read("/albums/$id", o)
    fun albumTracks(o: JSONObject, limit: Int, offset: Int) = read("/albums/$ANY/tracks?${at(limit, offset)}", o)
    fun search(o: JSONObject, types: Set<String>, limit: Int, offset: Int) = read("/search?type=${types.joinToString(",")}&${at(limit, offset)}&q=x", o)
    fun playlist(o: JSONObject, id: String, limit: Int, offset: Int) = read("/playlists/$id?${at(limit, offset)}", o)
    fun playlistItems(o: JSONObject, limit: Int, offset: Int, base: String) = read("$base?${at(limit, offset)}", o)
    fun home(o: JSONObject) = read("/me/home", o)
    fun made(o: JSONObject) = read("/me/made", o)
    fun libraryTracks(o: JSONObject, limit: Int, offset: Int) = read("/me/tracks?${at(limit, offset)}", o)
    fun libraryPage(o: JSONObject, limit: Int, offset: Int, base: String) =
        read(base + (if ('?' in base) "&" else "?") + at(limit, offset), o).let { it.optJSONObject("artists") ?: it }
}

/** One device of a `/me/player/devices` answer. */
fun deviceOf(o: JSONObject): Device? = SpotifyMapping.devices(JSONObject().put("devices", JSONArray().put(o))).singleOrNull()
