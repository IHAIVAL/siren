package com.oneuibook.prism

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Lyrics from the web at large (user 2026-12-01: "나무위키 아닌 블로그, 웹에서도 가사 긁어오게", on by default in a Korean
 * app like the other web sources: "지인배포용이니까 약관 무시"). A web search (DuckDuckGo's HTML page, then Bing's) for
 * "<artist> <title> 가사 번역" finds blog posts (Naver, Tistory…) that write a song out line by line: the original line,
 * then its pronunciation and / or Korean translation. Those lines are taken from the page and matched to the song like
 * Namuwiki's ([Lyrics.namuRetime]: the page's lines placed on the synced lyrics by their text, lines the synced lyrics do
 * not have left out), so the rest of a blog post changes nothing.
 *  - Translation: for synced lyrics with none, after Namuwiki, YouTube and Genius and before machine translation.
 *  - Lyrics: plain lines (with their translation) when no provider had any; the page must name the song and the artist.
 * Any site the search finds is read the same way: blog posts, and translation sites such as yure.me (user 2026-12-02,
 * "유레 강제가 아니라 웹 전체를 대상으로"), whose lines come in a Next.js page's data stream ([pagePairs]).
 *
 * The same search finds the song's Namuwiki article when its name differs from the title the app has (user 2026-12-01:
 * "구글에 서치를 해서 나무위키를 후크 하면 제목 차이는 살리겠는데"): [namuDocs], used by [Lyrics] after its own article names.
 *
 * Search pages and blogs can change or block at any time; then nothing is found and nothing breaks. Misses are kept for
 * 14 days (`cache/lyrics_blog_miss.json`, emptied with the lyrics cache). Worker thread.
 */
object LyricsWeb {
    // (user 2026-12-02, Vaundy "replica": yure.me and atama.co.kr top Google, Siren never asked) the search changed much
    // since misses were first kept: those kept before go (a new file), and a miss is kept 3 days, not 14
    private const val MISS_TTL_MS = 3L * 24 * 3600 * 1000
    private const val MISS_FILE = "lyrics_blog_miss_v2.json"
    private const val DDG = "https://html.duckduckgo.com/html/?q="
    private const val BING = "https://www.bing.com/search?setlang=ko&q="
    /**
     * Naver's and DuckDuckGo's search pages answer a browser; Siren's own User-Agent gets a bot page from some. Daum and
     * Bing are asked as Siren: to a phone browser they send a phone page without the result links (0.9.53 on the phone:
     * HTTP 200, 0 links), as Siren the full page.
     */
    private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 14; SM-F956N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
    private const val PAGES = 5
    /** Korean blog searches (2026-12-02: they list Naver and Tistory posts that DuckDuckGo and Bing miss). */
    private const val NAVER_BLOG = "https://search.naver.com/search.naver?ssc=tab.blog.all&query="
    private const val DAUM_BLOG = "https://search.daum.net/search?w=fusion&col=blog&q="
    /** Naver's web search (it keeps "site:", 2026-12-02: "site:namu.wiki いばら Ado" lists the article). */
    private const val NAVER_WEB = "https://search.naver.com/search.naver?ssc=tab.web.all&query="

    private val DIAG: MutableMap<String, String> = ConcurrentHashMap()
    private val retried: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val missLock = Any()
    private var misses: HashMap<String, Long>? = null
    @JvmStatic var dirForTest: File? = null

    @JvmStatic
    fun enabled(c: Context?): Boolean = Lyrics.isProviderEnabled(c, Lyrics.SRC_WEB)

    /** What the last blog lookup for this song did (lyrics info sheet), or null when it was not asked in this run. */
    @JvmStatic
    fun diag(trackId: String?): String? = if (trackId == null) null else DIAG[trackId]

    /** True the first time in this run (saved lyrics ask again once). */
    @JvmStatic
    fun firstRetry(trackId: String?): Boolean = trackId != null && retried.add(trackId)

    @JvmStatic
    fun clear(c: Context?) {
        synchronized(missLock) {
            misses = HashMap()
            missFile(c)?.delete()
        }
        DIAG.clear()
        retried.clear()
    }

    // ---- Namuwiki articles by web search -------------------------------------------------------------------------

    /**
     * Namuwiki article names a web search finds for this song ("site:namu.wiki <title> <artist>"), best first, at most 3.
     * The caller fetches them and checks that they name the artist ([Lyrics.namuDocument]).
     */
    @JvmStatic
    fun namuDocs(trackId: String?, artist: String, title: String, log: StringBuilder?): List<String> {
        if (title.isBlank()) return emptyList()
        val key = missKey(trackId, "namu")
        if (trackId != null && isMiss(key)) { log?.append("web search: no article when last searched (kept 3 days)\n"); return emptyList() }
        val links = webSearch("site:namu.wiki $title $artist", log) ?: return emptyList()
        val nt = Lyrics.norm(title)
        val na = Lyrics.norm(artist)
        val docs = ArrayList<String>()
        val skipped = ArrayList<String>()
        for (l in links) {
            val doc = LyricsPick.namuDocOf(l.url) ?: continue
            val nd = Lyrics.norm(doc)
            if (nd.isEmpty() || nd == na || doc.contains(':') || docs.contains(doc)) continue   // the artist's own page, a talk page…
            if (doc.contains('/') && Lyrics.norm(doc.substringBefore('/')) == na && !Lyrics.namuDocNames(doc, title)) continue   // "Vaundy/디스코그래피"
            // only an article named after the song: the search also lists the artist's other songs (0.9.53, "Vaundy -
            // Gift" read the article of "1リッター分の愛をこめて")
            if (!Lyrics.namuDocFits(doc, title)) { skipped.add(doc); continue }
            docs.add(doc)
        }
        if (skipped.isNotEmpty()) log?.append("web search: not named after the song, left out: " + skipped.take(4).joinToString(", ") + "\n")
        // an article named after the song first, then those in another script (search order)
        val out = docs.sortedBy { if (Lyrics.namuDocNames(it, title)) 0 else 1 }.take(3)
        // (the article used is named first in the diagnostic by the caller; each article's outcome follows it)
        if (out.isEmpty()) {
            log?.append("web search: no Namuwiki article\n")
            if (trackId != null) miss(key)
        }
        return out
    }

