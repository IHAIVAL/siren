package com.oneuibook.siren.next.lyrics

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * The official video's own captions on YouTube (ported from the old app, user 12-01 "유튜브에 공식이 있고 거기에 자막이
 * 있잖아"): its uploader's Korean captions as the translation, or its original-language captions as timed lyrics when
 * nobody had any. Only the artist's channel or a verified one, this title, about this length. The app's UA without
 * "(Android)" (0.9.53: YouTube sends a phone page to it).
 *
 * 3.0.1 (user 12-17 "유튜브 자막을 못가져오던데"): the caption addresses a watch page lists are served empty (HTTP 200,
 * no bytes) without a token made in YouTube's own player, so no video gave captions any more. [player] (the app:
 * [com.oneuibook.siren.next.ytm.YtmStream.details], the player API asked as a song's audio is) lists addresses that are
 * served as they are; the watch page is asked only when it gave no answer.
 */
class YouTube(private val http: LyricsHttp, internal val player: ((String) -> JSONObject?)? = null) {
    data class Video(val id: String, val title: String, val channel: String, val lengthMs: Long, val verified: Boolean)
    data class CaptionTrack(val lang: String, val auto: Boolean, val url: String)
    data class Cue(val startMs: Long, val durMs: Long, val text: String)
    /** A video's caption tracks and length, and where they were listed ([VIA_PLAYER], [VIA_PAGE]). */
    class Listed(val tracks: List<CaptionTrack>, val lengthMs: Long, val via: String)

    private fun get(url: String): String? = runCatching { http.get(url, HEADERS, 7000) }.getOrNull()

    fun videos(q: LyricsQuery): List<Video> {
        val body = searchPage(http, "${q.primary} ${q.alt ?: q.clean}") ?: run { FillWhy.failed("search: no answer"); return emptyList() }
        val all = parseSearch(body)
        return pick(all, q.primary, q.clean, q.alt, q.durationMs).also {
            if (it.isEmpty()) FillWhy.none("search: ${all.size} videos, none the artist's own of this title and length")
        }
    }

    /** [videoId]'s caption tracks: the player API's when it answers, else the watch page's; null when neither answered. */
    fun listed(videoId: String): Listed? {
        player?.let { ask -> runCatching { ask(videoId) }.getOrNull() }?.let { p -> return Listed(tracksOf(p), lengthOf(p), VIA_PLAYER) }
        return listedOnPage(videoId)
    }

    /** The tracks the video's watch page lists (their addresses want the player's token: [listed] asks the player API first). */
    fun listedOnPage(videoId: String): Listed? {
        val root = jsonAfter(get("$BASE/watch?v=$videoId&hl=ko"), "ytInitialPlayerResponse") ?: return null
        return Listed(tracksOf(root), lengthOf(root), VIA_PAGE)
    }

    /**
     * A track's cues, asked for as "json3" whatever format its address names (a native client's address names "srv3",
     * and a second `fmt` after it is not heard), else in the address's own format.
     */
    fun cues(url: String): List<Cue> {
        parseJson3(get(withFormat(url, "json3"))).takeIf { it.isNotEmpty() }?.let { return it }
        return parseXml(get(url))
    }

    /** The uploader's own track in the lyrics' language (never Korean); null when there is none. */
    fun originalTrack(tracks: List<CaptionTrack>, r: Lyrics?): CaptionTrack? {
        val own = tracks.filter { !it.auto && !it.lang.startsWith("ko") }
        if (own.isEmpty()) return null
        val text = r?.lines?.joinToString("") { it.text } ?: ""
        val want = when {
            text.any { it in 'ぁ'..'ヺ' } -> "ja"
            text.any { it in '一'..'鿿' } -> "zh"
            text.isNotEmpty() -> "en"
            else -> null
        }
        return own.firstOrNull { want != null && it.lang.startsWith(want) } ?: own.firstOrNull { it.lang.startsWith("ja") } ?: own.first()
    }

