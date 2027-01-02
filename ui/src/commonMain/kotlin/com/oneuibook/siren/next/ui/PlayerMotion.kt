package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.oneuibook.siren.next.browse.PAGES_AS_PICTURES
import com.oneuibook.siren.next.browse.PageFlow
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.Progress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/** What the panel beside a tablet's page holds ([SidePane]); [panel]: the same in the player. */
enum class SideTab(val panel: Panel?) { NOW(null), LYRICS(Panel.LYRICS), QUEUE(Panel.QUEUE) }

/**
 * The player's movements (§2.2): four progress values, each moved by a finger or run to an end on a spring that takes the
 * finger's speed on, never past its end (no "또잉"). The layout reads [progress] every frame; nothing else animates positions.
 */
class PlayerMotion(private val scope: CoroutineScope, open: Boolean = false, was: Rest? = null) {
    /** All of it at rest, for the time the system makes the screen anew ([rememberPlayerMotion]). The side panel keeps itself ([asideKept]), but for the song's info over it. */
    data class Rest(val open: Boolean, val expand: Boolean, val lyrics: Boolean, val sheet: Boolean, val second: Panel?, val info: Boolean, val infoOverQueue: Boolean, val asideInfo: Boolean)
    /** Where it stands, or is on its way to. */
    internal fun rest() = Rest(up, wide, lyrics.targetValue > 0.5f, sheet.targetValue > 0.5f, second.takeIf { pane2.targetValue > 0.5f }, info, infoOverQueue, asideInfo)

    val open = way(if (was?.open ?: open) 1f else 0f)
    val expand = way(if (was?.expand == true) 1f else 0f)
    val lyrics = way(if (was?.lyrics == true) 1f else 0f)
    val sheet = way(if (was?.sheet == true) 1f else 0f)

    /** The tablet's second pane: out past the right edge → a third of the window (old pane2K). */
    val pane2 = way(if (was?.second != null) 1f else 0f)

    /** What stands beside the pages with the player down ([SidePane]): out past the window's right edge → in its place. */
    val aside = way(0f)
    /** The lyrics or the queue ([asideLayer]) over the cover there: 0 under its foot, 1 over all of it. */
    val asideLayerUp = way(0f)
    /** The song's info over what is open there: 0 under its foot, 1 over all of it. */
    val asideInfoUp = way(if (was?.asideInfo == true) 1f else 0f)
    /** What is open there, under the finger that pulls it down: 1 it stands, 0 it is gone under the row that plays. Shut so ([asideFalls]), it stands again once [aside] is out. */
    val asideUp = way(1f)

    /** The lyrics page's floating controls: 1 shown, 0 gone ([ControlsClock] drives it; back to 1 whenever the lyrics are shut). */
    val controls = Animatable(1f)

    val progress: Progress get() = at(open.value.coerceIn(0f, 1f))

    /**
     * [progress] of the player standing open, however far out of the music bar it is: that is not even read. Read and thrown
     * away, all the screen works out from this was gone through again on every frame of the player's own way, and nothing of
     * it changes there (docs/STUTTER_ROUND4_PLAN.md V1-a).
     */
    val standing: Progress get() = at(1f)

    private fun at(open: Float) = Progress(open, expand.value.coerceIn(0f, 1f), lyrics.value.coerceIn(0f, 1f),
        sheet.value.coerceIn(0f, 1f), pane2.value.coerceIn(0f, 1f), controls.value.coerceIn(0f, 1f))

    /**
     * The controls to [to]: away in [CONTROLS_OUT_MS], back in [CONTROLS_IN_MS] (plan B2). [overVideo]: over a video in the
     * whole window, where the lyric line and they take turns, each with its own easing ([com.oneuibook.siren.next.layout.VideoPlace.big]).
     */
    suspend fun runControls(to: Float, overVideo: Boolean = false) {
        if (controls.value == to) return
        val out = to < controls.value
        val ms = if (overVideo) { if (out) VIDEO_OUT_MS else VIDEO_IN_MS } else if (out) CONTROLS_OUT_MS else CONTROLS_IN_MS
        controls.animateTo(to, tween(maxOf(1, (ms * abs(to - controls.value)).toInt()), easing = if (overVideo) androidx.compose.animation.core.LinearEasing else EASE))
    }

    /**
     * Runs [a] to [to] on its spring ([springOf]), taking the finger's speed on ([velocity], progress a second; none given:
     * its own at the moment): nothing changes pace as the finger lifts or as it is turned back on its way, and a tap starts
     * it from rest, the player itself once its pictures are made ([ready]).
     */
    fun run(a: Animatable<Float, *>, to: Float, velocity: Float? = null): kotlinx.coroutines.Job {
        if (held === a) held = null
        if (a === open && to != openEnd) { openEnd = to; moves++ } else if (a === expand && to != expandEnd) { expandEnd = to; moves++ }
        com.oneuibook.siren.next.ci.FrameStats.moveAsked()
        if (a === open && to > 0f) handOver()
        if (a === open && to == 0f && velocity == null && open.value >= 1f) before(by = "tap or back")
        // (the whole window taken for a panel goes with it, from the same frame: [grownFrom])
        if (to <= 0f) { if (a === expand) grownFrom = null else if (a === lyrics || a === sheet) stepBack(left(a)) }
        val asked = clock()
        return scope.launch { go(a, to, velocity, asked) }
    }