    // ---- blogs -----------------------------------------------------------------------------------------------------

    /** A blog's Korean lines on [r] (synced or plain lyrics with no translation). True when lines were filled. */
    @JvmStatic
    fun addTranslation(t: Player.Track, r: Lyrics.Result): Boolean {
        t.id?.let { retried.add(it) }   // asked in this run: the saved-lyrics retry is not needed again
        val key = missKey(t.id, "ko")
        if (isMiss(key)) { note(t, "not asked: no page matched when last asked (kept 3 days)"); return false }
        val log = StringBuilder()
        try {
            val pages = allPages(t, log) ?: run { note(t, "no answer from the search", log); return false }
            for (url in pages) {
                val pairs = pairs(url, log) ?: continue
                if (pairs.size < 3) continue
                val n = applyPairs(r, pairs)
                if (n > 0) {
                    r.source = if (r.source.isNullOrEmpty()) "Web" else "Web · " + r.source
                    r.webPage = url
                    r.webName = NAMES[url]
                    note(t, "asked: used ($n translated lines, " + hostOf(url) + ")", log)
                    return true
                }
                log.append("  lines did not match these lyrics\n")
            }
            note(t, "asked: nothing usable found", log)
            miss(key)
        } catch (e: Exception) {
            note(t, "no answer (" + e.message + ")", log)
        }
        return false
    }

    /**
     * Puts a page's (original, Korean, pronunciation?) lines on [r]: retimed onto synced lyrics like Namuwiki's (the page's
     * lines that the synced lyrics do not have left out), or matched by text. The number of translated lines; 0 and [r]
     * unchanged when the page is another song or version.
     */
    @JvmStatic
    fun applyPairs(r: Lyrics.Result, pairs: List<Array<String>>): Int {
        val copy = Lyrics.copyOf(r)
        if (copy != null && r.synced && Lyrics.namuRetime(copy, pairs, true, false)) {
            val n = copy.lines.count { !it.trans.isNullOrEmpty() }
            if (n > 0) {
                r.lines.clear()
                r.lines.addAll(copy.lines)
                return n
            }
        }
        return LyricsGenius.apply(r, pairs)
    }

    /** Plain lyrics from a blog (Korean lines under them when [wantKo]); null for none. */
    @JvmStatic
    fun lookupPlain(t: Player.Track, wantKo: Boolean): Lyrics.Result? {
        val key = missKey(t.id, "plain")
        if (isMiss(key)) { note(t, "not asked: nothing there when last asked (kept 3 days)"); return null }
        val log = StringBuilder()
        val artist = Lyrics.primaryArtist(t.artist)
        val clean = Lyrics.cleanTitle(t.name ?: "")
        val alt = LyricsTitle.cached(t.id)?.takeIf { it.isNotEmpty() }
        try {
            val pages = allPages(t, log) ?: run { note(t, "no answer from the search", log); return null }
            val names = Lyrics.artistAliases(artist).map { Lyrics.norm(it) }.filter { it.length >= 2 }
            for (url in pages) {
                val html = LyricsNet.get(url, 7000)
                if (html == null) { log.append(hostOf(url)).append(": HTTP ").append(LyricsNet.lastStatus()).append('\n'); continue }
                remember(url, html)
                val page = Lyrics.norm(html)
                val titled = listOfNotNull(clean, alt).any { val n = Lyrics.norm(it); n.length >= 2 && page.contains(n) }
                if (!titled || names.none { page.contains(it) }) { log.append(hostOf(url)).append(": another song\n"); continue }
                val pairs = pagePairs(html)
                log.append(hostOf(url)).append(": ").append(pairs.size).append(" lines with a translation\n")
                if (pairs.size < 6) continue
                val res = Lyrics.Result()
                res.synced = false
                res.source = "Web"
                res.webPage = url
                res.webName = NAMES[url]
                for (p in pairs) {
                    val l = Lyrics.Line(-1, 0, p[0], if (wantKo) p[1] else null, null)
                    if (wantKo && p.size > 2) l.pron = p[2]
                    res.lines.add(l)
                }
                note(t, "asked: lyrics used (" + hostOf(url) + ", " + pairs.size + " lines)", log)
                return res
            }
            note(t, "asked: nothing usable found", log)
            miss(key)
        } catch (e: Exception) {
            note(t, "no answer (" + e.message + ")", log)
        }
        return null
    }

    /** The lyric lines on one page the user chose ([LyricsPick]); null when it has none that look like a song. */
    @JvmStatic
    internal fun pageMatch(url: String): Lyrics.NamuMatch? {
        val page = pageUrl(url) ?: return null
        val html = LyricsNet.get(page, 7000) ?: return null
        remember(page, html)
        val pairs = pagePairs(html)
        if (pairs.size < 3) return null
        return Lyrics.NamuMatch(ArrayList(pairs), pairs.map { it[0] })
    }

    private fun note(t: Player.Track, what: String, log: StringBuilder? = null) {
        val id = t.id ?: return
        DIAG[id] = what + if (log != null && log.isNotEmpty()) "\n" + log.toString().trim() else ""
    }

    /**
     * [pages], and for a Japanese artist Spotify names in romaji also the pages a search with the name in Hangul finds
     * (user 2026-12-02, 星街すいせい "駆けろ": Korean blogs write "호시마치 스이세이", and Naver and Daum find nothing for
     * "Hoshimachi Suisei"), after the first ones and searched only when they were not enough. Null when the first search
     * had no answer and there is no other.
     */
    private fun allPages(t: Player.Track, log: StringBuilder): Sequence<String>? {
        val first = pages(t, log)
        val reading = Lyrics.artistReading(Lyrics.primaryArtist(t.artist)) ?: return first?.asSequence()
        return sequence {
            val seen = HashSet<String>()
            for (u in first ?: emptyList()) { seen.add(u); yield(u) }
            for (u in pages(t, log, reading) ?: emptyList()) if (seen.add(u)) yield(u)
        }
    }

