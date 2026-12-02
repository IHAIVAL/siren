package com.oneuibook.prism

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Developer-API catalog paths as the web player's pathfinder queries, and their answers back in the developer API's shape
 * (see [SpotifyOpen]). Shapes read from open.spotify.com on CI, 2026-12-02 (`u1-shots/probe/spotify-web/a91e008`).
 *
 * Covered: `/artists/{id}` (profile), `/artists/{id}/top-tracks`, `/artists/{id}/related-artists`,
 * `/artists/{id}/albums` (own releases page by page; appears-on from the profile), `/albums/{id}`, `/albums/{id}/tracks`,
 * `/search` (tracks, artists, albums, playlists). Not covered (no query seen for it): `/tracks/{id}`.
 */
object SpotifyOpenMap {
    /** Hashes seen on 2026-12-02; the page's own newer ones replace them (SpotifyOpen learns them as it runs). */
    @JvmField val DEFAULT_HASHES: Map<String, String> = mapOf(
        "queryArtistOverview" to "eafb1620d783ece118e72fbfede2b0064483e029d3c1aafafa1c2de0e25a89e7",
        "queryArtistDiscographyAll" to "5e07d323febb57b4a56a42abbf781490e58764aa45feb6e3dc0591564fc56599",
        "getAlbum" to "0b6ce3511e1b02e4a40fa95440f992acbe85080eb308af9194322d708fc1914f",
        "queryAlbumTracks" to "0b6ce3511e1b02e4a40fa95440f992acbe85080eb308af9194322d708fc1914f",
        "searchDesktop" to "dd4baf2c2759133c5422531bda654eadd8363589991778e0496abb8b9d9a40bc",
        "searchAlbums" to "202cb3305e31e5a0767ba7925f28bd728cf8f8b0217e6da43909056071cd70e9",
        "searchTracks" to "b02683192a98dde7966b5e6655a79eeb62713eab703eda9902c932818dd52751",
    )

    class Q(@JvmField val op: String, @JvmField val vars: JSONObject, @JvmField val learnPath: String?)

    class Plan(@JvmField val queries: List<Q>, private val make: (List<JSONObject>) -> JSONObject) {
        fun build(parts: List<JSONObject>): JSONObject = make(parts)
    }

    /** Artist names seen in answers, so a release page (which names no artist) can name its own. */
    private val artistNames = ConcurrentHashMap<String, String>()

    @JvmStatic fun handles(path: String?): Boolean = path != null && plan(path) != null

    private val ID = Regex("[A-Za-z0-9]{22}")