    /** For the frame record (docs/STUTTER_ROUND4_PLAN.md V0-5): since when the player stands open, and what a close found. */
    private var stoodFrom = 0L
    private var stood = ""
    /** [pagesKept] as the finger came down ([hold]). */
    private var pagesWere = false
    private fun before(by: String) {
        stood = (if (stoodFrom == 0L) "stood open" else "stood ${(clock() - stoodFrom) / 1_000_000L} ms") + ", by $by, pages under it " + if (if (holding) pagesWere else pagesKept) "made" else "not made"
    }

    /** The time of the frames ([androidx.compose.runtime.withFrameNanos]). */
    internal var clock: () -> Long = System::nanoTime

    private suspend fun go(a: Animatable<Float, *>, to: Float, velocity: Float? = null, asked: Long = clock()) = coroutineScope {
        val from = a.value; val v = velocity ?: a.velocity; val spring = springOf(a)
        val moves = from != to; val rests = velocity == null && (from == 0f || from == 1f)
        // (what can wait does, look/Moving; the player comes over the pages as it opens or takes the whole window)
        val covers = moves && to > from && (a === open || a === expand)
        if (moves) Moving.begin(covers)
        val me = Any()
        var m = 0L
        try {
            val at = if (moves && rests && a === open && PAGES_AS_PICTURES && !com.oneuibook.siren.next.look.Without.AHEAD.now) ready(me, to, asked) else null
            // (the frame record keeps each kind of movement apart; one that is there already has no frames. It is told where on
            // its way the movement is: the clock starts with the next frame, or did with the one it was ready on. From rest at
            // one end: how long after the tap)
            if (a.value != to) m = com.oneuibook.siren.next.ci.FrameStats.moveBegan(nameOf(a, to > from))
            fun started(start: Long) = com.oneuibook.siren.next.ci.FrameStats.moveStarted(m, start, (start - asked).coerceAtLeast(0L).takeIf { rests }, limit = LIMIT_NS) { ns ->
                com.oneuibook.siren.next.browse.Grow.share(ns / 1e9f, spring.stiffness, v / (to - from)) }
            if (m != 0L) { if (at != null) started(at) else launch(start = CoroutineStart.UNDISPATCHED) { withFrameNanos { started(it) } } }
            if (a === open && to == 0f && stood.isNotEmpty()) { com.oneuibook.siren.next.ci.FrameStats.moveNoted(m, stood); stood = "" }
            a.animateTo(to, spring, initialVelocity = v) { if (making === me && value != from) making = null }
            if (a === open && to == 1f && moves) stoodFrom = clock()
            if (a === aside && asideFalls) { asideFalls = false; if (to == 0f) asideUp.snapTo(1f) }
            // (shut by the user and out: what lay over the cover is gone with it)
            if (a === aside && to == 0f && !asideWanted) { asideLayerUp.snapTo(0f); asideInfoUp.snapTo(0f) }
        } finally {
            if (making === me) making = null
            if (moves) Moving.end(covers)
            com.oneuibook.siren.next.ci.FrameStats.moveEnded(m)
        }
    }

    /**
     * docs/PLAYER_STUTTER_PLAN.md T1: the player asked to go to [to], from rest at the other end, stands where it is until what
     * goes with it is made: the pages' picture, the plateau's, the strip's and the shut player itself ([ahead]). They were
     * made in the first frames of the way while its spring's clock ran, so the way was first seen well on its way. Gives the
     * frame the clock starts on: the first to come on time ([PageFlow.onTime]) after one on which the pictures were there
     * and drawn, and [LIMIT_NS] after the tap at the latest. [open] is already on its way to [to] for everyone who asks;
     * whatever else moves it meanwhile, a finger or a turn back, ends the wait.
     */
    private suspend fun CoroutineScope.ready(me: Any, to: Float, asked: Long): Long {
        making = me
        // (it holds its value; the spring then takes over from it on the frame it had last, which is the one it was ready on)
        val hold = launch(start = CoroutineStart.UNDISPATCHED) { open.animateTo(to, snap(delayMillis = Int.MAX_VALUE)) }
        var since = asked; var last = 0L; var gap = 0L; var frames = 0; var on = false
        while (!on && hold.isActive) withFrameNanos { now ->
            if (frames == 0) since = minOf(asked, now)
            // (composed and drawn within the first frame; the render thread's part of that shows in when the third one comes)
            on = frames >= 2 && PageFlow.onTime(now - last, gap, hz) || frames >= 1 && now - since >= LIMIT_NS
            if (frames > 0) gap = now - last
            last = now; frames++; beat++
        }
        if (hold.isCancelled) throw CancellationException("moved by something else")
        return last
    }

    /** Whose wait it is ([ready]); null: nothing is made ready. */
    private var making by mutableStateOf<Any?>(null)
    /** Goes up on each frame of the wait: the player is drawn on every one, so that a late one shows. */
    var beat by mutableIntStateOf(0)
        private set
    /** Refreshes a second of the display; the screen sets it. */
    var hz = 60f

