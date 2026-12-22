package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.SearchEngine
import com.oneuibook.siren.next.core.ffi.searchLinks
import com.oneuibook.siren.next.core.ffi.webPagePairs
import com.oneuibook.siren.next.core.ffi.webPageUrl
import com.oneuibook.siren.next.core.wire
import java.net.URLEncoder

/**
 * Web search and lyric pages (ported from the old app's LyricsWeb, user 12-01/12-02): blog searches (Naver, Daum, then
 * DuckDuckGo and Bing), result links in the engines' own rank order, and (original, Korean, pronunciation) lines read off
 * any page. [google]: the hidden-page Google search when the app has one (null: skipped).
 */
class WebSearch(private val http: LyricsHttp, private val google: ((String) -> List<String>?)? = null) {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun get(url: String, ua: String? = null): String? =
        runCatching { http.get(url, if (ua != null) mapOf("User-Agent" to ua) else emptyMap(), 7000) }.getOrNull()

    private fun google(q: String, log: StringBuilder?): List<Link>? {
        val g = google?.invoke(q)
        if (g.isNullOrEmpty()) { if (google != null) log?.append("search: Google " + (if (g == null) "no answer" else "no result") + "\n"); return null }
        val out = ArrayList<Link>()
        for (u in g) if (out.none { it.url == u }) out.add(Link(u, ""))
        return out
    }

    companion object {
    private const val DDG = "https://html.duckduckgo.com/html/?q="
    private const val BING = "https://www.bing.com/search?setlang=ko&q="
    /**
     * Naver's and DuckDuckGo's search pages answer a browser; Siren's own User-Agent gets a bot page from some. Daum and
     * Bing are asked as Siren: to a phone browser they send a phone page without the result links (0.9.53 on the phone:
     * HTTP 200, 0 links), as Siren the full page.
     */
    private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 14; SM-F956N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
    /**
     * Naver's blog search as a desktop browser (3.0.1 P4): a phone is sent to m.search.naver.com, whose page was not seen
     * to carry the posts' `data-url`; the desktop page does (6 posts for back shot).
     */
    private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
    /** Korean blog searches (2026-12-02: they list Naver and Tistory posts that DuckDuckGo and Bing miss). */
    private const val NAVER_BLOG = "https://search.naver.com/search.naver?ssc=tab.blog.all&query="
    private const val DAUM_BLOG = "https://search.daum.net/search?w=fusion&col=blog&q="
    /** Naver's web search (it keeps "site:", 2026-12-02: "site:namu.wiki いばら Ado" lists the article). */
    private const val NAVER_WEB = "https://search.naver.com/search.naver?ssc=tab.web.all&query="

    }

    data class Link(val url: String, val title: String)

    /**
     * Blog posts for [q] (user 2026-12-02: a Tistory post Google listed first was not found): Naver's blog search, then
     * Daum's (both list Naver blogs and Tistory, the two hosts most Korean lyric posts are on), then [search]. Null when
     * none answered.
     */
    fun blogSearch(q: String, log: StringBuilder?): List<Link>? {
        // (3.0.1 P3: Google's answer was the whole list even with no page to read in it (videos, music shops): with fewer
        // than 3 pages Naver's or Daum's posts come after it)
        val g = google(q, log)
        if (g != null && g.count { WebPage.pageUrl(it.url) != null } >= 3) return g
        fun withGoogle(l: List<Link>) = if (g == null) l else (g + l).distinctBy { it.url }
        val enc = enc(q)
        val n = get(NAVER_BLOG + enc, DESKTOP_UA)
        val nl = parseNaverBlog(n)
        if (nl.isNotEmpty()) return withGoogle(nl)
        val d = get(DAUM_BLOG + enc)
        val dl = parseDaumBlog(d)
        if (dl.isNotEmpty()) return withGoogle(dl)
        log?.append("search: Naver " + (if (n == null) "no answer" else "no post") + ", Daum " +
            (if (d == null) "no answer" else "no post") + "\n")
        if (g != null) return g
        return search(q, log) ?: if (n == null && d == null) null else emptyList()
    }

    /**
     * Web pages for [q] (the Namuwiki article search): Google, Naver's web search, then [search]. Null when none
     * answered.
     */
    fun webSearch(q: String, log: StringBuilder?): List<Link>? {
        google(q, log)?.let { return it }
        val n = get(NAVER_WEB + enc(q), BROWSER_UA)
        val nl = parseNaverWeb(n)
        if (nl.isNotEmpty()) return nl
        return search(q, log) ?: if (n == null) null else emptyList()
    }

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

    fun search(q: String, log: StringBuilder?): List<Link>? {
        val enc = enc(q)
        val d = get(DDG + enc, BROWSER_UA)
        val dl = parseDuckDuckGo(d)
        if (dl.isNotEmpty()) return dl
        val b = get(BING + enc)
        val bl = parseBing(b)
        if (bl.isNotEmpty()) return bl
        if (d == null && b == null) {
            log?.append("search: no answer\n")
            return null
        }
        return emptyList()
    }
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