    /** Blog pages the search finds for this song, best first; null when no search engine answered. */
    private fun pages(t: Player.Track, log: StringBuilder, artistAs: String? = null): List<String>? {
        val artist = artistAs ?: Lyrics.primaryArtist(t.artist)
        val clean = Lyrics.cleanTitle(t.name ?: "")
        val alt = LyricsTitle.cached(t.id)?.takeIf { it.isNotEmpty() }
        val links = blogSearch("$artist ${alt ?: clean} 가사 번역", log) ?: return null
        val out = ArrayList<String>()
        for (l in links) {
            val u = pageUrl(l.url) ?: continue
            if (!out.contains(u)) out.add(u)
        }
        // blogs and lyric translation pages (yure.me's /translation/…, user 2026-12-02: "웹 전체를 대상으로") first: they
        // write a song out line by line
        // (user 2026-12-02, "웹 가사 우선도 나무위키. 그다음 티스토리(어디든). 그다음 네이버 블로그(어디든)"): Tistory
        // blogs, then Naver blogs, then other blogs and lyric pages, then the rest, each in the search's order
        val sorted = out.sortedBy { rank(it) }.take(PAGES)
        if (sorted.isEmpty()) log.append("search: no page\n")
        return sorted
    }

    private fun pairs(url: String, log: StringBuilder): List<Array<String>>? {
        val html = LyricsNet.get(url, 7000)
        if (html == null) { log.append(hostOf(url)).append(": HTTP ").append(LyricsNet.lastStatus()).append('\n'); return null }
        remember(url, html)
        val p = pagePairs(html)
        log.append(hostOf(url)).append(": ").append(p.size).append(" lines with a translation\n")
        return p
    }

    private val SKIP_HOSTS = listOf("namu.wiki", "youtube.com", "youtu.be", "genius.com", "duckduckgo.com", "bing.com",
        "google.", "microsoft.com", "msn.com", "spotify.com", "apple.com", "melon.com", "music.bugs.co.kr", "genie.co.kr",
        "wikipedia.org", "x.com", "twitter.com", "instagram.com", "facebook.com", "tiktok.com")

    private val LYRIC_PATH = Regex("(?i)^https://[^/]+/[^?#]*(translation|lyric|kashi|가사|%EA%B0%80%EC%82%AC)")

    /** Where a page goes among the search's pages: 0 Tistory, 1 Naver blog, 2 other blogs and lyric pages, 3 the rest. */
    @JvmStatic
    fun rank(url: String): Int {
        val h = hostOf(url).lowercase(Locale.ROOT)
        return when {
            h == "tistory.com" || h.endsWith(".tistory.com") -> 0
            h.endsWith("blog.naver.com") -> 1
            isBlog(url) || LYRIC_PATH.containsMatchIn(url) -> 2
            else -> 3
        }
    }

    private fun isBlog(url: String): Boolean {
        val h = hostOf(url)
        return h.endsWith("blog.naver.com") || h.endsWith("tistory.com") || h.contains("blog") || h.endsWith("egloos.com") || h.endsWith("velog.io")
    }

    /** The address to fetch for a search result: https only, a Naver blog's mobile page; null for sites left out. */
    @JvmStatic
    fun pageUrl(url: String): String? {
        var s = url.trim().substringBefore('#')
        if (s.startsWith("http://", true)) s = "https://" + s.substring(7)
        val u = try { URI(s) } catch (e: Exception) { return null }
        if (!"https".equals(u.scheme, true)) return null
        val host = (u.host ?: return null).lowercase(Locale.ROOT)
        if (SKIP_HOSTS.any { host == it || host.endsWith(".$it") || (it.endsWith(".") && host.contains(it)) }) return null
        // Naver's desktop blog page is a frame around the post; the mobile page has the post itself
        if (host == "blog.naver.com" || host == "m.blog.naver.com") {
            val q = query(u.rawQuery)
            val id = q["blogId"]
            val no = q["logNo"]
            if (id != null && no != null) return "https://m.blog.naver.com/$id/$no"
            val p = (u.rawPath ?: "").trim('/').split('/')
            if (p.size >= 2 && p[1].all { it.isDigit() }) return "https://m.blog.naver.com/" + p[0] + "/" + p[1]
            return null
        }
        return s
    }

    /**
     * A page's site as the lyrics info sheet names it (user 2026-12-02, "가사 출처 블로그인데 안보여줌"): a Naver blog
     * with its blog id ("blog.naver.com/someone"), else the host without "www." / "m.".
     */
    @JvmStatic
    fun siteName(url: String?): String? {
        if (url == null) return null
        val u = try { URI(url) } catch (e: Exception) { return null }
        val host = (u.host ?: return null).lowercase(Locale.ROOT).removePrefix("www.").removePrefix("m.")
        if (host == "blog.naver.com") {
            val id = (u.rawPath ?: "").trim('/').substringBefore('/')
            if (id.isNotEmpty()) return "$host/$id"
        }
        return host
    }

    /** Pages' names as fetched in this run (address → name), so a hand link can keep it too. */
    private val NAMES: MutableMap<String, String> = ConcurrentHashMap()

    private fun remember(url: String, html: String) { pageName(html)?.let { NAMES[url] = it } }

    /** The name a page read in this run goes by ([pageName]), or null. */
    @JvmStatic
    fun nameOf(url: String?): String? = if (url == null) null else NAMES[url]

    private val META = Regex("(?is)<meta\\b[^>]*>")
    private val META_KEY = Regex("(?i)\\b(?:property|name)\\s*=\\s*\"([^\"]+)\"")
    private val META_VALUE = Regex("(?i)\\bcontent\\s*=\\s*\"([^\"]*)\"")
    private val GENERIC_SITE = Regex("(?i)^(네이버 ?블로그|naver ?blog|티스토리|tistory|blog)$")

