package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.GoogleLinks
import com.oneuibook.siren.next.core.ffi.SearchEngine
import com.oneuibook.siren.next.core.ffi.WebLinks
import com.oneuibook.siren.next.core.ffi.WebSearcher
import com.oneuibook.siren.next.core.ffi.searchLinks
import com.oneuibook.siren.next.core.ffi.webPagePairs
import com.oneuibook.siren.next.core.ffi.webPageUrl
import com.oneuibook.siren.next.core.wire

/**
 * Web search and lyric pages (ported from the old app's LyricsWeb, user 12-01/12-02): blog searches (Naver, Daum, then
 * DuckDuckGo and Bing), result links in the engines' own rank order, and (original, Korean, pronunciation) lines read off
 * any page. [google]: the hidden-page Google search when the app has one (null: skipped). (core/siren-lyrics, find/web.rs)
 */
class WebSearch(http: LyricsHttp, google: ((String) -> List<String>?)? = null) {
    internal val core = WebSearcher(LyricsHttp.net(http), google?.let { g ->
        object : GoogleLinks { override fun links(words: String): List<String>? = runCatching { g(words) }.getOrNull()?.wire() }
    })

    data class Link(val url: String, val title: String)

    /**
     * Blog posts for [q] (user 2026-12-02: a Tistory post Google listed first was not found): Google's when three can be
     * read, Naver's blog search, then Daum's, then DuckDuckGo and Bing. Null when none answered.
     */
    fun blogSearch(q: String, log: StringBuilder?): List<Link>? = core.blogs(q.wire()).app(log)

    /**
     * Web pages for [q] (the Namuwiki article search): Google, Naver's web search, then DuckDuckGo and Bing. Null when none
     * answered.
     */
    fun webSearch(q: String, log: StringBuilder?): List<Link>? = core.pages(q.wire()).app(log)

    private fun WebLinks.app(to: StringBuilder?): List<Link>? { to?.append(log); return links?.map { Link(it.url, it.title) } }

    /** An engine's result page: its links to other sites, in order (core/siren-lyrics, web.rs). */
    private fun links(engine: SearchEngine, html: String?): List<Link> = searchLinks(engine, html.wire()).map { Link(it.url, it.title) }

    /** Naver's web search page: the links to other sites, without their "#section" part. */
    fun parseNaverWeb(html: String?): List<Link> = links(SearchEngine.NAVER_WEB, html)

    /** Naver's blog search page: each post's `data-url="…"`. */
    fun parseNaverBlog(html: String?): List<Link> = links(SearchEngine.NAVER_BLOG, html)

    /** Daum's blog search page: each post's `"TH_WEB_URL_0": "…"` (its share data). */
    fun parseDaumBlog(html: String?): List<Link> = links(SearchEngine.DAUM_BLOG, html)

    /** DuckDuckGo's HTML results, ads left out. */
    fun parseDuckDuckGo(html: String?): List<Link> = links(SearchEngine.DUCK_DUCK_GO, html)

    /** Bing's results. */
    fun parseBing(html: String?): List<Link> = links(SearchEngine.BING, html)
}

/** Reading lyric lines off a page (core/siren-lyrics, web.rs). */
object WebPage {
    /** The address to fetch for a search result: https only, a Naver blog's mobile page; null for sites left out. */
    fun pageUrl(url: String): String? = webPageUrl(url.wire())

    /** (original, Korean, pronunciation?) lines on any page; the read of it that finds the most lines wins. */
    fun pagePairs(html: String): List<PageLine> = webPagePairs(html.wire()).app()

    /** A line written in katakana alone (two or more; spaces, marks and digits aside): a loanword, whose Korean is its sound. */
    internal fun isLoanword(line: String): Boolean {
        val letters = line.filter { it.isLetter() || it == 'ー' }
        return letters.length >= 2 && letters.all { it in '\u30A0'..'\u30FF' }
    }
}