    /**
     * One video's captions: on [base] its Korean lines when they pair with it, with no [base] the captions as synced
     * lyrics (with their Korean lines when [wantKo]); null when the video has none that fit.
     */
    fun fromVideo(v: Video, base: Lyrics?, wantKo: Boolean): Lyrics? {
        val l = listed(v.id) ?: run { FillWhy.failed("video ${v.id}: no answer about its captions"); return null }
        val tracks = l.tracks
        val ko = if (wantKo) tracks.firstOrNull { !it.auto && it.lang.startsWith("ko") } else null
        val orig = originalTrack(tracks, base)
        // (captions listed that come empty are not "this video has none": asked again at the next lookup)
        fun empty(t: CaptionTrack) = FillWhy.failed("video ${v.id}: its ${t.lang} captions are listed (${l.via}) but came empty")
        if (base != null) {
            if (ko == null) { FillWhy.none("video ${v.id}: no Korean captions (" + langs(tracks) + ")"); return null }
            val kc = cues(ko.url)
            if (kc.isEmpty()) { empty(ko); return null }
            // by their text: the uploader's captions in the song's own language pair the Korean ones with the lyrics' lines
            val pairs = if (orig != null) pairCues(cues(orig.url), kc) else emptyList()
            if (pairs.size >= 3) enough(base, pairs)?.let { return it.copy(source = join("YouTube", base.source)) }
            // by their times: no captions in the song's language, or theirs are cut another way than the lyrics' lines
            byTime(base, kc)?.let { return it.copy(source = join("YouTube", base.source)) }
            FillWhy.none("video ${v.id}: its Korean captions fit the lyrics neither by text nor by time")
            return null
        }
        if (orig == null) { FillWhy.none("video ${v.id}: no captions of its uploader's (" + langs(tracks) + ")"); return null }
        val oc = cues(orig.url)
        if (oc.isEmpty()) { empty(orig); return null }
        if (oc.size < 4) { FillWhy.none("video ${v.id}: ${oc.size} caption lines only"); return null }
        val pairs = if (ko != null) pairCues(oc, cues(ko.url)) else emptyList()
        val len = if (v.lengthMs > 0) v.lengthMs else l.lengthMs
        return Lyrics(oc.map { c -> Line(c.startMs, c.startMs + c.durMs, c.text, null, pairs.firstOrNull { it.orig == c.text }?.ko) }, true, "YouTube", len)
    }

