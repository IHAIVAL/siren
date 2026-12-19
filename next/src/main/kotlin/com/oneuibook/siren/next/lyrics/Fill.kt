package com.oneuibook.siren.next.lyrics

import org.json.JSONObject
import java.io.File

/**
 * A source that fills in after the synced providers (§3.3): Korean lines for lyrics that have none, or the lyrics
 * themselves when no provider had any.
 */
interface FillSource {
    val id: String
    /** [base]: the lyrics so far (null: none). The lyrics with this source's lines, or null when it had nothing usable. */
    fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics?
}

/**
 * The fill order (0.0.7 feedback 18, "웹가사 우선도 티스토리 나무위키 블로그": it was 12-02's "web search → Namuwiki"):
 * Tistory posts the web search found → Namuwiki → the other pages it found (Naver blogs and the rest) → YouTube →
 * Genius. A source is asked only while the lyrics still want it: none yet, or a foreign song without its Korean lines.
 * A source that found nothing for a song is not asked again for three days ([misses]).
 */
class Fill(private val sources: List<FillSource>, private val misses: Misses? = null) {
    /**
     * [ids]: Settings > Lyrics' switched-on fill sources in the user's order (null: all, the built-in order). [loose]: the
     * lyrics of another version of the song ([Loose]), asked when nothing had lyrics, right after Namuwiki (old order:
     * "if (r == null) r = LyricsSearch.loose(…)" in Namuwiki's turn), or after the last source when Namuwiki is off.
     * [stop]: true once the song is no longer wanted (Q3): no further source is asked.
     */
    fun run(q: LyricsQuery, start: Lyrics?, wantKo: Boolean, key: String, ids: List<String>? = null, loose: ((LyricsQuery) -> Lyrics?)? = null,
            stop: () -> Boolean = { false }): Lyrics? {
        var r = start
        var looseDone = loose == null
        fun tryLoose() {
            if (looseDone || stop()) return
            looseDone = true
            if (r != null) return
            val got = runCatching { loose!!(q) }.getOrNull()
            LyricsTrail.add(key, LyricsTrail.Step(LOOSE, if (got == null) LyricsTrail.What.NONE else LyricsTrail.What.USED, got?.let { LyricsTrail.syncKind(it) }))
            r = got
        }
        // (b84, user 12-12 "가사 출처우선도 재조정", "걍 웹 최상단. 근데 읽기쉬운 순으로"): the web's pages (yure.me, Tistory,
        // the other blogs) are one turn, at the first of them in the order: the search's top pages, the easiest to read
        // taken ([WebTop])
        // (3.0.1, user card 12-19 "yure·나무위키 먼저": Namuwiki is read in the same turn and judged with the web's pages, at
        // the first of them in the order; the web's pages switched off, it is asked alone)
        val order = ids ?: sources.map { it.id }
        val top = sources.firstOrNull { it is WebTop } as WebTop?
        val pool = WebTop.KINDS + (if (top?.hasNamu == true) setOf(WebTop.NAMU) else emptySet())
        val kinds = order.filter { it in pool }.toSet()
        val alone = kinds == setOf(WebTop.NAMU)
        var webDone = false
        val sources = order.mapNotNull { id ->
            if (id in pool && top != null && !alone) { if (webDone) null else { webDone = true; top.only(kinds) } }
            else sources.firstOrNull { it.id == id && it !is WebTop }
        }
        // (user 12-07, "출처 우선에 yure.me도 추가", "가중치는 성능 먹으니 단순하게"): the sources in their fixed order, and
        // the FIRST whose Korean lines cover [ENOUGH] of the lines is taken; one that covers less is kept only as the best
        // so far, and the next source is asked on the lyrics as they were (no scoring, no reading of several at once)
        var base = r
        var best: Lyrics? = null; var bestShare = -1f; var bestId: String? = null
        for (s in sources) {
            // (2.0.0 b68 Q3: the song was skipped past: no further source; what was found is kept)
            if (stop()) break
            val cur = r
            if (cur == null) {
                ask(s, q, null, wantKo, key)?.let { got -> r = got; base = got; LyricsTrail.add(key, used(s, got, null)) }
                if (s.id == "namu" || s is WebTop && s.asksNamu) tryLoose()
                if (r != null && (!wantKo || !LyricsText.needsKorean(r!!) || share(r!!) >= ENOUGH)) break
                continue
            }
            if (!wantKo || !LyricsText.needsKorean(cur) || share(cur) >= ENOUGH) break
            val got = ask(s, q, base, wantKo, key) ?: continue
            val sh = share(got)
            if (sh >= ENOUGH) { r = got; LyricsTrail.add(key, used(s, got, base)); best = null; break }
            LyricsTrail.add(key, LyricsTrail.Step(stepId(s, got), LyricsTrail.What.OTHER, LyricsTrail.site(got.page.takeIf { it != base?.page }), lastMs.get() ?: -1L))
            if (sh > bestShare) { best = got; bestShare = sh; bestId = stepId(s, got) }
        }
        // none covered enough: the one that covered the most (over what the lyrics had of their own)
        best?.let { b -> if (bestShare > share(r ?: b)) { r = b; LyricsTrail.mark(key, bestId!!) } }
        tryLoose()
        return r
    }