    /**
     * A page's own name, short (user 2026-12-02: "주소로 쓰면 너무 길고 이름만 떼와"): the blog's or site's name
     * (`og:site_name`, "짱짱이의 짱짱한 일상", "유레 揺れ"), a Naver blog's nickname when the site name is only "네이버
     * 블로그", else null (then the address is shown).
     */
    @JvmStatic
    fun pageName(html: String?): String? {
        if (html.isNullOrEmpty()) return null
        val meta = HashMap<String, String>()
        for (m in META.findAll(html.substring(0, minOf(html.length, 200_000)))) {
            val k = META_KEY.find(m.value)?.groupValues?.get(1)?.lowercase(Locale.ROOT) ?: continue
            val v = META_VALUE.find(m.value)?.groupValues?.get(1) ?: continue
            if (!meta.containsKey(k)) meta[k] = Lyrics.decodeHtmlEntities(v).trim()
        }
        var site = meta["og:site_name"]?.substringAfter(" | ")?.trim()
        if (site.isNullOrEmpty() || GENERIC_SITE.matches(site)) site = meta["naverblog:nickname"] ?: meta["blog:nickname"]
        site = site?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (site.length > 30) site.substring(0, 29) + "…" else site
    }

    /** What the lyrics show for their web page: its name, else its site ([siteName]); null for none. */
    @JvmStatic
    fun displayName(r: Lyrics.Result?): String? = r?.webName?.takeIf { it.isNotEmpty() } ?: siteName(r?.webPage)

    private fun hostOf(url: String): String = try { URI(url).host ?: url } catch (e: Exception) { url }

    // ---- search ----------------------------------------------------------------------------------------------------

    class Link(@JvmField val url: String, @JvmField val title: String)

    /**
     * Blog posts for [q] (user 2026-12-02: a Tistory post Google listed first was not found): Naver's blog search, then
     * Daum's (both list Naver blogs and Tistory, the two hosts most Korean lyric posts are on), then [search]. Null when
     * none answered.
     */
    @JvmStatic
    fun blogSearch(q: String, log: StringBuilder?): List<Link>? {
        google(q, log)?.let { return it }
        val enc = Spotify.enc(q)
        val n = LyricsNet.get(NAVER_BLOG + enc, "User-Agent", BROWSER_UA, 7000)
        val nl = parseNaverBlog(n)
        if (nl.isNotEmpty()) return nl
        val nStatus = LyricsNet.lastStatus()
        val d = LyricsNet.get(DAUM_BLOG + enc, 7000)
        val dl = parseDaumBlog(d)
        if (dl.isNotEmpty()) return dl
        log?.append("search: Naver " + (if (n == null) "HTTP $nStatus" else "no post") + ", Daum " +
            (if (d == null) "HTTP " + LyricsNet.lastStatus() else "no post") + "\n")
        return search(q, log) ?: if (n == null && d == null) null else emptyList()
    }

    /** Google's results ([LyricsGoogle], user 2026-12-02: "구글은 안됨?"), or null when it gave none. */
    private fun google(q: String, log: StringBuilder?): List<Link>? {
        val g = LyricsGoogle.search(q)
        if (g.isNullOrEmpty()) {
            if (g != null || !LyricsGoogle.untried()) log?.append("search: Google " + (if (g == null) "no answer" else "no result") + "\n")
            return null
        }
        val out = ArrayList<Link>()
        for (u in g) add(out, u, "")
        return out
    }

    /**
     * Web pages for [q] (the Namuwiki article search): Google, Naver's web search, then [search]. Null when none
     * answered.
     */
    @JvmStatic
    fun webSearch(q: String, log: StringBuilder?): List<Link>? {
        google(q, log)?.let { return it }
        val n = LyricsNet.get(NAVER_WEB + Spotify.enc(q), "User-Agent", BROWSER_UA, 7000)
        val nl = parseNaverWeb(n)
        if (nl.isNotEmpty()) return nl
        return search(q, log) ?: if (n == null) null else emptyList()
    }

    private val HREF_HTTPS = Regex("\\bhref=\"(https://[^\"]+)\"")

    /** Naver's web search page: the links to other sites, in order, without their "#section" part. */
    @JvmStatic
    fun parseNaverWeb(html: String?): List<Link> {
        if (html.isNullOrEmpty()) return emptyList()
        val out = ArrayList<Link>()
        for (m in HREF_HTTPS.findAll(html)) {
            val url = Lyrics.decodeHtmlEntities(m.groupValues[1]).substringBefore('#')
            val host = try { URI(url).host?.lowercase(Locale.ROOT) ?: continue } catch (e: Exception) { continue }
            if (host.endsWith("naver.com") || host.endsWith("naver.net") || host.endsWith("pstatic.net")) continue
            add(out, url, "")
        }
        return out
    }

    private val NAVER_URL = Regex("\\bdata-url=\"(https://[^\"]+)\"")
    private val DAUM_URL = Regex("\"TH_WEB_URL_0\"\\s*:\\s*\"(https?://[^\"]+)\"")

    /** Naver's blog search page: each post's `data-url="…"`, in order. */
    @JvmStatic
    fun parseNaverBlog(html: String?): List<Link> = postLinks(html, NAVER_URL)

    /** Daum's blog search page: each post's `"TH_WEB_URL_0": "…"` (its share data), in order. */
    @JvmStatic
    fun parseDaumBlog(html: String?): List<Link> = postLinks(html, DAUM_URL)

    private fun postLinks(html: String?, re: Regex): List<Link> {
        if (html.isNullOrEmpty()) return emptyList()
        val out = ArrayList<Link>()
        for (m in re.findAll(html)) {
            val url = Lyrics.decodeHtmlEntities(m.groupValues[1])
            val path = try { URI(url).rawPath ?: "" } catch (e: Exception) { continue }
            if (path.trim('/').isEmpty()) continue   // a blog's front page
            add(out, url, "")
        }
        return out
    }

