package com.oneuibook.siren.next.ci

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.look.Without
import java.io.File

/**
 * 2.0.1 b69 item 8 T1 ("번역 단어추종 미작동": the b68 K2 switch "가사창 측정: 번역 채움" was still on from a measurement):
 * the lyrics page's measurement switch, held where the screen can see it. It never stays on unnoticed: while it is on
 * the lyrics page says so in its corner ([LyricsPage]), sharing the frame report turns it off ([reset]), and so does
 * the automatic measurement when it ends.
 *
 * 2.0.1 b69 item 2 L4 (b, c): the automatic measurement ([autoStart]): while the lyrics page is shown it switches the
 * probes in [AUTO] for [STEP_MS] each, [ROUNDS] times over (same song, same minute, so the lines of the frame report
 * compare), then switches back to nothing; time away from the lyrics page does not count, and after [AUTO_MAX_MS] it
 * ends anyway. As it starts on the page, a RenderThread stack sample of [SAMPLE_MS] is asked of Android (ProfilingManager,
 * Android 15 on; the system may refuse it, then the probes alone say what they can).
 */
object LyricsProbe {
    /** What is switched off now ([LyricsHooks.probe]), as Compose state for the lyrics page's note. */
    val state = mutableIntStateOf(LyricsHooks.probe)

    val now: Int get() = state.intValue

    fun set(p: Int) {
        LyricsHooks.probe = p
        state.intValue = p
        com.oneuibook.siren.next.playback.HeavyPages.probeHold = p == LyricsHooks.PROBE_WEB_HOLD
        // (the lyrics page's frames from now on are recorded under the new switch)
        FrameStats.probeChanged()
    }

    /** Back to nothing switched off (as published). */
    fun reset() { if (now != LyricsHooks.PROBE_NONE || LyricsHooks.probe != LyricsHooks.PROBE_NONE) set(LyricsHooks.PROBE_NONE) }

    // 3.15.0: the player's suspects (look/Without), next to the lyrics page's own.
    /** Settings > Debug: the player goes on without [what], or with it again; the record names it from here on. Main thread. */
    fun without(what: Without, out: Boolean) {
        if (what.now == out) return
        Without.set(what, out)
        if (what == Without.WEB_PAGE) com.oneuibook.siren.next.spotify.SpotifyOpen.leaveOut(out)
        FrameStats.probeChanged()
    }

    /** Everything back (the record is shared). */
    fun withAll() { for (w in Without.entries) without(w, false) }

    // ---------------------------------------------------------------- automatic measurement (L4 b)

    /** The probes the automatic measurement goes through, in order ("없음" first). */
    val AUTO = intArrayOf(LyricsHooks.PROBE_NONE, LyricsHooks.PROBE_CAPTION_FROZEN, LyricsHooks.PROBE_NO_FADE,
        LyricsHooks.PROBE_NO_LINE_LAYERS, LyricsHooks.PROBE_NO_GLOW, LyricsHooks.PROBE_WEB_HOLD)
    const val STEP_MS = 5_000L
    const val ROUNDS = 2
    val TOTAL_MS = STEP_MS * ROUNDS * AUTO.size
    /** The measurement ends by itself this long after it was started, done or not. */
    const val AUTO_MAX_MS = 10 * 60_000L
    private const val TICK_MS = 250L

    /** -1: not running; else ms counted on the lyrics page so far. */
    val autoMs = mutableIntStateOf(-1)
    /** The last measurement ended (shown until the frame report is shared). */
    val autoDone = mutableStateOf(false)
    private var startedAt = 0L
    private var sampled = false
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val tick = object : Runnable { override fun run() { step(TICK_MS); if (autoMs.intValue >= 0) main.postDelayed(this, TICK_MS) } }
    private var appCtx: Context? = null

    /** Starts the automatic measurement (Settings > Debug). Main thread. */
    fun autoStart(c: Context) {
        if (autoMs.intValue >= 0) return
        appCtx = c.applicationContext
        autoDone.value = false
        sampled = false
        startedAt = SystemClock.elapsedRealtime()
        autoMs.intValue = 0
        set(AUTO[0])
        main.postDelayed(tick, TICK_MS)
    }

    /** [dt] ms passed; counted only while the lyrics page is shown. Main thread (tests call it directly). */
    internal fun step(dt: Long, onPage: Boolean = FrameStats.pageBaseName()?.startsWith("lyrics") == true,
                      at: Long = SystemClock.elapsedRealtime()) {
        if (autoMs.intValue < 0) return
        if (at - startedAt > AUTO_MAX_MS) { autoEnd(); return }
        if (!onPage) return
        if (!sampled) { sampled = true; armed = false; synchronized(sampleMoves) { sampleMoves.clear() }; appCtx?.let { sample(it) } }
        val ms = autoMs.intValue + dt
        if (ms >= TOTAL_MS) { autoEnd(); return }
        autoMs.intValue = ms.toInt()
        val p = AUTO[((ms / STEP_MS) % AUTO.size).toInt()]
        if (p != now) set(p)
    }

    private fun autoEnd() {
        main.removeCallbacks(tick)
        autoMs.intValue = -1
        autoDone.value = true
        reset()
    }

    /** Stops a measurement under way (tests, or the frame report shared meanwhile). */
    fun autoStop() {
        if (autoMs.intValue < 0) return
        main.removeCallbacks(tick)
        autoMs.intValue = -1
        reset()
    }

    // ---------------------------------------------------------------- RenderThread stack sample (L4 c)