    /** The movement's name in the frame record; [up]: null under a finger. */
    private fun nameOf(a: Animatable<Float, *>, up: Boolean?): String {
        fun way(what: String, there: String, back: String) = if (up == null) "$what by finger" else "$what " + if (up) there else back
        return when {
            a === lyrics -> way("lyrics", "open", "close")
            a === sheet -> way("panel", "up", "down")
            a === expand -> way("whole window", "in", "out")
            a === pane2 -> way("second pane", "in", "out")
            a === aside -> way("side pane", "in", "out")
            a === asideLayerUp -> way("side layer", "up", "down")
            a === asideInfoUp -> way("side info", "up", "down")
            a === asideUp -> way("side pull", "back", "down")
            else -> way("player", "open", "close")
        }
    }

    /**
     * The shut player is drawn where it will stand, all but unseen ([AHEAD_ALPHA]), for a frame (3.15.0, number 2 of the
     * ideas of 12-23). Shut, it is laid out under the window's foot, where the GPU leaves it out, so its cover, its
     * mirror and its letters went up to it in the first frame of the opening. The screen reads it as it draws. True too
     * while the player is made ready to open or to close ([ready]): what is a picture on the way is one already.
     */
    val ahead: Boolean get() = early || making != null
    private var early by mutableStateOf(false)
    private var aheadJob: kotlinx.coroutines.Job? = null

    /**
     * What goes with the player's way is the picture it is on it: as the way is made ready ([ahead]), and from the finger's
     * touch of the music bar until the way starts ([drawAhead]). Let go of between the two, the pictures were made again on
     * the first step of a drag (docs/STUTTER_ROUND3_PLAN.md U3).
     */
    val pictured: Boolean get() = ahead || kept || holding
    /** From the finger's touch until the way starts. */
    private var kept by mutableStateOf(false)
    /** The finger is on the music bar. */
    private var touched by mutableStateOf(false)
    /** The player is on its way out of the music bar, or made ready for it. */
    private val leaves: Boolean get() = making != null || open.value > 0f

    /** A finger is down on the music bar: the player may open next ([ahead]). Lifted it says so with [touchOver]. */
    fun drawAhead() {
        touched = true
        handOver()
        if (leaves || open.isRunning || aheadJob?.isActive == true || com.oneuibook.siren.next.look.Without.AHEAD.now) return
        aheadJob = scope.launch {
            val m = com.oneuibook.siren.next.ci.FrameStats.moveBegan("player drawn ahead")
            early = true; kept = true
            try {
                // (the first is given as this frame, or the next, begins, the second as the one after it does: one is drawn)
                try { repeat(2) { withFrameNanos { } } } finally { early = false; com.oneuibook.siren.next.ci.FrameStats.moveEnded(m) }
                // (its pictures stay as it goes back under the window's foot: there it takes no touch meant for the pages)
                var lifted = 0L
                while (!leaves) {
                    if (touched) { snapshotFlow { !touched || leaves }.first { it }; lifted = 0L }
                    else if (withFrameNanos { now -> if (lifted == 0L) lifted = now; now - lifted >= KEEP_NS }) break
                }
            } finally { kept = false }
        }
    }

    /** The finger has left the music bar, with a way of the player's or without. */
    fun touchOver() { touched = false }

    /** A finger is down on the player standing open, where it can pull it down ([hold]). */
    private var holding by mutableStateOf(false)

    /**
     * A finger is down on the player standing open, and pulled down it takes the player with it ([playerTouch]): what goes with
     * the way is the picture it is on it from here on ([pictured]), the pages under it too if they are not yet. Made on the
     * first step of the pull, they held up its first two frames for 60 to 73 ms each (docs/STUTTER_ROUND4_PLAN.md V4). The
     * player waits for nothing: it is the finger's. [letGo] as the finger is lifted, or has turned out to be something else's.
     */
    fun hold() {
        if (holding || open.value < 1f || open.isRunning || com.oneuibook.siren.next.look.Without.AHEAD.now) return
        before(by = "finger")
        pagesWere = pagesKept; holding = true
        if (keeping) pagesKept = true
        scope.launch {
            val m = com.oneuibook.siren.next.ci.FrameStats.moveBegan("player held ready")
            try { repeat(2) { withFrameNanos { } } } finally { com.oneuibook.siren.next.ci.FrameStats.moveEnded(m) }
        }
    }
    fun letGo() { holding = false }

    /** The pages under the player standing open are drawn, unseen, and stay the picture they are on its way ([keepPages]). */
    var pagesKept by mutableStateOf(false)
        private set
    /** [keepPages] runs, and the player stands open. */
    private var keeping = false
    /** They wait for the window to stand still. */
    val pagesWait = PagesWait(this)

    /**
     * Runs while the player is on the screen over the pages: once it stands open and nothing moves, they are drawn under it
     * ([pagesKept]) and stay so until it leaves. They were drawn for the first time as it was asked to shut, and it waited
     * for them for as long as it may ([ready]; docs/STUTTER_ROUND3_PLAN.md U2). As the window becomes another they are drawn
     * no more until they have been made for that one ([pagesWait]), and then on a frame after it.
     */
    suspend fun keepPages() {
        try {
            snapshotFlow { (open.value >= 1f) to pagesWait.asked }.collectLatest { (stands, waits) ->
                if (!stands || pagesWait.on) pagesKept = false
                keeping = stands && PAGES_AS_PICTURES
                if (!keeping || waits || pagesKept) return@collectLatest
                do Moving.rest() while (!Moving.resting)
                repeat(2) { withFrameNanos { } }
                pagesKept = true
            }
        } finally { pagesKept = false; keeping = false }
    }

