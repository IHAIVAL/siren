package com.oneuibook.siren.next.browse

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

/**
 * An artist's photo, logo and page colours from Apple Music's PUBLIC artist page (docs/ARTIST_PAGE_PLAN.md §2, user 12-07
 * "그럼 오프라인 데이터 포함 개시"): no sign-in, no token; the iTunes search finds the candidates (L1), one whose songs
 * share a title with the artist's songs on Spotify is taken (L2, a same-named other artist is turned away), its web
 * page's server data gives the header (L3). Only these hosts are asked, over https, with size limits (L4); what is sent
 * is the artist's name and Apple's artist id, with one fixed browser User-Agent (L5).
 *
 * Blocking, off the main thread. [net] is the network seam (tests answer from saved pages).
 */
object ArtistArt {
    /** Hosts the JSON and HTML come from. */
    val PAGE_HOSTS = setOf("itunes.apple.com", "music.apple.com")
    /** Hosts the pictures come from (is1-ssl … is5-ssl.mzstatic.com). */
    private val PIC_HOST = Regex("^is[1-5]-ssl\\.mzstatic\\.com$")
    const val MAX_HTML = 3 * 1024 * 1024
    const val MAX_JSON = 1024 * 1024
    const val MAX_PIC = 4 * 1024 * 1024
    const val HERO_W = 1280
    /** The round photo's width: enough for the widest circle the head draws (280dp at 3x). */
    const val ROUND_W = 840
    const val LOGO_W = 840
    /** (2.0.0 b68 item 17 R4) Widest the round head draws ([ArtistLook.ROUND_MAX]) and the logo ([LOGO_MAX_DP]), in dp. */
    const val ROUND_MAX_DP = 280
    const val LOGO_MAX_DP = 420

    /**
     * (R4) The widths asked of Apple's picture host. The defaults are what was always asked. [of] fits the round photo
     * and the logo to what this screen draws at most (never more than the defaults); the wide photo stays [HERO_W]: the
     * head cuts it to its own height, wider than the page (a 16:9 photo under a phone's 1.15 × width head is drawn about
     * 2200 px wide), so a smaller one would only be blurrier.
     */
    data class Px(val hero: Int = HERO_W, val round: Int = ROUND_W, val logo: Int = LOGO_W) {
        companion object {
            fun of(density: Float): Px = Px(HERO_W,
                minOf(ROUND_W, Math.ceil(ROUND_MAX_DP * density.toDouble()).toInt()).coerceAtLeast(1),
                minOf(LOGO_W, Math.ceil(LOGO_MAX_DP * density.toDouble()).toInt()).coerceAtLeast(1))
        }
    }

    const val UA = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    /** One answer: its HTTP code, its body (null: none, or over the limit), where it moves to (a redirect). */
    class Got(val code: Int, val body: ByteArray?, val location: String? = null, val tooBig: Boolean = false)

    fun interface Net { fun get(url: String, max: Int): Got? }

    @Volatile var net: Net = Net(::download)

    /** (2.0.0 b68 item 17 R3) Steps of one look-up asked side by side (the artist's songs and its page; photo and logo). */
    private val pool: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newCachedThreadPool { r ->
        Thread(r, "artist-art").apply { isDaemon = true }
    }

    /** [f] started on its own thread (R3); its answer is the future's. */
    fun <T> async(f: () -> T): java.util.concurrent.Future<T> = pool.submit(java.util.concurrent.Callable { f() })

    /** A future's answer, null when it failed or was cancelled. */
    fun <T> java.util.concurrent.Future<T>.answer(): T? = runCatching { get() }.getOrNull()

    /**
     * (2.0.0 b68 item 17 R6) How long a look-up's steps took, for the self-test: "step N ms" for a step timed, "step at
     * N ms" for a moment counted from the start. Steps run side by side may end in any order.
     */
    class Times {
        private val t0 = System.nanoTime()
        private val parts = java.util.Collections.synchronizedList(ArrayList<String>())
        private fun ms(from: Long) = (System.nanoTime() - from) / 1_000_000
        fun <T> time(step: String, f: () -> T): T { val s = System.nanoTime(); try { return f() } finally { parts += "$step ${ms(s)} ms" } }
        fun mark(step: String) { parts += "$step at ${ms(t0)} ms" }
        fun line(): String = synchronized(parts) { parts.joinToString(", ") }
    }

