package com.oneuibook.prism

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.text.Normalizer
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * yure.me's Korean translations (user 2026-12-01: "https://www.yure.me/translation/vaundy-replica 여기꺼 쓰고싶어"). A song's
 * page is `https://www.yure.me/translation/<artist>-<title>` (lower case, words joined by "-"); a title in Japanese
 * script has no such address the app can make, so a web search ("site:yure.me <artist> <title>") finds the page then.
 * The page writes the song out line by line: the original, then its pronunciation and / or Korean translation. Its lines
 * are read like a blog's ([LyricsWeb.extractPairs]): from the page's text, or from the data in its scripts when the
 * page draws the lyrics itself. Matched to the song like Namuwiki ([LyricsWeb.applyPairs]).
 *  - Translation: right after Namuwiki in the built-in order (the order can be dragged in Settings > Lyrics).
 *  - Lyrics: plain lines (with their translation) when no provider had any.
 *
 * The page format could not be read from the cloud (2026-12-01); the parser takes either form. Misses are kept for
 * 14 days (`cache/lyrics_yure_miss.json`, emptied with the lyrics cache). Worker thread.
 */
object LyricsYure {
    private const val BASE = "https://www.yure.me/translation/"
    private const val MISS_TTL_MS = 14L * 24 * 3600 * 1000
    private const val MISS_FILE = "lyrics_yure_miss.json"

    private val DIAG: MutableMap<String, String> = ConcurrentHashMap()
    private val retried: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val missLock = Any()
    private var misses: HashMap<String, Long>? = null
    @JvmStatic var dirForTest: File? = null

    @JvmStatic
    fun enabled(c: Context?): Boolean = Lyrics.isProviderEnabled(c, Lyrics.SRC_YURE)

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

    /** True for a yure.me address. */
    @JvmStatic
    fun isYure(url: String): Boolean {
        val u = try { URI(url.trim()) } catch (e: Exception) { return false }
        val host = (u.host ?: "").lowercase(Locale.ROOT)
        return "https".equals(u.scheme, true) && (host == "yure.me" || host.endsWith(".yure.me"))
    }

    // ---- what a lookup does -------------------------------------------------------------------------------------

    /** yure.me's Korean lines on [r] (lyrics with no translation). True when lines were filled. */
    @JvmStatic
    fun addTranslation(t: Player.Track, r: Lyrics.Result): Boolean {
        t.id?.let { retried.add(it) }
        val key = missKey(t.id, "ko")
        if (isMiss(key)) { note(t, "not asked: no page when last asked (kept 14 days)"); return false }
        val log = StringBuilder()
        try {
            var answered = false
            for (url in pages(t, log)) {
                val html = LyricsNet.get(url, 7000)
                if (html == null) { log.append(slugOf(url)).append(": HTTP ").append(LyricsNet.lastStatus()).append('\n'); continue }
                answered = true
                val pairs = pagePairs(html)
                log.append(slugOf(url)).append(": ").append(pairs.size).append(" translated lines\n")
                if (pairs.size < 3) continue
                val n = LyricsWeb.applyPairs(r, pairs)
                if (n > 0) {
                    r.source = if (r.source.isNullOrEmpty()) "yure.me" else "yure.me · " + r.source
                    note(t, "asked: used ($n translated lines)", log)
                    return true
                }
                log.append("  lines did not match these lyrics (another version)\n")
            }
            note(t, "asked: nothing usable found", log)
            if (answered || log.contains("no page")) miss(key)
        } catch (e: Exception) {
            note(t, "no answer (" + e.message + ")", log)
        }
        return false
    }

    /** Plain lyrics from yure.me (Korean lines under them when [wantKo]); null for none. */
    @JvmStatic
    fun lookupPlain(t: Player.Track, wantKo: Boolean): Lyrics.Result? {
        val key = missKey(t.id, "plain")
        if (isMiss(key)) { note(t, "not asked: nothing there when last asked (kept 14 days)"); return null }
        val log = StringBuilder()
        val clean = Lyrics.cleanTitle(t.name ?: "")
        val alt = LyricsTitle.cached(t.id)?.takeIf { it.isNotEmpty() }
        try {
            var answered = false
            for (url in pages(t, log)) {
                val html = LyricsNet.get(url, 7000)
                if (html == null) { log.append(slugOf(url)).append(": HTTP ").append(LyricsNet.lastStatus()).append('\n'); continue }
                answered = true
                val page = Lyrics.norm(html)
                val titled = listOfNotNull(clean, alt).any { val n = Lyrics.norm(it); n.length >= 2 && page.contains(n) }
                if (!titled) { log.append(slugOf(url)).append(": another song\n"); continue }
                val pairs = pagePairs(html)
                log.append(slugOf(url)).append(": ").append(pairs.size).append(" translated lines\n")
                if (pairs.size < 4) continue
                val res = Lyrics.Result()
                res.synced = false
                res.source = "yure.me"
                for (p in pairs) {
                    val l = Lyrics.Line(-1, 0, p[0], if (wantKo) p[1] else null, null)
                    if (wantKo && p.size > 2) l.pron = p[2]
                    res.lines.add(l)
                }
                note(t, "asked: lyrics used (" + pairs.size + " lines)", log)
                return res
            }
            note(t, "asked: nothing usable found", log)
            if (answered || log.contains("no page")) miss(key)
        } catch (e: Exception) {
            note(t, "no answer (" + e.message + ")", log)
        }
        return null
    }

