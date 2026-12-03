package com.oneuibook.prism

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Liked songs made ready ahead (user 2026-12-02, "가사랑 미러를 좋아요 표기한 노래들은 미리 생성하게 하는 기능 놓자"): for
 * every song in Spotify's Liked Songs, in the background, the lyrics are looked up as when the song plays (sources,
 * translation, pronunciation, and the lyric video read for Korean lines, see [Lyrics.fetch] and [LyricsVideoOcr]), the
 * cover is downloaded, its mirrors are made in the sizes this device's player uses ([NowPlaying.pregenMirror]) and, for a
 * cover with a person, its extended cover ([CoverFill.prepare]). Everything goes into the caches the player already
 * reads, so a liked song shows them at once.
 *
 * Runs as a [JobScheduler] job (no library) on an unmetered network, with the battery not low and, unless turned off,
 * while charging; or at once from Settings ("Run now"). One song at a time, in the order they were liked (newest first),
 * remembering what is done in `files/pregen/state.json`, so a stopped run carries on where it was.
 */
object Pregen {
    const val PREF_ON = "pregen_liked"
    const val PREF_CHARGING = "pregen_charging"
    private const val PREF_SHAPES = "pregen_shapes"
    private const val PREF_LAST = "pregen_last"
    const val JOB_PERIODIC = 0x5173
    const val JOB_SOON = 0x5174
    /** At most this many liked songs (newest first). */
    const val MAX_SONGS = 3000
    /** Mirrors made ahead are kept up to this many bytes; past it the rest of the songs get no mirrors made ahead. */
    const val MIRROR_BUDGET = 400L * 1024 * 1024
    /** A song whose lyrics were not found is looked up again after this long. */
    private const val NONE_RETRY_MS = 7L * 24 * 3600 * 1000
    /** Sizes used for at least this many covers count as this device's player sizes (one-off sizes mid-animation don't). */
    private const val SHAPE_MIN_COVERS = 2

    @JvmStatic fun enabled(c: Context): Boolean = MainActivity.prefs(c).getBoolean(PREF_ON, true)
    /** The phone is charging now. */
    @JvmStatic fun chargingNow(c: Context): Boolean = try {
        (c.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager).isCharging
    } catch (e: Throwable) { false }

    @JvmStatic fun chargingOnly(c: Context): Boolean = MainActivity.prefs(c).getBoolean(PREF_CHARGING, true)

    // ---- what Settings shows ----

    /** True while a run is going. */
    @Volatile @JvmStatic var running = false
        private set
    /** Liked songs in the last run, and how many are fully done / have lyrics / mirrors / an extended cover. */
    @Volatile @JvmStatic var total = 0
        private set
    @Volatile @JvmStatic var ready = 0
        private set
    @Volatile @JvmStatic var withLyrics = 0
        private set
    @Volatile @JvmStatic var withMirrors = 0
        private set
    @Volatile @JvmStatic var withFills = 0
        private set
    /** Songs whose lyric video is still to be read. */
    @Volatile @JvmStatic var videoLeft = 0
        private set
    /** (user 2026-12-02, "미러 일괄 생성. 가사 일괄생성 진도는?") songs gone through in this run, and the one now. */
    @Volatile @JvmStatic var position = 0
        private set
    @Volatile @JvmStatic var current: String? = null
        private set

    /** How many of the liked songs are ready, in whole percent (0 when there are none). */
    @JvmStatic fun percent(): Int = if (total <= 0) 0 else Math.min(100, ready * 100 / total)
    /** Why the last run stopped short (null: it did not): [STOP_LOGIN], [STOP_NETWORK], [STOP_LIST]. */
    @Volatile @JvmStatic var stopped: String? = null
        private set
    const val STOP_LOGIN = "login"
    const val STOP_NETWORK = "network"
    const val STOP_LIST = "list"

    @Volatile private var cancel = false

