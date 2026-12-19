package com.oneuibook.siren.next.lyrics

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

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
        for (u in g) add(out, u, "")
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

    private val HREF_HTTPS = Regex("\\bhref=\"(https://[^\"]+)\"")

    /** Naver's web search page: the links to other sites, in order, without their "#section" part. */
    fun parseNaverWeb(html: String?): List<Link> {
        if (html.isNullOrEmpty()) return emptyList()
        val out = ArrayList<Link>()
        for (m in HREF_HTTPS.findAll(html)) {
            val url = Html.decode(m.groupValues[1]).substringBefore('#')
            val host = try { URI(url).host?.lowercase(Locale.ROOT) ?: continue } catch (e: Exception) { continue }
            if (host.endsWith("naver.com") || host.endsWith("naver.net") || host.endsWith("pstatic.net")) continue
            add(out, url, "")
        }
        return out
    }

    private val NAVER_URL = Regex("\\bdata-url=\"(https://[^\"]+)\"")
    private val DAUM_URL = Regex("\"TH_WEB_URL_0\"\\s*:\\s*\"(https?://[^\"]+)\"")

    /** Naver's blog search page: each post's `data-url="…"`, in order. */
    fun parseNaverBlog(html: String?): List<Link> = postLinks(html, NAVER_URL)

    /** Daum's blog search page: each post's `"TH_WEB_URL_0": "…"` (its share data), in order. */
    fun parseDaumBlog(html: String?): List<Link> = postLinks(html, DAUM_URL)

    private fun postLinks(html: String?, re: Regex): List<Link> {
        if (html.isNullOrEmpty()) return emptyList()
        val out = ArrayList<Link>()
        for (m in re.findAll(html)) {
            val url = Html.decode(m.groupValues[1])
            val path = try { URI(url).rawPath ?: "" } catch (e: Exception) { continue }
            if (path.trim('/').isEmpty()) continue   // a blog's front page
            add(out, url, "")
        }
        return out
    }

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

    private val A_TAG = Regex("(?is)<a\\b([^>]*)>(.*?)</a>")
    private val HREF = Regex("(?i)\\bhref\\s*=\\s*\"([^\"]*)\"")
    private val CLASS = Regex("(?i)\\bclass\\s*=\\s*\"([^\"]*)\"")

    /** DuckDuckGo's HTML results: `<a class="result__a" href="//duckduckgo.com/l/?uddg=<address>&…">`. Ads left out. */
    fun parseDuckDuckGo(html: String?): List<Link> {
        if (html.isNullOrEmpty()) return emptyList()
        val out = ArrayList<Link>()
        for (m in A_TAG.findAll(html)) {
            val attrs = m.groupValues[1]
            val cls = CLASS.find(attrs)?.groupValues?.get(1) ?: continue
            if (!cls.split(' ').contains("result__a")) continue
            val href = Html.decode(HREF.find(attrs)?.groupValues?.get(1) ?: continue)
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
    fun parseBing(html: String?): List<Link> {
        if (html.isNullOrEmpty()) return emptyList()
        val out = ArrayList<Link>()
        val starts = BING_BLOCK.findAll(html).map { it.range.first }.toList()
        for ((i, at) in starts.withIndex()) {
            val block = html.substring(at, if (i + 1 < starts.size) starts[i + 1] else html.length)
            val h2 = Regex("(?is)<h2\\b[^>]*>(.*?)</h2>").find(block)?.groupValues?.get(1)
            val a = h2?.let { A_TAG.find(it) }
            val href = a?.let { HREF.find(it.groupValues[1])?.groupValues?.get(1) }
            var url = href?.let { unwrap(Html.decode(it)) }
            var title = a?.groupValues?.get(2) ?: ""
            if (url == null) for (m in A_TAG.findAll(block)) {
                val u = HREF.find(m.groupValues[1])?.groupValues?.get(1)?.let { unwrap(Html.decode(it)) } ?: continue
                if (bingOwn(u)) continue
                url = u; title = m.groupValues[2]; break
            }
            if (url != null && !bingOwn(url)) add(out, url, title)
        }
        if (out.isEmpty()) for (m in BING_CK.findAll(html)) {
            val u = unwrap(Html.decode(m.groupValues[1])) ?: continue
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
        out.add(Link(url, Html.decode(Html.TAG.replace(titleHtml, "")).trim()))
    }

    /** The address a search result points at: DuckDuckGo's and Google's redirects, Bing's base64 one, or the link itself. */
    fun unwrap(href: String): String? {
        var h = href.trim()
        if (h.startsWith("//")) h = "https:$h"
        val u = try { URI(h) } catch (e: Exception) { return null }
        val host = (u.host ?: "").lowercase(Locale.ROOT)
        val q = WebPage.query(u.rawQuery)
        when {
            host.endsWith("duckduckgo.com") -> return q["uddg"]?.takeIf { it.startsWith("http") }
            host.endsWith("bing.com") && (u.rawPath ?: "").startsWith("/ck/") -> {
                val v = q["u"] ?: return null
                if (!v.startsWith("a1")) return null
                return try {
                    val b = v.substring(2).replace('-', '+').replace('_', '/')
                    String(java.util.Base64.getMimeDecoder().decode(b + "=".repeat((4 - b.length % 4) % 4)), Charsets.UTF_8)
                        .takeIf { it.startsWith("http") }
                } catch (e: Exception) { null }
            }
            host.contains("google.") && u.rawPath == "/url" -> return (q["q"] ?: q["url"])?.takeIf { it.startsWith("http") }
        }
        if (h.startsWith("/")) return null
        return if (h.startsWith("http://", true) || h.startsWith("https://", true)) h else null
    }



}

/** Reading lyric lines off a page. */
object WebPage {
    internal fun query(raw: String?): Map<String, String> {
        val out = HashMap<String, String>()
        if (raw.isNullOrEmpty()) return out
        for (p in raw.split('&')) {
            val i = p.indexOf('=')
            if (i <= 0) continue
            try { out[p.substring(0, i)] = URLDecoder.decode(p.substring(i + 1), "UTF-8") } catch (_: Exception) {}
        }
        return out
    }

    private val SKIP_HOSTS = listOf("namu.wiki", "youtube.com", "youtu.be", "genius.com", "duckduckgo.com", "bing.com",
        "google.", "microsoft.com", "msn.com", "spotify.com", "apple.com", "melon.com", "music.bugs.co.kr", "genie.co.kr",
        "wikipedia.org", "x.com", "twitter.com", "instagram.com", "facebook.com", "tiktok.com")

    /** The address to fetch for a search result: https only, a Naver blog's mobile page; null for sites left out. */
    fun pageUrl(url: String): String? {
        var s = url.trim().substringBefore('#')
        if (s.startsWith("http://", true)) s = "https://" + s.substring(7)
        val u = try { URI(s) } catch (e: Exception) { return null }
        if (!"https".equals(u.scheme, true)) return null
        val host = (u.host ?: return null).lowercase(Locale.ROOT)
        if (SKIP_HOSTS.any { host == it || host.endsWith(".$it") || (it.endsWith(".") && host.contains(it)) }) return null
        // Naver's desktop blog page is a frame around the post; the mobile page has the post itself
        if (host == "blog.naver.com" || host == "m.blog.naver.com") {
            val q = WebPage.query(u.rawQuery)
            val id = q["blogId"]
            val no = q["logNo"]
            if (id != null && no != null) return "https://m.blog.naver.com/$id/$no"
            val p = (u.rawPath ?: "").trim('/').split('/')
            if (p.size >= 2 && p[1].all { it.isDigit() }) return "https://m.blog.naver.com/" + p[0] + "/" + p[1]
            return null
        }
        return s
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

    /** The page's text lines; a footnote's own line ("[6] …") left out and footnote marks ("속[6]") taken off (b84). */
    private fun textLines(lines: List<String>) = lines.filter { !NOT_TEXT.containsMatchIn(it) && !Pairs.FOOTNOTE_LINE.containsMatchIn(it) }
        .map { Pairs.noFootnotes(it) }.filter { it.isNotEmpty() }

    /**
     * (original, Korean, pronunciation?) lines on any page: its text (furigana left out; a line's parts side by side in
     * spans read one per line when that finds more), the HTML a Next.js page sends in its data stream (user
     * 2026-12-02: yure.me showed "$L9" and its menu as lyrics), or the strings in its scripts. The read that finds the
     * most lines wins.
     */
    fun pagePairs(html: String): List<PageLine> {
        val base = RUBY.replace(html, "")
        var best = extractPairs(textLines(Html.lines(base)))
        fun take(p: List<PageLine>) { if (p.size > best.size) best = p }
        if (best.size < 3) take(extractPairs(textLines(Html.lines(SPAN_END.replace(base, "<br>")))))
        val stream = StringBuilder()
        for (m in PUSH.findAll(html)) stream.append(unescape(m.groupValues[1]))
        if (stream.isNotEmpty()) take(extractPairs(textLines(Html.lines(RUBY.replace(stream.toString(), "")))))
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
            for (l in Html.lines(v)) if (!l.startsWith("http") && !l.startsWith("/")) out.add(l)
        }
    }

    private fun hasKana(s: String) = s.any { it in 'ぁ'..'ゟ' || it in '゠'..'ヿ' }

    private val NOT_LYRIC = Regex("(?i)copyright|all rights reserved|[©ⓒ]|^(lyrics|music|composed|arranged|written)( by)?\\s*[:/]")

    private fun isForeignLyric(s: String): Boolean {
        if (LyricsText.hasHangul(s) || s.length > 120) return false
        if (s.contains("://") || s.contains("www.") || NOT_LYRIC.containsMatchIn(s)) return false
        return s.any { Character.isLetter(it) }
    }

    /**
     * How much a Hangul line reads as Korean (a translation) rather than Japanese written in Hangul (a pronunciation
     * line): the share of syllables Japanese sounds never give (vowels ㅓ ㅕ ㅐ…, ㅡ after other than ㅅ ㅈ ㅊ ㅆ ㅉ,
     * a final other than ㄴ ㅅ ㄱ ㅇ ㅁ).
     */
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

    /** A Hangul line with this share of its original line's kana sound in it is that line's pronunciation (b87, my number). */
    const val SOUND_SHARE = 0.6f

    private class Chunk(val at: Int, val end: Int, val orig: String, val ko: List<String>)

    /**
     * (original, Korean, pronunciation?) from a page's lines: an original line followed by one or two Hangul lines (its
     * pronunciation and / or translation; which is which is decided over the whole page). Only the largest block of such
     * lines is kept (the lyrics; a blog's other text around them is left out). A page whose Hangul lines are only the
     * pronunciation of Japanese lines gives nothing.
     */
    fun extractPairs(lines: List<String>): List<PageLine> {
        // (b92, user 12-12 風神 "맨막줄 잘림": the last line "はず…だから" lost its translation: the page's own Korean text
        // right after it ("출처 …", "#태그", "공감") made three Hangul lines in a row, and such a line was dropped whole. A
        // heading or tag line ends a line's Korean lines; with three in a row, the page's usual one or two are the line's)
        fun korean(at: Int) = at < lines.size && LyricsText.hasHangul(lines[at]) && !Pairs.isMetaLine(lines[at]) && !lines[at].trimStart().startsWith("#")
        fun hangulAfter(i: Int): Int { var h = 0; while (h < 3 && korean(i + 1 + h)) h++; return h }
        val usual = (lines.indices).filter { isForeignLyric(lines[it]) }.map(::hangulAfter).filter { it == 1 || it == 2 }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 2
        val units = ArrayList<Chunk>()
        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            if (!isForeignLyric(l)) { i++; continue }
            val h = hangulAfter(i).let { if (it == 3) usual else it }
            if (h == 1 || h == 2) {
                units.add(Chunk(i, i + h, l, lines.subList(i + 1, i + 1 + h).map { it.removeSurrounding("(", ")").trim() }))
                i += 1 + h
            } else i++
        }
        if (units.isEmpty()) return emptyList()
        // the lyrics: the largest run of units with at most 2 other lines between them; a lyric line the page leaves
        // untranslated (b84, Vaundy replica: "Hey Space Oddity." … "“That's a replica.”", six English lines) is not one
        fun gap(k: Int) = (units[k - 1].end + 1 until units[k].at).count { !isForeignLyric(lines[it]) }
        var best = 0 to 0
        var s = 0
        for (k in 1..units.size) {
            if (k == units.size || gap(k) > 2) {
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
        val out = ArrayList<PageLine>()
        // (b87, user 12-12 Vaundy 風神: 誰よりも, ジリジリ, トクトク bare between translated lines) whether a Hangul line is
        // the line's sound is read against the line's own kana first: a short Korean word such as 누구보다도, 찌릿찌릿,
        // 콩닥콩닥 has only syllables Japanese also gives, so the syllable rule ([koreanScore]) took it for a pronunciation
        // and the line was dropped. The syllable rule stays for lines whose kana don't tell (kanji, too few kana)
        // (2.8.2, user 12-13 on b105, Vaundy NEO JAPAN "여기 누락": ディストピア stood bare between translated lines. A line
        // written in katakana alone is a loanword, and its Korean is the same word, 디스토피아: the translation is the
        // sound, so sounding like the line does not make it a pronunciation to drop: where the line has both Korean
        // lines, and where it has one on a page whose other one-line lines are translations, not sounds)
        val ones = block.filter { it.ko.size == 1 && !isLoanword(it.orig) }.mapNotNull { u -> (if (japanese) Pairs.kanaSound(u.orig) else null)?.let { Pairs.soundsLike(it, u.ko[0]) >= SOUND_SHARE } }
        val onesTranslate = ones.count { !it } > ones.count { it }
        for (u in block) {
            val sound = if (japanese) Pairs.kanaSound(u.orig) else null
            fun isSound(h: String) = Pairs.soundsLike(sound!!, h) >= SOUND_SHARE
            val loan = isLoanword(u.orig)
            if (u.ko.size == 2) {
                var tr = if (transSecond) u.ko[1] else u.ko[0]
                var pr = if (transSecond) u.ko[0] else u.ko[1]
                if (sound != null) {
                    if (isSound(tr)) { if (isSound(pr)) { if (!loan) continue } else { val t = tr; tr = pr; pr = t } }
                } else if (japanese && koreanScore(tr) < 0.12 && LyricsText.norm(tr).length >= 4) continue
                out.add(PageLine(u.orig, tr, pr))
            } else {
                val tr = u.ko[0]
                // a Japanese line's only Hangul line may be its pronunciation, not a translation
                if (if (sound != null) isSound(tr) && !(loan && onesTranslate) else japanese && koreanScore(tr) < 0.12) continue
                out.add(PageLine(u.orig, tr))
            }
        }
        // a page of pronunciation lines only: nothing
        return if (out.size * 2 < block.size) emptyList() else out
    }

    /** A line written in katakana alone (two or more; spaces, marks and digits aside): a loanword, whose Korean is its sound. */
    internal fun isLoanword(line: String): Boolean {
        val letters = line.filter { it.isLetter() || it == 'ー' }
        return letters.length >= 2 && letters.all { it in '\u30A0'..'\u30FF' }
    }

}
