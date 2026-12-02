package com.oneuibook.prism

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Genius as a web fallback after Namuwiki (user 2026-12-01: "나무위키 말고도 웹 가사들 좀 긁어봐. 어차피 캐싱 해두면 되는거잖아").
 *
 * Genius holds the original words of almost every song and, for many Japanese and English songs, a Korean translation
 * written by its users ("Genius Korean Translations (한국어 번역)", linked from the song as `translation_songs` with
 * language `ko`). Used for two things:
 *  1. Korean translation lines for synced lyrics from another provider that have none (Namuwiki had no article or no
 *     translation). The translation page is paired with the original page line by line, section by section, and the
 *     pairs are matched to the synced lines by their text ([Lyrics.applyNamuwikiPairs]), so a wrong page changes nothing.
 *  2. Plain lyrics (with the Korean lines when there are some) when no provider had any.
 *
 * Requests: Genius's own web endpoints, without a key (`genius.com/api/search/multi`, `genius.com/api/songs/<id>`) and the
 * song pages. The official API (api.genius.com) needs a token and gives no lyrics. Genius's terms of service forbid
 * scraping: the source is a switch in the lyrics providers, on by default only in a Korean app like Namuwiki (PROGRESS).
 *
 * Everything found is kept with the song's lyrics in the disk cache; a song Genius has nothing for is not asked again
 * for [MISS_TTL_MS] (`cache/lyrics_web_miss.json`, emptied with the lyrics cache).
 */
object LyricsGenius {
    const val MISS_TTL_MS = 14L * 24 * 3600 * 1000
    private const val MISS_FILE = "lyrics_web_miss.json"
    private const val BASE = "https://genius.com"

    /** Per song (this run of the app): what Genius answered, for the lyrics' "가사 출처" sheet. */
    @JvmField val DIAG: MutableMap<String, String> = ConcurrentHashMap()
    /** Songs whose saved lyrics already asked Genius again in this run. */
    private val retried: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val missLock = Any()
    private var misses: HashMap<String, Long>? = null
    /** For tests: a folder in place of the app's cache folder. */
    @JvmStatic var dirForTest: File? = null

    @JvmStatic
    fun enabled(c: Context?): Boolean = Lyrics.isProviderEnabled(c, Lyrics.SRC_GENIUS)

    @JvmStatic
    fun diag(trackId: String?): String? = if (trackId == null) null else DIAG[trackId]

    /** Once per song in a run of the app (saved lyrics whose translation came from an engine or is missing). */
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

    // ---- what a lookup does -------------------------------------------------------------------------------------

    /**
     * Adds Genius's Korean translation to [r] (lyrics from another provider, no translation of their own). True when
     * lines were filled; [r] is left as it was otherwise. Worker thread.
     */
    @JvmStatic
    fun addTranslation(t: Player.Track, r: Lyrics.Result): Boolean {
        t.id?.let { retried.add(it) }   // asked in this run: the saved-lyrics retry is not needed again
        val key = missKey(t.id, "ko")
        if (isMiss(key)) { note(t, "not asked: no Korean translation there when last asked (kept 14 days)"); return false }
        val log = StringBuilder()
        val artist = Lyrics.primaryArtist(t.artist)
        val clean = Lyrics.cleanTitle(t.name ?: "")
        try {
            val cands = candidates(artist, clean, r, log)
            if (cands.isEmpty()) { note(t, "asked: song not found", log); miss(key); return false }
            var answered = false
            for (h in cands.take(2)) {
                val ko = koreanTranslationUrl(h.id)
                if (ko == null) { log.append(h.label()).append(": no Korean translation\n"); answered = true; continue }
                val orig = pageLines(LyricsNet.get(h.url, 7000))
                val tr = pageLines(LyricsNet.get(ko, 7000))
                val pairs = pair(orig, tr)
                log.append(h.label()).append(": ").append(orig.size).append(" lines, translation ").append(tr.size)
                    .append(", ").append(pairs.size).append(" pairs\n")
                answered = true
                if (pairs.size < 3) continue
                val n = apply(r, pairs)
                if (n > 0) {
                    r.source = if (r.source.isNullOrEmpty()) "Genius" else "Genius · " + r.source
                    note(t, "asked: used ($n translated lines)", log)
                    return true
                }
                log.append("  lines did not match these lyrics (another version or page)\n")
            }
            note(t, "asked: nothing usable found", log)
            if (answered) miss(key)
        } catch (e: Exception) {
            note(t, "no answer (" + e.message + ")", log)
        }
        return false
    }

