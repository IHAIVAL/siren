package com.oneuibook.siren.next.art

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

/**
 * 2.0.0 b68, Apple Music's moving album cover, step M0 only (/mnt/project-files/next-009-feedback/bitchord-apple-motion-cover.md,
 * user 12-08 "애플뮤직 움직이는 커버 가져오던데..?"): before anything is built, the self test finds out on the device
 * whether Apple's PUBLIC album page (no sign-in, no token: no web player token is read from anywhere) carries a moving
 * cover's address, and what that address gives (one file or pieces, sizes, codecs). Nothing is shown or kept.
 *
 * The album: by the iTunes album search, taken only when the artist and the album's name are both the same (a deluxe
 * or remaster is another album).
 * Only these hosts are asked, over https, with size limits: itunes.apple.com, music.apple.com, and for the playlists
 * Apple's own video hosts (*.apple.com). Blocking, off the main thread. [net] is the network seam (tests).
 */
object AppleMotion {
    val PAGE_HOSTS = setOf("itunes.apple.com", "music.apple.com")
    const val MAX_HTML = 3 * 1024 * 1024
    const val MAX_JSON = 1024 * 1024
    const val MAX_LIST = 256 * 1024
    /** The widest variant a cover takes (2.5.2 M3). */
    const val MAX_W = 1080
    private const val UA = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    class Got(val code: Int, val body: ByteArray?, val location: String? = null, val tooBig: Boolean = false)
    fun interface Net { fun get(url: String, max: Int): Got? }
    @Volatile var net: Net = Net(::download)

    /** One moving cover's address on the page: its key there (e.g. motionDetailSquare) and the HLS address. */
    data class Motion(val key: String, val url: String)

    /** The playlist's shape: variants (resolution, codecs), and the one looked into: one file or pieces, its size. */
    data class Shape(val variants: List<String>, val picked: String, val pieces: Int, val oneFile: Boolean, val bytes: Long, val seconds: Double, val ext: String) {
        fun line(): String = "${variants.size} variants" + (if (picked.isNotEmpty()) ", picked $picked" else "") +
            ", " + (if (oneFile) "one file" else "$pieces pieces") + (if (ext.isNotEmpty()) " .$ext" else "") +
            String.format(java.util.Locale.US, ", %.1f s", seconds) + (if (bytes > 0) ", ${bytes / 1024} KB" else ", size unknown")
    }

    /** How the look went (the self test's `apple motion:` line). */
    data class Outcome(val album: String, val stage: String, val note: String = "", val keys: List<String> = emptyList(),
                       val motions: List<Motion> = emptyList(), val shape: Shape? = null) {
        val found get() = motions.isNotEmpty()
        fun line(): String = "apple motion: " + (if (album.isEmpty()) "no album" else "album $album") + ", " +
            when {
                shape != null -> "video on the page (" + motions.joinToString(", ") { it.key } + "), " + shape.line()
                found -> "video on the page (" + motions.joinToString(", ") { it.key } + "), playlist: $note"
                else -> "$stage" + (if (note.isNotEmpty()) ": $note" else "") + (if (keys.isNotEmpty()) " (keys: " + keys.joinToString(", ") + ")" else "")
            }
    }

    // ---- hosts ----

    private fun host(url: String): String? = runCatching {
        val u = URI(url)
        if (u.scheme != "https" || u.rawUserInfo != null || u.port != -1) null else u.host?.lowercase()
    }.getOrNull()

    fun pageAllowed(url: String): Boolean = host(url) in PAGE_HOSTS
    /** Apple's video hosts (the playlist and its pieces), e.g. mvod.itunes.apple.com. */
    fun videoAllowed(url: String): Boolean = host(url)?.let { it.endsWith(".apple.com") && it !in PAGE_HOSTS && it != AppleWeb.API_HOST } == true

