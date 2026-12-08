package com.oneuibook.siren.next.lyrics

import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URLEncoder

/**
 * Apple Music's lyrics file (TTML), as unofficial community hosts serve it (0.0.17 round, T3; user 12-07 "난 이미
 * 넣은줄"). One `<p>` is a line, its `<span begin end>`s are the words or syllables; the head may carry translations
 * and transliterations keyed to the lines (`<text for="L1">`, the `<p>`'s `key`).
 *
 * - Words are spaced only where the file puts a space between them (Japanese syllables run together). Whitespace with
 *   a line break in it is the file's own indentation: a space only between two non-CJK letters.
 * - Background vocals (`ttm:role="x-bg"`) are left out of the line's text for now; who sings (`ttm:agent`) is kept as a
 *   count only.
 * - A translation becomes [Line.trans] only when it is Korean (`trans` holds Korean lines, [LyricsModel]); English and
 *   others are not shown (T8). A Japanese transliteration (`ja-Latn`) becomes [Line.pron] through
 *   [Romaji.romajiToHangul], attached by the line's key (T7).
 * - At most [MAX_CHARS]; a file with a DOCTYPE or ENTITY is refused (no entities are read).
 */
object Ttml {
    const val MAX_CHARS = 512 * 1024

    /** [lyrics] with what the head carried: the languages of its translations and transliterations, its singers. */
    data class Parsed(val lyrics: Lyrics, val transLangs: List<String>, val translitLangs: List<String>, val agents: Int)

    /** "11.783", "1:01.557", "1:02:03.5", "12.5s", "500ms" → ms; −1 when it is none of them. */
    fun time(s: String?): Long {
        val t = s?.trim().orEmpty()
        if (t.isEmpty()) return -1
        return runCatching {
            when {
                t.endsWith("ms") -> Math.round(t.dropLast(2).toDouble())
                t.endsWith("s") -> Math.round(t.dropLast(1).toDouble() * 1000)
                else -> {
                    val p = t.split(':')
                    if (p.size > 3) return -1
                    var sec = 0.0
                    for (x in p) sec = sec * 60 + x.toDouble()
                    Math.round(sec * 1000)
                }
            }
        }.getOrDefault(-1L).takeIf { it >= 0 } ?: -1
    }

    /** A piece of a line: a timed span's text ([begin] ≥ 0) or text between spans ([gap]: whitespace only). */
    private class Seg(val begin: Long, val end: Long, val gap: Boolean = false) { val sb = StringBuilder() }

    private class P(val begin: Long, val end: Long, val key: String) { val segs = ArrayList<Seg>() }

    private fun isCjk(ch: Char) = ch in '぀'..'ヿ' || ch in '一'..'鿿' || ch in '㐀'..'䶿' || ch in '가'..'힣' || ch in 'ㄱ'..'ㆎ' || ch == '々' || ch in '＀'..'￯' || ch in '　'..'〿'

    /** Whether the whitespace [gap] between [before] and [after] is a space of the lyrics. */
    private fun spaces(gap: String, before: Char?, after: Char?): Boolean {
        if (before == null || after == null) return false
        if ('\n' !in gap && '\r' !in gap) return true
        return !isCjk(before) && !isCjk(after) && !before.isWhitespace() && !after.isWhitespace()
    }

    /** The segments joined: the text, and the words (null when no segment is timed). */
    private fun join(segs: List<Seg>, timed: Boolean): Pair<String, List<Word>?> {
        val text = StringBuilder()
        val words = ArrayList<Word>()
        for ((i, s) in segs.withIndex()) {
            val t = s.sb.toString()
            if (s.gap) {
                val before = text.lastOrNull()
                val after = segs.drop(i + 1).firstOrNull { !it.gap && it.sb.isNotEmpty() }?.sb?.firstOrNull()
                if (spaces(t, before, after) && before?.isWhitespace() == false) {
                    text.append(' ')
                    if (words.isNotEmpty()) words[words.size - 1] = words.last().let { w -> w.copy(text = w.text + " ") }
                }
                continue
            }
            val clean = t.replace(Regex("\\s+"), " ")
            if (clean.isEmpty()) continue
            val piece = if (text.lastOrNull() == ' ') clean.trimStart() else clean
            if (piece.isEmpty()) continue
            text.append(piece)
            if (timed && s.begin >= 0) words += Word(s.begin, maxOf(1L, s.end - s.begin), piece)
            else if (timed && words.isNotEmpty()) words[words.size - 1] = words.last().let { w -> w.copy(text = w.text + piece) }
        }
        val line = text.toString().trim()
        val w = words.filter { it.text.isNotBlank() }
        return line to (if (timed && w.isNotEmpty()) w else null)
    }

