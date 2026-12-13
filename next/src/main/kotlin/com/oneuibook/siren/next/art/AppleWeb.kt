package com.oneuibook.siren.next.art

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

/**
 * b97 (user 12-12 "bitchord 구현법을 참고해 걍 안되는건 전부", "움직이는 커버는 그냥 아직도 작동을 처 안해", and "항상"
 * to the card on Apple's web player token): Apple's catalog API with the anonymous token Apple's own web player
 * (music.apple.com) carries in its script, the way BitChord gets moving covers. Written here from that description; no
 * BitChord code is copied.
 *
 *  - The token: music.apple.com/{cc}/browse → its /assets/…js scripts (index first) → the JWT whose issuer is
 *    "AMPWebPlay". Kept in memory only (never written, never logged; the self test says only whether one was read and
 *    when it ends). A 401/403 drops it and reads it again once; a failed read waits [BACKOFF_MS].
 *  - The token goes to [API_HOST] only, over https, with Apple's web origin, as the web player sends it.
 *  - What is asked: the album search, an album with `extend=editorialVideo` (its moving covers and editor's notes), an
 *    artist with `extend=editorialVideo` (the moving photo of the artist page's head). Nothing is played or kept here.
 *
 * Blocking, off the main thread. [net] is the network seam (tests).
 */
object AppleWeb {
    const val API_HOST = "amp-api.music.apple.com"
    const val WEB_HOST = "music.apple.com"
    const val ISSUER = "AMPWebPlay"
    const val MAX_HTML = 3 * 1024 * 1024
    const val MAX_JS = 12 * 1024 * 1024
    const val MAX_JSON = 2 * 1024 * 1024
    const val BACKOFF_MS = 30L * 60 * 1000
    const val ALBUM_MS = 10L * 60 * 1000
    /** Scripts read at most when looking for the token. */
    const val MAX_SCRIPTS = 4
    /** Redirects followed within the web player's host for one page. */
    const val MAX_HOPS = 2
    private const val UA = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    fun interface Net { fun get(url: String, max: Int, headers: Map<String, String>): AppleMotion.Got? }
    @Volatile var net: Net = Net(::download)
    @Volatile var clock: () -> Long = System::currentTimeMillis

    private class Token(val jwt: String, val exp: Long)
    private var token: Token? = null
    private var failedAt = 0L
    /** Why the last token read failed (the self test), or null. */
    @Volatile var lastFault: String? = null
        private set

    private val lock = Any()

    /** Forget the token and the wait (tests; Settings' clear). */
    fun reset() { synchronized(lock) { token = null; failedAt = 0L; lastFault = null }; synchronized(albums) { albums.clear() } }

    // ---- hosts ----

    private fun host(url: String): String? = runCatching {
        val u = URI(url)
        if (u.scheme != "https" || u.rawUserInfo != null || u.port != -1) null else u.host?.lowercase()
    }.getOrNull()

    fun apiAllowed(url: String) = host(url) == API_HOST
    fun webAllowed(url: String) = host(url) == WEB_HOST

    // ---- the token ----

    private val SCRIPT = Regex("<script[^>]*\\bsrc=\"(/assets/[^\"]+\\.js)\"")
    private val JWT = Regex("eyJ[A-Za-z0-9_-]{8,}\\.eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{16,}")

    /** A JWT's payload as JSON, or null. */
    fun payload(jwt: String): JSONObject? = runCatching {
        val p = jwt.split('.')[1]
        JSONObject(String(Base64.getUrlDecoder().decode(p.padEnd((p.length + 3) / 4 * 4, '=')), Charsets.UTF_8))
    }.getOrNull()

