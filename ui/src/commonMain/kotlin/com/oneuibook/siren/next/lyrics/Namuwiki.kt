package com.oneuibook.siren.next.lyrics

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
import com.oneuibook.siren.next.core.ffi.namuPickDocs
import com.oneuibook.siren.next.core.ffi.pageNamesArtist
import com.oneuibook.siren.next.core.wire

/**
 * Namuwiki song articles (ported from the old app): the article named after the song (or one a web search finds), its
 * lyrics foldout or "가사" section, as (original, Korean, pronunciation) lines or plain lines for a Korean song. The app's
 * own name as User-Agent; a bot check stops the lookup at once (never bypassed).
 */
class Namuwiki(private val http: LyricsHttp, private val web: WebSearch?) {

    /**
     * What an article gave: translated lines, or plain lines (a Korean song). [options]: each lyrics foldout's translated
     * lines when the song's part has several (TV ver. / Full ver., 3.0.1 N5); [pairs] is the longest of them.
     */
    /** [url]: the article's address (3.0.1: the source sheet names namu.wiki when the web's turn took it). */
    data class Match(val pairs: List<PageLine>, val plain: List<String>, val options: List<List<PageLine>> = listOf(pairs), val url: String? = null) {
        val hasLyrics: Boolean get() = pairs.size >= 3 || plain.size >= 4
    }

    /**
     * The song's article: by its own-script title first when it is known ([LyricsQuery.alt]), then by the title; a Latin
     * title nobody has looked up yet is looked up ([resolveAlt], old LyricsTitle) and asked by that; then the article a
     * web search finds.
     *
     * [accept]: the lyrics there are this song's by their text (3.0.1 N1, back shot: the page writes 音田 雅則 as
     * "오토다 마사노리", so looking for the name as Spotify spells it threw the right article away). With it the article
     * need not name the artist, and an article whose lyrics are not accepted is passed over for the next one. Without it
     * the artist's name must be on the page (spaces and marks left out). [flaky]\[0] is set when an answer was missing
     * (no answer, a server error, a bot check, a search that did not answer): nothing found may not mean none there.
     */
    fun find(q: LyricsQuery, log: StringBuilder? = null, resolveAlt: (() -> String?)? = null, accept: ((Match) -> Boolean)? = null,
             flaky: BooleanArray? = null, searched: (() -> List<String>?)? = null): Match? {
        val artist = q.primary
        val bot = BooleanArray(1)
        val shaky = flaky ?: BooleanArray(1)
        q.alt?.let { a -> byName(q.copy(title = a, alt = null), log, bot, accept, shaky)?.let { return it }; if (bot[0]) return null }
        byName(q, log, bot, accept, shaky)?.let { return it }
        if (bot[0]) return null
        if (q.alt == null && resolveAlt != null && LyricsTitle.isLatinOnly(q.clean)) resolveAlt()?.let { a ->
            byName(q.copy(title = a, alt = null), log, bot, accept, shaky)?.let { return it }
            if (bot[0]) return null
        }
        // (user 12-01, "구글에 서치를 해서 나무위키를 후크 하면"): the article a web search finds
        // (3.0.1 N4: with [accept], also an article named otherwise (the album's, the singer's, an anime's "…/음악") read at
        // the part named after the song)
        // (3.0.1 P2: [searched], the namu.wiki links the song's own web search found; its own "site:" search only without them)
        val shared = searched?.invoke()?.let { namuPickDocs(it.wire(), artist.wire(), q.clean.wire(), accept != null) }.orEmpty()
        val docs = shared.ifEmpty { web?.let { namuDocs(it, artist, q.clean, log, shaky, others = accept != null) }.orEmpty() }
        for (doc in docs) {
            val named = docFits(doc, q.clean)
            val m = document(doc, if (accept != null) null else artist, log, shaky, title = if (named) null else q.clean) ?: continue
            if (accept != null && !accept(m)) { log?.append("$doc: lyrics did not fit\n"); continue }
            return m
        }
        return null
    }

