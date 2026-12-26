package com.oneuibook.siren.next.lyrics

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.oneuibook.siren.next.state.Track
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
object VideoOcr {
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
    val MAIN = Handler(Looper.getMainLooper())
    /** The app (set at its start): where the models and what was read are kept. */
    @Volatile var appContext: Context? = null
    /** YouTube's search page is read through this. */
    @Volatile var http: LyricsHttp = LyricsHttp.URL
    /**
     * Changes the lyrics a song shows now (old Lyrics.addLateTranslation): given the song's id and a function from its
     * lyrics to the new ones (null: no change); true when they were changed. Set by the app to its lyrics store.
     */
    @Volatile var amend: (String, (Lyrics) -> Lyrics?) -> Boolean = { _, _ -> false }

    /** Off in unit tests (no network, no models) unless a test turns it on. */
    var off: Boolean = "robolectric" == android.os.Build.FINGERPRINT
    var dirForTest: File? = null

    // (user 2026-12-02, "영상읽기 진도 정도는 알려줬으면 좋겠네"): how far the reading of each song's video is
    private val PROGRESS = ConcurrentHashMap<String, Int>()
    /** Run on the main thread when a song's progress changes (the player redraws its source line). */
    @Volatile var onProgress: Runnable? = null

    /** How far [trackId]'s video reading is, 0–99, or -1 when none runs. */
    fun progress(trackId: String?): Int = if (trackId == null) -1 else PROGRESS[trackId] ?: -1

    private fun setProgress(id: String, p: Int) {
        val before = PROGRESS[id] ?: -1
        if (p < 0) PROGRESS.remove(id) else PROGRESS[id] = Math.min(99, Math.max(0, p))
        if ((PROGRESS[id] ?: -1) != before) onProgress?.let { MAIN.post(it) }
    }

    /** What the last look at this song did (lyrics info sheet), or null when it was not looked at in this run. */
    fun diag(trackId: String?): String? = if (trackId == null) null else DIAG[trackId]

    private fun note(id: String, what: String, log: StringBuilder? = null) {
        DIAG[id] = what + if (log != null && log.isNotEmpty()) "\n" + log.toString().trim() else ""
    }

    /** Settings > Lyrics switch (user 2026-12-02, "유튜브 가사 직접 읽기는 설정 접근법이 없나?"); on by default. */
    const val PREF_ENABLED = "lyr_video_ocr"

    fun enabled(c: Context?): Boolean {
        val ctx = c ?: appContext ?: return true
        return ctx.getSharedPreferences("siren", Context.MODE_PRIVATE).getBoolean(PREF_ENABLED, true)
    }

    fun clear(c: Context?) {
        synchronized(missLock) { cacheDir(c)?.listFiles()?.forEach { it.delete() } }
        DIAG.clear()
    }