    /** (a panel the pane goes with is as slow as the pane: that is what moves most then, and its share is the panel's progress, 12-27) */
    private fun springOf(a: Animatable<Float, *>) = if (a === asideLayerUp || a === asideInfoUp || a === asideUp || (a === sheet || a === lyrics) && lines?.goes?.invoke(a) != true) PANEL_SPRING else PLAYER_SPRING

    // What a finger has hold of, and where the finger has it. The value itself follows a little later ([dragTo]'s launch):
    // when a frame is late, the last moves and the lift come in together, and the value is still where it was before them
    // (3.16.0's update check: the song info pulled two thirds of the way up fell back down).
    private var held: Animatable<Float, *>? = null
    private var heldAt = 0f
    /** It was open, or on its way there, as the finger took it. */
    private var heldOpen = false

    /** Where [a] is asked to be: where the finger has it, else its value. */
    fun at(a: Animatable<Float, *>): Float = if (held === a) heldAt else a.value
    /** A finger has [a]. */
    internal fun has(a: Animatable<Float, *>) = held === a

    /** A finger moved [a] by [delta] (progress units). */
    fun drag(a: Animatable<Float, *>, delta: Float): kotlinx.coroutines.Job = dragTo(a, at(a) + delta)

    /** A finger has [a] at [to]. */
    fun dragTo(a: Animatable<Float, *>, to: Float): kotlinx.coroutines.Job {
        val there = to.coerceIn(0f, 1f)
        if (held !== a) heldOpen = a.targetValue >= 1f
        if (a === open && there > 0f) handOver()
        held = a; heldAt = there
        com.oneuibook.siren.next.ci.FrameStats.moveTouched(nameOf(a, null))
        Moving.step()
        return scope.launch { a.snapTo(there) }
    }

    /** The finger let go at [velocity] (progress units a second): to the end it was flung to, else the nearer one. */
    fun release(a: Animatable<Float, *>, velocity: Float): kotlinx.coroutines.Job {
        val to = Settle.target(at(a), velocity)
        // (the song info or the queue pulled up by hand and let go on its way up is opened as a tap opens it; one that was up
        // already, pulled down a little and let go, only goes back)
        if (a === sheet && to >= 1f && !(held === a && heldOpen)) grow(sheet, from = 0)
        if (a === asideUp && to <= 0f) { asideFalls = true; shutAside() }
        if (a === asideLayerUp && asideOpen != null) asideHolds(if (to > 0f) asideLayer else SideTab.NOW)
        return run(a, to, velocity)
    }

    fun toggleLyrics() {
        if (pick(Panel.LYRICS) || besideInFull(Panel.LYRICS)) return
        // (b32, user "가사 안눌림": beside the cover the queue has the lyrics' place, so its lyrics button gives the place
        // back, old setPanel(1): the lyrics are there under the queue as it goes)
        if (onePane && sheet.targetValue > 0f) { scope.launch { lyrics.snapTo(1f) }; run(sheet, 0f); return }
        val to = if (lyrics.targetValue > 0.5f) 0f else 1f
        if (to == 1f) grow(lyrics)
        runLyrics(to)
    }

    /**
     * Settings > 화면 (user 12-13 "폴드에서도 가사, 곡정보, 다음재생 누를때 자동확장 이거 옵션으로"): the player beside the
     * pages takes the whole window as its lyrics, song info or queue is opened; the screen sets it (the split, the
     * setting on). Closing them leaves the player as wide as it is, but on the tablet ([lines]).
     */
    var growForPanel = false

    /** The tablet's split, its handle resting on lines (docs/DESIGN.md §9). */
    class Lines(
        /** The player is in its own place, where it rests alone, or on its way back there. */
        val atFirst: () -> Boolean,
        /** There, the lyrics or the sheet is about to open: its pane widens to 2/3 with it, where it does. */
        val toSecond: (Animatable<Float, *>) -> Unit,
        /** The pane is as wide as that one is open. */
        val goes: (Animatable<Float, *>) -> Boolean = { false },
    )

    /**
     * Set by the screen where the split has them. There [growForPanel] goes one step an opening (user 12-23 "태블릿에서 자동
     * 전체화면 켜면 한단계씯이 아니라 한번에 전체로 가네", "ㅇㅇㅇ" to its own place → 2/3 → the whole window), what is open staying beside
     * what opens in the whole window; closing it again takes the step back ([stepBack]; the first step is the screen's).
     */
    var lines: Lines? = null
    /** How many panels were open when one more took the whole window (null: none did, or a finger moved the handle since). */
    private var grownFrom by mutableStateOf<Int?>(null)

    /** How many panels are open, or on their way in. */
    val openPanels: Int get() = listOfNotNull(first(), second.takeIf { secondStays }).size

    /** How many are left with [a], the lyrics or the sheet, shut. */
    private fun left(a: Animatable<Float, *>): Int =
        (if (a !== lyrics && lyrics.targetValue > 0.5f || a !== sheet && sheet.targetValue > 0.5f) 1 else 0) + if (secondStays) 1 else 0