    /** The web player's token in a script's text: issuer [ISSUER], not past its end ([now] ms); its end in ms. */
    fun tokenIn(js: String, now: Long): Pair<String, Long>? {
        for (m in JWT.findAll(js)) {
            val p = payload(m.value) ?: continue
            if (p.optString("iss") != ISSUER) continue
            val exp = p.optLong("exp", 0L) * 1000L
            if (exp != 0L && exp <= now) continue
            return m.value to (if (exp == 0L) now + 3600_000L else exp)
        }
        return null
    }

    /** The scripts a web page loads from /assets, the "index" ones first. */
    fun scripts(html: String): List<String> = SCRIPT.findAll(html).map { it.groupValues[1] }.distinct()
        .sortedBy { if (it.substringAfterLast('/').startsWith("index")) 0 else 1 }.toList()

    /**
     * A page or script of the web player's as text. 2.8.2 (self test 12-13: "browse page: HTTP 301", so no token and
     * no moving cover by this way): a redirect is followed while it stays on [WEB_HOST], twice at most.
     */
    private fun text(url: String, max: Int): Pair<String?, String> {
        var at = url
        var g = runCatching { net.get(at, max, mapOf("User-Agent" to UA)) }.getOrNull() ?: return null to "no answer"
        var hops = 0
        while (g.code in 300..399 && hops < MAX_HOPS) {
            val next = g.location?.let { l -> runCatching { URI(at).resolve(l).toString() }.getOrNull() }
            if (next == null || !webAllowed(next)) return null to "HTTP ${g.code} to another host"
            at = next
            hops++
            g = runCatching { net.get(at, max, mapOf("User-Agent" to UA)) }.getOrNull() ?: return null to "no answer"
        }
        if (g.tooBig) return null to "too big"
        if (g.code != 200 || g.body == null) return null to "HTTP ${g.code}"
        return String(g.body, Charsets.UTF_8) to ""
    }

    private fun read(cc: String): String? {
        val (html, why) = text("https://$WEB_HOST/$cc/browse", MAX_HTML)
        if (html == null) { lastFault = "browse page: $why"; return null }
        val srcs = scripts(html)
        if (srcs.isEmpty()) { lastFault = "no script on the browse page"; return null }
        for (src in srcs.take(MAX_SCRIPTS)) {
            val (js, _) = text("https://$WEB_HOST$src", MAX_JS)
            val t = js?.let { tokenIn(it, clock()) } ?: continue
            synchronized(lock) { token = Token(t.first, t.second); lastFault = null }
            return t.first
        }
        lastFault = "no token in ${minOf(srcs.size, MAX_SCRIPTS)} scripts"
        return null
    }

    /** The token, read when there is none or it is about to end; null while a failed read waits. */
    fun token(cc: String = "us", fresh: Boolean = false): String? {
        synchronized(lock) {
            val now = clock()
            if (fresh) token = null
            token?.takeIf { it.exp - now > 60_000L }?.let { return it.jwt }
            if (failedAt != 0L && now - failedAt < BACKOFF_MS) return null
        }
        val t = runCatching { read(AppleMotion.cc(cc)) }.getOrNull()
        synchronized(lock) { failedAt = if (t == null) clock() else 0L }
        return t
    }

    /** The self test: whether a token is held, and for how long more (never the token). */
    fun state(): String = synchronized(lock) {
        val t = token
        when {
            t != null -> "token read, ends in ${((t.exp - clock()) / 60_000L).coerceAtLeast(0)} min"
            failedAt != 0L -> "no token (" + (lastFault ?: "fault") + ")"
            else -> "no token asked yet"
        }
    }

    // ---- the catalog ----

    /** An answer: the JSON, or null with why and whether it is worth asking again. */
    class Answer(val json: JSONObject?, val why: String = "", val retry: Boolean = false)

