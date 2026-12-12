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

    /** [videoId]'s answer from [c], with [visitor] (an anonymous visitor id, [visitorData]) when there is one. */
    fun ask(videoId: String, c: Client, visitor: String? = null): Answer {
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
        val r = try {
            http.request("POST", PLAYER_URL, headers, body.toString())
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

    private fun ask(videoId: String, itag: Int = 0): YtmAudio? {
        var vd = visitorData()
        var renewed = false
        val lines = ArrayList<String>()
        for (c in CLIENTS) {
            var answer = ask(videoId, c, vd)
            // (asked to sign in: the visitor id kept may be the one refused; a new one, once, then the same client again)
            if (answer.status == "LOGIN_REQUIRED" && !renewed) {
                renewed = true
                visitorData(fresh = true)?.let { if (it != vd) { vd = it; answer = ask(videoId, c, vd) } }
            }
            lines.add(answer.line())
            val offered = answer.audio
            val a = ((if (itag != 0) offered.firstOrNull { it.itag == itag } else null) ?: offered.firstOrNull())?.copy(askedAtMs = clock()) ?: continue
            cache[videoId] = a
            return a
        }
        cache.remove(videoId)
        lastMiss = "video $videoId, visitor id " + (if (vd != null) "sent" else "none") + "\n" + lines.joinToString("\n")
        return null
    }

    /** The remembered audio of [videoId], if any (the quality line reads it without asking again). */
    fun known(videoId: String): YtmAudio? = cache[videoId]

    /** What the self test reports for one video (plan Y0): a status, a line, and the steps. No address in any of them. */
    class Probe(val status: String, val summary: String, val detail: String)

    /** Videos the self test asks about when no YouTube Music song is playing: a music video and a plain upload. */
    val PROBE_VIDEOS = listOf("dQw4w9WgXcQ", "jNQXAC9IVRw")

    /**
     * Plan Y0, the device probe: every client's answer for [videoId], then the first 64 KB of the best format's bytes,
     * fetched as a play would (the same User-Agent, one range). Nothing is played or kept. Network.
     */
    fun probe(videoId: String, fetch: (String, String, Long, Long) -> ByteArray = YtmRange::httpsFetch): Probe {
        if (!isVideoId(videoId)) return Probe("SKIP", "not a video id", "")
        val vd = visitorData()
        val answers = CLIENTS.map { ask(videoId, it, vd) }
        val lines = StringBuilder("visitor id: " + (if (vd != null) "yes" else "none") + "\n" + answers.joinToString("\n") { it.line() })
        val best = answers.firstNotNullOfOrNull { it.audio.firstOrNull() }
            ?: return Probe("FAIL", "no client gave a playable audio format", lines.toString())
        val t0 = System.nanoTime()
        return try {
            val n = fetch(best.url, best.ua, 0, minOf(best.bytes, PROBE_BYTES) - 1).size
            val ms = (System.nanoTime() - t0) / 1_000_000
            lines.append("\nfirst range: ").append(n).append(" bytes in ").append(ms).append(" ms")
            Probe(if (n > 0) "PASS" else "FAIL", best.describe() + ", first range " + n + " bytes", lines.toString())
        } catch (e: YtmFetchError) {
            lines.append("\nfirst range: HTTP ").append(e.code)
            Probe("FAIL", "the bytes were refused (HTTP " + e.code + ")", lines.toString())
        } catch (e: Exception) {
            lines.append("\nfirst range: ").append(e.javaClass.simpleName)
            Probe("FAIL", "no bytes (" + e.javaClass.simpleName + ")", lines.toString())
        }
    }

    private const val PROBE_BYTES = 65_536L

    /** Forgets every remembered address (tests). */
    fun forget() { cache.clear(); visitor = null; visitorAt = 0L; lastMiss = null }

    /** Forgets [videoId]'s address: the next play asks for a new one (its stream broke mid-song). */
    fun forget(videoId: String) { cache.remove(videoId) }
}
