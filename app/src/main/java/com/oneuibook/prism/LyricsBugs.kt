package com.oneuibook.prism

import org.json.JSONObject

/**
 * Bugs (벅스) lyrics (user 2026-12-02: "한글가사 벅스라던가 이런데선 못가져와?"). Korean music services hold the original
 * lyrics, synced on Bugs, and for some foreign songs the distributor's lyrics carry Korean lines under the original
 * ones; those become the translation ([Lyrics.extractDualKoreanLines], as for the other providers). Melon, Genie and VIBE
 * show lyrics only inside their apps or behind sign-in, so Bugs is the one asked.
 *
 * Requests (the web player's own, no key): the search page `music.bugs.co.kr/search/track?q=`, then the player's lyrics
 * `music.bugs.co.kr/player/lyrics/T/<id>` (synced: `seconds|line` joined by "＃"), else `…/N/<id>` (plain), else the
 * track page's `<xmp>` block. The search page and the lyrics answer were read 2026-12-02 (아이유 좋은 날: synced
 * `{"lyrics":"16.06|어쩜 이렇게…＃23.44|…"}`, plain with "\r\n"); Japanese songs are listed under romanised titles
 * ("Bidenkyu"), so those rarely match. The first request may get HTTP 429 with a cookie ([LyricsNet] keeps it); the
 * request is made once more.
 * Worker thread.
 */
object LyricsBugs {
    private const val BASE = "https://music.bugs.co.kr"

    class Hit(@JvmField val id: String, @JvmField val title: String, @JvmField val artist: String)

    /** Lyrics for the song, or null. */
    @JvmStatic
    fun lookup(artist: String, name: String, clean: String): Lyrics.Result? {
        val q = "$BASE/search/track?q=" + Spotify.enc("$artist $clean")
        var body = LyricsNet.get(q, "Referer", "$BASE/", 7000)
        if (body == null && LyricsNet.lastStatus() == 429) {
            // the first request gets "잠시만 기다려 주세요" and a cookie; the same request with it gets the page
            Thread.sleep(1000)
            body = LyricsNet.get(q, "Referer", "$BASE/", 7000)
        }
        if (body == null) return null
        val hit = pick(parseSearch(body), artist, name, clean) ?: return null
        return lyrics(hit.id)
    }

    @JvmStatic
    fun pick(hits: List<Hit>, artist: String, name: String, clean: String): Hit? =
        hits.firstOrNull { Lyrics.sameTitle(clean, it.title) && Lyrics.sameArtist(artist, it.artist) && !Lyrics.isVersionMismatch(name, it.title) }

    private val ROW = Regex("(?i)<tr\\b[^>]*\\btrackid=\"(\\d+)\"[^>]*>")
    private val TITLE = Regex("(?is)<p\\b[^>]*class=\"[^\"]*\\btitle\\b[^\"]*\"[^>]*>\\s*<a\\b[^>]*?title=\"([^\"]*)\"")
    private val ARTIST = Regex("(?is)<p\\b[^>]*class=\"[^\"]*\\bartist\\b[^\"]*\"[^>]*>\\s*<a\\b[^>]*?title=\"([^\"]*)\"")

    /** The tracks on a search page, in its order. */
    @JvmStatic
    fun parseSearch(html: String?): List<Hit> {
        if (html.isNullOrEmpty()) return emptyList()
        val rows = ROW.findAll(html).toList()
        val out = ArrayList<Hit>()
        for ((i, m) in rows.withIndex()) {
            val end = if (i + 1 < rows.size) rows[i + 1].range.first else minOf(html.length, m.range.last + 6000)
            val row = html.substring(m.range.first, end)
            val title = TITLE.find(row)?.groupValues?.get(1) ?: continue
            val artist = ARTIST.find(row)?.groupValues?.get(1) ?: ""
            if (out.none { it.id == m.groupValues[1] })
                out.add(Hit(m.groupValues[1], Lyrics.decodeHtmlEntities(title).trim(), Lyrics.decodeHtmlEntities(artist).trim()))
        }
        return out
    }

    private fun lyrics(id: String): Lyrics.Result? {
        val synced = parseSynced(jsonLyrics(LyricsNet.get("$BASE/player/lyrics/T/$id", "Referer", "$BASE/", 7000)))
        val plain = jsonLyrics(LyricsNet.get("$BASE/player/lyrics/N/$id", "Referer", "$BASE/", 7000))
            ?: if (synced == null) xmp(LyricsNet.get("$BASE/track/$id", "Referer", "$BASE/", 7000)) else null
        return combine(synced, plain)
    }