    /** Plain lyrics from Genius (Korean lines under them when [wantKo] and there is a translation); null for none. */
    @JvmStatic
    fun lookupPlain(t: Player.Track, wantKo: Boolean): Lyrics.Result? {
        val key = missKey(t.id, "plain")
        if (isMiss(key)) { note(t, "not asked: nothing there when last asked (kept 14 days)"); return null }
        val log = StringBuilder()
        val artist = Lyrics.primaryArtist(t.artist)
        val name = t.name?.trim() ?: ""
        val clean = Lyrics.cleanTitle(name)
        try {
            val hits = search("$artist $clean", log)
            val h = hits.firstOrNull { !it.translation && !it.instrumental && !Lyrics.isVersionMismatch(name, it.title)
                    && !Lyrics.unrelated(artist, clean, it.title, it.artists, false) }
            if (h == null) { note(t, "asked: song not found", log); miss(key); return null }
            val orig = pageLines(LyricsNet.get(h.url, 7000))
            val lines = orig.filter { !isSection(it) }
            if (lines.size < 4) { note(t, "asked: " + h.label() + " has no lyrics text", log); miss(key); return null }
            var pairs: List<Array<String>> = emptyList()
            if (wantKo && !lines.any { Lyrics.hasHangul(it) }) {
                val ko = koreanTranslationUrl(h.id)
                if (ko != null) pairs = pair(orig, pageLines(LyricsNet.get(ko, 7000)))
            }
            val res = Lyrics.Result()
            res.synced = false
            res.source = "Genius"
            var k = 0
            for (l in lines) {
                // the pairs follow the original's lines in order (lines without a Korean line are not in them)
                var tr: String? = null
                if (k < pairs.size && pairs[k][0] == l) { tr = pairs[k][1]; k++ }
                res.lines.add(Lyrics.Line(-1, 0, l, tr, null))
            }
            note(t, "asked: lyrics used (" + h.label() + (if (pairs.isEmpty()) "" else ", ${pairs.size} translated lines") + ")", log)
            return res
        } catch (e: Exception) {
            note(t, "no answer (" + e.message + ")", log)
        }
        return null
    }

    // ---- lyrics the user links by hand ([LyricsPick]) ------------------------------------------------------------

    /** Song hits for the user's own search words (translation pages left out). Worker thread. */
    @JvmStatic
    fun songHits(q: String): List<Hit> = search(q, StringBuilder()).filter { !it.translation && !it.instrumental }

    private val SONG_ID = Regex("genius://songs/(\\d+)|\"song_id\"\\s*:\\s*(\\d+)")

    /**
     * The lyrics on one Genius page the user chose: its lines, with the Korean translation page's lines when [wantKo].
     * A page of Korean lines only (a translation page) is paired line by line with [base] when the counts agree.
     * Null when the page has no lyrics. Worker thread.
     */
    @JvmStatic
    internal fun pageMatch(url: String, wantKo: Boolean, base: Lyrics.Result?): Lyrics.NamuMatch? {
        val html = LyricsNet.get(url, 7000) ?: return null
        val all = pageLines(html)
        val lines = all.filter { !isSection(it) }
        if (lines.size < 4) return null
        val hangul = lines.count { Lyrics.hasHangul(it) }
        if (hangul * 2 > lines.size) {
            val b = base?.lines?.map { it.text ?: "" }?.filter { it.isNotBlank() }
            if (b != null && b.size == lines.size && b.none { Lyrics.hasHangul(it) }) {
                val pairs = ArrayList<Array<String>>()
                for (i in b.indices) pairs.add(arrayOf(b[i], lines[i]))
                return Lyrics.NamuMatch(pairs, b)
            }
            return Lyrics.NamuMatch(ArrayList(), lines)
        }
        var pairs: List<Array<String>> = emptyList()
        if (wantKo) {
            val id = SONG_ID.find(html)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toLongOrNull()
            val ko = id?.let { koreanTranslationUrl(it) }
            if (ko != null) pairs = pair(all, pageLines(LyricsNet.get(ko, 7000)))
        }
        return Lyrics.NamuMatch(ArrayList(pairs), lines)
    }

