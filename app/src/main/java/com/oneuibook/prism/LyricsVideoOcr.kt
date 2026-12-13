package com.oneuibook.prism

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.ConnectivityManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

/**
 * Korean translations burned into a lyric video's picture (user 2026-12-02, of a YouTube video whose Korean lines are
 * part of the image, not captions: "번역은 있는데 자막으로 되어있진 않고 영상만 있는건 어쩌지", "기기 내부 ai 호출은 안되나?").
 *
 * A fan-made lyric video of the song ("[한글자막]", "가사 번역"…, about the recording's length) is found by YouTube's
 * search; its picture alone (a video-only stream of 480p or less, no sound) is downloaded to the cache, decoded on the
 * phone two frames a second, and the Korean lines on it are read on the phone (PaddleOCR PP-OCRv3 text detection and
 * PP-OCRv5 Korean recognition, Apache-2.0, run by the ONNX Runtime the app already has for cover fill). The lines read
 * become timed cues, which are put on the song's synced lyrics by time: the offset between the video and the recording
 * is the one that lines up the most cue starts with line starts. The video file is deleted when it has been read.
 *
 * On-device AI: Android has no system OCR, and Gemini Nano's image prompts (ML Kit GenAI) are not offered on the
 * Fold6 or Tab S10+, so the reading is done by these small models (about 16 MB, downloaded once from a pinned revision
 * and checked against pinned SHA-256s, not in the APK).
 *
 * Runs in the background after the lyrics are shown, once per song: only for synced lyrics in another language with no
 * translation of their own (or the engine's), only on an unmetered network. What was read is kept
 * (`cache/lyrics_ocr/<track>.json`); songs without such a video are not asked again for 14 days. When lines are found
 * they are put on the cached lyrics and an open lyrics pane reloads. Needs the YouTube provider and its own switch
 * ([PREF_ENABLED]), both in Settings > Lyrics.
 */
object LyricsVideoOcr {
    // (pinned: the revision and the files' SHA-256 as checked by CI's ocr-probe job, 2026-12-02: det 2,429,873 bytes,
    // input [n,3,h,w] output [n,1,h,w]; rec 13,401,252 bytes, input [n,3,48,w] output [n,t,11947] (softmax); dict 11,945
    // lines + blank + space. Synthetic 480p and 360p lyric frames, colour and grey: every Korean character read.)
    private const val MODEL_HOST = "huggingface.co"
    private const val MODEL_REV = "7b02d0a30a07ba2b92ad1ff5a8941ae2c633de65"
    private class ModelFile(val remote: String, val local: String, val sha256: String)
    private val DET = ModelFile("detection/v3/det.onnx", "ocr_det_v3.onnx", "ee40e80071ba3a320d4efda75f3e22047a7d049e9bf7bcaaf9daea23fc21b935")
    private val REC = ModelFile("languages/korean/rec.onnx", "ocr_rec_ko_v5.onnx", "322f140154c820fcb83c3d24cfe42c9ec70dd1a1834163306a7338136e4f1eaa")
    private val DICT = ModelFile("languages/korean/dict.txt", "ocr_rec_ko_v5_dict.txt", "a88071c68c01707489baa79ebe0405b7beb5cca229f4fc94cc3ef992328802d7")

    /** Frames read per second of video. */
    const val STEP_MS = 500L
    /**
     * (user 2026-12-02, "배터리 소모 좀 빠른거같은데") watched on YouTube's page a frame is read every second of the video,
     * not every half: a lyric line stays on screen for seconds, and each frame read is the costly part.
     */
    const val WATCH_STEP_MS = 1000L
    /** Lyric videos read by themselves only while the phone charges (default on; reading by hand is not held). */
    const val PREF_CHARGING = "lyr_video_ocr_charging"
    private const val MISS_TTL_MS = 14L * 24 * 3600 * 1000
    private const val MAX_VIDEO_BYTES = 80L * 1024 * 1024
    private const val YT = "https://www.youtube.com"

    private val DIAG = ConcurrentHashMap<String, String>()
    private val queued: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val work = Executors.newSingleThreadExecutor { r ->
        Thread(r, "siren-videoocr").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }
    private val missLock = Any()

    /** Off in unit tests (no network, no models) unless a test turns it on. */
    @JvmStatic var off: Boolean = "robolectric" == android.os.Build.FINGERPRINT
    @JvmStatic var dirForTest: File? = null

    // (user 2026-12-02, "영상읽기 진도 정도는 알려줬으면 좋겠네"): how far the reading of each song's video is
    private val PROGRESS = ConcurrentHashMap<String, Int>()
    /** Run on the main thread when a song's progress changes (the player redraws its source line). */
    @JvmStatic @Volatile var onProgress: Runnable? = null

    /** How far [trackId]'s video reading is, 0–99, or -1 when none runs. */
    @JvmStatic
    fun progress(trackId: String?): Int = if (trackId == null) -1 else PROGRESS[trackId] ?: -1

    private fun setProgress(id: String, p: Int) {
        val before = PROGRESS[id] ?: -1
        if (p < 0) PROGRESS.remove(id) else PROGRESS[id] = Math.min(99, Math.max(0, p))
        if ((PROGRESS[id] ?: -1) != before) onProgress?.let { Spotify.MAIN.post(it) }
    }

    /** What the last look at this song did (lyrics info sheet), or null when it was not looked at in this run. */
    @JvmStatic
    fun diag(trackId: String?): String? = if (trackId == null) null else DIAG[trackId]

    private fun note(id: String, what: String, log: StringBuilder? = null) {
        DIAG[id] = what + if (log != null && log.isNotEmpty()) "\n" + log.toString().trim() else ""
    }

    /** Settings > Lyrics switch (user 2026-12-02, "유튜브 가사 직접 읽기는 설정 접근법이 없나?"); on by default. */
    const val PREF_ENABLED = "lyr_video_ocr"

    @JvmStatic
    fun enabled(c: Context?): Boolean {
        val ctx = c ?: Img.appContext ?: return true
        return MainActivity.prefs(ctx).getBoolean(PREF_ENABLED, true)
    }

    @JvmStatic
    fun clear(c: Context?) {
        synchronized(missLock) { cacheDir(c)?.listFiles()?.forEach { it.delete() } }
        DIAG.clear()
    }

    /**
     * Worker thread (the lyrics lookup): looks for a lyric video with Korean lines for [t] in the background when its
     * lyrics [r] want them. Returns at once.
     */
    @JvmStatic
    fun request(ctx: Context?, t: Player.Track) {
        if (off || ctx == null) return
        val id = t.id ?: return
        if (!queued.add(id)) return
        note(id, "waiting (reads the video after the songs before it)")
        val app = ctx.applicationContext
        waiting.add(id)
        work.execute {
            try { run(app, t) } catch (e: Throwable) { note(id, "stopped (" + e.javaClass.simpleName + ": " + e.message + ")") }
            finally { setProgress(id, -1); waiting.remove(id) }
        }
    }

    // (user 2026-12-02, "좋아요 표기한 노래들은 미리 생성": Pregen asks for liked songs' videos and waits for them)
    private val waiting: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** True while [id]'s video is queued or being read. */
    @JvmStatic fun pending(id: String?): Boolean = id != null && id in waiting

    /** How many songs' videos are queued or being read. */
    @JvmStatic fun pendingCount(): Int = waiting.size

    /** True when [id]'s video was read (lines kept) or found to have none (kept 14 days): nothing left to read. */
    @JvmStatic
    fun settled(c: Context?, id: String?): Boolean {
        if (id == null) return true
        val d = cacheDir(c) ?: return false
        return File(d, safe(id) + ".json").isFile || isMiss(c ?: return false, id)
    }

    /** A video could not be watched in this reading because the app had no window in front (not a miss: read later). */
    @Volatile private var noWindow = false
    /** While a reading not asked by hand goes: why it should stop now (unplugged, off Wi-Fi), else null. */
    @Volatile private var guard: (() -> String?)? = null
    @Volatile private var stoppedWhy: String? = null

