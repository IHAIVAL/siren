package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.geniusIsSection
import com.oneuibook.siren.next.core.ffi.geniusKoreanTranslation
import com.oneuibook.siren.next.core.ffi.geniusPageLines
import com.oneuibook.siren.next.core.ffi.geniusPair
import com.oneuibook.siren.next.core.ffi.geniusSearch
import com.oneuibook.siren.next.core.wire
import java.net.URLEncoder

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

        // (the answers and pages are read in the core: core/siren-lyrics, genius.rs)

        /** Song hits of a `search/multi` (or `search/song`) answer, in order, without repeats. */
        fun parseSearch(body: String?): List<Hit> = geniusSearch(body.wire()).map { Hit(it.id, it.title, it.artists, it.url, it.translation, it.instrumental) }

        /** The Korean translation's page from a `songs/<id>` answer; null for none. */
        fun parseKoreanTranslation(body: String?): String? = geniusKoreanTranslation(body.wire())

        fun isSection(line: String) = geniusIsSection(line.wire())

        /** The lyric lines of a song page, section headers ("[Verse 1]") kept as lines. */
        fun pageLines(html: String?): List<String> = geniusPageLines(html.wire())

        /** (original, Korean) pairs from an original page and its translation page, section by section. */
        fun pair(orig: List<String>, tr: List<String>): List<PageLine> = geniusPair(orig.wire(), tr.wire()).app()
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
