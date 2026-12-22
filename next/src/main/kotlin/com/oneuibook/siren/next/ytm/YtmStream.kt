package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Quality
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/*
 * A YouTube Music song's audio, played straight from YouTube (user 12-12 13:28 KST "직접받기 bichird 참고"; CLAUDE.md's
 * exception to "스트리밍 음원 추출"). The approach, not the code, follows BitChord (GPL-3.0, nothing copied): ask the
 * player API as a native app client that answers with plain addresses, fetch the bytes dressed as that same client, and
 * fetch them in small ranges ([YtmRange]).
 *
 * The limits: play only (nothing is written to a file; the bytes live in the player's memory buffer), signed out (no
 * cookie, no account, nobody's token), DRM-protected formats skipped, no proxy or VPN, and no signature deciphering: a
 * format whose address needs it is passed over. Addresses are never logged or put in a report.
 */

/** One audio-only format of a video, as a player answer gave it. [url] is never written to a log or a report. */
data class YtmAudio(
    val videoId: String,
    val url: String,
    val itag: Int,
    val mime: String,
    val kbps: Int,
    val bytes: Long,
    val khz: Float,
    val durationMs: Long,
    /** The client that asked ("ANDROID_VR 1.65.10"), and the User-Agent the bytes must be fetched with. */
    val client: String,
    val ua: String,
    /** When YouTube stops serving [url] (wall clock ms). */
    val expiresAtMs: Long,
    /** When it was asked for (wall clock ms). */
    val askedAtMs: Long = 0,
    /** Other headers the bytes must be fetched with (an InnerTubeX answer's; never a cookie). */
    val headers: Map<String, String> = emptyMap(),
) {
    val codec: String get() = when {
        mime.contains("mp4a.40.2") -> "AAC"
        mime.contains("mp4a") -> "HE-AAC"
        mime.contains("opus") -> "Opus"
        else -> mime.substringAfter('/').substringBefore(';').uppercase()
    }

    fun quality(): Quality = Quality(codec, kbps, 0, khz)

    /** "itag 140 AAC 130kbps 44.1kHz, 3449447 bytes, ANDROID_VR 1.65.10": no address. */
    fun describe(): String = "itag $itag $codec ${kbps}kbps ${Quality.khzText(khz)}, $bytes bytes, $client"
}

/** The player API, asked signed out, and the audio picked from its answer. Network calls block: a worker thread. */
object YtmStream {
    const val YT = "https://www.youtube.com"
    const val PLAYER_URL = "$YT/youtubei/v1/player?prettyPrint=false"

    /** A video id: 11 of A–Z a–z 0–9 _ -. */
    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

    /** A cached address is used up to this long before YouTube's expiry. */
    const val EXPIRY_MARGIN_MS = 10 * 60_000L

    /** A native client and its User-Agent (the bytes are refused or crawl when the fetch is dressed otherwise). */
    class Client(val name: String, val version: String, val ua: String, val extra: Map<String, Any>, val id: Int) {
        val label: String get() = "$name $version"
    }

