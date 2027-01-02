package com.oneuibook.siren.next.ci

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.GraphicsRoom
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.look.Trial
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * docs/PROGRESS.md "그래픽 확인" (Settings > Debug, test builds only, nothing before it is pressed): one press, two questions, the
 * answers in the frame record.
 *
 * 1. Does [GraphicsRoom]'s empty frame do anything? The limit it is to raise never comes down again in a process, so both halves
 *    are measured in one: the app is begun anew with the frame kept back, opens and closes the lyrics by itself ([WayTrial]), draws
 *    the frame, and does the same again. Only where a larger built-in display is off: elsewhere the frame is not needed.
 * 2. What would opening Vulkan ourselves cost? [GpuProbeService] in a process of its own opens it, asks for memory and closes it. A
 *    driver that fails there ends that process, never the app's, and what was found by then is in [PROBE], written step by step.
 */
internal object GraphicsCheck {
    /** The process the probe runs in (src/testapp's manifest). */
    const val PROCESS = ":gpu"
    /** What the probe writes (the app's cache), its first line, and its last when it got to its end. */
    const val PROBE = "graphics-probe.txt"
    const val STARTED = "started"
    const val ENDED = "ended"
    /** The emulator checks' build alone ([Ci]): with this file there the probe ends itself as a faulty driver would. */
    const val DIE = "graphics-die"
    private const val COMPARED = "graphics-compared.txt"
    private const val PREFS = "graphics_check"
    private const val HOLD = "hold"
    /** The app is back sooner than this after the press, or it was closed in between. */
    private const val BACK_MS = 60_000L
    private const val SONG_MS = 180_000L
    /** A song with lyrics is there for this long before the first way: the app's start is over. */
    private const val STANDS_MS = 6_000L
    private const val PROBE_MS = 40_000L
    private const val LOOK_MS = 250L
    private const val TIMES = 3

    enum class Now { IDLE, SONG, COMPARING, VULKAN }
    var now by mutableStateOf(Now.IDLE)
        private set
    /** It is over, and its record not shared yet. */
    var done by mutableStateOf(false)
        private set
    /** Why there is no comparison, if there is none. */
    @Volatile private var why = ""

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val looked = AtomicBoolean()
    private var files: File? = null

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Settings > Debug. Main thread. */
    fun press(app: SirenApp, compare: Boolean = GraphicsRoom.matters(app), again: (SirenApp) -> Unit = ::again) {
        if (!BuildConfig.TEST_APP || now != Now.IDLE || WayTrial.on) return
        files = app.cacheDir
        reset()
        if (compare) {
            prefs(app).edit().putLong(HOLD, SystemClock.elapsedRealtime()).commit()
            again(app)
        } else { why = "no larger built-in display is off (a foldable has to be folded)"; begin(app, compare = false) }
    }