    /** The articles named after the song ("title(artist)" and the like); [bot]\[0] set when Namuwiki asked for a bot check. */
    private fun byName(q: LyricsQuery, log: StringBuilder?, bot: BooleanArray, accept: ((Match) -> Boolean)?, flaky: BooleanArray): Match? {
        val artist = q.primary
        val title = q.title.trim()
        for (doc in candidates(artist, title, q.clean).take(4)) {
            val html = get(doc, 5500, log, flaky) ?: continue
            if (isChallenge(html)) { log?.append("$doc: bot check\n"); bot[0] = true; flaky[0] = true; return null }
            if (!isSongArticle(html, artist, title, q.clean, checkArtist = accept == null)) { log?.append("$doc: not this song's article\n"); continue }
            val m = parse(html, q.clean.ifEmpty { title }).copy(url = articleUrl(doc))
            log?.append("$doc: ${m.pairs.size} translated lines, ${m.plain.size} plain lines\n")
            if (!m.hasLyrics) continue
            if (accept != null && !accept(m)) { log?.append("$doc: lyrics did not fit\n"); continue }
            return m
        }
        return null
    }

    /** One article by its name; with [artist] the article must name the artist (one a web search found). */
    fun document(doc: String, artist: String?, log: StringBuilder? = null, flaky: BooleanArray? = null, title: String? = null): Match? {
        val html = get(doc.trim(), 7000, log, flaky) ?: return null
        if (isChallenge(html)) flaky?.set(0, true)
        return fromHtml(html, doc, artist, log, title)
    }

    /**
     * [doc]'s lyrics read from its page as it is at hand: fetched ([document]), or the page the user has open in Siren's
     * own browser (b106, user 12-13 "나무위키 가사 있는데 못불러옴": the browser showed batta "chase"'s article with its
     * lyrics, and "이 가사 연결" said it could not load them).
     */
    fun fromHtml(html: String, doc: String, artist: String? = null, log: StringBuilder? = null, title: String? = null): Match? {
        if (isChallenge(html)) { log?.append("$doc: bot check\n"); return null }
        if (!artist.isNullOrEmpty() && !namesArtist(html, artist)) { log?.append("$doc: does not name the artist\n"); return null }
        // ([title]: an article named otherwise is read only at a part named after the song, never its one foldout)
        if (title != null && !hasPartNamed(html, title)) { log?.append("$doc: no part named after the song\n"); return null }
        val m = parse(html, title ?: LyricsText.cleanTitle(doc.replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim()))
        log?.append("$doc: ${html.length} chars, ${m.pairs.size} translated lines, ${m.plain.size} plain lines\n")
        return m.takeIf { it.hasLyrics }?.copy(url = articleUrl(doc))
    }

    /** [doc]'s page, or null (logged); [flaky]\[0] set when that was not a plain "no such article" (no answer, 403, 429, 5xx). */
    private fun get(doc: String, timeout: Int, log: StringBuilder? = null, flaky: BooleanArray? = null): String? {
        val a = runCatching { http.answer(articleUrl(doc), emptyMap(), timeout) }.getOrNull()
        val body = a?.body?.takeIf { it.isNotEmpty() }
        if (body == null) {
            log?.append("$doc: HTTP ${a?.code ?: "failed"}\n")
            if (a == null || a.code == 403 || a.code == 429 || a.code >= 500) flaky?.set(0, true)
        }
        return body
    }

    /**
     * Article names a web search finds for the song, named after it (search order), at most three; with [others] those
     * named otherwise after them (3.0.1 N4), the artist's own article left out.
     */
    private fun namuDocs(web: WebSearch, artist: String, title: String, log: StringBuilder?, flaky: BooleanArray, others: Boolean = false): List<String> {
        if (title.isBlank()) return emptyList()
        val links = web.webSearch("site:namu.wiki $title $artist", log) ?: run { log?.append("search: no answer\n"); flaky[0] = true; return emptyList() }
        return namuPickDocs(links.map { it.url.wire() }, artist.wire(), title.wire(), others)
    }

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

        fun parse(html: String, title: String?): Match = namuParse(html.wire(), title.wire()).let { m -> Match(m.pairs.app(), m.plain, m.options.map { it.app() }) }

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
