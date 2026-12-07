package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

/**
 * A lyrics GET: the body for HTTP 200, else null (tests give a fake). Only https. A request that got no answer (time out,
 * no connection) throws.
 */
fun interface LyricsHttp {
    fun get(url: String, headers: Map<String, String>, timeoutMs: Int): String?

    /**
     * The answer with its status (2.0.0 b68 L3: only a real "not there" is remembered). The default (a fake) says 200 with
     * a body, else 404; [URL] gives the server's own status.
     */
    fun answer(url: String, headers: Map<String, String>, timeoutMs: Int): HttpAnswer =
        get(url, headers, timeoutMs).let { HttpAnswer(if (it != null) 200 else 404, it) }

    companion object {
        /** Hosts whose cookies are kept (Bugs answers its first request with 429 and a cookie, old LyricsNet). */
        private val COOKIE_HOSTS = setOf("music.bugs.co.kr")
        private val cookies = java.util.concurrent.ConcurrentHashMap<String, String>()

        /** The app's own name as User-Agent (honest, as the old app), redirects followed within https. */
        val URL: LyricsHttp = object : LyricsHttp {
            override fun get(url: String, headers: Map<String, String>, timeoutMs: Int): String? = answer(url, headers, timeoutMs).body

            override fun answer(url: String, headers: Map<String, String>, timeoutMs: Int): HttpAnswer {
                require(url.startsWith("https://")) { "lyrics requests are https only" }
                val h = URL(url).openConnection() as HttpURLConnection
                val host = h.url.host
                try {
                    h.instanceFollowRedirects = true
                    h.connectTimeout = 4500
                    h.readTimeout = timeoutMs
                    h.setRequestProperty("User-Agent", "SirenNext/" + BuildConfig.VERSION_NAME + " (Android)")
                    headers.forEach { (k, v) -> h.setRequestProperty(k, v) }
                    if (host in COOKIE_HOSTS) cookies[host]?.let { h.setRequestProperty("Cookie", it) }
                    val code = h.responseCode
                    if (host in COOKIE_HOSTS) h.headerFields["Set-Cookie"]?.mapNotNull { it.substringBefore(';').takeIf { c -> '=' in c } }
                        ?.takeIf { it.isNotEmpty() }?.let { set ->
                            val all = LinkedHashMap<String, String>()
                            (cookies[host]?.split("; ").orEmpty() + set).forEach { c -> all[c.substringBefore('=')] = c }
                            cookies[host] = all.values.joinToString("; ")
                        }
                    if (!h.url.protocol.equals("https", true)) return HttpAnswer(-1, null)
                    return HttpAnswer(code, if (code != 200) null else h.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                } finally {
                    h.disconnect()
                }
            }
        }
    }
}

/** An HTTP answer: [code] the status (−1: not over https), [body] for 200 only. */
data class HttpAnswer(val code: Int, val body: String?) {
    /** The server said the thing is not there (404, 410), as opposed to failing to answer. */
    val notThere: Boolean get() = code == 404 || code == 410
}

/**
 * What a lyrics lookup knows of the track. [title] as the service names it; [clean] without "(feat. …)", "- Live …".
 * [key]: the song (its id), [alt]: its title in its own script when it is known ([LyricsTitle]); [isrc]: the recording's
 * ISRC when the caller has it at hand ([AppleTtml] also asks the app by [key]).
 */
data class LyricsQuery(val artist: String, val title: String, val album: String, val durationMs: Long, val key: String = "", val alt: String? = null,
                       val isrc: String? = null) {
    val primary: String get() = LyricsText.primaryArtist(artist)
    val clean: String get() = LyricsText.cleanTitle(title.trim())
}

/** A provider of synced lyrics. [wantKorean]: also its own Korean translation track when it has one. */
interface SyncProvider {
    val id: String
    val name: String
    fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics?
    /** What a search for [keyword] finds, as the provider orders it: the list lyrics are linked from by hand. */
    fun candidates(keyword: String, q: LyricsQuery? = null): List<LyricsCand> = emptyList()
    /** One candidate's lyrics. */
    fun load(c: LyricsCand, wantKorean: Boolean): Lyrics? = null
    /** [l], its answer for [q], is surely this recording's: nothing else is waited for (2.0.0 b68 Q2). */
    fun decisive(q: LyricsQuery, l: Lyrics): Boolean = false
}

/**
 * One candidate of a provider's search (old LyricsCandidate). [synced]: null when the search does not say; [extra]:
 * Kugou's access key; LRCLIB's lyrics come with its search answer ([syncedText], [plainText]).
 */
data class LyricsCand(
    val provider: String, val id: String, val title: String, val artist: String, val durationMs: Long, val synced: Boolean? = null,
    val extra: String = "", val syncedText: String? = null, val plainText: String? = null,
)

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
private fun names(a: JSONArray?): String = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it)?.optString("name") }.joinToString(" ")

