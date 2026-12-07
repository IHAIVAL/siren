package com.oneuibook.siren.next.lyrics

import org.json.JSONObject
import java.net.URLEncoder

/**
 * Bugs (벅스) lyrics, ported from the old app (user 12-02: "한글가사 벅스라던가"): the search page, then the player's
 * synced lyrics (`seconds|line` joined by "＃"), its plain lyrics, else the track page's `<xmp>`. A foreign song's plain
 * lyrics there often carry the pronunciation and Korean lines under each original line. The first request may get 429
 * with a cookie ([LyricsHttp.URL] keeps Bugs' cookies); it is asked once more.
 */
class Bugs(private val http: LyricsHttp, private val pause: (Long) -> Unit = { Thread.sleep(it) }) {
    data class Hit(val id: String, val title: String, val artist: String)

    private fun get(url: String): String? = runCatching { http.get(url, mapOf("Referer" to "$BASE/"), 7000) }.getOrNull()

    fun lookup(q: LyricsQuery): Lyrics? {
        val url = "$BASE/search/track?q=" + URLEncoder.encode("${q.primary} ${q.clean}", "UTF-8")
        val body = get(url) ?: run { pause(1000); get(url) } ?: return null
        val hit = pick(parseSearch(body), q) ?: return null
        val synced = parseSynced(jsonLyrics(get("$BASE/player/lyrics/T/${hit.id}")))
        val plain = jsonLyrics(get("$BASE/player/lyrics/N/${hit.id}")) ?: if (synced == null) xmp(get("$BASE/track/${hit.id}")) else null
        return combine(synced, plain)
    }