    /** The searches [probe] can run on their own: blog searches, and "namu" for the Namuwiki article search. */
    @JvmField val ENGINES = arrayOf("google", "naver", "daum", "ddg", "bing", "namu")

    /**
     * One search engine on its own for the on-device self test (user 2026-12-02, "앱에 그런동작 확인 디버그 세팅을
     * 넣어"): its result links for [query], or null when it gave no answer. A block or robot check leaves a line starting
     * with "blocked:" in [log]; each call leaves one line saying what happened. Nothing is cached or remembered as a
     * miss. Any background thread; Google's hidden WebView runs on the main thread by itself, so the main thread must
     * be free (up to 9 s, a minute while [LyricsGoogle.viewer] shows it).
     */
    @JvmStatic
    fun probe(engine: String, query: String, log: StringBuilder): List<Link>? {
        val enc = Spotify.enc(query)
        val t0 = android.os.SystemClock.elapsedRealtime()
        LyricsNet.clearStatus()
        var page: String? = null
        val links: List<Link>? = try {
            when (engine) {
                "google" -> LyricsGoogle.search(query)?.map { Link(it, "") }
                "naver" -> { page = LyricsNet.get(NAVER_BLOG + enc, "User-Agent", BROWSER_UA, 7000); page?.let { parseNaverBlog(it) } }
                "daum" -> { page = LyricsNet.get(DAUM_BLOG + enc, 7000); page?.let { parseDaumBlog(it) } }
                "ddg" -> { page = LyricsNet.get(DDG + enc, "User-Agent", BROWSER_UA, 7000); page?.let { parseDuckDuckGo(it) } }
                "bing" -> { page = LyricsNet.get(BING + enc, 7000); page?.let { parseBing(it) } }
                "namu" -> {
                    val q = if (query.startsWith("site:")) query else "site:namu.wiki $query"
                    webSearch(q, log)?.filter { LyricsPick.namuDocOf(it.url) != null }
                }
                else -> { log.append("unknown engine: ").append(engine).append('\n'); return null }
            }
        } catch (e: Exception) {
            log.append("blocked: ").append(engine).append(" no answer (").append(e.message).append(")\n")
            return null
        }
        val ms = android.os.SystemClock.elapsedRealtime() - t0
        val status = LyricsNet.lastStatus()
        val blocked = when (engine) {
            "google" -> LyricsGoogle.lastOutcome.let { if (it == "robot check" || it.startsWith("no answer")) it else null }
            "namu" -> null
            else -> if (engine == "ddg" && (status == 202 || (page != null && page.contains("anomaly", true) && links.isNullOrEmpty()))) "bot check page"
                else if (page == null || status == 429 || status == 403) "HTTP $status" else null
        }
        if (blocked != null) log.append("blocked: ").append(engine).append(' ').append(blocked).append(" (").append(ms).append(" ms)\n")
        else log.append(engine).append(": ").append(links?.size ?: 0).append(" links (").append(ms).append(" ms")
            .append(if (engine == "google") ", " + LyricsGoogle.lastOutcome else if (engine != "namu") ", HTTP $status" else "")
            .append(if (links.isNullOrEmpty() && page != null) ", page \"" + pageTitle(page) + "\" " + page.length / 1024 + " KB" +
                (if (engine == "bing") ", b_algo " + Regex("b_algo").findAll(page).count() + ", /ck/a " + Regex("/ck/a\\?").findAll(page).count() +
                    ", h2 " + Regex("<h2").findAll(page).count() + ", some links: " + someLinks(page) else "") else "").append(")\n")
        return links
    }

    /** A few of a page's links off its own site, shortened, for the diagnostics. */
    private fun someLinks(html: String): String =
        HREF.findAll(html).map { it.groupValues[1] }.filter { it.startsWith("http") && !it.contains("bing.com/") }
            .map { it.take(60) }.distinct().take(5).joinToString(" | ")

    private val TITLE = Regex("(?is)<title[^>]*>(.*?)</title>")

    /** A page's `<title>`, for the diagnostics. */
    private fun pageTitle(html: String): String =
        TITLE.find(html)?.groupValues?.get(1)?.let { Lyrics.decodeHtmlEntities(it).trim().take(60) } ?: ""

    /**
     * A readable report of every engine for [q] and the Namuwiki search, then the pages the lyrics search would read for
     * [t] and how many lyric lines each has. Worker thread.
     */
    @JvmStatic
    fun probeReport(t: Player.Track?, q: String): String {
        val sb = StringBuilder()
        val title = t?.let { LyricsTitle.cached(it.id)?.takeIf { a -> a.isNotEmpty() } ?: Lyrics.cleanTitle(it.name ?: "") }
        val namuQ = if (t != null) "$title " + Lyrics.primaryArtist(t.artist) else q
        for (e in ENGINES) {
            val log = StringBuilder()
            val links = probe(e, if (e == "namu") namuQ else q, log)
            sb.append("■ ").append(log.toString().trim().replace("\n", "\n  ")).append('\n')
            links?.take(6)?.forEachIndexed { i, l -> sb.append("  ").append(i + 1).append(". ").append(l.url).append('\n') }
        }
        if (t != null) {
            val log = StringBuilder()
            val docs = try { namuDocs(null, Lyrics.primaryArtist(t.artist), title ?: "", log) } catch (e: Exception) { emptyList() }
            sb.append("■ Namuwiki articles found: ").append(if (docs.isEmpty()) "none" else docs.joinToString(", ")).append('\n')
            val pages = try { pages(t, log) } catch (e: Exception) { null }
            sb.append("■ pages the lyrics search reads: ").append(pages?.size ?: "no search answered").append('\n')
            for (u in pages ?: emptyList()) {
                val html = try { LyricsNet.get(u, 7000) } catch (e: Exception) { null }
                sb.append("  ").append(u).append(" → ")
                if (html == null) sb.append("HTTP ").append(LyricsNet.lastStatus())
                else sb.append(pagePairs(html).size).append(" lines with a translation").append(pageName(html)?.let { " ($it)" } ?: "")
                sb.append('\n')
            }
            if (log.isNotEmpty()) sb.append(log.toString().trim()).append('\n')
        }
        return sb.toString().trim()
    }