    private fun used(s: FillSource, got: Lyrics, base: Lyrics?) =
        LyricsTrail.Step(stepId(s, got), LyricsTrail.What.USED, LyricsTrail.site(got.page.takeIf { it != base?.page }), lastMs.get() ?: -1L)

    /** The source a step is named after: the web's turn that took Namuwiki's article is Namuwiki's step (3.0.1). */
    private fun stepId(s: FillSource, got: Lyrics?): String =
        if (s is WebTop && got?.page?.let { Namuwiki.docOf(it) } != null) WebTop.NAMU else s.id

    /** How long this thread's last [ask] took (Q6: the source sheet's times; two lookups run at once, Q3). */
    private val lastMs = ThreadLocal<Long>()

    /**
     * One source's turn: its lyrics, or null (remembered as a miss, or skipped as one). Only a real "nothing there" is
     * remembered (3.0.1 N3: a bot check, a time-out or a search that did not answer was kept three days as "this song has
     * none", "나무위키 가사 있는데 못가져올때 있음"); why it had nothing goes in the trail ([FillWhy], N9).
     */
    private fun ask(s: FillSource, q: LyricsQuery, r: Lyrics?, wantKo: Boolean, key: String): Lyrics? {
        val what = s.id + if (r == null) ":plain" else ":ko"
        if (misses?.isMiss(key, what) == true) { LyricsTrail.add(key, LyricsTrail.Step(s.id, LyricsTrail.What.SKIPPED)); return null }
        val t0 = System.currentTimeMillis()
        FillWhy.clear()
        val res = runCatching { s.fill(q, r, wantKo) }
        val got = res.getOrNull()
        val why = res.exceptionOrNull()?.let { e -> FillWhy.Why("stopped: " + e.javaClass.simpleName, flaky = true) } ?: FillWhy.take()
        val ms = System.currentTimeMillis() - t0
        lastMs.set(ms)
        if (got == null) {
            if (why?.flaky != true) misses?.miss(key, what)
            LyricsTrail.add(key, LyricsTrail.Step(s.id, LyricsTrail.What.NONE, why?.text, ms = ms))
            return null
        }
        return got
    }


    /** A song's misses are forgotten: the next [run] asks every source again. */
    fun forget(key: String) { misses?.forget(key) }

    companion object {
        /** The loose lookup's id in the trail (the source sheet's "다른 버전 가사"). */
        const val LOOSE = "loose"
        /** A source's Korean lines are taken when they cover this share of the lines that want one (user 12-07). */
        const val ENOUGH = 0.6f

        /** The share of the lines wanting a Korean line (sung, with letters, not Korean already) that have one. */
        fun share(r: Lyrics): Float {
            val want = r.lines.filter { !it.credit && it.text.any(Char::isLetter) && !LyricsText.hasHangul(it.text) }
            if (want.isEmpty()) return 1f
            return want.count { !it.trans.isNullOrBlank() } / want.size.toFloat()
        }

        /** The user's order (0.0.7 feedback 18, 12-07): yure.me → Tistory → Namuwiki → other blogs → YouTube → Genius (Bugs removed, user 12-20 "웹 출처에 벅스 지우라니까"). */
        fun default(http: LyricsHttp, missFile: File, player: ((String) -> JSONObject?)? = null): Fill {
            val web = WebSearch(http, GoogleSearch::search)
            val found = Found(web)
            val namu = NamuFill(Namuwiki(http, web))
            return Fill(listOf(WebTop(http, found, web, namu = namu), namu,
                YouTubeFill(YouTube(http, player)), GeniusFill(Genius(http))), Misses(missFile).also { runCatching { it.dropBefore301() } })
        }
    }
}

