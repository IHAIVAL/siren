package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.ffi.ytmReadUpNext
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject

/**
 * YouTube Music's up-next: the songs a song's radio plays after it, and more of them page by page (user 12-12 "YTM 라디오 /
 * 리스트 끝나면 이어서"). The same list YouTube Music's queue shows as "자동 재생" after a list ends. Asked and read by the core
 * (core/siren-sources, ytm/radio) through the app's one client ([Ytm.catalog]).
 */
class YtmRadio(private val catalog: YtmCatalog) {
    /** One page of up-next songs, and the token for the next page ("" when there is none). */
    data class Page(val songs: List<YtmItem>, val continuation: String = "", val playlistId: String = "")

    companion object {
        /** An answer read by itself (golden/sources). */
        fun page(res: JSONObject): Page = ytmReadUpNext(res.toString().wire()).app()
    }

    /** The radio of [videoId] (or of [playlistId], an automix list), its first page. The seed itself is left out. */
    fun start(videoId: String, playlistId: String? = null): Page = catalog.radio(videoId, playlistId)

    /** The page after the one that gave [continuation]. */
    fun more(continuation: String): Page = catalog.moreRadio(continuation)
}