    /** The lines of one yure.me page the user chose ([LyricsPick]); null when it has none. */
    @JvmStatic
    internal fun pageMatch(url: String): Lyrics.NamuMatch? {
        val html = LyricsNet.get(url.trim().substringBefore('#'), 7000) ?: return null
        val pairs = pagePairs(html)
        if (pairs.size < 3) return null
        return Lyrics.NamuMatch(ArrayList(pairs), pairs.map { it[0] })
    }

    private fun note(t: Player.Track, what: String, log: StringBuilder? = null) {
        val id = t.id ?: return
        DIAG[id] = what + if (log != null && log.isNotEmpty()) "\n" + log.toString().trim() else ""
    }

    private fun slugOf(url: String) = url.substringAfterLast('/')

    /** The song's page addresses to try: the one made from its names, then what a web search finds (at most 3). */
    private fun pages(t: Player.Track, log: StringBuilder): List<String> {
        val artist = Lyrics.primaryArtist(t.artist)
        val clean = Lyrics.cleanTitle(t.name ?: "")
        val alt = LyricsTitle.cached(t.id)?.takeIf { it.isNotEmpty() }
        val out = ArrayList<String>()
        pageUrl(artist, clean)?.let { out.add(it) }
        val links = LyricsWeb.search("site:yure.me $artist ${alt ?: clean}", log)
        if (links != null) for (l in links) {
            val u = l.url.substringBefore('#').substringBefore('?')
            if (isYure(u) && u.contains("/translation/") && !out.contains(u)) out.add(u)
        }
        if (out.isEmpty()) log.append("no page (the title has no Latin letters and the search found none)\n")
        return out.take(3)
    }

    /** `https://www.yure.me/translation/vaundy-replica` for ("Vaundy", "replica"); null when a name has no Latin letters. */
    @JvmStatic
    fun pageUrl(artist: String, title: String): String? {
        val a = slug(artist)
        val s = slug(title)
        if (a.isEmpty() || s.isEmpty()) return null
        return "$BASE$a-$s"
    }

    @JvmStatic
    fun slug(s: String): String {
        val n = Normalizer.normalize(s, Normalizer.Form.NFKD).replace(Regex("\\p{M}+"), "")
        if (n.any { Character.isLetter(it) && it.code > 0x24F }) return ""   // Japanese, Korean…: no address from it
        return n.lowercase(Locale.ROOT).replace("&", " and ").replace("'", "").replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }

    // ---- a page's lines -------------------------------------------------------------------------------------------

    private val RUBY = Regex("(?is)<(rt|rp)\\b[^>]*>.*?</\\1\\s*>")
    private val SPAN_END = Regex("(?i)</span\\s*>")
    private val SCRIPT = Regex("(?is)<script\\b[^>]*>(.*?)</script\\s*>")
    /** A JS / JSON string literal, and whether a ":" follows it (an object's key, not text). */
    private val LITERAL = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"(\\s*:)?")
    private val ESCAPE = Regex("\\\\(u[0-9a-fA-F]{4}|.)")

    private fun unescape(s: String): String = ESCAPE.replace(s) { e ->
        val g = e.groupValues[1]
        when {
            g.length == 5 && g[0] == 'u' -> g.substring(1).toInt(16).toChar().toString()
            g == "n" -> "\n"
            g == "r" || g == "t" -> " "
            else -> g
        }
    }

    /** The text in a script's string literals (not the keys), one line per literal or line break, nested data too. */
    private fun literalLines(js: String, out: MutableList<String>, depth: Int) {
        for (m in LITERAL.findAll(js)) {
            if (m.groupValues[2].isNotEmpty()) continue
            val v = unescape(m.groupValues[1])
            if (v.isBlank()) continue
            if (depth < 2 && v.contains('"') && (v.contains("\":") || v.contains("\","))) { literalLines(v, out, depth + 1); continue }
            for (l in Lyrics.decodeHtmlEntities(v.replace(Regex("(?i)<br\\s*/?>|</p>|</div>"), "\n").replace(Regex("<[^>]+>"), "")).split('\n')) {
                val t = l.replace(Regex("\\s+"), " ").trim()
                if (t.isNotEmpty() && !t.startsWith("http") && !t.startsWith("/") && t.length <= 120) out.add(t)
            }
        }
    }

    /**
     * (original, Korean, pronunciation?) lines on a yure.me page: from its text, or, when the page draws the lyrics
     * from data, from the strings in its scripts (JSON, escaped text) taken one line per string or line break.
     */
    @JvmStatic
    fun pagePairs(html: String): List<Array<String>> {
        // furigana (<rt>) is not part of the line; a page that puts a line's parts in <span>s side by side is read
        // with each span on its own line when the page as it is gives nothing
        val base = RUBY.replace(html, "")
        var fromText = LyricsWeb.extractPairs(LyricsWeb.pageLines(base))
        if (fromText.size >= 3) return fromText
        val spans = LyricsWeb.extractPairs(LyricsWeb.pageLines(SPAN_END.replace(base, "<br>")))
        if (spans.size > fromText.size) fromText = spans
        if (fromText.size >= 3) return fromText
        val lines = ArrayList<String>()
        for (m in SCRIPT.findAll(base)) if (m.groupValues[1].isNotBlank()) literalLines(m.groupValues[1], lines, 0)
        val fromData = LyricsWeb.extractPairs(lines)
        return if (fromData.size > fromText.size) fromData else fromText
    }

    // ---- "nothing there" memory -------------------------------------------------------------------------------------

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