    /** GET [path] (from /v1/…) of the catalog with the token; a 401/403 reads the token again once. */
    fun api(path: String, cc: String): Answer {
        val url = "https://$API_HOST$path"
        if (!apiAllowed(url)) return Answer(null, "host")
        // (2.8.2: no token is a fault of the way there, not "no such album": asked again later, never written down as none.
        // b105's self test: the web player's page had moved, no token was read, and albums were written down as none for a week)
        var jwt = token(cc) ?: return Answer(null, "token: " + (lastFault ?: "waiting"), true)
        for (i in 0..1) {
            val g = runCatching {
                net.get(url, MAX_JSON, mapOf("Authorization" to "Bearer $jwt", "Origin" to "https://$WEB_HOST",
                    "Referer" to "https://$WEB_HOST/", "User-Agent" to UA, "Accept" to "application/json"))
            }.getOrNull() ?: return Answer(null, "api: no answer", true)
            if ((g.code == 401 || g.code == 403) && i == 0) { jwt = token(cc, fresh = true) ?: return Answer(null, "token: " + (lastFault ?: "refused"), true); continue }
            if (g.code == 404) return Answer(null, "api HTTP 404")
            if (g.code != 200 || g.body == null) return Answer(null, "api HTTP ${g.code}", g.code >= 500 || g.code == 429)
            val o = runCatching { JSONObject(String(g.body, Charsets.UTF_8)) }.getOrNull() ?: return Answer(null, "api: not JSON")
            return Answer(o)
        }
        return Answer(null, "api: refused")
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** The catalog's album search: the same artist ([AppleMotion.sameArtist]) and the same whole name. (id, why, retry) */
    fun searchAlbum(artist: String, album: String, country: String): Triple<String, String, Boolean> {
        val cc = AppleMotion.cc(country)
        val name = AppleMotion.norm(album)
        if (AppleMotion.norm(artist).isEmpty() || name.isEmpty()) return Triple("", "no artist or album name", false)
        var seen = 0
        for (term in AppleMotion.searchTerms(artist, album)) {
            val a = api("/v1/catalog/$cc/search?term=${enc(term)}&types=albums&limit=25", cc)
            val data = a.json?.optJSONObject("results")?.optJSONObject("albums")?.optJSONArray("data")
            if (a.json == null) return Triple("", a.why, a.retry)
            if (data == null) continue
            seen += data.length()
            pickAlbum(data, artist, name)?.let { return Triple(it, "", false) }
        }
        return Triple("", "web: no album with the same artist and name ($seen results)", false)
    }

    /** The catalog search's album with the same artist and whole name, or null. */
    fun pickAlbum(data: JSONArray, artist: String, name: String): String? {
        for (i in 0 until data.length()) {
            val r = data.optJSONObject(i) ?: continue
            val at = r.optJSONObject("attributes") ?: continue
            if (AppleMotion.sameArtist(at.optString("artistName"), artist) && AppleMotion.norm(at.optString("name")) == name)
                return r.optString("id").takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } }
        }
        return null
    }

    /** An album as the catalog gives it: its moving covers (key under editorialVideo, HLS address) and its notes. */
    class Album(val motions: List<AppleMotion.Motion>, val notes: AppleMotion.Notes?)

    /** The moving videos under an `editorialVideo` object: each child's `video`, Apple's video hosts only. */
    fun motionsOf(ev: JSONObject?): List<AppleMotion.Motion> {
        if (ev == null) return emptyList()
        val out = ArrayList<AppleMotion.Motion>()
        for (k in ev.keys()) {
            val url = ev.optJSONObject(k)?.optString("video").orEmpty()
            if (url.contains(".m3u8") && AppleMotion.videoAllowed(url)) out.add(AppleMotion.Motion(k, url))
        }
        return out
    }

    private fun notesOf(o: JSONObject?): AppleMotion.Notes? {
        if (o == null) return null
        val full = AppleMotion.plain(o.optString("standard"))
        val short = AppleMotion.plain(o.optString("short"))
        if (full.isEmpty() && short.isEmpty()) return null
        return AppleMotion.Notes(if (full.isEmpty()) "" else short, full.ifEmpty { short }, "web editorialNotes")
    }

    private val albums = LinkedHashMap<String, Pair<Long, Album>>()

    /**
     * Album [id] with its moving covers and notes in [lang] ("ko", "ja", else English); null with why and retry. One
     * answer kept in memory for [ALBUM_MS] (the album page's cover and notes ask for the same album together).
     */
    fun album(id: String, country: String, lang: String = "en"): Triple<Album?, String, Boolean> {
        if (id.isEmpty() || !id.all { it.isDigit() }) return Triple(null, "no album id", false)
        val cc = AppleMotion.cc(country)
        val key = "$cc/$id/${AppleMotion.pageLang(lang)}"
        synchronized(albums) { albums[key]?.takeIf { clock() - it.first < ALBUM_MS }?.let { return Triple(it.second, "", false) } }
        val got = albumAsked(id, cc, lang)
        got.first?.let { al -> synchronized(albums) { albums[key] = clock() to al; while (albums.size > 16) albums.remove(albums.keys.first()) } }
        return got
    }

    private fun albumAsked(id: String, cc: String, lang: String): Triple<Album?, String, Boolean> {
        val a = api("/v1/catalog/$cc/albums/$id?extend=editorialVideo&l=${enc(AppleMotion.pageLang(lang))}", cc)
        val at = a.json?.optJSONArray("data")?.optJSONObject(0)?.optJSONObject("attributes")
            ?: return Triple(null, if (a.json == null) a.why else "web: no album data", a.retry)
        return Triple(Album(motionsOf(at.optJSONObject("editorialVideo")), notesOf(at.optJSONObject("editorialNotes"))), "", false)
    }

    /** Album [id]'s square moving cover (motionDetailSquare / motionSquareVideo1x1): master playlist, why, retry. */
    fun albumSquare(id: String, country: String, lang: String = "en"): Triple<String?, String, Boolean> {
        val (al, why, retry) = album(id, country, lang)
        if (al == null) return Triple(null, why, retry)
        val sq = AppleMotion.square(al.motions) ?: return Triple(null, if (al.motions.isEmpty()) "web: no editorialVideo" else "web: no square one", false)
        return Triple(sq.url, "", false)
    }

    /** Artist [id]'s moving photo: (address, width over height, the keys seen) as [com.oneuibook.siren.next.browse.ArtistArt.pickMotion]. */
    fun artistMotion(id: String, country: String): Triple<String, Float, List<String>>? {
        if (id.isEmpty() || !id.all { it.isDigit() }) return null
        val cc = AppleMotion.cc(country)
        val at = api("/v1/catalog/$cc/artists/$id?extend=editorialVideo", cc).json
            ?.optJSONArray("data")?.optJSONObject(0)?.optJSONObject("attributes") ?: return null
        val ev = at.optJSONObject("editorialVideo") ?: return Triple("", 1f, listOf("editorialVideo=none"))
        return com.oneuibook.siren.next.browse.ArtistArt.pickMotion(JSONObject().put("editorialVideo", ev))
    }

    private fun download(url: String, max: Int, headers: Map<String, String>): AppleMotion.Got? = runCatching {
        // (the token only ever to the API host; the web player's page and scripts from its own host)
        val api = apiAllowed(url)
        if (!api && !webAllowed(url)) return null
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 8000
            c.readTimeout = 20000
            for ((k, v) in headers) if (k != "Authorization" || api) c.setRequestProperty(k, v)
            val code = c.responseCode
            if (code != 200) return AppleMotion.Got(code, null, c.getHeaderField("Location"))
            if (c.contentLengthLong > max) return AppleMotion.Got(code, null, tooBig = true)
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(32 * 1024)
            c.inputStream.use { s ->
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > max) return AppleMotion.Got(code, null, tooBig = true)
                }
            }
            AppleMotion.Got(code, out.toByteArray())
        } finally { c.disconnect() }
    }.getOrNull()
}