/** lrclib.net: synced LRC (and dual-language LRC), lengths in seconds; within 4 s. */
class Lrclib(private val http: LyricsHttp) : SyncProvider {
    override val id = "lrclib"
    override val name = "LRCLIB"
    private val api = "https://lrclib.net/api/"

    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? {
        val dur = q.durationMs / 1000
        val base = "artist_name=" + enc(q.primary) + "&track_name=" + enc(q.title.trim())
        var plain: Lyrics? = null
        fun keep(r: Lyrics?): Lyrics? { if (r == null) return null; if (r.synced) return r; if (plain == null) plain = r; return null }
        exact(api + "get-cached?" + base + "&album_name=" + enc(q.album) + "&duration=" + dur, dur, 5000)?.let { keep(it)?.let { r -> return r } }
        search(base, q)?.let { keep(it)?.let { r -> return r } }
        if (q.clean != q.title.trim()) search("artist_name=" + enc(q.primary) + "&track_name=" + enc(q.clean), q)?.let { keep(it)?.let { r -> return r } }
        search("q=" + enc((q.primary + " " + q.clean).trim()), q)?.let { keep(it)?.let { r -> return r } }
        exact(api + "get?" + base + "&duration=" + dur, dur, 7000)?.let { keep(it)?.let { r -> return r } }
        return plain
    }

    private fun exact(url: String, dur: Long, timeout: Int): Lyrics? {
        val o = runCatching { http.get(url, emptyMap(), timeout)?.let { JSONObject(it) } }.getOrNull() ?: return null
        val d = o.optDouble("duration", dur.toDouble()).toLong()
        if (dur > 0 && kotlin.math.abs(d - dur) > 4) return null
        return LyricsText.parse(o.optString("syncedLyrics"), o.optString("plainLyrics"))?.copy(source = name, srcDurationMs = d * 1000)
    }