    @JvmStatic fun plan(path: String): Plan? {
        val q = path.indexOf('?')
        val p = if (q < 0) path else path.substring(0, q)
        val u = Uri.parse("https://x$path")
        fun num(k: String, def: Int) = u.getQueryParameter(k)?.toIntOrNull() ?: def
        val seg = p.trim('/').split('/')
        when {
            seg.size >= 2 && seg[0] == "artists" && ID.matches(seg[1]) -> {
                val id = seg[1]
                val ov = Q("queryArtistOverview", JSONObject().put("uri", "spotify:artist:$id").put("locale", "")
                    .put("preReleaseV2", false).put("includeMusicVideoPreviews", false), "/artist/$id")
                return when (if (seg.size == 2) "" else seg[2]) {
                    "" -> Plan(listOf(ov)) { artist(it[0]) }
                    "top-tracks" -> Plan(listOf(ov)) { topTracks(it[0]) }
                    "related-artists" -> Plan(listOf(ov)) { related(it[0]) }
                    "albums" -> {
                        val groups = (u.getQueryParameter("include_groups") ?: "album,single").split(',')
                        val limit = num("limit", 20).coerceIn(1, 50)
                        val offset = num("offset", 0).coerceAtLeast(0)
                        if (groups.any { it == "album" || it == "single" }) {
                            val disc = Q("queryArtistDiscographyAll", JSONObject().put("uri", "spotify:artist:$id")
                                .put("offset", offset).put("limit", limit).put("order", "DATE_DESC"), "/artist/$id/discography/all")
                            val parts = if (artistNames.containsKey(id)) listOf(disc) else listOf(disc, ov)
                            Plan(parts) { releases(it, id, limit, offset) }
                        } else {
                            Plan(listOf(ov)) { appearsOn(it[0], limit, offset) }
                        }
                    }
                    else -> null
                }
            }
            seg.size >= 2 && seg[0] == "albums" && ID.matches(seg[1]) -> {
                val id = seg[1]
                if (seg.size == 2) {
                    return Plan(listOf(Q("getAlbum", JSONObject().put("uri", "spotify:album:$id").put("locale", "")
                        .put("offset", 0).put("limit", 50), "/album/$id"))) { album(it[0], id) }
                }
                if (seg.size == 3 && seg[2] == "tracks") {
                    val limit = num("limit", 20).coerceIn(1, 50)
                    val offset = num("offset", 0).coerceAtLeast(0)
                    // (the album's own fields come with getAlbum: the songs then carry their album as the developer API's do not)
                    return Plan(listOf(Q("queryAlbumTracks", JSONObject().put("uri", "spotify:album:$id")
                        .put("offset", offset).put("limit", limit), "/album/$id"))) { albumTracks(it[0], limit, offset) }
                }
                return null
            }
            p == "/search" -> {
                val term = searchTerm(u.getQueryParameter("q") ?: return null)
                if (term.isEmpty()) return null
                val types = (u.getQueryParameter("type") ?: "track").split(',').map { it.trim() }.toSet()
                val limit = num("limit", 10).coerceIn(1, 50)
                val offset = num("offset", 0).coerceAtLeast(0)
                val learn = "/search/" + Uri.encode(term)
                val base = JSONObject().put("searchTerm", term).put("offset", offset).put("limit", limit)
                    .put("numberOfTopResults", 5).put("includeAudiobooks", false).put("includePreReleases", false)
                    .put("includeAlbumPreReleases", false).put("includeAuthors", false)
                    .put("includeEpisodeContentRatingsV2", false)
                return when {
                    types == setOf("album") -> Plan(listOf(Q("searchAlbums", base, "$learn/albums"))) { search(it[0], types, limit, offset) }
                    types == setOf("track") -> Plan(listOf(Q("searchTracks", base, "$learn/tracks"))) { search(it[0], types, limit, offset) }
                    else -> Plan(listOf(Q("searchDesktop", base.put("includeArtistHasConcertsField", false)
                        .put("sectionFilters", JSONArray().put("GENERIC")), learn))) { search(it[0], types, limit, offset) }
                }
            }
        }
        return null
    }

    /** `track:"X" artist:Y` (developer-API field filters) as the plain words the web player's search takes. */
    @JvmStatic fun searchTerm(q: String): String =
        q.replace(Regex("\\b(track|artist|album|year|genre|tag):"), " ").replace("\"", " ").replace(Regex("\\s+"), " ").trim()

    // ------------------------------------------------------------------ shapes

    private fun idOf(uri: String?): String = uri?.substringAfterLast(':') ?: ""

    /** `sources` as the developer API's `images`, widest first. */
    private fun images(o: JSONObject?): JSONArray {
        val src = o?.optJSONArray("sources") ?: return JSONArray()
        val l = (0 until src.length()).mapNotNull { src.optJSONObject(it) }.sortedByDescending { it.optInt("width", 0) }
        val out = JSONArray()
        for (s in l) out.put(JSONObject().put("url", s.optString("url")).put("width", s.optInt("width")).put("height", s.optInt("height")))
        return out
    }

    private fun artistRef(a: JSONObject): JSONObject {
        val uri = a.optString("uri")
        val id = a.optString("id").ifEmpty { idOf(uri) }
        val name = a.optJSONObject("profile")?.optString("name").orEmpty()
        if (id.isNotEmpty() && name.isNotEmpty()) artistNames[id] = name
        return JSONObject().put("id", id).put("name", name).put("uri", uri).put("type", "artist")
    }

