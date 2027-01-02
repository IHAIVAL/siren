package com.oneuibook.siren.next.ci

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.look.Trial
import com.oneuibook.siren.next.look.Without
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.ui.PlayerMotion
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * docs/STUTTER_ROUND5_PLAN.md W5, "가사 길 진단": the app opens and closes its lyrics by itself, [TIMES] times under each of [CONDITIONS],
 * with one thing of the picture left out at a time, and the frame record gets a line for each. On the 폴드 울트라 the RenderThread
 * takes 14 to 17 ms a frame of that way on one day and 3 on another, and no picture of the code says for what: this asks the
 * phone, with one press and the usual sharing of the record, no developer option and no other tool.
 *
 * Test builds only (Settings > Debug). Whatever ends it, all done, a touch, Back or the app left, everything is as it was
 * before. Its frames are in its own lines alone ([FrameStats.trial]).
 */
internal object WayTrial {
    /** What stands still before a condition's first way and after each of its ways. */
    const val REST_MS = 700L
    private const val LONG_MS = 3_000L
    /** So many times opened and closed under each condition: some 180 frames at 120 Hz tell 10 % missed from 50 %. */
    const val TIMES = 2
    /** The player has come up and its pages are made ready before the first. */
    private const val SETTLE_MS = 2_000L

    /** One measured way of drawing the lyrics' way: [name] in the record, and what is left out of it or changed. */
    class Condition(val name: String, val restMs: Long = REST_MS, val without: Set<Without> = emptySet(), val trial: Set<Trial> = emptySet(), val lyrics: Set<Int> = emptySet(),
        /** The threads are looked at in its ways ([RenderWatch]), as in all but the one that asks what that costs. */
        val watched: Boolean = true,
        /** Done once at a rest before its first way, and in none of its numbers. */
        val first: (suspend () -> Unit)? = null) {
        operator fun plus(o: Condition) = Condition(name, restMs, without + o.without, trial + o.trial, lyrics + o.lyrics, watched && o.watched, first)
    }

    private fun one(name: String, w: Without) = Condition(name, without = setOf(w))
    private fun one(name: String, t: Trial) = Condition(name, trial = setOf(t))
    private fun one(name: String, probe: Int) = Condition(name, lyrics = setOf(probe))

    /**
     * In this order; the numbers are the plan's (§10-5; its 5 is 18b now). As it is three times: the first, the middle and the
     * end are alike, or the phone itself was not. The hidden page is taken away last: it is loaded anew as it comes back.
     * 20a and 20b are what the measuring itself costs: the same drawing, with the threads looked at and without.
     * 19c is all that 26.1227.1 drew (§11-5): bad while "0" is good, and what is drawn since is the cure; good as well, and it was
     * the room on the graphics side ([com.oneuibook.siren.next.GraphicsRoom], its line at the record's head).
     */
    val CONDITIONS: List<Condition> = run {
        val lineLayers = one("3 no line layers", LyricsHooks.PROBE_NO_LINE_LAYERS)
        val fade = one("4 no edge fade", LyricsHooks.PROBE_NO_FADE)
        val stage = one("6 stage changes at once", Trial.STAGE_AT_ONCE)
        val layers = Condition("7 no layers: 3, 4, 6, page at once", trial = setOf(Trial.PAGE_AT_ONCE)) + lineLayers + fade + stage
        val lines = one("8 lines not drawn", LyricsHooks.OFF_LINES)
        val pictures = listOf(one("11a no mirror", Without.MIRROR), one("11b no blur", Without.BLUR), one("11c no lyric blur", Without.LYRIC_BLUR))
        val controls = listOf(one("12a no plateau picture", Without.PLATEAU_PICTURE), one("12b no strip picture", Without.STRIP_PICTURE), one("12c no letter shadow", Without.LETTER_SHADOW))
        val glass = listOf(one("13a no home glass", Without.CARD_GLASS), one("13b no bar glass", Without.BAR_GLASS), one("13c no strip glass", Without.STRIP_GLASS))
        val canvas = one("14 no Canvas", Trial.NO_CANVAS)
        val under = listOf(one("15a no page under", Without.PAGE_UNDER), one("15b no page picture", Without.PAGE_PICTURE), one("15c player not drawn ahead", Without.AHEAD))
        val web = one("16 no hidden page", Without.WEB_PAGE)
        listOf(Condition("0 as it is, first"), Condition("1 one after the other, no rest", restMs = 0L), Condition("2 resting 3 s between", restMs = LONG_MS),
            lineLayers, fade, stage, layers, lines, one("9 no line clip", LyricsHooks.OFF_LINE_CLIP),
            one("10a no glow", LyricsHooks.PROBE_NO_GLOW), one("10b no caption fill", LyricsHooks.PROBE_NO_CAPTION_FILL), one("10c captions still", LyricsHooks.PROBE_CAPTION_FROZEN)) +
            pictures + Condition("0 as it is, middle") + controls + glass + canvas + under +
            listOf(one("18a stage layer of 3.22.0", Trial.STAGE_LAYER), one("18b page layer of 3.22.0", Trial.PAGE_LAYER), one("18c strip anew of 3.22.0", Trial.STRIP_AGAIN),
                Condition("18d all three of 3.22.0", trial = Trial.AS_IT_WAS),
                one("19a mirror layer of 26.1227.1", Trial.MIRROR_LAYER), one("19b bar back of 26.1227.1", Trial.BAR_BACK),
                Condition("19c both of 26.1227.1", trial = Trial.AS_LATELY),
                Condition("20a threads watched, as ever"), Condition("20b threads not watched", watched = false), Condition("0 as it is, end"), web) +
            (pictures + controls + glass + canvas + under + web).fold(Condition("17 all out: 7, 8, 11 to 16") + layers + lines) { all, c -> all + c }
    }

