package com.oneuibook.siren.next.browse

import org.json.JSONArray
import org.json.JSONObject

/** The type of a YouTube Music artist's row (ytm/Ytm.TYPE_ARTIST). */
const val TYPE_YTM_ARTIST = "yartist"

/**
 * One entry of a browse list (playlist, album, artist, track, show, episode...), as the old app's Widgets.Item. Read from
 * the Spotify Web API's objects; list wrappers (`{track: …}`, `{item: …}`, `{album: …}`) are unwrapped by [Items.of].
 */
data class BrowseItem(
    val type: String,
    val id: String,
    val uri: String,
    val title: String,
    val subtitle: String = "",
    val image: String? = null,
    /** Large picture (detail headers, the 640px one). */
    val bigImage: String? = null,
    /** Songs in a playlist or album; -1 unknown. */
    val count: Int = -1,
    val durationMs: Long = 0,
    /** Album of a track (its uri, for playing the album from that song). */
    val albumUri: String = "",
    val albumName: String = "",
    val releaseDate: String = "",
    /** album / single / compilation (albums) */
    val albumType: String = "",
    val ownerId: String = "",
    val explicit: Boolean = false,
    val trackNumber: Int = 0,
    /** The disc its number is counted on; 0: not said. */
    val discNumber: Int = 0,
    val genres: List<String> = emptyList(),
    /** First artist of a song or album (the song menu's "go to artist" and the radio's name). */
    val artistUri: String = "",
    val artistName: String = "",
    /** All of a Spotify song's or album's artists, the first one first; empty: its list does not tell them apart ([ByLine]). */
    val artists: List<ByArtist> = emptyList(),
    /**
     * A Spotify song: whether its list says it can play for this account (the web player's "playability", the Web
     * API's is_playable); null when the list does not say. 2.8.2: 폴백 모드 looks a song that can't up before its turn.
     */
    val playable: Boolean? = null,
    /** When its list got it, epoch ms; 0: the list does not say. */
    val added: Long = 0,
    /** Who a playlist is of, by name, where its list says it ([subtitle] is its description first). */
    val ownerName: String = "",
) {
    // (폴백 모드: a Spotify song's name, for playing it from YouTube Music when Spotify can't; YtmFallback.saw)
    init {
        if (type == "track") sawSong(this)
    }

    val isTrack get() = type == "track"
    /** An artist: Spotify's, or YouTube Music's (ytm/Ytm.TYPE_ARTIST): drawn round, opens the artist page. */
    val isArtist get() = type == "artist" || type == TYPE_YTM_ARTIST
}

object Items {
    /** The image whose width is the smallest at least [prefer] px (Spotify lists them widest first). */
    fun image(o: JSONObject?, prefer: Int = 300): String? {
        if (o == null) return null
        var imgs = o.optJSONArray("images")
        if ((imgs == null || imgs.length() == 0) && o.optJSONObject("album") != null) imgs = o.optJSONObject("album")!!.optJSONArray("images")
        if (imgs == null || imgs.length() == 0) return null
        var best = imgs.optJSONObject(0)?.optString("url")?.ifEmpty { null }
        for (i in 0 until imgs.length()) {
            val im = imgs.optJSONObject(i) ?: continue
            val w = im.optInt("width", 0)
            if (w == 0 || w >= prefer) best = im.optString("url").ifEmpty { best }
        }
        return best
    }

    fun artists(o: JSONObject?): String = ByLine.of(byArtists(o))