    private fun artistRefs(o: JSONObject?): JSONArray {
        val out = JSONArray()
        val items = o?.optJSONArray("items") ?: return out
        for (i in 0 until items.length()) items.optJSONObject(i)?.let { out.put(artistRef(it)) }
        return out
    }

    /** "ALBUM" / "SINGLE" / "EP" / "COMPILATION" as the developer API's album_type (an EP is a single there). */
    private fun albumType(t: String?): String = when (t?.uppercase()) {
        "SINGLE", "EP" -> "single"
        "COMPILATION" -> "compilation"
        else -> "album"
    }

    private fun releaseDate(d: JSONObject?, a: JSONObject) {
        if (d == null) return
        val iso = d.optString("isoString")
        val prec = d.optString("precision").lowercase()
        when {
            iso.length >= 10 && prec == "day" -> { a.put("release_date", iso.substring(0, 10)); a.put("release_date_precision", "day") }
            iso.length >= 7 && prec == "month" -> { a.put("release_date", iso.substring(0, 7)); a.put("release_date_precision", "month") }
            d.has("year") -> { a.put("release_date", d.optInt("year").toString()); a.put("release_date_precision", "year") }
            iso.length >= 4 -> { a.put("release_date", iso.substring(0, 4)); a.put("release_date_precision", "year") }
        }
    }

    /** A release (discography, search, appears-on) as a simplified album. */
    private fun albumOf(r: JSONObject, owner: JSONArray?): JSONObject {
        val uri = r.optString("uri")
        val a = JSONObject().put("id", r.optString("id").ifEmpty { idOf(uri) }).put("name", r.optString("name"))
            .put("uri", uri).put("type", "album").put("images", images(r.optJSONObject("coverArt")))
        val t = albumType(r.optString("type"))
        a.put("album_type", t).put("album_group", t)
        releaseDate(r.optJSONObject("date"), a)
        r.optJSONObject("tracks")?.let { a.put("total_tracks", it.optInt("totalCount")) }
        val ar = r.optJSONObject("artists")?.let { artistRefs(it) }
        a.put("artists", if (ar != null && ar.length() > 0) ar else owner ?: JSONArray())
        return a
    }

    private fun trackOf(t: JSONObject, album: JSONObject?): JSONObject {
        val uri = t.optString("uri")
        val o = JSONObject().put("id", t.optString("id").ifEmpty { idOf(uri) }).put("name", t.optString("name"))
            .put("uri", uri).put("type", "track")
            .put("duration_ms", t.optJSONObject("duration")?.optLong("totalMilliseconds") ?: 0L)
            .put("explicit", "EXPLICIT" == t.optJSONObject("contentRating")?.optString("label"))
            .put("artists", artistRefs(t.optJSONObject("artists")))
            .put("is_playable", t.optJSONObject("playability")?.optBoolean("playable", true) ?: true)
        if (t.has("trackNumber")) o.put("track_number", t.optInt("trackNumber"))
        if (t.has("discNumber")) o.put("disc_number", t.optInt("discNumber"))
        val al = album ?: t.optJSONObject("albumOfTrack")?.let { ab ->
            JSONObject().put("id", ab.optString("id").ifEmpty { idOf(ab.optString("uri")) }).put("name", ab.optString("name"))
                .put("uri", ab.optString("uri")).put("type", "album").put("images", images(ab.optJSONObject("coverArt")))
        }
        if (al != null) o.put("album", al)
        return o
    }

    private fun data(o: JSONObject, key: String): JSONObject =
        o.optJSONObject("data")?.optJSONObject(key) ?: throw IllegalStateException("no $key")

    @JvmStatic fun artist(o: JSONObject): JSONObject {
        val a = data(o, "artistUnion")
        val uri = a.optString("uri")
        val id = a.optString("id").ifEmpty { idOf(uri) }
        val name = a.optJSONObject("profile")?.optString("name").orEmpty()
        if (name.isEmpty()) throw IllegalStateException("no artist")
        artistNames[id] = name
        return JSONObject().put("id", id).put("name", name).put("uri", uri).put("type", "artist")
            .put("images", images(a.optJSONObject("visuals")?.optJSONObject("avatarImage")))
            .put("followers", JSONObject().put("total", a.optJSONObject("stats")?.optLong("followers") ?: 0L))
            .put("genres", JSONArray())
    }