/**
 * Why a fill source's last answer on this thread was "nothing" (3.0.1 N9: the source sheet and the self test said only
 * "없음", so a Namuwiki miss could not be told from a bot check), and whether it may be different soon ([Why.flaky], N3:
 * a bot check, a time-out, a server error or a search that did not answer is not remembered as the song having none).
 * A source says it just before it returns null; [Fill] takes it.
 */
object FillWhy {
    data class Why(val text: String, val flaky: Boolean)
    private val now = ThreadLocal<Why?>()

    /** Nothing there for this song: remembered three days. */
    fun none(why: String) = now.set(Why(why.take(MAX), false))

    /** Nothing this time (no answer, a bot check, a server error): asked again at the next lookup. */
    fun failed(why: String) = now.set(Why(why.take(MAX), true))

    internal fun clear() = now.remove()
    internal fun take(): Why? = now.get().also { now.remove() }

    /** A log's last line (a source's own steps, [Namuwiki.find]'s), for [none] / [failed]. */
    fun lastLine(log: CharSequence): String = log.lineSequence().map { it.trim() }.lastOrNull { it.isNotEmpty() }.orEmpty()

    private const val MAX = 90
}

/** "Nothing there" per song and source, kept [ttlMs] on disk (old app: 3 days for the web, 14 for Genius / YouTube). */
class Misses(private val file: File?, private val ttlMs: Long = 3L * 24 * 3600 * 1000, private val now: () -> Long = System::currentTimeMillis) {
    private var map: HashMap<String, Long>? = null

    private fun loaded(): HashMap<String, Long> = map ?: HashMap<String, Long>().also { m ->
        runCatching { if (file != null && file.isFile) JSONObject(file.readText()).let { o -> o.keys().forEach { m[it] = o.optLong(it) } } }
        map = m
    }

    @Synchronized fun isMiss(key: String, what: String): Boolean = isMiss(key, what, ttlMs)

    /** As [isMiss] with a shorter time of its own ([ttl] ≤ the file's [ttlMs], 2.0.0 b68 L3). */
    @Synchronized fun isMiss(key: String, what: String, ttl: Long): Boolean = loaded()["$key\u0001$what"]?.let { now() - it < minOf(ttl, ttlMs) } == true

    @Synchronized fun miss(key: String, what: String) {
        val m = loaded()
        m["$key\u0001$what"] = now()
        m.entries.removeAll { now() - it.value > ttlMs }
        runCatching { file?.parentFile?.mkdirs(); file?.writeText(JSONObject(m as Map<*, *>).toString()) }
    }

    /** Every song's misses of [what] exactly go (a rule that wrote them changed, 2.0.0 b68 L5). */
    @Synchronized fun dropWhat(what: String) {
        if (loaded().keys.removeAll { it.substringAfter('\u0001') == what }) runCatching { file?.writeText(JSONObject(loaded() as Map<*, *>).toString()) }
    }

    /**
     * The misses written before 3.0.1 go, once for this file (3.0.1 N3): Namuwiki's ("not this song's article" for a name
     * written another way, bot checks, time-outs kept as none) and the web's for Korean lines; those songs are asked
     * again. A mark is kept with the misses after it ran.
     */
    @Synchronized fun dropBefore301() {
        val k = "\u0002dropped-3.0.1"
        if (loaded().containsKey(k)) return
        // (and YouTube's: every video's captions came empty, kept as "this song's video has none")
        listOf("namu:ko", "namu:plain", "web:ko", "youtube:ko", "youtube:plain").forEach(::dropWhat)
        loaded()[k] = Long.MAX_VALUE / 2
        runCatching { file?.parentFile?.mkdirs(); file?.writeText(JSONObject(loaded() as Map<*, *>).toString()) }
    }

    /** Forgets a song's misses (the user asks for its lyrics again). */
    @Synchronized fun forget(key: String) {
        if (loaded().keys.removeAll { it.startsWith("$key\u0001") }) runCatching { file?.writeText(JSONObject(loaded() as Map<*, *>).toString()) }
    }
}