    /**
     * The synced and the plain lyrics together. A foreign song's plain lyrics on Bugs often write each line out as the
     * original, its pronunciation and its Korean translation (seen 2026-12-02, YOASOBI), while its synced lyrics hold the
     * pronunciation only: then each synced line gets the original line with its translation, found by its pronunciation.
     * Synced lyrics in the original language get the translation by their text; without synced lyrics the plain lines
     * are used with theirs. Synced lyrics that are only the pronunciation are not used by themselves.
     */
    @JvmStatic
    fun combine(synced: Lyrics.Result?, plain: String?): Lyrics.Result? {
        val lines = plainLines(plain)
        // (most of the page in pairs: a Korean song's few English lines followed by Korean ones are not a translation)
        val pairs = LyricsWeb.extractPairs(lines).takeIf { it.size >= 3 && it.size * 4 >= lines.size } ?: emptyList()
        val foreign = lines.count { !Lyrics.hasHangul(it) && it.any { c -> Character.isLetter(c) } }
        if (synced != null) {
            // (a stray "Oh" or "Yeah" among the pronunciation lines changes nothing)
            val pronOnly = synced.lines.count { Lyrics.hasHangul(it.text) } * 10 >= synced.lines.size * 8 && foreign >= 3 && foreign * 4 >= lines.size
            if (!pronOnly) {
                if (pairs.isNotEmpty() && !synced.lines.any { !it.trans.isNullOrEmpty() }) LyricsWeb.applyPairs(synced, pairs)
                return tidy(synced, pairs)
            }
            return onPronunciation(synced, pairs)?.let { tidy(it, pairs) } ?: plainPairs(pairs)
        }
        return plainPairs(pairs) ?: parsePlain(plain)
    }

    /**
     * A foreign song's synced lyrics on Bugs where some Korean lines are timed as lines of their own (user 2026-12-02,
     * Official HIGE DANdism "Cry Baby": "걍 얘가 이상해", translations shown big in the original's place, an original line
     * missing). A Korean line that is the translation or pronunciation of the line before it is dropped; one a pair of
     * the plain lyrics explains becomes that pair's original line with its translation; one nothing explains, right
     * after an original line without a translation, becomes that line's translation, else is left out when most original
     * lines have their translation. A Korean song is left as it is.
     */
    @JvmStatic
    fun tidy(r: Lyrics.Result, pairs: List<Array<String>>): Lyrics.Result {
        val foreign = r.lines.count { l -> !Lyrics.hasHangul(l.text) && (l.text ?: "").any { Character.isLetter(it) } }
        if (foreign * 2 < r.lines.size) return r
        val translated = r.lines.count { l -> !Lyrics.hasHangul(l.text) && !l.trans.isNullOrEmpty() }
        val out = ArrayList<Lyrics.Line>(r.lines.size)
        for (l in r.lines) {
            if (!Lyrics.hasHangul(l.text) || !l.trans.isNullOrEmpty()) { out.add(l); continue }
            val k = key(l.text)
            val prev = out.lastOrNull()
            if (prev != null && (key(prev.trans) == k || key(prev.pron) == k)) continue
            val p = pairs.firstOrNull { key(it[1]) == k || (it.size > 2 && key(it[2]) == k) }
            if (p != null) {
                if (prev != null && key(prev.text) == key(p[0])) {
                    if (prev.trans.isNullOrEmpty()) { prev.trans = p[1]; if (p.size > 2 && prev.pron.isNullOrEmpty()) prev.pron = p[2] }
                    continue
                }
                val line = Lyrics.Line(l.time, p[0])
                line.trans = p[1]
                if (p.size > 2) line.pron = p[2]
                out.add(line)
                continue
            }
            if (prev != null && prev.trans.isNullOrEmpty() && !Lyrics.hasHangul(prev.text)) { prev.trans = l.text; continue }
            if (translated * 2 >= foreign) continue   // the song's lines have their translations: one more Korean line is not lyrics
            out.add(l)
        }
        if (out.size != r.lines.size || out.zip(r.lines).any { (a, b) -> a !== b }) { r.lines.clear(); r.lines.addAll(out) }
        return r
    }

    private fun plainPairs(pairs: List<Array<String>>): Lyrics.Result? {
        if (pairs.isNotEmpty()) {
            val r = Lyrics.Result()
            r.synced = false
            r.source = "Bugs"
            for (p in pairs) {
                val l = Lyrics.Line(-1, p[0])
                l.trans = p[1]
                if (p.size > 2) l.pron = p[2]
                r.lines.add(l)
            }
            return r
        }
        return null
    }

    private val KEY_DROP = Regex("[\\s\\p{P}~\\-ー]")
    private fun key(s: String?) = if (s == null) "" else KEY_DROP.replace(s, "")