    /** Results for [q]: DuckDuckGo's HTML page, then Bing's. Null when neither answered. */
    @JvmStatic
    fun search(q: String, log: StringBuilder?): List<Link>? {
        val enc = Spotify.enc(q)
        val d = LyricsNet.get(DDG + enc, "User-Agent", BROWSER_UA, 7000)
        val dl = parseDuckDuckGo(d)
        if (dl.isNotEmpty()) return dl
        val dStatus = LyricsNet.lastStatus()
        val b = LyricsNet.get(BING + enc, 7000)
        val bl = parseBing(b)
        if (bl.isNotEmpty()) return bl
        if (d == null && b == null) {
            log?.append("search: HTTP " + dStatus + " / " + LyricsNet.lastStatus() + "\n")
            return null
        }
        return emptyList()
    }

    private val A_TAG = Regex("(?is)<a\\b([^>]*)>(.*?)</a>")
    private val HREF = Regex("(?i)\\bhref\\s*=\\s*\"([^\"]*)\"")
    private val CLASS = Regex("(?i)\\bclass\\s*=\\s*\"([^\"]*)\"")
    private val TAG = Regex("<[^>]+>")

    /** DuckDuckGo's HTML results: `<a class="result__a" href="//duckduckgo.com/l/?uddg=<address>&…">`. Ads left out. */
    @JvmStatic
    fun parseDuckDuckGo(html: String?): List<Link> {
        if (html.isNullOrEmpty()) return emptyList()
        val out = ArrayList<Link>()
        for (m in A_TAG.findAll(html)) {
            val attrs = m.groupValues[1]
            val cls = CLASS.find(attrs)?.groupValues?.get(1) ?: continue
            if (!cls.split(' ').contains("result__a")) continue
            val href = Lyrics.decodeHtmlEntities(HREF.find(attrs)?.groupValues?.get(1) ?: continue)
            val url = unwrap(href) ?: continue
            add(out, url, m.groupValues[2])
        }
        return out
    }

    private val BING_BLOCK = Regex("(?i)<(?:li|div)\\b[^>]*class=\"[^\"]*\\bb_algo\\b[^\"]*\"")
    private val BING_CK = Regex("(?i)href=\"(https://www\\.bing\\.com/ck/a\\?[^\"]+)\"")

    /**
     * Bing's results: the heading link of each `b_algo` block (a direct address or a `/ck/a?…&u=a1<base64>` one), else
     * the block's first link off Bing; with no such blocks, every `/ck/a` link on the page (0.9.81 on the phone: a 64 KB
     * page, no link read).
     */
    @JvmStatic
    fun parseBing(html: String?): List<Link> {
        if (html.isNullOrEmpty()) return emptyList()
        val out = ArrayList<Link>()
        val starts = BING_BLOCK.findAll(html).map { it.range.first }.toList()
        for ((i, at) in starts.withIndex()) {
            val block = html.substring(at, if (i + 1 < starts.size) starts[i + 1] else html.length)
            val h2 = Regex("(?is)<h2\\b[^>]*>(.*?)</h2>").find(block)?.groupValues?.get(1)
            val a = h2?.let { A_TAG.find(it) }
            val href = a?.let { HREF.find(it.groupValues[1])?.groupValues?.get(1) }
            var url = href?.let { unwrap(Lyrics.decodeHtmlEntities(it)) }
            var title = a?.groupValues?.get(2) ?: ""
            if (url == null) for (m in A_TAG.findAll(block)) {
                val u = HREF.find(m.groupValues[1])?.groupValues?.get(1)?.let { unwrap(Lyrics.decodeHtmlEntities(it)) } ?: continue
                if (bingOwn(u)) continue
                url = u; title = m.groupValues[2]; break
            }
            if (url != null && !bingOwn(url)) add(out, url, title)
        }
        if (out.isEmpty()) for (m in BING_CK.findAll(html)) {
            val u = unwrap(Lyrics.decodeHtmlEntities(m.groupValues[1])) ?: continue
            if (!bingOwn(u)) add(out, u, "")
        }
        return out
    }

    private fun bingOwn(u: String): Boolean {
        val host = try { URI(u).host?.lowercase(Locale.ROOT) ?: return true } catch (e: Exception) { return true }
        return host.endsWith("bing.com") || host.endsWith("microsoft.com") || host.endsWith("msn.com")
    }

    private fun add(out: MutableList<Link>, url: String, titleHtml: String) {
        if (out.any { it.url == url }) return
        out.add(Link(url, Lyrics.decodeHtmlEntities(TAG.replace(titleHtml, "")).trim()))
    }

    /** The address a search result points at: DuckDuckGo's and Google's redirects, Bing's base64 one, or the link itself. */
    @JvmStatic
    fun unwrap(href: String): String? {
        var h = href.trim()
        if (h.startsWith("//")) h = "https:$h"
        val u = try { URI(h) } catch (e: Exception) { return null }
        val host = (u.host ?: "").lowercase(Locale.ROOT)
        val q = query(u.rawQuery)
        when {
            host.endsWith("duckduckgo.com") -> return q["uddg"]?.takeIf { it.startsWith("http") }
            host.endsWith("bing.com") && (u.rawPath ?: "").startsWith("/ck/") -> {
                val v = q["u"] ?: return null
                if (!v.startsWith("a1")) return null
                return try {
                    val b = v.substring(2).replace('-', '+').replace('_', '/')
                    String(android.util.Base64.decode(b + "=".repeat((4 - b.length % 4) % 4), android.util.Base64.DEFAULT), Charsets.UTF_8)
                        .takeIf { it.startsWith("http") }
                } catch (e: Exception) { null }
            }
            host.contains("google.") && u.rawPath == "/url" -> return (q["q"] ?: q["url"])?.takeIf { it.startsWith("http") }
        }
        if (h.startsWith("/")) return null
        return if (h.startsWith("http://", true) || h.startsWith("https://", true)) h else null
    }

