package com.oneuibook.siren.next.spotify

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Developer-API catalog paths as the web player's pathfinder queries, and their answers back in the developer API's shape
 * (see [SpotifyOpen]). Ported as it is from 0.20.0 (`SpotifyOpenMap.kt`, PORT_PLAN P6). Shapes read from open.spotify.com
 * on CI, 2026-12-02 (`u1-shots/probe/spotify-web/a91e008`).
 *
 * Covered: `/artists/{id}` (profile), `/artists/{id}/top-tracks`, `/artists/{id}/related-artists`,
 * `/artists/{id}/albums` (own releases page by page; appears-on from the profile), `/albums/{id}`, `/albums/{id}/tracks`,
 * `/search` (tracks, artists, albums, playlists, podcasts, episodes, audiobooks), and Siren's own
 * `/artists/{id}/overview` (top songs, related artists, about). Not covered (no query seen for it): `/tracks/{id}`.
 * Playlists by id (`/playlists/{id}`, `/playlists/{id}/items|tracks`): public ones signed out, the user's own signed in.
 * Signed in to the web player only ([Plan.signIn]): `/me/tracks`, `/me/playlists`, `/me/albums`,
 * `/me/following?type=artist` (user 2026-12-02, "웹 플레이어로 넓히기").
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
        // (Canvas, docs/CANVAS_PLAN.md G1: the value two other clients carried in 2026-01; not yet seen answering, R1)
        "canvas" to "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f",
        // (API_MIN_PLAN B3: seen in the CI probe of 2026-12-02, u1-shots probe/spotify-web/32c08a0; the library queries
        // fetchLibraryTracks and libraryV3 were never seen signed in, so they have none and are learned at start)
        "fetchPlaylist" to "21ea11a6ac75a5f3e01fd365d29c18e0a4a8b7dc09f89bbb5d73910190c6acaf",
    )

    // ---------------------------------------------------------------- Canvas (docs/CANVAS_PLAN.md 2.1)

    /**
     * What the `canvas` query said for a song: [url] is its looping clip (https, an .mp4), or null when the song has none
     * (no canvas, a still picture, or a clip given by file id alone).
     */
    class CanvasAnswer(@JvmField val url: String?, @JvmField val type: String, @JvmField val fileId: String, @JvmField val raw: String = "")

    private val CANVAS_URI = Regex("spotify:track:[A-Za-z0-9]{22}")

    @JvmStatic fun canvasUri(uri: String?): Boolean = uri != null && CANVAS_URI.matches(uri)

    /**
     * The `canvas` query's answer read ([text] its body): null when it is no answer at all (an error, no `data`; asked
     * again later), else what it says, a clip only where `url` is https and its path ends in .mp4.
     */
    @JvmStatic fun canvasAnswer(text: String?): CanvasAnswer? {
        val o = try { JSONObject(text ?: return null) } catch (_: Exception) { return null }
        val data = o.optJSONObject("data") ?: return null
        // (0.0.14 b63 "캔버스는 전혀 안뜸": a missing song or canvas field is no answer, asked again; only a canvas that
        // is there and null means the song has none)
        val tu = data.optJSONObject("trackUnion") ?: return null
        if (!tu.has("canvas")) return null
        val c = tu.optJSONObject("canvas") ?: return CanvasAnswer(null, "", "")
        val raw = c.optString("url", "").takeIf { !c.isNull("url") }.orEmpty()
        val type = c.optString("type", ""); val fileId = c.optString("fileId", "")
        val u = try { Uri.parse(raw) } catch (_: Exception) { null }
        val video = u != null && "https".equals(u.scheme, true) && !u.host.isNullOrEmpty() && (u.path ?: "").lowercase().endsWith(".mp4")
        return CanvasAnswer(if (video) raw else null, type, fileId, raw)
    }

    /**
     * The `canvas` query's hash where the web player's own scripts name it (G2: `"canvas","query","<64 hex>"`); the page
     * runs the same pattern ([CANVAS_HASH_JS]).
     */
    @JvmField val CANVAS_HASH = Regex("[\"']canvas[\"']\\s*,\\s*[\"']query[\"']\\s*,\\s*[\"']([0-9a-f]{64})[\"']")
    const val CANVAS_HASH_JS = "/[\"']canvas[\"']\\s*,\\s*[\"']query[\"']\\s*,\\s*[\"']([0-9a-f]{64})[\"']/"

    @JvmStatic fun canvasHash(script: String?): String? = script?.let { CANVAS_HASH.find(it)?.groupValues?.get(1) }

    /**
     * A query: [vars] are always sent; [defaults] only fill in when the page has not run this query yet (otherwise the
     * page's own last variables do, see SpotifyOpen.merged).
     */
    class Q(@JvmField val op: String, @JvmField val vars: JSONObject, @JvmField val learnPath: String?,
            @JvmField val defaults: JSONObject? = null)

    /** [signIn]: needs the user's own web player session (their library). */
    class Plan(@JvmField val queries: List<Q>, @JvmField val signIn: Boolean = false, private val make: (List<JSONObject>) -> JSONObject) {
        fun build(parts: List<JSONObject>): JSONObject = make(parts)
    }

    /** Artist names seen in answers, so a release page (which names no artist) can name its own. */
    private val artistNames = ConcurrentHashMap<String, String>()

    @JvmStatic fun handles(path: String?): Boolean = path != null && plan(path) != null

    private val ID = Regex("[A-Za-z0-9]{22}")

    private const val API = "https://api.spotify.com/v1"

    @JvmStatic fun plan(path0: String): Plan? {
        // (a page's "next" link is a whole developer-API address)
        val path = if (path0.startsWith(API)) path0.substring(API.length) else path0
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
                    // (Siren's own path, no developer-API twin: top songs, related artists and the "About" numbers from the
                    // one profile query, for the artist page; user 2026-12-02 "아티스트 페이지" pick)
                    "overview" -> Plan(listOf(ov)) { overview(it[0]) }
                    "albums" -> {
                        val groups = (u.getQueryParameter("include_groups") ?: "album,single").split(',')
                        val limit = num("limit", 20).coerceIn(1, 50)
                        val offset = num("offset", 0).coerceAtLeast(0)
                        val kinds = groups.map { it.trim() }.filter { it in OWN_KINDS }.toSet()
                        if (kinds.isNotEmpty()) {
                            // (0.0.17 b67 "앨범 또 왜 안뜨냐": the query has every kind of release in one list, newest first;
                            // the answer keeps the kinds asked only. One kind alone is looked for in the newest 50, where
                            // the page of [limit] asked would hold only what the other kinds left of it.)
                            val wide = !("album" in kinds && "single" in kinds)
                            val disc = Q("queryArtistDiscographyAll", JSONObject().put("uri", "spotify:artist:$id")
                                .put("offset", if (wide) 0 else offset).put("limit", if (wide) 50 else limit).put("order", "DATE_DESC"),
                                "/artist/$id/discography/all")
                            val parts = if (artistNames.containsKey(id)) listOf(disc) else listOf(disc, ov)
                            Plan(parts) { releases(it, id, limit, offset, kinds, wide) }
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
            seg.size >= 2 && seg[0] == "playlists" && ID.matches(seg[1]) -> {
                val id = seg[1]
                val limit = num("limit", if (seg.size == 2) 50 else 100).coerceIn(1, 100)
                val offset = num("offset", 0).coerceAtLeast(0)
                val fp = Q("fetchPlaylist", JSONObject().put("uri", "spotify:playlist:$id").put("offset", offset).put("limit", limit),
                    "/playlist/$id", JSONObject().put("enableWatchFeedEntrypoint", false))
                return when {
                    seg.size == 2 -> Plan(listOf(fp)) { playlist(it[0], id, limit, offset) }
                    seg.size == 3 && (seg[2] == "items" || seg[2] == "tracks") ->
                        Plan(listOf(fp)) { playlistItems(it[0], limit, offset, "/playlists/$id/" + seg[2]) }
                    else -> null
                }
            }
            seg.size == 2 && seg[0] == "me" -> {
                val limit = num("limit", 20).coerceIn(1, 50)
                val offset = num("offset", 0).coerceAtLeast(0)
                // (a question about some songs or artists by id, or a cursor page, stays with the developer API)
                if (u.getQueryParameter("ids") != null || u.getQueryParameter("after") != null) return null
                return when (seg[1]) {
                    "tracks" -> Plan(listOf(Q("fetchLibraryTracks", JSONObject().put("offset", offset).put("limit", limit),
                        "/collection/tracks")), true) { libraryTracks(it[0], limit, offset) }
                    "playlists" -> Plan(listOf(library("Playlists", limit, offset)), true) { libraryPage(it[0], "playlist", limit, offset, "/me/playlists") }
                    "albums" -> Plan(listOf(library("Albums", limit, offset)), true) { libraryPage(it[0], "album", limit, offset, "/me/albums") }
                    "following" -> if (u.getQueryParameter("type") != "artist") null
                        else Plan(listOf(library("Artists", limit, offset)), true) {
                            JSONObject().put("artists", libraryPage(it[0], "artist", limit, offset, "/me/following?type=artist"))
                        }
                    else -> null
                }
            }
            p == "/search" -> {
                val term = searchTerm(u.getQueryParameter("q") ?: return null)
                if (term.isEmpty()) return null
                val types = (u.getQueryParameter("type") ?: "track").split(',').map { it.trim() }.toSet()
                val limit = num("limit", 10).coerceIn(1, 50)
                val offset = num("offset", 0).coerceAtLeast(0)
                val learn = "/search/" + Uri.encode(term)
                val base = JSONObject().put("searchTerm", term).put("offset", offset).put("limit", limit)
                    .put("numberOfTopResults", 5).put("includeAudiobooks", "audiobook" in types).put("includePreReleases", false)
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
        // (2.10.2: only when the web player says; a row without it says nothing, siren-play's list.rs)
        t.optJSONObject("playability")?.takeIf { it.has("playable") }?.let { o.put("is_playable", it.optBoolean("playable", true)) }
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

    /**
     * Everything the artist page reads from the profile in one answer: `tracks` (their real top songs, which the developer
     * API no longer gives), `artists` (fans also like) and `about` (biography as Spotify's HTML, monthly listeners,
     * followers, world rank, top cities).
     */
    @JvmStatic fun overview(o: JSONObject): JSONObject {
        val a = data(o, "artistUnion")
        artist(o)
        val about = JSONObject()
        a.optJSONObject("profile")?.optJSONObject("biography")?.optString("text")?.takeIf { it.isNotBlank() }?.let { about.put("biography", it) }
        a.optJSONObject("stats")?.let { st ->
            if (st.has("monthlyListeners")) about.put("monthly_listeners", st.optLong("monthlyListeners"))
            if (st.has("followers")) about.put("followers", st.optLong("followers"))
            if (st.optInt("worldRank", 0) > 0) about.put("world_rank", st.optInt("worldRank"))
            val cities = JSONArray()
            val items = st.optJSONObject("topCities")?.optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                val c = items.optJSONObject(i) ?: continue
                val city = c.optString("city")
                if (city.isEmpty()) continue
                cities.put(JSONObject().put("city", city).put("country", c.optString("country")).put("listeners", c.optLong("numberOfListeners")))
            }
            if (cities.length() > 0) about.put("top_cities", cities)
        }
        return JSONObject().put("tracks", topTracks(o).getJSONArray("tracks"))
            .put("artists", related(o).getJSONArray("artists")).put("about", about)
    }

    /** The playlist a song / artist radio answer names (`spotify:playlist:<id>` anywhere in it), or null. */
    @JvmStatic fun radioId(text: String?): String? =
        text?.let { Regex("spotify:playlist:([A-Za-z0-9]{22})").find(it)?.groupValues?.get(1) }

    /** The kinds of an artist's own releases (`include_groups`; appears-on is from the profile). */
    @JvmField val OWN_KINDS: Set<String> = setOf("album", "single", "compilation")

    /**
     * One page of an artist's own releases (`parts[1]`, when there, is their profile for the name), only the [kinds] asked
     * (A2: an answer for one kind never holds another). [wide]: the answer is the newest 50 of every kind, and the page
     * of [limit] from [offset] is cut from the kinds asked in it.
     */
    @JvmStatic @JvmOverloads
    fun releases(parts: List<JSONObject>, artistId: String, limit: Int, offset: Int,
                 kinds: Set<String> = OWN_KINDS, wide: Boolean = false): JSONObject {
        if (parts.size > 1) try { artist(parts[1]) } catch (_: Exception) {}
        val all = data(parts[0], "artistUnion").optJSONObject("discography")?.optJSONObject("all")
            ?: throw IllegalStateException("no discography")
        val owner = JSONArray().put(JSONObject().put("id", artistId).put("name", artistNames[artistId] ?: "")
            .put("uri", "spotify:artist:$artistId").put("type", "artist"))
        val out = JSONArray()
        val items = all.optJSONArray("items") ?: JSONArray()
        var left = 0
        for (i in 0 until items.length()) {
            val rs = items.optJSONObject(i)?.optJSONObject("releases")?.optJSONArray("items") ?: continue
            for (j in 0 until rs.length()) rs.optJSONObject(j)?.let { r ->
                val a = albumOf(r, owner)
                if (a.optString("album_group") in kinds) out.put(a) else left++
            }
        }
        val total = all.optInt("totalCount", items.length())
        if (!wide) {
            // (every kind asked: the page is as Spotify gave it; else the ones of other kinds left out of its count too)
            return page(out, if (left == 0) total else maxOf(out.length(), total - left), limit, offset)
        }
        val cut = JSONArray()
        for (i in offset until minOf(out.length(), offset + limit)) cut.put(out.get(i))
        return page(cut, out.length(), limit, offset)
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
        // (user 2026-12-02 "검색에서 팟캐스트·에피소드·오디오북" pick)
        if ("show" in types) out.put("shows", section("podcasts") { d ->
            if (d.optString("__typename") != "Podcast") null
            else JSONObject().put("id", idOf(d.optString("uri"))).put("name", d.optString("name")).put("uri", d.optString("uri"))
                .put("type", "show").put("publisher", d.optJSONObject("publisher")?.optString("name").orEmpty())
                .put("images", images(d.optJSONObject("coverArt")))
        })
        if ("episode" in types) out.put("episodes", section("episodes") { d ->
            if (d.optString("__typename") != "Episode") return@section null
            val uri = d.optString("uri")
            val e = JSONObject().put("id", idOf(uri)).put("name", d.optString("name")).put("uri", uri).put("type", "episode")
                .put("duration_ms", d.optJSONObject("duration")?.optLong("totalMilliseconds") ?: 0L)
                .put("images", images(d.optJSONObject("coverArt")))
            releaseDate(d.optJSONObject("releaseDate")?.let { r -> JSONObject(r.toString()).put("precision", "DAY") }, e)
            d.optJSONObject("podcastV2")?.optJSONObject("data")?.takeIf { it.optString("__typename") == "Podcast" }?.let { sh ->
                e.put("show", JSONObject().put("id", idOf(sh.optString("uri"))).put("name", sh.optString("name"))
                    .put("uri", sh.optString("uri")).put("type", "show").put("images", images(sh.optJSONObject("coverArt"))))
            }
            d.optJSONObject("playedState")?.let { ps ->
                e.put("resume_point", JSONObject().put("resume_position_ms", ps.optLong("playPositionMilliseconds"))
                    .put("fully_played", ps.optString("state") == "COMPLETED"))
            }
            e
        })
        // (the web player names an audiobook spotify:show:<id>; the developer API's id is the same, as an audiobook)
        if ("audiobook" in types) out.put("audiobooks", section("audiobooks") { d ->
            if (d.optString("__typename") != "Audiobook") return@section null
            val id = idOf(d.optString("uri"))
            val authors = JSONArray()
            val au = d.optJSONArray("authorsV2") ?: JSONArray()
            for (i in 0 until au.length()) au.optJSONObject(i)?.optString("name")?.takeIf { it.isNotEmpty() }?.let { authors.put(JSONObject().put("name", it)) }
            JSONObject().put("id", id).put("name", d.optString("name")).put("uri", "spotify:audiobook:$id").put("type", "audiobook")
                .put("authors", authors).put("images", images(d.optJSONObject("coverArt")))
        })
        // (search redesign S2: what Spotify itself puts first, the search page's large card; the same answer had it all along)
        s.optJSONObject("topResultsV2")?.optJSONArray("itemsV2")?.optJSONObject(0)?.optJSONObject("item")?.optJSONObject("data")
            ?.optString("uri")?.takeIf { it.isNotEmpty() }?.let { out.put(TOP, it) }
        return out
    }

    /** Not one of the Web API's names: a search answer's top result, its uri. */
    const val TOP = "siren_top"

    // ------------------------------------------------------------------ the user's library (signed in)

    /** The sidebar's library list, one kind at a time, flat (no folders). */
    private fun library(filter: String, limit: Int, offset: Int): Q = Q("libraryV3",
        JSONObject().put("filters", JSONArray().put(filter)).put("textFilter", "").put("limit", limit).put("offset", offset)
            .put("folderUri", JSONObject.NULL).put("flatten", true).put("expandedFolders", JSONArray()),
        "/collection/playlists",
        JSONObject().put("order", JSONObject.NULL).put("features", JSONArray().put("LIKED_SONGS").put("YOUR_EPISODES"))
            .put("includeFoldersWhenFlattening", false))

    /** A page with the developer API's own "next" address, so screens that follow it ask the next page (here or there). */
    private fun pageWithNext(items: JSONArray, total: Int, limit: Int, offset: Int, base: String): JSONObject {
        val o = JSONObject().put("items", items).put("total", total).put("limit", limit).put("offset", offset)
        val more = offset + items.length() < total && items.length() > 0
        val sep = if (base.contains('?')) "&" else "?"
        o.put("next", if (more) "$API$base${sep}offset=${offset + items.length()}&limit=$limit" else JSONObject.NULL)
        return o
    }

    /** `{data: …}` or a wrapper `{_uri, data: …}`: the object, with its uri from the wrapper when it has none. */
    private fun unwrap(w: JSONObject?): JSONObject? {
        if (w == null) return null
        val d = w.optJSONObject("data") ?: return null
        if (d.optString("uri").isEmpty()) w.optString("_uri").takeIf { it.isNotEmpty() }?.let { d.put("uri", it) }
        return d
    }

    private fun added(w: JSONObject): String = w.optJSONObject("addedAt")?.optString("isoString").orEmpty()

    private fun playlistOf(d: JSONObject): JSONObject {
        val uri = d.optString("uri")
        val owner = d.optJSONObject("ownerV2")?.optJSONObject("data")
        val img = d.optJSONObject("images")?.optJSONArray("items")?.optJSONObject(0)
        val ownerId = owner?.optString("username").orEmpty().ifEmpty { idOf(owner?.optString("uri")) }
        return JSONObject().put("id", idOf(uri)).put("name", d.optString("name")).put("uri", uri).put("type", "playlist")
            .put("description", d.optString("description")).put("images", images(img))
            .put("owner", JSONObject().put("id", ownerId).put("display_name", owner?.optString("name").orEmpty())
                .put("type", "user").put("uri", owner?.optString("uri").orEmpty()))
            .put("collaborative", false).put("public", JSONObject.NULL)
    }

    /** A song as it comes in a library or playlist (`duration` or `trackDuration`). */
    private fun songOf(d: JSONObject): JSONObject? {
        if (d.optString("__typename", "Track") != "Track") return null
        if (!d.has("duration")) d.optJSONObject("trackDuration")?.let { d.put("duration", it) }
        val t = trackOf(d, null)
        return if (t.optString("id").isEmpty()) null else t
    }

    /** Liked songs (`fetchLibraryTracks`) as `/me/tracks`: `{items: [{added_at, track}]}`. */
    @JvmStatic fun libraryTracks(o: JSONObject, limit: Int, offset: Int): JSONObject {
        val lib = o.optJSONObject("data")?.optJSONObject("me")?.optJSONObject("library")?.optJSONObject("tracks")
            ?: throw IllegalStateException("no library tracks")
        val items = lib.optJSONArray("items") ?: JSONArray()
        val out = JSONArray()
        for (i in 0 until items.length()) {
            val w = items.optJSONObject(i) ?: continue
            val t = unwrap(w.optJSONObject("track"))?.let { songOf(it) } ?: continue
            out.put(JSONObject().put("added_at", added(w)).put("track", t))
        }
        return pageWithNext(out, lib.optInt("totalCount", out.length()), limit, offset, "/me/tracks")
    }

    /** One kind of the library list (`libraryV3`): playlists, albums (`{added_at, album}`) or artists. */
    @JvmStatic fun libraryPage(o: JSONObject, kind: String, limit: Int, offset: Int, base: String): JSONObject {
        val lib = o.optJSONObject("data")?.optJSONObject("me")?.optJSONObject("libraryV3")
            ?: throw IllegalStateException("no libraryV3")
        val items = lib.optJSONArray("items") ?: JSONArray()
        val out = JSONArray()
        for (i in 0 until items.length()) {
            val w = items.optJSONObject(i) ?: continue
            val d = unwrap(w.optJSONObject("item")) ?: continue
            when (d.optString("__typename")) {
                "Playlist" -> if (kind == "playlist") out.put(playlistOf(d))
                "Album" -> if (kind == "album") out.put(JSONObject().put("added_at", added(w)).put("album", albumOf(d, null)))
                "Artist" -> if (kind == "artist") out.put(artistRef(d).put("images", images(d.optJSONObject("visuals")?.optJSONObject("avatarImage"))))
            }
        }
        // (the list can hold rows of other kinds, such as Liked Songs: the total is the server's count)
        return pageWithNext(out, maxOf(lib.optInt("totalCount", out.length()), offset + out.length()), limit, offset, base)
    }

    private fun playlistContent(o: JSONObject): Pair<JSONObject, JSONObject> {
        val pl = o.optJSONObject("data")?.optJSONObject("playlistV2") ?: throw IllegalStateException("no playlistV2")
        if (pl.optString("__typename", "Playlist") != "Playlist") throw IllegalStateException("playlist " + pl.optString("__typename"))
        return Pair(pl, pl.optJSONObject("content") ?: throw IllegalStateException("no content"))
    }

    private fun playlistTracks(content: JSONObject): JSONArray {
        val items = content.optJSONArray("items") ?: JSONArray()
        val out = JSONArray()
        for (i in 0 until items.length()) {
            val w = items.optJSONObject(i) ?: continue
            val t = unwrap(w.optJSONObject("itemV2"))?.let { songOf(it) } ?: continue
            out.put(JSONObject().put("added_at", added(w)).put("track", t).put("item", t).put("is_local", false))
        }
        return out
    }

    /** `/playlists/{id}`: the playlist with its first page of songs (under `items` and `tracks`, as the API has had both). */
    @JvmStatic fun playlist(o: JSONObject, id: String, limit: Int, offset: Int): JSONObject {
        val (pl, content) = playlistContent(o)
        if (pl.optString("uri").isEmpty()) pl.put("uri", "spotify:playlist:$id")
        val out = playlistOf(pl)
        val page = pageWithNext(playlistTracks(content), content.optInt("totalCount"), limit, offset, "/playlists/$id/items")
        return out.put("items", page).put("tracks", page)
    }

    @JvmStatic fun playlistItems(o: JSONObject, limit: Int, offset: Int, base: String): JSONObject {
        val (_, content) = playlistContent(o)
        val items = playlistTracks(content)
        return pageWithNext(items, content.optInt("totalCount", items.length()), limit, offset, base)
    }

    /** The answer's keys without its values (for the self test when an answer cannot be read). */
    @JvmStatic fun skeleton(v: Any?, depth: Int): String = when {
        v is JSONObject -> if (depth <= 0) "{…}" else {
            val k = v.keys().asSequence().toList()
            "{" + k.joinToString(",") { n ->
                val c = v.opt(n)
                if (n == "__typename") "$n=" + v.optString(n) else n + ":" + skeleton(c, depth - 1)
            } + "}"
        }
        v is JSONArray -> if (v.length() == 0) "[]" else "[" + v.length() + "×" + skeleton(v.opt(0), depth - 1) + "]"
        v is String -> "s"
        v is Number -> "n"
        v is Boolean -> "b"
        else -> "-"
    }

    /** Every list in the answer has at least one row with a name (a row, its song, album or artist). */
    @JvmStatic fun sane(o: JSONObject): Boolean {
        fun named(r: JSONObject?): Boolean {
            if (r == null) return false
            if (r.optString("name").isNotEmpty()) return true
            for (k in listOf("track", "item", "album", "artist")) if (r.optJSONObject(k)?.optString("name")?.isNotEmpty() == true) return true
            return false
        }
        fun ok(page: JSONObject?): Boolean {
            val a = page?.optJSONArray("items") ?: return true
            if (a.length() == 0) return true
            for (i in 0 until a.length()) if (named(a.optJSONObject(i))) return true
            return false
        }
        if (!ok(o)) return false
        for (k in listOf("tracks", "artists", "albums", "playlists", "shows", "episodes", "audiobooks", "items")) if (!ok(o.optJSONObject(k))) return false
        val arr = o.optJSONArray("tracks") ?: o.optJSONArray("artists")
        if (arr != null && arr.length() > 0 && (0 until arr.length()).none { named(arr.optJSONObject(it)) }) return false
        return true
    }
}
