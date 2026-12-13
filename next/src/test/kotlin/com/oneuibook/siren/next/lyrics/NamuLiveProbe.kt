package com.oneuibook.siren.next.lyrics

import org.json.JSONArray
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * A networked probe, skipped unless SIREN_LIVE=1 (CI's namu-probe workflow only): the real Namuwiki article and LRCLIB
 * lyrics of songs whose translation lines went missing (0.0.9 feedback, Vaundy 花占い / CHAINSAW BLOOD), run through
 * the app's own alignment, every step printed. The words are masked (kana あ, kanji 漢, Hangul 가, Latin a, digits 0):
 * no lyrics in the logs, only their shape.
 */
@RunWith(RobolectricTestRunner::class)
class NamuLiveProbe {
    private fun mask(s: String?): String = s?.map { ch ->
        when {
            ch in '぀'..'ヿ' -> 'あ'
            ch in '一'..'鿿' || ch in '㐀'..'䶿' -> '漢'
            ch in '가'..'힣' -> '가'
            ch in 'A'..'Z' || ch in 'a'..'z' -> 'a'
            ch.isDigit() -> '0'
            else -> ch
        }
    }?.joinToString("") ?: "-"

    private fun out(s: String) = println("PROBE $s")

    @Test fun probe() {
        assumeTrue(System.getenv("SIREN_LIVE") == "1")
        // (b106, user 12-13: batta "chase" (JoJo part 4), a fallback stand-in from YouTube Music with no length: the
        // in-app browser's "이 가사 연결" on its Namuwiki article said "가사를 불러오지 못했어요", and a translation laid on
        // it lost the timing)
        out("===== chase (structure)")
        runCatching { structure("chase") }.onFailure { out("error: ${it.javaClass.simpleName}: ${it.message?.let(::mask)}") }
        for ((title, doc) in listOf("chase" to "chase")) {
            out("===== $title")
            runCatching { one("batta", title, doc) }.onFailure { out("error: ${it.javaClass.simpleName}: ${it.message?.let(::mask)}") }
        }
    }

    /** The article's shape: its headings, foldouts and table rows, what the parse took (no words). */
    private fun structure(doc: String) {
        val ans = LyricsHttp.URL.answer("https://namu.wiki/w/" + URLEncoder.encode(doc, "UTF-8").replace("+", "%20"), emptyMap(), 10000)
        out("namu.wiki answered ${ans.code}, ${ans.body?.length ?: 0} chars")
        val html = ans.body
        if (html == null) { out("no page"); return }
        out("page ${html.length} chars, challenge=${Namuwiki.isChallenge(html)}, title=${mask(Regex("(?is)<title[^>]*>(.*?)</title>").find(html)?.groupValues?.get(1))}")
        val body = Regex("(?is)<(?:script|style|noscript)\\b[^>]*>.*?</(?:script|style|noscript)>").replace(html, "")
        Regex("(?is)<h([1-6])\\b[^>]*>(.*?)</h\\1>").findAll(body).forEach { h ->
            out("H${h.groupValues[1]} @${h.range.first} ${Html.decode(Html.TAG.replace(h.groupValues[2], " ")).replace(Regex("\\s+"), " ").trim().let { t -> if (LyricsText.hasHangul(t) && t.length < 30) t else mask(t) }}")
        }
        Regex("(?is)<summary\\b[^>]*>(.*?)</summary>").findAll(body).forEach { out("summary @${it.range.first} ${Html.decode(Html.TAG.replace(it.groupValues[1], " ")).trim().take(30)}") }
        Regex("(?is)<dt\\b[^>]*>(.*?)</dt>").findAll(body).forEach { out("dt @${it.range.first} ${Html.decode(Html.TAG.replace(it.groupValues[1], " ")).trim().take(30)}") }
        out("details=${Regex("(?i)<details").findAll(body).count()} tr=${Regex("(?i)<tr\\b").findAll(body).count()} td=${Regex("(?i)<td\\b").findAll(body).count()} 가사 at ${Regex("가사").findAll(body).map { it.range.first }.take(20).toList()}")
        // the rows around the first 가사 mention: cell count, colour, bold, text shape
        val first = body.indexOf("가사")
        if (first >= 0) {
            var n = 0
            for (tr in Regex("(?is)<tr\\b[^>]*>(.*?)</tr>").findAll(body.substring(first))) {
                val cells = Regex("(?is)<td\\b[^>]*>(.*?)</td>").findAll(tr.groupValues[1]).map { it.groupValues[0] }.toList()
                out("TR$n cells=${cells.size} " + cells.joinToString(" || ") { c ->
                    val head = c.substringBefore('>')
                    val txt = Html.decode(Html.TAG.replace(Regex("(?is)<(?:rt|rp)\\b[^>]*>.*?</(?:rt|rp)>").replace(c, ""), " ")).replace(Regex("\\s+"), " ").trim()
                    "bg=${Regex("(?i)background(?:-color)?\\s*:").containsMatchIn(head)} strong=${"<strong" in c} br=${Regex("(?i)<br").findAll(c).count()} ${mask(txt.take(60))}"
                })
                if (++n >= 40) break
            }
        }
        val m = Namuwiki.parse(html, "chase")
        out("parse: pairs=${m.pairs.size} plain=${m.plain.size}")
    }

    private fun one(artist: String, title: String, doc: String) {
        val http = LyricsHttp.URL
        val search = http.get("https://lrclib.net/api/search?artist_name=" + URLEncoder.encode(artist, "UTF-8") + "&track_name=" + URLEncoder.encode(title, "UTF-8"),
            mapOf("User-Agent" to "SirenNext probe"), 10000)
        val a = JSONArray(search ?: "[]")
        var durMs = 0L; var album = ""
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optString("syncedLyrics").isNotEmpty()) { durMs = (o.optDouble("duration") * 1000).toLong(); album = o.optString("albumName"); break } }
        out("lrclib search: ${a.length()} results, duration ${durMs}ms")
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); out("  lrclib #$i ${o.optDouble("duration")}s synced=${o.optString("syncedLyrics").isNotEmpty()} track=${mask(o.optString("trackName"))} album=${mask(o.optString("albumName"))} lines=${o.optString("syncedLyrics").lines().size}") }
        val q = LyricsQuery(artist, title, album, durMs, "probe:$title")
        val pick = SyncPick.default(http, Executors.newFixedThreadPool(4))
        val namu = Namuwiki(http, null)
        val log = StringBuilder()
        val m = namu.document(doc, artist, log)
        log.lines().filter { it.isNotBlank() }.forEach { out("namu log: ${mask(it)}") }
        if (m == null) {
            // (the runner gets 403 from namu.wiki: the synced lyrics the app would lay a page on, as the stand-in asks)
            for (qq in listOf(q, q.copy(durationMs = 0))) {
                val base = pick.find(qq, true, null)
                out("--- the app's pick, asked length ${qq.durationMs}ms: ${base?.source} lines=${base?.lines?.size} synced=${base?.synced} length=${base?.srcDurationMs}")
                base?.lines?.forEachIndexed { i, l -> out("S$i ${l.startMs} ${mask(l.text)} tr=${!l.trans.isNullOrBlank()}") }
            }
        }
        if (m == null) { out("namuwiki: no article (or bot check); without the artist check: ${namu.document(doc, null)?.let { "pairs=${it.pairs.size} plain=${it.plain.size}" } ?: "none"}"); return }
        out("namuwiki: pairs=${m.pairs.size} plain=${m.plain.size}")
        m.pairs.forEachIndexed { i, p -> out("P$i ${mask(p.orig)} | ko=${mask(p.ko)} | pron=${p.pron != null}") }
        // (the user's phone showed "Namuwiki · LRCLIB": LRCLIB's lines first, then whatever the app picks)
        for ((qq, ids) in listOf(q to listOf("lrclib"), q to null, q.copy(durationMs = 0) to null)) {
            out("--- synced from ${ids ?: "the app's pick"}, asked length ${qq.durationMs}ms")
            val base = pick.find(qq, true, ids)
            if (base == null) { out("no synced lyrics"); continue }
            align(qq, base, m, namu)
        }
    }

    private fun align(q: LyricsQuery, base: Lyrics, m: Namuwiki.Match, namu: Namuwiki) {
        out("synced: ${base.source} lines=${base.lines.size} synced=${base.synced}")
        base.lines.forEachIndexed { i, l -> out("S$i ${l.startMs} ${mask(l.text)} tr=${!l.trans.isNullOrBlank()}") }
        Pairs.trace = { out("  $it") }
        val r = try { Pairs.retime(base, m.pairs, true) } finally { Pairs.trace = null }
        out("retime: ${if (r == null) "NULL" else "lines=${r.lines.size} translated=${r.lines.count { !it.trans.isNullOrBlank() }}"}")
        r?.lines?.forEachIndexed { i, l -> out("R$i ${l.startMs} ${mask(l.text)} tr=${!l.trans.isNullOrBlank()}") }
        val (ap, n) = Pairs.apply(base, m.pairs)
        out("apply: matched=$n of ${base.lines.size}")
        ap.lines.forEachIndexed { i, l -> out("A$i ${mask(l.text)} tr=${!l.trans.isNullOrBlank()}") }
        val laid = Pairs.lay(base.copy(lines = base.lines.map { it.copy(trans = null, pron = null) }), m.pairs, true)
        out("lay (the link's merge): ${if (laid == null) "NULL" else "lines=${laid.lines.size} synced=${laid.synced} translated=${laid.lines.count { !it.trans.isNullOrBlank() }} timed=${laid.lines.count { it.startMs >= 0 }}"}")
        laid?.lines?.forEachIndexed { i, l -> out("L$i ${l.startMs} ${mask(l.text)} tr=${!l.trans.isNullOrBlank()}") }
        val filled = NamuFill(namu).fill(q, base, true)
        out("NamuFill: ${filled?.source} lines=${filled?.lines?.size} translated=${filled?.lines?.count { !it.trans.isNullOrBlank() }}")
    }
}