/**
 * A page's lines on lyrics: laid on synced ones ([Pairs.lay]: word-synced keep their lines, line-synced take the page's,
 * the page's other text left out), else matched line by line.
 */
internal fun onLyrics(base: Lyrics, pairs: List<PageLine>, source: String, keepMissing: Pairs.Keep): Lyrics? {
    if (base.synced) Pairs.lay(base, pairs, wantKo = true, keepMissing = keepMissing)?.let { r ->
        if (r.lines.any { !it.trans.isNullOrEmpty() }) return r.copy(source = join(source, base.source))
    }
    return enough(base, pairs)?.copy(source = join(source, base.source))
}

/**
 * The pairs' Korean lines on [base] by their text, when a quarter of the lines (at least 2) match; null otherwise
 * (another song or version; old LyricsGenius.apply).
 */
internal fun enough(base: Lyrics, pairs: List<PageLine>): Lyrics? {
    if (base.lines.isEmpty() || pairs.isEmpty()) return null
    val (r, n) = Pairs.apply(base, pairs)
    return if (n >= maxOf(2, minOf(base.lines.size, pairs.size) / 4)) r else null
}

internal fun join(a: String, b: String) = if (b.isEmpty()) a else "$a · $b"

/**
 * A source's pages read in their rank order, [AT_ONCE] fetched together (2.0.0 b68 Q4, "가사 매칭속도도 좀": one after
 * another, up to 7 s each, before), each within [TIMEOUT_MS]. The first page that fits is taken; at most [AT_ONCE] − 1
 * more were asked for.
 */
internal object Pages {
    const val AT_ONCE = 3
    const val TIMEOUT_MS = 4000
    private val pool = java.util.concurrent.Executors.newFixedThreadPool(6) { r -> Thread(r, "lyrics-page").apply { isDaemon = true } }

    /** (url, its body or null) in [urls]' order. */
    fun inOrder(http: LyricsHttp, urls: Sequence<String>): Sequence<Pair<String, String?>> = sequence {
        val it = urls.iterator()
        val q = ArrayDeque<Pair<String, java.util.concurrent.Future<String?>>>()
        fun more() {
            while (q.size < AT_ONCE && it.hasNext()) {
                val u = it.next()
                q.addLast(u to pool.submit(java.util.concurrent.Callable { runCatching { http.get(u, emptyMap(), TIMEOUT_MS) }.getOrNull() }))
            }
        }
        more()
        while (q.isNotEmpty()) {
            val (u, f) = q.removeFirst()
            val body = runCatching { f.get() }.getOrNull()
            more()
            yield(u to body)
        }
    }
}

/**
 * One song's web search, asked once for both of [WebFill]'s turns (the Tistory posts first, the other pages after
 * Namuwiki): the last few queries' links are kept.
 */
class Found(private val web: WebSearch) {
    private val kept = object : LinkedHashMap<String, List<WebSearch.Link>?>(8, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<WebSearch.Link>?>) = size > 8
    }
    fun links(q: String): List<WebSearch.Link>? {
        synchronized(kept) { if (kept.containsKey(q)) return kept[q] }
        val l = web.blogSearch(q, null)
        synchronized(kept) { kept[q] = l }
        return l
    }
}

/**
 * Blogs and lyric pages a web search finds, in the search's own rank order (user 12-02); [which] of them: the Tistory
 * posts ([TISTORY], asked before Namuwiki) or the others ([OTHERS], after it).
 */
class WebFill(private val http: LyricsHttp, private val found: Found, private val which: String = OTHERS) : FillSource {
    override val id = which
    private val pages = 5
    companion object {
        const val TISTORY = "tistory"
        const val OTHERS = "web"
        fun tistory(url: String): Boolean {
            val host = runCatching { java.net.URI(url).host }.getOrNull()?.lowercase() ?: return false
            return host == "tistory.com" || host.endsWith(".tistory.com")
        }
    }
    private val label = if (which == TISTORY) "Tistory" else "Web"