    /** [a], the lyrics or the sheet, is about to open: the player beside the pages widens with it where it is asked to. */
    private fun grow(a: Animatable<Float, *>, from: Int = openPanels) {
        if (expand.targetValue >= 0.5f) return
        val l = lines
        if (l != null && l.atFirst()) { l.toSecond(a); return }
        if (!growForPanel) return
        if (l != null) grownFrom = from
        run(expand, 1f)
    }

    /**
     * With [lines], the player at 2/3 and another panel open: the whole window, [p] beside it there. One movement (user 12-27
     * "자동전개할때 너무 팍팍 바뀌는데"): the second pane is as far in as the window is the whole one, [secondIn]. It waited for
     * that to be over, and the window for it as it closed.
     */
    private fun besideInFull(p: Panel): Boolean {
        val l = lines ?: return false
        val f = first() ?: return false
        if (!growForPanel || f == p || expand.targetValue >= 0.5f || l.atFirst()) return false
        grownFrom = openPanels
        second = p
        scope.launch { pane2.snapTo(1f) }
        run(expand, 1f)
        return true
    }

    /** With [left] panels left open there, the whole window that was taken for one more goes back, all in it with it. */
    private fun stepBack(left: Int): Boolean {
        val from = grownFrom ?: return false
        if (left > from || expand.targetValue <= 0.5f) return false
        run(expand, 0f)
        return true
    }

    /** A finger has the handle, or the window is another: how wide the player is from here on is not an opening's doing. */
    fun forgetGrown() { grownFrom = null }

    fun runLyrics(to: Float) = run(lyrics, to)

    /** What the sheet shows: the song info (true) or the queue (old NowPlaying.sheetInfo). */
    var info by mutableStateOf(was?.info == true)

    /**
     * The queue and the song info open beside the cover, not as a sheet over it (two columns: old `wide`, one pane at a
     * time; the screen sets it). There the queue opened from the lyrics took their place for good (old setPanel(2)): it
     * closes to the player, not back to the lyrics; the song info swiped up over the queue closes back to the queue (old
     * showWideInfo(false)). Ally QA 12-06, 폴드 울트라 unfolded: after the lyrics' ☰, Back in Next showed the lyrics again.
     */
    var onePane = false
    private var infoOverQueue = was?.infoOverQueue == true

    // ---- the tablet's full window on its side: a second pane beside the first (old TABLET_PANES, user 12-03 16:35 KST:
    // "10 전부 플레이어일때 옆에 띄우는거 / 세가지 / 가사 곡정보 다음재생", "두개 띄워서 1:1:1도 되고", "두개만 띄울땐 4:6").
    // Another pane's way in opens it on the right (cover, first and second a third each); the same one again closes its
    // pane (the second moves over into the first's place); with two open a third kind replaces the second; Back closes
    // the second first; leaving the full window keeps the first only.

    /** The window is the tablet's full one on its side (old tabletFull), or on its way there or back; the screen sets it. */
    var panes = false
    /** What the second pane holds (old panel2); null: none. */
    var second by mutableStateOf(was?.second)
        private set
    /** How far the second pane is in: its own way in the whole window, and no further than that is there. */
    val secondIn: Float get() = minOf(pane2.value, expand.value)
    /** The second pane is there to stay: not on its way out, by itself or with the whole window. */
    private val secondStays: Boolean get() = second != null && pane2.targetValue > 0.5f && !goesBack
    /** The whole window is on its way back to the split. */
    private val goesBack: Boolean get() = expand.targetValue < 0.5f && expand.value > 0f
    /** The second pane's content coming in over another kind's (old: a 260 ms fade, nothing moves). */
    val swap = Animatable(1f)

    /** The first pane (old panel): the lyrics, or the queue / song info where the sheet is a pane. */
    private fun first(): Panel? = when {
        sheet.targetValue > 0.5f -> if (info) Panel.INFO else Panel.QUEUE
        lyrics.targetValue > 0.5f -> Panel.LYRICS
        else -> null
    }

    private fun runPane2(to: Float, end: () -> Unit = {}) = scope.launch {
        go(pane2, to)
        end()
    }

    /**
     * A pane asked for on the tablet's full window with a pane open (old pickPane): true when it was taken here, false
     * when the caller does what it always did (one pane: it closes, or none: it opens).
     */
    private fun pick(p: Panel): Boolean {
        val f = first()
        // (on its way back to the split nothing opens beside the first there: [besideInFull] turns it round)
        if (!panes || f == null || goesBack) return false
        // (the song info has no button: a swipe up asks for it again while it is up, and nothing changes)
        if (p == Panel.INFO && (f == p || second == p)) return true
        if (p == f) {
            // the first closes: the second moves over into its place, the cover's column back to TABLET_ONE_PANE (4 : 6)
            val q = second ?: return false
            second = null
            scope.launch {
                if (q == Panel.LYRICS) { lyrics.snapTo(1f); sheet.snapTo(0f) }
                else { info = q == Panel.INFO; infoOverQueue = false; sheet.snapTo(1f); lyrics.snapTo(0f) }
            }
            if (!stepBack(1)) runPane2(0f)
            return true
        }
        if (p == second) { if (secondStays) closeSecond() else runPane2(1f); return true }
        val replace = second != null && pane2.value >= 0.999f
        second = p
        if (replace) scope.launch { swap.snapTo(0f); swap.animateTo(1f, tween(260)) }
        else runPane2(1f)
        return true
    }