    private fun note(t: Player.Track, what: String, log: StringBuilder? = null) {
        val id = t.id ?: return
        DIAG[id] = what + if (log != null && log.isNotEmpty()) "\n" + log.toString().trim() else ""
    }

    // ---- requests -------------------------------------------------------------------------------------------------

    class Hit(
        @JvmField val id: Long,
        @JvmField val title: String,
        @JvmField val artists: String,
        @JvmField val url: String,
        /** A page of Genius's translation accounts ("Genius Korean Translations (한국어 번역)"), not the song itself. */
        @JvmField val translation: Boolean,
        @JvmField val instrumental: Boolean,
    ) {
        fun label() = "$artists - $title"
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s.trim(), "UTF-8")

    private fun search(q: String, log: StringBuilder): List<Hit> {
        val body = LyricsNet.get("$BASE/api/search/multi?per_page=5&q=" + enc(q), 6000)
        if (body == null) { log.append("search: HTTP ").append(LyricsNet.lastStatus()).append('\n'); return emptyList() }
        return parseSearch(body)
    }

    /**
     * The song candidates for adding a translation to [r]: by artist and title, then (a romanized Spotify title and
     * Genius's Japanese title do not compare) by artist and a line of the lyrics, which Genius's search also matches.
     * The lines decide later whether a candidate is this song.
     */
    private fun candidates(artist: String, clean: String, r: Lyrics.Result, log: StringBuilder): List<Hit> {
        val out = ArrayList<Hit>()
        for (h in search("$artist $clean", log)) {
            if (h.translation || h.instrumental) continue
            if (Lyrics.sameArtist(artist, h.artists) || Lyrics.sameTitle(clean, h.title)) out.add(h)
        }
        if (out.isEmpty()) {
            val line = sampleLine(r)
            if (line != null) for (h in search("$artist $line", log)) {
                if (!h.translation && !h.instrumental && Lyrics.sameArtist(artist, h.artists)) out.add(h)
            }
        }
        return out.distinctBy { it.id }
    }

    /**
     * This song's title in Japanese when Spotify writes it in Latin letters ([LyricsTitle]): Genius titles Japanese songs
     * "原題 (Romanized)". Null when no hit of the same artist has such a title.
     */
    @JvmStatic
    fun originalTitle(artist: String, title: String): String? = originalTitleIn(artist, title, search("$artist $title", StringBuilder()))

    private val BRACKETED = Regex("^(.*?)\\s*[(（]([^()（）]+)[)）]\\s*$")

    @JvmStatic
    fun originalTitleIn(artist: String, title: String, hits: List<Hit>): String? {
        val want = Lyrics.norm(title)
        for (h in hits) {
            if (h.translation || !Lyrics.sameArtist(artist, h.artists)) continue
            val m = BRACKETED.find(h.title.trim())
            if (m != null) {
                val own = m.groupValues[1].trim()
                val inside = m.groupValues[2].trim()
                if (LyricsTitle.isJapaneseTitle(own) && (Lyrics.norm(inside) == want || LyricsTitle.readsSame(title, own))) return own
            } else if (LyricsTitle.isJapaneseTitle(h.title) && LyricsTitle.readsSame(title, h.title.trim())) return h.title.trim()
        }
        return null
    }

    /** A long line from the start of the lyrics (short shouts find every song). */
    @JvmStatic
    fun sampleLine(r: Lyrics.Result): String? =
        r.lines.take(12).map { it.text?.trim() ?: "" }.filter { it.length >= 6 }.maxByOrNull { it.length }?.take(60)

    private fun koreanTranslationUrl(id: Long): String? {
        val body = LyricsNet.get("$BASE/api/songs/$id?text_format=plain", 6000) ?: return null
        return parseKoreanTranslation(body)
    }