    private fun search(query: String, q: LyricsQuery): Lyrics? {
        val a = runCatching { http.get(api + "search?" + query, emptyMap(), 5500)?.let { JSONArray(it) } }.getOrNull() ?: return null
        val dur = q.durationMs / 1000
        val nTitle = LyricsText.norm(q.clean)
        val nArtist = LyricsText.norm(q.primary)
        var best: JSONObject? = null
        var bestScore = Long.MAX_VALUE
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val t = o.optString("trackName"); val ar = o.optString("artistName")
            if (LyricsText.versionMismatch(q.title, t)) continue
            val cd = o.optDouble("duration", 0.0).toLong()
            val d = kotlin.math.abs(cd - dur)
            if (LyricsText.unrelated(q.primary, q.clean, t, ar, dur > 0 && cd > 0 && d <= 4)) continue
            if (dur > 0 && d > 4) continue
            val synced = !o.isNull("syncedLyrics") && o.optString("syncedLyrics").isNotEmpty()
            val plain = !o.isNull("plainLyrics") && o.optString("plainLyrics").isNotEmpty()
            if (!synced && !plain) continue
            var score = d * 25 + if (synced) 0 else 200
            val nt = LyricsText.norm(LyricsText.cleanTitle(t))
            if (nTitle.isNotEmpty() && nTitle !in nt && nt !in nTitle) score += 120
            val na = LyricsText.norm(ar)
            if (nArtist.isNotEmpty() && nArtist !in na && na !in nArtist) score += 120
            if (score < bestScore) { bestScore = score; best = o }
        }
        val b = best ?: return null
        return LyricsText.parse(b.optString("syncedLyrics"), b.optString("plainLyrics"))
            ?.copy(source = name, srcDurationMs = b.optDouble("duration", 0.0).toLong() * 1000)
    }

    /** (old LyricsSearch.lrclib: by title and artist first when the keyword is the track's own, then as free text) */
    override fun candidates(keyword: String, q: LyricsQuery?): List<LyricsCand> {
        if (q != null) parse(runCatching { http.get(api + "search?track_name=" + enc(q.clean) + "&artist_name=" + enc(q.primary), emptyMap(), 5500) }.getOrNull())
            .takeIf { it.isNotEmpty() }?.let { return it }
        return parse(runCatching { http.get(api + "search?q=" + enc(keyword), emptyMap(), 5500) }.getOrNull())
    }

    override fun load(c: LyricsCand, wantKorean: Boolean): Lyrics? =
        LyricsText.parse(c.syncedText.orEmpty(), c.plainText.orEmpty())?.copy(source = name, srcDurationMs = c.durationMs)

    companion object {
        fun parse(body: String?): List<LyricsCand> {
            val a = runCatching { JSONArray(body ?: return emptyList()) }.getOrNull() ?: return emptyList()
            return (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                if (o.optBoolean("instrumental", false)) return@mapNotNull null
                val synced = if (o.isNull("syncedLyrics")) "" else o.optString("syncedLyrics")
                val plain = if (o.isNull("plainLyrics")) "" else o.optString("plainLyrics")
                if (synced.isEmpty() && plain.isEmpty()) return@mapNotNull null
                LyricsCand("lrclib", o.optString("id"), o.optString("trackName"), o.optString("artistName"),
                    Math.round(o.optDouble("duration", 0.0) * 1000.0), synced.isNotEmpty(), syncedText = synced, plainText = plain)
            }
        }
    }
}

/** A search hit of a provider that searches first and fetches by id. */
private data class Hit(val id: String, val title: String, val artists: String, val durationMs: Long, val extra: String = "")

/** The hit that is this track (old pick: closest length within 4.5 s, earlier hits first, title must match). */
private fun pick(hits: List<Hit>, q: LyricsQuery): Hit? {
    val nTitle = LyricsText.norm(q.clean)
    var best: Hit? = null
    var bestScore = Long.MAX_VALUE
    hits.forEachIndexed { i, h ->
        if (LyricsText.versionMismatch(q.title, h.title)) return@forEachIndexed
        val diff = if (q.durationMs > 0 && h.durationMs > 0) kotlin.math.abs(h.durationMs - q.durationMs) else 0
        if (LyricsText.unrelated(q.primary, q.clean, h.title, h.artists, q.durationMs > 0 && h.durationMs > 0 && diff <= 4500)) return@forEachIndexed
        if (q.durationMs > 0 && h.durationMs > 0 && diff > 4500) return@forEachIndexed
        var score = diff + i * 150L
        val nt = LyricsText.norm(LyricsText.cleanTitle(h.title))
        if (nTitle.isNotEmpty() && nTitle !in nt && nt !in nTitle) score += 3000
        if (score < bestScore) { bestScore = score; best = h }
    }
    return best
}

/** NetEase Cloud Music: word-synced YRC, else LRC; its Korean `tlyric` track; its romaji (`romalrc`) for Sing. */
class NetEase(private val http: LyricsHttp) : SyncProvider {
    override val id = "netease"
    override val name = "NetEase"

    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? {
        val kw = (q.primary + " " + q.clean).trim()
        if (kw.isEmpty()) return null
        val h = pick(search(kw) ?: return null, q) ?: return null
        return fetch(h, wantKorean)
    }