    /**
     * The second pane goes out to the right edge, the first and the cover widening back to TABLET_ONE_PANE (old closePane2), or
     * with the whole window that was taken for it.
     */
    private fun closeSecond() {
        val was = second ?: return
        if (stepBack(1)) return
        runPane2(0f) { if (second == was && pane2.value <= 0.001f) second = null }
    }

    /** No second pane, at once: the window is no longer the tablet's full one (old dropPane2Now). */
    fun dropSecond() {
        if (second == null && pane2.value == 0f) return
        second = null
        scope.launch { pane2.snapTo(0f) }
    }

    /** The queue, up; once it is, on two columns the lyrics under it are closed (nothing of them shows by then). */
    private fun queueUp() {
        if (besideInFull(Panel.QUEUE)) return
        // (old setPanel(2): the queue asked for as the first while it is the second moves over)
        if (second == Panel.QUEUE) dropSecond()
        info = false
        grow(sheet)
        val up = run(sheet, 1f)
        if (onePane && lyrics.targetValue > 0f) scope.launch { up.join(); if (sheet.value > 0.99f && !info) lyrics.snapTo(0f) }
    }

    /**
     * The strip's text (old queueText): up with the queue (a tap raises what plays now, user 12-01 "곡정보 터치로
     * 올라와지는거 하지 말랬는데"; on two columns the queue beside the cover too, old pickPane(2)); with the song info up,
     * over to the queue; with the queue up, down.
     */
    fun toggleSheet() {
        if (pick(Panel.QUEUE) || besideInFull(Panel.QUEUE)) return
        if (sheet.targetValue > 0.5f) { if (info) info = false else run(sheet, 0f); return }
        queueUp()
    }

    /** The strip beside its text (old toggleSheet): up with the queue; up already, with either, down. */
    fun sheetUpOrDown() {
        if (pick(Panel.QUEUE)) return
        if (sheet.targetValue > 0.5f) { run(sheet, 0f); return }
        queueUp()
    }

    /** The queue, up where it is not (two columns: a swipe up that began on the strip, b42). */
    fun queueBySwipe() {
        if (second == Panel.QUEUE || first() == Panel.QUEUE) return
        toggleSheet()
    }

    /** The song info, up (two columns: a swipe up, old showWideInfo). */
    fun openInfo() {
        if (pick(Panel.INFO) || besideInFull(Panel.INFO)) return
        if (!info) infoOverQueue = sheet.targetValue > 0.5f
        info = true
        grow(sheet)
        run(sheet, 1f)
    }

    /** The queue, up and staying up (⋮, the widget, the button that stands for the strip): on the tablet's full window beside what is open. */
    fun openQueue() {
        if (panes && (second == Panel.QUEUE || first() == Panel.QUEUE)) return
        if (!pick(Panel.QUEUE)) queueUp()
    }

    // ---- beside the pages with the player down ([SidePane]): the cover, always, and over it, one at a time, the lyrics, the queue or the
    // song's info (user 2027-01-02 20:45 KST "전개 버튼 누르면 기본 패널인채 열리고", "가사랑 재생중 추가 클릭으로 켜지는거지", "패널 끄면 같이 꺼지고")

    /** The window has the place for it ([PlayBar.on]); the screen sets it. */
    var asideFits by mutableStateOf(false)
    /** The user has it open, whether it stands there now or not (another window, no song): told on to be kept ([asideKept]). */
    var asideWanted by mutableStateOf(false)
        private set
    /** What of it is open: the lyrics or the queue over the cover, or [SideTab.NOW], the cover alone. */
    var asideHas by mutableStateOf(SideTab.NOW)
        private set
    /** What lies over the cover ([asideLayerUp]), or lay there last: it is still there on its way down. */
    var asideLayer by mutableStateOf(SideTab.LYRICS)
        private set
    /** The song's info stands over that, or is on its way there. */
    val asideInfo: Boolean get() = asideInfoUp.targetValue > 0.5f
    /** What is open there; null: nothing, or on its way out. */
    val asideOpen: SideTab? get() = asideHas.takeIf { aside.targetValue > 0.5f }
    /** Back closes it before anything of the pages: it is open where the user sees it. */
    val asideFirst: Boolean get() = asideFits && asideOpen != null && open.targetValue <= 0f
    /** It was pulled down and let go: until [aside] is at an end it goes down, and the page comes over it, in place of out past the window's edge. */
    var asideFalls by mutableStateOf(false)
        private set
    /** Who keeps [asideWanted] and [asideHas] for the next time. */
    var asideKept: ((Boolean, SideTab) -> Unit)? = null

    /**
     * Opens it at [p], or brings [p] there: the lyrics or the queue rise over the cover, one in the other's place where one is up, and go
     * down from it again ([SideTab.NOW]). It comes in with them up already, and they are up at once under the song's info, which goes.
     */
    fun openAside(p: SideTab) {
        val unseen = aside.value <= 0f || at(asideInfoUp) >= 1f
        if (!asideWanted) { asideWanted = true; moves++ }
        asideHolds(p)
        if (aside.value <= 0f) put(asideInfoUp, 0f) else if (at(asideInfoUp) > 0f) showAsideInfo(false)
        val up = if (p == SideTab.NOW) 0f else 1f
        if (unseen) put(asideLayerUp, up) else run(asideLayerUp, up)
        run(aside, 1f)
        if (at(asideUp) < 1f) run(asideUp, 1f)
    }
    private fun asideHolds(p: SideTab) {
        if (asideHas != p) moves++
        asideHas = p
        if (p != SideTab.NOW) asideLayer = p
        asideKept?.invoke(asideWanted, p)
    }