    const val SAMPLE_MS = 10_000L
    /** How often a second the stacks are taken: a way of the player is a third of a second, a frame of it 8 ms. */
    const val SAMPLE_HZ = 200
    private const val SAMPLE_LATE_MS = 5_000L
    const val NOT_TAKEN = "not taken"
    const val WAITING = "waiting for the player to move"
    private const val TAKING = "taking"
    /** What became of the last sample: [NOT_TAKEN], [WAITING], "taking", "saved 120 KB", "refused (rate limit)", … */
    val sampleState = mutableStateOf(NOT_TAKEN)
    /** The last sample's trace file. */
    @Volatile var sampleFile: File? = null
        private set
    /** The last sample was handed to the share sheet: the next tap asks for a new one. */
    var sampleShared = false

    // 3.15.0 (docs/CIDER_MOTION_PLAN.md §7 step 4): a sample of the player's movements, not of the lyrics page alone.
    @Volatile private var armed = false
    /** The movements that began while the last sample was taken, and how many of each (guarded by itself). */
    private val sampleMoves = LinkedHashMap<String, Int>()

    /** Settings > Debug: a sample is taken from the player's next movement on, so what is done in its [SAMPLE_MS] is in it. */
    fun arm(c: Context) {
        if (sampleState.value == TAKING) return
        appCtx = c.applicationContext
        sampleState.value = WAITING
        armed = true
    }

    /** The player begins to move ([FrameStats.moveBegan], by its name there). Main thread; the asking is not on it. */
    internal fun moved(name: String) {
        if (armed) {
            armed = false
            appCtx?.let { c -> Thread { sample(c) }.start() }
            synchronized(sampleMoves) { sampleMoves.clear(); sampleMoves[name] = 1 }
        } else if (sampleState.value == TAKING) synchronized(sampleMoves) { sampleMoves.merge(name, 1, Int::plus) }
    }

    /**
     * What Android is asked for (docs/PLAYER_STUTTER_PLAN.md T0): its own length could be shorter than what is done in
     * [SAMPLE_MS]. The names are the platform's (androidx.core.os.StackSamplingRequestBuilder's; an unknown one is refused, a
     * number out of its range is set to the nearest in it).
     */
    internal fun sampleParams() = android.os.Bundle().apply { putInt("KEY_DURATION_MS", SAMPLE_MS.toInt()); putInt("KEY_FREQUENCY_HZ", SAMPLE_HZ) }

    /** Asks Android for a stack sample of this app for [SAMPLE_MS]. */
    fun sample(c: Context) {
        sampleShared = false
        if (Build.VERSION.SDK_INT < 35) { sampleState.value = "needs Android 15"; return }
        if (Build.FINGERPRINT == "robolectric") { sampleState.value = "not on a phone"; return }
        val pm = c.getSystemService(android.os.ProfilingManager::class.java) ?: run { sampleState.value = "no profiling service"; return }
        val cancel = android.os.CancellationSignal()
        sampleState.value = TAKING
        try {
            pm.requestProfiling(android.os.ProfilingManager.PROFILING_TYPE_STACK_SAMPLING, sampleParams(), "lyrics", cancel, { r -> main.post(r) }) { r ->
                val path = r.resultFilePath
                if (r.errorCode == android.os.ProfilingResult.ERROR_NONE && path != null) {
                    val f = File(path)
                    sampleFile = f
                    sampleState.value = "saved " + (f.length() / 1024) + " KB"
                } else sampleState.value = "refused (" + sampleError(r.errorCode) + (r.errorMessage?.let { ": " + it.take(60) } ?: "") + ")"
            }
        } catch (e: Exception) { sampleState.value = "refused (" + e.javaClass.simpleName + ")"; return }
        // (it may begin a while after it is asked for, and ends by itself; one that does not is ended)
        main.postDelayed({ cancel.cancel() }, SAMPLE_MS + SAMPLE_LATE_MS)
    }

    /** What is left to do about Android's limit on samples (docs/STUTTER_ROUND4_PLAN.md V0-6). */
    internal const val LIMITED = " (Android's own limit, for hours or days; it is off after, on a PC, adb shell device_config put profiling_testing rate_limiter.disabled true;" +
        " the main thread's own stacks are in this record all the same)"

    /** ProfilingResult's error codes (API 35) by name. */
    internal fun sampleError(code: Int): String = when (code) {
        1 -> "rate limit, system"; 2 -> "rate limit, app"; 3 -> "already profiling"; 4 -> "failed"
        5 -> "post-processing"; 6 -> "no disk space"; 7 -> "invalid request"; else -> "code $code"
    }

    /** The last sample as a zip in the share folder, for the share sheet; null without one. */
    fun sampleZip(c: Context): File? {
        val src = sampleFile?.takeIf { it.isFile } ?: return null
        val out = File(com.oneuibook.siren.next.ShareProvider.dir(c), "rt_sample.zip")
        return runCatching {
            java.util.zip.ZipOutputStream(out.outputStream()).use { z ->
                z.putNextEntry(java.util.zip.ZipEntry(src.name))
                src.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
            out
        }.getOrNull()
    }

    /** One line for the frame report and the self test: the measurement and the sample. */
    fun line(): String = "lyrics auto measurement: " + (if (autoMs.intValue >= 0) "running " + autoMs.intValue / 1000 + "/" + TOTAL_MS / 1000 + " s" else if (autoDone.value) "done" else "not run") +
        ", RenderThread sample: " + sampleState.value + (if (sampleState.value.startsWith("refused (rate limit")) LIMITED else "") +
        synchronized(sampleMoves) { if (sampleMoves.isEmpty()) "" else sampleMoves.entries.joinToString(prefix = ", over ") { (n, k) -> "$n x$k" } }
}
