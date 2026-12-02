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
 * track page's `<xmp>` block. The formats could not be read from the cloud (2026-12-02); nothing breaks when they differ.
 * Worker thread.
 */
object LyricsBugs {
    private const val BASE = "https://music.bugs.co.kr"

    class Hit(@JvmField val id: String, @JvmField val title: String, @JvmField val artist: String)

    /** Lyrics for the song, or null. */
    @JvmStatic
    fun lookup(artist: String, name: String, clean: String): Lyrics.Result? {
        val body = LyricsNet.get("$BASE/search/track?q=" + Spotify.enc("$artist $clean"), "Referer", "$BASE/", 7000) ?: return null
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
        parseSynced(jsonLyrics(LyricsNet.get("$BASE/player/lyrics/T/$id", "Referer", "$BASE/", 7000)))?.let { return it }
        parsePlain(jsonLyrics(LyricsNet.get("$BASE/player/lyrics/N/$id", "Referer", "$BASE/", 7000)))?.let { return it }
        return parsePlain(xmp(LyricsNet.get("$BASE/track/$id", "Referer", "$BASE/", 7000)))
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
