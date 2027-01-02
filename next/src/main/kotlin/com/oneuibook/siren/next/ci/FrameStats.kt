package com.oneuibook.siren.next.ci

import com.oneuibook.siren.next.BuildConfig

import android.app.Activity
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Trace
import android.view.FrameMetrics
import android.view.Window
import java.util.Locale

/**
 * Debug builds only: where frames drop on the device, without a PC (jank thread, 2026-12-01).
 *
 * Three sources, matched by time (all System.nanoTime):
 * - every frame's FrameMetrics (UI thread phases, RenderThread sync/issue, GPU time, the frame's deadline);
 * - named sections around the heavy draw paths ([begin]/[end], also systrace sections for a system trace);
 * - main-thread messages that ran long (Looper logging), the usual cause of a frame starting late.
 *
 * Settings > Debug > Frame report shares a text summary and starts a new recording. Release builds record nothing.
 * (Ported from 0.20.0 as it was, PORT_PLAN P1; sections in Next: the plateau and the player's background.)
 * Speed plan S0/S1: the test builds (debug and the release-style "fast" build) record frames; the self test and the
 * feedback report carry [summary]. The main-thread message log (a string for every message) is on in debug builds and
 * otherwise only when Settings > Debug turns it on ([PREF_MESSAGES]).
 */
object FrameStats {
    @JvmField var enabled: Boolean = BuildConfig.BUILD_TYPE != "release"
    /** Settings > Debug: the main-thread message log in a build that is not a debug build. */
    const val PREF_MESSAGES = "frame_messages"
    @Volatile var messages = false
        private set

    // ---- sections (main thread only), a ring the frame listener reads back ----
    private const val RING = 8192
    private val secName = arrayOfNulls<String>(RING)
    private val secStart = LongArray(RING)
    private val secDur = LongArray(RING)
    private var secHead = 0
    private val lock = Any()

    // ---- long main-thread messages ----
    private const val MSG_RING = 256
    private val msgName = arrayOfNulls<String>(MSG_RING)
    private val msgEnd = LongArray(MSG_RING)
    private val msgDur = LongArray(MSG_RING)
    private var msgHead = 0
    private const val LONG_MSG_NS = 8_000_000L

    /** (not SystemClock: the player's motion tells the record its movements also where there is no Android, in the plain tests) */
    private fun nowMs() = System.nanoTime() / 1_000_000L

    // ---- totals since the last report (guarded by lock) ----
    private var since = nowMs()
    private var frames = 0
    private var janky = 0
    /** Janky frames while the liked songs were being made ahead (2.0.0 item 9, F6: told apart at once). */
    private var jankyPregen = 0
    private var dropped = 0
    private var deadlineSum = 0L
    private val buckets = longArrayOf(8, 12, 17, 25, 33, 50, 100, Long.MAX_VALUE)
    private val hist = IntArray(buckets.size)
    /** Frame times in half milliseconds (the last slot: 200 ms and over), for the percentiles. */
    private val fine = IntArray(401)
    /** Sums over janky frames: delay, input, animation, layout, draw, sync, issue, swap, gpu, total. */
    private val phase = LongArray(10)
    private val phaseNames = arrayOf("delay", "input", "anim", "layout", "draw", "sync", "issue", "swap", "gpu", "total")
    /** name -> [ns in all frames, calls, max ns, ns in janky frames, janky frames it was in] */
    private val sections = HashMap<String, LongArray>()
    /** what was being drawn in a janky frame (its section names) -> [frames, ns over the deadline] */
    private val scenes = HashMap<String, LongArray>()
    /** long messages -> [count, ns, max ns] */
    private val longMsgs = HashMap<String, LongArray>()
    /**
     * (2.0.0 b68 item 13 K1/K4) Frames per screen that is set with [page]: [frames, late, total ns, UI-thread ns,
     * RenderThread sync + issue ns, GPU ns, (2.0.1 L4 a; 3.15.0) late frames while a hidden web page was at work]. The
     * lyrics page's line in the self test is read from here.
     */
    private val pages = LinkedHashMap<String, LongArray>()
    @Volatile private var pageNow: String? = null
    private class Worst(val total: Long, val text: String)
    private val worst = ArrayList<Worst>()

    // ---- the last frames' parts, for a stretch looked at by itself ([between]; guarded by lock) ----
    private const val LAST = 512
    private val lastAt = LongArray(LAST)
    private val lastParts = arrayOfNulls<LongArray>(LAST)
    private var lastHead = 0

    /**
     * The frames begun from [from] to [to] (System.nanoTime), the oldest first: each delay, input, animation, layout,
     * draw, sync, issue, swap, gpu, total in ns. Empty in release builds. A frame is told a few frames after it is shown.
     */
    @JvmStatic fun between(from: Long, to: Long): List<LongArray> = synchronized(lock) {
        (0 until LAST).map { (lastHead + it) % LAST }.filter { lastParts[it] != null && lastAt[it] in from..to }.map { lastParts[it]!! }
    }

    /** From [at] to when the first frame was done that was still in the main thread's work then or came later, ns; null: none told. */
    internal fun shownAfter(at: Long): Long? = synchronized(lock) {
        (0 until LAST).mapNotNull { i -> lastParts[i]?.takeIf { p -> lastAt[i] + p[0] + p[1] + p[2] + p[3] + p[4] >= at }?.let { p -> lastAt[i] + p[9] - at } }.minOrNull()
    }

    internal fun keep(at: Long, parts: LongArray) = synchronized(lock) { lastAt[lastHead] = at; lastParts[lastHead] = parts; lastHead = (lastHead + 1) % LAST }

    private var handler: Handler? = null
    private var window: Window? = null
    private val listener = Window.OnFrameMetricsAvailableListener { _, m, drop -> onFrame(m, drop) }
    private var refreshHz = 0f