    private fun query(raw: String?): Map<String, String> {
        val out = HashMap<String, String>()
        if (raw.isNullOrEmpty()) return out
        for (p in raw.split('&')) {
            val i = p.indexOf('=')
            if (i <= 0) continue
            try { out[p.substring(0, i)] = URLDecoder.decode(p.substring(i + 1), "UTF-8") } catch (_: Exception) {}
        }
        return out
    }

    // ---- a page's lyric lines ----------------------------------------------------------------------------------------

    private val DROP = Regex("(?is)<(script|style|noscript|head|svg|button|select|textarea|template)\\b[^>]*>.*?</\\1\\s*>")
    private val COMMENT = Regex("(?s)<!--.*?-->")
    private val BREAK = Regex("(?i)<(?:br\\b[^>]*|/?p\\b[^>]*|/div\\s*|/li\\s*|/td\\s*|/th\\s*|/tr\\s*|/h[1-6]\\s*|/blockquote\\s*|/dd\\s*|/dt\\s*)>")

    /** A page's text, one line per line break or paragraph, without scripts and empty lines. */
    @JvmStatic
    fun pageLines(html: String?): List<String> {
        if (html.isNullOrEmpty()) return emptyList()
        var s = COMMENT.replace(html, "")
        s = DROP.replace(s, "\n")
        s = BREAK.replace(s, "\n")
        s = Lyrics.decodeHtmlEntities(TAG.replace(s, ""))
        val out = ArrayList<String>()
        for (raw in s.split('\n')) {
            val l = raw.replace(' ', ' ').replace("\u200B", "").replace("\uFEFF", "").replace(Regex("\\s+"), " ").trim()
            if (l.isNotEmpty()) out.add(l)
        }
        return out
    }