    // ---- parsing (tests feed these made-up answers) ---------------------------------------------------------------

    private val TRANSLATION_ACCOUNT = Regex("(?i)^genius\\b.*(translation|romaniz|번역|翻訳|traduc|übersetz)")

    /** Song hits of a `search/multi` (or `search/song`) answer, in order, without repeats. */
    @JvmStatic
    fun parseSearch(body: String?): List<Hit> {
        val out = ArrayList<Hit>()
        if (body.isNullOrEmpty()) return out
        val seen = HashSet<Long>()
        val sections = JSONObject(body).optJSONObject("response")?.optJSONArray("sections") ?: return out
        for (i in 0 until sections.length()) {
            val hits = sections.optJSONObject(i)?.optJSONArray("hits") ?: continue
            for (j in 0 until hits.length()) {
                val hit = hits.optJSONObject(j) ?: continue
                if (hit.optString("type") != "song") continue
                val s = hit.optJSONObject("result") ?: continue
                val id = s.optLong("id", 0L)
                val url = s.optString("url", "")
                if (id <= 0L || !url.startsWith("$BASE/") || !seen.add(id)) continue
                val primary = s.optJSONObject("primary_artist")?.optString("name", "") ?: ""
                val artists = s.optString("artist_names", "").ifEmpty { primary }
                out.add(Hit(id, s.optString("title", ""), artists, url,
                    TRANSLATION_ACCOUNT.containsMatchIn(primary) || TRANSLATION_ACCOUNT.containsMatchIn(artists),
                    s.optBoolean("instrumental", false)))
            }
        }
        return out
    }

    /** The Korean translation's page from a `songs/<id>` answer (`translation_songs`, language `ko`); null for none. */
    @JvmStatic
    fun parseKoreanTranslation(body: String?): String? {
        if (body.isNullOrEmpty()) return null
        val ts = JSONObject(body).optJSONObject("response")?.optJSONObject("song")?.optJSONArray("translation_songs") ?: return null
        for (i in 0 until ts.length()) {
            val o = ts.optJSONObject(i) ?: continue
            if (o.optString("language").lowercase(Locale.ROOT) != "ko") continue
            val url = o.optString("url", "").ifEmpty { o.optString("path", "").let { if (it.startsWith("/")) BASE + it else "" } }
            if (url.startsWith("$BASE/")) return url
        }
        return null
    }

    private val DIV_TAG = Regex("(?i)<(/?)div\\b[^>]*>")
    private val BREAK = Regex("(?i)<br\\b[^>]*>")
    private val TAG = Regex("<[^>]+>")
    private val SCRIPT = Regex("(?is)<(script|style)\\b[^>]*>.*?</\\1>")
    private val SECTION = Regex("^\\[[^\\]]{1,60}]$")
    private val JUNK = Regex("(?i)^(you might also like|\\d*\\s*embed|see .* live|get tickets as low as.*|\\d+\\s+contributors?.*)$")

    @JvmStatic
    fun isSection(line: String) = SECTION.matches(line.trim())

    /**
     * The lyric lines of a song page, section headers ("[Verse 1]") kept as lines: the text of every
     * `data-lyrics-container="true"` element, without the page's header inside it (`data-exclude-from-selection`:
     * contributors, "Translations", the song's description), one line per `<br>`.
     */
    @JvmStatic
    fun pageLines(html: String?): List<String> {
        val out = ArrayList<String>()
        if (html.isNullOrEmpty()) return out
        val page = SCRIPT.replace(html, "")
        var from = 0
        while (true) {
            val at = page.indexOf("data-lyrics-container=\"true\"", from)
            if (at < 0) break
            val start = page.lastIndexOf("<div", at)
            val open = page.indexOf('>', at)
            if (start < 0 || open < 0) break
            val end = matchingClose(page, start)
            if (end < 0) break
            var inner = page.substring(open + 1, end)
            inner = removeElements(inner, "data-exclude-from-selection=\"true\"")
            val text = Lyrics.decodeHtmlEntities(TAG.replace(BREAK.replace(inner, "\n"), ""))
            for (raw in text.split('\n')) {
                val l = raw.replace(' ', ' ').trim()
                if (l.isNotEmpty() && !JUNK.matches(l)) out.add(l)
            }
            from = end
        }
        return out
    }