    /**
     * Worker thread (the lyrics lookup): looks for a lyric video with Korean lines for [t] in the background when its
     * lyrics [r] want them. Returns at once.
     */
    fun request(ctx: Context?, t: Track) {
        if (off || ctx == null) return
        val id = t.id.value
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
    fun pending(id: String?): Boolean = id != null && id in waiting

    /** How many songs' videos are queued or being read. */
    fun pendingCount(): Int = waiting.size

    /** True when [id]'s video was read (lines kept) or found to have none (kept 14 days): nothing left to read. */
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

    fun chargingOnly(c: Context?): Boolean {
        val ctx = c ?: appContext ?: return true
        return ctx.getSharedPreferences("siren", Context.MODE_PRIVATE).getBoolean(PREF_CHARGING, true)
    }

    private fun charging(c: Context): Boolean =
        try { c.getSystemService(android.os.BatteryManager::class.java)?.isCharging == true } catch (_: Exception) { false }

    /** True while [id]'s video is queued or being read, by itself or by hand. */
    fun busy(id: String): Boolean = id in waiting || id in byHandNow

    private val byHandNow: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * The words for what a reading came to (old LyricsPick.videoOutcome). (0.0.15 OCR O1: "did not match" was said for
     * every other end; lines too few, a video that could not be had and a reading that stopped are said apart.)
     */
    fun outcomeText(code: Int): Int = when (code) {
        FOUND -> com.oneuibook.siren.next.R.string.lyrics_video_done
        NO_VIDEO -> com.oneuibook.siren.next.R.string.lyrics_video_none
        BLOCKED -> com.oneuibook.siren.next.R.string.lyrics_video_blocked
        NO_MATCH -> com.oneuibook.siren.next.R.string.lyrics_video_nomatch
        NO_MODELS -> com.oneuibook.siren.next.R.string.lyrics_video_models
        FEW_LINES -> com.oneuibook.siren.next.R.string.lyrics_video_few
        NO_WINDOW -> com.oneuibook.siren.next.R.string.lyrics_video_window
        STOPPED -> com.oneuibook.siren.next.R.string.lyrics_video_stopped
        NO_SYNC -> com.oneuibook.siren.next.R.string.lyrics_video_no_sync
        WAIT_WIFI -> com.oneuibook.siren.next.R.string.lyrics_video_wait_wifi
        WAIT_CHARGING -> com.oneuibook.siren.next.R.string.lyrics_video_wait_charging
        MISS_KEPT -> com.oneuibook.siren.next.R.string.lyrics_video_miss_kept
        else -> com.oneuibook.siren.next.R.string.lyrics_hook_failed
    }

    /** A code in words for the self test and the readings kept ([VideoRecord.line]). */
    fun codeName(code: Int): String = when (code) {
        FOUND -> "found"; NO_VIDEO -> "no lyric video"; BLOCKED -> "video could not be fetched"; NO_MATCH -> "lines did not line up"
        NO_MODELS -> "models not downloaded"; SKIPPED -> "skipped"; FEW_LINES -> "too few Korean lines"
        NO_WINDOW -> "app not open to watch"; STOPPED -> "stopped"; NO_SYNC -> "nothing to put the lines on"
        WAIT_WIFI -> "waits for Wi-Fi"; WAIT_CHARGING -> "waits for charging"; MISS_KEPT -> "no video last time (kept 14 days)"
        else -> "code $code"
    }

    /** The note a reading that found nothing ends on: with the log's last line, the reason (one video's lines too few, …). */
    internal fun nothingFound(log: CharSequence): String =
        "asked: nothing usable found" + (log.lines().lastOrNull { it.isNotBlank() }?.trim()?.let { ": $it" } ?: "")

    /** What a reading asked by hand ([readNow]) came to. */
    const val FOUND = 0
    const val NO_VIDEO = 1
    const val BLOCKED = 2
    const val NO_MATCH = 3
    const val NO_MODELS = 4
    const val SKIPPED = 5
    // (0.0.15 OCR O1/O3: the ends said apart, and why a reading by itself waits)
    const val FEW_LINES = 6
    const val NO_WINDOW = 7
    const val STOPPED = 8
    const val NO_SYNC = 9
    const val WAIT_WIFI = 10
    const val WAIT_CHARGING = 11
    const val MISS_KEPT = 12
    /** Readings that only waited (nothing fetched). */
    val WAITS = setOf(WAIT_WIFI, WAIT_CHARGING, MISS_KEPT)
    /** (lines read before, put on again: not a reading, not kept) */
    private const val REUSED = -2

    /**
     * Reads a lyric video for [t] now (user 2026-12-02, "유튜브 영상으로 된 가사들 직접 읽는 기능을 호출할 스위치"), from the
     * "link lyrics by hand" sheet: [videoId] when given, else the same search as the background one. Asked by hand, so it
     * also runs on mobile data and for a song remembered as having no such video, and (0.0.15 OCR O2) over a translation
     * the lyrics have: the video's lines take its place when they line up, else it stays. (0.0.15 OCR O1) a song linked
     * by hand gets them in its pin, as the translation picked ([byHandPut]). [done] gets one of the codes above on the
     * main thread. Returns at once.
     */
    fun readNow(ctx: Context, t: Track, videoId: String?, done: (Int) -> Unit) {
        val id = t.id.value
        if (off) { MAIN.post { done(SKIPPED) }; return }
        val app = ctx.applicationContext
        note(id, "waiting (asked by hand)")
        byHandNow.add(id)
        work.execute {
            val code = try { run(app, t, true, videoId) } catch (e: Throwable) {
                note(id, "stopped (" + e.javaClass.simpleName + ": " + e.message + ")"); STOPPED
            } finally { setProgress(id, -1); byHandNow.remove(id) }
            MAIN.post { done(code) }
        }
    }

    /**
     * 0.0.15 OCR O1 (SirenApp:300 refused every song linked by hand, so a reading by hand of one ended, after the whole
     * video, on "did not match"): the lines of a video read by hand on a song linked by hand, set by the app to
     * [LyricsLink.putVideo]. (song, video id, video title, cues) → true put on, false they did not line up; null: the song
     * is not linked by hand (they go on the lyrics it shows, through [amend]).
     */
    @Volatile var byHandPut: (Track, String, String, List<Cue>) -> Boolean? = { _, _, _, _ -> null }

    /** 0.0.15 OCR O3: the readings kept, in the app's files (or [recordsForTest]). */
    fun records(c: Context?): VideoRecords? {
        recordsForTest?.let { return VideoRecords(it) }
        val ctx = c ?: appContext ?: return null
        return VideoRecords(File(ctx.filesDir, VideoRecords.FILE))
    }
    var recordsForTest: File? = null

    /** The song's last reading kept (the link sheet's line under the reading row), or null. Worker thread. */
    fun lastRecord(c: Context?, id: String): VideoRecord? = runCatching { records(c)?.last(id) }.getOrNull()

    /** The reading going on on this thread: its steps are noted as they go (0.0.15 OCR O3). */
    private val trace = ThreadLocal<VideoRecord?>()
    private fun step(s: String) { trace.get()?.step(s) }

    private fun run(ctx: Context, t: Track, byHand: Boolean = false, videoId: String? = null): Int {
        val id = t.id.value
        val rec = VideoRecord(id, listOf(t.artist, t.title).filter { it.isNotEmpty() }.joinToString(" - "), System.currentTimeMillis(), byHand,
            video = videoId ?: "")
        trace.set(rec)
        var code = STOPPED
        try {
            code = look(ctx, t, byHand, videoId)
            return if (code == REUSED) FOUND else code
        } catch (e: Throwable) {
            rec.step("stopped: " + e.javaClass.simpleName)
            throw e
        } finally {
            trace.remove()
            if (code != REUSED) {
                rec.code = code
                rec.note = DIAG[id]?.lineSequence()?.firstOrNull().orEmpty()
                runCatching { records(ctx)?.add(rec) }
            }
        }
    }

    private fun look(ctx: Context, t: Track, byHand: Boolean, videoId: String?): Int {
        val id = t.id.value
        // lines read before: put on the lyrics again (no network)
        if (videoId == null) readCues(ctx, id)?.let { saved ->
            if (!byHand) {
                var fits: Boolean? = null
                val on = amend(id) { r ->
                    if (saved.untried && !saved.byHand && !takes(r)) null
                    else again(r, saved, id).also { fits = it != null }?.takeIf { n -> n.lines.map { it.trans to it.pron } != r.lines.map { it.trans to it.pron } }
                }
                // (lines read while the song's lyrics were not to be had meet them for the first time: they fit and are kept
                // from now on, or are another recording's, which is what is remembered then)
                if (saved.untried && (on || fits == true)) saveCues(ctx, id, saved.title, saved.cues, saved.byHand, saved.video)
                else if (saved.untried && fits == false) {
                    dropCues(ctx, id)
                    if (!saved.byHand) miss(ctx, id)
                    note(id, "the lines read before from \"" + saved.title + "\" did not line up with these lyrics")
                }
                return REUSED
            }
            // (0.0.15 OCR O1/O2: asked by hand, the lines kept go on as a reading by hand's would; when they don't, read anew)
            if (put(ctx, t, true, saved.video, saved.title, saved.cues, null, keep = false)) {
                note(id, "used: the lines read before from \"" + saved.title + "\""); step("lines read before put on"); return FOUND
            }
            step("lines read before did not line up: read anew")
        }
        noWindow = false
        stoppedWhy = null
        if (!byHand && isMiss(ctx, id)) { note(id, "not asked: no lyric video with Korean lines when last asked (kept 14 days)"); return MISS_KEPT }
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        if (!byHand && (cm == null || cm.activeNetwork == null || cm.isActiveNetworkMetered)) {
            queued.remove(id)   // asked again when the song plays on Wi-Fi
            note(id, "not asked: waits for Wi-Fi (a video is downloaded)")
            return WAIT_WIFI
        }
        if (!byHand && chargingOnly(ctx) && !charging(ctx)) {
            queued.remove(id)   // asked again when the song plays while charging
            note(id, "not asked: waits for charging (Settings > Lyrics)")
            return WAIT_CHARGING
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
        val artist = LyricsText.primaryArtist(t.artist)
        val clean = LyricsText.cleanTitle(t.title)
        val alt = LyricsTitle.known(t.id.value)   // (the title in its own script, old LyricsTitle)
        var answered = false
        var videos = 0
        var unread = 0
        var unmatched = 0
        var untried: String? = null
        val queries = if (videoId != null) listOf("") else listOf("$artist ${alt ?: clean} 가사 번역", "$artist ${alt ?: clean} 한글 자막")
        for (q in queries) {
            val list = if (videoId != null) {
                answered = true
                listOf(YouTube.Video(videoId, videoId, "", t.durationMs, false))
            } else {
                note(id, "searching YouTube", log)
                val body = YouTube.searchPage(http, q, 8000)
                if (body == null) { log.append("search: no answer\n"); step("search: no answer"); continue }
                answered = true
                val all = YouTube.parseSearch(body)
                pick(all, artist, clean, alt, t.durationMs).also { p ->
                    step("search: " + all.size + " results, " + p.size + " lyric videos")
                    trace.get()?.let { it.searchHits = Math.max(0, it.searchHits) + all.size }
                }
            }
            if (list.isEmpty()) { log.append("search \"").append(q).append("\": no lyric video\n"); continue }
            for (v in list.take(2)) {
                videos++
                trace.get()?.video = v.id
                setProgress(id, 0)
                val cues = read(ctx, engine, v, id, log)
                if (cues == null) { unread++; continue }
                if (cues.size < 4) { log.append(v.title).append(": ").append(cues.size).append(" Korean lines on screen\n"); step("too few Korean lines (" + cues.size + ")"); continue }
                val on = place(ctx, t, byHand, v.id, v.title, cues, log)
                if (on == Placed.ON) return FOUND
                if (on == Placed.NOTHING_THERE) {
                    // (the song's lyrics were not to be had: what was read is kept, and put on them when they are)
                    untried = v.title
                    log.append(v.title).append(": ").append(cues.size).append(" lines kept until the song's lyrics are there\n")
                    step("lines kept: no lyrics to put them on now")
                    break
                }
                unmatched++
                log.append(v.title).append(": ").append(cues.size).append(" lines did not line up with these lyrics\n")
                step("lines did not line up")
            }
            break
        }
        untried?.let { title -> note(id, "read: the lines of \"$title\" are kept until the song's lyrics are there", log); queued.remove(id); return NO_SYNC }
        stoppedWhy?.let { why -> note(id, "stopped ($why): read again later", log); return STOPPED }
        // (0.0.8, Ally's check: a reading that reached 99 % ended on "nothing usable found", the reason only further down
        // the log: the last thing the log says comes with it, for the source sheet and the toast's line)
        note(id, nothingFound(log), log)
        // (2026-12-02: a song whose videos could only be watched, asked while the app was in the background (Pregen's run
        // over liked songs), is read again when the app is open, not remembered as having none)
        if (noWindow && unread == videos) { queued.remove(id); note(id, "not read yet: the app was not open to watch the video", log); return NO_WINDOW }
        if (answered && !byHand) miss(ctx, id)
        // (0.0.15 OCR O1: said apart: lines that did not line up, too few lines read, no video to be had)
        return when {
            videos == 0 -> NO_VIDEO
            unread == videos -> BLOCKED
            unmatched > 0 -> NO_MATCH
            else -> FEW_LINES
        }
    }

    /**
     * Puts [cues] read off a video ([video], [title]) on [t]'s lyrics; true when they went on. By itself: on lyrics
     * without a translation of their own ([takes]). (0.0.15 OCR O1/O2) by hand: on a song linked by hand through its pin
     * ([byHandPut]), else on the lyrics shown in place of their translation ([handOn]). What went on is kept to be put on
     * again ([saveCues], [reapplies]) unless [keep] is false; a pin keeps its own.
     */
    internal fun put(ctx: Context?, t: Track, byHand: Boolean, video: String, title: String, cues: List<Cue>, log: StringBuilder?, keep: Boolean = true): Boolean =
        place(ctx, t, byHand, video, title, cues, log, keep) == Placed.ON

    /** What [place] came to: the lines are on; they did not line up with the song's lyrics; there were none to compare them with (none kept, or with a translation of their own). */
    internal enum class Placed { ON, NO_FIT, NOTHING_THERE }

    /**
     * [put], told apart why not. Lines that met no lyrics are kept too, marked so ([Saved.untried]): a video read for minutes
     * is not thrown away because the song was no longer there (audit LYRICSUI-1).
     */
    internal fun place(ctx: Context?, t: Track, byHand: Boolean, video: String, title: String, cues: List<Cue>, log: StringBuilder?, keep: Boolean = true): Placed {
        val id = t.id.value
        var pinned = false
        var met = false
        val used = if (!byHand) amend(id) { r -> if (!takes(r)) null else { met = true; applyCues(r, cues, id, title, log)?.lyrics } }
            else byHandPut(t, video, title, cues)?.also { pinned = true } ?: amend(id) { r -> met = true; handOn(r, cues, id, title, log) }
        val r = if (used) Placed.ON else if (met || pinned) Placed.NO_FIT else Placed.NOTHING_THERE
        if (r != Placed.NO_FIT && keep && !pinned) saveCues(ctx, id, title, cues, byHand, video, untried = r == Placed.NOTHING_THERE)
        return r
    }

    /** Lines kept put on [r] again: by hand over its translation, else only where [takes] lets them. */
    private fun again(r: Lyrics, saved: Saved, id: String): Lyrics? =
        if (saved.byHand) handOn(r, saved.cues, id, saved.title) else if (!takes(r)) null else applyCues(r, saved.cues, id, saved.title)?.lyrics

    /**
     * 0.0.15 OCR O2: [r] with [cues] as its translation, read by hand: the translation it had is dropped first (lines,
     * times and pronunciations stay); null when they don't line up (it keeps its own).
     */
    fun handOn(r: Lyrics, cues: List<Cue>, id: String?, title: String, log: StringBuilder? = null): Lyrics? =
        if (!r.synced || r.lines.isEmpty()) null else applyCues(bare(r), cues, id, title, log)?.lyrics

    /** [r] without its translation (lines, times and pronunciations kept). */
    fun bare(r: Lyrics): Lyrics = r.copy(lines = r.lines.map { it.copy(trans = null) }, transBy = null, page = null)

    // ---- which video ----------------------------------------------------------------------------------------------

    private val LYRIC_VIDEO = Regex("(?i)한글|가사|번역|자막|해석|발음|lyrics?|\\bko(r|rean)?\\s*sub|\\[kor")
    /** A Korean lyric video's own words (3.0.1 O8: "lyrics" alone was taken, and an English lyric video read to its end). */
    private val KOREAN_VIDEO = Regex("(?i)한글|가사|번역|자막|해석|발음|\\bko(r|rean)?\\s*sub|\\[kor")
    private val NOT_IT = Regex("(?i)cover|歌ってみた|弾いてみた|reaction|リアクション|karaoke|カラオケ|piano|instrumental|off vocal|커버|반응|노래방|1\\s*hour|1시간|playlist|플레이리스트|모음" +
        // (3.0.1 O8: another singer's or another cut's video)
        "|\\bver\\.|\\bversion\\b|歌詞付|\\bcovered\\b")

    /**
     * Fan lyric videos of this song, best first: this title, a "가사/번역/자막" title, about the recording's length;
     * Korean in its title or channel, or one of those words (3.0.1 O8).
     */
    fun pick(all: List<YouTube.Video>, artist: String, clean: String, alt: String?, durMs: Long): List<YouTube.Video> {
        val out = ArrayList<Pair<Int, YouTube.Video>>()
        for (v in all) {
            if (NOT_IT.containsMatchIn(v.title) && !NOT_IT.containsMatchIn(clean) && !(alt != null && NOT_IT.containsMatchIn(alt))) continue
            if (!LYRIC_VIDEO.containsMatchIn(v.title)) continue
            if (!KOREAN_VIDEO.containsMatchIn(v.title) && !LyricsText.hasHangul(v.title) && !LyricsText.hasHangul(v.channel)) continue
            val nt = LyricsText.norm(v.title)
            val titled = listOfNotNull(clean, alt).any { val n = LyricsText.norm(it); n.isNotEmpty() && nt.contains(n) }
            if (!titled) continue
            // a lyric video plays the recording: about its length (a few seconds of title card at most)
            if (durMs > 0 && v.lengthMs > 0 && (v.lengthMs < durMs - 6_000 || v.lengthMs > durMs + 25_000)) continue
            var score = 0
            if (Regex("한글|번역|해석|자막").containsMatchIn(v.title)) score += 3
            if (durMs > 0 && v.lengthMs > 0 && Math.abs(v.lengthMs - durMs) <= 3000) score += 2
            if (artist.isNotEmpty() && nt.contains(LyricsText.norm(artist))) score += 1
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

    class Stream(val url: String, val mime: String, val height: Int, val bytes: Long)

    /** The picture-only streams of a player answer that this app can decode, best for reading first (480p, then 360p…). */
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

    /**
     * One client's answer to the player API (0.0.15 OCR O3: kept per client in the readings and asked by the self test):
     * its HTTP code (-1: none), playability status and YouTube's reason, the picture streams. No address goes in [line].
     */
    class PlayerAnswer(val client: String, internal val ua: String, val http: Int, val status: String, val reason: String,
                       val streams: List<Stream>, val lengthMs: Long, val error: String? = null) {
        /** "ANDROID_VR 1.65.10: HTTP 200 OK, 4 picture streams". */
        fun line(): String = client + ": " + when {
            error != null -> "no answer ($error)"
            http != 200 -> "HTTP $http"
            else -> "HTTP 200 " + status.ifEmpty { "?" } + (if (reason.isNotEmpty()) " (" + reason.take(80) + ")" else "") + ", " + streams.size + " picture streams"
        }
    }

    private fun player(videoId: String, c: Client): PlayerAnswer {
        val name = c.name + " " + c.version
        val client = JSONObject().put("clientName", c.name).put("clientVersion", c.version).put("hl", "ko").put("gl", "KR")
        c.extra(client)
        val body = JSONObject().put("context", JSONObject().put("client", client)).put("videoId", videoId)
            .put("contentCheckOk", true).put("racyCheckOk", true)
        val url = URL("$YT/youtubei/v1/player?prettyPrint=false")
        var con: HttpsURLConnection? = null
        try {
            con = url.openConnection() as HttpsURLConnection
            con.connectTimeout = 10_000; con.readTimeout = 15_000
            con.requestMethod = "POST"; con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json")
            con.setRequestProperty("User-Agent", c.ua)
            con.setRequestProperty("Origin", YT)
            con.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = con.responseCode
            if (code != 200) return PlayerAnswer(name, c.ua, code, "", "", emptyList(), 0L)
            val p = JSONObject(con.inputStream.bufferedReader(Charsets.UTF_8).readText())
            val ps = p.optJSONObject("playabilityStatus")
            return PlayerAnswer(name, c.ua, 200, ps?.optString("status", "") ?: "", ps?.optString("reason", "") ?: "", pickStreams(p), lengthMs(p))
        } catch (e: Exception) {
            return PlayerAnswer(name, c.ua, -1, "", "", emptyList(), 0L, e.javaClass.simpleName)
        } finally { con?.disconnect() }
    }

    /** Every client's answer for [videoId], in the reading's order (the self test's look, 0.0.15 OCR O3). Network. */
    fun players(videoId: String): List<PlayerAnswer> = CLIENTS.map { player(videoId, it) }

    /** The video's own length from its player answer (videoDetails.lengthSeconds), or 0. */
    internal fun lengthMs(player: JSONObject?): Long =
        (player?.optJSONObject("videoDetails")?.optString("lengthSeconds")?.toLongOrNull() ?: 0L) * 1000L

    /** The cues read off [v], or null when its picture could not be had. */
    private fun read(ctx: Context, engine: Engine, v: YouTube.Video, id: String, log: StringBuilder): List<Cue>? {
        engine.reset()
        var stream: Stream? = null
        var ua = ""
        var realMs = 0L
        for (c in CLIENTS) {
            val a = player(v.id, c)
            step("player " + a.line())
            val s = a.streams.firstOrNull()
            if (s != null) { stream = s; ua = c.ua; realMs = a.lengthMs; break }
            log.append(v.title).append(": ").append(c.name).append(' ').append(c.version).append(" → ")
                .append((if (a.http == 200) a.status else "").ifEmpty { "no answer" }).append('\n')
        }
        if (stream == null) return watch(engine, v, id, log)
        val file = File(ctx.cacheDir, "ocr_video.part")
        try {
            note(id, "downloading the picture of \"" + v.title + "\" (" + stream.height + "p, " + stream.bytes / 1_000_000 + " MB)", log)
            // (0.0.15 OCR O3: why the download failed is kept; a dropped connection goes on to watching as a refusal does)
            val failed = try { download(stream, ua, file) } catch (e: java.io.IOException) { e.javaClass.simpleName }
            if (failed != null) { log.append(v.title).append(": download failed\n"); step("download: $failed"); file.delete(); return watch(engine, v, id, log) }
            step("download: ok, " + stream.height + "p, " + file.length() / 1_000_000 + " MB")
            val samples = ArrayList<Sample>()
            // (0.0.8, Ally: a pasted video sat at 99 % for a long while: its length was taken as the song's, and a video
            // longer than the song read on at 99 %; the video's own length when YouTube gives it)
            val lenMs = Math.max(1L, if (realMs > 0) realMs else v.lengthMs)
            decode(file) { tMs, g ->
                samples.add(engine.sample(tMs, g))
                setProgress(id, (tMs * 100 / lenMs).toInt())
                if (samples.size % 20 == 0) note(id, "reading \"" + v.title + "\" " + Math.min(99, tMs * 100 / lenMs) + "%", log)
                true
            }
            val cues = buildCues(samples, STEP_MS)
            log.append(v.title).append(": ").append(samples.size).append(" frames read, ").append(cues.size).append(" Korean lines\n")
            read(samples.size, cues.size, engine, cues)
            return cues
        } finally {
            file.delete()
        }
    }

    private fun read(frames: Int, korean: Int, engine: Engine, cues: List<Cue>) {
        trace.get()?.let { it.frames = frames; it.korean = korean }
        step("read: $frames frames, $korean Korean lines")
        // (3.0.1: how the reading went, so that a strange one can be told from the self test's report)
        step("boxes left out: " + DROPS.indices.joinToString(", ") { DROPS[it] + " " + engine.dropped[it] })
        for (c in cues.take(5)) step("line " + c.startMs / 100 / 10.0 + " s" + (if (c.conf >= 0) " (" + String.format(java.util.Locale.ROOT, "%.2f", c.conf) + ")" else "") + ": " + c.text.replace('\n', '/').take(80))
    }

    /**
     * (user 2026-12-02, "그럼 해결법 찾아"; YouTube answered the file with HTTP 403 on the phone) the video watched on
     * YouTube's own page instead ([LyricsVideoWeb]): the cues read off the frames on screen, or null.
     */
    private fun watch(engine: Engine, v: YouTube.Video, id: String, log: StringBuilder): List<Cue>? {
        note(id, "watching \"" + v.title + "\" on YouTube's page", log)
        val samples = ArrayList<Sample>()
        val lenMs = Math.max(1L, v.lengthMs)
        val g0 = guard
        val n = VideoWeb.play(v.id, WATCH_STEP_MS, log, Int.MAX_VALUE, { g0?.invoke()?.also { stoppedWhy = it } }) { tMs, g ->
            samples.add(engine.sample(tMs, g))
            setProgress(id, (tMs * 100 / lenMs).toInt())
            if (samples.size % 20 == 0) note(id, "reading \"" + v.title + "\" on YouTube's page " + Math.min(99, tMs * 100 / lenMs) + "%", log)
        }
        stoppedWhy?.let { why ->
            queued.remove(id)   // read again later, from the start
            log.append(v.title).append(": stopped (").append(why).append(")\n"); step("watch: stopped ($why)"); return null
        }
        if (n <= 0) {
            val a = VideoWeb.host()
            val away = a == null || !a.hasWindowFocus()
            if (away) noWindow = true
            log.append(v.title).append(": could not be watched here\n")
            step("watch: could not be watched" + if (away) " (the app was not in front)" else ""); return null
        }
        val cues = buildCues(samples, WATCH_STEP_MS)
        log.append(v.title).append(": watched, ").append(samples.size).append(" frames read, ").append(cues.size).append(" Korean lines\n")
        step("watch: $n frames on YouTube's page")
        read(samples.size, cues.size, engine, cues)
        return cues
    }

    /** Fetches the picture stream [s] to [dest]: null when it came whole, else why not (no address, 0.0.15 OCR O3). */
    private fun download(s: Stream, ua: String, dest: File): String? {
        val u = URL(s.url)
        if (u.protocol != "https" || !u.host.endsWith(".googlevideo.com")) return "not a googlevideo.com address"
        val total = s.bytes
        if (total <= 0 || total > MAX_VIDEO_BYTES) return if (total <= 0) "size unknown" else "over 80 MB (" + total / 1_000_000 + " MB)"
        FileOutputStream(dest).use { out ->
            var pos = 0L
            val buf = ByteArray(1 shl 16)
            while (pos < total) {
                val end = Math.min(total, pos + 2_000_000) - 1
                val con = URL(s.url + "&range=" + pos + "-" + end).openConnection() as HttpsURLConnection
                try {
                    con.connectTimeout = 10_000; con.readTimeout = 20_000
                    con.setRequestProperty("User-Agent", ua)
                    val code = con.responseCode
                    if (code !in 200..206) return "HTTP $code at " + pos / 1_000_000 + " MB"
                    con.inputStream.use { ins ->
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            pos += n
                        }
                    }
                } finally { con.disconnect() }
                if (pos <= end) return "short answer at " + pos / 1_000_000 + " MB"
            }
        }
        return null
    }

    // ---- the self test's looks at each step (0.0.15 OCR O3, the old app's self test steps) ----------------------------

    /** One look: PASS / WARN / FAIL / SKIP / INFO, a line, and what was seen. No address, token or cookie. */
    class Probe(val status: String, val summary: String, val detail: String = "")

    /** A video every client can be asked about when no reading was kept: YouTube's first upload, 19 s. */
    const val PROBE_VIDEO = "jNQXAC9IVRw"

    /** The models: there and as pinned, or not yet fetched and whether the pinned address answers (its first bytes). */
    fun probeModels(ctx: Context): Probe {
        val dir = File(ctx.filesDir, "models")
        val sb = StringBuilder()
        var missing = 0; var bad = 0
        for (m in listOf(DET, REC, DICT)) {
            val f = File(dir, m.local)
            if (!(f.isFile && f.length() > 0)) { missing++; sb.append(m.local).append(": not downloaded\n"); continue }
            val ok = sha256(f).equals(m.sha256, ignoreCase = true)
            if (!ok) bad++
            sb.append(m.local).append(": ").append(f.length()).append(" bytes, SHA-256 ").append(if (ok) "as pinned" else "differs").append('\n')
        }
        if (missing > 0) sb.append("pinned address (first bytes of ").append(DET.remote).append("): ").append(firstBytes(DET)).append('\n')
        return when {
            bad > 0 -> Probe("FAIL", "$bad model file(s) differ from the pinned SHA-256", sb.toString())
            missing > 0 -> Probe("WARN", "not downloaded yet ($missing of 3; fetched at the first reading)", sb.toString())
            else -> Probe("PASS", "3 files there, SHA-256 as pinned", sb.toString())
        }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins -> val buf = ByteArray(1 shl 16); while (true) { val n = ins.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun firstBytes(m: ModelFile): String {
        var c: HttpsURLConnection? = null
        return try {
            c = URL("https://$MODEL_HOST/monkt/paddleocr-onnx/resolve/$MODEL_REV/" + m.remote).openConnection() as HttpsURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("Range", "bytes=0-1023")
            val code = c.responseCode
            if (code !in 200..206) "HTTP $code" else {
                var n = 0
                c.inputStream.use { ins -> val buf = ByteArray(1024); while (n < 1024) { val k = ins.read(buf, 0, 1024 - n); if (k < 0) break; n += k } }
                "HTTP $code, $n bytes from " + (c.url.host ?: "?")
            }
        } catch (e: Exception) { "no answer (" + e.javaClass.simpleName + ")" } finally { c?.disconnect() }
    }

    /** A song with many lyric videos, searched as a reading searches ([YouTube.searchPage]). */
    const val PROBE_QUERY = "YOASOBI 夜に駆ける 가사 번역"

    /** The reading's YouTube search for a known song: results and lyric videos (3.0.1: it found 0 for every song). */
    fun probeSearch(): Probe {
        val body = YouTube.searchPage(http, PROBE_QUERY, 8000) ?: return Probe("FAIL", "the search did not answer")
        val all = YouTube.parseSearch(body)
        val lyric = pick(all, "YOASOBI", "夜に駆ける", null, 0)
        val detail = all.take(5).joinToString("\n") { v -> v.title + " (" + v.lengthMs / 1000 + " s)" }
        return when {
            all.isEmpty() -> Probe("FAIL", "0 results (a phone page? " + body.length + " chars)", detail)
            lyric.isEmpty() -> Probe("WARN", all.size.toString() + " results, no lyric video among them", detail)
            else -> Probe("PASS", all.size.toString() + " results, " + lyric.size + " lyric videos", detail)
        }
    }

    /** The first [bytes] of the first picture stream any client gave, fetched as the reading fetches it. */
    fun probeDownload(answers: List<PlayerAnswer>, bytes: Int = 65_536): Probe {
        val a = answers.firstOrNull { it.streams.isNotEmpty() } ?: return Probe("SKIP", "no client gave a picture stream")
        val s = a.streams.first()
        val u = URL(s.url)
        if (u.protocol != "https" || !u.host.endsWith(".googlevideo.com")) return Probe("FAIL", "not a googlevideo.com address")
        var con: HttpsURLConnection? = null
        val what = a.client + ", " + s.height + "p " + s.mime.substringBefore(';')
        return try {
            con = URL(s.url + "&range=0-" + (bytes - 1)).openConnection() as HttpsURLConnection
            con.connectTimeout = 10_000; con.readTimeout = 20_000
            con.setRequestProperty("User-Agent", a.ua)
            val code = con.responseCode
            if (code !in 200..206) Probe("FAIL", "HTTP $code (YouTube refused the file; the reading watches the page instead)", what)
            else {
                var n = 0
                con.inputStream.use { ins -> val buf = ByteArray(1 shl 14); while (n < bytes) { val k = ins.read(buf, 0, Math.min(buf.size, bytes - n)); if (k < 0) break; n += k } }
                Probe(if (n > 0) "PASS" else "FAIL", "HTTP $code, $n bytes", what)
            }
        } catch (e: Exception) { Probe("FAIL", "no answer (" + e.javaClass.simpleName + ")", what) } finally { con?.disconnect() }
    }

    /** Three frames of [videoId] seen on YouTube's page ([VideoWeb]), as a reading watches it; needs the app in front. */
    fun probeWatch(videoId: String): Probe {
        val a = VideoWeb.host() ?: return Probe("SKIP", "the app has no window open")
        if (!a.hasWindowFocus()) return Probe("SKIP", "the app is not in front")
        val log = StringBuilder()
        var lit = 0
        val n = VideoWeb.play(videoId, WATCH_STEP_MS, log, 3) { _, g -> if (g.w > 0 && g.h > 0) lit++ }
        return when {
            n >= 3 -> Probe("PASS", "$n frames seen", log.toString())
            n > 0 -> Probe("WARN", "only $n frame(s) seen", log.toString())
            else -> Probe("FAIL", "no frame seen", log.toString())
        }
    }

    /**
     * One picture with a Korean line drawn on it, read by the models as a video frame is (the old self test's built-in
     * picture). Runs after any reading going on (the models are not shared at once); SKIP when they are not fetched yet.
     */
    fun probePicture(ctx: Context): Probe {
        val dir = File(ctx.filesDir, "models")
        if (listOf(DET, REC, DICT).any { val f = File(dir, it.local); !(f.isFile && f.length() > 0) }) return Probe("SKIP", "models not downloaded yet")
        val want = "너의 목소리가 들려"
        val job = work.submit(java.util.concurrent.Callable {
            val engine = engine(ctx, StringBuilder()) ?: return@Callable null
            val w = 854; val h = 480
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(bmp)
            cv.drawColor(android.graphics.Color.BLACK)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE; textSize = 40f; textAlign = android.graphics.Paint.Align.CENTER
            }
            cv.drawText(want, w / 2f, h - 80f, paint)
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            bmp.recycle()
            val g = Gray(w, h, ByteArray(w * h) { i -> val p = px[i]; ((((p shr 16) and 255) * 299 + ((p shr 8) and 255) * 587 + (p and 255) * 114) / 1000).toByte() })
            engine.last = emptyList(); engine.lastThumbs = emptyList()
            val s = engine.sample(0, g)
            engine.last = emptyList(); engine.lastThumbs = emptyList()
            s.texts.joinToString(" ")
        })
        val read = try { job.get(90, java.util.concurrent.TimeUnit.SECONDS) } catch (e: java.util.concurrent.TimeoutException) {
            return Probe("SKIP", "a reading is going on (not read now)")
        } catch (e: Exception) { return Probe("FAIL", "stopped (" + e.javaClass.simpleName + ")") }
            ?: return Probe("FAIL", "the models could not be loaded")
        val sim = similarity(read, want)
        val detail = "drawn: $want\nread: " + read.ifEmpty { "(nothing)" }
        return when {
            sim >= 0.8f -> Probe("PASS", "read \"$read\"", detail)
            sim >= 0.4f -> Probe("WARN", "read in part: \"$read\"", detail)
            else -> Probe("FAIL", if (read.isEmpty()) "nothing read" else "misread: \"$read\"", detail)
        }
    }

    /** A frame's brightness (the Y plane), [w]×[h], one byte a pixel. */
    class Gray(val w: Int, val h: Int, val px: ByteArray)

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
    class Sample constructor(val tMs: Long, val texts: List<String>, val conf: Float,
                                           val rows: IntArray? = null,
                             /** Each text's own confidence (3.0.1 O4), and its box on the frame {x0, y0, x1, y1} (O9); null: unknown. */
                             val confs: FloatArray? = null, val boxes: List<IntArray>? = null)

    private class Engine(det: File, rec: File, dict: File) {
        // (the library's own usage telemetry stays off: its start-up provider is removed in the manifest as well)
        val env: ai.onnxruntime.OrtEnvironment = ai.onnxruntime.OrtEnvironment.getEnvironment().also { runCatching { it.setTelemetry(false) } }
        val opts = ai.onnxruntime.OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
        val detS: ai.onnxruntime.OrtSession = env.createSession(det.absolutePath, opts)
        val recS: ai.onnxruntime.OrtSession = env.createSession(rec.absolutePath, opts)
        val chars: List<String> = dict.readLines(Charsets.UTF_8).map { it.trimEnd('\r') } + " "
        /** The last frame's boxes and what was read in them, to skip reading the same line again. */
        var last: List<Pair<IntArray, Read>> = emptyList()
        var lastThumbs: List<FloatArray> = emptyList()
        /** Boxes left out since [reset], by why ([DROPS]): for the reading's record (3.0.1). */
        val dropped = IntArray(DROPS.size)

        /** A new video: nothing of the last one is reused, the counts start again. */
        fun reset() { last = emptyList(); lastThumbs = emptyList(); dropped.fill(0) }

        fun sample(tMs: Long, g: Gray): Sample {
            val boxes = detect(g)
            val texts = ArrayList<String>()
            val confs = ArrayList<Float>()
            val kept = ArrayList<IntArray>()
            val rowOf = ArrayList<Int>()
            val rowSpan = ArrayList<IntArray>()   // each row's top and bottom
            var conf = 0f
            val now = ArrayList<Pair<IntArray, Read>>()
            val thumbs = ArrayList<FloatArray>()
            for (b in boxes) {
                val th = thumb(g, b)
                // the same box with the same picture in it as a frame ago: the same words (a lyric stays for seconds). (3.0.1
                // O2: only what was read surely, at about the same width; a line that faded in was read while faint)
                var read: Read? = null
                for (k in last.indices) {
                    val o = last[k].first; val pr = last[k].second
                    if (!reusable(pr)) continue
                    if (Math.abs(o[0] - b[0]) <= 6 && Math.abs(o[1] - b[1]) <= 4 && Math.abs(o[2] - b[2]) <= 6 && Math.abs(o[3] - b[3]) <= 4
                        && Math.abs((o[2] - o[0]) - (b[2] - b[0])) <= 6 && diff(lastThumbs[k], th) < 10f) { read = pr; break }
                }
                val r = read ?: recognize(g, b)
                now.add(b to r)
                thumbs.add(th)
                val t = r.text.trim()
                val why = dropWhy(r)
                if (why >= 0) { dropped[why]++; continue }
                texts.add(t)
                confs.add(r.conf)
                kept.add(b)
                val mid = (b[1] + b[3]) / 2
                var row = rowSpan.indexOfFirst { mid >= it[0] && mid <= it[1] }
                if (row < 0) { row = rowSpan.size; rowSpan.add(intArrayOf(b[1], b[3])) }
                rowOf.add(row)
                conf = Math.max(conf, r.conf)
            }
            last = now
            lastThumbs = thumbs
            return Sample(tMs, texts, conf, rowOf.toIntArray(), confs.toFloatArray(), kept)
        }

        fun detect(g: Gray): List<IntArray> {
            // (3.0.1 O6: a 480p frame's lines are small at 640; its map at 960)
            val scale = (if (Math.max(g.w, g.h) >= 840) 960.0 else 640.0) / Math.max(g.w, g.h)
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

        fun recognize(g: Gray, b: IntArray): Read {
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
                    return ctcRead(out, shape[1].toInt(), shape[2].toInt(), chars)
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

    /** (3.0.1 O2: 32×8 blurred the letters, and another line of about the same length looked the same) */
    private fun thumb(g: Gray, b: IntArray): FloatArray = resize(g, b[0], b[1], b[2] - b[0], b[3] - b[1], 64, 16)

    private fun diff(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += Math.abs(a[i] - b[i])
        return s / a.size
    }

    /**
     * Text boxes in a detection map (DB post-processing, upright boxes: lyric lines are level): the 4-connected areas
     * over 0.3 whose mean is at least 0.6, each grown by area × 1.5 / perimeter. {x0, y0, x1, y1} in map pixels.
     */
    fun components(prob: FloatArray, w: Int, h: Int): List<FloatArray> {
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        val out = ArrayList<FloatArray>()
        // (3.0.1 O6) each row's pixels of the area and their left and right ends, to part two lines that touch
        val rowN = IntArray(h); val rowL = IntArray(h) { w }; val rowR = IntArray(h) { -1 }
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
                rowN[py]++; if (px < rowL[py]) rowL[py] = px; if (px > rowR[py]) rowR[py] = px
                if (px < minX) minX = px; if (px > maxX) maxX = px
                if (py < minY) minY = py; if (py > maxY) maxY = py
                if (px > 0 && !seen[p - 1] && prob[p - 1] > 0.3f) { seen[p - 1] = true; stack[sp++] = p - 1 }
                if (px < w - 1 && !seen[p + 1] && prob[p + 1] > 0.3f) { seen[p + 1] = true; stack[sp++] = p + 1 }
                if (py > 0 && !seen[p - w] && prob[p - w] > 0.3f) { seen[p - w] = true; stack[sp++] = p - w }
                if (py < h - 1 && !seen[p + w] && prob[p + w] > 0.3f) { seen[p + w] = true; stack[sp++] = p + w }
            }
            val bw = maxX - minX + 1; val bh = maxY - minY + 1
            val bands = if (Math.min(bw, bh) < 3 || sum / n < 0.6) emptyList() else bands(rowN, rowL, rowR, minY, maxY)
            for (y in minY..maxY) { rowN[y] = 0; rowL[y] = w; rowR[y] = -1 }
            for (b in bands) {
                val x0 = b[0]; val y0 = b[1]; val x1 = b[2]; val y1 = b[3]
                val cw = x1 - x0 + 1; val ch = y1 - y0 + 1
                if (Math.min(cw, ch) < 3) continue
                val d = cw.toFloat() * ch * 1.5f / (2f * (cw + ch))
                out.add(floatArrayOf(Math.max(0f, x0 - d), Math.max(0f, y0 - d), Math.min(w.toFloat(), x1 + 1 + d), Math.min(h.toFloat(), y1 + 1 + d)))
            }
        }
        return out
    }

    /**
     * An area's lines (3.0.1 O6: a pronunciation row and a translation row close together came out as one box, read as one
     * line squeezed to 48 px, broken letters): rows of it with at most a tenth of its widest row's pixels part it, when
     * each part is at least 3 rows. {x0, y0, x1, y1} each, in map pixels; the whole area when it does not part.
     */
    internal fun bands(rowN: IntArray, rowL: IntArray, rowR: IntArray, y0: Int, y1: Int): List<IntArray> {
        val most = (y0..y1).maxOf { rowN[it] }
        val thin = Math.max(1, most / 10)
        val runs = ArrayList<IntArray>()
        var from = -1
        for (y in y0..y1 + 1) {
            val full = y <= y1 && rowN[y] > thin
            if (full && from < 0) from = y
            if (!full && from >= 0) { runs.add(intArrayOf(from, y - 1)); from = -1 }
        }
        val parts = runs.filter { it[1] - it[0] + 1 >= 3 }
        fun box(a: Int, b: Int) = intArrayOf((a..b).filter { rowN[it] > 0 }.minOf { rowL[it] }, a, (a..b).filter { rowN[it] > 0 }.maxOf { rowR[it] }, b)
        if (parts.size < 2) return listOf(box(y0, y1))
        // each part takes the thin rows up to the middle of the gap on either side
        return parts.mapIndexed { i, r ->
            val a = if (i == 0) y0 else (parts[i - 1][1] + r[0] + 1) / 2
            val b = if (i == parts.size - 1) y1 else (r[1] + parts[i + 1][0]) / 2
            box(a, b)
        }
    }

    /** One box read: its text, the mean of its letters' probabilities and the lowest of them (3.0.1 O5). */
    class Read(val text: String, val conf: Float, val min: Float)

    /** CTC greedy decoding of [t]×[c] class probabilities: blank is 0, class i is [chars] i-1. (text, mean probability) */
    fun ctcDecode(out: FloatArray, t: Int, c: Int, chars: List<String>): Pair<String, Float> = ctcRead(out, t, c, chars).let { it.text to it.conf }

    /** [ctcDecode] with the lowest letter's probability too. */
    fun ctcRead(out: FloatArray, t: Int, c: Int, chars: List<String>): Read {
        val sb = StringBuilder()
        var sum = 0f; var n = 0; var last = -1; var min = 1f
        for (i in 0 until t) {
            var best = 0; var bp = out[i * c]
            for (k in 1 until c) { val v = out[i * c + k]; if (v > bp) { bp = v; best = k } }
            if (best != 0 && best != last && best - 1 < chars.size) {
                sb.append(chars[best - 1]); sum += bp; n++
                if (chars[best - 1].isNotBlank() && bp < min) min = bp
            }
            last = best
        }
        return Read(sb.toString().replace(Regex("\\s+"), " "), if (n == 0) 0f else sum / n, if (n == 0) 0f else min)
    }

    /** Why a box read is left out ([DROPS]'s index), or −1 when it is a Korean line to keep. */
    fun dropWhy(r: Read): Int {
        val t = r.text.trim()
        return when {
            r.conf < MEAN_CONF -> 0
            // (3.0.1 O5: the mean let one or two letters read as anything through)
            r.min < MIN_CHAR -> 1
            !koreanLine(t) -> 2
            t.length < 2 -> 3
            else -> -1
        }
    }

    /** Why boxes were left out, for the record: [dropWhy]'s answers. */
    val DROPS = listOf("unsure", "an unsure letter", "not Korean", "too short")
    const val MEAN_CONF = 0.75f
    const val MIN_CHAR = 0.5f
    /** A read reused for the next frame's same box (3.0.1 O2): only one read surely. */
    const val REUSE_CONF = 0.9f

    fun reusable(r: Read): Boolean = r.conf >= REUSE_CONF && r.min >= MIN_CHAR

    /**
     * A Korean line on screen (3.0.1 O3, back shot "숨기지 말고 알려줘 your back shot": Latin letters counted against it
     * and the line was dropped): at least two Hangul syllables, and Hangul at least half of the Hangul, kana and kanji
     * (Latin letters and digits left out).
     */
    fun koreanLine(s: String): Boolean {
        var hangul = 0; var other = 0
        for (ch in s) when {
            ch in '가'..'힣' -> hangul++
            ch in 'ぁ'..'ヿ' || Romaji.isHan(ch) -> other++
        }
        return hangul >= 2 && hangul >= other
    }

    fun hangulShare(s: String): Float {
        var letters = 0; var hangul = 0
        for (ch in s) if (Character.isLetter(ch)) { letters++; if (ch in '가'..'힣') hangul++ }
        return if (letters == 0) 0f else hangul.toFloat() / letters
    }

    // ---- frames → timed lines → the lyrics -----------------------------------------------------------------------------

    /** [conf]: how surely its rows were read (the lowest row's best frame, 3.0.1); −1 unknown (lines kept before). */
    class Cue(val startMs: Long, val endMs: Long, val text: String, val conf: Float = -1f)

    private fun key(s: String) = s.filterNot { it.isWhitespace() }

    /** A frame's Korean rows (boxes on one row joined by a space) and how surely each was read (its least sure box). */
    private class Rows(val s: Sample, val rows: List<String>, val confs: FloatArray) {
        val text: String = rows.joinToString("\n")
    }

    private fun frameRows(s: Sample, still: (Int) -> Boolean): Rows {
        val rows = ArrayList<String>(); val confs = ArrayList<Float>()
        var row = -1
        for (i in s.texts.indices.sortedBy { s.rows?.getOrNull(it) ?: it }) {
            if (still(i)) continue
            val t = s.texts[i]
            val c = s.confs?.getOrNull(i) ?: s.conf
            val r = s.rows?.getOrNull(i) ?: i
            if (rows.isNotEmpty() && r == row) { rows[rows.size - 1] = rows.last() + " " + t; confs[confs.size - 1] = Math.min(confs.last(), c) }
            else { rows.add(t); confs.add(c) }
            row = r
        }
        return Rows(s, rows, confs.toFloatArray())
    }

    /**
     * The words that stay on screen through much of the video (a channel's name, the song's title): read in more than
     * [STILL_SHARE] of the frames with Korean, at one place (±6 px) and read alike (80 %; 3.0.1 O9: read a little
     * differently in each frame, they were kept and went on every line). Without boxes (lines kept before), the very
     * same text. (frame index, text index) of each.
     */
    private fun stillTexts(samples: List<Sample>, withText: Int): Set<Long> {
        if (withText < 10) return emptySet()
        class Group(val key: String, val box: IntArray?) { val frames = HashSet<Int>(); val members = ArrayList<Long>() }
        val groups = ArrayList<Group>()
        for ((si, s) in samples.withIndex()) for ((ti, t) in s.texts.withIndex()) {
            val k = key(t)
            val b = s.boxes?.getOrNull(ti)
            val g = groups.firstOrNull { g ->
                if (b == null || g.box == null) g.key == k
                else Math.abs(g.box[0] - b[0]) <= 6 && Math.abs(g.box[1] - b[1]) <= 6 &&
                    Math.abs(g.key.length - k.length) * 5 <= Math.max(g.key.length, k.length) && (g.key == k || similarity(g.key, k) >= 0.8f)
            } ?: Group(k, b).also { groups.add(it) }
            g.frames.add(si); g.members.add(si.toLong() shl 32 or ti.toLong())
        }
        return groups.filter { it.frames.size > withText * STILL_SHARE }.flatMap { it.members }.toSet()
    }

    private const val STILL_SHARE = 0.4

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
     * much of the video ([stillTexts]) are left out; one frame without the line (a flash, a misread) does not split it.
     * Of the ways a line was read, each row on screen is voted on by itself (3.0.1 O4: the frame's rows were one text, so
     * one misread row made the whole another candidate): the most frequent, then the one read most surely, then the
     * longer.
     */
    fun buildCues(samples: List<Sample>, stepMs: Long): List<Cue> {
        val withText = samples.count { it.texts.isNotEmpty() }
        val still = stillTexts(samples, withText)
        val out = ArrayList<Cue>()
        var cur = ArrayList<Rows>()
        var gap = 0
        fun close() {
            if (cur.isEmpty()) return
            val n = cur.groupingBy { it.rows.size }.eachCount().entries.maxWith(compareBy({ it.value }, { it.key })).key
            val frames = cur.filter { it.rows.size == n }
            val rows = ArrayList<String>(); var conf = 1f
            for (k in 0 until n) {
                val e = frames.groupBy { it.rows[k] }.entries.maxWith(compareBy<Map.Entry<String, List<Rows>>>({ it.value.size },
                    { e -> e.value.maxOf { f -> f.confs[k] } }, { it.key.length }))
                rows.add(e.key)
                conf = Math.min(conf, e.value.maxOf { f -> f.confs[k] })
            }
            val best = cur.maxOf { it.s.conf }
            if (cur.size >= 2 || best >= 0.85f) out.add(Cue(cur.first().s.tMs, cur.last().s.tMs + stepMs, rows.joinToString("\n"), conf))
            cur = ArrayList()
        }
        for ((si, s) in samples.withIndex()) {
            val fr = frameRows(s) { i -> (si.toLong() shl 32 or i.toLong()) in still }
            if (fr.rows.isEmpty()) {
                if (cur.isNotEmpty() && ++gap > 1) { close(); gap = 0 }
                continue
            }
            if (cur.isNotEmpty() && similarity(fr.text, cur.last().text) < 0.6f) close()
            gap = 0
            cur.add(fr)
        }
        close()
        return out
    }

    /**
     * The video's offset against the lyrics (ms to add to a lyrics time to get the video's): the one that lines up the
     * most cue starts with line starts (within 0.8 s), of equals the closest fit. Null when too few line up.
     */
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
     * [r] with [cues] on its synced lines: each cue on the line it overlaps most once moved by the offset. Lines that
     * get one take it as their translation; the others keep theirs. Null when nothing lines up (nothing changes).
     */
    class Applied(val lyrics: Lyrics, val lines: Int)

    /** See [Applied]. */
    fun applyCues(r: Lyrics, cues: List<Cue>, id: String?, title: String, log: StringBuilder? = null): Applied? {
        if (!r.synced || r.lines.isEmpty()) return null
        val lines = r.lines
        val sung = lines.indices.filter { i -> lines[i].text.any { Character.isLetter(it) } }
        val off = offset(LongArray(sung.size) { lines[sung[it]].startMs }, cues)
        if (off == null) {
            trace.get()?.let { it.matched = 0; it.lines = sung.size }
            id?.let { note(it, "asked: the lines read did not line up with these lyrics", log) }; return null
        }
        val ends = LongArray(lines.size) { i ->
            val l = lines[i]
            val next = if (i + 1 < lines.size) lines[i + 1].startMs else l.startMs + 5000
            Math.min(l.startMs + 10_000, if (l.explicitEnd && l.endMs > l.startMs) l.endMs else next)
        }
        val got = LinkedHashMap<Int, MutableList<String>>()
        val misses = ArrayList<Long>()   // each cue's start against its line's, once moved
        for (c in cues) {
            val cs = c.startMs - off; val ce = c.endMs - off
            var bestI = -1; var bestOv = 0L
            for (i in sung) {
                val ov = Math.min(ce, ends[i]) - Math.max(cs, lines[i].startMs)
                if (ov > bestOv) { bestOv = ov; bestI = i }
            }
            if (bestI < 0) continue
            val need = 0.4 * Math.min(ce - cs, ends[bestI] - lines[bestI].startMs)
            if (bestOv < need) continue
            val l = got.getOrPut(bestI) { ArrayList() }
            if (l.none { key(it) == key(c.text) }) l.add(c.text)
            misses.add(Math.abs(cs - lines[bestI].startMs))
        }
        trace.get()?.let { it.matched = got.size; it.lines = sung.size }   // (0.0.15 OCR O3)
        // (3.0.1 O7: a quarter of the lines and starts within 0.8 s took a video cut otherwise (TV size, an intro) and put
        // each line's translation on the line before or after): half of the sung lines, their starts 0.4 s apart at most
        // in the middle
        val median = misses.sorted().let { m -> if (m.isEmpty()) Long.MAX_VALUE else m[m.size / 2] }
        step("lined up: video " + (if (off >= 0) "+" else "") + off / 100 / 10.0 + " s, " + got.size + " of " + sung.size + " lines, starts " + median / 100 / 10.0 + " s apart (middle)")
        if (got.size < 3 || got.size < sung.size * MATCH_SHARE) {
            id?.let { note(it, "asked: only " + got.size + " of " + sung.size + " lines matched \"" + title + "\"", log) }
            return null
        }
        if (median > MATCH_MEDIAN_MS) {
            id?.let { note(it, "asked: the lines of \"" + title + "\" start " + median / 100 / 10.0 + " s off these lyrics' lines", log) }
            return null
        }
        // (user 2026-12-02, "발음과 번역을 구분 못하네") a video that shows how the line sounds as well as what it means:
        // the row (or words) that sound like the line go on its pronunciation line, the rest is the translation
        val chinese = !Romaji.isJapanese(r)
        val reads = HashMap<Int, Reading>()
        var sure = 0; var first = 0
        for ((i, l) in got) {
            val rd = reading(lines[i], chinese).also { reads[i] = it }
            for (text in l) bestSure(text, rd)?.let { sure++; if (it.pronFirst) first++ }
        }
        val split = sure >= 3
        val pronFirst = first * 2 >= sure
        // (3.0.1 O7) a video that shows how each line sounds tells by it whether its lines sit on the right lyric lines: when
        // few of those whose sound is known sound like them, the lines are on their neighbours
        val twoRows = got.values.count { l -> l.any { it.count { c -> c == '\n' } == 1 } }
        val known = got.keys.filter { reads[it]!!.sounds.size >= 3 }
        val sounding = known.count { i -> got[i]!!.any { bestSure(it, reads[i]!!) != null } }
        if (twoRows * 2 >= got.size && known.size >= 4 && sounding * 3 < known.size) {
            step("pronunciations: $sounding of ${known.size} lines sound like theirs")
            id?.let { note(it, "asked: the pronunciations of \"" + title + "\" don't sound like these lyrics' lines (another cut?)", log) }
            return null
        }
        // (3.0.1 O10: rows stay in their places through a video, so a line whose sound is not known (kanji) takes the
        // video's own order of its two rows, once most lines show two)
        val byRow = split && twoRows * 10 >= got.size * 6
        val out = lines.toMutableList()
        for ((i, l) in got) {
            val pr = ArrayList<String>(); val tr = ArrayList<String>()
            for (text in l) {
                var p = if (split) choose(text, reads[i]!!, pronFirst) else null
                if (p == null && byRow && reads[i]!!.sounds.size < 3) p = rowRule(text, pronFirst)
                if (p == null) tr.add(text.replace('\n', ' ')) else { pr.add(p.pron); if (p.trans.isNotEmpty()) tr.add(p.trans) }
            }
            var ln = out[i]
            if (pr.isNotEmpty() && ln.pron.isNullOrBlank()) ln = ln.copy(pron = pr.joinToString(" "))
            val had = ln.trans
            if (tr.isNotEmpty()) ln = ln.copy(trans = tr.joinToString(" "))
            else if (had != null && pr.any { key(had).contains(key(it)) }) ln = ln.copy(trans = null)   // (an earlier reading's joined lines)
            out[i] = ln
        }
        val source = if (r.source.contains("YouTube OCR")) r.source else join("YouTube OCR", r.source)
        id?.let { note(it, "used: " + got.size + " of " + sung.size + " lines from \"" + title + "\" (video " + (if (off >= 0) "+" else "") + off / 100 / 10.0 + " s)", log) }
        return Applied(r.copy(lines = out, source = source), got.size)
    }

    // ---- a cue's pronunciation and its translation --------------------------------------------------------------------

    private val KANA_RUN = Regex("[\\u3041-\\u3096\\u30A1-\\u30FA\\u30FC]+")

    /**
     * Hangul as sounds, one a syllable: the first consonant (plain, tense and aspirated alike: 타 따 다) and the vowel
     * (애 에 alike); the final is left out (갓 가, 돈 도), as Japanese written in Hangul varies most there.
     */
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

    private fun reading(l: Line, chinese: Boolean): Reading {
        l.pron?.takeIf { it.isNotBlank() }?.let { val x = sounds(it); return Reading(x, x.size.toDouble()) }
        val text = l.text
        val sb = StringBuilder()
        for (m in KANA_RUN.findAll(text)) Romaji.kanaToHangul(m.value)?.let { sb.append(it) }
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

    /** A cue of two rows split by the video's own order ([pronFirst]: the sound above), or null. */
    private fun rowRule(text: String, pronFirst: Boolean): Pick? {
        val rows = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (rows.size != 2) return null
        val (p, t) = if (pronFirst) rows[0] to rows[1] else rows[1] to rows[0]
        return Pick(p, t, pronFirst, true, 0.0, 0.0, 0.0)
    }

    /** Of the sung lines, the share the video's lines must sit on (3.0.1 O7; it was a quarter). */
    const val MATCH_SHARE = 0.5
    /** The middle of the video's line starts against the lyrics' once moved, at most (3.0.1 O7). */
    const val MATCH_MEDIAN_MS = 400L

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

    /**
     * Lyrics a video's lines may go on (old Lyrics.addLateTranslation): synced ones without a translation of their own (or with the engine's);
     * a video's lines may be read again over a video's lines. (Lyrics linked by hand are left out by the app.) (0.0.15
     * OCR O2: a reading by itself only; one asked by hand goes over a translation too, [handOn].)
     */
    fun takes(r: Lyrics): Boolean = r.synced && (!r.hasTrans || r.transBy != null || r.source.contains("YouTube OCR"))

    /**
     * Lyrics whose translation came from a video read earlier, put on them again (a newer way of splitting lines);
     * (0.0.15 OCR O2) lines read by hand go on again over another translation, so the next lookup does not undo them.
     */
    fun reapplies(c: Context?, r: Lyrics?, id: String?): Boolean {
        if (off || r == null || id == null) return false
        val saved = readCues(c, id) ?: return false
        return saved.byHand || r.source.contains("YouTube OCR")
    }

    /**
     * Whether lyrics found for a song start a reading by itself (the app's lookup): synced lyrics that want Korean lines
     * and have no translation of their own (or the engine's), or lines read before to put on again ([reapply]); never a
     * song linked by hand ([pinned]: its lyrics stay as linked; a reading by hand goes through its pin, 0.0.15 OCR O1).
     * (Settings > Lyrics' switches are asked by the app before.)
     */
    fun startsByItself(r: Lyrics, reapply: () -> Boolean, pinned: () -> Boolean): Boolean =
        r.synced && LyricsText.needsKorean(r) && (!r.hasTrans || r.transBy != null || reapply()) && !pinned()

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

    /**
     * Lines kept: [byHand] read by hand (they go over another translation, 0.0.15 OCR O2), [video] its id or ""; [untried]
     * they met no lyrics yet, so whether they line up is not known.
     */
    class Saved(val title: String, val cues: List<Cue>, val byHand: Boolean = false, val video: String = "", val untried: Boolean = false)

    private fun cacheDir(c: Context?): File? {
        dirForTest?.let { return it }
        val ctx = c ?: appContext ?: return null
        return File(ctx.cacheDir, "lyrics_ocr")
    }

    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun saveCues(c: Context?, id: String, title: String, cues: List<Cue>, byHand: Boolean = false, video: String = "", untried: Boolean = false) {
        val d = cacheDir(c) ?: return
        d.mkdirs()
        val o = JSONObject().put("title", title).put("cues", cuesJson(cues))
        if (byHand) o.put("byHand", true)
        if (video.isNotEmpty()) o.put("video", video)
        if (untried) o.put("untried", true)
        try { File(d, safe(id) + ".json").writeText(o.toString()) } catch (_: Exception) {}
    }

    private fun dropCues(c: Context?, id: String) { cacheDir(c)?.let { File(it, safe(id) + ".json").delete() } }

    /** [cues] as kept ([[start, end, text], …]); also in a pin's video fill (0.0.15 OCR O1). */
    fun cuesJson(cues: List<Cue>): JSONArray {
        val a = JSONArray()
        for (q in cues) a.put(JSONArray().put(q.startMs).put(q.endMs).put(q.text))
        return a
    }

    /** [cuesJson]'s cues back, or null. */
    fun cuesOf(a: JSONArray?): List<Cue>? = if (a == null) null else try {
        (0 until a.length()).map { val q = a.getJSONArray(it); Cue(q.getLong(0), q.getLong(1), q.getString(2)) }
    } catch (e: Exception) { null }

    fun readCues(c: Context?, id: String): Saved? {
        val f = File(cacheDir(c) ?: return null, safe(id) + ".json")
        if (!f.isFile) return null
        return try {
            val o = JSONObject(f.readText())
            Saved(o.optString("title", ""), cuesOf(o.getJSONArray("cues")) ?: return null, o.optBoolean("byHand"), o.optString("video", ""), o.optBoolean("untried"))
        } catch (e: Exception) { null }
    }

    /**
     * The misses written while the search went out as a phone and found nothing (before 3.0.1, back shot) go once: every
     * song is looked for again. A mark file says it was done.
     */
    internal fun dropSearchMisses(d: File) {
        val mark = File(d, SEARCH_FIXED)
        if (mark.isFile) return
        d.listFiles { f -> f.name.endsWith(".miss") }?.forEach { it.delete() }
        runCatching { d.mkdirs(); mark.writeText("") }
    }

    private const val SEARCH_FIXED = "search-fixed.mark"

    private fun isMiss(c: Context, id: String): Boolean = synchronized(missLock) {
        val d = cacheDir(c) ?: return false
        dropSearchMisses(d)
        val f = File(d, safe(id) + ".miss")
        f.isFile && System.currentTimeMillis() - f.lastModified() < MISS_TTL_MS
    }

    private fun miss(c: Context, id: String): Unit = synchronized(missLock) {
        val d = cacheDir(c) ?: return
        d.mkdirs()
        try { File(d, safe(id) + ".miss").writeText("") } catch (_: Exception) {}
    }
}