    override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? {
        val names = Namuwiki.artistAliases(q.primary).map { LyricsText.norm(it) }.filter { it.length >= 2 }
        for ((url, got) in Pages.inOrder(http, urls(q))) {
            val html = got ?: continue
            val pairs = WebPage.pagePairs(html)
            if (base != null) {
                if (pairs.size < 3) continue
                onLyrics(base, pairs, label, keepMissing = Pairs.Keep.BETWEEN_LYRIC)?.let { return it.copy(page = url) }
            } else {
                val page = LyricsText.norm(html)
                val titled = LyricsText.norm(q.clean).let { it.length >= 2 && page.contains(it) }
                if (!titled || names.none { page.contains(it) } || pairs.size < 6) continue
                return Pairs.plain(if (wantKo) pairs else pairs.map { it.copy(ko = null) }, label).copy(page = url)
            }
        }
        return null
    }

    /** The first search's pages, then (a romaji artist) those found with the name in Hangul (user 12-02, 星街すいせい). */
    private fun urls(q: LyricsQuery): Sequence<String> = sequence {
        val seen = HashSet<String>()
        for (artist in listOfNotNull(q.primary, Namuwiki.artistReading(q.primary))) {
            val links = found.links("$artist ${q.alt ?: q.clean} 가사 번역") ?: continue
            for (u in links.mapNotNull { WebPage.pageUrl(it.url) }.distinct().filter { tistory(it) == (which == TISTORY) && !YureFill.yure(it) }.take(pages)) if (seen.add(u)) yield(u)
        }
    }
}

/**
 * yure.me (user 12-07, "출처 우선에 yure.me도 추가"): a site of Japanese and English songs with the original, the
 * pronunciation and the Korean line of each lyric line (a Next.js page, read by [WebPage.pagePairs]); first in the fill
 * order. Its pages come from the song's web search; only a foreign song with no Korean lines yet asks the search once
 * more, for "site:yure.me".
 */
class YureFill(private val http: LyricsHttp, private val found: Found, private val web: WebSearch) : FillSource {
    override val id = ID
    companion object {
        const val ID = "yure"
        const val LABEL = "yure.me"
        fun yure(url: String): Boolean {
            val host = runCatching { java.net.URI(url).host }.getOrNull()?.lowercase() ?: return false
            return host == "yure.me" || host.endsWith(".yure.me")
        }
    }

    override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? {
        val names = Namuwiki.artistAliases(q.primary).map { LyricsText.norm(it) }.filter { it.length >= 2 }
        for ((url, got) in Pages.inOrder(http, urls(q, base))) {
            val html = got ?: continue
            val pairs = WebPage.pagePairs(html)
            if (base != null) {
                if (pairs.size < 3) continue
                onLyrics(base, pairs, LABEL, keepMissing = Pairs.Keep.BETWEEN)?.let { return it.copy(page = url) }
            } else {
                val page = LyricsText.norm(html)
                val titled = listOfNotNull(q.clean, q.alt).any { val n = LyricsText.norm(it); n.length >= 2 && page.contains(n) }
                if (!titled || names.none { page.contains(it) } || pairs.size < 6) continue
                return Pairs.plain(if (wantKo) pairs else pairs.map { it.copy(ko = null) }, LABEL).copy(page = url)
            }
        }
        return null
    }

    private fun urls(q: LyricsQuery, base: Lyrics?): Sequence<String> = sequence {
        val seen = HashSet<String>()
        val links = found.links("${q.primary} ${q.alt ?: q.clean} 가사 번역").orEmpty()
        for (u in links.map { it.url }.filter(::yure).mapNotNull { WebPage.pageUrl(it) }.take(2)) if (seen.add(u)) yield(u)
        if (seen.isNotEmpty()) return@sequence
        // a Japanese or English song still without its Korean lines: one search of the site itself
        val foreign = if (base != null) LyricsText.needsKorean(base) && !base.hasTrans else !LyricsText.hasHangul(q.title + q.artist)
        if (!foreign) return@sequence
        val more = runCatching { web.webSearch("site:yure.me ${q.primary} ${q.alt ?: q.clean}", null) }.getOrNull().orEmpty()
        for (u in more.map { it.url }.filter(::yure).mapNotNull { WebPage.pageUrl(it) }.take(2)) if (seen.add(u)) yield(u)
    }
}

