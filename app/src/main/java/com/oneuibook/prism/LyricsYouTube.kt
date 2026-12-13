package com.oneuibook.prism

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Official YouTube captions as lyrics (user 2026-12-01: "일부 노래는 유튜브에 공식이 있고 거기에 자막이 있잖아 그런것도
 * 고려해", on by default in a Korean app: "지인배포용이니까 약관 무시"). The song's official video (the artist's or label's
 * upload) is found by YouTube's search page; its watch page lists the caption tracks. Only tracks the uploader made
 * count (auto-generated "asr" tracks and YouTube's machine translations are not used).
 *  - Translation: the Korean track paired with the original-language track by time, put on the song's lyrics by text
 *    (the video's times may be off from the recording's). Asked after Namuwiki and before Genius: an official
 *    translation, but without the pronunciation lines Namuwiki has.
 *  - Lyrics: when no provider has any, the original-language track as timed lyrics (another version when the video's
 *    length differs from the recording's).
 * YouTube can change or block these pages at any time; then nothing is found and nothing breaks. Misses are kept for
 * 14 days (`cache/lyrics_yt_miss.json`). Worker thread.
 */
object LyricsYouTube {
    private const val BASE = "https://www.youtube.com"
    private const val MISS_TTL_MS = 14L * 24 * 3600 * 1000
    private const val MISS_FILE = "lyrics_yt_miss.json"
    private val DIAG = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val retried: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val missLock = Any()
    private var misses: HashMap<String, Long>? = null
    @JvmStatic var dirForTest: File? = null

    @JvmStatic
    fun enabled(c: Context?): Boolean = Lyrics.isProviderEnabled(c, Lyrics.SRC_YOUTUBE)

    /** What the last lookup for this song did (lyrics info sheet), or null when YouTube was not asked in this run. */
    @JvmStatic
    fun diag(trackId: String?): String? = if (trackId == null) null else DIAG[trackId]

    /** True the first time in this run (saved lyrics ask again once). */
    @JvmStatic
    fun firstRetry(trackId: String?): Boolean = trackId != null && retried.add(trackId)

    @JvmStatic
    fun clear(c: Context?) {
        synchronized(missLock) {
            misses = HashMap()
            missFile(c)?.delete()
        }
        DIAG.clear()
        retried.clear()
    }

    // ---- what a lookup does -------------------------------------------------------------------------------------

    class Video(
        @JvmField val id: String,
        @JvmField val title: String,
        @JvmField val channel: String,
        @JvmField val lengthMs: Long,
        /** The channel has YouTube's "official artist" or verified badge. */
        @JvmField val verified: Boolean,
    )

    class CaptionTrack(@JvmField val lang: String, @JvmField val auto: Boolean, @JvmField val url: String)

    class Cue(@JvmField val startMs: Long, @JvmField val durMs: Long, @JvmField val text: String)

    /** Korean lines from the official video's own Korean captions on [r] (lyrics with none). True when lines were filled. */
    @JvmStatic
    fun addTranslation(t: Player.Track, r: Lyrics.Result): Boolean {
        t.id?.let { retried.add(it) }   // asked in this run: the saved-lyrics retry is not needed again
        val key = missKey(t.id, "ko")
        if (isMiss(key)) { note(t, "not asked: no Korean captions when last asked (kept 14 days)"); return false }
        val log = StringBuilder()
        try {
            var answered = false
            for (v in videos(t, log).take(2)) {
                val page = LyricsNet.get("$BASE/watch?v=" + v.id + "&hl=ko", "Accept-Language", "ko-KR,ko;q=0.9", 7000)
                if (page == null) { log.append(v.title).append(": no answer\n"); continue }
                answered = true
                val tracks = parseTracks(page)
                val ko = tracks.firstOrNull { !it.auto && it.lang.startsWith("ko") }
                val orig = originalTrack(tracks, r)
                if (ko == null || orig == null) {
                    log.append(v.title).append(": ").append(if (ko == null) "no Korean captions by the uploader" else "no original-language captions")
                        .append(" (").append(playability(page)).append(")\n")
                    continue
                }
                val pairs = pairCues(cues(orig.url), cues(ko.url))
                log.append(v.title).append(": ").append(pairs.size).append(" caption pairs (").append(orig.lang).append(" + ko)\n")
                if (pairs.size < 3) { if (lastCues.isNotEmpty()) log.append("  ").append(lastCues).append('\n'); continue }
                val n = LyricsGenius.apply(r, pairs)
                if (n > 0) {
                    r.source = if (r.source.isNullOrEmpty()) "YouTube" else "YouTube · " + r.source
                    note(t, "asked: used ($n translated lines)", log)
                    return true
                }
                log.append("  lines did not match these lyrics (another version)\n")
            }
            note(t, "asked: nothing usable found", log)
            if (answered) miss(key)
        } catch (e: Exception) {
            note(t, "no answer (" + e.message + ")", log)
        }
        return false
    }

    /** Timed lyrics from the official video's original-language captions (Korean lines under them when [wantKo]). */
    @JvmStatic
    fun lookupTimed(t: Player.Track, wantKo: Boolean): Lyrics.Result? {
        val key = missKey(t.id, "timed")
        if (isMiss(key)) { note(t, "not asked: no captions when last asked (kept 14 days)"); return null }
        val log = StringBuilder()
        try {
            var answered = false
            for (v in videos(t, log).take(2)) {
                val res = fromVideo(t, v, wantKo, log)
                if (res == null) { if (!log.endsWith(": no answer\n")) answered = true; continue }
                note(t, "asked: lyrics used (" + v.title + ", " + res.lines.size + " lines" + (if (res.loose) ", another length" else "") + ")", log)
                return res
            }
            note(t, "asked: nothing usable found", log)
            if (answered) miss(key)
        } catch (e: Exception) {
            note(t, "no answer (" + e.message + ")", log)
        }
        return null
    }

    /**
     * Timed lyrics from one video's original-language captions (Korean lines under them when [wantKo]), or null with the
     * reason in [log].
     */
    private fun fromVideo(t: Player.Track, v: Video, wantKo: Boolean, log: StringBuilder): Lyrics.Result? {
        val page = LyricsNet.get("$BASE/watch?v=" + v.id + "&hl=ko", "Accept-Language", "ko-KR,ko;q=0.9", 7000)
        if (page == null) { log.append(v.title).append(": no answer\n"); return null }
        val tracks = parseTracks(page)
        val orig = originalTrack(tracks, null)
        if (orig == null) {
            // (0.9.81 on the phone: 0 of 4 songs; says whether YouTube let the page play and what tracks it listed)
            log.append(v.title).append(": no original-language captions by the uploader (")
                .append(playability(page)).append(", tracks: ")
                .append(tracks.joinToString(" ") { it.lang + if (it.auto) "(auto)" else "" }.ifEmpty { "none" }).append(")\n")
            return null
        }
        val oc = cues(orig.url)
        if (oc.size < 4) { log.append(v.title).append(": captions empty (").append(orig.lang).append(", ").append(lastCues).append(")\n"); return null }
        val ko = if (wantKo) tracks.firstOrNull { !it.auto && it.lang.startsWith("ko") } else null
        val pairs = if (ko != null) pairCues(oc, cues(ko.url)) else emptyList()
        val res = Lyrics.Result()
        res.synced = true
        res.source = "YouTube"
        for (c in oc) {
            val tr = pairs.firstOrNull { it[0] == c.text }?.get(1)
            res.lines.add(Lyrics.Line(c.startMs, c.startMs + c.durMs, c.text, tr, null))
        }
        val len = if (v.lengthMs > 0) v.lengthMs else lengthOf(page)
        res.srcDurationMs = len
        res.loose = len > 0 && t.duration > 0 && Math.abs(len - t.duration) > 4500
        return res
    }

    /** "https://youtu.be/ID", "…youtube.com/watch?v=ID", "/shorts/ID", "/live/ID", "/embed/ID" → ID; null otherwise. */
    @JvmStatic
    fun videoIdOf(url: String?): String? {
        val u = try { java.net.URI(url?.trim() ?: return null) } catch (e: Exception) { return null }
        val host = (u.host ?: return null).lowercase(java.util.Locale.ROOT).removePrefix("www.").removePrefix("m.").removePrefix("music.")
        val path = u.rawPath ?: ""
        val id = when {
            host == "youtu.be" -> path.trim('/').substringBefore('/')
            host == "youtube.com" && path == "/watch" -> (u.rawQuery ?: "").split('&').firstOrNull { it.startsWith("v=") }?.substring(2)
            host == "youtube.com" && Regex("^/(shorts|live|embed)/").containsMatchIn(path) -> path.split('/').getOrNull(2)
            else -> null
        }
        return id?.takeIf { Regex("^[A-Za-z0-9_-]{3,20}$").matches(it) }
    }

    /** Manual linking ([LyricsPick]): the captions of the video the user chose, or null with the reason in [log]. */
    @JvmStatic
    fun timedForVideo(t: Player.Track, videoId: String, wantKo: Boolean, log: StringBuilder): Lyrics.Result? =
        fromVideo(t, Video(videoId, videoId, "", 0L, false), wantKo, log)

    private fun note(t: Player.Track, what: String, log: StringBuilder? = null) {
        val id = t.id ?: return
        DIAG[id] = what + if (log != null && log.isNotEmpty()) "\n" + log.toString().trim() else ""
    }

    /** The song's official videos, best first: the artist's channel or a verified one, this title, about this length. */
    private fun videos(t: Player.Track, log: StringBuilder): List<Video> {
        val artist = Lyrics.primaryArtist(t.artist)
        val clean = Lyrics.cleanTitle(t.name ?: "")
        val alt = LyricsTitle.cached(t.id)?.takeIf { it.isNotEmpty() }
        val body = LyricsNet.get("$BASE/results?search_query=" + Spotify.enc("$artist ${alt ?: clean}") + "&hl=ko",
            "Accept-Language", "ko-KR,ko;q=0.9", 7000)
        if (body == null) { log.append("search: HTTP ").append(LyricsNet.lastStatus()).append('\n'); return emptyList() }
        val list = pick(parseSearch(body), artist, clean, alt, t.duration)
        if (list.isEmpty()) log.append("search: no official video\n")
        return list
    }

    private val NOT_OFFICIAL = Regex("(?i)cover|歌ってみた|弾いてみた|reaction|リアクション|karaoke|カラオケ|piano|instrumental|off vocal|커버|반응")

    @JvmStatic
    fun pick(all: List<Video>, artist: String, clean: String, alt: String?, durMs: Long): List<Video> {
        val out = ArrayList<Pair<Int, Video>>()
        for (v in all) {
            if (NOT_OFFICIAL.containsMatchIn(v.title) && !NOT_OFFICIAL.containsMatchIn(clean)) continue
            val nt = Lyrics.norm(v.title)
            val titled = listOfNotNull(clean, alt).any { val n = Lyrics.norm(it); n.isNotEmpty() && nt.contains(n) }
            if (!titled) continue
            val ownChannel = Lyrics.sameArtist(artist, v.channel.removeSuffix(" - Topic")) && !v.channel.endsWith(" - Topic")
            if (!ownChannel && !v.verified) continue
            // a music video may run longer than the recording (an intro, a scene after the song), not much shorter
            if (durMs > 0 && v.lengthMs > 0 && (v.lengthMs < durMs - 15_000 || v.lengthMs > durMs + 150_000)) continue
            var score = (if (ownChannel) 4 else 0) + (if (v.verified) 2 else 0)
            if (durMs > 0 && v.lengthMs > 0 && Math.abs(v.lengthMs - durMs) <= 5000) score += 1
            out.add(score to v)
        }
        return out.sortedByDescending { it.first }.map { it.second }
    }

    /** The uploader's own track in the lyrics' language (Japanese, English…, never Korean); null when there is none. */
    private fun originalTrack(tracks: List<CaptionTrack>, r: Lyrics.Result?): CaptionTrack? {
        val own = tracks.filter { !it.auto && !it.lang.startsWith("ko") }
        if (own.isEmpty()) return null
        val text = r?.lines?.joinToString("") { it.text ?: "" } ?: ""
        val want = when {
            text.any { it in 'ぁ'..'ヺ' } -> "ja"
            text.any { it in '一'..'鿿' } -> "zh"
            text.isNotEmpty() -> "en"
            else -> null
        }
        return own.firstOrNull { want != null && it.lang.startsWith(want) } ?: own.firstOrNull { it.lang.startsWith("ja") } ?: own.first()
    }

    /** What the last [cues] got, for the diagnostics ("json3 HTTP 200 0 bytes, xml HTTP 200 0 bytes"). */
    @Volatile private var lastCues = ""

    private fun cues(url: String): List<Cue> {
        val u = if (url.contains("fmt=")) url else "$url&fmt=json3"
        val body = LyricsNet.get(u, 7000)
        val st1 = LyricsNet.lastStatus()
        val list = parseJson3(body)
        if (list.isNotEmpty()) return list
        val xml = LyricsNet.get(url, 7000)
        lastCues = "json3 HTTP $st1 " + (body?.length ?: 0) + " bytes, xml HTTP " + LyricsNet.lastStatus() + " " + (xml?.length ?: 0) + " bytes" +
            (if (url.contains("exp=xpe") || url.contains("&exp=")) ", asks for a proof token" else "")
        return parseXml(xml)
    }

    /** The watch page's "can this play here" answer ("OK", "LOGIN_REQUIRED: Sign in to confirm…"). */
    private fun playability(page: String): String {
        val p = jsonAfter(page, "ytInitialPlayerResponse")?.optJSONObject("playabilityStatus") ?: return "no player data"
        return p.optString("status", "?") + p.optString("reason", "").let { if (it.isEmpty()) "" else ": " + it.take(60) }
    }

    private fun lengthOf(page: String): Long {
        val o = jsonAfter(page, "ytInitialPlayerResponse") ?: return 0L
        return (o.optJSONObject("videoDetails")?.optString("lengthSeconds")?.toLongOrNull() ?: 0L) * 1000
    }

    // ---- parsing --------------------------------------------------------------------------------------------------

    /** The JSON object assigned after [name] in a page's scripts ("var ytInitialData = {...};"). */
    @JvmStatic
    fun jsonAfter(html: String?, name: String): JSONObject? {
        if (html == null) return null
        quoted(html, name)?.let { return it }
        var i = html.indexOf(name)
        while (i >= 0) {
            val eq = html.indexOf('=', i + name.length)
            val open = if (eq >= 0) html.indexOf('{', eq) else -1
            if (open >= 0 && html.substring(i + name.length, open).trim().let { it == "=" || it.isEmpty() || it.endsWith("=") }) {
                val end = matchingBrace(html, open)
                if (end > open) try { return JSONObject(html.substring(open, end + 1)) } catch (_: Exception) {}
            }
            i = html.indexOf(name, i + name.length)
        }
        return null
    }

    /** The phone page's form, `var ytInitialData = '\x7b\x22…'`: a string of the JSON with `\xHH` escapes. */
    private fun quoted(html: String, name: String): JSONObject? {
        var i = html.indexOf(name)
        while (i >= 0) {
            var k = i + name.length
            while (k < html.length && html[k] == ' ') k++
            if (k < html.length && html[k] == '=') {
                k++
                while (k < html.length && html[k] == ' ') k++
                if (k < html.length && html[k] == '\'') return try { unquote(html, k + 1) } catch (_: Exception) { null }
            }
            i = html.indexOf(name, i + name.length)
        }
        return null
    }

    private fun unquote(html: String, from: Int): JSONObject? {
        val sb = StringBuilder()
        var k = from
        while (k < html.length) {
            val c = html[k]
            if (c == '\'') return JSONObject(sb.toString())
            if (c == '\\' && k + 1 < html.length) {
                val n = html[k + 1]
                when {
                    n == 'x' && k + 3 < html.length -> { sb.append(html.substring(k + 2, k + 4).toInt(16).toChar()); k += 4 }
                    n == 'u' && k + 5 < html.length -> { sb.append(html.substring(k + 2, k + 6).toInt(16).toChar()); k += 6 }
                    else -> { sb.append(n); k += 2 }
                }
                continue
            }
            sb.append(c)
            k++
        }
        return null
    }

    private fun matchingBrace(s: String, open: Int): Int {
        var depth = 0
        var inStr = false
        var esc = false
        var i = open
        while (i < s.length) {
            val c = s[i]
            if (inStr) {
                if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false
            } else when (c) {
                '"' -> inStr = true
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return i }
            }
            i++
        }
        return -1
    }

    /** The videos on a search page, in its order. */
    @JvmStatic
    fun parseSearch(html: String?): List<Video> {
        val root = jsonAfter(html, "ytInitialData") ?: return emptyList()
        val out = ArrayList<Video>()
        walk(root) { k, o ->
            if (k != "videoRenderer") return@walk
            val id = o.optString("videoId", "")
            if (id.isEmpty()) return@walk
            val title = runsText(o.optJSONObject("title"))
            val channel = runsText(o.optJSONObject("ownerText")).ifEmpty { runsText(o.optJSONObject("longBylineText")) }
            val len = clockMs(o.optJSONObject("lengthText")?.optString("simpleText") ?: "")
            var verified = false
            val badges = o.optJSONArray("ownerBadges")
            if (badges != null) for (i in 0 until badges.length()) {
                val st = badges.optJSONObject(i)?.optJSONObject("metadataBadgeRenderer")?.optString("style") ?: ""
                if (st.contains("VERIFIED")) verified = true
            }
            out.add(Video(id, title, channel, len, verified))
        }
        return out.distinctBy { it.id }
    }

    /** The caption tracks a watch page lists. */
    @JvmStatic
    fun parseTracks(html: String?): List<CaptionTrack> {
        val root = jsonAfter(html, "ytInitialPlayerResponse") ?: return emptyList()
        val arr = root.optJSONObject("captions")?.optJSONObject("playerCaptionsTracklistRenderer")?.optJSONArray("captionTracks")
            ?: return emptyList()
        val out = ArrayList<CaptionTrack>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("baseUrl", "")
            if (!url.startsWith("https://www.youtube.com/") && !url.startsWith("/api/timedtext")) continue
            val full = if (url.startsWith("/")) BASE + url else url
            val vss = o.optString("vssId", "")
            out.add(CaptionTrack(o.optString("languageCode", ""), o.optString("kind", "") == "asr" || vss.startsWith("a."), full))
        }
        return out
    }

    private val NOT_LYRICS = Regex("^[\\s♪♫♬～~\\-–—\\[\\]()（）【】『』「」]*$|^[\\[(（【](音楽|music|음악|拍手|applause|박수|歓声)[\\])）】]$", RegexOption.IGNORE_CASE)

    private fun cueText(s: String): String = s.replace("\n", " ").replace(Regex("\\s+"), " ")
        .replace(Regex("^[♪♫♬\\s]+|[♪♫♬\\s]+$"), "").trim()

    /** "json3" captions: events with tStartMs, dDurationMs and segs[].utf8. */
    @JvmStatic
    fun parseJson3(body: String?): List<Cue> {
        if (body.isNullOrBlank() || !body.trimStart().startsWith("{")) return emptyList()
        val ev = try { JSONObject(body).optJSONArray("events") } catch (e: Exception) { null } ?: return emptyList()
        val out = ArrayList<Cue>()
        for (i in 0 until ev.length()) {
            val e = ev.optJSONObject(i) ?: continue
            val segs = e.optJSONArray("segs") ?: continue
            val sb = StringBuilder()
            for (j in 0 until segs.length()) sb.append(segs.optJSONObject(j)?.optString("utf8", "") ?: "")
            val text = cueText(sb.toString())
            if (text.isEmpty() || NOT_LYRICS.matches(text)) continue
            out.add(Cue(e.optLong("tStartMs", 0), e.optLong("dDurationMs", 0), text))
        }
        return out
    }

    private val XML_TEXT = Regex("<text[^>]*\\bstart=\"([0-9.]+)\"[^>]*?(?:\\bdur=\"([0-9.]+)\")?[^>]*>(.*?)</text>", RegexOption.DOT_MATCHES_ALL)

    /** The older XML captions: <text start="1.2" dur="3.4">…</text>. */
    @JvmStatic
    fun parseXml(body: String?): List<Cue> {
        if (body.isNullOrBlank()) return emptyList()
        val out = ArrayList<Cue>()
        for (m in XML_TEXT.findAll(body)) {
            val text = cueText(Lyrics.decodeHtmlEntities(Lyrics.decodeHtmlEntities(m.groupValues[3].replace(Regex("<[^>]+>"), ""))))
            if (text.isEmpty() || NOT_LYRICS.matches(text)) continue
            val st = (m.groupValues[1].toDoubleOrNull() ?: continue) * 1000
            val du = (m.groupValues[2].toDoubleOrNull() ?: 0.0) * 1000
            out.add(Cue(st.toLong(), du.toLong(), text))
        }
        return out
    }

    /** (original, Korean) by time: each original cue with the Korean cue that overlaps it most (at least half). */
    @JvmStatic
    fun pairCues(orig: List<Cue>, ko: List<Cue>): List<Array<String>> {
        val out = ArrayList<Array<String>>()
        for (o in orig) {
            if (Lyrics.hasHangul(o.text)) continue
            val oe = o.startMs + Math.max(1L, o.durMs)
            var best: Cue? = null
            var bestOv = 0L
            for (k in ko) {
                val ke = k.startMs + Math.max(1L, k.durMs)
                val ov = Math.min(oe, ke) - Math.max(o.startMs, k.startMs)
                if (ov > bestOv) { bestOv = ov; best = k }
            }
            val b = best ?: continue
            val shorter = Math.min(Math.max(1L, o.durMs), Math.max(1L, b.durMs))
            if (bestOv * 2 >= shorter && Lyrics.hasHangul(b.text)) out.add(arrayOf(o.text, b.text))
        }
        return out
    }

    private fun runsText(o: JSONObject?): String {
        if (o == null) return ""
        o.optString("simpleText", "").takeIf { it.isNotEmpty() }?.let { return it }
        val runs = o.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) sb.append(runs.optJSONObject(i)?.optString("text", "") ?: "")
        return sb.toString()
    }

    private fun clockMs(s: String): Long {
        val p = s.trim().split(":").mapNotNull { it.toLongOrNull() }
        if (p.isEmpty()) return 0L
        var sec = 0L
        for (x in p) sec = sec * 60 + x
        return sec * 1000
    }

    private fun walk(v: Any?, f: (String, JSONObject) -> Unit) {
        when (v) {
            is JSONObject -> for (k in v.keys()) {
                val c = v.opt(k)
                if (c is JSONObject) f(k, c)
                walk(c, f)
            }
            is JSONArray -> for (i in 0 until v.length()) walk(v.opt(i), f)
        }
    }

    // ---- "nothing there" memory -------------------------------------------------------------------------------------

    /** Forgets [trackId]'s "nothing there" memory and its once-a-run retry, so the next lookup asks again. */
    @JvmStatic
    fun forgetSong(trackId: String?) {
        if (trackId == null) return
        retried.remove(trackId)
        synchronized(missLock) {
            val m = loaded()
            if (m.keys.removeAll { it.startsWith(trackId + "\u0001") }) try {
                val o = JSONObject()
                for ((k, v) in m) o.put(k, v)
                missFile(null)?.writeText(o.toString())
            } catch (_: Exception) {}
        }
    }

    private fun missKey(id: String?, what: String) = (id ?: "") + "\u0001" + what

    private fun missFile(c: Context?): File? {
        dirForTest?.let { return File(it, MISS_FILE) }
        val ctx = c ?: Img.appContext ?: return null
        return File(ctx.cacheDir, MISS_FILE)
    }

    private fun loaded(): HashMap<String, Long> {
        misses?.let { return it }
        val m = HashMap<String, Long>()
        try {
            val f = missFile(null)
            if (f != null && f.exists()) {
                val o = JSONObject(f.readText())
                for (k in o.keys()) m[k] = o.optLong(k)
            }
        } catch (_: Exception) {}
        misses = m
        return m
    }

    /** Self test: this thread asks again even when an earlier answer was "nothing" (it would only say "not asked"). */
    private val probing = ThreadLocal<Boolean>()
    @JvmStatic fun probing(on: Boolean) { if (on) probing.set(true) else probing.remove() }

    private fun isMiss(key: String): Boolean = synchronized(missLock) {
        if (probing.get() == true) return false
        val at = loaded()[key] ?: return false
        System.currentTimeMillis() - at < MISS_TTL_MS
    }

    private fun miss(key: String) = synchronized(missLock) {
        val m = loaded()
        m[key] = System.currentTimeMillis()
        try {
            val o = JSONObject()
            for ((k, v) in m) o.put(k, v)
            missFile(null)?.writeText(o.toString())
        } catch (_: Exception) {}
    }
}