    /** One run: [conditions] in their order, [times] opened and closed each; [what] it is in the record, [end]: a last line of it. */
    class Plan(val what: String, val conditions: List<Condition>, val times: Int = TIMES, val end: () -> String = { "" })
    val WHOLE = Plan("the lyrics way's diagnosis", CONDITIONS)
    /** What runs now, or ran last. */
    var plan = WHOLE
        private set

    private val AS_IT_IS = Condition("")

    /** It is on (the layer over the app shows it, [WayTrialLayer]). */
    var on by mutableStateOf(false)
        private set
    /** Which condition is measured now; -1: none yet. */
    val at = mutableIntStateOf(-1)
    enum class End { NONE, DONE, STOPPED }
    /** How the last diagnosis of Settings' own row ended. */
    val endedWhole: End get() = if (plan === WHOLE) ended else End.NONE
    /** How the last one ended (Settings says it until the record is shared). */
    var ended by mutableStateOf(End.NONE)
        private set

    private class Row(val c: Condition, val before: PhoneMemory.Now?) { @Volatile var after: PhoneMemory.Now? = null; var stood: String? = null }
    private val rows = ArrayList<Row>()
    private var tookMs = 0L

    /** A song with lyrics is there to be measured with. */
    fun ready(app: SirenApp): Boolean = app.store.value.track?.let { app.lyrics.lyrics.value[it.id] } is LyricsFor.Found

    /** Settings > Debug. Main thread. */
    fun start(p: Plan = WHOLE) { if (!on) { reset(); plan = p; on = true } }
    /** A touch, Back, or the app left. */
    fun stop() { on = false }
    /** The record was shared, or another run begins. */
    fun reset() { synchronized(rows) { rows.clear(); tookMs = 0L }; ended = End.NONE; FrameStats.trialsGone() }