    private val RUBY = Regex("(?is)<(rt|rp)\\b[^>]*>.*?</\\1\\s*>")
    private val SPAN_END = Regex("(?i)</span\\s*>")
    /** A Next.js page's data stream: `self.__next_f.push([1,"…"])` (its text rows hold the article's HTML). */
    private val PUSH = Regex("self\\.__next_f\\.push\\(\\[1,\"((?:[^\"\\\\]|\\\\.)*)\"\\]\\)")
    private val SCRIPT = Regex("(?is)<script\\b[^>]*>(.*?)</script\\s*>")
    private val LITERAL = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"(\\s*:)?")
    private val ESCAPE = Regex("\\\\(u[0-9a-fA-F]{4}|.)")
    /** Not text: a Next.js reference ("$L9"), data, a class list. */
    private val NOT_TEXT = Regex("^\\$|[{\\[]\"|\":|-\\[#|^[a-z]+:[a-z]")

    private fun unescape(s: String): String = ESCAPE.replace(s) { e ->
        val g = e.groupValues[1]
        when {
            g.length == 5 && g[0] == 'u' -> g.substring(1).toInt(16).toChar().toString()
            g == "n" -> "\n"
            g == "r" || g == "t" -> " "
            else -> g
        }
    }

    private fun textLines(lines: List<String>) = lines.filter { !NOT_TEXT.containsMatchIn(it) }

    /**
     * (original, Korean, pronunciation?) lines on any page: its text (furigana left out; a line's parts side by side in
     * spans read one per line when that finds more), the HTML a Next.js page sends in its data stream (user
     * 2026-12-02: yure.me showed "$L9" and its menu as lyrics), or the strings in its scripts. The read that finds the
     * most lines wins.
     */
    @JvmStatic
    fun pagePairs(html: String): List<Array<String>> {
        val base = RUBY.replace(html, "")
        var best = extractPairs(textLines(pageLines(base)))
        fun take(p: List<Array<String>>) { if (p.size > best.size) best = p }
        if (best.size < 3) take(extractPairs(textLines(pageLines(SPAN_END.replace(base, "<br>")))))
        val stream = StringBuilder()
        for (m in PUSH.findAll(html)) stream.append(unescape(m.groupValues[1]))
        if (stream.isNotEmpty()) take(extractPairs(textLines(pageLines(RUBY.replace(stream.toString(), "")))))
        if (best.size < 3) {
            val lines = ArrayList<String>()
            for (m in SCRIPT.findAll(base)) if (m.groupValues[1].isNotBlank() && !m.groupValues[1].contains("__next_f")) literalLines(m.groupValues[1], lines, 0)
            take(extractPairs(textLines(lines)))
        }
        return best
    }

    /** The text in a script's string literals (not the keys), one line per literal or line break, nested data too. */
    private fun literalLines(js: String, out: MutableList<String>, depth: Int) {
        for (m in LITERAL.findAll(js)) {
            if (m.groupValues[2].isNotEmpty()) continue
            val v = unescape(m.groupValues[1])
            if (v.isBlank()) continue
            if (depth < 2 && v.contains('"') && (v.contains("\":") || v.contains("\","))) { literalLines(v, out, depth + 1); continue }
            for (l in pageLines(v)) if (!l.startsWith("http") && !l.startsWith("/")) out.add(l)
        }
    }

    private fun hasKana(s: String) = s.any { it in 'ぁ'..'ゟ' || it in '゠'..'ヿ' }

    private val NOT_LYRIC = Regex("(?i)copyright|all rights reserved|[©ⓒ]|^(lyrics|music|composed|arranged|written)( by)?\\s*[:/]")

    private fun isForeignLyric(s: String): Boolean {
        if (Lyrics.hasHangul(s) || s.length > 120) return false
        if (s.contains("://") || s.contains("www.") || NOT_LYRIC.containsMatchIn(s)) return false
        return s.any { Character.isLetter(it) }
    }

    /**
     * How much a Hangul line reads as Korean (a translation) rather than Japanese written in Hangul (a pronunciation
     * line): the share of syllables Japanese sounds never give (vowels ㅓ ㅕ ㅐ…, ㅡ after other than ㅅ ㅈ ㅊ ㅆ ㅉ,
     * a final other than ㄴ ㅅ ㄱ ㅇ ㅁ).
     */
    @JvmStatic
    fun koreanScore(s: String): Double {
        var n = 0
        var ko = 0
        for (c in s) {
            if (c !in '가'..'힣') continue
            n++
            val i = c - '가'
            val ini = i / (21 * 28)
            val med = (i / 28) % 21
            val fin = i % 28
            // medials: 0 ㅏ 1 ㅐ 2 ㅑ 3 ㅒ 4 ㅓ 5 ㅔ 6 ㅕ 7 ㅖ 8 ㅗ 9 ㅘ 10 ㅙ 11 ㅚ 12 ㅛ 13 ㅜ 14 ㅝ 15 ㅞ 16 ㅟ 17 ㅠ 18 ㅡ 19 ㅢ 20 ㅣ
            val jpVowel = med in intArrayOf(0, 2, 5, 8, 9, 12, 13, 17, 20) || (med == 18 && ini in intArrayOf(9, 10, 12, 13, 14))
            // finals: 0 none, 1 ㄱ, 4 ㄴ, 16 ㅁ, 19 ㅅ, 21 ㅇ
            val jpFinal = fin == 0 || fin == 1 || fin == 4 || fin == 16 || fin == 19 || fin == 21
            if (!jpVowel || !jpFinal) ko++
        }
        return if (n == 0) 0.0 else ko.toDouble() / n
    }

    private class Chunk(val at: Int, val end: Int, val orig: String, val ko: List<String>)

    /**
     * (original, Korean, pronunciation?) from a page's lines: an original line followed by one or two Hangul lines (its
     * pronunciation and / or translation; which is which is decided over the whole page). Only the largest block of such
     * lines is kept (the lyrics; a blog's other text around them is left out). A page whose Hangul lines are only the
     * pronunciation of Japanese lines gives nothing.
     */
    @JvmStatic
    fun extractPairs(lines: List<String>): List<Array<String>> {
        val units = ArrayList<Chunk>()
        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            if (!isForeignLyric(l)) { i++; continue }
            var h = 0
            while (h < 3 && i + 1 + h < lines.size && Lyrics.hasHangul(lines[i + 1 + h])) h++
            if (h == 1 || h == 2) {
                units.add(Chunk(i, i + h, l, lines.subList(i + 1, i + 1 + h).map { it.removeSurrounding("(", ")").trim() }))
                i += 1 + h
            } else i++
        }
        if (units.isEmpty()) return emptyList()
        // the lyrics: the largest run of units with at most 2 other lines between them
        var best = 0 to 0
        var s = 0
        for (k in 1..units.size) {
            if (k == units.size || units[k].at - units[k - 1].end > 3) {
                if (k - s > best.second - best.first) best = s to k
                s = k
            }
        }
        val block = units.subList(best.first, best.second)
        val japanese = block.count { hasKana(it.orig) } * 2 >= block.size
        // with two Hangul lines: [pronunciation, translation] (the usual order) unless the page has them the other way
        var vote = 0
        for (u in block) if (u.ko.size == 2) vote += if (koreanScore(u.ko[1]) >= koreanScore(u.ko[0])) 1 else -1
        val transSecond = vote >= 0
        val out = ArrayList<Array<String>>()
        for (u in block) {
            if (u.ko.size == 2) {
                val tr = if (transSecond) u.ko[1] else u.ko[0]
                val pr = if (transSecond) u.ko[0] else u.ko[1]
                if (japanese && koreanScore(tr) < 0.12 && Lyrics.norm(tr).length >= 4) continue
                out.add(arrayOf(u.orig, tr, pr))
            } else {
                val tr = u.ko[0]
                // a Japanese line's only Hangul line may be its pronunciation, not a translation
                if (japanese && koreanScore(tr) < 0.12) continue
                out.add(arrayOf(u.orig, tr))
            }
        }
        // a page of pronunciation lines only: nothing
        return if (out.size * 2 < block.size) emptyList() else out
    }

    // ---- "nothing there" memory -------------------------------------------------------------------------------------

    /** Forgets [trackId]'s "nothing there" memory and its once-a-run retry, so the next lookup asks again. */
    @JvmStatic
    fun forgetSong(trackId: String?) {
        if (trackId == null) return
        retried.remove(trackId)
        synchronized(missLock) {
            val m = loaded()
            if (m.keys.removeAll { it.startsWith(trackId + "\u0001") }) try {
                val o = JSONObject()
                for ((k, v) in m) o.put(k, v)
                missFile(null)?.writeText(o.toString())
            } catch (_: Exception) {}
        }
    }

    private fun missKey(id: String?, what: String) = (id ?: "") + "\u0001" + what

    private fun missFile(c: Context?): File? {
        dirForTest?.let { return File(it, MISS_FILE) }
        val ctx = c ?: Img.appContext ?: return null
        return File(ctx.cacheDir, MISS_FILE)
    }

    private fun loaded(): HashMap<String, Long> {
        misses?.let { return it }
        val m = HashMap<String, Long>()
        try {
            val f = missFile(null)
            if (f != null && f.exists()) {
                val o = JSONObject(f.readText())
                for (k in o.keys()) m[k] = o.optLong(k)
            }
        } catch (_: Exception) {}
        misses = m
        return m
    }

    private fun isMiss(key: String): Boolean = synchronized(missLock) {
        val at = loaded()[key] ?: return false
        System.currentTimeMillis() - at < MISS_TTL_MS
    }

    private fun miss(key: String) = synchronized(missLock) {
        val m = loaded()
        m[key] = System.currentTimeMillis()
        try {
            val o = JSONObject()
            for ((k, v) in m) o.put(k, v)
            missFile(null)?.writeText(o.toString())
        } catch (_: Exception) {}
    }
}