    @JvmStatic
    fun chargingOnly(c: Context?): Boolean {
        val ctx = c ?: Img.appContext ?: return true
        return MainActivity.prefs(ctx).getBoolean(PREF_CHARGING, true)
    }

    private fun charging(c: Context): Boolean =
        try { c.getSystemService(android.os.BatteryManager::class.java)?.isCharging == true } catch (_: Exception) { false }

    /** What a reading asked by hand ([readNow]) came to. */
    const val FOUND = 0
    const val NO_VIDEO = 1
    const val BLOCKED = 2
    const val NO_MATCH = 3
    const val NO_MODELS = 4
    const val SKIPPED = 5

    /**
     * Reads a lyric video for [t] now (user 2026-12-02, "유튜브 영상으로 된 가사들 직접 읽는 기능을 호출할 스위치"), from the
     * "link lyrics by hand" sheet: [videoId] when given, else the same search as the background one. Asked by hand, so it
     * also runs on mobile data and for a song remembered as having no such video. [done] gets one of the codes above on
     * the main thread. Returns at once.
     */
    @JvmStatic
    fun readNow(ctx: Context, t: Player.Track, videoId: String?, done: (Int) -> Unit) {
        val id = t.id
        if (off || id == null) { Spotify.MAIN.post { done(SKIPPED) }; return }
        val app = ctx.applicationContext
        note(id, "waiting (asked by hand)")
        work.execute {
            val code = try { run(app, t, true, videoId) } catch (e: Throwable) {
                note(id, "stopped (" + e.javaClass.simpleName + ": " + e.message + ")"); NO_MATCH
            } finally { setProgress(id, -1) }
            Spotify.MAIN.post { done(code) }
        }
    }

    private fun run(ctx: Context, t: Player.Track, byHand: Boolean = false, videoId: String? = null): Int {
        val id = t.id ?: return SKIPPED
        // lines read before: put on the lyrics again (no network)
        if (videoId == null) readCues(ctx, id)?.let { saved ->
            Lyrics.addLateTranslation(id) { r ->
                val before = r.lines.map { it.trans to it.pron }
                applyCues(r, saved.cues, id, saved.title) > 0 && r.lines.map { it.trans to it.pron } != before
            }
            return FOUND
        }
        noWindow = false
        stoppedWhy = null
        if (!byHand && isMiss(ctx, id)) { note(id, "not asked: no lyric video with Korean lines when last asked (kept 14 days)"); return SKIPPED }
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        if (!byHand && (cm == null || cm.activeNetwork == null || cm.isActiveNetworkMetered)) {
            queued.remove(id)   // asked again when the song plays on Wi-Fi
            note(id, "not asked: waits for Wi-Fi (a video is downloaded)")
            return SKIPPED
        }
        if (!byHand && chargingOnly(ctx) && !charging(ctx)) {
            queued.remove(id)   // asked again when the song plays while charging
            note(id, "not asked: waits for charging (Settings > Lyrics)")
            return SKIPPED
        }
        // (user 2026-12-02, battery) a reading the app started by itself stops when the phone is unplugged or leaves Wi-Fi
        guard = if (byHand) null else ({
            val c2 = ctx.getSystemService(ConnectivityManager::class.java)
            when {
                c2 == null || c2.activeNetwork == null || c2.isActiveNetworkMetered -> "left Wi-Fi"
                chargingOnly(ctx) && !charging(ctx) -> "unplugged"
                else -> null
            }
        })
        val log = StringBuilder()
        if (byHand) log.append("asked by hand").append(if (videoId != null) " for video $videoId" else "").append('\n')
        setProgress(id, 0)
        val engine = engine(ctx, log)
        if (engine == null) { queued.remove(id); note(id, "no answer: the reading models could not be downloaded", log); return NO_MODELS }
        val artist = Lyrics.primaryArtist(t.artist)
        val clean = Lyrics.cleanTitle(t.name ?: "")
        val alt = LyricsTitle.cached(t.id)?.takeIf { it.isNotEmpty() }
        var answered = false
        var videos = 0
        var unread = 0
        val queries = if (videoId != null) listOf("") else listOf("$artist ${alt ?: clean} 가사 번역", "$artist ${alt ?: clean} 한글 자막")
        for (q in queries) {
            val list = if (videoId != null) {
                answered = true
                listOf(LyricsYouTube.Video(videoId, videoId, "", t.duration, false))
            } else {
                note(id, "searching YouTube", log)
                val body = LyricsNet.get("$YT/results?search_query=" + Spotify.enc(q) + "&hl=ko", "Accept-Language", "ko-KR,ko;q=0.9", 8000)
                if (body == null) { log.append("search: HTTP ").append(LyricsNet.lastStatus()).append('\n'); continue }
                answered = true
                pick(LyricsYouTube.parseSearch(body), artist, clean, alt, t.duration)
            }
            if (list.isEmpty()) { log.append("search \"").append(q).append("\": no lyric video\n"); continue }
            for (v in list.take(2)) {
                videos++
                setProgress(id, 0)
                val cues = read(ctx, engine, v, id, log)
                if (cues == null) { unread++; continue }
                if (cues.size < 4) { log.append(v.title).append(": ").append(cues.size).append(" Korean lines on screen\n"); continue }
                var used = 0
                val done = java.util.concurrent.CountDownLatch(1)
                Lyrics.addLateTranslation(id) { r -> val n = applyCues(r, cues, id, v.title, log); used = n; done.countDown(); n > 0 }
                done.await(5, java.util.concurrent.TimeUnit.SECONDS)
                if (used > 0) { saveCues(ctx, id, v.title, cues); return FOUND }
                log.append(v.title).append(": ").append(cues.size).append(" lines did not line up with these lyrics\n")
            }
            break
        }
        stoppedWhy?.let { why -> note(id, "stopped ($why): read again later", log); return SKIPPED }
        note(id, "asked: nothing usable found", log)
        // (2026-12-02: a song whose videos could only be watched, asked while the app was in the background (Pregen's run
        // over liked songs), is read again when the app is open, not remembered as having none)
        if (noWindow && unread == videos) { queued.remove(id); note(id, "not read yet: the app was not open to watch the video", log); return BLOCKED }
        if (answered && !byHand) miss(ctx, id)
        return when {
            videos == 0 -> NO_VIDEO
            unread == videos -> BLOCKED
            else -> NO_MATCH
        }
    }

    // ---- self test (Settings > Debug) ------------------------------------------------------------------------------