    private val VR_EXTRA = mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "androidSdkVersion" to 32, "osName" to "Android", "osVersion" to "12L")

    private val IOS_EXTRA = mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.3.2.22D82")

    /**
     * The clients asked, in turn, until one gives a playable audio format. All three answered with plain addresses for
     * every audio format from the cloud on 12-12 once a visitor id went with the request ([visitorData]); IOS 20.10.4 is
     * the one that answered on the user's phone when the VR client was asked to sign in (self test 12-12 17:29 KST).
     */
    val CLIENTS = listOf(
        Client("ANDROID_VR", "1.65.10", "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip", VR_EXTRA, 28),
        Client("ANDROID_VR", "1.43.32", "com.google.android.apps.youtube.vr.oculus/1.43.32 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/107.0.5284.2)", VR_EXTRA, 28),
        Client("IOS", "20.10.4", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)", IOS_EXTRA, 5),
    )

    const val VISITOR_URL = "$YT/youtubei/v1/visitor_id?prettyPrint=false"

    /** A visitor id is kept this long before a new one is asked for. */
    const val VISITOR_MS = 6 * 3_600_000L

    @Volatile private var visitor: String? = null
    @Volatile private var visitorAt = 0L

    /**
     * b92 (user 12-12 23:32 KST "재생 시작을 못한대"): from the user's phone YouTube answers a player request that carries
     * no visitor id with LOGIN_REQUIRED "로그인하여 봇이 아님을 확인하세요" (both VR clients, self test 17:29 KST). An
     * anonymous visitor id (no account, no cookie) lets the same request through (cloud 12-12: LOGIN_REQUIRED without,
     * OK with, VR and IOS). Sending it was approved by the user (card 12-12 23:39 KST "봇 확인 우회를 직접 승인").
     * Kept [VISITOR_MS]; [fresh]: asked again. Null when YouTube gave none.
     */
    fun visitorData(fresh: Boolean = false): String? {
        val now = clock()
        if (!fresh) visitor?.let { if (now - visitorAt < VISITOR_MS) return it }
        val body = JSONObject().put("context", JSONObject().put("client", JSONObject()
            .put("clientName", "WEB").put("clientVersion", "2.20260708.00.00").put("hl", "ko").put("gl", "KR")))
        val v = try {
            val r = http.request("POST", VISITOR_URL, linkedMapOf("Content-Type" to "application/json", "Origin" to YT), body.toString())
            if (r.code != 200) null else JSONObject(r.body).optJSONObject("responseContext")?.optString("visitorData", "")?.ifEmpty { null }
        } catch (e: Exception) { null }
        if (v != null) { visitor = v; visitorAt = now }
        return v ?: visitor
    }

    /** Why the last song that could not be played failed: each client's answer line (the self test shows it). No address. */
    @Volatile var lastMiss: String? = null
        private set

    /** The network seam (tests answer from fixtures) and the wall clock. */
    @Volatile var http: Http = UrlHttp
    @Volatile var clock: () -> Long = System::currentTimeMillis
    /** The media fetch the 1 MB check ([reaches]) and the probe use (tests fake it). */
    @Volatile var fetch: (url: String, ua: String, from: Long, to: Long) -> ByteArray = YtmRange::httpsFetch

    /**
     * b97 (user 12-13 "유튜브 뮤직 1분 넘어가면 끊기는거였네"): some clients' addresses serve the first megabyte and refuse
     * every range after it (BitChord's measured "CDN 403 after 1 MiB"; at ~130 kbps that is the minute the song stopped
     * at). So, as BitChord does (its approach, no code), an address is trusted only after one full-size range from past
     * that point came back; a client refused there, or later while playing ([noteBreak]), is passed over for that song.
     */
    const val AUTH_BOUNDARY = 1024L * 1024

    /** A client refused for a song is passed over for it this long ("$videoId|$client" → until). */
    const val REFUSED_MS = 20 * 60_000L

    /** A client refused for any song is asked after the others this long (client → until). */
    const val DEMOTED_MS = 30 * 60_000L

    private val refused = ConcurrentHashMap<String, Long>()
    private val demoted = ConcurrentHashMap<String, Long>()

    /** The last stream that broke while playing: where, how, which client. No address. */
    @Volatile var lastBreak: String? = null
        private set

    private val types = ConcurrentHashMap<String, String>()

    /** What YouTube Music said [videoId] is ([YtmItem.videoType]), noted when it is queued. */
    fun noteType(videoId: String, type: String) { if (type.isNotEmpty() && isVideoId(videoId)) types[videoId] = type }

    /** [videoId]'s type as noted, "" when unknown. */
    fun typeOf(videoId: String): String = types[videoId].orEmpty()

    /** A type in words: "song (official audio)", "official music video", "upload", or the raw value. */
    fun typeWords(type: String): String = when (type) {
        "MUSIC_VIDEO_TYPE_ATV" -> "YouTube Music song (official audio)"
        "MUSIC_VIDEO_TYPE_OMV" -> "official music video"
        "MUSIC_VIDEO_TYPE_UGC" -> "user upload (YouTube video)"
        "" -> "unknown (YouTube Music did not say)"
        else -> type.removePrefix("MUSIC_VIDEO_TYPE_").lowercase()
    }

    private val cache = ConcurrentHashMap<String, YtmAudio>()

    fun isVideoId(id: String): Boolean = VIDEO_ID.matches(id)

    /** Only https addresses on YouTube's media hosts are fetched. */
    fun isAllowedMediaUrl(url: String): Boolean {
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        val host = u.host?.lowercase() ?: return false
        return u.scheme == "https" && host.endsWith(".googlevideo.com")
    }

    /** One client's answer: its HTTP code (-1: none), playability, and the audio it offers, best first. */
    class Answer(val client: String, val http: Int, val status: String, val reason: String, val audio: List<YtmAudio>, val error: String? = null) {
        /** "ANDROID_VR 1.65.10: HTTP 200 OK, 4 audio formats (best itag 140 AAC 130kbps …)": no address. */
        fun line(): String = client + ": " + when {
            error != null -> "no answer ($error)"
            http != 200 -> "HTTP $http"
            else -> "HTTP 200 " + status.ifEmpty { "?" } + (if (reason.isNotEmpty()) " (" + reason.take(80) + ")" else "") +
                ", " + audio.size + " audio formats" + (audio.firstOrNull()?.let { " (best " + it.describe() + ")" } ?: "")
        }
    }

    /** The player request for [videoId] as [c], with [visitor] (an anonymous visitor id, [visitorData]) when there is one. */
    private fun post(videoId: String, c: Client, visitor: String?): com.oneuibook.siren.next.spotify.HttpResponse {
        require(isVideoId(videoId)) { "not a video id" }
        val client = JSONObject().put("clientName", c.name).put("clientVersion", c.version).put("hl", "ko").put("gl", "KR")
        for ((k, v) in c.extra) client.put(k, v)
        if (visitor != null) client.put("visitorData", visitor)
        val body = JSONObject().put("context", JSONObject().put("client", client)).put("videoId", videoId)
            .put("contentCheckOk", true).put("racyCheckOk", true)
        // (no Cookie, Authorization or X-Goog-AuthUser: signed out, always)
        val headers = linkedMapOf("Content-Type" to "application/json", "User-Agent" to c.ua, "Origin" to YT,
            "X-YouTube-Client-Name" to c.id.toString(), "X-YouTube-Client-Version" to c.version)
        if (visitor != null) headers["X-Goog-Visitor-Id"] = visitor
        return http.request("POST", PLAYER_URL, headers, body.toString())
    }

    /** [videoId]'s answer from [c], with [visitor] (an anonymous visitor id, [visitorData]) when there is one. */
    fun ask(videoId: String, c: Client, visitor: String? = null): Answer {
        require(isVideoId(videoId)) { "not a video id" }
        val r = try {
            post(videoId, c, visitor)
        } catch (e: Exception) {
            return Answer(c.label, -1, "", "", emptyList(), e.javaClass.simpleName)
        }
        if (r.code != 200) return Answer(c.label, r.code, "", "", emptyList())
        val p = try { JSONObject(r.body) } catch (e: Exception) { return Answer(c.label, 200, "", "", emptyList(), "not JSON") }
        val ps = p.optJSONObject("playabilityStatus")
        val status = ps?.optString("status", "") ?: ""
        val audio = if (status == "OK") pick(p, videoId, c, clock()) else emptyList()
        return Answer(c.label, 200, status, ps?.optString("reason", "") ?: "", audio)
    }

    /**
     * The answer's audio-only formats that can be played as they are, best first: AAC-LC (every phone decodes it in
     * hardware; the plan's "AAC 우선"), then Opus, then HE-AAC, each by bitrate. Passed over: a format without a plain
     * address (a signature to decipher), with DRM, a dynamic-range-compressed copy, and a dubbed (non-default) track.
     */
    fun pick(player: JSONObject, videoId: String, c: Client, now: Long): List<YtmAudio> {
        val sd = player.optJSONObject("streamingData") ?: return emptyList()
        val arr = sd.optJSONArray("adaptiveFormats") ?: return emptyList()
        val expires = now + (sd.optString("expiresInSeconds", "").toLongOrNull() ?: 21_540L) * 1000L
        val lengthMs = (player.optJSONObject("videoDetails")?.optString("lengthSeconds")?.toLongOrNull() ?: 0L) * 1000L
        val out = ArrayList<YtmAudio>()
        for (i in 0 until arr.length()) {
            val f = arr.optJSONObject(i) ?: continue
            val mime = f.optString("mimeType", "")
            val url = f.optString("url", "")
            if (!mime.startsWith("audio/") || url.isEmpty() || !isAllowedMediaUrl(url)) continue
            if (f.has("drmFamilies") || f.optString("drmFamily").isNotEmpty()) continue
            if (f.optBoolean("isDrc", false)) continue
            f.optJSONObject("audioTrack")?.let { t -> if (t.has("audioIsDefault") && !t.optBoolean("audioIsDefault")) continue }
            val bytes = f.optString("contentLength", "").toLongOrNull() ?: 0L
            if (bytes <= 0L) continue
            val dur = f.optString("approxDurationMs", "").toLongOrNull() ?: lengthMs
            val bps = if (f.has("averageBitrate")) f.optInt("averageBitrate") else f.optInt("bitrate")
            val khz = (f.optString("audioSampleRate", "").toIntOrNull() ?: 0) / 1000f
            out.add(YtmAudio(videoId, url, f.optInt("itag"), mime, (bps + 500) / 1000, bytes, khz, dur, c.label, c.ua, expires))
        }
        fun rank(a: YtmAudio) = when {
            a.mime.contains("mp4a.40.2") -> 0
            a.mime.contains("opus") -> 1
            else -> 2
        }
        return out.sortedWith(compareBy<YtmAudio> { rank(it) }.thenByDescending { it.kbps })
    }

    /** What [details] learnt at its last call: each client's answer in a line ("ANDROID_VR 1.65.10: OK"). No address. */
    @Volatile var lastDetails: String? = null
        private set

    /**
     * What the player API says about [videoId] beside its audio (3.0.1, user 12-17 "유튜브 자막을 못가져오던데": the caption
     * tracks a watch page lists are served empty without a token made in YouTube's own player, the ones a native client's
     * answer lists are served as they are): the first of [CLIENTS]' answers that says OK, asked as a song's audio is
     * (signed out, the visitor id, a new one once when asked to sign in), with its `streamingData` taken out. Null when
     * no client said OK. Network: a worker thread.
     */
    fun details(videoId: String): JSONObject? {
        if (!isVideoId(videoId)) return null
        var vd = visitorData()
        var renewed = false
        val lines = ArrayList<String>()
        fun one(c: Client): JSONObject? {
            val r = try { post(videoId, c, vd) } catch (e: Exception) { lines.add(c.label + ": no answer (" + e.javaClass.simpleName + ")"); return null }
            if (r.code != 200) { lines.add(c.label + ": HTTP " + r.code); return null }
            return try { JSONObject(r.body) } catch (e: Exception) { lines.add(c.label + ": not JSON"); null }
        }
        fun status(p: JSONObject?) = p?.optJSONObject("playabilityStatus")?.optString("status", "").orEmpty()
        try {
            for (c in CLIENTS) {
                var p = one(c)
                if (status(p) == "LOGIN_REQUIRED" && !renewed) {
                    renewed = true
                    visitorData(fresh = true)?.let { if (it != vd) { vd = it; p = one(c) } }
                }
                if (p != null) lines.add(c.label + ": " + status(p).ifEmpty { "?" })
                if (status(p) == "OK") return p!!.also { it.remove("streamingData") }
            }
            return null
        } finally {
            lastDetails = lines.joinToString("; ")
        }
    }

    /**
     * The audio to play for [videoId]: the remembered one while its address is good for [EXPIRY_MARGIN_MS] more, else
     * each client in turn ([fresh]: ask again, the address was refused). Null when no client gave a playable format.
     * [itag]: the format a playing song already reads (a new address for the same bytes mid-song), when offered.
     */
    fun resolve(videoId: String, fresh: Boolean = false, itag: Int = 0): YtmAudio? {
        if (!isVideoId(videoId)) return null
        // (the player and the quality line ask at once when a song starts: one asks, the other takes its answer)
        val asked = clock()
        synchronized(locks.computeIfAbsent(videoId) { Any() }) {
            cache[videoId]?.let { if ((!fresh || it.askedAtMs >= asked) && it.expiresAtMs - EXPIRY_MARGIN_MS > clock() && (itag == 0 || it.itag == itag)) return it }
            return ask(videoId, itag)
        }
    }

    private val locks = ConcurrentHashMap<String, Any>()

    /** [CLIENTS], those refused for some song lately asked last. */
    private fun order(): List<Client> {
        val now = clock()
        demoted.entries.removeIf { it.value <= now }
        return CLIENTS.sortedBy { if (demoted.containsKey(it.label)) 1 else 0 }
    }

    private fun isRefused(videoId: String, c: String): Boolean {
        val until = refused["$videoId|$c"] ?: return false
        if (until > clock()) return true
        refused.remove("$videoId|$c")
        return false
    }

    private fun refuse(videoId: String, c: String) {
        val now = clock()
        refused["$videoId|$c"] = now + REFUSED_MS
        demoted[c] = now + DEMOTED_MS
    }

    /**
     * Whether [a]'s bytes past [AUTH_BOUNDARY] come: one range as large as a play fetches ([YtmRange.CHUNK]) from there
     * (from the start when the file is shorter). Null: they came, or the network failed (nothing learnt, the address is
     * tried). Else why not ("HTTP 403 at 1024 KB").
     */
    fun reaches(a: YtmAudio, got: (from: Long, bytes: ByteArray) -> Unit = { _, _ -> }): String? {
        val from = if (a.bytes > AUTH_BOUNDARY + YtmRange.CHUNK) AUTH_BOUNDARY else 0L
        val to = minOf(a.bytes, from + YtmRange.CHUNK) - 1
        return try {
            val b = fetch(a.url, a.ua, from, to)
            val n = b.size
            if (n.toLong() == to - from + 1) { got(from, b); null } else "short range at ${from / 1024} KB ($n of ${to - from + 1} bytes)"
        } catch (e: YtmFetchError) {
            if (e.code in YtmRange.REFUSED) "HTTP ${e.code} at ${from / 1024} KB" else null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 2.8.5 (user 12-13 "유튜브 뮤직 관련 프로세스 반응속도만 좀 더 빨라졌으면", "걍 유튜브 뮤직 컨텐츠를 누르고 재생까지
     * 오래걸림"). Before a song's first sound two ranges of [YtmRange.CHUNK] came one after the other: the one past the
     * first megabyte ([reaches], thrown away once it had come), then the song's first one, asked by the player. Now the
     * first range is fetched while the other is checked ([headRunner]), and both are handed to the player with the
     * address ([head]): the check costs the start nothing, and its range is not fetched a second time.
     */
    private fun checked(a: YtmAudio): String? {
        val kept = HashMap<Long, java.util.concurrent.CompletableFuture<ByteArray>>()
        val run = headRunner
        if (run != null && a.bytes > AUTH_BOUNDARY + YtmRange.CHUNK) {
            val f = java.util.concurrent.CompletableFuture<ByteArray>()
            kept[0L] = f
            val get = fetch
            runCatching { run.execute { try { f.complete(get(a.url, a.ua, 0L, YtmRange.CHUNK - 1L)) } catch (e: Throwable) { f.completeExceptionally(e) } } }
                .onFailure { kept.remove(0L) }
        }
        val why = reaches(a) { from, bytes -> kept[from] = java.util.concurrent.CompletableFuture.completedFuture(bytes) }
        if (why != null) return why
        if (kept.isNotEmpty()) synchronized(heads) { heads[a.url] = kept }
        return null
    }

    /** Runs the first range's fetch beside the check ([checked]); null: not fetched ahead (the stream tests count the fetches). */
    @Volatile var headRunner: java.util.concurrent.Executor? = java.util.concurrent.Executors.newFixedThreadPool(2) { r -> Thread(r, "siren-ytm-head").apply { isDaemon = true } }

    /** The ranges fetched with an address before its first sound, by address: at most [HEADS] songs' (a megabyte each), memory only. */
    private val heads = object : LinkedHashMap<String, Map<Long, java.util.concurrent.CompletableFuture<ByteArray>>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<Long, java.util.concurrent.CompletableFuture<ByteArray>>>?) = size > HEADS
    }
    const val HEADS = 3

    /** The ranges of [url] that came, or are coming, with its address (byte offset → the range); taken once, by the player. */
    fun head(url: String): Map<Long, java.util.concurrent.CompletableFuture<ByteArray>> = synchronized(heads) { heads.remove(url) }.orEmpty()

    /**
     * How long each song's address took, for the self test (2.8.5: where the time between a tap and the sound goes): the
     * steps in ms. Video ids and client names; no address, cookie or token.
     */
    val starts = com.oneuibook.siren.next.playback.RingLog(30) { startsClock() }
    internal var startsClock: () -> Long = { android.os.SystemClock.elapsedRealtime() }
    private fun ms(since: Long) = (System.nanoTime() - since) / 1_000_000

    /** The player's part of a start, noted by it ([com.oneuibook.siren.next.local.LocalVoice]). */
    fun noteStart(videoId: String, what: String) { starts.add("video $videoId: $what") }

    /**
     * What the first song would otherwise wait for, done when the app starts (signed in to YouTube Music, or it is the
     * main source): the visitor id and InnerTubeX's parts. No song is asked about. A worker thread.
     */
    fun warm() {
        val t = System.nanoTime()
        val vd = runCatching { visitorData() }.getOrNull()
        val t2 = System.nanoTime()
        val itx = useItx && YtmItx.ready && runCatching { YtmItx.warm() }.getOrDefault(false)
        starts.add("warm-up: visitor id " + (if (vd != null) "yes" else "none") + " ${(t2 - t) / 1_000_000} ms, InnerTubeX " + (if (itx) "built" else "not built") + " ${ms(t2)} ms")
    }

    /** Whether InnerTubeX is asked first (tests of the signed-out clients turn it off). */
    @Volatile var useItx = true

    /** The extra headers of each address handed out ([YtmAudio.headers]), so the range fetch wears them. */
    private val minted = ConcurrentHashMap<String, Map<String, String>>()

    /** [url]'s extra headers ([YtmRange.httpsFetch]); empty for the signed-out clients' addresses. */
    fun headersFor(url: String): Map<String, String> = minted[url].orEmpty()

    private fun remember(a: YtmAudio) {
        if (a.headers.isEmpty()) return
        if (minted.size >= 64) minted.clear()
        minted[a.url] = a.headers
    }

    /**
     * InnerTubeX first ([YtmItx], signed in when the user is: user card 12-13 "InnerTubeX 라이브러리 추가"), its answer
     * checked past the first megabyte like any other; then the signed-out clients. Null when it is not set up (tests),
     * gave nothing, or not the format a playing song reads ([itag]).
     */
    private fun askItx(videoId: String, itag: Int, vd: String?, lines: MutableList<String>, steps: MutableList<String>): YtmAudio? {
        if (!useItx || !YtmItx.ready) return null
        val skip = refused.keys.filter { it.startsWith("$videoId|" + YtmItx.ITX_PREFIX) && isRefused(videoId, it.substringAfter('|')) }
            .mapNotNull { YtmItx.profileOf(it.substringAfter('|')) }.toSet()
        val t = System.nanoTime()
        val a = YtmItx.resolve(videoId, skip, if (YtmAuth.signedIn) null else vd)?.copy(askedAtMs = clock())
        steps.add("InnerTubeX " + (if (a != null) "answered" else "nothing") + " ${ms(t)} ms")
        if (a == null) { lines.add("InnerTubeX: " + (YtmItx.lastLine ?: "nothing")); return null }
        if (itag != 0 && a.itag != itag) { lines.add(a.client + ": another format (itag ${a.itag}) than the one playing ($itag)"); return null }
        remember(a)
        val t2 = System.nanoTime()
        val why = checked(a)
        steps.add("range past 1 MB " + (if (why == null) "came" else "refused") + " ${ms(t2)} ms")
        if (why != null) {
            refuse(videoId, a.client)
            lines.add(a.client + ": bytes past the first megabyte refused (" + why + ")")
            return null
        }
        return a
    }

    private fun ask(videoId: String, itag: Int = 0): YtmAudio? {
        val t0 = System.nanoTime()
        var vd = visitorData()
        var renewed = false
        val lines = ArrayList<String>()
        val steps = ArrayList<String>()
        steps.add("visitor id ${ms(t0)} ms")
        fun done(a: YtmAudio?) = starts.add("video $videoId: address " + (if (a != null) "from " + a.client + " (itag ${a.itag})" else "none") +
            " after ${ms(t0)} ms [" + steps.joinToString(", ") + "]" + if (itag != 0) ", mid-song" else "")
        askItx(videoId, itag, vd, lines, steps)?.let { cache[videoId] = it; done(it); return it }
        for (c in order()) {
            if (isRefused(videoId, c.label)) { lines.add(c.label + ": passed over (its bytes were refused for this song)"); continue }
            val tc = System.nanoTime()
            var answer = ask(videoId, c, vd)
            // (asked to sign in: the visitor id kept may be the one refused; a new one, once, then the same client again)
            if (answer.status == "LOGIN_REQUIRED" && !renewed) {
                renewed = true
                visitorData(fresh = true)?.let { if (it != vd) { vd = it; answer = ask(videoId, c, vd) } }
            }
            lines.add(answer.line())
            val offered = answer.audio
            steps.add(c.label + " " + answer.status.ifEmpty { "HTTP ${answer.http}" } + " ${ms(tc)} ms")
            val a = ((if (itag != 0) offered.firstOrNull { it.itag == itag } else null) ?: offered.firstOrNull())?.copy(askedAtMs = clock()) ?: continue
            // (b97: the first megabyte only is no address to play: the next client)
            val t2 = System.nanoTime()
            val why = checked(a)
            steps.add("range past 1 MB " + (if (why == null) "came" else "refused") + " ${ms(t2)} ms")
            if (why != null) {
                refuse(videoId, c.label)
                lines.add(c.label + ": bytes past the first megabyte refused (" + why + ")")
                continue
            }
            cache[videoId] = a
            done(a)
            return a
        }
        cache.remove(videoId)
        done(null)
        lastMiss = "video $videoId, visitor id " + (if (vd != null) "sent" else "none") + "\n" + lines.joinToString("\n")
        return null
    }

    /**
     * A playing stream broke ([YtmRange] gave up on the range at byte [at]): kept for the self test, and a client whose
     * bytes were refused there is passed over for the song, so the reopen asks another. No address.
     */
    fun noteBreak(a: YtmAudio, at: Long, e: Throwable, refreshed: Boolean) {
        val code = (e as? YtmFetchError)?.code
        val pct = if (a.bytes > 0) at * 100 / a.bytes else 0
        val secs = if (a.askedAtMs > 0) (clock() - a.askedAtMs) / 1000 else -1
        lastBreak = "video ${a.videoId}, ${a.client}, itag ${a.itag}: " + (if (code != null) "HTTP $code" else (e.message ?: e.javaClass.simpleName)) +
            " at ${at / 1024} KB of ${a.bytes / 1024} KB ($pct%), " + (if (secs >= 0) "${secs}s after the address was asked" else "") +
            ", address asked again: " + (if (refreshed) "yes" else "no")
        if (code != null && code in YtmRange.REFUSED) refuse(a.videoId, a.client)
        cache.remove(a.videoId)
    }

    /** The remembered audio of [videoId], if any (the quality line reads it without asking again). */
    fun known(videoId: String): YtmAudio? = cache[videoId]

    /** [videoId]'s address is remembered and good: [resolve] answers without asking. */
    fun ready(videoId: String): Boolean = cache[videoId]?.let { it.expiresAtMs - EXPIRY_MARGIN_MS > clock() } == true

    /** What the self test reports for one video (plan Y0): a status, a line, and the steps. No address in any of them. */
    class Probe(val status: String, val summary: String, val detail: String)

    /** Videos the self test asks about when no YouTube Music song is playing: a music video and a plain upload. */
    val PROBE_VIDEOS = listOf("dQw4w9WgXcQ", "jNQXAC9IVRw")

    /**
     * Plan Y0, the device probe: every client's answer for [videoId], then for each client that offered audio the first
     * 64 KB and one full-size range past the first megabyte ([reaches], b97), fetched as a play would (the same
     * User-Agent). Nothing is played or kept. Network.
     */
    fun probe(videoId: String, fetch: (String, String, Long, Long) -> ByteArray = this.fetch): Probe {
        if (!isVideoId(videoId)) return Probe("SKIP", "not a video id", "")
        val vd = visitorData()
        val answers = CLIENTS.map { ask(videoId, it, vd) }
        val lines = StringBuilder("visitor id: " + (if (vd != null) "yes" else "none") + "\n" + answers.joinToString("\n") { it.line() })
        val offered = answers.mapNotNull { it.audio.firstOrNull() }
        if (offered.isEmpty()) return Probe("FAIL", "no client gave a playable audio format", lines.toString())
        var good: YtmAudio? = null
        var firstGood: YtmAudio? = null
        for (a in offered) {
            val t0 = System.nanoTime()
            val first = try {
                val n = fetch(a.url, a.ua, 0, minOf(a.bytes, PROBE_BYTES) - 1).size
                if (n > 0) "$n bytes in ${(System.nanoTime() - t0) / 1_000_000} ms" else null
            } catch (e: YtmFetchError) { lines.append("\n").append(a.client).append(" first range: HTTP ").append(e.code); continue
            } catch (e: Exception) { lines.append("\n").append(a.client).append(" first range: ").append(e.javaClass.simpleName); continue }
            if (first == null) { lines.append("\n").append(a.client).append(" first range: no bytes"); continue }
            if (firstGood == null) firstGood = a
            val past = try {
                val from = if (a.bytes > AUTH_BOUNDARY + YtmRange.CHUNK) AUTH_BOUNDARY else 0L
                val to = minOf(a.bytes, from + YtmRange.CHUNK) - 1
                val n = fetch(a.url, a.ua, from, to).size
                if (n.toLong() == to - from + 1) null else "short ($n bytes)"
            } catch (e: YtmFetchError) { "HTTP " + e.code } catch (e: Exception) { e.javaClass.simpleName }
            lines.append("\n").append(a.client).append(" first range: ").append(first)
                .append("; past 1 MB: ").append(past ?: "OK")
            if (past == null && good == null) good = a
        }
        return when {
            good != null -> Probe("PASS", good.describe() + ", bytes past 1 MB come", lines.toString())
            firstGood != null -> Probe("FAIL", "only the first megabyte comes (every client refused past it): the song stops after ~1 minute", lines.toString())
            else -> Probe("FAIL", "the bytes were refused", lines.toString())
        }
    }

    private const val PROBE_BYTES = 65_536L

    /** Forgets every remembered address (tests). */
    fun forget() {
        cache.clear(); visitor = null; visitorAt = 0L; lastMiss = null; lastBreak = null; minted.clear(); synchronized(heads) { heads.clear() }
        refused.clear(); demoted.clear(); types.clear()
    }

    /** Forgets [videoId]'s address: the next play asks for a new one (its stream broke mid-song). */
    fun forget(videoId: String) { cache.remove(videoId) }
}
