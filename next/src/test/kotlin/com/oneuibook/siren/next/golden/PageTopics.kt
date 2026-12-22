package com.oneuibook.siren.next.golden

import com.oneuibook.siren.next.lyrics.Genius
import com.oneuibook.siren.next.lyrics.Html
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.lyrics.LyricsQuery
import com.oneuibook.siren.next.lyrics.Namuwiki
import com.oneuibook.siren.next.lyrics.WebPage
import com.oneuibook.siren.next.lyrics.WebSearch
import com.oneuibook.siren.next.lyrics.WebTop
import com.oneuibook.siren.next.lyrics.YouTube

private val search = WebSearch(LyricsHttp { _, _, _ -> null })

/** Lyrics on web pages: a search's links, blogs, Namuwiki, Genius and YouTube's captions (pages and lines made up). */
internal val pageTopics = listOf(
    Calls("lyrics/html", "Html.decode, lines") { mapOf("decoded" to Html.decode(it.text("html")), "lines" to Html.lines(it.text("html"))) },
    Calls("lyrics/search-links", "WebSearch.parseNaverWeb, parseNaverBlog, parseDaumBlog, parseDuckDuckGo, parseBing") {
        val h = it.text("html")
        when (it.getString("engine")) {
            "naver web" -> search.parseNaverWeb(h)
            "naver blog" -> search.parseNaverBlog(h)
            "daum blog" -> search.parseDaumBlog(h)
            "duckduckgo" -> search.parseDuckDuckGo(h)
            else -> search.parseBing(h)
        }
    },
    Calls("lyrics/page-url", "WebPage.pageUrl; WebTop.kind, rank") {
        val u = it.getString("url")
        mapOf("fetch" to WebPage.pageUrl(u), "kind" to WebTop.kind(u), "rank" to WebTop.rank(u))
    },
    Calls("lyrics/web-page", "WebPage.pagePairs") { WebPage.pagePairs(it.getString("html")) },
    Calls("lyrics/web-page-fits", "WebTop.plainFits") {
        WebTop.plainFits(it.getString("html"), WebPage.pagePairs(it.getString("html")), LyricsQuery(it.getString("artist"), it.getString("title"), "", 0, alt = it.text("alt")))
    },
    Calls("lyrics/namu-page", "Namuwiki.parse, isChallenge, hasPartNamed") {
        val h = it.getString("html"); val t = it.getString("title"); val m = Namuwiki.parse(h, t)
        mapOf("pairs" to m.pairs, "plain" to m.plain, "options" to m.options, "challenge" to Namuwiki.isChallenge(h), "part" to Namuwiki.hasPartNamed(h, t))
    },
    Calls("lyrics/namu-article", "Namuwiki.isSongArticle, namesArtist") {
        val h = it.getString("html"); val a = it.getString("artist"); val t = it.getString("title"); val c = it.getString("clean")
        mapOf("song" to Namuwiki.isSongArticle(h, a, t, c), "songByText" to Namuwiki.isSongArticle(h, a, t, c, checkArtist = false), "names" to Namuwiki.namesArtist(h, a))
    },
    Calls("lyrics/namu-names", "Namuwiki.candidates, artistAliases, artistReading") {
        val a = it.getString("artist")
        mapOf("candidates" to Namuwiki.candidates(a, it.getString("title"), it.getString("clean")), "aliases" to Namuwiki.artistAliases(a), "reading" to Namuwiki.artistReading(a))
    },
    Calls("lyrics/namu-doc", "Namuwiki.docOf, articleUrl, docFits") {
        val d = Namuwiki.docOf(it.getString("url"))
        mapOf("doc" to d, "url" to d?.let(Namuwiki::articleUrl), "fits" to d?.let { doc -> Namuwiki.docFits(doc, it.getString("title")) })
    },
    Calls("lyrics/genius-search", "Genius.parseSearch") { Genius.parseSearch(it.getString("body")) },
    Calls("lyrics/genius-korean", "Genius.parseKoreanTranslation") { Genius.parseKoreanTranslation(it.getString("body")) },
    Calls("lyrics/genius-page", "Genius.pageLines") { Genius.pageLines(it.getString("html")) },
    Calls("lyrics/genius-pair", "Genius.pair") { Genius.pair(it.texts("orig"), it.texts("korean")) },
    Calls("lyrics/youtube-search", "YouTube.parseSearch, pick") {
        val all = YouTube.parseSearch(it.getString("html"))
        mapOf("videos" to all, "picked" to YouTube.pick(all, it.getString("artist"), it.getString("title"), it.text("alt"), it.optLong("trackMs")).map { v -> v.id })
    },
    Calls("lyrics/youtube-tracks", "YouTube.parseTracks, originalTrack") {
        val t = YouTube.parseTracks(it.getString("html"))
        mapOf("tracks" to t, "original" to YouTube(LyricsHttp { _, _, _ -> null }).originalTrack(t, it.one("lyrics"))?.lang)
    },
    Calls("lyrics/youtube-cues", "YouTube.parseJson3, parseXml") { mapOf("json3" to YouTube.parseJson3(it.getString("body")), "xml" to YouTube.parseXml(it.getString("body"))) },
    Calls("lyrics/youtube-pair-cues", "YouTube.pairCues") { YouTube.pairCues(it.list("orig"), it.list("korean")) },
    Calls("lyrics/youtube-by-time", "YouTube.byTime") { YouTube.byTime(it.one("lyrics"), it.list("korean")) },
    Calls("lyrics/youtube-address", "YouTube.videoIdOf, withFormat") { mapOf("id" to YouTube.videoIdOf(it.getString("url")), "json3" to YouTube.withFormat(it.getString("url"), "json3")) },
)