    /** Records the frames of [a]'s window (an activity made again after a fold or rotation takes over). */
    @JvmStatic fun install(a: Activity) {
        if (!enabled || window === a.window || android.os.Build.FINGERPRINT == "robolectric") return
        val h = handler ?: Handler(HandlerThread("frame-stats").also { it.start() }.looper).also { handler = it }
        val log = BuildConfig.DEBUG || a.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE).getBoolean(PREF_MESSAGES, false)
        if (log != messages) { messages = log; if (log) logMessages() else Looper.getMainLooper().setMessageLogging(null) }
        window?.let { w -> try { w.removeOnFrameMetricsAvailableListener(listener) } catch (_: Throwable) {} }
        window = a.window
        // (b68 K1: the lyrics library's own trace points are sections of this record too)
        com.mocharealm.accompanist.lyrics.ui.LyricsHooks.begin = { n -> begin(n) }
        com.mocharealm.accompanist.lyrics.ui.LyricsHooks.end = { n, t -> end(n, t) }
        refreshHz = try { a.display?.refreshRate ?: 0f } catch (_: Throwable) { 0f }
        PhoneHeat.start(a)
        PhoneMemory.start(a, h)
        DrawnBy.start(h)
        Conditions.start(a.applicationContext as? com.oneuibook.siren.next.SirenApp)
        MainStacks.start(refreshHz)
        RenderWatch.start()
        FirstWays.start(a, h)
        SystemJank.start(a.window, h)
        happened("the window came"); MainStacks.watch()
        a.window.addOnFrameMetricsAvailableListener(listener, h)
    }

    @JvmStatic fun uninstall(a: Activity) {
        if (window !== a.window) return
        try { a.window.removeOnFrameMetricsAvailableListener(listener) } catch (_: Throwable) {}
        window = null
    }

    private fun logMessages() {
        var startNs = 0L
        Looper.getMainLooper().setMessageLogging { s ->
            if (s.startsWith(">")) startNs = System.nanoTime()
            else if (startNs != 0L) {
                val now = System.nanoTime()
                val d = now - startNs
                startNs = 0L
                // the frames themselves are measured by FrameMetrics
                if (d >= LONG_MSG_NS && !s.contains("Choreographer\$FrameDisplayEventReceiver")) longMessage(s, now, d)
            }
        }
    }

    /** Starts a named section (a systrace section too); pass the result to [end]. 0 when off. */
    @JvmStatic fun begin(name: String): Long {
        if (!enabled) return 0L
        Trace.beginSection(name)
        return System.nanoTime()
    }

    @JvmStatic fun end(name: String, start: Long) {
        if (start == 0L) return
        val d = System.nanoTime() - start
        Trace.endSection()
        record(name, start, d)
    }

    private fun record(name: String, start: Long, d: Long) {
        if (Looper.myLooper() !== Looper.getMainLooper()) return
        synchronized(lock) {
            val i = secHead
            secName[i] = name
            secStart[i] = start
            secDur[i] = d
            secHead = (i + 1) % RING
            val a = sections.getOrPut(name) { LongArray(5) }
            a[0] += d
            a[1]++
            if (d > a[2]) a[2] = d
        }
    }

    /** A point in time worth seeing in the report (e.g. the player starting to move), shown as a section of 0ms. */
    @JvmStatic fun mark(name: String) {
        if (enabled) { record(name, System.nanoTime(), 0L); happened(name) }
    }

    private fun longMessage(s: String, end: Long, d: Long) {
        val name = normalize(s)
        synchronized(lock) {
            val i = msgHead
            msgName[i] = name
            msgEnd[i] = end
            msgDur[i] = d
            msgHead = (i + 1) % MSG_RING
            val a = longMsgs.getOrPut(name) { LongArray(3) }
            a[0]++
            a[1] += d
            if (d > a[2]) a[2] = d
        }
    }

    /** "<<<<< Finished to Handler (android.os.Handler) {1a2b} com.x.Foo$1@3c4d: 0" -> "(android.os.Handler) com.x.Foo$1: 0" */
    internal fun normalize(s: String): String {
        var t = s.removePrefix("<<<<< Finished to ").removePrefix("Handler ")
        t = t.replace(Regex("\\{[0-9a-f]+\\}"), "").replace(Regex("@[0-9a-f]+"), "")
        return t.replace(Regex("\\s+"), " ").trim().take(140)
    }

    private fun onFrame(m: FrameMetrics, drop: Int) {
        if (m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return
        val total = m.getMetric(FrameMetrics.TOTAL_DURATION)
        val gpu = m.getMetric(FrameMetrics.GPU_DURATION)
        val deadline = m.getMetric(FrameMetrics.DEADLINE).takeIf { it > 0 } ?: 16_666_667L
        val p = longArrayOf(
            m.getMetric(FrameMetrics.UNKNOWN_DELAY_DURATION), m.getMetric(FrameMetrics.INPUT_HANDLING_DURATION),
            m.getMetric(FrameMetrics.ANIMATION_DURATION), m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION),
            m.getMetric(FrameMetrics.DRAW_DURATION), m.getMetric(FrameMetrics.SYNC_DURATION),
            m.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION), m.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION), gpu, total)
        val intended = m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
        val vsync = m.getMetric(FrameMetrics.VSYNC_TIMESTAMP)
        keep(intended, p)
        val number = if (android.os.Build.VERSION.SDK_INT >= 36) m.getMetric(FrameMetrics.FRAME_TIMELINE_VSYNC_ID) else 0L
        // the UI thread's part of this frame, where its sections ran
        val uiEnd = vsync + p[1] + p[2] + p[3] + p[4] + 1_000_000L
        val isJank = total > deadline + 500_000L || gpu > deadline
        val pg = pageNow
        // (2.0.1 b69 L4 a: a hidden web page, which may share the RenderThread. 3.15.0: one at work about now, not one that
        // is only there: the hidden Spotify page is kept up all the time, so it stood by 53 of 53 slow frames in 3.13.0)
        val web = WebPages.working()
        synchronized(lock) {
            // (the lyrics way's diagnosis is told by itself: nothing of it in the record's own numbers)
            if (trial != null) { countMoves(vsync, p, web.isNotEmpty(), isJank, number); return }
            val inFrame by lazy(LazyThreadSafetyMode.NONE) { sectionsIn(intended, uiEnd) }
            if (pg != null) {
                val a = pages.getOrPut(pg) { LongArray(7) }
                a[0]++; if (isJank) a[1]++; if (isJank && web.isNotEmpty()) a[6]++
                a[2] += total; a[3] += p[1] + p[2] + p[3] + p[4]; a[4] += p[5] + p[6]; a[5] += gpu
            }
            frames++
            countAfterSeek(intended, total, isJank)
            CoverMirror.frame(vsync, gpu, isJank, moves.any { vsync in it.from..it.to })
            countMoves(vsync, p, web.isNotEmpty(), isJank, number) { told(total, deadline, p, inFrame) }
            dropped += drop
            deadlineSum += deadline
            val totalMs = total / 1_000_000L
            for (b in buckets.indices) if (totalMs < buckets[b]) { hist[b]++; break }
            fine[(total / 500_000L).toInt().coerceIn(0, fine.size - 1)]++
            if (!isJank) return
            janky++
            if (com.oneuibook.siren.next.pregen.Pregen.running) jankyPregen++
            for (k in p.indices) phase[k] += p[k]
            for ((name, d) in inFrame) {
                val a = sections.getOrPut(name) { LongArray(5) }
                a[3] += d
                a[4]++
            }
            val scene = if (inFrame.isEmpty()) "(no section)" else inFrame.keys.sorted().joinToString("+")
            val sc = scenes.getOrPut(scene) { LongArray(2) }
            sc[0]++
            sc[1] += total - deadline
            // long messages that held the main thread just before this frame
            val msgs = StringBuilder()
            var j = (msgHead - 1 + MSG_RING) % MSG_RING
            for (q in 0 until MSG_RING) {
                val name = msgName[j] ?: break
                if (msgEnd[j] < intended - 50_000_000L) break
                if (msgEnd[j] <= vsync + 1_000_000L) msgs.append(" | msg ").append(ms(msgDur[j])).append(' ').append(name.take(70))
                j = (j - 1 + MSG_RING) % MSG_RING
            }
            if (worst.size < 15 || total > worst.last().total) {
                val sb = StringBuilder(told(total, deadline, p, inFrame)).append(msgs)
                if (com.oneuibook.siren.next.pregen.Pregen.running) sb.append(" | pregen running")
                if (web.isNotEmpty()) sb.append(" | web at work: ").append(web)
                worst.add(Worst(total, sb.toString()))
                worst.sortByDescending { it.total }
                while (worst.size > 15) worst.removeAt(worst.size - 1)
            }
        }
    }

    /** The sections of the frame meant for [intended] whose UI thread's part was over by [uiEnd], newest first: ns by name. Under [lock]. */
    private fun sectionsIn(intended: Long, uiEnd: Long): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        var n = 0
        var i = (secHead - 1 + RING) % RING
        while (n < RING) {
            val name = secName[i] ?: break
            val s = secStart[i]
            if (s + secDur[i] < intended - 2_000_000L) break
            if (s <= uiEnd) out[name] = (out[name] ?: 0L) + secDur[i]
            i = (i - 1 + RING) % RING
            n++
        }
        return out
    }

    /** "48.0ms/27.0 delay=20.1 draw=3.2 [page.compose 12.3]": a frame's time and what it had, its parts from half a ms on, its sections. */
    private fun told(total: Long, deadline: Long, p: LongArray, sections: Map<String, Long>): String {
        val sb = StringBuilder()
        sb.append(ms(total)).append("ms/").append(ms(deadline))
        for (k in 0 until 9) if (p[k] >= 500_000L) sb.append(' ').append(phaseNames[k]).append('=').append(ms(p[k]))
        for ((name, d) in sections) sb.append(" [").append(name).append(' ').append(ms(d)).append(']')
        return sb.toString()
    }

    /**
     * The screen the next frames belong to (b68 K1), e.g. "lyrics page"; null: none of them. A lyrics probe switched
     * on in Settings > Debug is part of the name, so one record compares the two.
     */
    @JvmStatic fun page(name: String?) {
        if (!enabled) return
        pageBase = name
        if (trial != null) return
        val p = com.mocharealm.accompanist.lyrics.ui.LyricsHooks.probe
        val now = name?.let { without(if (p == 0) it else "$it (${probeName(p)} off)") }
        if (now != null && now != pageNow) happened("\"$now\" came")
        pageNow = now
    }

    /** [name] as it is now, with what is left out for a measurement (look/Without): "lyrics open, without mirror". */
    private fun without(name: String): String =
        com.oneuibook.siren.next.look.Without.names().let { if (it.isEmpty()) name else "$name, without $it" }

    /** What lay behind the pages as the record was read (Settings > 바탕): two records are compared by it. */
    @JvmStatic fun groundLine(): String = com.oneuibook.siren.next.settings.Ground.run { "behind the pages: ${now.key}, $strength %\n" }

    /** "left out now: mirror, blur". */
    @JvmStatic fun withoutLine(): String = "left out now: " + com.oneuibook.siren.next.look.Without.names().ifEmpty { "nothing" }

    /** The screen [page] named last, without the probe. */
    @Volatile private var pageBase: String? = null

    /** The screen shown now as [page] named it (no probe in it), e.g. "lyrics page"; null: none named. */
    @JvmStatic fun pageBaseName(): String? = pageBase

    /** (2.0.1 b69 T1/L4) The lyrics probe changed while a screen is shown: its next frames go under the new name. */
    @JvmStatic fun probeChanged() = page(pageBase)

    /** What [page] set last, with the probe (tests). */
    internal fun pageName(): String? = pageNow

    @JvmStatic fun probeName(p: Int): String = when (p) {
        com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_NO_FADE -> "fade layer"
        com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_NO_CAPTION_FILL -> "caption fill"
        com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_CAPTION_FROZEN -> "caption clock"
        com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_NO_LINE_LAYERS -> "line layers"
        com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_NO_GLOW -> "glow"
        com.mocharealm.accompanist.lyrics.ui.LyricsHooks.PROBE_WEB_HOLD -> "new web pages"
        else -> "none"
    }

    /** One line per screen set with [page]: "lyrics page: 812 frames, mean 9.1 ms (ui 3.2, render 1.1, gpu 6.0), late 3.1 %". */
    @JvmStatic fun pageLines(): String = synchronized(lock) {
        val sb = StringBuilder()
        for ((name, a) in pages) {
            if (a[0] == 0L) continue
            sb.append(name).append(": ").append(a[0]).append(" frames, mean ").append(ms(a[2] / a[0]))
                .append(" ms (ui ").append(ms(a[3] / a[0])).append(", render ").append(ms(a[4] / a[0])).append(", gpu ").append(ms(a[5] / a[0]))
                .append(String.format(Locale.US, "), late %.1f %%", 100.0 * a[1] / a[0]))
            if (a[6] > 0) sb.append(", late with a hidden web page at work ").append(a[6])
            sb.append('\n')
        }
        sb.toString()
    }

    /**
     * 2.0.1 b69 item 2 L4 (a): what the lyrics library drew since the last report: caption rows drawn and those that read
     * the clock (drawn again every frame), line layers on screen now, lines rasterized and their pages' size. [reset]
     * starts the counts over.
     */
    @JvmStatic fun lyricsLine(reset: Boolean = false): String {
        val h = com.mocharealm.accompanist.lyrics.ui.LyricsHooks
        val s = String.format(Locale.US, "lyrics drawing: captions drawn %d (reading the clock %d), line layers now %d, lines rasterized %d (%.1f MB)",
            h.captionDraws, h.captionClockReads, h.lineLayers, h.rasterized.get(), h.rasterBytes.get() / 1e6)
        if (reset) {
            h.captionDraws = 0; h.captionClockReads = 0; h.rasterized.set(0); h.rasterBytes.set(0); h.evictedUnused.set(0)
            com.oneuibook.siren.next.look.Stage.pouredMade.set(0); com.oneuibook.siren.next.look.Stage.pouredHere.set(0)
            com.oneuibook.siren.next.look.Stage.pouredLate.set(0); com.oneuibook.siren.next.look.Stage.pouredBare.set(0)
            com.oneuibook.siren.next.look.Stage.pouredHit.set(0); com.oneuibook.siren.next.look.Softs.reset()
            rasterSince = nowMs()
            synchronized(lock) { seeks = 0; seekFrames = 0; seekLate = 0; seekOver50 = 0; seekWorst = 0L }
        }
        return s
    }

    /**
     * 2.0.3 R4: lines rasterized a second and those evicted before they were drawn (since the last reset), and the frames
     * in the second after each lyrics seek.
     */
    @JvmStatic fun rasterLine(): String {
        val h = com.mocharealm.accompanist.lyrics.ui.LyricsHooks
        val secs = ((nowMs() - rasterSince) / 1000.0).coerceAtLeast(1.0)
        return String.format(Locale.US, "lyrics rasters: %.2f lines / s, evicted before drawn %d; poured backgrounds blurred %d, %d of them while drawing; drawn with their page %d, before it was there %d on a neighbour's, %d on none; the cover's other small blurs %d, while drawing: %d of the turned cover, %d round it, %d of the ground\n",
            h.rasterized.get() / secs, h.evictedUnused.get(), com.oneuibook.siren.next.look.Stage.pouredMade.get(), com.oneuibook.siren.next.look.Stage.pouredHere.get(),
            com.oneuibook.siren.next.look.Stage.pouredHit.get(), com.oneuibook.siren.next.look.Stage.pouredLate.get(), com.oneuibook.siren.next.look.Stage.pouredBare.get(),
            com.oneuibook.siren.next.look.Softs.made.get(), com.oneuibook.siren.next.look.Softs.bedHere.get(), com.oneuibook.siren.next.look.Softs.spillHere.get(), com.oneuibook.siren.next.look.Softs.groundHere.get()) + seekLine()
    }

    // ---- (2.0.3 R4, user "가사 끌어내려서 타임스탬프 이동 직후 버벅임") the frames in the second after a lyrics seek ----
    @Volatile private var rasterSince = nowMs()
    /** System.nanoTime of the last seek from a lyric line (0: none yet). */
    @Volatile private var seekAt = 0L
    private var seeks = 0
    private var seekFrames = 0
    private var seekLate = 0
    private var seekOver50 = 0
    private var seekWorst = 0L
    private const val AFTER_SEEK_NS = 1_000_000_000L

    /** A picture of a moving cover came on the open player, its mirror following it ([follows]) or standing still ([CoverMirror]). Main thread. */
    @JvmStatic fun coverPicture(follows: Boolean) { if (enabled && trial == null) CoverMirror.picture(follows) }

    /** A lyric line was tapped to seek: the frames of the next second are counted apart. */
    @JvmStatic fun seeked() {
        seekAt = System.nanoTime()
        synchronized(lock) { seeks++ }
    }

    /** Counts a frame that began [intended] (System.nanoTime) and took [total] ns, if it is within a second of a seek. Under [lock]. */
    internal fun countAfterSeek(intended: Long, total: Long, late: Boolean) {
        val at = seekAt
        if (at == 0L || intended < at || intended - at > AFTER_SEEK_NS) return
        seekFrames++
        if (late) seekLate++
        if (total > 50_000_000L) seekOver50++
        if (total > seekWorst) seekWorst = total
    }

    /** "after lyrics seeks: 3 seeks, 180 frames in the second after, late 4, over 50 ms 0, worst 31.2 ms" (target: none over 50 ms). */
    @JvmStatic fun seekLine(): String = synchronized(lock) {
        if (seeks == 0) "after lyrics seeks: none" else String.format(Locale.US,
            "after lyrics seeks: %d seeks, %d frames in the second after, late %d, over 50 ms %d, worst %s ms",
            seeks, seekFrames, seekLate, seekOver50, ms(seekWorst))
    }

    // ---- (3.15.0, docs/CIDER_MOTION_PLAN.md §7 step 4) the player's movements, each kind by itself (under [lock]) ----

    /** What the movements of one name came to. */
    private class MoveSum {
        var times = 0; var frames = 0; var missed = 0; var most = 0
        /** The frames' parts, as [between] tells them: ns in all. */
        val parts = LongArray(10)
        val gpu = Spread()
        var worst = 0L; var issued = 0L; var pictures = 0L; var blurs = 0; var web = 0
        /** The frames over [LONG_NS], by what most of each went into (docs/STUTTER_ROUND3_PLAN.md U0). */
        val long = LinkedHashMap<String, Int>()
        /** Where the most refreshes in a row were missed, and the frames about them (docs/PLAYER_STUTTER_PLAN.md T0). */
        var gap = ""
        /** The frames after them: those late as the whole record counts them, those over two refreshes, the longest and what was in it. */
        var after = 0; var afterLate = 0; var afterSlow = 0; var afterWorst = 0L; var afterIs = ""
        /** From the tap to the way's start, ms; how far on its way it was in its first picture after the start, %. */
        val waits = ArrayList<Int>(); val firsts = ArrayList<Int>()
        /** The times that wait went on for as long as it may. */
        var limits = 0
        /** The times a browse page was composed from the tap to the way's end, and the pages new among them. */
        var pages = 0; var made = 0
        /** The screen's own values worked out in them ([com.oneuibook.siren.next.ui.Lives]), and the times the whole player was composed. */
        var values = 0L; var player = 0
        /** What each had before it ([moveNoted]), the last [NOTES]. */
        val notes = ArrayDeque<String>()
        /** What each left to be done after it ([moveLeft]). */
        val left = ArrayDeque<String>()
        /** docs/STUTTER_ROUND5_PLAN.md W0: what the RenderThread did in them, whose fault Android says a late frame was, and the lyric lines' layers as each began and ended. */
        val render = RenderWatch.Sum(); val system = SystemJank.Sum(); val layers = ArrayDeque<Pair<Int, Int>>()
    }

    /** The GPU's times of frames, in quarters of a ms (the last: 100 ms and over); what Android did not tell (0 or less) is not among them. */
    internal class Spread {
        private val of = IntArray(401)
        var n = 0
            private set
        private var most = 0L
        fun add(ns: Long) { if (ns > 0L) { n++; of[(ns / 250_000L).coerceAtMost(400L).toInt()]++; if (ns > most) most = ns } }
        fun clear() { of.fill(0); n = 0; most = 0L }
        /** The time [q] (0..1) of them are within, ms. */
        fun at(q: Double): Double { val want = Math.ceil(q * n).toInt(); var k = 0; for (i in of.indices) { k += of[i]; if (k >= want) return minOf((i + 1) * 0.25, most / 1e6) }; return most / 1e6 }
        /** "p50 3.0, p90 4.3, p99 6.0, longest 8.1". */
        override fun toString() = if (n == 0) "not told" else String.format(Locale.US, "p50 %.1f, p90 %.1f, p99 %.1f, longest %.1f", at(0.5), at(0.9), at(0.99), most / 1e6)
    }

    /** One movement, from [from] to [to] (System.nanoTime), a frame due [every] ns; [last]: its newest frame's. */
    private class Move(val name: String, val from: Long, val every: Long, val sum: MoveSum) {
        var to = Long.MAX_VALUE
        var last = from
        var pictures = 0L; var blurs = 0; var pages = 0; var made = 0; var values = 0L; var player = 0
        /** When the next thing was asked for once this was over: what comes from then on is not after this any more. */
        var cut = Long.MAX_VALUE
        /** Its clock runs from the frame of [start], and [way] is how far on it is so many ns later; null: a finger's has none. */
        var start = 0L; var way: ((Long) -> Float)? = null
        /** It was started from rest and has not been seen on its way yet. */
        var unseen = false
        /** The lyric lines' layers there were as it began. */
        val layers = com.mocharealm.accompanist.lyrics.ui.LyricsHooks.lineLayers

        fun share(at: Long): Int? = way?.let { Math.round(it((at - start).coerceAtLeast(0L)).coerceIn(0f, 1f) * 100f) }
        /** Where it stood from [a] to [b]: "at 3 to 41 % of its way"; a finger's: "120 to 196 ms from its start". */
        fun where(a: Long, b: Long): String =
            if (way == null) "${(a - from) / 1_000_000L} to ${(b - from) / 1_000_000L} ms from its start"
            else if (b <= start) "before its way" else "at ${share(a)} to ${share(b)} % of its way"
    }

    private val moveSums = LinkedHashMap<String, MoveSum>()
    /**
     * docs/STUTTER_ROUND5_PLAN.md W5: the condition the lyrics way's diagnosis ([WayTrial]) measures now; its movements and frames go to
     * [trials] under this name and nowhere else. null: none runs.
     */
    @Volatile internal var trial: String? = null
    private val trials = LinkedHashMap<String, LinkedHashMap<String, MoveSum>>()
    /** The newest last. */
    private val moves = ArrayDeque<Move>()
    private const val MOVES_KEPT = 32
    /** The last two frames, the newer first: the work in each, and what the report says of it. */
    private val had = arrayOfNulls<Pair<Long, () -> String>>(2)
    /** Looked at this long after a movement: what it put off, or left behind. */
    private const val AFTER_MOVE_NS = 500_000_000L
    /** A frame longer than this is one of the long ones, each counted by its kind. */
    private const val LONG_NS = 50_000_000L
    private const val NOTES = 12
    /** What a frame can come after besides a movement, the newest last: what, and when. */
    private val things = ArrayDeque<Pair<String, Long>>()
    private const val THINGS = 16
    /** The longest frames over [LONG_NS] in no movement, with what each came after. */
    private val loose = ArrayList<Worst>()
    private const val LOOSE = 10
    /** A finger's movement goes on this long past its last step. */
    private const val FINGER_NS = 100_000_000L

    /** The player starts to move ("lyrics open"; never anything of the song or the user). For [moveEnded]; 0 when off. Main thread. */
    @JvmStatic fun moveBegan(name: String): Long {
        if (!enabled) return 0L
        if (trial != null) return began(name, System.nanoTime())
        val said = without(name)
        LyricsProbe.moved(said)
        MainStacks.watch()
        return began(said, System.nanoTime())
    }

    /**
     * The user has just asked for something that will move: the tap, the finger's first step (main thread). What the last
     * movement left behind ends here; from here on it is this one being made ready (docs/STUTTER_ROUND4_PLAN.md V0-2).
     */
    @JvmStatic fun moveAsked() { if (enabled) { asked(System.nanoTime()); if (trial == null) MainStacks.watch() } }

    internal fun asked(at: Long) = synchronized(lock) { for (m in moves) if (m.to <= at && m.cut == Long.MAX_VALUE) m.cut = at }

    /** What the movement [id] had before it, in a few words ("stood 812 ms, by tap, pages kept"). */
    @JvmStatic fun moveNoted(id: Long, note: String) {
        if (id != 0L) synchronized(lock) { moves.lastOrNull { it.from == id }?.sum?.notes?.let { it.addLast(note); while (it.size > NOTES) it.removeFirst() } }
    }

    /** What the last movement called [name] left to be done after it, in a few words ("12 page effects started, the last 640 ms after it"). */
    @JvmStatic fun moveLeft(name: String, note: String) {
        if (enabled) synchronized(lock) { moves.lastOrNull { it.name.startsWith(name) }?.sum?.left?.let { it.addLast(note); while (it.size > NOTES) it.removeFirst() } }
    }

    internal fun happened(what: String, at: Long = System.nanoTime()) = synchronized(lock) { things.addLast(what to at); while (things.size > THINGS) things.removeFirst(); Unit }

    /** Where [from] to [to] lies: the kind of movement it is told under, and "at 96 to 100 % of its way: player close" or "212 ms after player close". */
    internal fun placeOf(from: Long, to: Long): Pair<String, String> = synchronized(lock) {
        moves.lastOrNull { it.from <= to && it.to >= from }?.let { return it.name to "in ${it.name}, ${it.where(maxOf(from, it.from), to)}" }
        afterWhat(from)?.let { (what, at) -> "after $what" to "${(from - at) / 1_000_000L} ms after $what" } ?: ("" to "after nothing known")
    }

    /** What was over, or happened, last before [at], and when. Under [lock]. */
    private fun afterWhat(at: Long): Pair<String, Long>? =
        (moves.filter { it.to <= at }.map { it.name to it.to } + things.filter { it.second <= at }).maxByOrNull { it.second }

    /** The movements the RenderThread is looked at closely in: the lyrics', whose drawing is the unsolved one, and the window's own. */
    private fun close(name: String) = name.startsWith("lyrics") || ofWindow(name)
    private fun ofWindow(name: String) = name.startsWith("window ")
    /** So long after the window's the RenderThread is still looked at: its longest frames came up to 1.4 s after them (2027-01-02). */
    private const val WINDOW_TAIL_NS = 1_600_000_000L

    /**
     * Something beside the player's own movements that has frames of its own: a song's change, a menu or a sheet coming up. Its line
     * is as theirs; while one of them goes on the threads stay looked at for that one, and the diagnosis ([trial]) counts none of it.
     */
    @JvmStatic fun besideBegan(name: String): Long = if (!enabled || trial != null) 0L else began(without(name), System.nanoTime(), beside = true)

    /** What began at [id] turns out to be [name]: it is that from its beginning on, and nothing stays under the name it had. */
    internal fun movedAs(id: Long, name: String): Long = synchronized(lock) {
        val m = moves.lastOrNull { it.from == id && it.to == Long.MAX_VALUE } ?: return id
        moves.remove(m)
        if (--m.sum.times == 0) moveSums.entries.removeAll { it.value === m.sum }
        began(without(name), id, beside = true)
    }

    internal fun began(name: String, at: Long, beside: Boolean = false): Long {
        val hz = try { window?.decorView?.display?.refreshRate ?: refreshHz } catch (_: Throwable) { refreshHz }
        synchronized(lock) {
            val alone = moves.none { it.to > at }
            asked(at)
            val sum = (trial?.let { trials.getOrPut(it) { LinkedHashMap() } } ?: moveSums).getOrPut(name) { MoveSum() }
            sum.times++
            moves.addLast(Move(name, at, (1e9 / (if (hz > 1f) hz else 60f)).toLong(), sum).also { counted(it) })
            while (moves.size > MOVES_KEPT) moves.removeFirst()
            if (!beside || alone) RenderWatch.began(sum.render, close(name), if (ofWindow(name)) WINDOW_TAIL_NS else 0L)
        }
        return at
    }

    /** The movement that began at [id] is over. */
    @JvmStatic fun moveEnded(id: Long) { if (id != 0L) { ended(id, System.nanoTime()); if (trial == null) MainStacks.watch() } }

    internal fun ended(id: Long, at: Long) {
        synchronized(lock) {
            val m = moves.lastOrNull { it.from == id && it.to == Long.MAX_VALUE } ?: return
            m.to = at
            counted(m)
            over(m)
            if (m.name.startsWith("player open")) FirstWays.opened(id, at, seen = trial == null)
        }
        // (the diagnosis asks for itself, at its own rests)
        if (trial == null) PhoneMemory.rested { synchronized(lock) { moves.any { it.to > System.nanoTime() } } }
    }

    /** [m] ends at its [Move.to]. Under [lock]. */
    private fun over(m: Move) {
        RenderWatch.ends(m.sum.render, m.to)
        if (!m.name.startsWith("lyrics") || trial != null) return
        Conditions.noted()
        m.sum.layers.let { it.addLast(m.layers to com.mocharealm.accompanist.lyrics.ui.LyricsHooks.lineLayers); while (it.size > NOTES) it.removeFirst() }
    }

    /** A finger moves the player on ([what]: "player by finger"); it is over when its next step does not come. */
    @JvmStatic fun moveTouched(what: String) {
        if (!enabled) return
        val now = System.nanoTime()
        val name = without(what)
        MainStacks.watch()
        synchronized(lock) {
            val m = moves.lastOrNull { it.name == name && now <= it.to }
            if (m != null) { m.to = now + FINGER_NS; counted(m); RenderWatch.ends(m.sum.render, m.to); return }
        }
        LyricsProbe.moved(name)
        val id = began(name, now)
        synchronized(lock) { moves.lastOrNull { it.from == id }?.let { it.to = now + FINGER_NS; RenderWatch.ends(it.sum.render, it.to) } }
    }

    /** The line pictures and blurs made since [m] was last looked at go to its sum. */
    private fun counted(m: Move) {
        val pictures = com.mocharealm.accompanist.lyrics.ui.LyricsHooks.rasterized.get().toLong()
        val blurs = com.oneuibook.siren.next.look.Stage.pouredHere.get() + com.oneuibook.siren.next.look.Softs.here
        val pages = com.oneuibook.siren.next.browse.Composed.pages
        val made = com.oneuibook.siren.next.browse.Composed.made
        val values = com.oneuibook.siren.next.ui.Lives.worked
        val player = com.oneuibook.siren.next.browse.Composed.player
        if (m.last != m.from || m.to != Long.MAX_VALUE) {
            m.sum.pictures += (pictures - m.pictures).coerceAtLeast(0L); m.sum.blurs += (blurs - m.blurs).coerceAtLeast(0)
            m.sum.pages += (pages - m.pages).coerceAtLeast(0); m.sum.made += (made - m.made).coerceAtLeast(0)
            m.sum.values += (values - m.values).coerceAtLeast(0L); m.sum.player += (player - m.player).coerceAtLeast(0)
        }
        m.pictures = pictures; m.blurs = blurs; m.pages = pages; m.made = made; m.values = values; m.player = player
    }

    /**
     * The clock of the movement [id] (as [moveBegan] gave it) runs from the frame of [start]; [way]: how far on its way it is
     * (0..1) so many ns later. [waited]: the ns from the tap that asked for it, where it starts from rest; [pages], [made]: a
     * browse page's, the pages composed and those new when it was asked for ([com.oneuibook.siren.next.browse.Composed]);
     * [limit]: how long it waits at the most.
     */
    @JvmStatic fun moveStarted(id: Long, start: Long, waited: Long? = null, pages: Int = -1, made: Int = -1, limit: Long = Long.MAX_VALUE, way: (Long) -> Float) {
        if (id != 0L) synchronized(lock) {
            val m = moves.lastOrNull { it.from == id } ?: return
            m.start = start; m.way = way
            if (waited != null) { m.sum.waits += (waited / 1_000_000L).toInt(); if (waited >= limit) m.sum.limits++; m.unseen = true }
            if (pages >= 0) { m.pages = pages; m.made = made }
        }
    }

    /**
     * A frame of vsync [vsync] with its parts [p] (as [between] tells them), a hidden page at work or not, [late] past its
     * deadline or not, [told] what the report says of it. It is a movement's where its main thread's work was still going on
     * as that began, up to the last vsync in it. A refresh with no frame of the app between two of a movement's own is one it
     * missed. One in no movement comes after the one that ended last, if that is not long ago. [number]: Android's own of it,
     * by which it says whose fault it was if it came late ([SystemJank]). Under [lock].
     */
    internal fun countMoves(vsync: Long, p: LongArray, web: Boolean, late: Boolean = false, number: Long = 0L, told: () -> String = { "" }) = synchronized(lock) {
        val main = p[1] + p[2] + p[3] + p[4]
        var within = false
        if (number != 0L) SystemJank.frame(number, moves.filter { vsync <= it.to && vsync + main >= it.from }.map { it.sum.system })
        for (m in moves) if (vsync <= m.to && vsync + main >= m.from) {
            within = true
            val s = m.sum
            val gap = ((vsync - m.last + m.every / 2) / m.every).toInt() - 1
            if (gap > 0) {
                s.missed += gap
                if (gap > s.most) {
                    s.most = gap
                    // (the one that ended it has waited; who held it up is among those before it)
                    s.gap = m.where(m.last, vsync) + ", ended by " + told() + (had.filterNotNull().maxByOrNull { it.first }?.let { ", after " + it.second() } ?: "")
                }
            }
            if (m.unseen && vsync > m.start) { m.unseen = false; m.share(vsync)?.let { s.firsts += it } }
            if (vsync > m.last) m.last = vsync
            s.frames++
            for (k in p.indices) s.parts[k] += p[k]
            s.gpu.add(p[8])
            if (p[9] > s.worst) s.worst = p[9]
            if (p[6] > s.issued) s.issued = p[6]
            if (p[9] > LONG_NS) s.long.merge(kind(p), 1, Int::plus)
            if (web) s.web++
        }
        had[1] = had[0]; had[0] = main + p[5] + p[6] + p[7] to told
        if (within) return@synchronized
        if (p[9] > LONG_NS && trial == null) {
            loose += Worst(p[9], told() + renderIn(vsync, p) + (afterWhat(vsync)?.let { (what, at) -> ", ${(vsync - at) / 1_000_000L} ms after $what" } ?: ""))
            loose.sortByDescending { it.total }
            while (loose.size > LOOSE) loose.removeAt(loose.size - 1)
        }
        val m = moves.filter { it.to < vsync }.maxByOrNull { it.to } ?: return@synchronized
        if (vsync - m.to > AFTER_MOVE_NS || vsync >= m.cut) return@synchronized
        val s = m.sum
        s.after++
        if (late) s.afterLate++
        if (p[9] > 2 * m.every) s.afterSlow++
        if (p[9] > s.afterWorst) { s.afterWorst = p[9]; s.afterIs = told() }
    }

    /** ", RenderThread: futex 80 %, running 20 % (30 looks)": where it was while the frame of [vsync] was its to draw (sync, issue and swap); "" where nobody looked. */
    private fun renderIn(vsync: Long, p: LongArray): String {
        val from = vsync + p[0] + p[1] + p[2] + p[3] + p[4]
        return if (p[5] + p[6] + p[7] < LONG_NS / 2) "" else RenderWatch.during(from, from + p[5] + p[6] + p[7])?.let { ", RenderThread: $it" } ?: ""
    }

    /** What most of a frame went into, of its parts [p] (as [between] tells them); an input is part of what it moves. */
    private fun kind(p: LongArray): String =
        listOf("delay" to p[0], "anim" to p[1] + p[2], "draw" to p[3] + p[4], "sync" to p[5], "issue" to p[6], "swap/gpu" to maxOf(p[7], p[8])).maxBy { it.second }.first

    /**
     * A line for each kind of movement: "lyrics open x5: 214 frames, missed 31 (12.7 %), 3 in a row | avg wait 2.1, main
     * 6.3 (input 0.1, anim 2.0, layout 1.9, draw 2.3), render 7.0, gpu 3.1, worst 58.2 ms, over 50 ms 1 (issue 1) | tap to start median 9, worst
     * 14 ms, at the limit 0, first shown at median 2, worst 4 %, pages made 0, again 1 | line pictures 9, blurs 0 | web at work in 4 | 0.5 s after:
     * 40 frames, late 2, over 2 refreshes 9, longest 31.0ms/27.0 layout=24.1 [page.rows 22.9]". Where refreshes were missed,
     * a second one: "3 in a row at 0 to 12 % of its way, ended by 48.0ms/27.0 delay=20.1, after 61.3ms/27.0 issue=44.0".
     */
    @JvmStatic fun movesLine(): String = synchronized(lock) {
        if (moveSums.isEmpty()) return StringBuilder("movements: none\n").also(::looseLines).toString()
        val sb = StringBuilder("movements (missed: refreshes without a frame; late: past the deadline):\n")
        for ((name, s) in moveSums) {
            fun avg(vararg k: Int) = ms(k.sumOf { s.parts[it] } / s.frames)
            sb.append("  ").append(name).append(" x").append(s.times).append(": ").append(s.frames).append(" frames, missed ").append(s.missed)
            if (s.frames > 0) {
                sb.append(String.format(Locale.US, " (%.1f %%)", 100.0 * s.missed / (s.missed + s.frames))).append(", ").append(s.most).append(" in a row | avg wait ")
                    .append(avg(0)).append(", main ").append(avg(1, 2, 3, 4))
                    .append(" (input ").append(avg(1)).append(", anim ").append(avg(2)).append(", layout ").append(avg(3)).append(", draw ").append(avg(4))
                    .append("), render ").append(avg(5, 6)).append(", gpu ").append(avg(8)).append(", worst ").append(ms(s.worst)).append(" ms, over 50 ms ").append(s.long.values.sum())
                if (s.long.isNotEmpty()) sb.append(s.long.entries.sortedByDescending { it.value }.joinToString(prefix = " (", postfix = ")") { "${it.key} ${it.value}" })
            }
            if (s.waits.isNotEmpty()) sb.append(" | tap to start ").append(midAndMost(s.waits, "ms")).append(", at the limit ").append(s.limits).append(", first shown at ").append(midAndMost(s.firsts, "%"))
                .append(", pages made ").append(s.made).append(", again ").append((s.pages - s.made).coerceAtLeast(0))
            if (s.values > 0 && s.frames > 0) sb.append(" | values worked out ").append(s.values / s.frames).append(" a frame, player composed ").append(s.player)
            sb.append(" | line pictures ").append(s.pictures).append(", blurs ").append(s.blurs).append(" | web at work in ").append(s.web)
                .append(" | 0.5 s after: ").append(s.after).append(" frames")
            if (s.after > 0) sb.append(", late ").append(s.afterLate).append(", over 2 refreshes ").append(s.afterSlow).append(", longest ").append(s.afterIs)
            sb.append('\n')
            if (s.most > 0) sb.append("    ").append(s.most).append(" in a row ").append(s.gap).append('\n')
            if (s.gpu.n > 0) sb.append("    gpu ms: ").append(s.gpu).append('\n')
            sb.append(RenderWatch.lines(s.render))
            SystemJank.line(s.system).let { if (it.isNotEmpty()) sb.append("    the system says of late frames: ").append(it).append('\n') }
            if (s.layers.any { it.first + it.second > 0 }) sb.append("    lyric lines' layers, from and to: ").append(s.layers.joinToString { "${it.first} → ${it.second}" }).append('\n')
            if (s.notes.isNotEmpty()) sb.append("    before it: ").append(s.notes.joinToString(" | ")).append('\n')
            if (s.left.isNotEmpty()) sb.append("    after it: ").append(s.left.joinToString(" | ")).append('\n')
        }
        looseLines(sb)
        sb.toString()
    }

    /**
     * What the diagnosis measured under [condition]: "lyrics open x2: missed 12.0 % of 98, main 3.1, render 5.1, gpu 2.2 ms, worst
     * issue 22.0, frame 31.4; lyrics close x2: … | RenderThread …"; null: nothing of it.
     */
    internal fun trialLine(condition: String): String? = synchronized(lock) {
        val ways = trials[condition] ?: return null
        val each = ways.entries.joinToString("; ") { (name, s) ->
            "$name x${s.times}: " + if (s.frames == 0) "no frames" else {
                fun avg(vararg k: Int) = ms(k.sumOf { s.parts[it] } / s.frames)
                String.format(Locale.US, "missed %.1f %% of %d", 100.0 * s.missed / (s.missed + s.frames), s.missed + s.frames) +
                    ", main ${avg(1, 2, 3, 4)}, render ${avg(5, 6)}, gpu ${avg(8)} (${s.gpu}) ms, worst issue ${ms(s.issued)}, frame ${ms(s.worst)}"
            }
        }
        val of = SystemJank.line(SystemJank.joined(ways.values.map { it.system }))
        each + " | RenderThread " + RenderWatch.joined(ways.values.map { it.render }).let { RenderWatch.shares(it) + RenderWatch.others(it) } + if (of.isEmpty()) "" else " | the system says: $of"
    }

    /** What [condition]'s ways came to: refreshes missed, %, and the RenderThread's ms a frame; null: no frame of it. */
    internal fun trialSums(condition: String): Pair<Float, Float>? = synchronized(lock) {
        val all = trials[condition]?.values ?: return null
        val frames = all.sumOf { it.frames }; val missed = all.sumOf { it.missed }
        if (frames == 0) null else 100f * missed / (missed + frames) to all.sumOf { it.parts[5] + it.parts[6] } / 1e6f / frames
    }

    internal fun trialsGone() = synchronized(lock) { trials.clear() }

    /** "over 50 ms in no movement:", each with what it came after (docs/STUTTER_ROUND4_PLAN.md V0-7). */
    private fun looseLines(sb: StringBuilder) {
        if (loose.isEmpty()) return
        sb.append("over ").append(LONG_NS / 1_000_000L).append(" ms in no movement:\n")
        for (w in loose) sb.append("  ").append(w.text).append('\n')
    }

    /** "median 96, worst 173 ms". */
    private fun midAndMost(l: List<Int>, unit: String): String = if (l.isEmpty()) "-" else "median ${l.sorted()[(l.size - 1) / 2]}, worst ${l.max()} $unit"

    private fun ms(ns: Long): String = String.format(Locale.US, "%.1f", ns / 1e6)

    /** The frame time [q] (0..1) of the frames recorded, in ms; 0 with none. */
    private fun pct(q: Double): Double {
        if (frames == 0) return 0.0
        val want = Math.ceil(q * frames).toLong().coerceAtLeast(1)
        var n = 0L
        for (i in fine.indices) { n += fine[i]; if (n >= want) return (i + 1) * 0.5 }
        return 200.0
    }

    /** Settings > Debug switched the message log ([PREF_MESSAGES]); takes effect at once. */
    @JvmStatic fun setMessages(c: android.content.Context, on: Boolean) {
        c.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE).edit().putBoolean(PREF_MESSAGES, on).apply()
        if (handler == null || on == messages || BuildConfig.DEBUG) return
        messages = on
        if (on) logMessages() else Looper.getMainLooper().setMessageLogging(null)
    }

    /** One line for the self test's list and the feedback report: slow frames and the frame times. */
    @JvmStatic fun shortLine(): String = synchronized(lock) {
        if (frames == 0) return "no frames recorded" + if (!enabled) " (release build)" else ""
        String.format(Locale.US, "slow frames %.1f%% of %d, frame ms p50 %.1f / p90 %.1f / p95 %.1f / p99 %.1f (%.0f Hz)",
            100f * janky / frames, frames, pct(0.5), pct(0.9), pct(0.95), pct(0.99), refreshHz)
    }

    /**
     * Speed plan S0-1, for the self test and the feedback report: [shortLine], the sections the slow frames were in, and
     * the five main-thread messages that held it longest (when that log is on). Nothing is reset.
     */
    @JvmStatic fun summary(): String = synchronized(lock) {
        val sb = StringBuilder(shortLine()).append('\n')
        if (frames == 0) return sb.toString()
        val secs = (nowMs() - since) / 1000
        sb.append(PhoneHeat.warning()).append(PhoneHeat.line()).append(PhoneMemory.line()).append(com.oneuibook.siren.next.GraphicsRoom.line()).append(FirstWays.lines()).append(Startup.recordLine()).append(DrawnBy.line()).append(GraphicsCheck.lines()).append(Conditions.lines()).append(groundLine())
        sb.append("recorded over ").append(secs).append(" s, ").append(dropped).append(" not measured\n")
        if (janky > 0) {
            sb.append("slow frames, avg ms:")
            for (k in phase.indices) if (phase[k] / janky >= 300_000L) sb.append(' ').append(phaseNames[k]).append('=').append(ms(phase[k] / janky))
            sb.append('\n')
        }
        val sec = sections.entries.filter { it.value[1] > 0 }.sortedByDescending { it.value[3] }.take(10)
        sb.append(movesLine()).append(WayTrial.lines()).append(withoutLine()).append('\n').append(WebPages.line()).append('\n')
            .append(com.oneuibook.siren.next.look.Moving.line()).append('\n')
        sb.append(pageLines())
        sb.append(lyricsLine()).append('\n').append(rasterLine()).append('\n').append(CoverMirror.line())
        sb.append(LyricsProbe.line()).append('\n').append(MainStacks.lines())
        if (sec.isNotEmpty()) {
            sb.append("sections (avg ms, max ms, ms in slow frames):\n")
            for ((name, a) in sec) sb.append("  ").append(name).append(": ").append(ms(a[0] / a[1])).append(", ").append(ms(a[2]))
                .append(", ").append(ms(a[3])).append('\n')
        }
        if (!messages) sb.append("main-thread log off (Settings > Debug)\n")
        else {
            sb.append("longest main-thread work (count, total ms, max ms):\n")
            for ((name, a) in longMsgs.entries.sortedByDescending { it.value[1] }.take(5))
                sb.append("  ").append(a[0]).append(", ").append(ms(a[1])).append(", ").append(ms(a[2])).append("  ").append(name.take(100)).append('\n')
        }
        sb.toString()
    }

    @JvmStatic fun summaryLine(): String = synchronized(lock) {
        if (frames == 0) "—" else String.format(Locale.US, "%d / %d (%.1f%%)", janky, frames, 100f * janky / frames)
    }

    /** The text report; [reset] starts a new recording. */
    @JvmStatic fun report(reset: Boolean): String = synchronized(lock) {
        val sb = StringBuilder()
        val secs = (nowMs() - since) / 1000
        sb.append(PhoneHeat.warning()).append("Siren Next frame report ").append(BuildConfig.VERSION_NAME).append(' ').append(android.os.Build.MODEL)
            .append(" refresh=").append(String.format(Locale.US, "%.0f", refreshHz)).append("Hz over ").append(secs).append("s\n").append(PhoneHeat.line()).append(PhoneMemory.line()).append(com.oneuibook.siren.next.GraphicsRoom.line()).append(FirstWays.lines()).append(Startup.recordLine()).append(DrawnBy.line()).append(GraphicsCheck.lines())
            .append(Conditions.lines()).append(SystemJank.head()).append(groundLine())
        if (frames > 0) sb.append("frames=").append(frames).append(" janky=").append(janky)
            .append(String.format(Locale.US, " (%.1f%%)", 100f * janky / frames)).append(" listenerDropped=").append(dropped)
            .append(" avgDeadline=").append(ms(deadlineSum / frames)).append("ms")
            .append(String.format(Locale.US, " frameMs p50=%.1f p90=%.1f p95=%.1f p99=%.1f", pct(0.5), pct(0.9), pct(0.95), pct(0.99)))
            .append(" pregenNow=").append(com.oneuibook.siren.next.pregen.Pregen.running).append(" jankyWhilePregen=").append(jankyPregen).append('\n')
        sb.append(movesLine()).append(WayTrial.lines()).append(withoutLine()).append('\n').append(WebPages.line(reset)).append('\n')
            .append(com.oneuibook.siren.next.look.Moving.line(reset)).append('\n')
        sb.append(pageLines())
        sb.append(rasterLine()).append('\n').append(lyricsLine(reset)).append('\n').append(CoverMirror.line())
        sb.append(LyricsProbe.line()).append('\n').append(OffScreen.line())
        sb.append(MainStacks.lines(reset))
        sb.append("total ms histogram:")
        var lo = 0L
        for (b in buckets.indices) {
            sb.append(' ').append(lo).append(if (buckets[b] == Long.MAX_VALUE) "+" else "-${buckets[b]}").append('=').append(hist[b])
            lo = buckets[b]
        }
        sb.append('\n')
        if (janky > 0) {
            sb.append("janky avg phases ms:")
            for (k in phase.indices) sb.append(' ').append(phaseNames[k]).append('=').append(ms(phase[k] / janky))
            sb.append('\n')
        }
        sb.append("sections (all: total ms, calls, avg, max | janky: ms, frames):\n")
        for ((name, a) in sections.entries.sortedByDescending { it.value[3] }) {
            sb.append("  ").append(name).append(": ").append(ms(a[0])).append(", ").append(a[1]).append(", ")
                .append(ms(if (a[1] > 0) a[0] / a[1] else 0)).append(", ").append(ms(a[2]))
                .append(" | ").append(ms(a[3])).append(", ").append(a[4]).append('\n')
        }
        sb.append("janky by scene (frames, ms over deadline):\n")
        for ((name, a) in scenes.entries.sortedByDescending { it.value[1] }.take(12))
            sb.append("  ").append(name).append(": ").append(a[0]).append(", ").append(ms(a[1])).append('\n')
        sb.append("long main-thread messages (count, total ms, max ms):\n")
        for ((name, a) in longMsgs.entries.sortedByDescending { it.value[1] }.take(15))
            sb.append("  ").append(a[0]).append(", ").append(ms(a[1])).append(", ").append(ms(a[2])).append("  ").append(name).append('\n')
        sb.append("worst frames:\n")
        for (w in worst) sb.append("  ").append(w.text).append('\n')
        if (reset) {
            since = nowMs()
            frames = 0; janky = 0; jankyPregen = 0; dropped = 0; deadlineSum = 0
            hist.fill(0); fine.fill(0); phase.fill(0)
            sections.clear(); scenes.clear(); longMsgs.clear(); worst.clear(); pages.clear(); moveSums.clear(); moves.clear(); had.fill(null)
            things.clear(); loose.clear(); PhoneHeat.reset(); PhoneMemory.reset(); SystemJank.reset(); Conditions.reset(); OffScreen.reset(); WayTrial.reset(); GraphicsCheck.reset(); CoverMirror.reset()
        }
        sb.toString()
    }
}