    @JvmStatic fun topTracks(o: JSONObject): JSONObject {
        val a = data(o, "artistUnion")
        val items = a.optJSONObject("discography")?.optJSONObject("topTracks")?.optJSONArray("items") ?: JSONArray()
        val out = JSONArray()
        for (i in 0 until items.length()) items.optJSONObject(i)?.optJSONObject("track")?.let { out.put(trackOf(it, null)) }
        return JSONObject().put("tracks", out)
    }

    @JvmStatic fun related(o: JSONObject): JSONObject {
        val a = data(o, "artistUnion")
        val items = a.optJSONObject("relatedContent")?.optJSONObject("relatedArtists")?.optJSONArray("items") ?: JSONArray()
        val out = JSONArray()
        for (i in 0 until items.length()) {
            val r = items.optJSONObject(i) ?: continue
            out.put(artistRef(r).put("images", images(r.optJSONObject("visuals")?.optJSONObject("avatarImage"))))
        }
        return JSONObject().put("artists", out)
    }

    /** One page of an artist's own releases (`parts[1]`, when there, is their profile for the name). */
    @JvmStatic fun releases(parts: List<JSONObject>, artistId: String, limit: Int, offset: Int): JSONObject {
        if (parts.size > 1) try { artist(parts[1]) } catch (_: Exception) {}
        val all = data(parts[0], "artistUnion").optJSONObject("discography")?.optJSONObject("all")
            ?: throw IllegalStateException("no discography")
        val owner = JSONArray().put(JSONObject().put("id", artistId).put("name", artistNames[artistId] ?: "")
            .put("uri", "spotify:artist:$artistId").put("type", "artist"))
        val out = JSONArray()
        val items = all.optJSONArray("items") ?: JSONArray()
        for (i in 0 until items.length()) {
            val rs = items.optJSONObject(i)?.optJSONObject("releases")?.optJSONArray("items") ?: continue
            for (j in 0 until rs.length()) rs.optJSONObject(j)?.let { out.put(albumOf(it, owner)) }
        }
        return page(out, all.optInt("totalCount", out.length()), limit, offset)
    }

    /** Releases the artist appears on (from their profile, first page only). */
    @JvmStatic fun appearsOn(o: JSONObject, limit: Int, offset: Int): JSONObject {
        val a = data(o, "artistUnion")
        val items = a.optJSONObject("relatedContent")?.optJSONObject("appearsOn")?.optJSONArray("items") ?: JSONArray()
        val all = JSONArray()
        for (i in 0 until items.length()) {
            val rs = items.optJSONObject(i)?.optJSONObject("releases")?.optJSONArray("items") ?: continue
            for (j in 0 until rs.length()) rs.optJSONObject(j)?.let { all.put(albumOf(it, null).put("album_group", "appears_on")) }
        }
        val out = JSONArray()
        for (i in offset until minOf(all.length(), offset + limit)) out.put(all.get(i))
        return page(out, all.length(), limit, offset)
    }

    private fun page(items: JSONArray, total: Int, limit: Int, offset: Int): JSONObject {
        val o = JSONObject().put("items", items).put("total", total).put("limit", limit).put("offset", offset)
        o.put("next", if (offset + items.length() < total && items.length() > 0) "open:next" else JSONObject.NULL)
        return o
    }