    // (the web search sometimes answers encrypted: then cloudsearch, as the old app)
    private fun search(kw: String): List<Hit>? = songs("https://music.163.com/api/search/get/web?s=" + enc(kw) + "&type=1&limit=10")
        ?: songs("https://music.163.com/api/cloudsearch/pc?s=" + enc(kw) + "&type=1&limit=10")

    override fun candidates(keyword: String, q: LyricsQuery?): List<LyricsCand> =
        search(keyword).orEmpty().map { LyricsCand(id, it.id, it.title, it.artists, it.durationMs) }

    override fun load(c: LyricsCand, wantKorean: Boolean): Lyrics? = fetch(Hit(c.id, c.title, c.artist, c.durationMs), wantKorean)

    private fun fetch(h: Hit, wantKorean: Boolean): Lyrics? {
        val lyr = runCatching { http.get("https://music.163.com/api/song/lyric?id=${h.id}&lv=1&yv=1&tv=1&rv=1", emptyMap(), 5500)?.let { JSONObject(it) } }.getOrNull() ?: return null
        var out = LyricsText.parseYrc(lyr.optJSONObject("yrc")?.optString("lyric"))
            ?: LyricsText.parse(lyr.optJSONObject("lrc")?.optString("lyric"), "") ?: return null
        out = out.copy(source = name, srcDurationMs = h.durationMs)
        if (wantKorean) {
            val t = lyr.optJSONObject("tlyric")?.optString("lyric").orEmpty()
            if (LyricsText.hasHangul(t)) LyricsText.parse(t, "")?.takeIf { it.synced }?.let { out = LyricsText.mergeTranslation(out, it) }
        }
        LyricsText.parse(lyr.optJSONObject("romalrc")?.optString("lyric"), "")?.takeIf { it.synced }?.let { out = Romaji.fill(out, it) }
        return out
    }

    private fun songs(url: String): List<Hit>? {
        val o = runCatching { http.get(url, emptyMap(), 5500)?.let { JSONObject(it) } }.getOrNull() ?: return null
        val a = o.optJSONObject("result")?.optJSONArray("songs") ?: return null
        return (0 until a.length()).mapNotNull { i ->
            val s = a.optJSONObject(i) ?: return@mapNotNull null
            val id = s.optLong("id", -1).takeIf { it > 0 } ?: return@mapNotNull null
            Hit(id.toString(), s.optString("name"), names(s.optJSONArray("artists") ?: s.optJSONArray("ar")),
                if (s.has("duration")) s.optLong("duration") else s.optLong("dt"))
        }
    }
}

/** QQ Music: LRC and its Korean `trans` track (base64). */
class QqMusic(private val http: LyricsHttp) : SyncProvider {
    override val id = "qq"
    override val name = "QQ Music"

    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? {
        val kw = (q.primary + " " + q.clean).trim()
        if (kw.isEmpty()) return null
        val h = pick(search(kw) ?: return null, q) ?: return null
        return fetch(h, wantKorean)
    }

    private fun search(kw: String): List<Hit>? {
        val s = runCatching { http.get("https://c.y.qq.com/soso/fcgi-bin/client_search_cp?w=" + enc(kw) + "&p=1&n=8&format=json", emptyMap(), 5500)?.let { JSONObject(it) } }.getOrNull()
        val list = s?.optJSONObject("data")?.optJSONObject("song")?.optJSONArray("list") ?: return null
        return (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            Hit(o.optString("songmid").ifEmpty { return@mapNotNull null }, o.optString("songname"), names(o.optJSONArray("singer")), o.optLong("interval") * 1000)
        }
    }

    override fun candidates(keyword: String, q: LyricsQuery?): List<LyricsCand> =
        search(keyword).orEmpty().map { LyricsCand(id, it.id, it.title, it.artists, it.durationMs) }

