package com.oneuibook.siren.next.pregen

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsText
import com.oneuibook.siren.next.lyrics.VideoOcr
import com.oneuibook.siren.next.spotify.SpotifyMapping
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Liked songs made ready ahead (old Pregen, user 2026-12-02 "가사랑 미러를 좋아요 표기한 노래들은 미리 생성하게 하는 기능
 * 놓자"): for every song in Spotify's Liked Songs, in the background, the lyrics are looked up as when the song plays
 * (sources, translation, pronunciation; its lyric video asked for as then) and its mirror sheet is made, into the places
 * the player reads, so a liked song shows them at once.
 *
 * Runs as a [JobScheduler] job (no library) on an unmetered network, with the battery not low, the device idle (2.0.0
 * item 9, F1) and, unless turned off, while charging; such a run stops once Siren is on screen or plays. Or at once from
 * Settings ("지금 실행"). [WORKERS] songs at a time, in the order they were liked (newest
 * first), remembering what is done in `files/pregen/state.json`, so a stopped run carries on where it was.
 *
 * Next differs from 0.20.0: one mirror sheet a song whatever the window (no player sizes to note first), and no extended
 * covers (left out, 12-05).
 */
object Pregen {
    const val PREF_ON = "pregen_liked"
    const val PREF_CHARGING = "pregen_charging"
    private const val PREF_LAST = "pregen_last"
    const val JOB_PERIODIC = 0x5173
    const val JOB_SOON = 0x5174
    /** At most this many liked songs (newest first). */
    const val MAX_SONGS = 3000
    /** Mirrors made ahead are kept up to this many bytes; past it the rest of the songs get none made ahead. */
    const val MIRROR_BUDGET = 400L * 1024 * 1024
    /** A song whose lyrics were not found is looked up again after this long. */
    const val NONE_RETRY_MS = 7L * 24 * 3600 * 1000
    /**
     * A run in the background works on at most this many songs that need something (2.0.0 item 9, F2: the first run
     * after connecting took all 3000 at once); the rest, newest first, in the runs after. Settings' "지금 실행" has no cap.
     */
    const val RUN_SONGS = 200
    /** At most this many Canvas clips are asked in one run (F2; before, until the 1 GB was full). */
    const val CANVAS_PER_RUN = 100
    /** Songs worked on at once (user 2026-12-03, "개느리던데"). */
    const val WORKERS = 4
    /** Songs building mirrors at once (each holds a few large bitmaps). */
    private const val MIRROR_SLOTS = 2

    // ---- what Settings shows ----

    @Volatile var running = false
        private set
    /** Liked songs in the last run, and how many are fully done / have lyrics / mirrors. */
    @Volatile var total = 0
        private set
    @Volatile var ready = 0
        private set
    @Volatile var withLyrics = 0
        private set
    @Volatile var withMirrors = 0
        private set
    /** Songs whose lyric video is still to be read. */
    @Volatile var videoLeft = 0
        private set
    /** Songs gone through in this run, and the one now (user 2026-12-02, "가사 일괄생성 진도는?"). */
    @Volatile var position = 0
        private set
    @Volatile var current: String? = null
        private set
    /** Liked songs without synced lyrics, and without a translation of their own (none, or an engine's only). */
    @Volatile var missingSync = 0
        private set
    @Volatile var missingTrans = 0
        private set
    /** Why the last run stopped short (null: it did not): [STOP_LOGIN], [STOP_NETWORK], [STOP_LIST]. */
    @Volatile var stopped: String? = null
        private set
    /** Between two liked songs whose Canvas was asked (O2). */
    const val CANVAS_GAP_MS = 500L
    const val STOP_LOGIN = "login"
    const val STOP_NETWORK = "network"
    const val STOP_LIST = "list"
    /** A run in the background stopped because Siren came on screen or began to play (2.0.0 item 9, F1). */
    const val STOP_BUSY = "busy"
    /** A run in the background did its [RUN_SONGS]; the rest come in the next runs (F2). */
    const val STOP_MORE = "more"

    fun percent(): Int = if (total <= 0) 0 else minOf(100, ready * 100 / total)

    /**
     * The last run for the self test (2.0.0 item 9, F6): background or by hand, songs taken of the liked ones, Canvas clips
     * asked, megabytes made (mirrors + clips), how long, why it stopped.
     */
    @Volatile var lastRunLine: String? = null
        private set

    /** One line for the self test: running now or not, the last run. */
    fun line(): String = "pregen: " + (if (running) "running" else "idle") + (current?.let { ", on $it" } ?: "") +
        ", job " + (if (lastRunLine == null) "no run this start" else lastRunLine)

    @Volatile private var cancel = false
    @Volatile private var clearAfterRun = false

    private fun prefs(c: Context) = c.getSharedPreferences("siren", Context.MODE_PRIVATE)
    fun enabled(c: Context): Boolean = prefs(c).getBoolean(PREF_ON, true)
    fun chargingOnly(c: Context): Boolean = prefs(c).getBoolean(PREF_CHARGING, true)
    fun lastRun(c: Context): Long = prefs(c).getLong(PREF_LAST, 0L)

    // ---- what is done, per song ----

    /**
     * One liked song's state: when its lyrics were looked up (0: not yet) and whether found, its lyric video still to read,
     * whether its mirror was made ahead (and from which cover), what its lyrics lack, its name, artist and length.
     */
    class Song(
        var lyricsAt: Long = 0L, var found: Boolean = false, var video: Boolean = false,
        var mirror: Boolean = false, var art: String = "",
        /** What its lyrics lack ([GAP_LYRICS], [GAP_SYNC], [GAP_TRANS], [GAP_ENGINE]; -1 not known yet). */
        var gap: Int = -1,
        var name: String = "", var artist: String = "", var durationMs: Long = 0L,
    ) {
        fun toJson(): JSONObject = JSONObject().put("l", lyricsAt).put("lf", found).put("o", video).put("mi", mirror).put("a", art)
            .put("g", gap).put("tn", name).put("ta", artist).put("td", durationMs)

        companion object {
            fun of(o: JSONObject) = Song(o.optLong("l"), o.optBoolean("lf"), o.optBoolean("o"), o.optBoolean("mi"), o.optString("a"),
                o.optInt("g", -1), o.optString("tn"), o.optString("ta"), o.optLong("td"))
        }
    }

    // (user 2026-12-02, "싱크가사 못찾은놈, 정확한 번역 매치 못찾은 애들 모아서 알려줘")
    const val GAP_LYRICS = 1
    const val GAP_SYNC = 2
    /** No Korean translation at all. */
    const val GAP_TRANS = 4
    /** Only an engine's translation (no site's, video's or the provider's own). */
    const val GAP_ENGINE = 8

    /** What [r] (a song's lyrics as kept; null: none) lacks, for a Korean listener when [wantKo]. Pure. */
    fun gapOf(r: Lyrics?, wantKo: Boolean): Int {
        if (r == null || r.lines.isEmpty()) return GAP_LYRICS or GAP_SYNC
        var g = 0
        if (!r.synced) g = g or GAP_SYNC
        if (wantKo && LyricsText.needsKorean(r)) {
            if (!r.hasTrans) g = g or GAP_TRANS
            else if (r.transBy != null) g = g or GAP_ENGINE
        }
        return g
    }

    /** A liked song whose lyrics lack something. */
    class Gap(val id: String, val name: String, val artist: String, val durationMs: Long, val gap: Int) {
        fun track() = Track(TrackId(id), name, artist, durationMs = durationMs)
    }

    /** The liked songs (as of the last run) whose lyrics lack something, in liked order. */
    fun gaps(dir: File): List<Gap> = readState(dir).entries
        .filter { it.value.lyricsAt > 0 && it.value.gap > 0 && it.value.name.isNotEmpty() }
        .map { Gap(it.key, it.value.name, it.value.artist, it.value.durationMs, it.value.gap) }

    /**
     * One liked song as made ahead (2.0.0 b68 item 31, user "미리만든 가사 미러 캔버스 조회 가능하게"): its lyrics
     * looked up (null: not yet) and found, its mirror made (from [art]), its name.
     */
    class Made(val id: String, val name: String, val artist: String, val durationMs: Long, val lyrics: Boolean?, val mirror: Boolean, val art: String) {
        fun track() = Track(TrackId(id), name, artist, durationMs = durationMs, artUrl = art.ifEmpty { null })
    }

    /** Every song of the last runs, in liked order (newest first), with what was made for it. */
    fun made(dir: File): List<Made> = readState(dir).entries.filter { it.value.name.isNotEmpty() }.map { (k, s) ->
        Made(k, s.name, s.artist, s.durationMs, if (s.lyricsAt > 0) s.found else null, s.mirror && s.art.isNotEmpty(), s.art)
    }

    fun readState(dir: File): LinkedHashMap<String, Song> {
        val out = LinkedHashMap<String, Song>()
        runCatching {
            val f = File(dir, "state.json")
            if (!f.isFile) return out
            val o = JSONObject(f.readText())
            for (k in o.keys()) out[k] = Song.of(o.getJSONObject(k))
        }
        return out
    }

    fun writeState(dir: File, st: Map<String, Song>) {
        val o = JSONObject()
        for ((k, v) in st) o.put(k, v.toJson())
        runCatching {
            dir.mkdirs()
            val f = File(dir, "state.json")
            val tmp = File(f.path + ".tmp")
            tmp.writeText(o.toString()); tmp.renameTo(f)
        }
    }

    /** True when nothing is left to do for [s] ([mirrorsWanted]: within the disk budget). */
    fun isReady(s: Song, mirrorsWanted: Boolean): Boolean = s.lyricsAt > 0 && !s.video && (!mirrorsWanted || s.mirror)

    // ---- the run, on what the app gives it ----

    /** What a run needs from the app (the app's own pieces in [AppEnv]; tests give their own). */
    interface Env {
        val dir: File
        fun loggedIn(): Boolean
        /** On a network at all ([byHand]) or on one without a data plan. */
        fun network(byHand: Boolean): Boolean
        /** A page of the liked songs (Spotify's /me/tracks, newest first); null when it could not be read (tests; the app gives [likedList]). */
        fun likedPage(offset: Int): JSONObject? = null
        /**
         * The liked list's one reader (2.0.0 item 9, F3): the app's is the one the ✓ read too; by default one over
         * [likedPage], kept in [dir].
         */
        fun likedList(): com.oneuibook.siren.next.spotify.LikedList =
            com.oneuibook.siren.next.spotify.LikedList(File(dir, LIST_FILE), { likedPage(it) }, { null }, { waitMs() }, { sleep(it) }, { now() })
        /** The song's lyrics looked up as when it plays; null when the lookup failed. */
        fun lyrics(t: Track): LyricsFor?
        /** The song's lyrics as kept now (a video, a page or a pick may have filled them in since). */
        fun kept(id: String): Lyrics?
        fun wantKo(): Boolean
        fun videoOn(): Boolean
        fun videoPending(id: String): Boolean
        fun videoSettled(id: String): Boolean
        fun videoRequest(t: Track)
        fun videoPendingCount(): Int
        /** The song's mirror sheet made ahead; true when it has one now. */
        fun mirror(url: String): Boolean
        fun mirrorBytes(): Long
        fun dropMirror(url: String)
        /**
         * Canvas (docs/CANVAS_PLAN.md O2): the liked songs' clips are fetched ahead (Settings' Canvas not off, a network
         * without a data plan, O5); [canvasKnown] needs nothing asked, [canvas] fetches one, [canvasFull] the 1 GB is used.
         */
        fun canvasOn(): Boolean = false
        fun canvasKnown(id: String): Boolean = true
        fun canvas(id: String): Boolean = false
        fun canvasFull(): Boolean = true
        /** Bytes of the Canvas clips kept ahead (F6). */
        fun canvasBytes(): Long = 0L
        fun dropCanvas(id: String) {}
        fun progress(pos: Int, total: Int, ready: Int, song: String?) {}
        fun finished(sum: IntArray?) {}
        fun sleep(ms: Long) = Thread.sleep(ms)
        fun now(): Long = System.currentTimeMillis()
        /** How long Spotify still asks the app to wait (429), 0 none. */
        fun waitMs(): Long = 0L
        /** The app is on screen (speed plan S2-3: then one song at a time, so the screen keeps the phone's time). */
        fun onScreen(): Boolean = false
        /**
         * Siren is on screen or playing (2.0.0 item 9, F1, "버벅이잖아"): a run in the background stops after the songs it
         * is on; one asked for in Settings goes on, one song at a time.
         */
        fun busy(): Boolean = false
    }

    /** The liked list kept between runs (0.0.12 feedback B/D: the list is not read whole every six hours). */
    const val LIST_FILE = "liked_list.json"
    /** A kept list is used this long while the first page shows the same count and newest song. */
    const val LIST_KEEP_MS = com.oneuibook.siren.next.spotify.LikedList.KEEP_MS
    /** Between two pages of the liked list (it was 0: a thousand songs were twenty requests in six seconds). */
    const val PAGE_GAP_MS = com.oneuibook.siren.next.spotify.LikedList.WEB_GAP_MS

    /** True after a run whose list stopped short (Spotify asked to wait): no song is taken as unliked from it. */
    @Volatile var listShort = false
        private set

    /**
     * The liked songs, newest first; null when Spotify could not be read. Read through the app's one reader (2.0.0 item 9,
     * F3, [Env.likedList]): the kept list while its first page shows the same count and newest song, else the pages
     * paced (web player 1.5 s apart, developer API 30 s); nothing during a wait (429).
     */
    private fun liked(env: Env): List<Track>? {
        listShort = false
        val r = env.likedList().read({ cancel }) ?: return null
        if (!r.whole) listShort = true
        val seen = HashSet<String>()
        return r.tracks.asSequence().filter { !it.optBoolean("is_local") }.mapNotNull(SpotifyMapping::track)
            .filter { seen.add(it.id.value) }.take(MAX_SONGS).toList()
    }

    /** A run (its own thread): every liked song made ready; true when it got through all of them. */
    fun run(env: Env, byHand: Boolean): Boolean {
        stopped = null
        if (!env.loggedIn()) { stopped = STOP_LOGIN; return true }
        if (!env.network(byHand)) { stopped = STOP_NETWORK; return false }
        val started = env.now()
        val songs = liked(env) ?: run { stopped = STOP_LIST; lastRunLine = (if (byHand) "by hand" else "background") + ": list not read"; return false }
        val st = readState(env.dir)
        // songs no longer liked: their state and the mirrors made for them go
        val ids = songs.mapTo(HashSet()) { it.id.value }
        val gone = if (listShort) emptyList() else st.keys.filter { it !in ids }
        for (k in gone) {
            st[k]?.art?.takeIf { it.isNotEmpty() && st[k]!!.mirror }?.let { env.dropMirror(it) }
            if (k.startsWith("spotify:")) env.dropCanvas(k.removePrefix("spotify:"))
            st.remove(k)
        }
        total = songs.size
        val videoOn = env.videoOn()
        val canvasOn = env.canvasOn()
        val wantKo = env.wantKo()
        val lock = Any()
        // (the songs gone are written away even when nothing else changes)
        var dirty = if (gone.isEmpty()) 0 else 5
        fun count() {
            var ms = 0; var mt = 0; var r = 0; var l = 0; var m = 0; var v = 0
            val budget = env.mirrorBytes() < MIRROR_BUDGET
            for (t in songs) {
                val s = st[t.id.value] ?: continue
                if (s.gap > 0) {
                    if ((s.gap and GAP_SYNC) != 0) ms++
                    if ((s.gap and (GAP_TRANS or GAP_ENGINE)) != 0) mt++
                }
                if (s.found) l++
                if (s.mirror) m++
                if (s.video) v++
                if (isReady(s, t.artUrl != null && (budget || s.mirror))) r++
            }
            missingSync = ms; missingTrans = mt; ready = r; withLyrics = l; withMirrors = m; videoLeft = v
        }
        count()
        position = 0
        val done = AtomicInteger(0)
        val stop = AtomicBoolean(false)
        val asked = HashSet<String>()
        val slots = Semaphore(MIRROR_SLOTS)
        // (speed plan S2-3: while the app is on screen the songs go through this one at a time; off screen, all workers)
        val front = Semaphore(1)
        // (F2: a background run takes at most RUN_SONGS of the songs that need a lookup, a mirror or a clip, newest
        // first; the ones that need nothing still go through, for their lyric video and what their lyrics lack)
        val canvasAsked = AtomicInteger(0)
        val more = AtomicBoolean(false)
        val bytes0 = env.mirrorBytes() + env.canvasBytes()
        val budget0 = env.mirrorBytes() < MIRROR_BUDGET
        val now0 = env.now()
        var taken = 0
        val picked = if (byHand) songs else songs.filter { t ->
            val s = st[t.id.value]
            val due = s == null || s.lyricsAt == 0L || (!s.found && now0 - s.lyricsAt > NONE_RETRY_MS) ||
                (t.artUrl != null && (!s.mirror || s.art != t.artUrl) && budget0) ||
                (canvasOn && t.id.source == com.oneuibook.siren.next.state.Source.SPOTIFY && !env.canvasKnown(t.id.local) && !env.canvasFull())
            when {
                !due -> true
                taken < RUN_SONGS -> { taken++; true }
                else -> { more.set(true); false }
            }
        }
        var lastCount = 0L
        val pool = Executors.newFixedThreadPool(WORKERS) { r ->
            Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "siren-pregen-w").apply { isDaemon = true }
        }
        try {
            val jobs = picked.map { t ->
                pool.submit {
                    if (cancel || stop.get()) return@submit
                    if (!byHand && env.busy()) { stopped = STOP_BUSY; stop.set(true); return@submit }
                    val one = env.onScreen()
                    if (one) front.acquireUninterruptibly()
                    try {
                        if (!env.network(byHand)) { stopped = STOP_NETWORK; stop.set(true); return@submit }
                        val name = t.title + if (t.artist.isEmpty()) "" else " · " + t.artist
                        current = name
                        val id = t.id.value
                        var d = 0
                        val s = synchronized(lock) { st.getOrPut(id) { Song() } }
                        if (s.name != t.title || s.artist != t.artist) { s.name = t.title; s.artist = t.artist; s.durationMs = t.durationMs; d++ }
                        // lyrics: once, and again a week later when none were found
                        val now = env.now()
                        if (s.lyricsAt == 0L || (!s.found && now - s.lyricsAt > NONE_RETRY_MS)) {
                            val got = env.lyrics(t)
                            // (nothing found while the network went: not a "none", asked again on the next run)
                            if (got != null && (got is LyricsFor.Found || env.network(byHand))) {
                                s.lyricsAt = now; s.found = got is LyricsFor.Found
                                s.video = videoOn && env.videoPending(id)
                                s.gap = gapOf((got as? LyricsFor.Found)?.lyrics, wantKo)
                                d++
                            }
                        } else {
                            if (s.video) {
                                // the lyric video still to read (asked again once a run, e.g. when the app was not open to watch it)
                                if (!videoOn || env.videoSettled(id)) { s.video = false; d++ }
                                else if (!env.videoPending(id) && synchronized(asked) { asked.add(id) }) env.videoRequest(t)
                            }
                            if (s.lyricsAt > 0 && s.gap != 0) {
                                val g = if (!s.found) GAP_LYRICS or GAP_SYNC else env.kept(id)?.let { gapOf(it, wantKo) } ?: s.gap
                                if (g != s.gap) { s.gap = g; d++ }
                            }
                        }
                        // the mirror sheet, from the cover the player will show (a new cover: made again)
                        val url = t.artUrl
                        if (url != null && !cancel && (!s.mirror || s.art != url) && env.mirrorBytes() < MIRROR_BUDGET) {
                            slots.acquireUninterruptibly()
                            val ok = try { runCatching { env.mirror(url) }.getOrDefault(false) } finally { slots.release() }
                            if (ok) { if (s.mirror && s.art != url) env.dropMirror(s.art); s.mirror = true; s.art = url; d++ }
                        }
                        // the Canvas clip (O2): newest liked first, half a second between songs that were asked, none at the cap,
                        // at most CANVAS_PER_RUN a run (F2)
                        if (canvasOn && !cancel && t.id.source == com.oneuibook.siren.next.state.Source.SPOTIFY && !env.canvasKnown(t.id.local) && !env.canvasFull() &&
                            canvasAsked.incrementAndGet() <= CANVAS_PER_RUN) {
                            runCatching { env.canvas(t.id.local) }
                            env.sleep(CANVAS_GAP_MS)
                        }
                        synchronized(lock) {
                            dirty += d
                            if (dirty >= 5) { writeState(env.dir, st); dirty = 0 }
                            position = done.incrementAndGet()
                            // (the tally walks every song: at most a few times a second, not after each one)
                            val tn = System.nanoTime() / 1_000_000
                            if (tn - lastCount > 400L || position == picked.size) { lastCount = tn; count() }
                            env.progress(position, songs.size, ready, name)
                        }
                    } finally { if (one) front.release() }
                }
            }
            for (j in jobs) runCatching { j.get() }
        } finally { pool.shutdownNow() }
        if (more.get() && !(cancel || stop.get())) stopped = STOP_MORE
        var complete = !(cancel || stop.get() || more.get())
        synchronized(lock) { if (dirty > 0) writeState(env.dir, st); count() }
        current = null
        try {
            // the lyric videos asked for meanwhile: waited for (as long as the run may go on)
            while (!cancel && env.videoPendingCount() > 0 && !(!byHand && env.busy())) {
                try { env.sleep(5000) } catch (_: InterruptedException) { break }
                var changed = false
                for (t in songs) {
                    val s = st[t.id.value] ?: continue
                    if (s.video && !env.videoPending(t.id.value) && env.videoSettled(t.id.value)) { s.video = false; changed = true }
                }
                if (changed) { writeState(env.dir, st); count() }
                env.progress(position, songs.size, ready, null)
            }
        } finally { env.finished(if (position > 0) intArrayOf(ready, total, missingSync, missingTrans) else null) }
        if (cancel) complete = false
        lastRunLine = (if (byHand) "by hand" else "background") + ": ${picked.size} of ${songs.size} liked songs taken" +
            (if (byHand) "" else " ($taken needing work, cap $RUN_SONGS)") + ", ${minOf(canvasAsked.get(), CANVAS_PER_RUN)} clips asked, " +
            ((env.mirrorBytes() + env.canvasBytes() - bytes0).coerceAtLeast(0L) / 1024 / 1024) + " MB made, " +
            ((env.now() - started) / 1000) + " s, " + (if (complete) "done" else "stopped: " + (stopped ?: if (cancel) "cancelled" else "?"))
        return complete
    }

    // ---- the app's side ----

    fun dir(c: Context) = File(c.filesDir, "pregen")

    /** Settings: the toggles changed (or the app started): the background job is set up, or taken away. */
    fun schedule(c: Context) {
        val ctx = c.applicationContext
        // (none with the test app's sleep mode on: nothing is planned there, rest/Dormant)
        val js = com.oneuibook.siren.next.rest.Dormant.jobs(ctx) ?: return
        if (!enabled(ctx)) { js.cancel(JOB_PERIODIC); js.cancel(JOB_SOON); stop(); return }
        val charging = chargingOnly(ctx)
        val have = runCatching { js.getPendingJob(JOB_PERIODIC) }.getOrNull()
        // (scheduled again only when it changed: scheduling resets the period; 2.0.0 F1: jobs set up before without the
        // device-idle condition are set up again with it)
        if (have == null || have.isRequireCharging != charging || !have.isRequireDeviceIdle) {
            js.schedule(builder(ctx, JOB_PERIODIC, charging).setPeriodic(6 * 3600_000L, 3600_000L).build())
            // the first run as soon as the conditions are met
            js.schedule(builder(ctx, JOB_SOON, charging).build())
        }
    }

    /** Settings: "충전 중일 때만" changed: the job is taken away and set up again with it. */
    fun reschedule(c: Context) {
        com.oneuibook.siren.next.rest.Dormant.jobs(c)?.cancel(JOB_PERIODIC)
        schedule(c)
    }

    /**
     * The job's conditions: a network without a data plan, battery not low, charging unless turned off, and (2.0.0 item 9,
     * F1: it ran right after the first connect while the app was in use) the device idle, i.e. not in use for a while.
     */
    internal fun builder(ctx: Context, id: Int, charging: Boolean): JobInfo.Builder =
        JobInfo.Builder(id, ComponentName(ctx, PregenJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setRequiresBatteryNotLow(true)
            .setRequiresCharging(charging)
            .setRequiresDeviceIdle(true)

    /**
     * Starts a run on its own thread unless one is going; [done] gets whether it got through every song. [byHand]: asked
     * in Settings, so it also runs on mobile data. False when a run was going already.
     */
    fun start(c: Context, byHand: Boolean, done: ((Boolean) -> Unit)?): Boolean {
        val ctx = c.applicationContext
        val app = ctx as? SirenApp ?: return false
        synchronized(this) {
            if (running) return false
            running = true
            cancel = false
        }
        Thread({
            var complete = false
            try {
                complete = run(AppEnv(app), byHand)
                // (ARTIST_PAGE_PLAN K6) then my artists' pages, in the same job
                if (!cancel && stopped != STOP_LOGIN && stopped != STOP_NETWORK && stopped != STOP_BUSY && com.oneuibook.siren.next.keep.ArtistAhead.enabled(app))
                    com.oneuibook.siren.next.keep.ArtistAhead.run(com.oneuibook.siren.next.keep.ArtistKeep.of(app), app.browse.spotify, java.io.File(dir(app), LIST_FILE),
                        com.oneuibook.siren.next.settings.Looks.appleArtist, { cancel || (!byHand && busy(app)) },
                        // (speed plan S2-3: an artist every three seconds while the app is on screen)
                        { ms -> Thread.sleep(if (app.onScreen) ms * 3 else ms) })
            } catch (_: Throwable) { complete = false }
            finally {
                // (a clear asked while this run was going: done now, after its last write of the state)
                if (clearAfterRun) { clearAfterRun = false; clearNow(app) }
                running = false
                prefs(ctx).edit().putLong(PREF_LAST, System.currentTimeMillis()).apply()
            }
            done?.invoke(complete)
        }, "siren-pregen").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
        return true
    }

    /** Stops a run after the songs it is on. */
    fun stop() { cancel = true }

    /** Siren on screen or playing (F1). */
    private fun busy(app: SirenApp): Boolean = app.onScreen || runCatching { app.store.value.playback.playing }.getOrDefault(false)

    /** Bytes of the mirrors made ahead. */
    fun mirrorBytes(c: Context): Long = (c.applicationContext as? SirenApp)?.art?.aheadBytes() ?: 0L

    /**
     * Settings: deletes the mirrors made ahead (made again on the next run unless turned off). User 2026-12-03 ("미리만든
     * 미러 지우기 동작 안하는듯?"): the files go at once and a run going is stopped, its state cleared once it has
     * stopped (else its last write would bring the mirrors' marks back).
     */
    fun clearMirrors(c: Context) {
        val app = c.applicationContext as? SirenApp ?: return
        if (running) { clearAfterRun = true; stop() }
        clearNow(app)
    }

    private fun clearNow(app: SirenApp) {
        app.art.clearAhead()
        val d = dir(app)
        val st = readState(d)
        for (s in st.values) { s.mirror = false; s.art = "" }
        writeState(d, st)
        withMirrors = 0
    }

    private class AppEnv(private val app: SirenApp) : Env {
        private val bar = Bar(app)
        private val korean = java.util.Locale.getDefault().language == "ko"
        override val dir: File = dir(app)
        override fun loggedIn() = app.auth.loggedIn
        override fun network(byHand: Boolean): Boolean {
            val cm = app.getSystemService(ConnectivityManager::class.java) ?: return false
            return cm.activeNetwork != null && (byHand || !cm.isActiveNetworkMetered)
        }
        // (API_MIN_PLAN C12 + 2.0.0 item 9 F3: the one reader the ✓ use too; the web player first, the developer API paced)
        override fun likedList() = app.browse.liked.list
        override fun waitMs() = app.browse.spotify.browseWaitMs()
        override fun onScreen() = app.onScreen
        override fun busy() = busy(app)
        override fun lyrics(t: Track) = app.lyrics.ahead(t)
        override fun kept(id: String) = app.lyrics.kept(TrackId(id))
        override fun wantKo() = korean && app.browse.lyrics.koTrans()
        override fun videoOn() = VideoOcr.enabled(app)
        override fun videoPending(id: String) = VideoOcr.pending(id)
        override fun videoSettled(id: String) = VideoOcr.settled(app, id)
        override fun videoRequest(t: Track) = VideoOcr.request(app, t)
        override fun videoPendingCount() = VideoOcr.pendingCount()
        override fun mirror(url: String) = app.art.ahead(url)
        override fun mirrorBytes() = app.art.aheadBytes()
        override fun dropMirror(url: String) = app.art.dropAhead(url)
        override fun canvasOn(): Boolean {
            // (the setting as saved: a run in the background may come before any screen has read it)
            val mode = com.oneuibook.siren.next.art.CanvasStore.Mode.of(prefs(app).getString(com.oneuibook.siren.next.art.CanvasStore.PREF, null))
            if (mode == com.oneuibook.siren.next.art.CanvasStore.Mode.OFF) return false
            val cm = app.getSystemService(ConnectivityManager::class.java) ?: return false
            return cm.activeNetwork != null && !cm.isActiveNetworkMetered
        }
        override fun canvasKnown(id: String) = app.canvas.aheadKnown(id)
        override fun canvas(id: String) = app.canvas.ahead(id)
        override fun canvasFull() = app.canvas.aheadFull()
        override fun canvasBytes() = app.canvas.aheadBytes()
        override fun dropCanvas(id: String) = app.canvas.dropAhead(id)
        override fun progress(pos: Int, total: Int, ready: Int, song: String?) = bar.show(pos, total, ready, song)
        override fun finished(sum: IntArray?) = bar.done(sum)
    }

    /**
     * A quiet notification with the run's progress while it goes (user 2026-12-02): songs gone through of the liked
     * songs, and how many are ready. Only when the app may post notifications; at the end a summary stays.
     */
    private class Bar(c: Context) {
        private val ctx = c.applicationContext
        private val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        private var last = -1L
        private var made = false

        private fun channel() {
            if (made || nm == null) return
            nm.createNotificationChannel(android.app.NotificationChannel(CH, ctx.getString(R.string.pregen_group), android.app.NotificationManager.IMPORTANCE_LOW))
            made = true
        }

        private fun open() = android.app.PendingIntent.getActivity(ctx, 0,
            android.content.Intent(ctx, com.oneuibook.siren.next.MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
            android.app.PendingIntent.FLAG_IMMUTABLE)

        fun show(pos: Int, total: Int, ready: Int, song: String?) {
            if (nm == null || !nm.areNotificationsEnabled()) return
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - last < 1500) return
            last = now
            runCatching {
                channel()
                val pct = if (total <= 0) 0 else minOf(100, ready * 100 / total)
                val text = ctx.getString(R.string.pregen_progress, ready, total, pct) + if (song.isNullOrEmpty()) "" else "\n" + song
                nm.notify(NOTIFY_ID, android.app.Notification.Builder(ctx, CH)
                    .setSmallIcon(R.drawable.ic_stat_siren)
                    .setContentTitle(ctx.getString(R.string.pregen_notify_title, minOf(pos + 1, total), total))
                    .setContentText(text)
                    .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                    .setProgress(maxOf(1, total), minOf(pos, total), total <= 0)
                    .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open())
                    .build())
            }   // (no permission on Android 13+: Settings shows the progress)
        }

        fun done(sum: IntArray?) {
            runCatching {
                nm?.cancel(NOTIFY_ID)
                if (sum == null || nm == null || !nm.areNotificationsEnabled()) return
                channel()
                val text = ctx.getString(R.string.pregen_done_text, sum[0], sum[1], sum[2], sum[3])
                nm.notify(NOTIFY_ID, android.app.Notification.Builder(ctx, CH)
                    .setSmallIcon(R.drawable.ic_stat_siren)
                    .setContentTitle(ctx.getString(R.string.pregen_done_title))
                    .setContentText(text)
                    .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true).setContentIntent(open())
                    .build())
            }
        }
    }

    private const val CH = "pregen"
    private const val NOTIFY_ID = 4107
}

/** The background job that runs [Pregen] (on Wi-Fi, battery not low, while charging unless turned off). */
class PregenJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (!Pregen.enabled(this) || com.oneuibook.siren.next.rest.Dormant.jobs(this) == null) return false
        // (the first run, cut short by the network: tried again; the periodic one comes again by itself)
        return Pregen.start(this, false) { complete -> jobFinished(params, !complete && params.jobId == Pregen.JOB_SOON) }
    }

    override fun onStopJob(params: JobParameters): Boolean {
        Pregen.stop()
        return true
    }
}