    /** Synced pronunciation lines with the original line and translation each stands for; null when most are not found. */
    private fun onPronunciation(synced: Lyrics.Result, pairs: List<Array<String>>): Lyrics.Result? {
        if (pairs.size < 3) return null
        fun find(k: String, from: Int): Int {
            for (q in from until pairs.size) if (pairs[q].size > 2 && key(pairs[q][2]) == k || key(pairs[q][1]) == k) return q
            return -1
        }
        val r = Lyrics.Result()
        r.synced = true
        r.source = "Bugs"
        var at = 0
        var hit = 0
        for (l in synced.lines) {
            val k = key(l.text)
            var j = if (k.isEmpty()) -1 else find(k, at)
            if (j < 0 && k.isNotEmpty()) j = find(k, 0)   // a chorus sung again
            if (j < 0) { r.lines.add(Lyrics.Line(l.time, l.text)); continue }
            val p = pairs[j]
            val line = Lyrics.Line(l.time, p[0])
            // the line the synced text matched is the pronunciation; the other Korean line is the translation
            if (key(p[1]) == k) { line.pron = p[1]; line.trans = if (p.size > 2) p[2] else null }
            else { line.pron = p[2]; line.trans = p[1] }
            r.lines.add(line)
            hit++
            at = j + 1
        }
        return if (hit * 10 >= synced.lines.size * 6) r else null
    }

    private fun plainLines(s: String?): List<String> {
        if (s.isNullOrBlank()) return emptyList()
        return s.split(Regex("\\r?\\n")).map { Lyrics.decodeHtmlEntities(it).replace("\u200B", "").replace("\uFEFF", "").trim() }
            .filter { it.isNotEmpty() }
    }

    private fun jsonLyrics(body: String?): String? {
        if (body.isNullOrBlank() || !body.trimStart().startsWith("{")) return null
        return try { JSONObject(body).optString("lyrics", "").takeIf { it.isNotBlank() } } catch (e: Exception) { null }
    }

    private val XMP = Regex("(?is)<xmp\\b[^>]*>(.*?)</xmp>")

    private fun xmp(html: String?): String? = html?.let { XMP.find(it)?.groupValues?.get(1) }?.takeIf { it.isNotBlank() }

    /** "12.34|line＃15.6|line…" (seconds) as synced lyrics; null when it is not that. */
    @JvmStatic
    fun parseSynced(s: String?): Lyrics.Result? {
        if (s.isNullOrBlank() || !s.contains('|')) return null
        val parts = if (s.contains('＃')) s.split('＃') else s.split(Regex("\\r?\\n"))
        val r = Lyrics.Result()
        r.synced = true
        r.source = "Bugs"
        for (p in parts) {
            val bar = p.indexOf('|')
            if (bar <= 0) continue
            val sec = p.substring(0, bar).trim().toDoubleOrNull() ?: continue
            val text = Lyrics.decodeHtmlEntities(p.substring(bar + 1)).trim()
            if (text.isEmpty()) continue
            r.lines.add(Lyrics.Line(Math.round(sec * 1000), text))
        }
        if (r.lines.size < 3) return null
        r.lines.sortBy { it.time }
        joinKorean(r)
        return r
    }

    /**
     * Lines at the same time as an original line and written in Hangul are its pronunciation and / or translation
     * (which is which decided over the whole song, [LyricsWeb.extractPairs]); they go under the original line.
     */
    private fun joinKorean(r: Lyrics.Result) {
        val groups = ArrayList<MutableList<Lyrics.Line>>()
        for (l in r.lines) {
            val g = groups.lastOrNull()
            if (g != null && Math.abs(l.time - g[0].time) <= 150) g.add(l) else groups.add(arrayListOf(l))
        }
        if (groups.none { it.size > 1 }) return
        fun shaped(g: List<Lyrics.Line>) = g.size in 2..3 && !Lyrics.hasHangul(g[0].text) && g.drop(1).all { Lyrics.hasHangul(it.text) }
        val pairs = LyricsWeb.extractPairs(groups.flatMap { g -> g.map { it.text ?: "" } })
        var k = 0
        val out = ArrayList<Lyrics.Line>()
        for (g in groups) {
            if (!shaped(g)) { out.addAll(g); continue }
            val o = g[0]
            val line = Lyrics.Line(o.time, o.text)
            if (k < pairs.size && pairs[k][0] == o.text) {
                line.trans = pairs[k][1]
                if (pairs[k].size > 2) line.pron = pairs[k][2]
                k++
            } else if (g.size == 2) {
                line.pron = g[1].text   // a Japanese line with its pronunciation only
            } else {
                out.addAll(g); continue
            }
            out.add(line)
        }
        r.lines.clear()
        r.lines.addAll(out)
    }

    /** Plain lyrics, one line per line break; null for none. */
    @JvmStatic
    fun parsePlain(s: String?): Lyrics.Result? {
        if (s.isNullOrBlank()) return null
        val r = Lyrics.Result()
        r.synced = false
        r.source = "Bugs"
        for (l in s.split(Regex("\\r?\\n"))) {
            val t = Lyrics.decodeHtmlEntities(l).trim()
            if (t.isNotEmpty()) r.lines.add(Lyrics.Line(-1, t))
        }
        return if (r.lines.size < 3) null else r
    }
}