    override fun load(c: LyricsCand, wantKorean: Boolean): Lyrics? = fetch(Hit(c.id, c.title, c.artist, c.durationMs), wantKorean)

    private fun fetch(h: Hit, wantKorean: Boolean): Lyrics? {
        val lyr = runCatching {
            http.get("https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=" + enc(h.id) + "&format=json&nobase64=0",
                mapOf("Referer" to "https://y.qq.com/"), 5500)?.let { JSONObject(it) }
        }.getOrNull() ?: return null
        var out = LyricsText.parse(b64(lyr.optString("lyric")), "")?.copy(source = name, srcDurationMs = h.durationMs) ?: return null
        if (wantKorean) {
            val t = b64(lyr.optString("trans"))
            if (LyricsText.hasHangul(t)) LyricsText.parse(t, "")?.takeIf { it.synced }?.let { out = LyricsText.mergeTranslation(out, it) }
        }
        return out
    }
}

/** Kugou: LRC by search candidate (id + access key), strict length check. */
class Kugou(private val http: LyricsHttp) : SyncProvider {
    override val id = "kugou"
    override val name = "Kugou"

    override fun lookup(q: LyricsQuery, wantKorean: Boolean): Lyrics? {
        val kw = (if (q.primary.isEmpty()) q.clean else q.primary + "-" + q.clean).trim()
        if (kw.isEmpty()) return null
        val hits = search(kw, q.durationMs) ?: return null
        // (Kugou's hits carry no reliable title: the closest length among related ones)
        val h = hits.filter {
            val diff = if (q.durationMs > 0 && it.durationMs > 0) kotlin.math.abs(it.durationMs - q.durationMs) else 0
            !LyricsText.unrelated(q.primary, q.clean, it.title, it.artists, q.durationMs > 0 && it.durationMs > 0 && diff <= 4500) && diff <= 4500
        }.minByOrNull { if (q.durationMs > 0 && it.durationMs > 0) kotlin.math.abs(it.durationMs - q.durationMs) else 0 } ?: return null
        return fetch(h)
    }

    private fun search(kw: String, durationMs: Long): List<Hit>? {
        val s = runCatching {
            http.get("https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=" + enc(kw) + (if (durationMs > 0) "&duration=$durationMs" else ""), emptyMap(), 5500)
                ?.let { JSONObject(it) }
        }.getOrNull()
        val c = s?.optJSONArray("candidates") ?: return null
        return (0 until c.length()).mapNotNull { i ->
            val o = c.optJSONObject(i) ?: return@mapNotNull null
            Hit(o.optString("id"), o.optString("song").trim(), o.optString("singer").trim(), o.optLong("duration"), o.optString("accesskey"))
        }.filter { it.id.isNotEmpty() && it.extra.isNotEmpty() }
    }

    // (old kugouParse: candidates without a title are left out of the list shown to the user)
    override fun candidates(keyword: String, q: LyricsQuery?): List<LyricsCand> =
        search(keyword, 0).orEmpty().filter { it.title.isNotEmpty() }.map { LyricsCand(id, it.id, it.title, it.artists, it.durationMs, extra = it.extra) }

    override fun load(c: LyricsCand, wantKorean: Boolean): Lyrics? = fetch(Hit(c.id, c.title, c.artist, c.durationMs, c.extra))

    private fun fetch(h: Hit): Lyrics? {
        val dl = runCatching {
            http.get("https://lyrics.kugou.com/download?ver=1&client=pc&id=" + enc(h.id) + "&accesskey=" + enc(h.extra) + "&fmt=lrc&charset=utf8", emptyMap(), 5500)
                ?.let { JSONObject(it) }
        }.getOrNull() ?: return null
        return LyricsText.parse(b64(dl.optString("content")), "")?.copy(source = name, srcDurationMs = h.durationMs)
    }
}

private fun b64(s: String): String = if (s.isEmpty()) "" else runCatching { String(Base64.getMimeDecoder().decode(s), Charsets.UTF_8) }.getOrDefault("")