    /** Settings: the toggles changed (or the app started): the background job is set up, or taken away. */
    @JvmStatic
    fun schedule(c: Context) {
        val ctx = c.applicationContext
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        if (!enabled(ctx)) {
            js.cancel(JOB_PERIODIC); js.cancel(JOB_SOON)
            stop()
            return
        }
        val charging = chargingOnly(ctx)
        val have = try { js.getPendingJob(JOB_PERIODIC) } catch (e: Throwable) { null }
        // (scheduled again only when it changed: scheduling resets the period)
        if (have == null || have.isRequireCharging != charging) {
            js.schedule(builder(ctx, JOB_PERIODIC, charging).setPeriodic(6 * 3600_000L, 3600_000L).build())
            // the first run as soon as the conditions are met
            js.schedule(builder(ctx, JOB_SOON, charging).build())
        }
    }

    private fun builder(ctx: Context, id: Int, charging: Boolean): JobInfo.Builder =
        JobInfo.Builder(id, ComponentName(ctx, PregenJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setRequiresBatteryNotLow(true)
            .setRequiresCharging(charging)

    /**
     * Starts a run on its own thread unless one is going; [done] gets whether it got through every song (on that thread).
     * [byHand]: asked in Settings, so it also runs on mobile data (the video reading and the model download still wait
     * for Wi-Fi). False when a run was going already.
     */
    @JvmStatic
    fun start(c: Context, byHand: Boolean, done: ((Boolean) -> Unit)?): Boolean {
        val ctx = c.applicationContext
        synchronized(this) {
            if (running) return false
            running = true
            cancel = false
        }
        Thread({
            var complete = false
            try { complete = run(ctx, byHand) } catch (e: Throwable) { complete = false }
            finally {
                // (a clear asked while this run was going: done now, after its last write of the state)
                if (clearAfterRun) { clearAfterRun = false; clearNow(ctx) }
                running = false
                MainActivity.prefs(ctx).edit().putLong(PREF_LAST, System.currentTimeMillis()).apply()
            }
            done?.invoke(complete)
        }, "siren-pregen").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
        return true
    }

    /** Stops a run after the song it is on. */
    @JvmStatic fun stop() { cancel = true }

    @JvmStatic fun lastRun(c: Context): Long = MainActivity.prefs(c).getLong(PREF_LAST, 0L)

    // ---- the player's sizes (noted by NowPlaying and CoverFill as they build) ----

    private class Shape(val kind: Char, val v: IntArray, var n: Int, var at: Long) {
        val covers = HashSet<Int>()
        fun key() = kind + v.joinToString(",")
    }

    private val shapes = LinkedHashMap<String, Shape>()
    private var shapesLoaded = false

    /** NowPlaying (main thread): a mirror was built in this size, for the cover [cover] (its identity). */
    @JvmStatic
    fun noteMirror(aw: Float, ah: Float, mh: Float, up: Boolean, blur: Float, cover: Int) = noteMirror(aw, ah, mh, up, blur, 0, cover)

    /** The same, with the share of its length kept clear (percent, see NowPlaying.mirrorClear). */
    @JvmStatic
    fun noteMirror(aw: Float, ah: Float, mh: Float, up: Boolean, blur: Float, clearPct: Int, cover: Int) =
        note('m', if (clearPct == 0) intArrayOf(Math.round(aw), Math.round(ah), Math.round(mh), if (up) 1 else 0, Math.round(blur))
            else intArrayOf(Math.round(aw), Math.round(ah), Math.round(mh), if (up) 1 else 0, Math.round(blur), clearPct), cover)

    /** CoverFill: a fill of this size was asked for, for the cover [cover] (its id). */
    @JvmStatic
    fun noteFill(top: Int, bottom: Int, cover: Int) = note('f', intArrayOf(top, bottom), cover)

    private fun note(kind: Char, v: IntArray, cover: Int) {
        val c = Img.appContext ?: return
        synchronized(shapes) {
            loadShapes(c)
            val k = kind + v.joinToString(",")
            val s = shapes.getOrPut(k) { Shape(kind, v, 0, 0L) }
            s.at = System.currentTimeMillis()
            if (s.covers.add(cover) && s.n < SHAPE_MIN_COVERS) {
                s.n++
                // (only the newest 16 sizes are kept)
                while (shapes.size > 16) shapes.remove(shapes.values.minByOrNull { it.at }!!.key())
                saveShapes(c)
            }
        }
    }

    private fun loadShapes(c: Context) {
        if (shapesLoaded) return
        shapesLoaded = true
        try {
            val a = JSONArray(MainActivity.prefs(c).getString(PREF_SHAPES, "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val va = o.getJSONArray("v")
                val s = Shape(o.getString("k")[0], IntArray(va.length()) { va.getInt(it) }, o.optInt("n"), o.optLong("at"))
                shapes[s.key()] = s
            }
        } catch (_: Exception) { }
    }

    private fun saveShapes(c: Context) {
        val a = JSONArray()
        for (s in shapes.values) a.put(JSONObject().put("k", s.kind.toString()).put("v", JSONArray(s.v.toList())).put("n", s.n).put("at", s.at))
        MainActivity.prefs(c).edit().putString(PREF_SHAPES, a.toString()).apply()
    }

    /** The sizes of [kind] this device's player uses, newest first (at most [max]). */
    @JvmStatic
    fun shapesOf(c: Context, kind: Char, max: Int): List<IntArray> = synchronized(shapes) {
        loadShapes(c)
        shapes.values.filter { it.kind == kind && it.n >= SHAPE_MIN_COVERS }.sortedByDescending { it.at }.take(max).map { it.v.clone() }
    }

    /** Tests: forgets the sizes noted. */
    @JvmStatic
    fun clearShapes(c: Context) = synchronized(shapes) {
        shapes.clear(); shapesLoaded = true
        MainActivity.prefs(c).edit().remove(PREF_SHAPES).apply()
    }

    // ---- what is done, per song ----

    /**
     * One liked song's state: when its lyrics were looked up (0: not yet) and whether found, its lyric video still to read,
     * its extended cover looked at (and made: [person]), the mirror sizes it was made in and the mirrors' names.
     */
    class Song(@JvmField var lyricsAt: Long = 0L, @JvmField var found: Boolean = false, @JvmField var video: Boolean = false,
               @JvmField var fill: Boolean = false, @JvmField var mirrorSig: String = "", @JvmField var mirrors: List<String> = emptyList(),
               @JvmField var person: Boolean = false,
               /** What its lyrics lack ([GAP_LYRICS], [GAP_SYNC], [GAP_TRANS], [GAP_ENGINE]; -1 not known yet). */
               @JvmField var gap: Int = -1,
               /** Its name, artist and length, to list it outside a run. */
               @JvmField var name: String = "", @JvmField var artist: String = "", @JvmField var durationMs: Long = 0L) {
        fun toJson(): JSONObject = JSONObject().put("l", lyricsAt).put("lf", found).put("o", video).put("f", fill)
            .put("ms", mirrorSig).put("m", JSONArray(mirrors)).put("p", person)
            .put("g", gap).put("tn", name).put("ta", artist).put("td", durationMs)
        companion object {
            fun of(o: JSONObject): Song {
                val m = o.optJSONArray("m")
                return Song(o.optLong("l"), o.optBoolean("lf"), o.optBoolean("o"), o.optBoolean("f"), o.optString("ms"),
                    if (m == null) emptyList() else (0 until m.length()).map { m.getString(it) }, o.optBoolean("p"),
                    o.optInt("g", -1), o.optString("tn"), o.optString("ta"), o.optLong("td"))
            }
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
    @JvmStatic
    fun gapOf(r: Lyrics.Result?, wantKo: Boolean): Int {
        if (r == null || r.lines.isEmpty()) return GAP_LYRICS or GAP_SYNC
        var g = 0
        if (!r.synced) g = g or GAP_SYNC
        if (wantKo && Lyrics.needsKoreanTranslation(r)) {
            if (!Lyrics.hasTranslations(r)) g = g or GAP_TRANS
            else if (r.transEngine != null) g = g or GAP_ENGINE
        }
        return g
    }

    /** A liked song whose lyrics lack something. */
    class Gap(@JvmField val id: String, @JvmField val name: String, @JvmField val artist: String,
              @JvmField val durationMs: Long, @JvmField val gap: Int) {
        fun track(): Player.Track { val t = Player.Track(); t.id = id; t.name = name; t.artist = artist; t.album = ""; t.duration = durationMs; return t }
    }

    /** The liked songs (as of the last run) whose lyrics lack something, in liked order. */
    @JvmStatic
    fun gaps(c: Context): List<Gap> = readState(c).entries
        .filter { it.value.lyricsAt > 0 && it.value.gap > 0 && it.value.name.isNotEmpty() }
        .map { Gap(it.key, it.value.name, it.value.artist, it.value.durationMs, it.value.gap) }

    @JvmStatic fun dir(c: Context) = File(c.filesDir, "pregen").apply { mkdirs() }

    @JvmStatic
    fun readState(c: Context): LinkedHashMap<String, Song> {
        val out = LinkedHashMap<String, Song>()
        try {
            val f = File(dir(c), "state.json")
            if (!f.isFile) return out
            val o = JSONObject(f.readText())
            for (k in o.keys()) out[k] = Song.of(o.getJSONObject(k))
        } catch (_: Exception) { }
        return out
    }

    @JvmStatic
    fun writeState(c: Context, st: Map<String, Song>) {
        val o = JSONObject()
        for ((k, v) in st) o.put(k, v.toJson())
        val f = File(dir(c), "state.json")
        val tmp = File(f.path + ".tmp")
        try { tmp.writeText(o.toString()); tmp.renameTo(f) } catch (_: Exception) { }
    }

    /** The mirrors' signature for a set of sizes: a song made in other sizes is made again in these. */
    @JvmStatic fun sig(sizes: List<IntArray>): String = sizes.joinToString(";") { it.joinToString(",") }

    /** True when nothing is left to do for [s] with these mirror sizes ([mirrorsWanted]: within the disk budget). */
    @JvmStatic
    fun isReady(s: Song, mirrorSig: String, mirrorsWanted: Boolean, fillsWanted: Boolean): Boolean =
        s.lyricsAt > 0 && !s.video && (!fillsWanted || s.fill) && (!mirrorsWanted || s.mirrorSig == mirrorSig)

    /** Bytes of mirrors made ahead. */
    @JvmStatic
    fun mirrorBytes(): Long = NowPlaying.MirrorDisk.likedDir()?.listFiles()?.sumOf { it.length() } ?: 0L

    @Volatile private var clearAfterRun = false

    /**
     * Settings: deletes the mirrors made ahead (they are made again on the next run unless turned off). User 2026-12-03
     * ("미리만든 미러 지우기 동작 안하는듯?"): Settings did nothing while a run was going, which is most of the time on
     * Wi-Fi; now the files go at once and the run is stopped, its state cleared once it has stopped (else its last write
     * would bring the mirrors' marks back).
     */
    @JvmStatic
    fun clearMirrors(c: Context) {
        if (running) { clearAfterRun = true; stop() }
        clearNow(c)
    }

    private fun clearNow(c: Context) {
        NowPlaying.MirrorDisk.likedDir()?.listFiles()?.forEach { it.delete() }
        val st = readState(c)
        for (s in st.values) { s.mirrorSig = ""; s.mirrors = emptyList() }
        writeState(c, st)
        withMirrors = 0
    }

    // ---- the run ----

    private fun unmetered(c: Context): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.activeNetwork != null && !cm.isActiveNetworkMetered
    }

    private fun online(c: Context): Boolean = c.getSystemService(ConnectivityManager::class.java)?.activeNetwork != null

    /** The liked songs, newest first; null when Spotify could not be read. */
    private fun liked(): List<Player.Track>? {
        val out = ArrayList<Player.Track>()
        val seen = HashSet<String>()
        var offset = 0
        while (out.size < MAX_SONGS && !cancel) {
            val o = (try { Spotify.callCached("/me/tracks?limit=50&offset=$offset") } catch (e: Exception) { null })
                ?: return if (offset == 0) null else out
            val items = o.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val tj = Spotify.itemTrack(items.optJSONObject(i)) ?: continue
                if (tj.optBoolean("is_local")) continue
                val t = Player.Track.from(tj) ?: continue
                if (t.id.isNullOrEmpty() || !seen.add(t.id)) continue
                out.add(t)
            }
            if (items.length() < 50 || o.isNull("next")) break
            offset += 50
        }
        return out
    }

    /**
     * Looks up [t]'s lyrics as when it plays: true found, false none, null when no lyrics server answered; [got] gets
     * what was found.
     */
    private fun lyrics(t: Player.Track, got: Array<Lyrics.Result?>): Boolean? {
        val latch = CountDownLatch(1)
        var res: Lyrics.Result? = null
        Spotify.MAIN.post { Lyrics.fetch(t) { r -> res = r; latch.countDown() } }
        if (!latch.await(3, TimeUnit.MINUTES)) return null
        if (res == null && Lyrics.lastFailed(t.id)) return null
        got[0] = res
        return res != null
    }
    /** Songs worked on at once (user 2026-12-03, "개느리던데"). */
    const val WORKERS = 4
    /** Songs building mirrors at once (each holds a few large bitmaps). */
    private const val MIRROR_SLOTS = 2
    private val mirrorSlots = java.util.concurrent.Semaphore(MIRROR_SLOTS)

    /** Liked songs without synced lyrics, and without a translation of their own (none, or an engine's only). */
    @Volatile @JvmStatic var missingSync = 0
        private set
    @Volatile @JvmStatic var missingTrans = 0
        private set

    private fun run(ctx: Context, byHand: Boolean): Boolean {
        stopped = null
        // (a run from the job may start the app's process without its window: what MainActivity sets up first)
        if (Img.appContext == null) Img.init(ctx)
        if (Spotify.prefs == null) Spotify.init(MainActivity.prefs(ctx))
        Ui.density = ctx.resources.displayMetrics.density
        if (!Spotify.loggedIn()) { stopped = STOP_LOGIN; return true }
        if (!(if (byHand) online(ctx) else unmetered(ctx))) { stopped = STOP_NETWORK; return false }
        val songs = liked() ?: run { stopped = STOP_LIST; return false }
        val st = readState(ctx)
        // songs no longer liked: their state and the mirrors made for them go
        val ids = songs.mapTo(HashSet()) { it.id }
        val gone = st.keys.filter { it !in ids }
        if (gone.isNotEmpty()) {
            val keep = HashSet<String>()
            for ((k, s) in st) if (k in ids) keep.addAll(s.mirrors)
            val ld = NowPlaying.MirrorDisk.likedDir()
            for (k in gone) {
                for (n in st[k]!!.mirrors) if (n !in keep && ld != null) { File(ld, n + "_l.png").delete(); File(ld, n + "_s.png").delete() }
                st.remove(k)
            }
        }
        total = songs.size
        val mSizes = shapesOf(ctx, 'm', 4)
        val fSizes = shapesOf(ctx, 'f', 3)
        val mSig = sig(mSizes)
        val videoOn = LyricsVideoOcr.enabled(ctx)
        var dirty = 0
        var complete = true
        val asked = HashSet<String>()
        val wantKo = Lyrics.wantNativeKorean(ctx)
        fun count() {
            var ms = 0; var mt = 0
            for (t in songs) { val g = st[t.id]?.gap ?: continue; if (g <= 0) continue
                if ((g and GAP_SYNC) != 0) ms++
                if ((g and (GAP_TRANS or GAP_ENGINE)) != 0) mt++ }
            missingSync = ms; missingTrans = mt
            var r = 0; var l = 0; var m = 0; var f = 0; var v = 0
            val wantM = mSizes.isNotEmpty()
            for (t in songs) {
                val s = st[t.id] ?: continue
                if (s.found) l++
                if (wantM && s.mirrorSig == mSig) m++
                if (s.person) f++
                if (s.video) v++
                if (isReady(s, mSig, wantM, fSizes.isNotEmpty())) r++
            }
            ready = r; withLyrics = l; withMirrors = m; withFills = f; videoLeft = v
        }
        count()
        position = 0
        val bar = Bar(ctx)
        try {
        // (user 2026-12-03, "미러, 가사 미리 작업하는 속도 좀 빠르게 해줘 / 어제 밤에 해봤는데 개느리던데": one song at a time
        // at the lowest priority, each waiting on its lyrics servers and its cover's download; now WORKERS songs go at
        // once, at background priority. The model's fills still go one at a time on CoverFill's own thread, and
        // MIRROR_SLOTS songs at most build mirrors at the same time, for memory)
        val lock = Any()
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        var lastCount = 0L
        val pool = java.util.concurrent.Executors.newFixedThreadPool(WORKERS) { r ->
            Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "siren-pregen-w")
                .apply { isDaemon = true }
        }
        try {
        val jobs = ArrayList<java.util.concurrent.Future<*>>()
        for (t in songs) jobs.add(pool.submit(Runnable {
            if (cancel || stop.get()) return@Runnable
            if (!(if (byHand) online(ctx) else unmetered(ctx))) { stopped = STOP_NETWORK; stop.set(true); return@Runnable }
            val name = Widgets.nonEmpty(t.name, "") + if (t.artist.isNullOrEmpty()) "" else " · " + t.artist
            current = name
            val id = t.id
            var d = 0
            val s = synchronized(lock) { st.getOrPut(id) { Song() } }
            if (s.name != (t.name ?: "") || s.artist != (t.artist ?: "")) { s.name = t.name ?: ""; s.artist = t.artist ?: ""; s.durationMs = t.duration; d++ }
            // lyrics: once, and again a week later when none were found
            val now = System.currentTimeMillis()
            if (s.lyricsAt == 0L || (!s.found && now - s.lyricsAt > NONE_RETRY_MS)) {
                val got = arrayOfNulls<Lyrics.Result>(1)
                val r = lyrics(t, got)
                if (r != null) {
                    s.lyricsAt = now; s.found = r
                    s.video = videoOn && LyricsVideoOcr.pending(id)
                    s.gap = gapOf(got[0], wantKo)
                    d++
                }
                Lyrics.evict(id)
            } else {
                if (s.video) {
                    // the lyric video still to read (asked again once a run, e.g. when the app was not open to watch it)
                    if (!videoOn || LyricsVideoOcr.settled(ctx, id)) { s.video = false; d++ }
                    else if (!LyricsVideoOcr.pending(id) && synchronized(asked) { asked.add(id) }) LyricsVideoOcr.request(ctx, t)
                }
                // what the kept lyrics lack now (a video, a page or a pick may have filled them in since)
                if (s.lyricsAt > 0 && s.gap != 0) {
                    // (lyrics found before but no longer kept, e.g. the cache was cleared: left as they were)
                    val g = if (!s.found) GAP_LYRICS or GAP_SYNC else Lyrics.current(id)?.let { gapOf(it, wantKo) } ?: s.gap
                    if (g != s.gap) { s.gap = g; d++ }
                }
            }
            // the cover: its mirrors in this player's sizes, and its extended cover when it shows a person
            val wantMirrors = mSizes.isNotEmpty() && s.mirrorSig != mSig && mirrorBytes() < MIRROR_BUDGET
            // (user 2026-12-02: extending now reaches every picture cover, a heavier run; ahead of time only while the
            // phone charges, whatever the run's own setting; a cover being looked at is still extended at once)
            val wantFill = fSizes.isNotEmpty() && !s.fill && chargingNow(ctx)
            if ((wantMirrors || wantFill) && !cancel) {
                val cover = Img.loadSync(t.art)
                if (cover != null) {
                    if (wantMirrors) {
                        val names = ArrayList<String>()
                        mirrorSlots.acquireUninterruptibly()
                        try {
                            for (v in mSizes) {
                                val n = try {
                                    NowPlaying.pregenMirror(cover, v[0].toFloat(), v[1].toFloat(), v[2].toFloat(), v[3] == 1, v[4].toFloat(),
                                        if (v.size > 5) v[5] else 0, null)
                                } catch (e: Throwable) { null } ?: break
                                names.add(n)
                            }
                        } finally { mirrorSlots.release() }
                        if (names.size == mSizes.size) { s.mirrorSig = mSig; s.mirrors = names; d++ }
                    }
                    if (wantFill) {
                        val label = Widgets.nonEmpty(t.album, t.name) + if (t.artist.isNullOrEmpty()) "" else " · " + t.artist
                        val r = CoverFill.prepare(ctx, cover, fSizes, label, null)
                        if (r != CoverFill.NO_MODEL) { s.fill = true; s.person = r == CoverFill.MADE; d++ }
                    }
                }
            }
            synchronized(lock) {
                dirty += d
                if (dirty >= 5) { writeState(ctx, st); dirty = 0 }
                position = done.incrementAndGet()
                // (the tally walks every song: at most a few times a second, not after each one)
                val tn = android.os.SystemClock.uptimeMillis()
                if (tn - lastCount > 400L || position == songs.size) { lastCount = tn; count() }
                bar.show(position, songs.size, ready, name)
            }
        }))
        for (j in jobs) { try { j.get() } catch (e: Throwable) { } }
        } finally { pool.shutdownNow() }
        if (cancel || stop.get()) complete = false
        if (dirty > 0) writeState(ctx, st)
        count()
        current = null
        // the lyric videos asked for meanwhile: waited for (one at a time, as long as the run may go on)
        while (!cancel && LyricsVideoOcr.pendingCount() > 0) {
            try { Thread.sleep(5000) } catch (e: InterruptedException) { break }
            var changed = false
            for (t in songs) {
                val s = st[t.id] ?: continue
                if (s.video && (!LyricsVideoOcr.pending(t.id) && LyricsVideoOcr.settled(ctx, t.id))) { s.video = false; changed = true }
            }
            if (changed) { writeState(ctx, st); count() }
            bar.show(position, songs.size, ready, null)
        }
        } finally { current = null; bar.done(if (position > 0) intArrayOf(ready, total, missingSync, missingTrans) else null) }
        if (cancel) complete = false
        return complete
    }

    /**
     * A quiet notification with the run's progress while it goes (user 2026-12-02): songs gone through of the liked
     * songs, and how many are ready. Only when the app may post notifications; gone when the run ends.
     */
    private class Bar(c: Context) {
        private val ctx = c.applicationContext
        private val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        private var last = -1L
        private var made = false

        fun show(pos: Int, total: Int, ready: Int, song: String?) {
            if (nm == null || !nm.areNotificationsEnabled()) return
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - last < 1500) return
            last = now
            try {
                if (!made) {
                    nm.createNotificationChannel(android.app.NotificationChannel(CH, ctx.getString(R.string.pregen_group),
                        android.app.NotificationManager.IMPORTANCE_LOW))
                    made = true
                }
                val pct = if (total <= 0) 0 else Math.min(100, ready * 100 / total)
                val text = ctx.getString(R.string.pregen_progress, ready, total, pct) + if (song.isNullOrEmpty()) "" else "\n" + song
                val open = android.app.PendingIntent.getActivity(ctx, 0, android.content.Intent(ctx, MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP), android.app.PendingIntent.FLAG_IMMUTABLE)
                val n = android.app.Notification.Builder(ctx, CH)
                    .setSmallIcon(R.drawable.ic_stat_siren)
                    .setContentTitle(ctx.getString(R.string.pregen_notify_title, Math.min(pos + 1, total), total))
                    .setContentText(text)
                    .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                    .setProgress(Math.max(1, total), Math.min(pos, total), total <= 0)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(open)
                    .build()
                nm.notify(NOTIFY_ID, n)
            } catch (_: Exception) {}   // (no permission on Android 13+: Settings shows it)
        }

        /** The run's end: the progress goes; [sum] (ready, total, without sync, without translation): a summary stays. */
        fun done(sum: IntArray?) {
            try {
                nm?.cancel(NOTIFY_ID)
                if (sum == null || nm == null || !nm.areNotificationsEnabled()) return
                if (!made) nm.createNotificationChannel(android.app.NotificationChannel(CH, ctx.getString(R.string.pregen_group),
                    android.app.NotificationManager.IMPORTANCE_LOW))
                val text = ctx.getString(R.string.pregen_done_text, sum[0], sum[1], sum[2], sum[3])
                val open = android.app.PendingIntent.getActivity(ctx, 0, android.content.Intent(ctx, MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP), android.app.PendingIntent.FLAG_IMMUTABLE)
                nm.notify(NOTIFY_ID, android.app.Notification.Builder(ctx, CH)
                    .setSmallIcon(R.drawable.ic_stat_siren)
                    .setContentTitle(ctx.getString(R.string.pregen_done_title))
                    .setContentText(text)
                    .setStyle(android.app.Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setContentIntent(open)
                    .build())
            } catch (_: Exception) {}
        }
    }

    private const val CH = "pregen"
    private const val NOTIFY_ID = 4107
}

/** The background job that runs [Pregen] (on Wi-Fi, battery not low, while charging unless turned off). */
class PregenJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (!Pregen.enabled(this)) return false
        // (the first run, cut short by the network: tried again; the periodic one comes again by itself)
        return Pregen.start(this, false) { complete -> jobFinished(params, !complete && params.jobId == Pregen.JOB_SOON) }
    }

    override fun onStopJob(params: JobParameters): Boolean {
        Pregen.stop()
        return true
    }
}