/**
 * The web's pages as one turn (b84, user 12-12 "가사 출처우선도 재조정", "걍 웹 최상단. 근데 읽기쉬운 순으로"; it was
 * yure.me → Tistory → Namuwiki → the other blogs, each a turn of its own): the song's web search's top pages of the kinds
 * switched on ([kinds]: yure.me, Tistory, the other pages), at most [PAGES] read, and (3.0.1, user card 12-19 "yure·나무위키
 * 먼저") Namuwiki's article in the same turn ([namu], when [NAMU] is among [kinds]).
 *
 * One search (3.0.1 P2): its namu.wiki links go to Namuwiki, the rest are the pages; Namuwiki's own article names are asked
 * while it runs (P7). For Korean lines on lyrics every answer is laid on them and the one covering the most lines
 * ([Fill.share]) is taken; one that covers [CLEAN] ends the reading; of answers within [TIE] of the best the first in
 * [rank] (yure.me and Namuwiki, Tistory, Naver blogs, the others), then the higher in the search. With no lyrics yet,
 * only a page that is plainly this song's lyrics ([plainFits], P6), by the same order. A Japanese or English song with no
 * yure.me page among them asks for one ("site:yure.me") as before.
 */
class WebTop(private val http: LyricsHttp, private val found: Found, private val web: WebSearch, private val kinds: Set<String> = KINDS,
             private val namu: NamuFill? = null) : FillSource {
    override val id = ID

    /** This source with only [k] of the page kinds (Settings > Lyrics' switched-on ones). */
    fun only(k: Set<String>) = if (k == kinds) this else WebTop(http, found, web, k, namu)

    /** It can read Namuwiki in its turn. */
    val hasNamu: Boolean get() = namu != null

    /** It reads Namuwiki in its turn. */
    val asksNamu: Boolean get() = namu != null && NAMU in kinds

    companion object {
        const val ID = "web"
        const val NAMU = "namu"
        val KINDS = setOf(YureFill.ID, WebFill.TISTORY, WebFill.OTHERS)
        const val PAGES = 6
        const val CLEAN = 0.95f
        const val TIE = 0.05f
        /** How long the turn waits for Namuwiki once the pages are read. */
        const val NAMU_WAIT_MS = 15_000L
        private val pool = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r, "lyrics-pool").apply { isDaemon = true } }
        fun kind(url: String) = if (YureFill.yure(url)) YureFill.ID else if (WebFill.tistory(url)) WebFill.TISTORY else WebFill.OTHERS
        private fun label(kind: String) = when (kind) { YureFill.ID -> YureFill.LABEL; WebFill.TISTORY -> "Tistory"; else -> "Web" }

        /** The order among answers about as good (user card 12-19): yure.me and Namuwiki, Tistory, Naver blogs, the others. */
        fun rank(url: String?): Int {
            if (url == null) return 0   // (Namuwiki's article)
            val host = runCatching { java.net.URI(url).host }.getOrNull()?.lowercase() ?: return 3
            return when {
                YureFill.yure(url) || host == "namu.wiki" -> 0
                WebFill.tistory(url) -> 1
                host == "blog.naver.com" || host == "m.blog.naver.com" -> 2
                else -> 3
            }
        }

        private val TITLE = Regex("(?is)<title[^>]*>(.*?)</title>")
        private val HEAD = Regex("(?is)<h[1-3]\\b[^>]*>(.*?)</h[1-3]>")

        /**
         * A page that is plainly this song's lyrics, for a song with none yet (3.0.1 P6: a list of a singer's karaoke
         * numbers passed): the song's title in the page's title or first heading, the artist named (spaces and marks left
         * out), 12 lines at least, half of the originals 6 letters or more.
         */
        fun plainFits(html: String, pairs: List<PageLine>, q: LyricsQuery): Boolean {
            if (pairs.size < 12) return false
            if (pairs.count { LyricsText.norm(it.orig).length >= 6 } * 2 < pairs.size) return false
            val heads = listOfNotNull(TITLE.find(html)?.groupValues?.get(1), HEAD.find(html)?.groupValues?.get(1))
                .map { LyricsText.norm(Html.decode(Html.TAG.replace(it, " "))) }
            val titled = listOfNotNull(q.clean, q.alt).any { val n = LyricsText.norm(it); n.length >= 2 && heads.any { h -> h.contains(n) } }
            return titled && Namuwiki.namesArtist(html, q.primary)
        }
    }

    /** One answer: its lyrics, how much it covers, its [rank] and its place in the search. */
    private class Cand(val r: Lyrics, val share: Float, val rank: Int, val at: Int)

    /** The search, once: the pages of the kinds switched on and the namu.wiki links, in its order. */
    private class Searched(val pages: List<String>, val namu: List<String>, val noAnswer: Boolean)

    private fun searched(q: LyricsQuery, pageKinds: Set<String>): Searched {
        val pages = ArrayList<String>(); val namuLinks = ArrayList<String>()
        var noAnswer = false
        for (artist in listOfNotNull(q.primary, Namuwiki.artistReading(q.primary))) {
            val links = found.links("$artist ${q.alt ?: q.clean} 가사 번역") ?: run { noAnswer = true; null } ?: continue
            for (l in links) {
                if (Namuwiki.docOf(l.url) != null) { if (l.url !in namuLinks) namuLinks += l.url; continue }
                val u = WebPage.pageUrl(l.url) ?: continue
                if (kind(u) in pageKinds && u !in pages && pages.size < PAGES) pages += u
            }
        }
        return Searched(pages, namuLinks, noAnswer && pages.isEmpty() && namuLinks.isEmpty())
    }

    override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? {
        val pageKinds = kinds.filter { it in KINDS }.toSet()
        val withNamu = asksNamu
        if (pageKinds.isEmpty()) return if (withNamu) namu!!.fill(q, base, wantKo) else null
        val search = pool.submit(java.util.concurrent.Callable { searched(q, pageKinds) })
        // (P7) Namuwiki's article names asked while the search runs; the search's namu.wiki links after them
        val namuF = if (!withNamu) null else pool.submit(java.util.concurrent.Callable {
            FillWhy.clear()
            val r = runCatching { namu!!.fill(q, base, wantKo) { runCatching { search.get() }.getOrNull()?.namu } }.getOrNull()
            r to FillWhy.take()
        })
        val s = runCatching { search.get() }.getOrNull() ?: Searched(emptyList(), emptyList(), true)
        val cands = ArrayList<Cand>()
        var read = 0; var asked = 0
        var place = 0
        for ((url, got) in Pages.inOrder(http, urls(q, base, s))) {
            asked++
            val at = place++
            val html = got ?: continue
            read++
            val pairs = WebPage.pagePairs(html)
            val k = kind(url)
            if (base != null) {
                if (pairs.size < 3) continue
                val keep = if (k == YureFill.ID) Pairs.Keep.BETWEEN else Pairs.Keep.BETWEEN_LYRIC
                val r = onLyrics(base, pairs, label(k), keepMissing = keep)?.copy(page = url) ?: continue
                val sh = Fill.share(r)
                cands += Cand(r, sh, rank(url), at)
                // nearly every line: the reading ends; Namuwiki, asked at the same time and first on a tie (user card
                // 12-19), is still waited for unless this page is as early in the order
                if (sh >= CLEAN) { if (namuF == null || rank(url) == 0) return r; break }
            } else {
                if (!plainFits(html, pairs, q)) continue
                cands += Cand(Pairs.plain(if (wantKo) pairs else pairs.map { it.copy(ko = null) }, label(k)).copy(page = url), 1f, rank(url), at)
            }
        }
        val (namuGot, namuWhy) = namuF?.let { f -> runCatching { f.get(NAMU_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS) }
            .getOrElse { null to FillWhy.Why("Namuwiki: no answer in time", flaky = true) } } ?: (null to null)
        namuGot?.let { cands += Cand(it, if (base != null) Fill.share(it) else 1f, 0, Int.MAX_VALUE) }
        val best = pick(cands)
        if (best == null) {
            val namuSays = namuWhy?.let { "; Namuwiki: " + it.text }.orEmpty()
            when {
                s.noAnswer -> FillWhy.failed("search: no answer$namuSays")
                namuWhy?.flaky == true -> FillWhy.failed("$read pages read, none fit$namuSays")
                asked > 0 && read == 0 -> FillWhy.failed("$asked pages: no answer$namuSays")
                asked == 0 -> FillWhy.none("search: no page of these kinds$namuSays")
                else -> FillWhy.none("$read pages read, none fit$namuSays")
            }
        }
        return best
    }

    /** The answer covering the most; of those within [TIE] of it, the first by [rank], then by the search's order. */
    private fun pick(c: List<Cand>): Lyrics? {
        val top = c.maxOfOrNull { it.share } ?: return null
        return c.filter { it.share >= top - TIE }.minWith(compareBy({ it.rank }, { it.at })).r
    }

    /** The search's pages, then (a foreign song without yure.me among them) yure.me's own search. */
    private fun urls(q: LyricsQuery, base: Lyrics?, s: Searched): Sequence<String> = sequence {
        val seen = HashSet<String>()
        for (u in s.pages) if (seen.add(u)) yield(u)
        if (YureFill.ID !in kinds || seen.any { YureFill.yure(it) }) return@sequence
        val foreign = if (base != null) LyricsText.needsKorean(base) && !base.hasTrans else !LyricsText.hasHangul(q.title + q.artist)
        if (!foreign) return@sequence
        val more = runCatching { web.webSearch("site:yure.me ${q.primary} ${q.alt ?: q.clean}", null) }.getOrNull().orEmpty()
        for (u in more.map { it.url }.filter(YureFill::yure).mapNotNull { WebPage.pageUrl(it) }.take(2)) if (seen.add(u)) yield(u)
    }
}