    companion object {
        private const val BASE = "https://music.bugs.co.kr"
        private val ROW = Regex("(?i)<tr\\b[^>]*\\btrackid=\"(\\d+)\"[^>]*>")
        private val TITLE = Regex("(?is)<p\\b[^>]*class=\"[^\"]*\\btitle\\b[^\"]*\"[^>]*>\\s*<a\\b[^>]*?title=\"([^\"]*)\"")
        private val ARTIST = Regex("(?is)<p\\b[^>]*class=\"[^\"]*\\bartist\\b[^\"]*\"[^>]*>\\s*<a\\b[^>]*?title=\"([^\"]*)\"")
        private val XMP = Regex("(?is)<xmp\\b[^>]*>(.*?)</xmp>")
        private val KEY_DROP = Regex("[\\s\\p{P}~\\-ー]")

        fun pick(hits: List<Hit>, q: LyricsQuery): Hit? = hits.firstOrNull {
            LyricsText.sameTitle(q.clean, it.title) && LyricsText.sameArtist(q.primary, it.artist) && !LyricsText.versionMismatch(q.title, it.title)
        }

        fun parseSearch(html: String?): List<Hit> {
            if (html.isNullOrEmpty()) return emptyList()
            val rows = ROW.findAll(html).toList()
            val out = ArrayList<Hit>()
            for ((i, m) in rows.withIndex()) {
                val end = if (i + 1 < rows.size) rows[i + 1].range.first else minOf(html.length, m.range.last + 6000)
                val row = html.substring(m.range.first, end)
                val title = TITLE.find(row)?.groupValues?.get(1) ?: continue
                val artist = ARTIST.find(row)?.groupValues?.get(1) ?: ""
                if (out.none { it.id == m.groupValues[1] }) out += Hit(m.groupValues[1], Html.decode(title).trim(), Html.decode(artist).trim())
            }
            return out
        }

        private fun jsonLyrics(body: String?): String? {
            if (body.isNullOrBlank() || !body.trimStart().startsWith("{")) return null
            return runCatching { JSONObject(body).optString("lyrics", "").takeIf { it.isNotBlank() } }.getOrNull()
        }

        private fun xmp(html: String?): String? = html?.let { XMP.find(it)?.groupValues?.get(1) }?.takeIf { it.isNotBlank() }

        private fun key(s: String?) = if (s == null) "" else KEY_DROP.replace(s, "")

        private fun plainLines(s: String?): List<String> =
            s?.split(Regex("\\r?\\n"))?.map { Html.decode(it).replace("​", "").replace("﻿", "").trim() }?.filter { it.isNotEmpty() }.orEmpty()

        /**
         * Synced and plain lyrics together: synced lyrics in the original language get the plain lyrics' translations;
         * synced lyrics that are only the pronunciation (YOASOBI on Bugs) get each original line with its translation,
         * found by its pronunciation; without synced lyrics the plain lines with theirs.
         */
        fun combine(synced: Lyrics?, plain: String?): Lyrics? {
            val lines = plainLines(plain)
            val pairs = WebPage.extractPairs(lines).takeIf { it.size >= 3 && it.size * 4 >= lines.size } ?: emptyList()
            val foreign = lines.count { !LyricsText.hasHangul(it) && it.any { c -> c.isLetter() } }
            if (synced != null) {
                val pronOnly = synced.lines.count { LyricsText.hasHangul(it.text) } * 10 >= synced.lines.size * 8 && foreign >= 3 && foreign * 4 >= lines.size
                if (!pronOnly) {
                    val r = if (pairs.isNotEmpty() && !synced.hasTrans) onLyrics(synced, pairs, "", keepMissing = Pairs.Keep.NONE)?.copy(source = "Bugs") ?: synced else synced
                    return tidy(r, pairs)
                }
                return onPronunciation(synced, pairs)?.let { tidy(it, pairs) } ?: plainPairs(pairs)
            }
            return plainPairs(pairs) ?: parsePlain(plain)
        }

        /**
         * A foreign song's synced lyrics where Korean lines are timed as lines of their own (user 12-02, "Cry Baby"):
         * folded under the original line they belong to, or left out when the song's lines have their translations.
         */
        fun tidy(r: Lyrics, pairs: List<PageLine>): Lyrics {
            val foreign = r.lines.count { !LyricsText.hasHangul(it.text) && it.text.any { c -> c.isLetter() } }
            if (foreign * 2 < r.lines.size) return r
            val translated = r.lines.count { !LyricsText.hasHangul(it.text) && !it.trans.isNullOrEmpty() }
            val out = ArrayList<Line>(r.lines.size)
            for (l in r.lines) {
                if (!LyricsText.hasHangul(l.text) || !l.trans.isNullOrEmpty()) { out += l; continue }
                val k = key(l.text)
                val prev = out.lastOrNull()
                if (prev != null && (key(prev.trans) == k || key(prev.pron) == k)) continue
                val p = pairs.firstOrNull { key(it.ko) == k || key(it.pron) == k }
                if (p != null) {
                    if (prev != null && key(prev.text) == key(p.orig)) {
                        if (prev.trans.isNullOrEmpty()) out[out.size - 1] = prev.copy(trans = p.ko, pron = prev.pron ?: p.pron)
                        continue
                    }
                    out += Line(l.startMs, 0, p.orig, null, p.ko, p.pron)
                    continue
                }
                if (prev != null && prev.trans.isNullOrEmpty() && !LyricsText.hasHangul(prev.text)) { out[out.size - 1] = prev.copy(trans = l.text); continue }
                if (translated * 2 >= foreign) continue
                out += l
            }
            return r.copy(lines = out)
        }

        private fun plainPairs(pairs: List<PageLine>): Lyrics? = if (pairs.isEmpty()) null else Pairs.plain(pairs, "Bugs")

        /** Synced pronunciation lines with the original line and translation each stands for; null when most are not found. */
        private fun onPronunciation(synced: Lyrics, pairs: List<PageLine>): Lyrics? {
            if (pairs.size < 3) return null
            fun find(k: String, from: Int) = (from until pairs.size).firstOrNull { key(pairs[it].pron) == k || key(pairs[it].ko) == k } ?: -1
            var at = 0; var hit = 0
            val out = synced.lines.map { l ->
                val k = key(l.text)
                var j = if (k.isEmpty()) -1 else find(k, at)
                if (j < 0 && k.isNotEmpty()) j = find(k, 0)   // a chorus sung again
                if (j < 0) return@map Line(l.startMs, 0, l.text)
                val p = pairs[j]
                hit++; at = j + 1
                // the line the synced text matched is the pronunciation; the other Korean line the translation
                if (key(p.ko) == k) Line(l.startMs, 0, p.orig, null, p.pron, p.ko) else Line(l.startMs, 0, p.orig, null, p.ko, p.pron)
            }
            return if (hit * 10 >= synced.lines.size * 6) Lyrics(out, true, "Bugs") else null
        }

        /** "12.34|line＃15.6|line…" (seconds) as synced lyrics; null when it is not that. */
        fun parseSynced(s: String?): Lyrics? {
            if (s.isNullOrBlank() || '|' !in s) return null
            val parts = if ('＃' in s) s.split('＃') else s.split(Regex("\\r?\\n"))
            val lines = parts.mapNotNull { p ->
                val bar = p.indexOf('|')
                if (bar <= 0) return@mapNotNull null
                val sec = p.substring(0, bar).trim().toDoubleOrNull() ?: return@mapNotNull null
                val text = Html.decode(p.substring(bar + 1)).trim()
                if (text.isEmpty()) null else Line(Math.round(sec * 1000), 0, text)
            }.sortedBy { it.startMs }
            if (lines.size < 3) return null
            return joinKorean(Lyrics(lines, true, "Bugs"))
        }

        /** Hangul lines at the same time as an original line are its pronunciation and / or translation. */
        private fun joinKorean(r: Lyrics): Lyrics {
            val groups = ArrayList<MutableList<Line>>()
            for (l in r.lines) {
                val g = groups.lastOrNull()
                if (g != null && kotlin.math.abs(l.startMs - g[0].startMs) <= 150) g += l else groups += arrayListOf(l)
            }
            if (groups.none { it.size > 1 }) return r
            fun shaped(g: List<Line>) = g.size in 2..3 && !LyricsText.hasHangul(g[0].text) && g.drop(1).all { LyricsText.hasHangul(it.text) }
            val pairs = WebPage.extractPairs(groups.flatMap { g -> g.map { it.text } })
            var k = 0
            val out = ArrayList<Line>()
            for (g in groups) {
                if (!shaped(g)) { out += g; continue }
                val o = g[0]
                if (k < pairs.size && pairs[k].orig == o.text) { out += Line(o.startMs, 0, o.text, null, pairs[k].ko, pairs[k].pron); k++ }
                else if (g.size == 2) out += Line(o.startMs, 0, o.text, null, null, g[1].text)   // a Japanese line with its pronunciation only
                else out += g
            }
            return r.copy(lines = out)
        }

        fun parsePlain(s: String?): Lyrics? {
            val lines = s?.split(Regex("\\r?\\n"))?.map { Html.decode(it).trim() }?.filter { it.isNotEmpty() }.orEmpty()
            return if (lines.isEmpty()) null else Lyrics(lines.map { Line(-1, 0, it) }, false, "Bugs")
        }
    }
}

/** Bugs as a fill source, after the web search and Namuwiki (user 12-02, "벅스 퀄 별로"). */
class BugsFill(private val bugs: Bugs) : FillSource {
    override val id = "bugs"

    override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? {
        val b = bugs.lookup(q) ?: return null
        if (base == null) return if (wantKo) b else b.copy(lines = b.lines.map { it.copy(trans = null) })
        if (!b.hasTrans) return null
        val pairs = b.lines.filter { !it.trans.isNullOrEmpty() }.map { PageLine(it.text, it.trans, it.pron) }
        if (pairs.size < 3) return null
        return onLyrics(base, pairs, "Bugs", keepMissing = Pairs.Keep.NONE)
    }
}
