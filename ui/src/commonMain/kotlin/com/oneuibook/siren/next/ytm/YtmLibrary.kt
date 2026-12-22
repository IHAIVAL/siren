package com.oneuibook.siren.next.ytm

import org.json.JSONArray
import org.json.JSONObject

/**
 * The signed-in account's library on YouTube Music (YTM mode, docs/YTM_MODE.md): liked songs, saved playlists, albums
 * and artists, the account's name and picture, and the playlist edits behind ＋. Blocking: call from a worker thread.
 * Every call needs [YtmAuth] signed in; signed out the lists are empty and the edits throw [YtmError] 401.
 */
class YtmLibrary(private val catalog: YtmCatalog) {
    companion object {
        const val LIKED_SONGS = "FEmusic_liked_videos"
        const val PLAYLISTS = "FEmusic_liked_playlists"
        const val ALBUMS = "FEmusic_liked_albums"
        /** The artists of the library's songs (the app's "아티스트" in its library). */
        const val ARTISTS = "FEmusic_library_corpus_track_artists"
        /** The liked-songs playlist id (its page "VLLM"). */
        const val LIKED_PLAYLIST = "LM"
        /** How many pages of a list are read at most (100 rows a page or so). */
        const val MAX_PAGES = 20
        /** A playlist holds at most 5,000 songs. */
        private const val PLAYLIST_PAGES = 60

        /** A playlist's id for edits: a browse id "VLPL…" without its "VL". */
        fun playlistId(id: String): String = if (id.startsWith("VL")) id.substring(2) else id
    }

    val signedIn: Boolean get() = catalog.signedIn

    fun likedSongs(limit: Int = 2000): List<YtmItem> = liked(limit).rows
    /** [likedSongs], and whether they are all of them. */
    fun liked(limit: Int = 2000): Read = read(LIKED_SONGS, limit) { it.playable }
    fun playlists(limit: Int = 500): List<YtmItem> = list(PLAYLISTS, limit) { it.kind == YtmKind.PLAYLIST && it.id != "VLLM" }
    fun albums(limit: Int = 500): List<YtmItem> = list(ALBUMS, limit) { it.kind == YtmKind.ALBUM }
    fun artists(limit: Int = 500): List<YtmItem> =
        list(ARTISTS, limit) { it.kind == YtmKind.ARTIST }.map { it.copy(id = YtmParse.normalizeArtistId(it.id)) }

    /** A list as it was read; [whole]: to its end, not up to the limit or a page that did not come. */
    class Read(val rows: List<YtmItem>, val whole: Boolean)

    /** One library list, page after page; [keep] drops the cards that are not the list's (e.g. "새 재생목록"). */
    fun list(browseId: String, limit: Int, keep: (YtmItem) -> Boolean): List<YtmItem> = read(browseId, limit, keep).rows

    fun read(browseId: String, limit: Int, keep: (YtmItem) -> Boolean): Read {
        if (!signedIn) return Read(emptyList(), false)
        val out = LinkedHashMap<String, YtmItem>()
        var res = catalog.call("browse", JSONObject().put("browseId", browseId))
        var pages = 0
        var whole = false
        while (true) {
            val rows = ArrayList<YtmItem>()
            YtmParse.items(res, rows, Int.MAX_VALUE)
            for (r in rows) if (keep(r)) out.putIfAbsent(r.id, r)
            val cont = YtmParse.continuation(res)
            if (cont.isEmpty()) { whole = true; break }
            if (out.size >= limit || ++pages >= MAX_PAGES) break
            res = runCatching { catalog.more("browse", cont) }.getOrNull() ?: break
        }
        return Read(out.values.take(limit), whole && out.size <= limit)
    }

    /**
     * The songs of the playlist page [browseId] ("VLPL…") to their end; signed out too, a public one. Only the
     * playlist's own list: under it YouTube Music goes on with songs it suggests.
     */
    fun playlist(browseId: String): Read {
        val out = LinkedHashMap<String, YtmItem>()
        var res = catalog.browse(browseId)
        var part = find(res, "musicPlaylistShelfRenderer") ?: find(res, "musicShelfRenderer") ?: return Read(emptyList(), false)
        var pages = 0
        while (true) {
            val rows = ArrayList<YtmItem>()
            YtmParse.items(part, rows, Int.MAX_VALUE)
            for (r in rows) if (r.playable) out.putIfAbsent(r.id, r)
            val cont = YtmParse.continuation(part)
            if (cont.isEmpty()) return Read(out.values.toList(), true)
            if (++pages >= PLAYLIST_PAGES) break
            res = runCatching { catalog.more("browse", cont) }.getOrNull() ?: break
            part = find(res, "musicPlaylistShelfContinuation") ?: find(res, "appendContinuationItemsAction") ?: break
        }
        return Read(out.values.toList(), false)
    }

    /** The account's name and picture (account menu), also kept in [YtmAuth]; null when it could not be read. */
    fun account(): YtmAuth.Account? {
        if (!signedIn) return null
        val res = runCatching { catalog.call("account/account_menu", JSONObject()) }.getOrNull() ?: return null
        val header = find(res, "activeAccountHeaderRenderer") ?: return null
        val name = YtmParse.text(header.optJSONObject("accountName"))
        val thumbs = header.optJSONObject("accountPhoto")?.optJSONArray("thumbnails")
        val photo = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty()
        YtmAuth.setProfile(name, photo)
        return YtmAuth.Account(name, photo)
    }

    /** Adds [videoId] to the account's playlist [playlist] (a browse id or a plain id). */
    fun addToPlaylist(playlist: String, videoId: String) {
        catalog.call("browse/edit_playlist", JSONObject().put("playlistId", playlistId(playlist)).put("actions",
            JSONArray().put(JSONObject().put("action", "ACTION_ADD_VIDEO").put("addedVideoId", videoId).put("dedupeOption", "DEDUPE_OPTION_SKIP"))))
    }

    /** A new private playlist named [title] holding [videoIds]; its id ("PL…"), "" when YouTube did not say. */
    fun createPlaylist(title: String, videoIds: List<String> = emptyList()): String {
        val body = JSONObject().put("title", title).put("privacyStatus", "PRIVATE")
        if (videoIds.isNotEmpty()) body.put("videoIds", JSONArray(videoIds))
        return catalog.call("playlist/create", body).optString("playlistId", "")
    }

    private fun find(node: Any?, key: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(key)?.let { return it }
                for (k in node.keys()) find(node.opt(k), key)?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) find(node.opt(i), key)?.let { return it }
        }
        return null
    }
}