/** Namuwiki's article (old resolveWithNamuPriority, as a fill source). */
class NamuFill(private val namu: Namuwiki) : FillSource {
    override val id = "namu"

    override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? = fill(q, base, wantKo, null)

    /** [searched]: the namu.wiki links the song's web search found ([WebTop]'s one search, 3.0.1 P2), asked when needed. */
    fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean, searched: (() -> List<String>?)?): Lyrics? {
        val log = StringBuilder()
        val flaky = BooleanArray(1)
        // (3.0.1 N1, back shot: lyrics say by their text whether an article is this song's; its artist's name, written
        // another way there, is not looked for. N7: plain lyrics too, by a quarter of their lines)
        val lines = base != null && base.lines.isNotEmpty()
        var laid: Lyrics? = null
        val m = namu.find(q, log, resolveAlt = { LyricsTitle.resolve(q) }, flaky = flaky, searched = searched,
            accept = if (lines) { m -> on(base!!, m, wantKo).also { laid = it } != null } else null)
        if (m == null) {
            // (the last step that says something: "no such article" for each name says less than one article that did not fit)
            val why = FillWhy.lastLine(log.lineSequence().filterNot { it.trimEnd().endsWith("HTTP 404") }.joinToString("\n"))
                .ifEmpty { if (log.isEmpty()) "no article" else "no article of these names" }
            if (flaky[0]) FillWhy.failed(why) else FillWhy.none(why)
            return null
        }
        laid?.let { return it.copy(page = m.url ?: it.page) }
        if (m.pairs.size >= 3) {
            if (base != null) { FillWhy.none("article lines did not fit"); return null }
            return Pairs.plain(if (wantKo) m.pairs else m.pairs.map { it.copy(ko = null) }, "Namuwiki").copy(page = m.url)
        }
        // plain lines (a Korean song): lyrics only when nobody had any
        if (base == null && m.plain.size >= 4) return Lyrics(m.plain.map { Line(-1, 0, it) }, synced = false, source = "Namuwiki", page = m.url)
        FillWhy.none("no translated lines (" + m.plain.size + " plain lines)")
        return null
    }

    /**
     * [m]'s lines on [base]: synced lyrics laid on, else matched line by line on a quarter of them ([enough]); of several
     * foldouts (TV ver. / Full ver., 3.0.1 N5) the one that covers the most lines. Null: another song or version.
     */
    private fun on(base: Lyrics, m: Namuwiki.Match, wantKo: Boolean): Lyrics? {
        var best: Lyrics? = null; var bestShare = -1f
        for (pairs in m.options) {
            if (pairs.size < 3) continue
            val r = one(base, pairs, wantKo) ?: continue
            val sh = Fill.share(r)
            if (sh > bestShare) { best = r; bestShare = sh }
        }
        return best
    }

    private fun one(base: Lyrics, pairs: List<PageLine>, wantKo: Boolean): Lyrics? {
        if (!base.synced) return enough(base, pairs)?.copy(source = join("Namuwiki", base.source))
        Pairs.lay(base, pairs, wantKo)?.let { return it.copy(source = join("Namuwiki", base.source)) }
        val need = maxOf(2, minOf(base.lines.size, pairs.size) / 4)
        val (r, n) = Pairs.apply(base, pairs)
        return if (n >= need) r.copy(source = join("Namuwiki", base.source)) else null
    }
}
