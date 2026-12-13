package com.oneuibook.siren.next.ytm

import org.json.JSONArray
import org.json.JSONObject

/*
 * YouTube Music's up-next (InnerTube `next`, the web app's own request): the songs a song's radio plays after it, and
 * more of them page by page (user 12-12 "YTM 라디오 / 리스트 끝나면 이어서"). The same list YouTube Music's queue shows
 * as "자동 재생" after a list ends and as a song's radio ("RDAMVM" + the video id).
 *
 * Approach only from Echo Music / BitChord (GPL-3.0): nothing copied. Asked through the app's one InnerTube client
 * ([Ytm.catalog]: the signed-in account's own up-next when there is one); never a `player` request (streams are
 * [YtmStream]'s, signed out). An experimental adapter: no support promise, it can change or stop without notice.
 */
class YtmRadio(private val catalog: YtmCatalog) {
    /** One page of up-next songs, and the token for the next page ("" when there is none). */
    data class Page(val songs: List<YtmItem>, val continuation: String = "", val playlistId: String = "")

    companion object {
        /** A song's radio: its own video id behind this. */
        const val RADIO_PREFIX = "RDAMVM"

        fun radioOf(videoId: String): String = RADIO_PREFIX + videoId
    }

    /** The radio of [videoId] (or of [playlistId], an automix list), its first page. The seed itself is left out. */
    fun start(videoId: String, playlistId: String? = null): Page {
        require(YtmStream.isVideoId(videoId)) { "not a video id" }
        val body = JSONObject().put("videoId", videoId).put("playlistId", playlistId ?: radioOf(videoId))
            .put("isAudioOnly", true).put("enablePersistentPlaylistPanel", true).put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL")
        val p = YtmRadioParse.page(catalog.call("next", body))
        return p.copy(songs = p.songs.filter { it.id != videoId })
    }

    /** The page after the one that gave [continuation]. */
    fun more(continuation: String): Page {
        require(continuation.isNotEmpty())
        return YtmRadioParse.page(catalog.more("next", continuation))
    }
}

/** Reads a `next` answer: the first page's panel, or a continuation's. */
object YtmRadioParse {
    fun page(res: JSONObject): Page {
        val panel = res.optJSONObject("continuationContents")?.optJSONObject("playlistPanelContinuation")
            ?: firstPanel(res)
            ?: return Page(emptyList())
        val out = ArrayList<YtmItem>()
        val seen = HashSet<String>()
        val arr = panel.optJSONArray("contents") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            // (a list's own rows, or the one row inside a wrapper with the counterpart video of a song)
            val r = o.optJSONObject("playlistPanelVideoRenderer")
                ?: o.optJSONObject("playlistPanelVideoWrapperRenderer")?.optJSONObject("primaryRenderer")?.optJSONObject("playlistPanelVideoRenderer")
                ?: continue
            val it = item(r) ?: continue
            if (seen.add(it.id)) out += it
        }
        return Page(out, continuation(panel), panel.optString("playlistId", ""))
    }

    private fun firstPanel(res: JSONObject): JSONObject? = res.optJSONObject("contents")
        ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")?.optJSONObject("tabbedRenderer")
        ?.optJSONObject("watchNextTabbedResultsRenderer")?.optJSONArray("tabs")?.optJSONObject(0)
        ?.optJSONObject("tabRenderer")?.optJSONObject("content")?.optJSONObject("musicQueueRenderer")
        ?.optJSONObject("content")?.optJSONObject("playlistPanelRenderer")

    private fun continuation(panel: JSONObject): String {
        val c = panel.optJSONArray("continuations")?.optJSONObject(0) ?: return ""
        return (c.optJSONObject("nextRadioContinuationData") ?: c.optJSONObject("nextContinuationData"))?.optString("continuation", "").orEmpty()
    }

    /** One row: a playable song, its artist and album from the byline's links, its length; null for anything else. */
    fun item(r: JSONObject): YtmItem? {
        val vid = r.optString("videoId", "")
        if (!YtmStream.isVideoId(vid)) return null
        // (unplayable rows are greyed out in the app's own queue)
        if (r.has("unplayableText")) return null
        val title = YtmParse.text(r.optJSONObject("title"))
        if (title.isEmpty()) return null
        val runs = r.optJSONObject("longBylineText")?.optJSONArray("runs") ?: r.optJSONObject("shortBylineText")?.optJSONArray("runs")
        val artists = ArrayList<String>()
        var artistId = ""
        var album = ""
        var albumId = ""
        val first = StringBuilder()
        var beforeDot = true
        if (runs != null) for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text", "")
            if (text.trim() == "•" || text.trim() == "·") { beforeDot = false; continue }
            if (beforeDot) first.append(text)
            val be = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: continue
            val bid = be.optString("browseId", "")
            val pt = be.optJSONObject("browseEndpointContextSupportedConfigs")?.optJSONObject("browseEndpointContextMusicConfig")?.optString("pageType", "").orEmpty()
            when {
                pt == "MUSIC_PAGE_TYPE_ALBUM" -> if (album.isEmpty()) { album = text; albumId = bid }
                pt == "MUSIC_PAGE_TYPE_ARTIST" || pt == "MUSIC_PAGE_TYPE_USER_CHANNEL" || bid.startsWith("UC") -> {
                    artists += text
                    if (artistId.isEmpty()) artistId = bid
                }
            }
        }
        val sub = YtmParse.text(r.optJSONObject("longBylineText")).ifEmpty { YtmParse.text(r.optJSONObject("shortBylineText")) }
        val artist = cleanArtist(first.toString().trim().ifEmpty { artists.joinToString(", ") }.ifEmpty { YtmParse.subtitleArtist(sub) })
        val dur = YtmParse.duration(YtmParse.text(r.optJSONObject("lengthText")))
        val thumb = thumb(r.optJSONObject("thumbnail")?.optJSONArray("thumbnails"), vid)
        return YtmItem(YtmKind.SONG, vid, title, sub, artist, album, albumId, artistId, thumb, dur, YtmParse.videoTypeIn(r.optJSONObject("navigationEndpoint")))
    }

    /** A channel name as YouTube Music writes an artist: without " - Topic" (주제 / トピック). */
    fun cleanArtist(a: String): String = a.replace(Regex("\\s+-\\s+(Topic|주제|トピック)$"), "").trim()

    private fun thumb(arr: JSONArray?, vid: String): String {
        var best = ""
        var bestW = -1
        if (arr != null) for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val w = t.optInt("width", 0)
            val u = t.optString("url", "")
            if (u.isNotEmpty() && w > bestW) { best = u; bestW = w }
        }
        if (best.isEmpty()) return "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
        // (a song's square cover comes at any size: asked big, as the catalogue's rows)
        return best.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
    }
}

private typealias Page = YtmRadio.Page