    private fun attr(p: XmlPullParser, local: String): String? {
        for (i in 0 until p.attributeCount) if (p.getAttributeName(i) == local) return p.getAttributeValue(i)
        return null
    }

    /** [xml] read as lyrics, or null (not TTML, too large, no lines). */
    fun parse(xml: String?, wantKorean: Boolean = true): Parsed? {
        if (xml.isNullOrBlank() || xml.length > MAX_CHARS) return null
        if (xml.contains("<!DOCTYPE", true) || xml.contains("<!ENTITY", true)) return null
        return runCatching { read(xml, wantKorean) }.getOrNull()
    }

    private fun read(xml: String, wantKorean: Boolean): Parsed? {
        val x = android.util.Xml.newPullParser()
        x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        x.setInput(StringReader(xml))
        var timing = ""
        var durMs = 0L
        var agents = 0
        var inBody = false
        val ps = ArrayList<P>()
        var cur: P? = null
        // head: lang → (line key → its segments)
        val trans = LinkedHashMap<String, HashMap<String, List<Seg>>>()
        val translit = LinkedHashMap<String, HashMap<String, List<Seg>>>()
        var headLang: String? = null
        var headIsTrans = false
        var textKey: String? = null
        var textSegs: ArrayList<Seg>? = null
        var skip = 0
        val spans = ArrayList<Seg>()
        var sawTt = false
        while (true) {
            val ev = x.next()
            if (ev == XmlPullParser.END_DOCUMENT) break
            when (ev) {
                XmlPullParser.START_TAG -> {
                    if (skip > 0) { skip++; continue }
                    val target = cur?.segs ?: textSegs
                    when (x.name) {
                        "tt" -> { sawTt = true; timing = attr(x, "timing").orEmpty() }
                        "agent" -> if (!inBody) agents++
                        "body" -> { inBody = true; durMs = maxOf(0L, time(attr(x, "dur"))) }
                        "p" -> if (inBody) cur = P(time(attr(x, "begin")), time(attr(x, "end")), attr(x, "key").orEmpty())
                        "translation" -> { headLang = attr(x, "lang").orEmpty(); headIsTrans = true }
                        "transliteration" -> { headLang = attr(x, "lang").orEmpty(); headIsTrans = false }
                        "text" -> if (headLang != null && !inBody) { textKey = attr(x, "for"); textSegs = ArrayList() }
                        "span" -> when {
                            target == null -> {}
                            attr(x, "role") == "x-bg" -> skip = 1
                            else -> {
                                val outer = spans.lastOrNull()
                                val b = time(attr(x, "begin")).takeIf { it >= 0 } ?: outer?.begin ?: -1
                                val e = time(attr(x, "end")).takeIf { it >= 0 } ?: outer?.end ?: -1
                                val s = Seg(b, e)
                                target += s
                                spans += s
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (skip > 0) continue
                    val target = cur?.segs ?: textSegs ?: continue
                    val t = x.text ?: continue
                    val top = spans.lastOrNull()
                    when {
                        top != null -> top.sb.append(t)
                        t.isBlank() -> target += Seg(-1, -1, gap = true).also { it.sb.append(t) }
                        else -> target += Seg(-1, -1).also { it.sb.append(t) }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (skip > 0) { skip--; continue }
                    when (x.name) {
                        "span" -> if (spans.isNotEmpty()) spans.removeAt(spans.size - 1)
                        "p" -> { cur?.let { ps += it }; cur = null; spans.clear() }
                        "text" -> {
                            val k = textKey; val l = headLang; val segs = textSegs
                            if (k != null && l != null && segs != null) (if (headIsTrans) trans else translit).getOrPut(l) { HashMap() }[k] = segs
                            textKey = null; textSegs = null; spans.clear()
                        }
                        "translation", "transliteration" -> headLang = null
                        "body" -> inBody = false
                    }
                }
            }
        }
        if (!sawTt) return null
        val wordTiming = !timing.equals("line", true) && !timing.equals("none", true)
        val koTrans = if (wantKorean) trans.entries.firstOrNull { it.key.lowercase().startsWith("ko") }?.value else null
        // (only a Japanese transliteration reads as Hangul: Romaji is Hepburn → kana → Hangul)
        val jaLatn = translit.entries.firstOrNull { it.key.lowercase().startsWith("ja") }?.value
        val lines = ArrayList<Line>()
        for (p in ps) {
            val (text, words) = join(p.segs, wordTiming)
            if (text.isEmpty()) continue
            val start = p.begin.takeIf { it >= 0 } ?: words?.firstOrNull()?.startMs ?: -1
            val end = p.end.takeIf { it > start } ?: words?.lastOrNull()?.endMs ?: 0
            val tr = koTrans?.get(p.key)?.let { join(it, false).first }?.takeIf { it.isNotEmpty() && LyricsText.hasHangul(it) }
            val pron = jaLatn?.get(p.key)?.takeIf { Romaji.hasKana(text) || text.any { it in '一'..'鿿' || it == '々' } }
                ?.let { Romaji.romajiToHangul(join(it, false).first) }?.takeIf { it != text }
            lines += Line(start, if (start >= 0) end else 0, text, if (start >= 0) words else null, tr, pron)
        }
        if (lines.isEmpty()) return null
        val synced = lines.any { it.startMs >= 0 }
        val sorted = if (synced) lines.sortedBy { it.startMs } else lines
        var out = Lyrics(sorted, synced, srcDurationMs = durMs)
        // (kana-only lines the transliteration left out still get theirs, as for every source)
        out = Romaji.fill(out, null)
        return Parsed(out, trans.keys.toList(), translit.keys.toList(), agents)
    }
}

/**
 * Apple Music's word-synced lyrics by the song's ISRC (T2, T4, T5): `lrc.red/s/{ISRC}.ttml`, else the BiniLyrics
 * search by title and artist, length within [LENGTH_MS] and the title matching. Both are unofficial community hosts
 * (an exception to CLAUDE.md written in PROGRESS): an optional source, every failure ignored, misses kept 7 days.
 * Only [HOSTS], only https; a search answer's `lyricsUrl` is followed only to them. What is sent: the ISRC, or the
 * title, artist (no account, no token).
 *
 * [isrcOf]: the song's ISRC by its key (track id) when the app already knows it (a kept Spotify `/tracks/{id}` answer,
 * the Apple Music page's own value): nothing is asked of Spotify for it. Else [isrcs] (2.0.0 b68 L1): the one kept for
 * the song, or Deezer's public search ([IsrcFind], api.deezer.com).
 */
class AppleTtml(
    private val http: LyricsHttp,
    private val isrcOf: (String) -> String? = { null },
    private val misses: Misses? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    /** The ISRC when none is at hand: kept per song, else Deezer's public search (2.0.0 b68 L1). */
    private val isrcs: IsrcFind? = null,
) : SyncProvider {
    override val id = ID
    override val name = NAME

    /** One search hit. */
    data class Hit(val url: String, val title: String, val artist: String, val durationMs: Long, val word: Boolean)

    @Volatile private var oldMissesDropped = false

    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? {
        val t0 = clock()
        val key = q.key
        // (L5: the misses 2.0.0 wrote (one per song, time-outs and search misses too, checked before the ISRC) go once;
        // the ones written now are per path)
        if (!oldMissesDropped) { oldMissesDropped = true; runCatching { misses?.dropWhat(ID) } }
        val atHand = isrc(q.isrc) ?: if (key.isEmpty()) null else isrc(runCatching { isrcOf(key) }.getOrNull())
        // (L1: none at hand → the one kept for the song, else Deezer's search: 花占い's search by title found only a cover)
        val got0 = if (atHand != null) IsrcFind.Got(atHand, IsrcFind.From.KEPT)
            else isrcs?.let { f -> runCatching { f.find(q) }.getOrNull() } ?: IsrcFind.Got(null, IsrcFind.From.NONE)
        val isrc = got0.isrc
        var d = Diag(isrc = isrc != null, from = got0.from.word, fromWhy = got0.why)
        var got: Ttml.Parsed? = null
        // (L3: "nothing there" is remembered only when the server said so (a time-out or no connection is asked again),
        // per path: the ISRC's file 7 days, a search that found nothing 1 day; an ISRC learned later is asked at once)
        var skippedAll = true
        if (isrc != null) {
            val what = "$ID:isrc:$isrc"
            if (key.isNotEmpty() && misses?.isMiss(key, what) == true) d = d.copy(how = "isrc (not there, kept)")
            else {
                skippedAll = false
                val a = answer(ttmlUrl(isrc))
                d = d.copy(how = "isrc", host = HOST_TTML, answer = a?.code?.toString() ?: "none")
                // (the ISRC names this recording: its length when the file gives none)
                got = Ttml.parse(a?.body, wantKorean)?.let { p -> if (p.lyrics.srcDurationMs > 0) p else p.copy(lyrics = p.lyrics.copy(srcDurationMs = q.durationMs)) }
                if (got == null && a != null && a.notThere && key.isNotEmpty()) misses?.miss(key, what)
            }
        }
        if (got == null) {
            val what = "$ID:search"
            val how = if (d.how.isEmpty()) "search" else d.how + "+search"
            if (key.isNotEmpty() && misses?.isMiss(key, what, SEARCH_MISS_TTL_MS) == true) d = d.copy(how = "$how (nothing lately, kept)")
            else {
                skippedAll = false
                // (L2: the search answer's length only makes a candidate (しわあわせ: 278 s there, 273 s the track, 4:33.5 the
                // file); the fetched file's own length decides; at most [FETCH_HITS] files are read)
                val sa = answer(byTrack(q))
                val all = sa?.body?.let { b -> runCatching { hits(JSONObject(b)) }.getOrNull() }.orEmpty()
                val ranked = ranked(all, q)
                val drops = ArrayList(dropped(all, q))
                d = d.copy(how = how, host = ranked.firstOrNull()?.let { host(it.hit.url) } ?: HOST_SEARCH,
                    answer = d.answer.takeIf { it == "200" } ?: sa?.code?.toString() ?: "none")
                var failed = sa == null || (sa.code != 200 && !sa.notThere)
                for (c in ranked.take(FETCH_HITS)) {
                    val a = answer(c.hit.url)
                    if (a == null || (a.code != 200 && !a.notThere)) failed = true
                    if (a?.code == 200) d = d.copy(answer = "200")
                    val p = Ttml.parse(a?.body, wantKorean) ?: continue
                    if (!fileFits(p.lyrics.srcDurationMs, c, q)) { drops += "\"" + c.hit.title.take(24) + "\" file length " + p.lyrics.srcDurationMs / 1000 + "s"; continue }
                    got = if (p.lyrics.srcDurationMs > 0) p else p.copy(lyrics = p.lyrics.copy(srcDurationMs = c.hit.durationMs))
                    break
                }
                d = d.copy(dropped = drops)
                if (got == null && !failed && key.isNotEmpty()) misses?.miss(key, what)
            }
        }
        val r = got?.lyrics?.copy(source = name)
        note(key, if (skippedAll) d.copy(skipped = true) else d.copy(lines = r?.lines?.size ?: 0, word = r?.wordSynced == true, ms = clock() - t0,
            tr = got?.transLangs.orEmpty(), tl = got?.translitLangs.orEmpty()))
        return r
    }

    /**
     * Q2: word sync read by the song's ISRC names this very recording; nothing else is waited for (unless the file says
     * another length: then the order decides, 0.0.17 T4).
     */
    override fun decisive(q: LyricsQuery, l: Lyrics): Boolean =
        l.wordSynced && q.key.isNotEmpty() && SyncOrder.lengthGroup(l, q.durationMs) != 2 && synchronized(diags) { diags[q.key] }?.let { it.how == "isrc" && it.answer == "200" && it.lines > 0 } == true

    override fun candidates(keyword: String, q: LyricsQuery?): List<LyricsCand> {
        val hits = (if (q != null) search(byTrack(q)) else emptyList()).ifEmpty { search(SEARCH + "?q=" + enc(keyword)) }
        return hits.map { LyricsCand(ID, it.url, it.title, it.artist, it.durationMs, synced = true, extra = if (it.word) "word" else "") }
    }

    override fun load(c: LyricsCand, wantKorean: Boolean): Lyrics? {
        if (!allowed(c.id)) return null
        val p = Ttml.parse(fetch(c.id), wantKorean) ?: return null
        return p.lyrics.copy(source = name, srcDurationMs = p.lyrics.srcDurationMs.takeIf { it > 0 } ?: c.durationMs)
    }

    private fun fetch(url: String): String? = answer(url)?.body

    /** The server's answer, or null when there was none (time out, no connection) or the url is not allowed. */
    private fun answer(url: String): HttpAnswer? {
        if (!allowed(url)) return null
        return runCatching { http.answer(url, ACCEPT, TIMEOUT_MS) }.getOrNull()?.let { a -> if ((a.body?.length ?: 0) > Ttml.MAX_CHARS) a.copy(body = null) else a }
    }

    private fun byTrack(q: LyricsQuery) = SEARCH + "?track=" + enc(q.clean) + (if (q.primary.isEmpty()) "" else "&artist=" + enc(q.primary))

    private fun search(url: String): List<Hit> {
        val o = runCatching { http.get(url, ACCEPT, TIMEOUT_MS)?.let { JSONObject(it) } }.getOrNull() ?: return emptyList()
        return hits(o)
    }

    data class Diag(
        val skipped: Boolean = false, val isrc: Boolean = false, val how: String = "", val host: String = "", val answer: String = "",
        val lines: Int = 0, val word: Boolean = false, val ms: Long = 0, val tr: List<String> = emptyList(), val tl: List<String> = emptyList(),
        val from: String = "", val fromWhy: String = "", val dropped: List<String> = emptyList(),
    ) {
        /** The self-test's line (T6, T9). */
        override fun toString(): String = if (skipped) "skipped (nothing there lately)" + (if (from.isEmpty()) "" else ", isrc from $from") else
            "isrc " + (if (isrc) "yes" else "no") + ", by " + how.ifEmpty { "-" } + ", host " + host.ifEmpty { "-" } + ", answer " + answer.ifEmpty { "none" } +
                ", " + lines + " lines, word sync " + word + ", " + ms + " ms" +
                (if (from.isEmpty()) "" else ", isrc from " + from + (if (fromWhy.isEmpty()) "" else " (" + fromWhy + ")")) +
                (if (dropped.isEmpty()) "" else ", dropped " + dropped.joinToString("; ")) + ", tr=" + tr.joinToString(",").ifEmpty { "-" } + " tl=" + tl.joinToString(",").ifEmpty { "-" }
    }

    companion object {
        const val ID = "apple_ttml"
        const val NAME = "Apple Music (lrc.red)"
        const val HOST_TTML = "lrc.red"
        const val HOST_SEARCH = "lyrics-api.binimum.org"
        val HOSTS = setOf(HOST_TTML, HOST_SEARCH)
        const val SEARCH = "https://$HOST_SEARCH/"
        const val TIMEOUT_MS = 6000
        const val LENGTH_MS = 3000L
        /** How far a search answer's own length may be off and the hit still be read (L2: the file's length decides). */
        const val SEARCH_LENGTH_MS = 10_000L
        /** At most this many search hits' files are read per lookup. */
        const val FETCH_HITS = 2
        /** How long the server's "nothing there" for a song's ISRC is kept (L3). */
        const val MISS_TTL_MS = 7L * 24 * 3600 * 1000
        /** How long a search that found nothing is kept (L3): the ISRC may come later, the server may add the song. */
        const val SEARCH_MISS_TTL_MS = 24L * 3600 * 1000
        /** The song checked by hand on 12-07 (Vaundy 踊り子): the self-test's probe. */
        const val PROBE_ISRC = "JPR652100061"
        private val ACCEPT = mapOf("Accept" to "application/ttml+xml, application/json, */*")
        private val ISRC = Regex("[A-Z]{2}[A-Z0-9]{3}[0-9]{7}")

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        fun ttmlUrl(isrc: String) = "https://$HOST_TTML/s/$isrc.ttml"

        /** A well-formed ISRC (upper case, no dashes), or null. */
        fun isrc(s: String?): String? = s?.replace("-", "")?.trim()?.uppercase()?.takeIf { ISRC.matches(it) }

        private fun host(url: String): String? = runCatching { java.net.URI(url) }.getOrNull()?.host?.lowercase()

        /** https, one of [HOSTS] exactly, no user part, the default port. */
        fun allowed(url: String?): Boolean {
            val u = runCatching { java.net.URI(url ?: return false) }.getOrNull() ?: return false
            return u.scheme.equals("https", true) && u.rawUserInfo == null && (u.port == -1 || u.port == 443) && u.host?.lowercase() in HOSTS
        }

        /** The search answer's hits whose lyrics are on an allowed host. Lengths in seconds or ms (both seen in such APIs). */
        fun hits(o: JSONObject): List<Hit> {
            val a = o.optJSONArray("results") ?: return emptyList()
            return (0 until a.length()).mapNotNull { i ->
                val r = a.optJSONObject(i) ?: return@mapNotNull null
                val url = r.optString("lyricsUrl").takeIf { allowed(it) } ?: return@mapNotNull null
                val d = r.optDouble("duration", 0.0)
                val ms = if (d <= 0) 0L else if (d < 20_000) Math.round(d * 1000) else Math.round(d)
                Hit(url, r.optString("track_name"), r.optString("artist_name"), ms, r.optString("timing_type").equals("word", true))
            }
        }

        /** A search hit worth reading: [romanized] when its title is the track's written in Latin letters (L2). */
        data class Cand(val hit: Hit, val romanized: Boolean)

        /**
         * The hits that may be this track, best first (L2, 2.0.0 b68 item 8): the title matches, or it is in Latin letters
         * while the track's is not (the server keeps some Japanese songs under romanized titles: "hanauranai") with the
         * artist matching; the search answer's length within [SEARCH_LENGTH_MS] (the file's own length decides,
         * [fileFits]); never a live / cover / karaoke version; another artist only with the exact title and a length
         * within [LENGTH_MS] (a cover, as before).
         */
        fun ranked(hits: List<Hit>, q: LyricsQuery): List<Cand> {
            val titles = listOfNotNull(q.clean, q.alt)
            val nonLatin = (LyricsText.scripts(q.clean) and 1.inv()) != 0
            return hits.withIndex().mapNotNull { (i, h) ->
                val c = judge(h, q, titles, nonLatin).first ?: return@mapNotNull null
                IndexedValue(i, c)
            }.sortedBy { (i, c) -> (if (c.romanized) 10_000L else 0L) + (if (q.durationMs > 0 && c.hit.durationMs > 0) kotlin.math.abs(c.hit.durationMs - q.durationMs) else 0) +
                (if (c.hit.word) 0 else 500) + i * 50L }.map { it.value }
        }

        /** A hit as a candidate, or why it is not one (L6: "length", "title", "artist", "version"). */
        private fun judge(h: Hit, q: LyricsQuery, titles: List<String>, nonLatin: Boolean): Pair<Cand?, String> {
            val both = q.durationMs > 0 && h.durationMs > 0
            val diff = if (both) kotlin.math.abs(h.durationMs - q.durationMs) else 0
            if (LyricsText.versionMismatch(q.title, h.title)) return null to "version"
            if (diff > SEARCH_LENGTH_MS) return null to "length " + h.durationMs / 1000 + "s"
            val titleOk = titles.any { LyricsText.sameTitle(it, h.title) }
            return when {
                titleOk -> if (LyricsText.unrelated(q.primary, q.clean, h.title, h.artist, both && diff <= LENGTH_MS)) null to "artist" else Cand(h, false) to ""
                nonLatin && LyricsText.scripts(h.title) == 1 -> if (artistMatches(q, h)) Cand(h, true) to "" else null to "artist"
                else -> null to "title"
            }
        }

        /** Why each hit not taken was left out, as the self-test shows it ("Micah Blue: artist"), at most 4. */
        fun dropped(hits: List<Hit>, q: LyricsQuery): List<String> {
            val titles = listOfNotNull(q.clean, q.alt)
            val nonLatin = (LyricsText.scripts(q.clean) and 1.inv()) != 0
            return hits.mapNotNull { h -> judge(h, q, titles, nonLatin).second.takeIf { it.isNotEmpty() }?.let { "\"" + h.title.take(24) + "\" " + it } }.take(4)
        }

        private fun artistMatches(q: LyricsQuery, h: Hit) = h.artist.split(Regex("[,&/、]| feat\\.? | ft\\.? ")).any { LyricsText.sameArtist(q.primary, it.trim()) }

        /**
         * The fetched file is this recording (L2): its own length (`body dur`) within [LENGTH_MS] of the track's; a file
         * without one is judged by the search answer's length, and a romanized title needs the file's length.
         */
        fun fileFits(fileMs: Long, c: Cand, q: LyricsQuery): Boolean = when {
            q.durationMs <= 0 -> !c.romanized
            fileMs > 0 -> kotlin.math.abs(fileMs - q.durationMs) <= LENGTH_MS
            c.romanized -> false
            else -> c.hit.durationMs <= 0 || kotlin.math.abs(c.hit.durationMs - q.durationMs) <= LENGTH_MS
        }

        /** The hit that is this track (the best of [ranked]; its file not read). */
        fun pick(hits: List<Hit>, q: LyricsQuery): Hit? = ranked(hits, q).firstOrNull()?.hit

        private val diags = object : LinkedHashMap<String, Diag>(16, 0.75f, true) {
            override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Diag>) = size > 16
        }

        private fun note(key: String, d: Diag) { if (key.isNotEmpty()) synchronized(diags) { diags[key] = d } }

        /**
         * The translation languages of the Apple file the song [key] got in this run (2.0.0 b68 M3, "앱뮤 번역은 왜 안
         * 가져오지?": only a Korean one is shown), or null when no Apple file was read for it.
         */
        fun transLangs(key: String): List<String>? = synchronized(diags) { diags[key] }?.takeIf { !it.skipped && it.lines > 0 }?.tr

        /** [tags] as the sheet names them ("영어"), in the app's language. */
        fun langNames(tags: List<String>, locale: java.util.Locale = java.util.Locale.getDefault()): String =
            tags.map { java.util.Locale.forLanguageTag(it).getDisplayLanguage(locale).ifEmpty { it } }.distinct().joinToString(", ")

        /** What the last lookup of the song [key] did (T6, T9), or null. */
        fun diag(key: String): String? = synchronized(diags) { diags[key] }?.toString()

        /** The self-test's check of both hosts with [PROBE_ISRC]: answered or not, size, time. */
        fun probe(http: LyricsHttp, clock: () -> Long = System::currentTimeMillis): String {
            fun one(label: String, url: String, what: (String) -> String): String {
                val t0 = clock()
                val body = runCatching { http.get(url, ACCEPT, TIMEOUT_MS) }.getOrNull()
                return label + " " + (if (body == null) "no answer" else "200, " + what(body)) + " (" + (clock() - t0) + " ms)"
            }
            return one(HOST_TTML, ttmlUrl(PROBE_ISRC)) { b -> Ttml.parse(b)?.let { p -> "${p.lyrics.lines.size} lines, word sync ${p.lyrics.wordSynced}" } ?: "not TTML" } +
                "\n" + one(HOST_SEARCH, "$SEARCH?isrc=$PROBE_ISRC") { b -> runCatching { hits(JSONObject(b)).size.toString() + " results" }.getOrDefault("not JSON") }
        }
    }
}