    companion object {
        /** "https://youtu.be/ID", "…youtube.com/watch?v=ID", "/shorts/ID", "/live/ID", "/embed/ID" → ID; null otherwise. */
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

        private const val BASE = "https://www.youtube.com"
        /** The app's name without "(Android)": YouTube sends a phone page (m.youtube.com, no `videoRenderer`) to it (0.9.53). */
        private val HEADERS = mapOf("Accept-Language" to "ko-KR,ko;q=0.9", "User-Agent" to "SirenNext")

        /**
         * YouTube's search page for [query], the desktop one [parseSearch] reads; null when it did not answer. One search
         * for the captions and the lyric video reading (3.0.0, back shot: the reading's own search went out with the app's
         * default UA, was sent to m.youtube.com and found 0 videos for every song).
         */
        fun searchPage(http: LyricsHttp, query: String, timeoutMs: Int = 7000): String? =
            runCatching { http.get("$BASE/results?search_query=" + URLEncoder.encode(query, "UTF-8") + "&hl=ko", HEADERS, timeoutMs) }.getOrNull()

        const val VIA_PLAYER = "player API"
        const val VIA_PAGE = "watch page"

        fun lengthOf(page: String): Long = lengthOf(jsonAfter(page, "ytInitialPlayerResponse"))

        /** The video's length in a player answer (the player API's, or a watch page's `ytInitialPlayerResponse`). */
        fun lengthOf(player: JSONObject?): Long = (player?.optJSONObject("videoDetails")?.optString("lengthSeconds")?.toLongOrNull() ?: 0L) * 1000

        /** [url] asking for captions in [fmt]: its own `fmt` replaced, or one added. */
        fun withFormat(url: String, fmt: String): String =
            if (FMT.containsMatchIn(url)) url.replace(FMT) { it.groupValues[1] + "fmt=" + fmt } else "$url&fmt=$fmt"

        private val FMT = Regex("([?&])fmt=[^&#]*")

        /** "ko, en, ja (auto)": the tracks' languages for a trail line. */
        fun langs(tracks: List<CaptionTrack>): String =
            if (tracks.isEmpty()) "no captions" else tracks.joinToString(", ") { it.lang + if (it.auto) " (auto)" else "" }

        private val NOT_OFFICIAL = Regex("(?i)cover|歌ってみた|弾いてみた|reaction|リアクション|karaoke|カラオケ|piano|instrumental|off vocal|커버|반응")

        fun pick(all: List<Video>, artist: String, clean: String, alt: String?, durMs: Long): List<Video> {
            val out = ArrayList<Pair<Int, Video>>()
            for (v in all) {
                if (NOT_OFFICIAL.containsMatchIn(v.title) && !NOT_OFFICIAL.containsMatchIn(clean)) continue
                val nt = LyricsText.norm(v.title)
                val titled = listOfNotNull(clean, alt).any { val n = LyricsText.norm(it); n.isNotEmpty() && nt.contains(n) }
                if (!titled) continue
                val ownChannel = LyricsText.sameArtist(artist, v.channel.removeSuffix(" - Topic")) && !v.channel.endsWith(" - Topic")
                if (!ownChannel && !v.verified) continue
                // a music video may run longer than the recording (an intro, a scene after the song), not much shorter
                if (durMs > 0 && v.lengthMs > 0 && (v.lengthMs < durMs - 15_000 || v.lengthMs > durMs + 150_000)) continue
                var score = (if (ownChannel) 4 else 0) + (if (v.verified) 2 else 0)
                if (durMs > 0 && v.lengthMs > 0 && Math.abs(v.lengthMs - durMs) <= 5000) score += 1
                out.add(score to v)
            }
            return out.sortedByDescending { it.first }.map { it.second }
        }

        // ---- parsing --------------------------------------------------------------------------------------------------

        /** The JSON object assigned after [name] in a page's scripts ("var ytInitialData = {...};"). */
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
        fun parseTracks(html: String?): List<CaptionTrack> = tracksOf(jsonAfter(html, "ytInitialPlayerResponse"))

        /** The caption tracks a player answer lists (the player API's, or a watch page's `ytInitialPlayerResponse`). */
        fun tracksOf(root: JSONObject?): List<CaptionTrack> {
            val arr = root?.optJSONObject("captions")?.optJSONObject("playerCaptionsTracklistRenderer")?.optJSONArray("captionTracks")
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

        private val XML_CUE = Regex("<(text|p)\\b([^>]*)>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
        private fun attr(attrs: String, name: String): Double? = Regex("(?:^|\\s)$name=\"([0-9.]+)\"").find(attrs)?.groupValues?.get(1)?.toDoubleOrNull()

        /**
         * The XML captions: the older <text start="1.2" dur="3.4">…</text> (seconds) and "srv3", the format a native
         * client's address names, <p t="1200" d="3400">…</p> (ms; a line's words may be <s> pieces inside it).
         */
        fun parseXml(body: String?): List<Cue> {
            if (body.isNullOrBlank()) return emptyList()
            val out = ArrayList<Cue>()
            for (m in XML_CUE.findAll(body)) {
                val srv3 = m.groupValues[1] == "p"
                val attrs = m.groupValues[2]
                val text = cueText(Html.decode(Html.decode(m.groupValues[3].replace(Regex("<[^>]+>"), ""))))
                if (text.isEmpty() || NOT_LYRICS.matches(text)) continue
                val k = if (srv3) 1.0 else 1000.0
                val st = (attr(attrs, if (srv3) "t" else "start") ?: continue) * k
                val du = (attr(attrs, if (srv3) "d" else "dur") ?: 0.0) * k
                out.add(Cue(st.toLong(), du.toLong(), text))
            }
            return out
        }

        /** (original, Korean) by time: each original cue with the Korean cue that overlaps it most (at least half). */
        fun pairCues(orig: List<Cue>, ko: List<Cue>): List<PageLine> {
            val out = ArrayList<PageLine>()
            for (o in orig) {
                if (LyricsText.hasHangul(o.text)) continue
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
                if (bestOv * 2 >= shorter && LyricsText.hasHangul(b.text)) out.add(PageLine(o.text, b.text))
            }
            return out
        }

        /** How far into a video the song may start later (an intro) or earlier than the recording, for [byTime]. */
        const val SHIFT_LATE_MS = 90_000L
        const val SHIFT_EARLY_MS = 15_000L
        /** A cue starts "with" a line when their starts are this close under the shift. */
        const val NEAR_MS = 500L
        /** The share of the cues (or of the lines, when they are fewer) that must start with a line. */
        const val FIT = 0.6f

        /**
         * Korean caption cues on synced lyrics by their times (3.0.1: an official video with Korean captions and none in
         * the song's own language, as 米津玄師 Lemon's en / zh / ko, gave nothing: only the text of the original-language
         * captions paired the Korean ones with the lyrics). A video may start the song later than the recording (an
         * intro), so first the one shift under which the most cues start with a line ([NEAR_MS]); then every line not in
         * Korean takes the cues that start within it. Null when under no shift [FIT] of them start with a line (another
         * cut of the song, captions that are not its lyrics), or the lyrics' own times are borrowed ([Lyrics.loose]).
         */
        fun byTime(base: Lyrics, ko: List<Cue>): Lyrics? {
            if (!base.synced || base.loose) return null
            val idx = base.lines.indices.filter { i -> base.lines[i].let { it.startMs >= 0 && !it.credit && it.text.any(Char::isLetter) } }
            val cues = ko.filter { LyricsText.hasHangul(it.text) }.sortedBy { it.startMs }
            val fewer = minOf(idx.size, cues.size)
            if (fewer < 5) return null
            val starts = LongArray(idx.size) { base.lines[idx[it]].startMs }
            if ((1 until starts.size).any { starts[it] < starts[it - 1] }) return null
            // the shift: of every cue-to-line difference in range, the middle of the fullest run NEAR_MS wide
            val diffs = ArrayList<Long>()
            for (c in cues) for (st in starts) (c.startMs - st).let { if (it in -SHIFT_EARLY_MS..SHIFT_LATE_MS) diffs.add(it) }
            if (diffs.isEmpty()) return null
            diffs.sort()
            var from = 0; var n = 0; var j = 0
            for (i in diffs.indices) {
                while (diffs[i] - diffs[j] > NEAR_MS) j++
                if (i - j + 1 > n) { n = i - j + 1; from = j }
            }
            val shift = diffs[from + n / 2]
            fun near(c: Cue): Boolean {
                val t = c.startMs - shift
                var k = starts.binarySearch(t)
                if (k < 0) k = -k - 1
                return (k < starts.size && starts[k] - t <= NEAR_MS) || (k > 0 && t - starts[k - 1] <= NEAR_MS)
            }
            if (cues.count(::near) < maxOf(5, Math.ceil((fewer * FIT).toDouble()).toInt())) return null
            // each line's cues: those starting from just before it to just before the next line (its own end when that is known)
            val out = base.lines.toMutableList()
            var laid = 0
            var c = 0
            for (k in idx.indices) {
                val line = base.lines[idx[k]]
                val lo = starts[k] - NEAR_MS
                var hi = if (k + 1 < idx.size) starts[k + 1] - NEAR_MS else Long.MAX_VALUE
                if (line.explicitEnd && line.endMs > line.startMs) hi = minOf(hi, line.endMs + NEAR_MS)
                else if (k + 1 == idx.size) hi = starts[k] + LAST_LINE_MS
                while (c < cues.size && cues[c].startMs - shift < lo) c++
                val mine = ArrayList<String>()
                while (c < cues.size && cues[c].startMs - shift < hi) { mine.add(cues[c].text); c++ }
                if (mine.isEmpty() || LyricsText.hasHangul(line.text)) continue
                out[idx[k]] = line.copy(trans = mine.joinToString(" "))
                laid++
            }
            return if (laid >= 3) base.copy(lines = out) else null
        }

        /** The last line takes cues for this long when its end is not known. */
        private const val LAST_LINE_MS = 10_000L

        /** The Korean captions of a video known to have them, for [probe]: 米津玄師 Lemon's official video. */
        const val PROBE_VIDEO = "SX_ViT4Ra7k"

        /**
         * The self test's look at the captions (3.0.1): a known video's tracks and Korean cues by the player API (the way
         * they are read) and by its watch page (the way they were read, served empty since YouTube wants its player's
         * token). FAIL when the player API's way gives no cues.
         */
        fun probe(yt: YouTube, clients: () -> String? = { null }): VideoOcr.Probe {
            fun look(l: Listed?): Pair<Int, String> {
                if (l == null) return -1 to "no answer"
                val ko = l.tracks.firstOrNull { !it.auto && it.lang.startsWith("ko") } ?: return 0 to "${l.tracks.size} tracks (${langs(l.tracks)}), none Korean"
                val n = yt.cues(ko.url).size
                return n to "${l.tracks.size} tracks (${langs(l.tracks)}), Korean cues $n" + if (n == 0) " (served empty)" else ""
            }
            val asked = yt.player?.let { ask -> runCatching { ask(PROBE_VIDEO) }.getOrNull()?.let { Listed(tracksOf(it), lengthOf(it), VIA_PLAYER) } }
            val (byPlayer, playerLine) = look(asked)
            val (byPage, pageLine) = look(yt.listedOnPage(PROBE_VIDEO))
            val detail = "$VIA_PLAYER: $playerLine" + (clients()?.let { " [$it]" } ?: "") + "\n$VIA_PAGE: $pageLine"
            return when {
                byPlayer > 0 -> VideoOcr.Probe("PASS", "$byPlayer Korean cues by the $VIA_PLAYER" + (if (byPage > 0) "" else ", the $VIA_PAGE's: " + if (byPage < 0) "no answer" else "none"), detail)
                byPage > 0 -> VideoOcr.Probe("WARN", "the $VIA_PLAYER gave none, $byPage Korean cues by the $VIA_PAGE", detail)
                else -> VideoOcr.Probe("FAIL", "no Korean cues either way", detail)
            }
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


    }
}

/** YouTube as a fill source (after the web and Namuwiki, before Genius). */
class YouTubeFill(private val yt: YouTube) : FillSource {
    override val id = "youtube"

    override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? {
        // (3.0.1: a video whose captions could not be read this time is not "nothing there": one such among them and
        // the song is asked again at the next lookup, [FillWhy.failed])
        var unread: FillWhy.Why? = null
        var last: FillWhy.Why? = null
        // (old LyricsYouTube: a video of another length gives its timing loosely, LyricsBorrow)
        for (v in yt.videos(q).take(2)) {
            yt.fromVideo(v, base, wantKo)?.let { return if (base == null) it.copy(loose = LyricsBorrow.otherLength(q.durationMs, it.srcDurationMs)) else it }
            FillWhy.take()?.let { last = it; if (it.flaky && unread == null) unread = it }
        }
        (unread ?: last)?.let { if (it.flaky) FillWhy.failed(it.text) else FillWhy.none(it.text) }
        return null
    }
}
