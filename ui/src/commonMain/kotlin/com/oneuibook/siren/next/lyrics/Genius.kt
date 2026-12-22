package com.oneuibook.siren.next.lyrics

import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * Genius (ported from the old app, user 12-01): its Korean translation page (`translation_songs`, ko) paired with the
 * original page by section, put on lyrics by their text; or its plain lyrics when nobody had any. Its terms forbid
 * scraping: on by default in a Korean app by the user's choice (12-01), to revisit before a public release.
 */
class Genius(private val http: LyricsHttp) {
    data class Hit(val id: Long, val title: String, val artists: String, val url: String, val translation: Boolean, val instrumental: Boolean)

    private fun get(url: String, timeout: Int = 7000): String? = runCatching { http.get(url, emptyMap(), timeout) }.getOrNull()

    fun search(q: String): List<Hit> = runCatching { parseSearch(get("$BASE/api/search/multi?per_page=5&q=" + URLEncoder.encode(q.trim(), "UTF-8"), 6000)) }.getOrDefault(emptyList())

    fun koreanTranslationUrl(id: Long): String? = runCatching { parseKoreanTranslation(get("$BASE/api/songs/$id?text_format=plain", 6000)) }.getOrNull()

    fun lines(url: String): List<String> = pageLines(get(url))

    /** Song candidates for a translation: by artist and title, then by artist and a line of the lyrics. */
    fun candidates(q: LyricsQuery, r: Lyrics): List<Hit> {
        val out = search("${q.primary} ${q.clean}").filter { !it.translation && !it.instrumental && (LyricsText.sameArtist(q.primary, it.artists) || LyricsText.sameTitle(q.clean, it.title)) }.toMutableList()
        if (out.isEmpty()) {
            val line = r.lines.take(12).map { it.text.trim() }.filter { it.length >= 6 }.maxByOrNull { it.length }?.take(60)
            if (line != null) out += search("${q.primary} $line").filter { !it.translation && !it.instrumental && LyricsText.sameArtist(q.primary, it.artists) }
        }
        return out.distinctBy { it.id }
    }

    companion object {
        private const val BASE = "https://genius.com"

        private val TRANSLATION_ACCOUNT = Regex("(?i)^genius\\b.*(translation|romaniz|번역|翻訳|traduc|übersetz)")

        /** Song hits of a `search/multi` (or `search/song`) answer, in order, without repeats. */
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

        fun isSection(line: String) = SECTION.matches(line.trim())

        /**
         * The lyric lines of a song page, section headers ("[Verse 1]") kept as lines: the text of every
         * `data-lyrics-container="true"` element, without the page's header inside it (`data-exclude-from-selection`:
         * contributors, "Translations", the song's description), one line per `<br>`.
         */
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
                val text = Html.decode(TAG.replace(BREAK.replace(inner, "\n"), ""))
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
        fun pair(orig: List<String>, tr: List<String>): List<PageLine> {
            val out = ArrayList<PageLine>()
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

        private fun add(out: MutableList<PageLine>, o: String, k: String) {
            if (LyricsText.hasHangul(o) || !LyricsText.hasHangul(k) || LyricsText.norm(o) == LyricsText.norm(k)) return
            out.add(PageLine(o, k))
        }

    }
}

/** Genius as the last fill source. */
class GeniusFill(private val g: Genius) : FillSource {
    override val id = "genius"

    override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? {
        if (base != null) {
            for (h in g.candidates(q, base).take(2)) {
                val ko = g.koreanTranslationUrl(h.id) ?: continue
                val pairs = Genius.pair(g.lines(h.url), g.lines(ko))
                if (pairs.size < 3) continue
                enough(base, pairs)?.let { return it.copy(source = join("Genius", base.source)) }
            }
            return null
        }
        val h = g.search("${q.primary} ${q.clean}").firstOrNull {
            !it.translation && !it.instrumental && !LyricsText.versionMismatch(q.title, it.title) && !LyricsText.unrelated(q.primary, q.clean, it.title, it.artists, false)
        } ?: return null
        val orig = g.lines(h.url)
        val lines = orig.filter { !Genius.isSection(it) }
        if (lines.size < 4) return null
        val pairs = if (wantKo && lines.none { LyricsText.hasHangul(it) }) g.koreanTranslationUrl(h.id)?.let { Genius.pair(orig, g.lines(it)) }.orEmpty() else emptyList()
        var k = 0
        return Lyrics(lines.map { l ->
            // the pairs follow the original's lines in order (lines without a Korean line are not in them)
            val tr = if (k < pairs.size && pairs[k].orig == l) pairs[k++].ko else null
            Line(-1, 0, l, null, tr)
        }, false, "Genius")
    }
}
