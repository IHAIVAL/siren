package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.FillTurn
import com.oneuibook.siren.next.core.ffi.GeniusReader
import com.oneuibook.siren.next.core.ffi.GeniusSong
import com.oneuibook.siren.next.core.ffi.geniusIsSection
import com.oneuibook.siren.next.core.ffi.geniusKoreanTranslation
import com.oneuibook.siren.next.core.ffi.geniusPageLines
import com.oneuibook.siren.next.core.ffi.geniusPair
import com.oneuibook.siren.next.core.ffi.geniusSearch
import com.oneuibook.siren.next.core.wire

/**
 * Genius (ported from the old app, user 12-01): its Korean translation page (`translation_songs`, ko) paired with the
 * original page by section, put on lyrics by their text; or its plain lyrics when nobody had any. Its terms forbid
 * scraping: on by default in a Korean app by the user's choice (12-01), to revisit before a public release.
 */
class Genius(http: LyricsHttp) {
    internal val core = GeniusReader(LyricsHttp.net(http))

    data class Hit(val id: Long, val title: String, val artists: String, val url: String, val translation: Boolean, val instrumental: Boolean)

    fun search(q: String): List<Hit> = core.search(q.wire()).map { it.app() }

    fun koreanTranslationUrl(id: Long): String? = core.koreanTranslationUrl(id)

    fun lines(url: String): List<String> = core.lines(url.wire())

    companion object {
        // (the answers and pages are read in the core: core/siren-lyrics, genius.rs)

        /** Song hits of a `search/multi` (or `search/song`) answer, in order, without repeats. */
        fun parseSearch(body: String?): List<Hit> = geniusSearch(body.wire()).map { it.app() }

        private fun GeniusSong.app() = Hit(id, title, artists, url, translation, instrumental)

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
class GeniusFill(g: Genius) : CoreFill(FillTurn.genius(g.core)) {
    override val id = "genius"
}