    fun norm(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase().filter { it.isLetterOrDigit() }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun json(url: String): Pair<JSONObject?, Got?> {
        val g = runCatching { net.get(url, MAX_JSON) }.getOrNull()
        val o = g?.body?.takeIf { g.code == 200 }?.let { runCatching { JSONObject(String(it, Charsets.UTF_8)) }.getOrNull() }
        return o to g
    }

    fun cc(country: String) = country.lowercase().takeIf { it.length == 2 && it.all { c -> c in 'a'..'z' } } ?: "us"

    /** The first of a song's artists as Spotify lists them ("A, B, C"). */
    fun firstArtist(s: String): String = s.split(", ").first().trim()

    /**
     * Apple's album artist ([apple], "A & B" for two) and a song's or album's artists ([mine], Spotify's "A, B, C"): the
     * same when the whole names are the same, or the first names are ([norm] both: any script, no marks).
     */
    fun sameArtist(apple: String, mine: String): Boolean {
        val a = norm(apple); val m = norm(mine)
        if (a.isEmpty() || m.isEmpty()) return false
        if (a == m) return true
        val fm = norm(firstArtist(mine)); val fa = norm(apple.split(" & ", ", ").first())
        return fm.isNotEmpty() && fm == fa
    }

    /** The Apple album id by the album search (artist and album both the same). */
    fun album(artist: String, album: String, country: String): Pair<String, String> =
        albumLook(artist, album, country).let { it.first to it.second }

    /** [album], and whether a miss is worth asking again (no answer or a fault, not "no such album"). */
    fun albumLook(artist: String, album: String, country: String): Triple<String, String, Boolean> {
        val c = cc(country)
        val b = norm(album)
        if (norm(artist).isEmpty() || b.isEmpty()) return Triple("", "no artist or album name", false)
        // (b83, user 12-12 Mercury "움직이는 커버 안옴": a Spotify song's artist line is all its artists, "Imagine Dragons,
        // JID, Arcane, League of Legends"; the search goes by the first, as the album's own artist. b92, user 12-12
        // "움직이는 커버 아직도 안오는듯", Mercury - Acts 1 & 2 again: the words only, without "-" and "&", then the album's
        // name alone, then the name without its " - edition"; the same album by artist and whole name in every one)
        var seen = 0
        for (term in searchTerms(artist, album)) {
            val (o, g) = json("https://itunes.apple.com/search?term=${enc(term)}&entity=album&limit=25&country=$c")
            val rs = o?.optJSONArray("results") ?: return Triple("", "search" + (g?.let { " HTTP ${it.code}" } ?: " no answer"), true)
            seen += rs.length()
            pickAlbum(rs, artist, b)?.let { return Triple(it, "", false) }
        }
        return Triple("", "no album with the same artist and name ($seen results)", false)
    }

    /**
     * The stores an album is looked for in, in turn: the account's own, then the US and the Japanese one. 2.8.2, user
     * 12-13 on b105 "음직이는 머시기 아직도 안됨": the self test of that hour found Mercury - Acts 1 & 2's moving cover by
     * the US store while the app, asking the account's store only, had written the album down as not there. An album's
     * id is the same in every store; which albums a store has, and under which spelling, is not.
     */
    fun stores(country: String): List<String> = listOf(cc(country), "us", "jp").distinct()

    /**
     * [albumLook] in each of [stores] until one has the album, then [web] (the catalog search with the web player's
     * token, null: not asked) in the first two. (id, why, retry): why names every store asked.
     */
    fun albumAnywhere(artist: String, album: String, country: String, web: ((String, String, String) -> Triple<String, String, Boolean>)? = null): Triple<String, String, Boolean> {
        val whys = ArrayList<String>()
        var retry = false
        for (c in stores(country)) {
            val (id, why, r) = albumLook(artist, album, c)
            if (id.isNotEmpty()) return Triple(id, "", false)
            whys += "$c: $why"; retry = retry || r
        }
        if (web != null) for (c in stores(country).take(2)) {
            val (id, why, r) = web(artist, album, c)
            if (id.isNotEmpty()) return Triple(id, "", false)
            whys += "$c $why"; retry = retry || r
        }
        return Triple("", whys.joinToString("; "), retry)
    }

    /**
     * Album [id]'s square moving cover, from the first of [stores] that has the album: [web] (the catalog with the web
     * player's token, null: not asked) and then its public page. A store whose page shows the album without a moving
     * cover ends the look (the cover is the album's, not the store's); one that does not have the album goes on to the next.
     */
    fun squareAnywhere(id: String, country: String, web: ((String, String) -> Triple<String?, String, Boolean>)? = null): Triple<String?, String, Boolean> {
        val whys = ArrayList<String>()
        var retry = false
        for (c in stores(country)) {
            if (web != null) {
                val (url, why, r) = web(id, c)
                if (url != null) return Triple(url, "", false)
                whys += "$c $why"; retry = retry || r
            }
            val (url, why, r) = pageSquare(id, c)
            if (url != null) return Triple(url, "", false)
            whys += "$c page: $why"; retry = retry || r
            if (why == NONE_ON_PAGE || why == NO_SQUARE_ON_PAGE) break
        }
        return Triple(null, whys.joinToString("; "), retry)
    }

    const val NONE_ON_PAGE = "none on the page"
    const val NO_SQUARE_ON_PAGE = "no square one on the page"

    /** The searches for an album, in turn, each once: artist + name, the name alone, artist + the name without its edition. */
    fun searchTerms(artist: String, album: String): List<String> {
        val a = words(firstArtist(artist))
        val n = words(album)
        val bare = words(album.substringBefore(" - ").substringBefore(" – "))
        return listOf("$a $n", n, "$a $bare").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    /** Letters and digits of any script, one space between (no "&", "-" or brackets in the search). */
    fun words(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC)
        .map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    /** The search answer's album by the same artist ([sameArtist]) and the same whole name ([norm] of it equal to [name]). */
    fun pickAlbum(rs: org.json.JSONArray, artist: String, name: String): String? {
        for (i in 0 until rs.length()) {
            val r = rs.optJSONObject(i) ?: continue
            if (sameArtist(r.optString("artistName"), artist) && norm(r.optString("collectionName")) == name)
                return r.optLong("collectionId").takeIf { it > 0 }?.toString()
        }
        return null
    }

    private val SERVER_DATA = Regex("<script[^>]*\\bid=\"serialized-server-data\"[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
    private val M3U8 = Regex("https://[^\"'\\s\\\\]+\\.m3u8[^\"'\\s\\\\]*")

    /** Every key in [v] whose name has "motion" or "editorialVideo" (to see what Apple calls things), and the HLS addresses under them. */
    private fun walk(v: Any?, path: String, keys: MutableSet<String>, out: MutableList<Motion>, depth: Int = 0) {
        if (depth > 40) return
        when (v) {
            is JSONObject -> for (k in v.keys()) {
                val x = v.opt(k)
                if (k.contains("motion", ignoreCase = true) || k == "editorialVideo") keys.add(k)
                if (x is String && x.contains(".m3u8") && videoAllowed(x)) out.add(Motion(if (k == "video") path else k, x))
                walk(x, if (k.contains("motion", ignoreCase = true)) k else path, keys, out, depth + 1)
            }
            is JSONArray -> for (i in 0 until v.length()) walk(v.opt(i), path, keys, out, depth + 1)
        }
    }

    /** The album page's moving covers and the keys that name them (empty: none on the page). */
    fun parsePage(html: String): Pair<List<Motion>, List<String>> {
        val raw = SERVER_DATA.find(html)?.groupValues?.get(1)?.trim()
        val keys = LinkedHashSet<String>(); val out = ArrayList<Motion>()
        val root: Any? = raw?.let { runCatching { if (it.startsWith("[")) JSONArray(it) else JSONObject(it) }.getOrNull() }
        if (root != null) walk(root, "", keys, out)
        // (no server data, or none under a motion key: any HLS address of Apple's anywhere in the page)
        if (out.isEmpty()) M3U8.findAll(html).map { it.value }.filter { videoAllowed(it) }.distinct().take(4).forEach { out.add(Motion("page", it)) }
        return out.distinctBy { it.url } to keys.toList()
    }

    /** A playlist's lines, or null. */
    private fun list(url: String): List<String>? {
        if (!videoAllowed(url)) return null
        val g = runCatching { net.get(url, MAX_LIST) }.getOrNull() ?: return null
        if (g.code != 200 || g.body == null) return null
        return String(g.body, Charsets.UTF_8).lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun attr(line: String, name: String): String =
        Regex("$name=(\"[^\"]*\"|[^,]*)").find(line)?.groupValues?.get(1)?.trim('"').orEmpty()

    /** A master playlist's variants: resolution, codecs, address (resolved). */
    private fun variants(m: List<String>, master: String): List<Triple<String, String, String>> {
        val base = URI(master)
        val vars = ArrayList<Triple<String, String, String>>()
        for (i in m.indices) if (m[i].startsWith("#EXT-X-STREAM-INF")) {
            val u = m.getOrNull(i + 1)?.takeIf { !it.startsWith("#") } ?: continue
            vars.add(Triple(attr(m[i], "RESOLUTION"), attr(m[i], "CODECS"), base.resolve(u).toString()))
        }
        return vars
    }

    private fun widthOf(r: String) = r.substringBefore('x').toIntOrNull() ?: 0

    /** The variant a cover uses: H.264, at most [MAX_W] wide, the largest such; else the first. */
    private fun pick(vars: List<Triple<String, String, String>>): Triple<String, String, String>? =
        vars.filter { it.second.startsWith("avc1") && widthOf(it.first) in 1..MAX_W }.maxByOrNull { widthOf(it.first) } ?: vars.firstOrNull()

    /**
     * The master playlist's variants and the one a cover would use (H.264, at most 1080 wide, the largest such; else
     * the first), looked into: one file in byte ranges or pieces, its length, and the bytes when the ranges say.
     */
    fun shape(master: String): Pair<Shape?, String> {
        val m = list(master) ?: return null to "master playlist not read"
        val vars = variants(m, master)
        val media = if (vars.isEmpty()) master else pick(vars)!!.third
        val picked = vars.firstOrNull { it.third == media }?.let { "${it.first} ${it.second.substringBefore('.')}" }.orEmpty()
        val p = if (media == master) m else list(media) ?: return Shape(vars.map { "${it.first} ${it.second}" }, picked, 0, false, 0, 0.0, "") to "variant not read"
        var secs = 0.0; var pieces = 0; var bytes = 0L; var ranges = 0
        val files = LinkedHashSet<String>()
        for (l in p) when {
            l.startsWith("#EXTINF:") -> { secs += l.removePrefix("#EXTINF:").substringBefore(',').toDoubleOrNull() ?: 0.0; pieces++ }
            l.startsWith("#EXT-X-BYTERANGE:") -> { ranges++; bytes += l.removePrefix("#EXT-X-BYTERANGE:").substringBefore('@').toLongOrNull() ?: 0L }
            l.startsWith("#EXT-X-MAP:") -> attr(l, "URI").takeIf { it.isNotEmpty() }?.let { files.add(it) }
            !l.startsWith("#") -> files.add(l.substringBefore('?'))
        }
        val ext = files.firstOrNull()?.substringAfterLast('.', "")?.take(5).orEmpty()
        return Shape(vars.map { "${it.first} ${it.second}" }, picked, pieces, files.size == 1 && ranges > 0, if (ranges > 0) bytes else 0L, secs, ext) to ""
    }

    /** The moving cover's file: one .mp4 the picked variant plays in byte ranges (2.5.2 M3), its picture's size. */
    data class OneFile(val url: String, val w: Int, val h: Int)

    /**
     * 2.5.2 M3: the one file the cover's variant ([pick], H.264, at most 1080 wide) plays from, when its playlist is byte
     * ranges of one .mp4 on Apple's video hosts (the 12-08 self test: Midnights 1080 × 1080, one file, 10 MB); else
     * null and why (pieces are not taken this round).
     */
    fun oneFile(master: String): Pair<OneFile?, String> {
        val m = list(master) ?: return null to "master playlist not read"
        val vars = variants(m, master)
        val v = pick(vars)
        val media = v?.third ?: master
        if (v != null && !v.second.startsWith("avc1")) return null to "no H.264 variant"
        val p = if (media == master) m else list(media) ?: return null to "variant not read"
        val files = LinkedHashSet<String>()
        var ranges = 0
        for (l in p) when {
            l.startsWith("#EXT-X-BYTERANGE:") -> ranges++
            l.startsWith("#EXT-X-MAP:") -> attr(l, "URI").takeIf { it.isNotEmpty() }?.let { files.add(it.substringBefore('?')) }
            !l.startsWith("#") -> files.add(l.substringBefore('?'))
        }
        if (files.size != 1 || ranges == 0) return null to (if (files.isEmpty()) "empty playlist" else "${files.size} pieces")
        val url = runCatching { URI(media).resolve(files.first()).toString() }.getOrNull() ?: return null to "bad address"
        if (!videoAllowed(url)) return null to "host " + (host(url) ?: "?")
        val res = v?.first.orEmpty()
        return OneFile(url, widthOf(res), res.substringAfter('x', "").toIntOrNull() ?: 0) to ""
    }

    /** The square moving cover among [motions] (motionDetailSquare); a tall one alone is not used this round (M4). */
    fun square(motions: List<Motion>): Motion? = motions.firstOrNull { it.key.contains("square", ignoreCase = true) }

    /**
     * 2.5.2 M1: the square moving cover's master playlist for album [id] from its public page (no sign-in, no token), or
     * null; the second string says why not, and whether it is worth asking again ([retry]: no answer, a fault).
     */
    fun pageSquare(id: String, country: String): Triple<String?, String, Boolean> {
        val (html, why, retry) = pageHtml("https://music.apple.com/${cc(country)}/album/$id")
        if (html == null) return Triple(null, why, retry)
        val (motions, _) = parsePage(html)
        val sq = square(motions) ?: return Triple(null, if (motions.isEmpty()) NONE_ON_PAGE else NO_SQUARE_ON_PAGE, false)
        return Triple(sq.url, "", false)
    }

    /** A public album page's text (one redirect within [PAGE_HOSTS] followed), or null, why, and whether to ask again. */
    private fun pageHtml(first: String): Triple<String?, String, Boolean> {
        var url = first
        var g = runCatching { net.get(url, MAX_HTML) }.getOrNull()
        if (g != null && g.code in 300..399) {
            val next = g.location?.let { l -> runCatching { URI(url).resolve(l).toString() }.getOrNull() }
            if (next == null || !pageAllowed(next)) return Triple(null, "redirect not followed", false)
            url = next
            g = runCatching { net.get(url, MAX_HTML) }.getOrNull()
        }
        if (g == null) return Triple(null, "page: no answer", true)
        val body = g.body
        if (g.tooBig) return Triple(null, "page too big", false)
        if (g.code != 200 || body == null) return Triple(null, "page HTTP ${g.code}", g.code >= 500 || g.code == 429)
        return Triple(String(body, Charsets.UTF_8), "", false)
    }

    // ---- b83 item 8: the album's editor's notes ----

    /** An album's editor's notes as plain text: the short one (may be empty) and the whole one; [key] says where they were. */
    data class Notes(val short: String, val full: String, val key: String) {
        /** The two lines under the buttons: the short one when there is one, else the whole one. */
        val lead: String get() = short.ifEmpty { full }
    }

    private val TAG = Regex("<[^>]*>")
    private val ENTITY = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")

    /** Apple's notes markup (`<i>`, `<b>`, `<br />`, entities) as plain text, paragraphs kept, other white space one space. */
    fun plain(s: String): String {
        val breaks = s.replace(Regex("(?i)<br\\s*/?>|</p>\\s*<p>"), "\n").replace(Regex("(?i)</?p>"), "\n")
        val text = ENTITY.replace(TAG.replace(breaks, "")) { m ->
            val e = m.groupValues[1]
            when {
                e.startsWith("#x") || e.startsWith("#X") -> e.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value
                e.startsWith("#") -> e.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
                else -> when (e) { "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"; "nbsp" -> " "; else -> m.value }
            }
        }
        return text.split('\n').map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }

    /** An `editorialNotes` object ({short, standard}) as [Notes], or null when it has no text. */
    private fun notesOf(o: JSONObject?, key: String): Notes? {
        if (o == null) return null
        val full = plain(o.optString("standard"))
        val short = plain(o.optString("short"))
        if (full.isEmpty() && short.isEmpty()) return null
        return Notes(if (full.isEmpty()) "" else short, full.ifEmpty { short }, key)
    }

    /**
     * The notes in a page's data or an API answer: the Apple Music API's `editorialNotes` ({short, standard}, its
     * documented name) wherever it stands; else a description modal's `paragraphText` (the web page's own name for the
     * shown notes, not verified on a real page: the self test's `apple notes:` line says which one was read).
     */
    private fun findNotes(v: Any?, depth: Int = 0): Notes? {
        if (depth > 40) return null
        when (v) {
            is JSONObject -> {
                notesOf(v.optJSONObject("editorialNotes"), "editorialNotes")?.let { return it }
                for (k in v.keys()) findNotes(v.opt(k), depth + 1)?.let { return it }
            }
            is JSONArray -> for (i in 0 until v.length()) findNotes(v.opt(i), depth + 1)?.let { return it }
        }
        return null
    }

    private fun findParagraph(v: Any?, depth: Int = 0): Notes? {
        if (depth > 40) return null
        when (v) {
            is JSONObject -> {
                v.optJSONObject("modalPresentationDescriptor")?.optString("paragraphText")?.let(::plain)?.takeIf { it.isNotEmpty() }
                    ?.let { return Notes("", it, "modalPresentationDescriptor.paragraphText") }
                for (k in v.keys()) findParagraph(v.opt(k), depth + 1)?.let { return it }
            }
            is JSONArray -> for (i in 0 until v.length()) findParagraph(v.opt(i), depth + 1)?.let { return it }
        }
        return null
    }

    private fun serverData(html: String): Any? = SERVER_DATA.find(html)?.groupValues?.get(1)?.trim()
        ?.let { runCatching { if (it.startsWith("[")) JSONArray(it) else JSONObject(it) }.getOrNull() }

    /** The album page's notes, or null (none on it, or none under a name known here). */
    fun notesOnPage(html: String): Notes? = serverData(html)?.let { findNotes(it) ?: findParagraph(it) }

    /**
     * The self test's probe: the page data's keys whose names speak of notes or a description, each with the length of
     * its text (never the text). What Apple calls the notes on its public page is not known from here.
     */
    fun noteKeys(html: String): List<String> {
        val out = LinkedHashSet<String>()
        fun walk(v: Any?, depth: Int) {
            if (depth > 40 || out.size >= 12) return
            when (v) {
                is JSONObject -> for (k in v.keys()) {
                    val x = v.opt(k)
                    val l = k.lowercase()
                    if (l.contains("note") || l.contains("descri") || l.contains("paragraph") || l == "tagline")
                        out.add(k + when (x) { is String -> "(${x.length})"; is JSONObject -> "{" + x.keys().asSequence().take(6).joinToString(",") + "}"; else -> "" })
                    walk(x, depth + 1)
                }
                is JSONArray -> for (i in 0 until v.length()) walk(v.opt(i), depth + 1)
            }
        }
        walk(serverData(html), 0)
        return out.toList()
    }

    /** The store page's language for [lang] (the device's): Apple's `l` value. */
    fun pageLang(lang: String): String = when (lang.lowercase()) { "ko" -> "ko"; "ja" -> "ja"; else -> "en-US" }

    /**
     * b83 item 8: album [id]'s notes from its public page in the device's language (no sign-in, no token), or null;
     * why not, and whether it is worth asking again. The page's [html] goes back too, for the self test's probe.
     */
    fun pageNotes(id: String, country: String, lang: String): Triple<Notes?, String, Boolean> {
        val (html, why, retry) = pageHtml("https://music.apple.com/${cc(country)}/album/$id?l=${pageLang(lang)}")
        if (html == null) return Triple(null, why, retry)
        val n = notesOnPage(html) ?: return Triple(null, "none on the page", false)
        return Triple(n, "", false)
    }

    /** The self test's look at one album page: what was read, and the keys that might hold notes (lengths only). */
    fun notesProbe(id: String, country: String, lang: String): String {
        val (html, why, _) = pageHtml("https://music.apple.com/${cc(country)}/album/$id?l=${pageLang(lang)}")
        if (html == null) return "album $id: $why"
        val n = notesOnPage(html)
        val keys = noteKeys(html)
        return "album $id: " + (if (n != null) "notes from ${n.key} (short ${n.short.length}, whole ${n.full.length} chars)" else "no notes read") +
            "; keys: " + (if (keys.isEmpty()) "none" else keys.joinToString(", "))
    }

    /** M0 for one song: the album, its page, the moving covers there, the first one's playlist. */
    fun look(artist: String, album: String, country: String): Outcome {
        val (id, why) = album(artist, album, country)
        if (id.isEmpty()) return Outcome("", "album", why)
        var url = "https://music.apple.com/${cc(country)}/album/$id"
        var g = runCatching { net.get(url, MAX_HTML) }.getOrNull()
        if (g != null && g.code in 300..399) {
            val next = g.location?.let { l -> runCatching { URI(url).resolve(l).toString() }.getOrNull() }
            if (next == null || !pageAllowed(next)) return Outcome(id, "page", "redirect not followed")
            url = next
            g = runCatching { net.get(url, MAX_HTML) }.getOrNull()
        }
        if (g == null) return Outcome(id, "page", "no answer")
        if (g.tooBig) return Outcome(id, "page", "over ${MAX_HTML / 1024 / 1024} MB")
        val body = g.body
        if (g.code != 200 || body == null) return Outcome(id, "page", "HTTP ${g.code}")
        val (motions, keys) = parsePage(String(body, Charsets.UTF_8))
        if (motions.isEmpty()) return Outcome(id, "none", "no video address on the album page", keys)
        val first = motions.firstOrNull { it.key.contains("square", true) } ?: motions.first()
        val (sh, note) = shape(first.url)
        return Outcome(id, "found", note, keys, motions, sh)
    }

    private fun download(url: String, max: Int): Got? = runCatching {
        if (!pageAllowed(url) && !videoAllowed(url)) return null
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