    /** The app's process ends and begins again, by an activity in the other process. */
    private fun again(app: SirenApp) =
        app.startActivity(Intent().setClassName(app, "com.oneuibook.siren.next.ci.AgainActivity").putExtra("pid", Process.myPid()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    /** The first frame of this process is on the screen: was it begun for the comparison? Before [GraphicsRoom.shown]. */
    fun came(app: SirenApp) {
        if (!looked.compareAndSet(false, true)) return
        files = app.cacheDir
        val p = prefs(app)
        val at = p.getLong(HOLD, 0L)
        if (at == 0L) return
        // (gone before anything is done: whatever happens now happens once)
        p.edit().remove(HOLD).commit()
        if (SystemClock.elapsedRealtime() - at in 0..BACK_MS && GraphicsRoom.hold()) begin(app, compare = true)
    }

    private fun begin(app: SirenApp, compare: Boolean) {
        now = if (compare) Now.SONG else Now.VULKAN
        scope.launch {
            try {
                if (compare) compare(app)
                now = Now.VULKAN
                Moving.rest()
                probe(app)
            } finally { now = Now.IDLE }
            done = true
            Toast.makeText(app, R.string.way_trial_done, Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun compare(app: SirenApp) {
        var made = false
        val make: suspend () -> Unit = { made = true; withContext(Dispatchers.Default) { GraphicsRoom.make(app) } }
        val song = withTimeoutOrNull(SONG_MS) {
            var stood = 0L
            while (stood < STANDS_MS) { delay(LOOK_MS); stood = if (WayTrial.ready(app)) stood + LOOK_MS else 0L }
        }
        if (song == null) why = "no song with lyrics came within ${SONG_MS / 1000} s"
        else {
            now = Now.COMPARING
            WayTrial.start(plan(make))
            while (WayTrial.on) delay(LOOK_MS)
            val said = WayTrial.lines()
            withContext(Dispatchers.IO) { runCatching { File(app.cacheDir, COMPARED).writeText(said) } }
        }
        // (whatever ended it, the process has its frame in the end as any other)
        if (!made) make()
    }

    /** One load the lyrics' way is drawn with: [name], and what is switched for it. */
    private class Load(val name: String, val trial: Set<Trial>)
    /**
     * As the app draws now, which may stay under the limit by itself and then tells nothing of it; and with what 26.1227.1 drew
     * besides (19c of [WayTrial]: 52 % missed on the folded 폴드 울트라, well over it, if a limit it is).
     */
    private val LOADS = listOf(Load("as it is", emptySet()), Load("heavy", Trial.AS_LATELY))
    private const val WITHOUT = "room kept back"
    private const val WITH = "room drawn"
    private const val ROUNDS = 3
    private fun name(half: String, load: Load, round: Int) = "$half, ${load.name} $round"

    internal fun plan(make: suspend () -> Unit): WayTrial.Plan {
        fun half(h: String) = (1..ROUNDS).flatMap { r -> LOADS.map { WayTrial.Condition(name(h, it, r), trial = it.trial) } }
        val after = half(WITH).let { l -> listOf(l[0].let { WayTrial.Condition(it.name, trial = it.trial, first = make) }) + l.drop(1) }
        // (the first ways of a process make what the later ones find made: they are in neither half)
        return WayTrial.Plan("the graphics room, before and after in one process", listOf(WayTrial.Condition("first ways, in neither half")) + half(WITHOUT) + after, TIMES) {
            verdict(GraphicsRoom.drawn, FrameStats::trialSums)
        }
    }

    /** The two halves beside each other: better only by more than the rounds of one half differ among themselves. */
    internal fun verdict(drawn: Boolean, sums: (String) -> Pair<Float, Float>?): String {
        if (!drawn) return "  no verdict: the frame was not drawn (${GraphicsRoom.line().substringAfterLast(": ").trim()})\n"
        return LOADS.joinToString("") { load ->
            fun of(half: String) = (1..ROUNDS).map { sums(name(half, load, it)) }
            val a = of(WITHOUT).filterNotNull(); val b = of(WITH).filterNotNull()
            "  ${load.name}, kept back → drawn: " + if (a.size < ROUNDS || b.size < ROUNDS) "no verdict, a round without frames\n"
            else "missed ${compared(a.map { it.first }, b.map { it.first })} %; render ${compared(a.map { it.second }, b.map { it.second })} ms\n"
        }
    }

    /** "52.0 / 50.0 / 55.0 → 5.0 / 6.0 / 4.0 (better)". */
    private fun compared(a: List<Float>, b: List<Float>): String {
        fun range(l: List<Float>) = l.max() - l.min()
        val by = a.average() - b.average(); val spread = maxOf(range(a), range(b))
        fun told(l: List<Float>) = l.joinToString(" / ") { String.format(Locale.US, "%.1f", it) }
        return "${told(a)} → ${told(b)} (${if (by > spread) "better" else if (-by > spread) "worse" else "no more than its own spread"})"
    }

    // ---- Vulkan opened, in the other process ----

    private suspend fun probe(app: SirenApp) {
        val f = File(app.cacheDir, PROBE)
        withContext(Dispatchers.IO) { f.writeText("$STARTED\n") }
        var gone = false
        val to = object : ServiceConnection {
            override fun onServiceConnected(n: ComponentName?, b: IBinder?) {}
            override fun onServiceDisconnected(n: ComponentName?) { gone = true }
            override fun onBindingDied(n: ComponentName?) { gone = true }
        }
        fun ended() = f.readLines().lastOrNull() == ENDED
        val bound = runCatching { app.bindService(Intent().setClassName(app, "com.oneuibook.siren.next.ci.GpuProbeService"), to, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        val how = if (!bound) "its process did not start" else withTimeoutOrNull(PROBE_MS) {
            while (true) {
                if (withContext(Dispatchers.IO) { ended() }) return@withTimeoutOrNull ""
                // (it writes its last line before it goes, so one that is gone without it was ended)
                if (gone) return@withTimeoutOrNull if (withContext(Dispatchers.IO) { ended() }) "" else "its process was ended there, the app's went on"
                delay(LOOK_MS)
            }
            @Suppress("UNREACHABLE_CODE") ""
        } ?: "no answer within ${PROBE_MS / 1000} s, given up"
        // (at once: Android would start a service that is still asked for again)
        runCatching { app.unbindService(to) }
        withContext(Dispatchers.IO) {
            if (bound && !gone && how.isNotEmpty()) pid(f.readLines())?.let { Process.killProcess(it) }
            if (how.isNotEmpty()) f.appendText("stopped: $how\n")
        }
    }

    private fun pid(lines: List<String>): Int? = lines.firstOrNull { it.startsWith("pid ") }?.removePrefix("pid ")?.toIntOrNull()?.takeIf { it > 0 && it != Process.myPid() }

    /** The probe's own lines for the record; what it had begun and not ended is where it stood. */
    internal fun told(lines: List<String>): String {
        if (lines.isEmpty()) return ""
        val sb = StringBuilder("Vulkan opened by ourselves, in a process of its own (too dear: open in all over 100 ms, or over 30 MB more graphics):\n")
        var at: String? = null
        for (l in lines) when {
            l == STARTED || l == ENDED || l.isBlank() || l.startsWith("pid ") -> {}
            l.startsWith("begin ") -> at = l.removePrefix("begin ")
            else -> {
                if (l.startsWith("stopped: ")) at?.let { sb.append("  in the middle of \"").append(it).append("\"\n") }
                if (at != null && l.startsWith("$at: ")) at = null
                sb.append("  ").append(l).append('\n')
            }
        }
        if (lines.last() != ENDED && lines.none { it.startsWith("stopped: ") }) sb.append("  not at its end").append(at?.let { ", in the middle of \"$it\"" } ?: "").append('\n')
        return sb.toString()
    }

    private fun read(name: String): String = files?.let { File(it, name) }?.takeIf { it.isFile }?.let { f -> runCatching { f.readText() }.getOrNull() }.orEmpty()

    /** [held] has the same comparison: by its title, as the last frames' times come after [kept] was written and change its numbers. */
    internal fun twice(kept: String, held: String) = kept.isNotEmpty() && held.substringBefore(':') == kept.substringBefore(':')

    /** For the frame record; "" where nothing was asked. The comparison's ways are [WayTrial]'s while it still has them. */
    fun lines(): String {
        if (!BuildConfig.TEST_APP) return ""
        val compared = read(COMPARED)
        return (if (why.isEmpty()) "" else "the graphics room was not compared: $why\n") +
            (if (twice(compared, WayTrial.lines())) "" else compared) + told(read(PROBE).lines().filter { it.isNotEmpty() })
    }

    /** The record was shared, or the check begins. */
    fun reset() {
        if (now != Now.IDLE) return
        done = false; why = ""
        files?.let { d -> for (n in listOf(PROBE, COMPARED)) File(d, n).delete() }
    }

    internal fun clearForTest(dir: File?) { looked.set(false); now = Now.IDLE; files = dir; reset(); files = dir }
}

/** What the check waits for or does, over the app; touches go past it. (While it compares, [WayTrialLayer] says how far it is.) */
@Composable
internal fun GraphicsCheckLayer() {
    val text = when (GraphicsCheck.now) {
        GraphicsCheck.Now.SONG -> R.string.graphics_check_song
        GraphicsCheck.Now.VULKAN -> R.string.graphics_check_now
        else -> return
    }
    Box(Modifier.fillMaxSize().keepScreenOn()) {
        BasicText(stringResource(text),
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).background(Color(0xB3000000), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 5.dp),
            style = TextStyle(Color.White, 13.sp))
    }
}