    /** All of it, on the screen's thread; cancelled, it puts everything back. [stood]: how things stand, told where that changes. */
    suspend fun run(motion: PlayerMotion, stood: () -> String?) {
        val without = Without.entries.filter { it.now }; val probe = LyricsProbe.now
        val from = System.nanoTime()
        var whole = false
        val conditions = plan.conditions
        try {
            val shut = motion.open.targetValue < 1f
            // (getting there and back is of no condition, and nothing the user did)
            FrameStats.trial = ""
            LyricsProbe.reset(); set(AS_IT_IS)
            if (motion.sheet.targetValue > 0f) motion.run(motion.sheet, 0f).join()
            if (shut) motion.run(motion.open, 1f).join()
            if (motion.lyrics.targetValue > 0f) motion.runLyrics(0f).join()
            delay(SETTLE_MS)
            var memory = memory()
            var told: String? = null
            for ((i, c) in conditions.withIndex()) {
                at.intValue = i
                if (c.first != null) { FrameStats.trial = ""; set(AS_IT_IS); delay(REST_MS); c.first.invoke(); memory = memory() }
                val row = Row(c, memory)
                stood().let { if (it != told) { told = it; row.stood = it } }
                synchronized(rows) { rows += row }
                FrameStats.trial = c.name
                set(c)
                delay(REST_MS)
                repeat(plan.times) { for (to in floatArrayOf(1f, 0f)) { motion.runLyrics(to).join(); if (c.restMs > 0L) delay(c.restMs) } }
                memory = memory()
                row.after = memory
            }
            whole = true
            FrameStats.trial = ""; set(AS_IT_IS)
            if (shut) motion.run(motion.open, 0f).join()
        } finally {
            Trial.set(emptySet()); LyricsHooks.off = 0; RenderWatch.off = false
            for (w in Without.entries) LyricsProbe.without(w, w in without)
            LyricsProbe.set(probe)
            FrameStats.trial = null
            FrameStats.probeChanged()
            synchronized(rows) { tookMs = (System.nanoTime() - from) / 1_000_000L }
            at.intValue = -1; ended = if (whole) End.DONE else End.STOPPED; on = false
        }
    }

    private fun set(c: Condition) {
        for (w in Without.entries) LyricsProbe.without(w, w in c.without)
        Trial.set(c.trial)
        RenderWatch.off = !c.watched
        LyricsHooks.off = c.lyrics.fold(0) { bits, p -> bits or (1 shl p) }
    }

    /** At a rest, off this thread, and waited for: it walks the whole process. */
    private suspend fun memory(): PhoneMemory.Now? = suspendCancellableCoroutine { c -> PhoneMemory.ask { if (c.isActive) c.resume(it) } }

    /** The record's lines, one for each condition measured; "" with none. */
    fun lines(): String {
        val rows = synchronized(this.rows) { this.rows.toList() }
        if (rows.isEmpty()) return ""
        val sb = StringBuilder("${plan.what}: ${rows.size} of ${plan.conditions.size} conditions${if (ended == End.STOPPED) ", stopped" else ""}, ${plan.times} times open and closed each, in ${tookMs / 1000} s" +
            " (3.19.0 on a cool 폴드 울트라: open missed 9.3 %, render 3.3 ms; close 4.4 %, 2.8 ms):\n")
        for (r in rows) {
            r.stood?.let { sb.append("  from here on: ").append(it).append('\n') }
            sb.append("  ").append(r.c.name).append(": ").append(FrameStats.trialLine(r.c.name) ?: "no way of it seen")
            val a = r.before; val b = r.after
            if (a != null && b != null && a.graphics >= 0) sb.append(" | graphics ").append(a.graphics).append(" → ").append(b.graphics).append(" MB")
            sb.append('\n')
        }
        if (ended == End.DONE) sb.append(plan.end())
        return sb.toString()
    }
}

/** Over everything while the lyrics way's diagnosis is on: how far it is, and a touch ends it. Nothing at all else. */
@Composable
internal fun WayTrialLayer(app: SirenApp, motion: PlayerMotion) {
    if (!WayTrial.on) return
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        // (names of code and numbers only: of the song nothing but that it is another)
        var song = app.store.value.track?.id; var songs = 1
        // (on the main looper, whose clock its rests go by)
        withContext(Dispatchers.Main.immediate) {
            WayTrial.run(motion) { app.store.value.track?.id.let { if (it != song) { song = it; songs++ } }; "song $songs; ${Conditions.now()}" }
            if (WayTrial.plan === WayTrial.WHOLE) Toast.makeText(ctx, R.string.way_trial_done, Toast.LENGTH_LONG).show()
        }
    }
    BackHandler { WayTrial.stop() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { WayTrial.stop() }
    Box(Modifier.fillMaxSize().keepScreenOn().pointerInput(Unit) { awaitPointerEventScope { awaitFirstDown(requireUnconsumed = false).consume(); WayTrial.stop() } }) {
        val at = WayTrial.at.intValue
        BasicText(stringResource(R.string.way_trial_now, at + 1, WayTrial.plan.conditions.size),
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).background(Color(0xB3000000), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 5.dp),
            style = TextStyle(Color.White, 13.sp))
    }
}