    /** Everyone [o] (a song, an album) is by. */
    fun byArtists(o: JSONObject?): List<ByArtist> {
        val a = o?.optJSONArray("artists") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("name").isNotEmpty() }
            .map { ByArtist(it.optString("name"), it.optString("uri").ifEmpty { it.optString("id").let { id -> if (id.isEmpty()) "" else "spotify:artist:$id" } }) }
    }

    /** Playlist entries moved from "track" to "item" in the 2026 API; both are read. */
    fun entryTrack(o: JSONObject): JSONObject? = o.optJSONObject("item") ?: o.optJSONObject("track")

    /** Songs of a playlist or album object ("items" since 2026, "tracks" before). */
    fun total(o: JSONObject): Int = (o.optJSONObject("items") ?: o.optJSONObject("tracks"))?.optInt("total", -1) ?: -1

    private fun stripHtml(s: String): String =
        s.replace(Regex("<[^>]*>"), "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").trim()

    /** One object as an item; null when it has no id. */
    fun item(o: JSONObject?): BrowseItem? {
        if (o == null) return null
        var type = o.optString("type")
        var id = o.optString("id")
        var uri = o.optString("uri")
        if (id.isEmpty() && uri.startsWith("spotify:")) {
            val p = uri.split(":")
            if (p.size >= 3) { if (type.isEmpty()) type = p[1]; id = p[2] }
        }
        if (id.isEmpty()) return null
        if (uri.isEmpty() && type.isNotEmpty()) uri = "spotify:$type:$id"
        val sub = when (type) {
            "playlist" -> stripHtml(o.optString("description")).ifEmpty { o.optJSONObject("owner")?.optString("display_name") ?: "" }
            "album", "track" -> artists(o)
            "episode", "chapter" -> (o.optJSONObject("show") ?: o.optJSONObject("audiobook"))?.optString("name")
                ?: artists(o).ifEmpty { o.optString("release_date") }
            "show" -> o.optString("publisher")
            "audiobook" -> o.optJSONArray("authors")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("name")?.ifEmpty { null } }.joinToString(", ") }
                ?.ifEmpty { null } ?: o.optString("publisher")
            else -> ""
        }
        val album = o.optJSONObject("album")
        val genres = o.optJSONArray("genres")?.let { g -> (0 until g.length()).mapNotNull { g.optString(it).trim().ifEmpty { null } } } ?: emptyList()
        return BrowseItem(
            type = type, id = id, uri = uri, title = o.optString("name"), subtitle = sub,
            image = image(o, 300), bigImage = image(o, 640),
            count = when (type) { "playlist" -> total(o); "album" -> o.optInt("total_tracks", -1); else -> -1 },
            durationMs = o.optLong("duration_ms", 0),
            albumUri = album?.optString("uri") ?: "", albumName = album?.optString("name") ?: "",
            releaseDate = o.optString("release_date").ifEmpty { album?.optString("release_date") ?: "" },
            albumType = o.optString("album_group").ifEmpty { o.optString("album_type") },
            ownerId = o.optJSONObject("owner")?.optString("id") ?: "",
            ownerName = o.optJSONObject("owner")?.optString("display_name") ?: "",
            explicit = o.optBoolean("explicit"), trackNumber = o.optInt("track_number", 0), discNumber = o.optInt("disc_number", 0), genres = genres,
            artistUri = o.optJSONArray("artists")?.optJSONObject(0)?.optString("uri") ?: "",
            artistName = o.optJSONArray("artists")?.optJSONObject(0)?.optString("name") ?: "",
            artists = if (type == "album" || type == "track") byArtists(o) else emptyList(),
            playable = if (type == "track" && o.has("is_playable")) o.optBoolean("is_playable", true) else null,
        )
    }

    /** A list, each entry unwrapped from its list wrapper (saved songs, playlist entries, saved albums, episodes). */
    fun of(a: JSONArray?): List<BrowseItem> {
        if (a == null) return emptyList()
        val out = ArrayList<BrowseItem>(a.length())
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val t = when {
                o.optJSONObject("episode") != null && !o.has("type") -> o.optJSONObject("episode")
                o.optJSONObject("show") != null && !o.has("type") -> o.optJSONObject("show")
                o.has("track") || o.has("item") -> entryTrack(o)
                !o.has("type") && o.optJSONObject("album") != null -> o.optJSONObject("album")
                else -> o
            }
            val added = addedAt(o)
            item(t)?.let { out += if (added > 0) it.copy(added = added) else it }
        }
        return out
    }

    /** "2026-12-24T09:55:00Z", of a list's wrapper; playlists from before Spotify kept it have the year 1970. */
    private fun addedAt(o: JSONObject): Long =
        o.optString("added_at").takeIf { it.isNotEmpty() && it != "null" }?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0

    /** Songs only, each once, at most [max]. */
    fun tracksOf(a: JSONArray?, max: Int): List<BrowseItem> = of(a).filter { it.isTrack }.distinctBy { it.id }.take(max)

    /** The albums of a list of songs, each once (by id and by name + artists), at most [max]. */
    fun albumsOf(a: JSONArray?, max: Int): List<BrowseItem> {
        val al = JSONArray()
        if (a != null) for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val t = if (o.has("track") || o.has("item")) entryTrack(o) else o
            t?.optJSONObject("album")?.let { al.put(it) }
        }
        return distinctByName(of(al)).take(max)
    }

    /** Each entry once by id and by lower-case name + subtitle (the same record released twice). */
    fun distinctByName(l: List<BrowseItem>): List<BrowseItem> {
        val ids = HashSet<String>()
        val names = HashSet<String>()
        return l.filter { ids.add(it.id) && names.add(it.title.lowercase() + "|" + it.subtitle) }
    }

    /** Releases newest first (a release date sorts as text: "2024" < "2024-05" < "2024-05-01"). */
    fun newestFirst(l: List<BrowseItem>): List<BrowseItem> = l.sortedByDescending { it.releaseDate }
}