    /**
     * Self test (user 2026-12-02, "원 터치로 니가 필요한 검증동작 수행하고 자동 결과 레포트까지"): each stage of the video
     * reading on its own, without reading a whole video: the models (downloaded on Wi-Fi when missing), a Korean line
     * drawn here and read back, YouTube's search for [t]'s lyric videos, which player client gives the picture, the
     * first 3 MB of it and the frames in them. Nothing is saved for any song. [out] gets (stage, status, detail) with
     * status PASS, FAIL, WARN or SKIP. Worker thread.
     */
    @JvmStatic
    fun probe(ctx: Context, t: Player.Track?, out: (String, String, String) -> Unit) {
        if (off) { out("models", "SKIP", "off here (tests)"); return }
        val dir = File(ctx.filesDir, "models")
        val have = listOf(DET, REC, DICT).all { File(dir, it.local).let { f -> f.isFile && f.length() > 0 } }
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val metered = cm == null || cm.activeNetwork == null || cm.isActiveNetworkMetered
        var eng: Engine? = loaded
        if (eng == null && !have && metered) {
            out("models", "SKIP", "not downloaded yet; they download on Wi-Fi only (about 16 MB)")
        } else {
            val log = StringBuilder()
            val t0 = android.os.SystemClock.elapsedRealtime()
            eng = try { engine(ctx, log) } catch (e: Throwable) { log.append(e.javaClass.simpleName).append(": ").append(e.message); null }
            val ms = android.os.SystemClock.elapsedRealtime() - t0
            if (eng == null) out("models", "FAIL", "could not load (" + ms + " ms)\n" + log.toString().trim())
            else out("models", "PASS", (if (have) "on the device" else "downloaded") + ", loaded in " + ms + " ms")
        }
        val en = eng
        // a line drawn here and read back: the ONNX runtime and both models work on this phone
        if (en != null) {
            val want = "너의 목소리가 들려"
            val bmp = android.graphics.Bitmap.createBitmap(854, 480, android.graphics.Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(bmp)
            cv.drawColor(0xFF101418.toInt())
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = -1; textSize = 44f; textAlign = android.graphics.Paint.Align.CENTER }
            cv.drawText(want, 427f, 400f, p)
            val px = IntArray(854 * 480)
            bmp.getPixels(px, 0, 854, 0, 0, 854, 480)
            bmp.recycle()
            val y = ByteArray(px.size) { i -> val c = px[i]; ((((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8).toByte() }
            val t0 = android.os.SystemClock.elapsedRealtime()
            val res = try { en.sample(0, Gray(854, 480, y)) } catch (e: Throwable) { null }
            val ms = android.os.SystemClock.elapsedRealtime() - t0
            en.last = emptyList(); en.lastThumbs = emptyList()
            val got = res?.texts?.joinToString(" / ") ?: "(error)"
            val sim = similarity(got.replace(" ", ""), want.replace(" ", ""))
            out("read a test line", if (sim >= 0.7f) "PASS" else "FAIL", "\"" + got + "\" (wanted \"" + want + "\", " + Math.round(sim * 100) + "% alike, " + ms + " ms)")
        }
        val dec = try {
            android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { !it.isEncoder && it.supportedTypes.any { ty -> ty.equals("video/avc", true) || ty.equals("video/x-vnd.on2.vp9", true) } }
                .joinToString(", ") { it.name }
        } catch (e: Throwable) { "" }
        out("video decoders", if (dec.isEmpty()) "FAIL" else "PASS", dec.ifEmpty { "no H.264 / VP9 decoder listed" })
        if (t == null) { out("YouTube search", "SKIP", "no song playing"); return }
        val artist = Lyrics.primaryArtist(t.artist)
        val clean = Lyrics.cleanTitle(t.name ?: "")
        val alt = LyricsTitle.cached(t.id)?.takeIf { it.isNotEmpty() }
        val q = "$artist ${alt ?: clean} 가사 번역"
        val t0 = android.os.SystemClock.elapsedRealtime()
        LyricsNet.clearStatus()
        val body = LyricsNet.get("$YT/results?search_query=" + Spotify.enc(q) + "&hl=ko", "Accept-Language", "ko-KR,ko;q=0.9", 8000)
        val sms = android.os.SystemClock.elapsedRealtime() - t0
        if (body == null) { out("YouTube search", "FAIL", "\"" + q + "\": HTTP " + LyricsNet.lastStatus() + " (" + sms + " ms)"); return }
        val all = LyricsYouTube.parseSearch(body)
        val list = pick(all, artist, clean, alt, t.duration)
        out("YouTube search", if (all.isEmpty()) "FAIL" else if (list.isEmpty()) "WARN" else "PASS",
            "\"" + q + "\": " + all.size + " videos, " + list.size + " lyric videos (" + sms + " ms)" +
                list.take(3).joinToString("") { "\n  " + it.title + " (" + it.lengthMs / 1000 + " s)" })
        val v = list.firstOrNull() ?: return
        var stream: Stream? = null
        var ua = ""
        val tried = StringBuilder()
        for (c in CLIENTS) {
            val pl = try { player(v.id, c) } catch (e: Exception) { null }
            val st = pl?.optJSONObject("playabilityStatus")?.optString("status", "") ?: ""
            val s = pickStreams(pl).firstOrNull()
            tried.append(c.name).append(' ').append(c.version).append(" → ").append(if (s != null) "${s.height}p ${s.mime.substringBefore(';')} ${s.bytes / 1_000_000} MB" else st.ifEmpty { "no answer" }).append('\n')
            if (s != null) { stream = s; ua = c.ua; break }
        }
        out("video stream", if (stream != null) "PASS" else "FAIL", v.title + "\n" + tried.toString().trim())
        // (2026-12-02) the same video watched on YouTube's page, as the reading does when the file is refused
        kotlin.run {
            val wlog = StringBuilder()
            val w0 = android.os.SystemClock.elapsedRealtime()
            var lines = 0
            var size = ""
            val n = LyricsVideoWeb.play(v.id, STEP_MS, wlog, 24) { tMs, g ->
                size = "${g.w}×${g.h}"
                if (en != null) { val r = try { en.sample(tMs, g) } catch (e: Throwable) { null }; if (r != null && r.texts.isNotEmpty()) lines++ }
            }
            if (en != null) { en.last = emptyList(); en.lastThumbs = emptyList() }
            val wms = android.os.SystemClock.elapsedRealtime() - w0
            out("watch on YouTube's page", if (n > 0) "PASS" else "FAIL",
                (if (n < 0) "could not run here" else "$n frames $size, $lines with Korean lines") + " (" + wms / 1000 + " s)\n" + wlog.toString().trim())
        }
        val s = stream ?: return
        val file = File(ctx.cacheDir, "ocr_selftest.part")
        try {
            val want = Math.min(s.bytes, 3_000_000L)
            val d0 = android.os.SystemClock.elapsedRealtime()
            val u = URL(s.url + "&range=0-" + (want - 1))
            var got = 0L
            var code = -1
            if (u.protocol == "https" && u.host.endsWith(".googlevideo.com")) {
                val con = u.openConnection() as HttpsURLConnection
                try {
                    con.connectTimeout = 10_000; con.readTimeout = 20_000
                    con.setRequestProperty("User-Agent", ua)
                    code = con.responseCode
                    if (code in 200..206) FileOutputStream(file).use { o -> con.inputStream.use { ins -> got = ins.copyTo(o) } }
                } finally { con.disconnect() }
            }
            val dms = Math.max(1L, android.os.SystemClock.elapsedRealtime() - d0)
            out("video download", if (got >= want) "PASS" else "FAIL", "HTTP " + code + ", " + got / 1000 + " KB in " + dms + " ms (" + (got * 8 / 1000 / dms) + " Mbit/s)")
            if (got < want) return
            var frames = 0
            var lines = 0
            val f0 = android.os.SystemClock.elapsedRealtime()
            try {
                decode(file) { _, g ->
                    frames++
                    if (en != null && frames % 4 == 1) lines += en.sample(0, g).texts.size
                    frames < 24
                }
            } catch (e: Throwable) { }
            en?.let { it.last = emptyList(); it.lastThumbs = emptyList() }
            out("decode the first frames", if (frames > 0) "PASS" else "WARN", frames.toString() + " frames from the first " + got / 1_000_000 + " MB, " +
                (if (en != null) "$lines Korean lines read in 6 of them" else "not read (no models)") + " (" + (android.os.SystemClock.elapsedRealtime() - f0) + " ms)")
        } finally { file.delete() }
    }

    // ---- which video ----------------------------------------------------------------------------------------------

    private val LYRIC_VIDEO = Regex("(?i)한글|가사|번역|자막|해석|lyrics?|\\bko(r|rean)?\\s*sub|\\[kor")
    private val NOT_IT = Regex("(?i)cover|歌ってみた|弾いてみた|reaction|リアクション|karaoke|カラオケ|piano|instrumental|off vocal|커버|반응|노래방|1\\s*hour|1시간|playlist|플레이리스트|모음")

    /** Fan lyric videos of this song, best first: this title, a "가사/번역/자막" title, about the recording's length. */
    @JvmStatic
    fun pick(all: List<LyricsYouTube.Video>, artist: String, clean: String, alt: String?, durMs: Long): List<LyricsYouTube.Video> {
        val out = ArrayList<Pair<Int, LyricsYouTube.Video>>()
        for (v in all) {
            if (NOT_IT.containsMatchIn(v.title) && !NOT_IT.containsMatchIn(clean)) continue
            if (!LYRIC_VIDEO.containsMatchIn(v.title)) continue
            val nt = Lyrics.norm(v.title)
            val titled = listOfNotNull(clean, alt).any { val n = Lyrics.norm(it); n.isNotEmpty() && nt.contains(n) }
            if (!titled) continue
            // a lyric video plays the recording: about its length (a few seconds of title card at most)
            if (durMs > 0 && v.lengthMs > 0 && (v.lengthMs < durMs - 6_000 || v.lengthMs > durMs + 25_000)) continue
            var score = 0
            if (Regex("한글|번역|해석|자막").containsMatchIn(v.title)) score += 3
            if (durMs > 0 && v.lengthMs > 0 && Math.abs(v.lengthMs - durMs) <= 3000) score += 2
            if (artist.isNotEmpty() && nt.contains(Lyrics.norm(artist))) score += 1
            out.add(score to v)
        }
        return out.sortedByDescending { it.first }.map { it.second }
    }

    // ---- the video's picture ----------------------------------------------------------------------------------------

    private class Client(val name: String, val version: String, val ua: String, val extra: JSONObject.() -> Unit)

    private val CLIENTS = listOf(
        Client("ANDROID_VR", "1.65.10", "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip") {
            put("deviceMake", "Oculus"); put("deviceModel", "Quest 3"); put("androidSdkVersion", 32); put("osName", "Android"); put("osVersion", "12L")
        },
        Client("ANDROID_VR", "1.62.27", "com.google.android.apps.youtube.vr.oculus/1.62.27 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip") {
            put("deviceMake", "Oculus"); put("deviceModel", "Quest 3"); put("androidSdkVersion", 32); put("osName", "Android"); put("osVersion", "12L")
        },
        Client("IOS", "20.10.4", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)") {
            put("deviceMake", "Apple"); put("deviceModel", "iPhone16,2"); put("osName", "iPhone"); put("osVersion", "18.3.2.22D82")
        },
    )

    class Stream(@JvmField val url: String, @JvmField val mime: String, @JvmField val height: Int, @JvmField val bytes: Long)

    /** The picture-only streams of a player answer that this app can decode, best for reading first (480p, then 360p…). */
    @JvmStatic
    fun pickStreams(player: JSONObject?): List<Stream> {
        val arr = player?.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats") ?: return emptyList()
        val out = ArrayList<Stream>()
        for (i in 0 until arr.length()) {
            val f = arr.optJSONObject(i) ?: continue
            val mime = f.optString("mimeType", "")
            val url = f.optString("url", "")
            if (!mime.startsWith("video/") || url.isEmpty()) continue
            if (!mime.contains("avc1") && !mime.contains("vp9") && !mime.contains("vp09")) continue
            val h = Math.min(f.optInt("height", 0), f.optInt("width", 0)).takeIf { it > 0 } ?: f.optInt("height", 0)
            if (h < 240) continue
            out.add(Stream(url, mime, h, f.optString("contentLength", "0").toLongOrNull() ?: 0L))
        }
        // 480p reads as well as 720p at a third of the bytes; avc before vp9 (every phone decodes it in hardware)
        fun rank(s: Stream) = (if (s.height in 360..480) 0 else if (s.height < 360) 2 else 1) * 10_000 - (if (s.height <= 480) s.height else -s.height) * 2 + (if (s.mime.contains("avc1")) 0 else 1)
        return out.sortedBy { rank(it) }
    }

    private fun player(videoId: String, c: Client): JSONObject? {
        val client = JSONObject().put("clientName", c.name).put("clientVersion", c.version).put("hl", "ko").put("gl", "KR")
        c.extra(client)
        val body = JSONObject().put("context", JSONObject().put("client", client)).put("videoId", videoId)
            .put("contentCheckOk", true).put("racyCheckOk", true)
        val url = URL("$YT/youtubei/v1/player?prettyPrint=false")
        val con = url.openConnection() as HttpsURLConnection
        try {
            con.connectTimeout = 10_000; con.readTimeout = 15_000
            con.requestMethod = "POST"; con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json")
            con.setRequestProperty("User-Agent", c.ua)
            con.setRequestProperty("Origin", YT)
            con.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            if (con.responseCode != 200) return null
            return JSONObject(con.inputStream.bufferedReader(Charsets.UTF_8).readText())
        } finally { con.disconnect() }
    }

    /** The cues read off [v], or null when its picture could not be had. */
    private fun read(ctx: Context, engine: Engine, v: LyricsYouTube.Video, id: String, log: StringBuilder): List<Cue>? {
        var stream: Stream? = null
        var ua = ""
        for (c in CLIENTS) {
            val p = try { player(v.id, c) } catch (e: Exception) { null }
            val st = p?.optJSONObject("playabilityStatus")?.optString("status", "") ?: ""
            val s = pickStreams(p).firstOrNull()
            if (s != null) { stream = s; ua = c.ua; break }
            log.append(v.title).append(": ").append(c.name).append(' ').append(c.version).append(" → ").append(st.ifEmpty { "no answer" }).append('\n')
        }
        if (stream == null) return watch(engine, v, id, log)
        val file = File(ctx.cacheDir, "ocr_video.part")
        try {
            note(id, "downloading the picture of \"" + v.title + "\" (" + stream.height + "p, " + stream.bytes / 1_000_000 + " MB)", log)
            if (!download(stream, ua, file)) { log.append(v.title).append(": download failed\n"); file.delete(); return watch(engine, v, id, log) }
            val samples = ArrayList<Sample>()
            val lenMs = Math.max(1L, v.lengthMs)
            decode(file) { tMs, g ->
                samples.add(engine.sample(tMs, g))
                setProgress(id, (tMs * 100 / lenMs).toInt())
                if (samples.size % 20 == 0) note(id, "reading \"" + v.title + "\" " + Math.min(99, tMs * 100 / lenMs) + "%", log)
                true
            }
            val cues = buildCues(samples, STEP_MS)
            log.append(v.title).append(": ").append(samples.size).append(" frames read, ").append(cues.size).append(" Korean lines\n")
            return cues
        } finally {
            file.delete()
        }
    }

    /**
     * (user 2026-12-02, "그럼 해결법 찾아"; YouTube answered the file with HTTP 403 on the phone) the video watched on
     * YouTube's own page instead ([LyricsVideoWeb]): the cues read off the frames on screen, or null.
     */
    private fun watch(engine: Engine, v: LyricsYouTube.Video, id: String, log: StringBuilder): List<Cue>? {
        note(id, "watching \"" + v.title + "\" on YouTube's page", log)
        val samples = ArrayList<Sample>()
        val lenMs = Math.max(1L, v.lengthMs)
        val g0 = guard
        val n = LyricsVideoWeb.play(v.id, WATCH_STEP_MS, log, Int.MAX_VALUE, { g0?.invoke()?.also { stoppedWhy = it } }) { tMs, g ->
            samples.add(engine.sample(tMs, g))
            setProgress(id, (tMs * 100 / lenMs).toInt())
            if (samples.size % 20 == 0) note(id, "reading \"" + v.title + "\" on YouTube's page " + Math.min(99, tMs * 100 / lenMs) + "%", log)
        }
        stoppedWhy?.let { why ->
            queued.remove(id)   // read again later, from the start
            log.append(v.title).append(": stopped (").append(why).append(")\n"); return null
        }
        if (n <= 0) {
            val a = LyricsGoogle.hostActivity()
            if (a == null || !a.hasWindowFocus()) noWindow = true
            log.append(v.title).append(": could not be watched here\n"); return null
        }
        val cues = buildCues(samples, WATCH_STEP_MS)
        log.append(v.title).append(": watched, ").append(samples.size).append(" frames read, ").append(cues.size).append(" Korean lines\n")
        return cues
    }

    private fun download(s: Stream, ua: String, dest: File): Boolean {
        val u = URL(s.url)
        if (u.protocol != "https" || !u.host.endsWith(".googlevideo.com")) return false
        val total = s.bytes
        if (total <= 0 || total > MAX_VIDEO_BYTES) return false
        FileOutputStream(dest).use { out ->
            var pos = 0L
            val buf = ByteArray(1 shl 16)
            while (pos < total) {
                val end = Math.min(total, pos + 2_000_000) - 1
                val con = URL(s.url + "&range=" + pos + "-" + end).openConnection() as HttpsURLConnection
                try {
                    con.connectTimeout = 10_000; con.readTimeout = 20_000
                    con.setRequestProperty("User-Agent", ua)
                    if (con.responseCode !in 200..206) return false
                    con.inputStream.use { ins ->
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            pos += n
                        }
                    }
                } finally { con.disconnect() }
                if (pos <= end) return false   // a short answer
            }
        }
        return true
    }

    /** A frame's brightness (the Y plane), [w]×[h], one byte a pixel. */
    class Gray(@JvmField val w: Int, @JvmField val h: Int, @JvmField val px: ByteArray)

    /** Decodes [file]'s video track and hands one frame per [STEP_MS] to [f] (false stops). */
    private fun decode(file: File, f: (Long, Gray) -> Boolean) {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(file.path)
            var track = -1
            for (i in 0 until ex.trackCount) if ((ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")) { track = i; break }
            if (track < 0) return
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            val c = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            c.configure(fmt, null, null, 0)
            c.start()
            val info = MediaCodec.BufferInfo()
            var inDone = false
            var next = 0L
            while (true) {
                if (!inDone) {
                    val ii = c.dequeueInputBuffer(10_000)
                    if (ii >= 0) {
                        val buf = c.getInputBuffer(ii)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) { c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { c.queueInputBuffer(ii, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, 10_000)
                if (oi < 0) continue
                val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                val tMs = info.presentationTimeUs / 1000
                var go = true
                if (info.size > 0 && tMs >= next) {
                    val img = c.getOutputImage(oi)
                    if (img != null) {
                        val g = try { luma(img) } finally { img.close() }
                        next = tMs + STEP_MS
                        go = f(tMs, g)
                    }
                }
                c.releaseOutputBuffer(oi, false)
                if (eos || !go) break
            }
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            ex.release()
        }
    }

    private fun luma(img: android.media.Image): Gray {
        val crop = img.cropRect
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        // (a picture over 720 lines wide is halved: the lines are big enough and the reading takes a quarter)
        val step = if (crop.width() > 1280) 2 else 1
        val w = crop.width() / step
        val h = crop.height() / step
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            val row = (crop.top + y * step) * rs
            for (x in 0 until w) out[y * w + x] = buf.get(row + (crop.left + x * step) * ps)
        }
        return Gray(w, h, out)
    }

    // ---- reading ----------------------------------------------------------------------------------------------------

    /**
     * One frame: the text boxes read on it, top to bottom. [rows]: the row on screen of each box (boxes side by side
     * share one), so that a pronunciation row and a translation row stay apart; null: each box its own row.
     */
    class Sample @JvmOverloads constructor(@JvmField val tMs: Long, @JvmField val texts: List<String>, @JvmField val conf: Float,
                                           @JvmField val rows: IntArray? = null)

    private class Engine(det: File, rec: File, dict: File) {
        val env: ai.onnxruntime.OrtEnvironment = ai.onnxruntime.OrtEnvironment.getEnvironment()
        val opts = ai.onnxruntime.OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
        val detS: ai.onnxruntime.OrtSession = env.createSession(det.absolutePath, opts)
        val recS: ai.onnxruntime.OrtSession = env.createSession(rec.absolutePath, opts)
        val chars: List<String> = dict.readLines(Charsets.UTF_8).map { it.trimEnd('\r') } + " "
        /** The last frame's boxes and what was read in them, to skip reading the same line again. */
        var last: List<Pair<IntArray, Pair<String, Float>>> = emptyList()
        var lastThumbs: List<FloatArray> = emptyList()

        fun sample(tMs: Long, g: Gray): Sample {
            val boxes = detect(g)
            val texts = ArrayList<String>()
            val rowOf = ArrayList<Int>()
            val rowSpan = ArrayList<IntArray>()   // each row's top and bottom
            var conf = 0f
            val now = ArrayList<Pair<IntArray, Pair<String, Float>>>()
            val thumbs = ArrayList<FloatArray>()
            for (b in boxes) {
                val th = thumb(g, b)
                // the same box with the same picture in it as a frame ago: the same words (a lyric stays for seconds)
                var read: Pair<String, Float>? = null
                for (k in last.indices) {
                    val o = last[k].first
                    if (Math.abs(o[0] - b[0]) <= 6 && Math.abs(o[1] - b[1]) <= 4 && Math.abs(o[2] - b[2]) <= 6 && Math.abs(o[3] - b[3]) <= 4
                        && diff(lastThumbs[k], th) < 10f) { read = last[k].second; break }
                }
                val r = read ?: recognize(g, b)
                now.add(b to r)
                thumbs.add(th)
                if (r.second >= 0.75f && hangulShare(r.first) >= 0.5f && r.first.trim().length >= 2) {
                    texts.add(r.first.trim())
                    val mid = (b[1] + b[3]) / 2
                    var row = rowSpan.indexOfFirst { mid >= it[0] && mid <= it[1] }
                    if (row < 0) { row = rowSpan.size; rowSpan.add(intArrayOf(b[1], b[3])) }
                    rowOf.add(row)
                    conf = Math.max(conf, r.second)
                }
            }
            last = now
            lastThumbs = thumbs
            return Sample(tMs, texts, conf, rowOf.toIntArray())
        }

        fun detect(g: Gray): List<IntArray> {
            val scale = 640.0 / Math.max(g.w, g.h)
            val nw = Math.max(32, Math.round(g.w * scale / 32).toInt() * 32)
            val nh = Math.max(32, Math.round(g.h * scale / 32).toInt() * 32)
            val small = resize(g, 0, 0, g.w, g.h, nw, nh)
            val x = FloatArray(3 * nw * nh)
            val plane = nw * nh
            for (c in 0 until 3) {
                val m = DET_MEAN[c]; val s = DET_STD[c]
                for (i in 0 until plane) x[c * plane + i] = (small[i] / 255f - m) / s
            }
            val prob = run(detS, x, longArrayOf(1, 3, nh.toLong(), nw.toLong()))
            val boxes = components(prob, nw, nh)
            val sx = g.w.toFloat() / nw; val sy = g.h.toFloat() / nh
            return boxes.map { b ->
                intArrayOf(Math.max(0, (b[0] * sx).toInt()), Math.max(0, (b[1] * sy).toInt()),
                    Math.min(g.w, Math.ceil((b[2] * sx).toDouble()).toInt()), Math.min(g.h, Math.ceil((b[3] * sy).toDouble()).toInt()))
            }.filter { it[3] - it[1] >= 6 && it[2] - it[0] >= 6 }.sortedWith(compareBy({ it[1] / 12 }, { it[0] }))
        }

        fun recognize(g: Gray, b: IntArray): Pair<String, Float> {
            val cw = b[2] - b[0]; val ch = b[3] - b[1]
            val w = Math.min(1600, Math.max(16, Math.ceil(48.0 * cw / ch).toInt()))
            val img = resize(g, b[0], b[1], cw, ch, w, 48)
            val plane = w * 48
            val x = FloatArray(3 * plane)
            for (i in 0 until plane) { val v = (img[i] / 255f - 0.5f) / 0.5f; x[i] = v; x[plane + i] = v; x[2 * plane + i] = v }
            val name = recS.inputNames.first()
            ai.onnxruntime.OnnxTensor.createTensor(env, java.nio.FloatBuffer.wrap(x), longArrayOf(1, 3, 48, w.toLong())).use { tin ->
                recS.run(mapOf(name to tin)).use { res ->
                    val t = res[0] as ai.onnxruntime.OnnxTensor
                    val shape = t.info.shape
                    val fb = t.floatBuffer
                    val out = FloatArray(fb.remaining()); fb.get(out)
                    return ctcDecode(out, shape[1].toInt(), shape[2].toInt(), chars)
                }
            }
        }

        private fun run(s: ai.onnxruntime.OrtSession, x: FloatArray, shape: LongArray): FloatArray {
            ai.onnxruntime.OnnxTensor.createTensor(env, java.nio.FloatBuffer.wrap(x), shape).use { tin ->
                s.run(mapOf(s.inputNames.first() to tin)).use { res ->
                    val fb = (res[0] as ai.onnxruntime.OnnxTensor).floatBuffer
                    val out = FloatArray(fb.remaining()); fb.get(out)
                    return out
                }
            }
        }
    }

    private val DET_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val DET_STD = floatArrayOf(0.229f, 0.224f, 0.225f)

    /** The region ([x], [y], [w]×[h]) of [g] scaled to [ow]×[oh] (bilinear), values 0..255. */
    @JvmStatic
    fun resize(g: Gray, x: Int, y: Int, w: Int, h: Int, ow: Int, oh: Int): FloatArray {
        val out = FloatArray(ow * oh)
        val fx = w.toFloat() / ow; val fy = h.toFloat() / oh
        for (j in 0 until oh) {
            val sy = ((j + 0.5f) * fy - 0.5f).coerceIn(0f, (h - 1).toFloat())
            val y0 = sy.toInt(); val y1 = Math.min(h - 1, y0 + 1); val ay = sy - y0
            val r0 = (y + y0) * g.w; val r1 = (y + y1) * g.w
            for (i in 0 until ow) {
                val sx = ((i + 0.5f) * fx - 0.5f).coerceIn(0f, (w - 1).toFloat())
                val x0 = sx.toInt(); val x1 = Math.min(w - 1, x0 + 1); val ax = sx - x0
                val a = (g.px[r0 + x + x0].toInt() and 255) * (1 - ax) + (g.px[r0 + x + x1].toInt() and 255) * ax
                val b = (g.px[r1 + x + x0].toInt() and 255) * (1 - ax) + (g.px[r1 + x + x1].toInt() and 255) * ax
                out[j * ow + i] = a * (1 - ay) + b * ay
            }
        }
        return out
    }

    private fun thumb(g: Gray, b: IntArray): FloatArray = resize(g, b[0], b[1], b[2] - b[0], b[3] - b[1], 32, 8)

    private fun diff(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += Math.abs(a[i] - b[i])
        return s / a.size
    }

    /**
     * Text boxes in a detection map (DB post-processing, upright boxes: lyric lines are level): the 4-connected areas
     * over 0.3 whose mean is at least 0.6, each grown by area × 1.5 / perimeter. {x0, y0, x1, y1} in map pixels.
     */
    @JvmStatic
    fun components(prob: FloatArray, w: Int, h: Int): List<FloatArray> {
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        val out = ArrayList<FloatArray>()
        for (start in 0 until w * h) {
            if (seen[start] || prob[start] <= 0.3f) continue
            var sp = 0
            stack[sp++] = start; seen[start] = true
            var minX = w; var minY = h; var maxX = -1; var maxY = -1
            var sum = 0.0; var n = 0
            while (sp > 0) {
                val p = stack[--sp]
                val px = p % w; val py = p / w
                sum += prob[p]; n++
                if (px < minX) minX = px; if (px > maxX) maxX = px
                if (py < minY) minY = py; if (py > maxY) maxY = py
                if (px > 0 && !seen[p - 1] && prob[p - 1] > 0.3f) { seen[p - 1] = true; stack[sp++] = p - 1 }
                if (px < w - 1 && !seen[p + 1] && prob[p + 1] > 0.3f) { seen[p + 1] = true; stack[sp++] = p + 1 }
                if (py > 0 && !seen[p - w] && prob[p - w] > 0.3f) { seen[p - w] = true; stack[sp++] = p - w }
                if (py < h - 1 && !seen[p + w] && prob[p + w] > 0.3f) { seen[p + w] = true; stack[sp++] = p + w }
            }
            val bw = maxX - minX + 1; val bh = maxY - minY + 1
            if (Math.min(bw, bh) < 3) continue
            if (sum / n < 0.6) continue
            val d = bw.toFloat() * bh * 1.5f / (2f * (bw + bh))
            out.add(floatArrayOf(Math.max(0f, minX - d), Math.max(0f, minY - d), Math.min(w.toFloat(), maxX + 1 + d), Math.min(h.toFloat(), maxY + 1 + d)))
        }
        return out
    }

    /** CTC greedy decoding of [t]×[c] class probabilities: blank is 0, class i is [chars] i-1. (text, mean probability) */
    @JvmStatic
    fun ctcDecode(out: FloatArray, t: Int, c: Int, chars: List<String>): Pair<String, Float> {
        val sb = StringBuilder()
        var sum = 0f; var n = 0; var last = -1
        for (i in 0 until t) {
            var best = 0; var bp = out[i * c]
            for (k in 1 until c) { val v = out[i * c + k]; if (v > bp) { bp = v; best = k } }
            if (best != 0 && best != last && best - 1 < chars.size) { sb.append(chars[best - 1]); sum += bp; n++ }
            last = best
        }
        return sb.toString().replace(Regex("\\s+"), " ") to (if (n == 0) 0f else sum / n)
    }

    @JvmStatic
    fun hangulShare(s: String): Float {
        var letters = 0; var hangul = 0
        for (ch in s) if (Character.isLetter(ch)) { letters++; if (ch in '가'..'힣') hangul++ }
        return if (letters == 0) 0f else hangul.toFloat() / letters
    }

    // ---- frames → timed lines → the lyrics -----------------------------------------------------------------------------

    class Cue(@JvmField val startMs: Long, @JvmField val endMs: Long, @JvmField val text: String)

    private fun key(s: String) = s.filterNot { it.isWhitespace() }

    /** A frame's Korean as one text: boxes on one row joined by a space, rows by a line break. */
    private fun frameText(s: Sample, still: Set<String>): String {
        val sb = StringBuilder()
        var row = -1
        for (i in s.texts.indices.sortedBy { s.rows?.getOrNull(it) ?: it }) {
            val t = s.texts[i]
            if (key(t) in still) continue
            val r = s.rows?.getOrNull(i) ?: i
            if (sb.isNotEmpty()) sb.append(if (r == row) ' ' else '\n')
            sb.append(t)
            row = r
        }
        return sb.toString()
    }

    @JvmStatic
    fun similarity(a: String, b: String): Float {
        val x = key(a); val y = key(b)
        if (x.isEmpty() || y.isEmpty()) return 0f
        var prev = IntArray(y.length + 1) { it }
        for (i in 1..x.length) {
            val cur = IntArray(y.length + 1)
            cur[0] = i
            for (j in 1..y.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (x[i - 1] == y[j - 1]) 0 else 1)
            prev = cur
        }
        return 1f - prev[y.length].toFloat() / Math.max(x.length, y.length)
    }

    /**
     * Frames read [stepMs] apart → the Korean lines and when they were on screen. Words that stay on screen through
     * much of the video (a channel's name, the song's title) are left out; one frame without the line (a flash, a
     * misread) does not split it; of the ways a line was read, the most frequent wins.
     */
    @JvmStatic
    fun buildCues(samples: List<Sample>, stepMs: Long): List<Cue> {
        val withText = samples.count { it.texts.isNotEmpty() }
        val seen = HashMap<String, Int>()
        for (s in samples) for (k in s.texts.map { key(it) }.toSet()) seen[k] = (seen[k] ?: 0) + 1
        val still = seen.filter { withText >= 10 && it.value > withText * 0.4 }.keys
        val out = ArrayList<Cue>()
        var cur = ArrayList<Pair<Sample, String>>()
        var gap = 0
        fun close() {
            if (cur.isEmpty()) return
            val counts = cur.groupingBy { it.second }.eachCount()
            val text = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length }).first().key
            val conf = cur.maxOf { it.first.conf }
            if (cur.size >= 2 || conf >= 0.85f) out.add(Cue(cur.first().first.tMs, cur.last().first.tMs + stepMs, text))
            cur = ArrayList()
        }
        for (s in samples) {
            val text = frameText(s, still)
            if (text.isEmpty()) {
                if (cur.isNotEmpty() && ++gap > 1) { close(); gap = 0 }
                continue
            }
            if (cur.isNotEmpty() && similarity(text, cur.last().second) < 0.6f) close()
            gap = 0
            cur.add(s to text)
        }
        close()
        return out
    }

    /**
     * The video's offset against the lyrics (ms to add to a lyrics time to get the video's): the one that lines up the
     * most cue starts with line starts (within 0.8 s), of equals the closest fit. Null when too few line up.
     */
    @JvmStatic
    fun offset(lineStarts: LongArray, cues: List<Cue>): Long? {
        if (lineStarts.isEmpty() || cues.isEmpty()) return null
        val sorted = lineStarts.sortedArray()
        var best = -1; var bestOff = 0L; var bestFar = Long.MAX_VALUE
        var off = -60_000L
        while (off <= 60_000L) {
            var n = 0; var far = 0L
            for (c in cues) {
                val want = c.startMs - off
                var i = java.util.Arrays.binarySearch(sorted, want)
                if (i < 0) i = -i - 1
                val near = minOf(if (i < sorted.size) Math.abs(sorted[i] - want) else Long.MAX_VALUE,
                    if (i > 0) Math.abs(sorted[i - 1] - want) else Long.MAX_VALUE)
                if (near <= 800) { n++; far += near }
            }
            if (n > best || (n == best && (far < bestFar || (far == bestFar && Math.abs(off) < Math.abs(bestOff))))) { best = n; bestOff = off; bestFar = far }
            off += 100
        }
        return if (best >= 4 && best >= cues.size * 0.3) bestOff else null
    }

    /**
     * Puts [cues] on [r]'s synced lines (main thread, from [Lyrics.addLateTranslation]): each cue on the line it overlaps
     * most once moved by the offset. Lines that get one take it as their translation; the others keep theirs (an
     * engine's). Returns how many lines got one (0: nothing changed).
     */
    @JvmStatic
    fun applyCues(r: Lyrics.Result, cues: List<Cue>, id: String?, title: String, log: StringBuilder? = null): Int {
        if (!r.synced || r.lines.isEmpty()) return 0
        val lines = r.lines
        val sung = lines.indices.filter { i -> lines[i].text?.any { Character.isLetter(it) } == true }
        val off = offset(LongArray(sung.size) { lines[sung[it]].time }, cues)
        if (off == null) { id?.let { note(it, "asked: the lines read did not line up with these lyrics", log) }; return 0 }
        val ends = LongArray(lines.size) { i ->
            val l = lines[i]
            val next = if (i + 1 < lines.size) lines[i + 1].time else l.time + 5000
            Math.min(l.time + 10_000, if (l.explicitEnd && l.endTime > l.time) l.endTime else next)
        }
        val got = LinkedHashMap<Int, MutableList<String>>()
        for (c in cues) {
            val cs = c.startMs - off; val ce = c.endMs - off
            var bestI = -1; var bestOv = 0L
            for (i in sung) {
                val ov = Math.min(ce, ends[i]) - Math.max(cs, lines[i].time)
                if (ov > bestOv) { bestOv = ov; bestI = i }
            }
            if (bestI < 0) continue
            val need = 0.4 * Math.min(ce - cs, ends[bestI] - lines[bestI].time)
            if (bestOv < need) continue
            val l = got.getOrPut(bestI) { ArrayList() }
            if (l.none { key(it) == key(c.text) }) l.add(c.text)
        }
        if (got.size < 3 || got.size < sung.size * 0.25) {
            id?.let { note(it, "asked: only " + got.size + " of " + sung.size + " lines matched \"" + title + "\"", log) }
            return 0
        }
        // (user 2026-12-02, "발음과 번역을 구분 못하네") a video that shows how the line sounds as well as what it means:
        // the row (or words) that sound like the line go on its pronunciation line, the rest is the translation
        val chinese = !LyricsPron.isJapanese(r)
        val reads = HashMap<Int, Reading>()
        var sure = 0; var first = 0
        for ((i, l) in got) {
            val rd = reading(lines[i], chinese).also { reads[i] = it }
            for (text in l) bestSure(text, rd)?.let { sure++; if (it.pronFirst) first++ }
        }
        val split = sure >= 3
        val pronFirst = first * 2 >= sure
        for ((i, l) in got) {
            val pr = ArrayList<String>(); val tr = ArrayList<String>()
            for (text in l) {
                val p = if (split) choose(text, reads[i]!!, pronFirst) else null
                if (p == null) tr.add(text.replace('\n', ' ')) else { pr.add(p.pron); if (p.trans.isNotEmpty()) tr.add(p.trans) }
            }
            val ln = lines[i]
            if (pr.isNotEmpty() && ln.pron.isNullOrBlank()) ln.pron = pr.joinToString(" ")
            if (tr.isNotEmpty()) ln.trans = tr.joinToString(" ")
            else if (ln.trans != null && pr.any { key(ln.trans).contains(key(it)) }) ln.trans = null   // (an earlier reading's joined lines)
        }
        if (r.source?.contains("YouTube OCR") != true) r.source = if (r.source.isNullOrEmpty()) "YouTube OCR" else "YouTube OCR · " + r.source
        id?.let { note(it, "used: " + got.size + " of " + sung.size + " lines from \"" + title + "\" (video " + (if (off >= 0) "+" else "") + off / 100 / 10.0 + " s)", log) }
        return got.size
    }

    // ---- a cue's pronunciation and its translation --------------------------------------------------------------------

    private val KANA_RUN = Regex("[\\u3041-\\u3096\\u30A1-\\u30FA\\u30FC]+")

    /**
     * Hangul as sounds, one a syllable: the first consonant (plain, tense and aspirated alike: 타 따 다) and the vowel
     * (애 에 alike); the final is left out (갓 가, 돈 도), as Japanese written in Hangul varies most there.
     */
    @JvmStatic
    fun sounds(s: String?): IntArray {
        if (s == null) return IntArray(0)
        val out = ArrayList<Int>()
        for (ch in s) {
            if (ch !in '가'..'힣') continue
            val i = ch - '가'
            val l = when (val c = i / 588) { 1, 15 -> 0; 4, 16 -> 3; 8, 17 -> 7; 10 -> 9; 13, 14 -> 12; else -> c }
            val v = when (val c = (i % 588) / 28) { 1 -> 5; 3 -> 7; 10, 11 -> 15; else -> c }
            out.add(l * 21 + v)
        }
        return out.toIntArray()
    }

    private fun lcs(a: IntArray, b: IntArray): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        var prev = IntArray(b.size + 1)
        for (x in a) {
            val cur = IntArray(b.size + 1)
            for (j in b.indices) cur[j + 1] = if (x == b[j]) prev[j] + 1 else Math.max(prev[j + 1], cur[j])
            prev = cur
        }
        return prev[b.size]
    }

    /**
     * What a lyric line is known to sound like: its own pronunciation line when it has one, else its kana read as
     * Hangul (kanji have no known reading, so only part of the line); [syllables]: about how many Hangul syllables
     * the whole line takes to say (0: unknown).
     */
    private class Reading(val sounds: IntArray, val syllables: Double)

    private fun reading(l: Lyrics.Line, chinese: Boolean): Reading {
        l.pron?.takeIf { it.isNotBlank() }?.let { val x = sounds(it); return Reading(x, x.size.toDouble()) }
        val text = l.text ?: ""
        val sb = StringBuilder()
        for (m in KANA_RUN.findAll(text)) LyricsPron.kanaToHangul(m.value)?.let { sb.append(it) }
        var n = 0.0
        for (ch in text) when {
            ch in "ぁぃぅぇぉゃゅょゎっんァィゥェォャュョヮッンー" -> {}
            ch in 'ぁ'..'ゖ' || ch in 'ァ'..'ヺ' -> n += 1.0
            ch in '一'..'鿿' || ch == '々' -> n += if (chinese) 1.0 else 1.7
        }
        return Reading(sounds(sb.toString()), n)
    }

    /** One way to read a cue: [pron] what the line sounds like, [trans] the rest (may be empty). */
    private class Pick(val pron: String, val trans: String, val pronFirst: Boolean, val byRows: Boolean,
                       val sounded: Double, val elsewhere: Double, val lengthOff: Double)

    /** The ways a cue splits: between its rows on screen when it has more than one, else between its words. */
    private fun picks(text: String, rd: Reading): List<Pick> {
        val rows = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val byRows = rows.size > 1
        val units = if (byRows) rows else text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (units.isEmpty()) return emptyList()
        fun pick(p: String, t: String, firstP: Boolean): Pick {
            val n = rd.sounds.size.toDouble()
            val sp = if (n == 0.0) 0.0 else lcs(sounds(p), rd.sounds) / n
            val st = if (n == 0.0 || t.isEmpty()) 0.0 else lcs(sounds(t), rd.sounds) / n
            val off = if (rd.syllables > 0) Math.abs(sounds(p).size - rd.syllables) / rd.syllables else 1.0
            return Pick(p, t, firstP, byRows, sp, st, off)
        }
        val out = ArrayList<Pick>()
        for (k in 1 until units.size) {
            val a = units.subList(0, k).joinToString(" "); val b = units.subList(k, units.size).joinToString(" ")
            out.add(pick(a, b, true)); out.add(pick(b, a, false))
        }
        out.add(pick(units.joinToString(" "), "", true))
        return out
    }

    private fun Pick.score() = sounded - elsewhere - 0.5 * Math.min(lengthOff, 1.0)

    /** The split that plainly sounds like the line (null: none does). */
    private fun bestSure(text: String, rd: Reading): Pick? {
        if (rd.sounds.size < 3) return null
        return picks(text, rd).filter {
            it.sounded >= 0.6 && it.sounded - it.elsewhere >= 0.3 && it.lengthOff <= (if (it.trans.isEmpty()) 0.3 else 0.5)
        }.maxByOrNull { it.score() }
    }

    /**
     * A cue's split once the video is known to show pronunciations, [pronFirst] (above the translation or before it):
     * the sure one, else the likeliest in that order when it still sounds more like the line than the rest does, or
     * (a line with no known sound, all kanji) when its rows are the length the line takes to say. Null: all translation.
     */
    private fun choose(text: String, rd: Reading, pronFirst: Boolean): Pick? {
        bestSure(text, rd)?.takeIf { it.pronFirst == pronFirst || it.trans.isEmpty() }?.let { return it }
        val inOrder = picks(text, rd).filter { it.pronFirst == pronFirst && it.trans.isNotEmpty() }
        return if (rd.sounds.size >= 2) inOrder.filter { it.sounded >= 0.35 && it.sounded > it.elsewhere && it.lengthOff <= 0.5 }.maxByOrNull { it.score() }
        else inOrder.filter { it.byRows && it.lengthOff <= 0.35 }.minByOrNull { it.lengthOff }
    }

    /** Lyrics whose translation came from a video read earlier, put on them again (a newer way of splitting lines). */
    @JvmStatic
    fun reapplies(c: Context?, r: Lyrics.Result?, id: String?): Boolean =
        !off && r?.source?.contains("YouTube OCR") == true && id != null && readCues(c, id) != null

    // ---- models -----------------------------------------------------------------------------------------------------

    @Volatile private var loaded: Engine? = null

    private fun engine(ctx: Context, log: StringBuilder): Engine? {
        loaded?.let { return it }
        val dir = File(ctx.filesDir, "models")
        val files = ArrayList<File>()
        for (m in listOf(DET, REC, DICT)) {
            val f = File(dir, m.local)
            if (!(f.isFile && f.length() > 0) && !download(m, f)) { log.append("model ").append(m.remote).append(": download failed\n"); return null }
            files.add(f)
        }
        return try { Engine(files[0], files[1], files[2]).also { loaded = it } } catch (e: Throwable) {
            log.append("models: ").append(e.message).append('\n')
            files.forEach { it.delete() }   // fetched again next time
            null
        }
    }

    private fun download(m: ModelFile, dest: File): Boolean {
        val url = URL("https://$MODEL_HOST/monkt/paddleocr-onnx/resolve/$MODEL_REV/" + m.remote)
        dest.parentFile?.mkdirs()
        val part = File(dest.parentFile, dest.name + ".part")
        val c = url.openConnection() as HttpsURLConnection
        c.connectTimeout = 20_000; c.readTimeout = 60_000
        c.instanceFollowRedirects = true   // (to the file host; HTTPS only)
        try {
            if (c.responseCode != 200 || c.url.protocol != "https") return false
            val md = MessageDigest.getInstance("SHA-256")
            c.inputStream.use { ins ->
                FileOutputStream(part).use { out ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        md.update(buf, 0, n); out.write(buf, 0, n)
                    }
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (!hex.equals(m.sha256, ignoreCase = true)) { part.delete(); return false }
            return part.renameTo(dest)
        } catch (e: Throwable) {
            part.delete(); return false
        } finally { c.disconnect() }
    }

    // ---- what was read, and songs without a video ---------------------------------------------------------------------

    class Saved(@JvmField val title: String, @JvmField val cues: List<Cue>)

    private fun cacheDir(c: Context?): File? {
        dirForTest?.let { return it }
        val ctx = c ?: Img.appContext ?: return null
        return File(ctx.cacheDir, "lyrics_ocr")
    }

    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")

    @JvmStatic
    fun saveCues(c: Context?, id: String, title: String, cues: List<Cue>) {
        val d = cacheDir(c) ?: return
        d.mkdirs()
        val a = JSONArray()
        for (q in cues) a.put(JSONArray().put(q.startMs).put(q.endMs).put(q.text))
        try { File(d, safe(id) + ".json").writeText(JSONObject().put("title", title).put("cues", a).toString()) } catch (_: Exception) {}
    }

    @JvmStatic
    fun readCues(c: Context?, id: String): Saved? {
        val f = File(cacheDir(c) ?: return null, safe(id) + ".json")
        if (!f.isFile) return null
        return try {
            val o = JSONObject(f.readText())
            val a = o.getJSONArray("cues")
            Saved(o.optString("title", ""), (0 until a.length()).map { val q = a.getJSONArray(it); Cue(q.getLong(0), q.getLong(1), q.getString(2)) })
        } catch (e: Exception) { null }
    }

    private fun isMiss(c: Context, id: String): Boolean = synchronized(missLock) {
        val f = File(cacheDir(c) ?: return false, safe(id) + ".miss")
        f.isFile && System.currentTimeMillis() - f.lastModified() < MISS_TTL_MS
    }

    private fun miss(c: Context, id: String): Unit = synchronized(missLock) {
        val d = cacheDir(c) ?: return
        d.mkdirs()
        try { File(d, safe(id) + ".miss").writeText("") } catch (_: Exception) {}
    }
}