    /**
     * [p]'s own place on the row. The lyrics' button, or the queue's: on, and pressed again off, back at the cover; it does not shut the
     * panel. The cover's: back at that from whatever lies over it, and from the cover alone it does.
     */
    fun toggleAside(p: SideTab) { if (asideOpen != p || asideInfo) openAside(p) else if (p != SideTab.NOW) openAside(SideTab.NOW) else shutAside() }
    /** The panel's own button: opens it at the cover, and shuts it with whatever lies over that. */
    fun toggleSide() { if (asideOpen != null) shutAside() else openAside(SideTab.NOW) }

    /** What lies over the cover goes with it, and is not there the next time. */
    fun shutAside() { if (asideWanted) moves++; asideWanted = false; asideHolds(SideTab.NOW); run(aside, 0f) }

    fun showAsideInfo(on: Boolean) { run(asideInfoUp, if (on) 1f else 0f) }

    /** Back: one step, as a pull down is one. The song's info first, then the lyrics or the queue, then the panel. */
    fun asideBack() { if (asideInfo) showAsideInfo(false) else if (asideHas != SideTab.NOW) openAside(SideTab.NOW) else shutAside() }

    /** As it was left the last time ([wanted], [has]); it stands there with the first song. */
    fun asideWas(wanted: Boolean, has: SideTab) {
        asideWanted = wanted; asideHas = if (wanted) has else SideTab.NOW
        if (asideHas != SideTab.NOW) asideLayer = asideHas
        put(asideLayerUp, if (asideHas == SideTab.NOW) 0f else 1f)
    }

    /** It stands there while there is a [song] to it; at once where nothing was seen without it. */
    suspend fun asideStands(song: Boolean, atOnce: Boolean) {
        val to = if (song && asideWanted) 1f else 0f
        if (aside.targetValue == to) return
        if (atOnce) { asideFalls = false; asideUp.snapTo(1f); aside.snapTo(to) } else run(aside, to)
    }

    /** The player is about to come up over it: the lyrics or the queue open there are open in the player from the start. */
    private fun handOver() {
        val p = asideOpen ?: return
        if (!asideFits || open.value > 0f || open.targetValue > 0f) return
        scope.launch { take(p, false) }
    }
    private suspend fun take(p: SideTab, withInfo: Boolean) {
        dropSecond(); info = withInfo; infoOverQueue = withInfo && p == SideTab.QUEUE
        lyrics.snapTo(if (p == SideTab.LYRICS) 1f else 0f); sheet.snapTo(if (p == SideTab.QUEUE || withInfo) 1f else 0f)
    }

    // ---- as the window becomes another one ([Passages])

    /** Where [open] and [expand] were last sent, and how often anything but a passage has sent them, or the side panel, somewhere else. */
    private var openEnd = if (was?.open ?: open) 1f else 0f
    private var expandEnd = if (was?.expand == true) 1f else 0f
    internal var moves = 0
        private set
    /** The player is there, or on its way; under a finger, more than half of it. */
    internal val up: Boolean get() = if (has(open)) heldAt >= 0.5f else open.targetValue > 0f
    /** On a split: over the whole window. */
    internal val wide: Boolean get() = if (has(expand)) heldAt >= 0.5f else expand.targetValue >= 0.5f
    /** What is open in the player itself, and the song's info there. */
    internal val ownTab: SideTab get() = if (sheet.targetValue > 0.5f && !info) SideTab.QUEUE else if (lyrics.targetValue > 0.5f) SideTab.LYRICS else SideTab.NOW
    internal val ownInfo: Boolean get() = sheet.targetValue > 0.5f && info

    /**
     * All of it stands as [at] says for a window [shape], at once: in the frame it is asked for, where nothing of it was moving, else in the next.
     * [song]: the panel has something to show. [handed]: what the panel had open is open in the player now.
     */
    internal fun stand(at: Standing, shape: Passage.Shape, song: Boolean, handed: Boolean) {
        val pages = at.seen == Seen.PAGES
        openEnd = if (pages) 0f else 1f
        put(open, openEnd)
        // (on the other windows it says nothing, and what it was is there for the way back)
        if (shape == Passage.Shape.SPLIT) { expandEnd = if (at.seen == Seen.WHOLE) 1f else 0f; put(expand, expandEnd) }
        if (handed) scope.launch(start = CoroutineStart.UNDISPATCHED) { take(at.tab, at.info) }
        if (shape == Passage.Shape.SIDE && pages && at.panel) {
            if (!asideWanted || asideHas != at.tab) { asideWanted = true; asideHolds(at.tab) }
            put(asideLayerUp, if (at.tab == SideTab.NOW) 0f else 1f)
            put(asideInfoUp, if (at.info) 1f else 0f)
        }
        asideFalls = false; put(asideUp, 1f)
        put(aside, if (shape == Passage.Shape.SIDE && song && asideWanted) 1f else 0f)
    }

