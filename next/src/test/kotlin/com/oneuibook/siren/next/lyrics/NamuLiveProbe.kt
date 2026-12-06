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
        for ((title, doc) in listOf("花占い" to "花占い", "CHAINSAW BLOOD" to "CHAINSAW BLOOD")) {
            out("===== $title")
            runCatching { one("Vaundy", title, doc) }.onFailure { out("error: ${it.javaClass.simpleName}: ${it.message?.let(::mask)}") }
        }
    }

    private fun one(artist: String, title: String, doc: String) {
        val http = LyricsHttp.URL
        val search = http.get("https://lrclib.net/api/search?artist_name=" + URLEncoder.encode(artist, "UTF-8") + "&track_name=" + URLEncoder.encode(title, "UTF-8"),
            mapOf("User-Agent" to "SirenNext probe"), 10000)
        val a = JSONArray(search ?: "[]")
        var durMs = 0L; var album = ""
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optString("syncedLyrics").isNotEmpty()) { durMs = (o.optDouble("duration") * 1000).toLong(); album = o.optString("albumName"); break } }
        out("lrclib search: ${a.length()} results, duration ${durMs}ms")
        val q = LyricsQuery(artist, title, album, durMs, "probe:$title")
        val pick = SyncPick.default(http, Executors.newFixedThreadPool(4))
        val namu = Namuwiki(http, null)
        val log = StringBuilder()
        val m = namu.document(doc, artist, log)
        log.lines().filter { it.isNotBlank() }.forEach { out("namu log: ${mask(it)}") }
        if (m == null) { out("namuwiki: no article (or bot check)"); return }
        out("namuwiki: pairs=${m.pairs.size} plain=${m.plain.size}")
        m.pairs.forEachIndexed { i, p -> out("P$i ${mask(p.orig)} | ko=${mask(p.ko)} | pron=${p.pron != null}") }
        // (the user's phone showed "Namuwiki · LRCLIB": LRCLIB's lines first, then whatever the app picks)
        for (ids in listOf(listOf("lrclib"), null)) {
            out("--- synced from ${ids ?: "the app's pick"}")
            val base = pick.find(q, true, ids)
            if (base == null) { out("no synced lyrics"); continue }
            align(q, base, m, namu)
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
        val filled = NamuFill(namu).fill(q, base, true)
        out("NamuFill: ${filled?.source} lines=${filled?.lines?.size} translated=${filled?.lines?.count { !it.trans.isNullOrBlank() }}")
    }
}