    /** A picture's address and size. */
    data class Pic(val url: String, val w: Int, val h: Int)

    /**
     * What Apple's page gives (colours as 0xAARRGGBB, 0 when it gave none): the photo, the logo (null: the artist has
     * none, most do not), the page colours and the moving photo's HLS address (empty: none). [wide]: which of the two
     * head shapes the artist has (see [parsePage]) — true, the photo goes across the page; false, [hero] is the square
     * cut for a round photo.
     */
    data class Found(
        val appleId: String, val page: String, val hero: Pic?, val logo: Pic?,
        val bg: Int, val text1: Int, val key: Int, val motion: String, val wide: Boolean = true,
        /** The moving photo's width over its height (1: square), from its key's "16x9"-like name. */
        val motionAspect: Float = 1f,
        /** The head's video keys as the page has them ("videoArtwork.motionArtistSquare1x1", "wideVideoArtwork=null"), for the self-test line. */
        val videoKeys: List<String> = emptyList(),
    )

    /** How a look-up went (the self-test's `artist art:` line): what was found, or at which step it stopped and why. */
    data class Outcome(val found: Found?, val stage: String, val code: Int = 0, val host: String = "", val note: String = "") {
        /** True when Apple answered and none of its artists is this one (asked again after 14 days); false: it could not tell. */
        val none get() = found == null && stage == "match"
        fun line(): String = if (found != null) "found ${found.appleId} " + (if (found.wide) "wide" else "circle") +
            (if (found.logo != null) " with logo" else " no logo") + (if (found.motion.isNotEmpty()) ", motion" else ", no motion") +
            (if (found.videoKeys.isNotEmpty()) " (video: " + found.videoKeys.take(6).joinToString(", ") + ")" else "")
            else "$stage" + (if (code != 0) " HTTP $code" else "") + (if (host.isNotEmpty()) " $host" else "") + (if (note.isNotEmpty()) ": $note" else "")
    }

    // ---- L4: hosts ----

    private fun host(url: String): String? = runCatching {
        val u = URI(url)
        if (u.scheme != "https" || u.rawUserInfo != null || u.port != -1) null else u.host?.lowercase()
    }.getOrNull()

    /** True for an address of Apple's pages or search (https, no other port, no user). */
    fun pageAllowed(url: String): Boolean = host(url) in PAGE_HOSTS

    /** True for an address of Apple's pictures. */
    fun picAllowed(url: String): Boolean = host(url)?.let { PIC_HOST.matches(it) } == true

    // ---- L2: names and titles ----

    /** A name as compared: NFKC, lower case, letters and digits only. */
    fun norm(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase().filter { it.isLetterOrDigit() }

    private val BRACKETS = Regex("[(\\[（【「].*?[)\\]）】」]")
    private val FEAT = Regex("(?i)\\s+(feat\\.?|ft\\.|featuring|with)\\s.*$")

    /** A song or record title as compared: without what is in brackets, after "feat." or " - " (an edition), then [norm]. */
    fun title(s: String): String = norm(FEAT.replace(BRACKETS.replace(s, " ").substringBefore(" - "), ""))

    /** The candidates of an iTunes search answer: (artist id, name, page address). */
    fun candidates(json: JSONObject): List<Triple<String, String, String>> {
        val a = json.optJSONArray("results") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optLong("artistId", 0L).takeIf { it > 0 } ?: return@mapNotNull null
            Triple(id.toString(), o.optString("artistName"), o.optString("artistLinkUrl"))
        }
    }