    /** [a] is at [to] at once: in the frame it is asked for, where nothing of it was moving, else in the next. */
    private fun put(a: Animatable<Float, *>, to: Float) {
        if (held === a) held = null
        if (a.value != to || a.targetValue != to || a.isRunning) scope.launch(start = CoroutineStart.UNDISPATCHED) { a.snapTo(to) }
    }

    /**
     * The lyrics' ☰: on the tablet's full window the queue beside them, and gone again, as the queue's own lyrics capsule
     * does for the lyrics (user 12-23 "가사 펼치고재생중들어가면 삼분할이 아니라대체됨"; it was old `if (panel == 1)
     * setPanel(2)`: the queue took the lyrics' place, and nothing at all while the lyrics were the second pane, "안눌림").
     * Elsewhere the queue takes the lyrics' place.
     */
    fun lyricsQueue() { if (!pick(Panel.QUEUE)) queueUp() }

    /**
     * Back: the sheet, then the lyrics, then the full window, then the player. False when nothing was open.
     * (Old MainActivity.onBackPressed: the split closes too, np.close, once the pages beside it are on their first page,
     * which have Back before this. Ally QA 12-06, the tablet: Next's Back did nothing in the split.)
     */
    fun back(split: Boolean): Boolean = when {
        backStep() -> true
        split && expand.targetValue > 0f -> { run(expand, 0f); true }
        open.targetValue > 0f -> { run(open, 0f); true }
        else -> false
    }

    /** The whole player goes, from wherever it stands, with all that is open in it. */
    fun shut() {
        dropSecond(); forgetGrown()
        run(sheet, 0f); runLyrics(0f); run(expand, 0f); run(open, 0f)
    }

    /** Something inside the player is open that Back closes before anything else (old NowPlaying.backStep's panes). */
    val inner: Boolean get() = second != null || sheet.targetValue > 0f || lyrics.targetValue > 0f

    /**
     * Old NowPlaying.backStep: the second pane, the sheet (the song info over the queue first), the lyrics. It comes
     * before the pages' own Back (b32, user "가사에서 뒤로 가기 하고 싶은데 설정만 뒤로 가짐": in the split, with Settings
     * open beside the lyrics, Back went through Settings' pages and never reached the lyrics).
     */
    fun backStep(): Boolean = when {
        // (gone with the whole window already on its way back: what Back closes next is the first)
        second != null && !goesBack -> { closeSecond(); true }
        sheet.targetValue > 0f -> { if (onePane && info && infoOverQueue) info = false else run(sheet, 0f); true }
        lyrics.targetValue > 0f -> { runLyrics(0f); true }
        else -> false
    }

    companion object {
        /** One Ui-like ease: quick start, long soft end. */
        val EASE = CubicBezierEasing(0.22f, 0.25f, 0f, 1f)
        /** The small movements of buttons, menus and names (docs/SMALL_MOTION_PLAN.md): one that arrives, one that leaves. */
        val OUT = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
        val IN = CubicBezierEasing(0.4f, 0f, 1f, 1f)
        /** (held between its ends: a let-go faster than its spring needs stops there, never past) */
        private fun way(at: Float) = Animatable(at).apply { updateBounds(0f, 1f) }

        /**
         * Let go or tapped (docs/CIDER_MOTION_PLAN.md 6, user 12-23 "애니메이션 쫀쫀함이 너무 달라"): critically damped, no way
         * past the end, at rest once within half a pixel of it (0.0005 of about 500dp). The queue / info sheet and the lyrics
         * as stiff as measured on the user's recording of Cider: 99 % of the way in 242 ms.
         */
        val PANEL_SPRING = spring(dampingRatio = 1f, stiffness = 750f, visibilityThreshold = 0.0005f)
        /** The player itself, the full window and the second pane: as long as they took before (99 % in 332 ms). */
        val PLAYER_SPRING = spring(dampingRatio = 1f, stiffness = 400f, visibilityThreshold = 0.0005f)
        /** The lyrics page's controls leaving and coming back (plan §1: 300 ms out, 200 ms in). */
        const val CONTROLS_OUT_MS = 300
        const val CONTROLS_IN_MS = 200
        private const val VIDEO_OUT_MS = 420
        private const val VIDEO_IN_MS = 320
        /** What the player drawn ahead shows of itself ([ahead]): one step of 255, which is drawn and which no eye sees. */
        const val AHEAD_ALPHA = 1f / 255f
        /** How long the pictures made for a finger on the music bar stay once it has left without a way ([drawAhead]). */
        const val KEEP_NS = 300_000_000L
        /** The longest wait after the tap; then the player goes as it is ([ready]; docs/PLAYER_STUTTER_PLAN.md T1, the plan's pick). */
        const val LIMIT_NS = 100_000_000L
    }
}

/** Where a let-go value goes and how long it takes (pure, tested). */
object Settle {
    const val FULL_MS = 420
    const val MIN_MS = 140
    /** A fling faster than this (progress a second) goes to the end it points at. */
    const val FLING = 1.2f

    fun target(value: Float, velocity: Float): Float = when {
        velocity > FLING -> 1f
        velocity < -FLING -> 0f
        else -> if (value >= 0.5f) 1f else 0f
    }

    fun durationMs(from: Float, to: Float): Int = maxOf(MIN_MS, (FULL_MS * abs(to - from)).toInt())
}
