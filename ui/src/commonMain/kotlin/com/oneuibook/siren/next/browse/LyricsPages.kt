package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.lyrics.LyricsLink
import java.net.URLEncoder
import org.json.JSONArray

/** "브라우저로 찾기" on the phone and the PC alike: where the search is, how the page on screen is read, and what is said of a link. */
object LyricsPages {
    const val SEARCH = "https://www.google.com/search?q="

    /** The search's address for [words] and the language's word for "lyrics". */
    fun searchUrl(words: String, lyricsWord: String): String = SEARCH + URLEncoder.encode((words.trim() + " " + lyricsWord).trim(), "UTF-8")

    /** The most of a page's HTML that is read for its lyrics (a Namuwiki article is about 1 MB). */
    const val PAGE_MAX = 4_000_000

    /** How long the page may take to give it. */
    const val HTML_MS = 3000L

    /** The script whose answer, a JSON string, is the page as it is on screen ([decodeJsString]). */
    const val HTML = "(function(){var d=document.documentElement;return d?d.outerHTML:''})()"

    /** A script's answer (a JSON string, or "null") as text; null when empty or too long. */
    fun decodeJsString(v: String?): String? {
        if (v.isNullOrEmpty() || v == "null" || v.length > PAGE_MAX) return null
        return runCatching { JSONArray("[$v]").getString(0) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    /** What the browser says of a link that did not work; null: it did, and the browser closes. */
    fun said(o: LyricsLink.Outcome): Int? = when (o) {
        LyricsLink.Outcome.OK, LyricsLink.Outcome.READING -> null
        LyricsLink.Outcome.UNSUPPORTED -> R.string.lyrics_hook_unsupported
        LyricsLink.Outcome.NOTHING -> R.string.lyrics_hook_failed
        LyricsLink.Outcome.HAS_TRANS -> R.string.lyrics_video_has_trans
        LyricsLink.Outcome.NO_FIT -> R.string.lyrics_hook_no_fit
    }
}