    /** The titles of the songs and records an iTunes look-up answer lists, as compared. */
    fun titles(json: JSONObject): Set<String> {
        val a = json.optJSONArray("results") ?: return emptySet()
        val out = HashSet<String>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            if (o.optString("wrapperType") == "artist") continue
            o.optString("trackName").takeIf { it.isNotEmpty() }?.let { out += title(it) }
            o.optString("collectionName").takeIf { it.isNotEmpty() }?.let { out += title(it) }
        }
        out.remove("")
        return out
    }

    // ---- L3: the page ----

    private val SERVER_DATA = Regex("<script[^>]*\\bid=\"serialized-server-data\"[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL)

    /** The first object (depth first) that has [key], anywhere in [v]. */
    private fun withKey(v: Any?, key: String, depth: Int = 0): JSONObject? {
        if (depth > 40) return null
        when (v) {
            is JSONObject -> {
                if (v.has(key)) return v
                for (k in v.keys()) withKey(v.opt(k), key, depth + 1)?.let { return it }
            }
            is JSONArray -> for (i in 0 until v.length()) withKey(v.opt(i), key, depth + 1)?.let { return it }
        }
        return null
    }

    private fun dict(o: JSONObject?): JSONObject? = o?.optJSONObject("dictionary") ?: o?.takeIf { it.has("url") }

    /** "1b1b1b" / "#1B1B1B" → 0xFF1B1B1B; 0 when it is not a colour. */
    fun colour(v: Any?): Int {
        val s = (v as? String)?.trim()?.removePrefix("#") ?: return 0
        if (s.length != 6) return 0
        return s.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() } ?: 0
    }

    /**
     * The template's {w}x{h}{c}.{f} filled: [w] wide, [crop] Apple's crop code ("bb" the picture on its own background,
     * as the page's photo and the logo want it; "cc" a centred square cut, what the round photo wants), the height kept
     * to the picture's own shape unless [square].
     */
    fun picUrl(template: String, srcW: Int, srcH: Int, w: Int, format: String, crop: String = "bb", square: Boolean = false): String {
        val ww = if (srcW in 1 until w) srcW else w
        val hh = if (square) ww else if (srcW > 0 && srcH > 0) Math.round(ww.toDouble() * srcH / srcW).toInt() else ww
        return template.replace("{w}", ww.toString()).replace("{h}", hh.toString()).replace("{c}", crop).replace("{f}", format)
    }

    private fun pic(d: JSONObject?, w: Int, format: String, crop: String = "bb", square: Boolean = false): Pic? {
        val t = d?.optString("url").orEmpty()
        if (t.isEmpty()) return null
        val sw = d!!.optInt("width"); val sh = d.optInt("height")
        val url = picUrl(t, sw, sh, w, format, crop, square)
        if (!picAllowed(url)) return null
        val ww = if (sw in 1 until w) sw else w
        return Pic(url, ww, if (square) ww else if (sw > 0 && sh > 0) Math.round(ww.toDouble() * sh / sw).toInt() else ww)
    }

    /**
     * The header of an Apple artist page's HTML; null when the page has no server data or no artist header in it.
     *
     * The head comes in two shapes, and the page says which by what it has rather than by a name: an artist with a
     * landscape photo has `wideArtwork` (or `wideVideoArtwork`), and that photo goes across the page. Where both are
     * null the only photo is the square file made for a round avatar, and drawing it across the page shows the mosaic
     * band it is padded with — so the round shape is drawn instead, its picture taken from `circleArtwork` (else
     * `artwork`) with a square `cc` cut. The colours, the logo and the moving photo are read the same way for both;
     * the moving photo is only ever drawn on the wide shape.
     */
    fun parsePage(html: String, appleId: String, page: String, px: Px = Px()): Found? {
        val raw = SERVER_DATA.find(html)?.groupValues?.get(1)?.trim() ?: return null
        val root: Any = runCatching { if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw) }.getOrNull() ?: return null
        val head = withKey(root, "artistLogo") ?: return null
        // (isNull is true for a key that is not there as well as for one that is null)
        val wide = !head.isNull("wideArtwork") || !head.isNull("wideVideoArtwork")
        val art = dict(head.optJSONObject("artwork")) ?: dict(head.optJSONObject("colorBackdropArtwork"))
        val round = dict(head.optJSONObject("circleArtwork")) ?: art
        val logo = dict(head.optJSONObject("artistLogo"))
        val (motion, aspect, videoKeys) = pickMotion(head)
        // the colours come with the photo; a page with only a round photo gives them on that one
        val paint = art ?: round
        val bg = colour(paint?.opt("bgColor"))
        return Found(
            appleId, page,
            hero = if (wide) pic(art, px.hero, "jpg") else pic(round, px.round, "jpg", crop = "cc", square = true),
            logo = pic(logo, px.logo, "png"),
            bg = bg,
            text1 = colour(paint?.opt("textColor1")),
            key = colour(head.opt("keyColor")).takeIf { it != 0 } ?: colour((head.opt("keyColor") as? JSONObject)?.opt("hex")),
            motion = motion,
            wide = wide,
            motionAspect = aspect,
            videoKeys = videoKeys,
        )
    }

    /**
     * The head's moving photo: every Apple HLS address under a key of the head with "video" in its name
     * (`videoArtwork`, `wideVideoArtwork`, …), the square one first, then a wide one (b92, user 12-12: Imagine Dragons'
     * page moves in Apple Music and BitChord and stood still here; only `videoArtwork.motionArtistSquare1x1` was read).
     * (address, width over height, the keys seen).
     */
    fun pickMotion(head: JSONObject): Triple<String, Float, List<String>> {
        val seen = ArrayList<String>(); val found = ArrayList<Pair<String, String>>()
        for (k in head.keys()) {
            if (!k.contains("video", ignoreCase = true)) continue
            val v = head.optJSONObject(k)?.let { dict(it) ?: it }
            if (v == null) { seen += "$k=null"; continue }
            v.optString("video").takeIf { it.isNotEmpty() }?.let { seen += k; found += k to it }
            for (c in v.keys()) {
                val url = v.optJSONObject(c)?.optString("video").orEmpty()
                if (url.isEmpty()) continue
                seen += "$k.$c"; found += c to url
            }
        }
        fun rank(k: String) = when {
            k.contains("1x1") || k.contains("square", ignoreCase = true) -> 0
            k.contains("wide", ignoreCase = true) -> 1
            else -> 2
        }
        val pick = found.filter { host(it.second)?.endsWith(".apple.com") == true && it.second.contains(".m3u8") }.minByOrNull { rank(it.first) }
            ?: return Triple("", 1f, seen)
        val m = Regex("(\\d+)x(\\d+)").find(pick.first)
        val aspect = m?.let { r -> r.groupValues[1].toFloat() / r.groupValues[2].toFloat().coerceAtLeast(1f) }?.takeIf { it in 0.3f..4f } ?: 1f
        return Triple(pick.second, aspect, seen)
    }

    // ---- the look-up ----

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun json(url: String): Pair<JSONObject?, Got?> {
        val g = runCatching { net.get(url, MAX_JSON) }.getOrNull()
        val o = g?.body?.takeIf { g.code == 200 }?.let { runCatching { JSONObject(String(it, Charsets.UTF_8)) }.getOrNull() }
        return o to g
    }

    /**
     * The artist [name] on Apple (L1–L3). [country]: the Spotify account's (two letters), else "us"; when its store has
     * no such name, Japan's and the US's are asked once each. [known]: titles of the artist's songs and records on Spotify;
     * with none, nothing is taken (a same-named other artist cannot be told apart) and the outcome is not a "none".
     */
    fun find(name: String, country: String, known: Collection<String>, px: Px = Px(), times: Times = Times()): Outcome {
        val want = norm(name)
        if (want.isEmpty()) return Outcome(null, "name", note = "empty")
        val mine = known.map { title(it) }.filter { it.isNotEmpty() }.toSet()
        if (mine.isEmpty()) return Outcome(null, "titles", note = "no Spotify titles yet")
        val cc = country.lowercase().takeIf { it.length == 2 && it.all { c -> c in 'a'..'z' } } ?: "us"
        var last: Outcome? = null
        var answered = false
        for (c in listOf(cc, "jp", "us").distinct()) {
            val (s, g) = times.time("search $c") { json("https://itunes.apple.com/search?term=${enc(name)}&entity=musicArtist&limit=5&country=$c") }
            if (s == null) { last = Outcome(null, "search", g?.code ?: 0, "itunes.apple.com", if (g == null) "no answer" else ""); continue }
            answered = true
            val same = candidates(s).filter { norm(it.second) == want }
            if (same.isEmpty()) continue
            for ((id, _, link) in same) {
                val at = link.substringBefore('?')
                // (R3) the only artist of that name: its page read while its songs are looked up. With two or more, one
                // after the other as before, so a same-named other artist's page is never read.
                val early = if (same.size == 1) async { times.time("page") { page(id, at, px) } } else null
                val (l, lg) = times.time("songs") { json("https://itunes.apple.com/lookup?id=$id&entity=song&limit=200&country=$c") }
                if (l == null) { early?.cancel(true); last = Outcome(null, "lookup", lg?.code ?: 0, "itunes.apple.com"); continue }
                if (titles(l).none { it in mine }) { early?.cancel(true); continue }
                return web(early?.answer() ?: times.time("page") { page(id, at, px) }, c, times)
            }
        }
        return if (answered && (last == null || last.stage == "search")) Outcome(null, "match", note = "no artist with these songs") else last ?: Outcome(null, "match")
    }

    /**
     * b97 (user 12-12 "항상", the web player's token): the artist's moving photo from Apple's catalog
     * ([com.oneuibook.siren.next.art.AppleWeb.artistMotion]), asked for every artist found; the public page's own one
     * stays when the catalog gives none. Null (tests, CI): the page's alone.
     */
    @Volatile var webMotion: ((id: String, country: String) -> Triple<String, Float, List<String>>?)? = null

    private fun web(o: Outcome, country: String, times: Times): Outcome {
        val f = o.found ?: return o
        val w = webMotion ?: return o
        val m = runCatching { times.time("web motion") { w(f.appleId, country) } }.getOrNull() ?: return o
        val keys = f.videoKeys + m.third.map { "web $it" }
        return if (m.first.isNotEmpty()) o.copy(found = f.copy(motion = m.first, motionAspect = m.second, videoKeys = keys))
        else o.copy(found = f.copy(videoKeys = keys))
    }

    /** L3: the artist's page read (one redirect within music.apple.com followed). */
    fun page(id: String, link: String, px: Px = Px()): Outcome {
        if (!pageAllowed(link)) return Outcome(null, "page", host = host(link).orEmpty(), note = "host not allowed")
        var url = link
        var g = runCatching { net.get(url, MAX_HTML) }.getOrNull()
        if (g != null && g.code in 300..399 && g.location != null) {
            val next = runCatching { URI(url).resolve(g.location).toString() }.getOrNull()
            if (next == null || host(next) != "music.apple.com") return Outcome(null, "page", g.code, host(next ?: "").orEmpty(), "redirect not followed")
            url = next
            g = runCatching { net.get(url, MAX_HTML) }.getOrNull()
        }
        if (g == null) return Outcome(null, "page", 0, "music.apple.com", "no answer")
        if (g.tooBig) return Outcome(null, "page", g.code, "music.apple.com", "over ${MAX_HTML / 1024 / 1024} MB")
        val body = g.body
        if (g.code != 200 || body == null) return Outcome(null, "page", g.code, "music.apple.com")
        val f = parsePage(String(body, Charsets.UTF_8), id, url, px) ?: return Outcome(null, "parse", 200, "music.apple.com", "no artist header in the page")
        if (f.hero == null) return Outcome(null, "parse", 200, "music.apple.com", "no photo")
        return Outcome(f, "page", 200, "music.apple.com")
    }

    /** A picture's bytes (Apple's picture hosts only, at most [MAX_PIC]); null when it could not be had. */
    fun picture(url: String): ByteArray? {
        if (!picAllowed(url)) return null
        val g = runCatching { net.get(url, MAX_PIC) }.getOrNull() ?: return null
        return if (g.code == 200 && !g.tooBig) g.body else null
    }

    private fun download(url: String, max: Int): Got? = runCatching {
        if (!pageAllowed(url) && !picAllowed(url)) return null
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 8000
            c.readTimeout = 15000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Language", "en")
            val code = c.responseCode
            if (code in 300..399) return Got(code, null, c.getHeaderField("Location"))
            if (code != 200) return Got(code, null)
            if (c.contentLengthLong > max) return Got(code, null, tooBig = true)
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            c.inputStream.use { s ->
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > max) return Got(code, null, tooBig = true)
                }
            }
            Got(code, out.toByteArray())
        } finally { c.disconnect() }
    }.getOrNull()
}
