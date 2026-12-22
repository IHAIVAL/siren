package com.oneuibook.siren.next.spotify

import com.oneuibook.siren.next.core.ffi.WebUnread
import com.oneuibook.siren.next.core.ffi.canvasHashPattern
import com.oneuibook.siren.next.core.ffi.canvasIsUri
import com.oneuibook.siren.next.core.ffi.spotifyWebAnswer
import com.oneuibook.siren.next.core.ffi.spotifyWebHashes
import com.oneuibook.siren.next.core.ffi.spotifyWebIsSane
import com.oneuibook.siren.next.core.ffi.spotifyWebPlan
import com.oneuibook.siren.next.core.ffi.spotifyWebRadio
import com.oneuibook.siren.next.core.ffi.spotifyWebShape
import com.oneuibook.siren.next.core.ffi.spotifyWebTerm
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject
import com.oneuibook.siren.next.core.ffi.canvasAnswer as coreCanvasAnswer
import com.oneuibook.siren.next.core.ffi.canvasHash as coreCanvasHash

/**
 * Developer-API catalog paths as the web player's pathfinder queries, and their answers back in the developer API's shape
 * (see [SpotifyOpen]). The queries and the reading are the core's (core/siren-sources, spotify/web). Shapes read from open.spotify.com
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
    @JvmField val DEFAULT_HASHES: Map<String, String> = spotifyWebHashes().associate { it.op to it.hash }

    // ---------------------------------------------------------------- Canvas (docs/CANVAS_PLAN.md 2.1)

    /**
     * What the `canvas` query said for a song: [url] is its looping clip (https, an .mp4), or null when the song has none
     * (no canvas, a still picture, or a clip given by file id alone).
     */
    class CanvasAnswer(@JvmField val url: String?, @JvmField val type: String, @JvmField val fileId: String, @JvmField val raw: String = "")

    @JvmStatic fun canvasUri(uri: String?): Boolean = uri != null && canvasIsUri(uri.wire())

    /**
     * The `canvas` query's answer, or null when it is no answer at all (an error, no such field: asked again later). Only
     * a canvas that is there and null means "this song has none".
     */
    @JvmStatic fun canvasAnswer(text: String?): CanvasAnswer? =
        coreCanvasAnswer(text.wire())?.let { CanvasAnswer(it.url, it.kind, it.fileId, it.raw) }

    /**
     * The `canvas` query's hash where the web player's own scripts name it (G2: `"canvas","query","<64 hex>"`), for the
     * page's script: the same pattern as [canvasHash].
     */
    @JvmField val CANVAS_HASH_JS: String = "/" + canvasHashPattern() + "/"

    @JvmStatic fun canvasHash(script: String?): String? = coreCanvasHash(script.wire())

    // ---------------------------------------------------------------- the queries

    /**
     * A query: [vars] are always sent; [defaults] only fill in when the page has not run this query yet (otherwise the
     * page's own last variables do, see SpotifyOpen.merged).
     */
    class Q(@JvmField val op: String, @JvmField val vars: JSONObject, @JvmField val learnPath: String?,
            @JvmField val defaults: JSONObject? = null)

    /** [signIn]: needs the user's own web player session (their library). */
    class Plan internal constructor(private val path: String, @JvmField val queries: List<Q>, @JvmField val signIn: Boolean) {
        /** The developer API's answer, of the web player's to [queries]; throws when they do not say it. */
        fun build(parts: List<JSONObject>): JSONObject = try {
            JSONObject(spotifyWebAnswer(path, parts.map { it.toString().wire() }))
        } catch (e: WebUnread.Unread) {
            throw IllegalStateException(e.why)
        }
    }

    @JvmStatic fun handles(path: String?): Boolean = path != null && spotifyWebPlan(path.wire()) != null

    @JvmStatic fun plan(path0: String): Plan? = path0.wire().let { path ->
        spotifyWebPlan(path)?.let { p ->
            Plan(path, p.queries.map { q -> Q(q.op, JSONObject(q.varsJson), q.learn, q.defaultsJson?.let(::JSONObject)) }, p.signIn)
        }
    }

    /** The web player's search takes no field filters: `track:replica artist:Vaundy` → `replica Vaundy`. */
    @JvmStatic fun searchTerm(q: String): String = spotifyWebTerm(q.wire())

    // ---------------------------------------------------------------- the answers

    /** Not one of the Web API's names: a search answer's top result, its uri. */
    const val TOP = "siren_top"

    /** The playlist a song / artist radio answer names (`spotify:playlist:<id>` anywhere in it), or null. */
    @JvmStatic fun radioId(text: String?): String? = spotifyWebRadio(text.wire())

    /** The answer's keys without its values (for the self test when an answer cannot be read). */
    @JvmStatic fun skeleton(o: JSONObject?, depth: Int): String = o?.let { spotifyWebShape(it.toString().wire(), depth) } ?: "-"

    /** Every list in the answer has at least one row with a name (a row, its song, album or artist). */
    @JvmStatic fun sane(o: JSONObject): Boolean = spotifyWebIsSane(o.toString().wire())
}