    /** Index of the `</div>` that closes the `<div` at [start] (-1 when the page ends first). */
    private fun matchingClose(s: String, start: Int): Int {
        var depth = 0
        for (m in DIV_TAG.findAll(s, start)) {
            if (m.groupValues[1].isEmpty()) depth++ else depth--
            if (depth == 0) return m.range.first
        }
        return -1
    }

    /** [s] without the `<div>` elements (and what is in them) that carry [attr]. */
    private fun removeElements(s: String, attr: String): String {
        var cur = s
        while (true) {
            val at = cur.indexOf(attr)
            if (at < 0) return cur
            val start = cur.lastIndexOf("<div", at)
            val end = if (start < 0) -1 else matchingClose(cur, start)
            if (start < 0 || end < 0) return cur.substring(0, at) + cur.substring(at + attr.length)
            cur = cur.substring(0, start) + cur.substring(cur.indexOf('>', end) + 1)
        }
    }

    private fun sections(lines: List<String>): List<List<String>> {
        val out = ArrayList<MutableList<String>>()
        var cur: MutableList<String>? = null
        for (l in lines) {
            if (isSection(l)) { cur = ArrayList(); out.add(cur); continue }
            if (cur == null) { cur = ArrayList(); out.add(cur) }
            cur.add(l)
        }
        return out.filter { it.isNotEmpty() }
    }

    /**
     * (original, Korean) pairs from an original page and its translation page. Genius's translations follow the
     * original line by line: sections with the same number of lines are paired line by line; when the sections differ,
     * the whole pages are paired only when they have the same number of lines. Lines already in Korean (a Korean song's
     * lines, or a line the translation leaves as it is) are left out.
     */
    @JvmStatic
    fun pair(orig: List<String>, tr: List<String>): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        val so = sections(orig)
        val st = sections(tr)
        if (so.size == st.size && so.size > 1) {
            for (i in so.indices) if (so[i].size == st[i].size) for (j in so[i].indices) add(out, so[i][j], st[i][j])
        }
        if (out.size < 3) {
            out.clear()
            val a = orig.filter { !isSection(it) }
            val b = tr.filter { !isSection(it) }
            if (a.size == b.size) for (i in a.indices) add(out, a[i], b[i])
        }
        return out
    }

    private fun add(out: MutableList<Array<String>>, o: String, k: String) {
        if (Lyrics.hasHangul(o) || !Lyrics.hasHangul(k) || Lyrics.norm(o) == Lyrics.norm(k)) return
        out.add(arrayOf(o, k))
    }

    /**
     * Puts the pairs' Korean lines on [r]'s lines by their text. A quarter of the lines (at least 2) must match, otherwise
     * the page is another song or version and [r] is left as it was. The site's pronunciation lines stay. Returns the
     * number of lines filled (0: nothing changed).
     */
    @JvmStatic
    fun apply(r: Lyrics.Result, pairs: List<Array<String>>): Int {
        if (r.lines.isEmpty() || pairs.isEmpty()) return 0
        val before = r.lines.map { it.trans }
        val prons = r.lines.map { it.pron }
        val n = Lyrics.applyNamuwikiPairs(r, pairs)
        val need = maxOf(2, minOf(r.lines.size, pairs.size) / 4)
        if (n < need) {
            for (i in r.lines.indices) { r.lines[i].trans = before[i]; r.lines[i].pron = prons[i] }
            return 0
        }
        return n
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

    @JvmStatic
    fun isMiss(key: String): Boolean = synchronized(missLock) {
        val at = loaded()[key] ?: return false
        System.currentTimeMillis() - at < MISS_TTL_MS
    }

    private fun miss(key: String) = synchronized(missLock) {
        val m = loaded()
        val now = System.currentTimeMillis()
        m.entries.removeAll { now - it.value >= MISS_TTL_MS }
        m[key] = now
        try {
            val o = JSONObject()
            for ((k, v) in m) o.put(k, v)
            missFile(null)?.writeText(o.toString())
        } catch (_: Exception) {}
    }
}