    @JvmStatic fun album(o: JSONObject, id: String): JSONObject {
        val a = data(o, "albumUnion")
        if (a.optString("name").isEmpty()) throw IllegalStateException("no album")
        val uri = a.optString("uri").ifEmpty { "spotify:album:$id" }
        val al = JSONObject().put("id", id).put("name", a.optString("name")).put("uri", uri).put("type", "album")
            .put("images", images(a.optJSONObject("coverArt"))).put("artists", artistRefs(a.optJSONObject("artists")))
            .put("label", a.optString("label"))
        val t = albumType(a.optString("type"))
        al.put("album_type", t).put("album_group", t)
        releaseDate(a.optJSONObject("date"), al)
        val cr = JSONArray()
        val ci = a.optJSONObject("copyright")?.optJSONArray("items") ?: JSONArray()
        for (i in 0 until ci.length()) ci.optJSONObject(i)?.let { cr.put(JSONObject().put("text", it.optString("text")).put("type", it.optString("type"))) }
        al.put("copyrights", cr)
        // the songs carry a small copy of the album (the developer API's album songs have none; screens read either)
        val ref = JSONObject().put("id", id).put("name", al.optString("name")).put("uri", uri).put("type", "album")
            .put("images", al.optJSONArray("images")).put("album_type", t)
        val tv = a.optJSONObject("tracksV2")
        val items = tv?.optJSONArray("items") ?: JSONArray()
        val tracks = JSONArray()
        for (i in 0 until items.length()) items.optJSONObject(i)?.optJSONObject("track")?.let { tracks.put(trackOf(it, ref)) }
        val total = tv?.optInt("totalCount", tracks.length()) ?: tracks.length()
        al.put("total_tracks", total)
        al.put("tracks", page(tracks, total, 50, 0))
        return al
    }

    @JvmStatic fun albumTracks(o: JSONObject, limit: Int, offset: Int): JSONObject {
        val tv = data(o, "albumUnion").optJSONObject("tracksV2") ?: throw IllegalStateException("no tracks")
        val items = tv.optJSONArray("items") ?: JSONArray()
        val tracks = JSONArray()
        for (i in 0 until items.length()) items.optJSONObject(i)?.optJSONObject("track")?.let { tracks.put(trackOf(it, null)) }
        return page(tracks, tv.optInt("totalCount", tracks.length()), limit, offset)
    }

    @JvmStatic fun search(o: JSONObject, types: Set<String>, limit: Int, offset: Int): JSONObject {
        val s = data(o, "searchV2")
        val out = JSONObject()
        fun section(key: String, map: (JSONObject) -> JSONObject?): JSONObject {
            val sec = s.optJSONObject(key)
            val items = sec?.optJSONArray("items") ?: JSONArray()
            val arr = JSONArray()
            for (i in 0 until items.length()) {
                val w = items.optJSONObject(i) ?: continue
                // tracks are wrapped as {item: {data: …}}, the rest as {data: …}
                val d = w.optJSONObject("item")?.optJSONObject("data") ?: w.optJSONObject("data") ?: continue
                map(d)?.let { arr.put(it) }
            }
            return page(arr, sec?.optInt("totalCount", arr.length()) ?: arr.length(), limit, offset)
        }
        if ("track" in types) out.put("tracks", section("tracksV2") { d -> if (d.optString("__typename") == "Track") trackOf(d, null) else null })
        if ("artist" in types) out.put("artists", section("artists") { d ->
            if (d.optString("__typename") != "Artist") null
            else artistRef(d).put("images", images(d.optJSONObject("visuals")?.optJSONObject("avatarImage")))
        })
        if ("album" in types) out.put("albums", section("albumsV2") { d -> if (d.optString("__typename") == "Album") albumOf(d, null) else null })
        if ("playlist" in types) out.put("playlists", section("playlists") { d ->
            if (d.optString("__typename") != "Playlist") return@section null
            val uri = d.optString("uri")
            val owner = d.optJSONObject("ownerV2")?.optJSONObject("data")
            val img = d.optJSONObject("images")?.optJSONArray("items")?.optJSONObject(0)
            JSONObject().put("id", idOf(uri)).put("name", d.optString("name")).put("uri", uri).put("type", "playlist")
                .put("description", d.optString("description")).put("images", images(img))
                .put("owner", JSONObject().put("id", owner?.optString("username").orEmpty())
                    .put("display_name", owner?.optString("name").orEmpty()))
        })
        return out
    }
}
