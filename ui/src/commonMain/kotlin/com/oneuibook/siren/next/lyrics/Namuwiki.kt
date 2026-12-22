package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.NamuArticle
import com.oneuibook.siren.next.core.ffi.NamuFound
import com.oneuibook.siren.next.core.ffi.NamuReader
import com.oneuibook.siren.next.core.ffi.artistAliases as coreAliases
import com.oneuibook.siren.next.core.ffi.artistReading as coreReading
import com.oneuibook.siren.next.core.ffi.namuArticleUrl
import com.oneuibook.siren.next.core.ffi.namuCandidates
import com.oneuibook.siren.next.core.ffi.namuDocFits
import com.oneuibook.siren.next.core.ffi.namuDocOf
import com.oneuibook.siren.next.core.ffi.namuHasPartNamed
import com.oneuibook.siren.next.core.ffi.namuIsChallenge
import com.oneuibook.siren.next.core.ffi.namuIsSongArticle
import com.oneuibook.siren.next.core.ffi.namuIsTranslationLayout
import com.oneuibook.siren.next.core.ffi.namuParse
import com.oneuibook.siren.next.core.ffi.namuRead
import com.oneuibook.siren.next.core.ffi.pageNamesArtist
import com.oneuibook.siren.next.core.wire

/**
 * Namuwiki song articles (ported from the old app): the article named after the song (or one a web search finds), its
 * lyrics foldout or "가사" section, as (original, Korean, pronunciation) lines or plain lines for a Korean song. The app's
 * own name as User-Agent; a bot check stops the lookup at once (never bypassed).
 * (core/siren-lyrics, find/namu.rs)
 */
class Namuwiki(http: LyricsHttp, web: WebSearch?) {
    internal val core = NamuReader(LyricsHttp.net(http), web?.core)

    /**
     * What an article gave: translated lines, or plain lines (a Korean song). [options]: each lyrics foldout's translated
     * lines when the song's part has several (TV ver. / Full ver., 3.0.1 N5); [pairs] is the longest of them.
     */
    /** [url]: the article's address (3.0.1: the source sheet names namu.wiki when the web's turn took it). */
    data class Match(val pairs: List<PageLine>, val plain: List<String>, val options: List<List<PageLine>> = listOf(pairs), val url: String? = null) {
        val hasLyrics: Boolean get() = pairs.size >= 3 || plain.size >= 4
    }

    /**
     * The song's article: by its own-script title first when it is known ([LyricsQuery.alt]), then by the title; then the
     * article a web search finds. The artist's name must be on the page (spaces and marks left out).
     */
    fun find(q: LyricsQuery, log: StringBuilder? = null): Match? = core.find(q.wire()).app(log)

    /** One article by its name; with [artist] the article must name the artist (one a web search found). */
    fun document(doc: String, artist: String?, log: StringBuilder? = null, title: String? = null): Match? =
        core.document(doc.wire(), artist?.wire(), title?.wire()).app(log)

    /**
     * [doc]'s lyrics read from its page as it is at hand: fetched ([document]), or the page the user has open in Siren's
     * own browser (b106, user 12-13 "나무위키 가사 있는데 못불러옴": the browser showed batta "chase"'s article with its
     * lyrics, and "이 가사 연결" said it could not load them).
     */
    fun fromHtml(html: String, doc: String, artist: String? = null, log: StringBuilder? = null, title: String? = null): Match? =
        namuRead(html.wire(), doc.wire(), artist?.wire(), title?.wire()).app(log)

    private fun NamuFound.app(to: StringBuilder?): Match? { to?.append(log); return article?.app()?.copy(url = url) }

    /** The pages read in the core (core/siren-lyrics, namuwiki.rs). */
    companion object {
        fun candidates(artist: String, title: String, clean: String): List<String> = namuCandidates(artist.wire(), title.wire(), clean.wire())

        /** "IVE (아이브)" → IVE (아이브), IVE, 아이브; a romaji name also in Hangul, both orders (user 12-02). */
        fun artistAliases(artist: String): List<String> = coreAliases(artist.wire())

        /** A romaji name the way Korean pages write it ("Hoshimachi Suisei" → "호시마치 스이세이"), or null. */
        fun artistReading(artist: String): String? = coreReading(artist.wire())

        /** [doc]'s address. */
        fun articleUrl(doc: String): String = namuArticleUrl(doc.wire())

        /** The article name in a namu.wiki link, or null. */
        fun docOf(url: String): String? = namuDocOf(url.wire())

        fun isChallenge(html: String): Boolean = namuIsChallenge(html.wire())

        fun parse(html: String, title: String?): Match = namuParse(html.wire(), title.wire()).app()

        private fun NamuArticle.app() = Match(pairs.app(), plain, options.map { it.app() })

        /** Original lines each followed by their Korean line (Japanese: + reading), not a Korean song's mix of both. */
        fun isTranslationLayout(lines: List<String>): Boolean = namuIsTranslationLayout(lines.wire())

        /** A heading in [html] named after the song [title] (an album's or anime's article with the song's own part, N4). */
        fun hasPartNamed(html: String, title: String): Boolean = namuHasPartNamed(html.wire(), title.wire())

        /** Does the page name [artist] (or one of its [artistAliases])? Spaces and marks left out on both sides (3.0.1 N1). */
        fun namesArtist(html: String, artist: String): Boolean = pageNamesArtist(html.wire(), artist.wire())

        /**
         * Is this page the article about this song by this artist? [checkArtist] false: the artist is not looked for
         * (the lyrics are judged by their text instead, [find]'s accept).
         */
        fun isSongArticle(html: String, artist: String, origTitle: String, clean: String, checkArtist: Boolean = true): Boolean =
            namuIsSongArticle(html.wire(), artist.wire(), origTitle.wire(), clean.wire(), checkArtist)

        /** Named after the song, or a romaji title and an article named in another script (user 12-02, 0.9.53 "Gift"). */
        fun docFits(doc: String, title: String): Boolean = namuDocFits(doc.wire(), title.wire())
    }
}
