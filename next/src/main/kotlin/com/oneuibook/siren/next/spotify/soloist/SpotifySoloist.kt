package com.oneuibook.siren.next.spotify.soloist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.InAppDevice
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.soloist.SoloistNow.Status
import com.oneuibook.siren.next.state.Quality
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** How long [SpotifySoloist] waits for things, in ms. */
class SoloistTimes(
    /** Until the player is ready to play. */
    val start: Long = 20_000,
    /** Until "nobody is signed in" is believed: the kept session takes a moment. */
    val login: Long = 5_000,
    /** Between the ends of a player and the next one. */
    val again: List<Long> = listOf(2_000, 10_000, 30_000),
    /** A player that was there this long ended for a new reason: its tries begin anew. */
    val steady: Long = 60_000,
    /** Between two looks for the player in the account's list of devices; after them one more now and then. */
    val looks: List<Long> = listOf(500, 1_000, 2_000, 4_000, 8_000),
    val looksLater: Long = 60_000,
    val pair: Long = 600_000,
    /** A command that got no answer, and what goes on without it. */
    val answer: Long = 1_500,
    /** Until a command's result is not waited for any longer. */
    val result: Long = 3_000,
)

/**
 * Spotify's own Soloist as this device's player of Spotify, which can bring lossless (docs/SOLOIST_PLAN.md for the PC,
 * docs/SOLOIST_PHONE_SIREN_PLAN.md for the phone): the program is the user's, runs beside Siren as long as Siren is signed in
 * to Spotify, and is told what to do through its socket on this device. Where it is and how it runs is the machine's side
 * ([host]). The songs themselves are asked for through Spotify's Web API, as for the web player. What it writes is not kept;
 * only its level is Siren's. On the window's thread but for what waits ([work]), what is said to the program ([mouth]) and
 * the level's steps ([steps]).
 */
open class SpotifySoloist(
    private val host: SoloistHost,
    /** Siren's own account: its devices as Spotify lists them. Asks the network. */
    private val devices: () -> List<Device>,
    private val signedIn: () -> Boolean,
    private val later: (ms: Long, () -> Unit) -> Unit,
    private val times: SoloistTimes = SoloistTimes(),
    /** The id Spotify gave this device last, kept over the app's ends: one it had before may still be listed under the same name. */
    private val lastId: Kept = object : Kept { override var id = "" },
) : InAppDevice, AutoCloseable {
    interface Kept { var id: String }

    interface Listener : InAppListener {
        /** [ready] or [hope] changed. */
        fun onChange() {}
        /** The player is gone; it was playing [left]. */
        fun onEnd(left: SdkState?) {}
        /** It is to go on, and has no song: a player begun anew. */
        fun onNothingLoaded() {}
        /** Soloist did not do [command] ("seek", "pause", …). */
        fun onRefused(command: String) {}
        /** [quality] changed, after the song it is of was told. */
        fun onQuality() {}
        /** [volume] changed. */
        fun onVolume() {}
        /** Soloist did not take the shuffle, or else the repeat, it was asked for. */
        fun onOptionRefused(shuffle: Boolean) {}
        /** It is [resting] from now on; [onEnd] is not told then. */
        fun onRest() {}
    }

    enum class Step {
        OFF, NO_FILE, NO_KEY, SIGNED_OUT,
        STARTING,
        /** Soloist has no account yet: the user picks it in Spotify's app. */
        PAIRING,
        /** It has one, but Siren's account does not list it. */
        NOT_LISTED,
        READY,
        /** It ended, and is started again in a moment; [trouble] says why. */
        AGAIN,
        /** It is not started again by itself; [trouble] says why. */
        FAILED,
    }

    var step by mutableStateOf(Step.OFF); private set
    var trouble by mutableStateOf<SoloistTrouble?>(null); private set
    /** What was wrong with what the user asked for last; null: all is well. */
    var refused by mutableStateOf<Pair<Job, SoloistTrouble>?>(null); private set
    enum class Job { FETCH, FILE, KEY, PAIR, ERASE }
    /** What the user asked for and is being done. */
    var job by mutableStateOf<Job?>(null); private set
    /** The part of the file that is here, 0–1, while [job] is [Job.FETCH]. */
    var fetched by mutableStateOf(0f); private set
    var hasFile by mutableStateOf(false); private set
    var hasKey by mutableStateOf(false); private set
    /** A newer file waits for the song to end. */
    var hasNew by mutableStateOf(false); private set
    var version by mutableStateOf<SoloistText.Version?>(null); private set
    /** What the song playing there comes in; null: not known, or nothing plays there. */
    var quality by mutableStateOf<Quality?>(null); private set
    /** The word of the last quality that was told, and its bits. */
    var lastTier by mutableStateOf<String?>(null); private set
    val daysLeft: Long? get() = version?.daysLeft(LocalDate.now())

    var listener: Listener = object : Listener {}

    /** The user's switch. */
    var on by mutableStateOf(false); private set
    /** [rest]: nobody needs it now. */
    private var idle = false
    /** It would run, but nobody needs it: no program is there, and [step] is what it was before. */
    var resting by mutableStateOf(false); private set

    private val work: ExecutorService = one("siren-soloist")
    private val mouth: ExecutorService = one("siren-soloist-say")
    private val net: ExecutorService = one("siren-soloist-fetch")
    private val steps = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "siren-soloist-level").apply { isDaemon = true } }

    // ---- the player that runs, or is to

    private class Run(val player: SoloistHost.Player) {
        @Volatile var socket: SoloistHost.Socket? = null
        /** All it said, put together on the socket's thread. */
        var heard = SoloistNow()
        private val over = AtomicBoolean()
        fun end() { if (over.compareAndSet(false, true)) { socket?.close(); player.close() } }
    }
    @Volatile private var run: Run? = null
    /** The one started last, before the window's thread has it: the app may close in between. */
    @Volatile private var begun: Run? = null
    /** One more for each start and each end: what an earlier player still says is not this one's. */
    @Volatile private var turn = 0
    private var now = SoloistNow()
    /** Which start in a row this is, from 0. */
    private var tries = 0
    private var readySince = 0L
    private var looks = 0
    /** The user asked for something that needs it to stand still. */
    private var held = false
    @Volatile private var closed = false

    final override var ready = false; private set
    final override var deviceId: String? = null; private set
    /** The id Spotify did not know any more. */
    private var lostId: String? = null
    /** What the last look at the account's devices brought, in numbers, for the report. */
    var looked: String? = null; private set
    /** What Spotify said that those of its name are ("Speaker", …), in that look. */
    var lookedKinds = ""; private set
    /** How often it was started again after it had ended, and how often it was put to [rest]. */
    var restarts = 0; private set
    var rests = 0; private set
    /** From a start until it was ready, in ms: the first time, and after the last [rest]. -1: not yet. */
    var firstTook = -1L; private set
    var wokeIn = -1L; private set
    private var startedAt = 0L
    private var woke = false
    /** Not [ready], but likely in a moment: its first start, or the first one after it ended while it was in use. */
    var hope = false; private set
    /** It begins anew with nothing wrong ([anew]): worth waiting for, also for a song that is asked for. */
    var renewing = false; private set
    override val running: Boolean get() = signedIn() && (ready || hope)
    override val failed: Boolean get() = false
    override val lastError: String? get() = trouble?.let { "soloist: ${it.kind} ${it.number}" }
    override val connectName: String get() = host.connectName

    private fun ms() = System.nanoTime() / 1_000_000

    /** Looks at what is on the disk, once at the app's start; [then] on the window's thread. */
    fun load(on: Boolean, then: () -> Unit) {
        this.on = on
        hope = on
        work.execute {
            runCatching { host.begin(); if (host.hasNew) host.swap() }
            seen()
            later(0) { loaded = true; follow(); then() }
        }
    }

    /** (on [work]) */
    private fun seen() {
        val (file, key, new) = Triple(host.hasProgram, host.hasKey, host.hasNew)
        later(0) { hasFile = file; hasKey = key; hasNew = new }
    }

    fun turn(on: Boolean) {
        this.on = on
        tries = 0
        follow()
    }

    /**
     * Nobody needs it now ([on]), or somebody does again: then it is started as at the app's start. The user's switch stands as
     * it is, and it is no fault: neither the tries nor [trouble] are touched. A machine that never says this has it run always.
     */
    fun rest(on: Boolean) {
        if (idle == on) return
        idle = on
        // (before [load] has looked, nothing is known of what it needs)
        if (loaded) follow()
    }
    private var loaded = false

    /** The account was signed in or out, or something the player needs has come or gone. */
    fun follow() {
        val lacks = when {
            closed || !on -> Step.OFF
            !signedIn() -> Step.SIGNED_OUT
            !hasFile -> Step.NO_FILE
            !hasKey -> Step.NO_KEY
            else -> null
        }
        when {
            lacks != null || held -> { resting = false; stop(hopeful = lacks == null && job == Job.FILE); if (lacks != null) { step = lacks; trouble = null }; listener.onChange() }
            idle -> if (!resting) { resting = true; if (step !in RESTS) rests++; stop(hopeful = ready || hope, told = false); listener.onRest(); listener.onChange() }
            resting || step in RESTS -> { woke = resting && step !in RESTS; resting = false; start(0) }
        }
    }

    /** The user says so: once more from the top. */
    fun tryAgain() {
        if (held || resting) return
        if (step == Step.NOT_LISTED) { looks = 0; step = Step.STARTING; find(turn); return }
        stop()
        step = Step.OFF
        follow()
    }

    /** What the program is started with is another now: one that runs ends and begins anew (true), and a song that plays is to go on. */
    protected fun anew(): Boolean {
        if (held || closed || resting || step in RESTS) return false
        stop(hopeful = true)
        renewing = true
        start(0)
        return true
    }

    /** Spotify evens out how loud its songs are, or leaves them as they come. Soloist takes that only as it starts: true when one that runs begins [anew]. */
    fun even(on: Boolean): Boolean {
        if (on == host.leveled) return false
        host.leveled = on
        return anew()
    }

    private fun start(nth: Int) {
        tries = nth
        looks = 0
        startedAt = ms()
        val mine = ++turn
        now = SoloistNow()
        step = if (nth == 0) Step.STARTING else Step.AGAIN
        if (nth == 0) { hope = true; trouble = null }
        listener.onChange()
        work.execute { launch(mine) }
        later(times.start) {
            if (mine != turn || ready) return@later
            if (now.loggedIn == null) ended(SoloistTrouble(SoloistTrouble.Kind.SILENT))
            // (Spotify does not say whether it is listed: it may stay, and is not waited for)
            else if (hope) { hope = false; listener.onChange() }
        }
    }

    /** (on [work]) */
    private fun launch(mine: Int) {
        if (version == null) host.version()?.let { v -> later(0) { version = v } }
        val p = try { host.play() } catch (e: IOException) {
            val why = if (!host.hasProgram) SoloistTrouble(SoloistTrouble.Kind.GONE) else SoloistTrouble(SoloistTrouble.Kind.BLOCKED, SoloistText.refused(e))
            later(0) { if (mine == turn) { hasFile = host.hasProgram; ended(why) } }
            return
        }
        val r = Run(p)
        begun = r
        if (closed) return r.end()
        later(0) {
            if (mine != turn) { if (closed) r.end() else work.execute(r::end); return@later }
            run = r
            level.again()
        }
        thread(name = "siren-soloist-out", isDaemon = true) {
            val exit = p.drain()
            later(0) { if (mine == turn) ended(SoloistTrouble(if (exit == SoloistText.OLD) SoloistTrouble.Kind.OLD else SoloistTrouble.Kind.ENDED, exit)) }
        }
        val until = ms() + times.start
        while (p.exit == null && ms() < until && mine == turn && !closed) {
            r.socket = p.socket(said = { text ->
                val next = r.heard.hears(text, System.currentTimeMillis())
                if (next !== r.heard) { r.heard = next; later(0) { if (mine == turn) hears(next) } }
                else SoloistControls.answer(text)?.let { command -> later(0) { if (mine == turn) answered(command) } }
            }, gone = { later(0) { if (mine == turn) ended(SoloistTrouble(SoloistTrouble.Kind.CUT)) } })
            if (r.socket != null) return
            Thread.sleep(LOOK_MS)
        }
    }

    /** The player that ran is gone, or never came: [why]. It is started again a few times, but for a reason that stays. */
    private fun ended(why: SoloistTrouble) {
        // (one that begins anew may not like what it is started with: it is given the same tries)
        val was = ready || renewing
        if (ready && ms() - readySince > times.steady) tries = 0
        stop(hopeful = was && why.kind != SoloistTrouble.Kind.OLD)
        trouble = why
        val stays = why.kind in setOf(SoloistTrouble.Kind.OLD, SoloistTrouble.Kind.BLOCKED, SoloistTrouble.Kind.GONE)
        val wait = times.again.getOrNull(tries).takeIf { !stays }
        step = if (wait == null) Step.FAILED else Step.AGAIN
        if (wait != null) { val mine = turn; later(wait) { if (mine == turn) { restarts++; start(tries + 1) } } }
        listener.onChange()
    }

    /** Ends the player, if there is one; [hopeful]: another one comes in a moment. [told]: that it is gone is said. */
    private fun stop(hopeful: Boolean = false, told: Boolean = true) {
        turn++
        val r = run
        run = null
        ready = false
        hope = hopeful
        renewing = false
        quality = null
        rising = 0; quietPause = false; skips.drop()
        repeatTo = null; volumeTo = -1
        controls.drop()
        if (r != null) work.execute(r::end)
        val was = now
        now = SoloistNow()
        if (told && was.active) listener.onEnd(was.playing())
    }

    // ---- what it says

    private fun hears(n: SoloistNow) {
        val was = now
        now = n
        if (n.volume != was.volume && n.volume >= 0 && !passes(n.volume)) {
            volumeTo = -1
            run?.player?.volume(n.volume)
            listener.onVolume()
        }
        // (its own level alone: nothing of what it plays)
        if (n.volume != was.volume && n.copy(volume = was.volume) == was) return
        SoloistControls.change(was, n, System.currentTimeMillis())?.let(controls::changed)
        if (n.loggedIn != was.loggedIn) n.loggedIn?.let { run?.player?.account(it) }
        if (n.loggedIn == true) { if (was.loggedIn != true) { looks = 0; find(turn) } }
        else if (n.loggedIn == false) {
            if (was.loggedIn == true) lost(Step.PAIRING, was)
            else if (was.loggedIn == null) { val mine = turn; later(times.login) { if (mine == turn && now.loggedIn == false) lost(Step.PAIRING, now) } }
        }
        val q = if (n.active && n.status != Status.IDLE) n.quality() else null
        val other = q != quality
        if (other) quality = q
        if (q != null) lastTier = n.tierWord + (q.bits.takeIf { it > 0 }?.let { " $it bit" } ?: "")
        tells(was.active)
        if (other) listener.onQuality()
    }

    /** What it plays, handed on once Spotify's id for it is known: before that nobody can tell it from another device. */
    private fun tells(wasActive: Boolean) {
        if (now.repeat == repeatTo) repeatTo = null
        val s = now.state(System.currentTimeMillis())?.let { it.copy(repeatMode = repeatTo ?: it.repeatMode) }
        run?.player?.watch(s != null && !s.paused)
        if (s != null && s.paused && quietPause) later(REST_MS, ::loudAgain)
        if (now.status == Status.PLAYING && s != null) { skips.runs(s); if (rising > 0) rise() }
        if (!ready) return
        if (s != null) listener.onState(s) else if (wasActive) listener.onNoState()
        if (s?.paused != false && hasNew) { val mine = turn; later(REST_MS * 5) { if (mine == turn) takeNew() } }
    }

    /** It runs but cannot be used; it had come to [was]. */
    private fun lost(to: Step, was: SoloistNow) {
        if (step == to) return
        val used = ready && was.active
        ready = false
        hope = false
        step = to
        if (used) listener.onEnd(was.playing())
        listener.onChange()
    }

    private fun SoloistNow.playing(): SdkState? = state(System.currentTimeMillis())?.takeIf { !it.paused }

    /** Looks for this device among Siren's account's. */
    private fun find(mine: Int) {
        if (mine != turn || now.loggedIn != true) return
        work.execute {
            val all = runCatching(devices).getOrNull()
            later(0) { if (mine == turn && now.loggedIn == true && !ready) found(all) }
        }
    }

    private fun found(all: List<Device>?) {
        val named = all.orEmpty().filter(::isThis)
        looked = all?.let { "devices ${it.size}, of its name ${it.count { d -> d.name == connectName }}, usable ${named.size}" } ?: "no answer"
        lookedKinds = all.orEmpty().filter { it.name == connectName }.joinToString { it.type.filter(Char::isLetter).take(20) }
        val d = named.firstOrNull { now.active && it.active } ?: named.firstOrNull { it.id == lastId.id && it.id != lostId }
            ?: named.firstOrNull { it.id != lostId } ?: named.firstOrNull()
        if (d == null) {
            val mine = turn
            val wait = times.looks.getOrNull(looks)
            looks++
            // (Spotify that did not answer says nothing about the account)
            if (wait == null && all != null) lost(Step.NOT_LISTED, now)
            later(wait ?: (times.looksLater * (looks - times.looks.size).coerceAtMost(10))) { find(mine) }
            return
        }
        isAt(d)
    }

    /**
     * Whether [d] is this player: no other device of the account has its name ([connectName]), and Siren's web player, which
     * has it too, is a "Computer". Its id may hold more than letters and digits (12-24, the user's PC: Siren took its own
     * Soloist for somebody else's device); it only goes to Spotify's Web API, never into a page.
     */
    private fun isThis(d: Device) = d.name == connectName && !d.type.equals("Computer", true) &&
        d.id.length in 1..256 && d.id.none { it.isWhitespace() || it.isISOControl() }

    /** Spotify said that the account plays on [d]: when that is this player, it need not be looked for any longer. */
    fun meets(d: Device) { if (!ready && now.loggedIn == true && now.active && isThis(d)) isAt(d) }

    private fun isAt(d: Device) {
        if (lastId.id != d.id) lastId.id = d.id
        deviceId = d.id
        ready = true
        hope = false
        readySince = ms()
        (readySince - startedAt).let { if (woke) wokeIn = it else if (firstTook < 0) firstTook = it }
        woke = false
        step = Step.READY
        trouble = null
        listener.onChange()
        listener.onReady(d.id)
        if (now.active) tells(true)
    }

    // ---- what the user gives and takes, on the page

    /** [what] with the player at rest. */
    private fun hold(what: Job, then: () -> Unit) {
        if (job != null) return
        job = what
        refused = null
        held = true
        follow()
        work.execute { try { then() } finally { seen(); later(0) { job = null; held = false; step = Step.OFF; tries = 0; follow() } } }
    }

    private fun refuse(what: Job, t: SoloistTrouble?) { later(0) { refused = t?.let { what to it } } }

    /**
     * The newest file from Spotify's server, as the user has just pressed the button for it: nothing but a button calls this
     * (12-24 17:18 KST). What came is looked at while the player plays on, and taken as soon as that is quiet.
     */
    fun fetch() {
        if (job != null) return
        job = Job.FETCH
        refused = null
        fetched = 0f
        val going = host.fetch().also { fetching = it }
        var told = 0
        net.execute {
            val wrong = going.run { part ->
                val now = (part * 100).toInt()
                if (now != told) { told = now; later(0) { if (fetching === going) fetched = part } }
            }
            later(0) {
                if (fetching !== going) return@later
                fetching = null
                job = null
                if (wrong == null) take(Job.FETCH, host::takeFetched) else refused = Job.FETCH to wrong
            }
        }
    }
    private var fetching: SoloistHost.Fetching? = null
    /** The user does not want it any more: all is as before. */
    fun stopFetching() {
        val going = fetching ?: return
        fetching = null
        job = null
        going.stop()
        net.execute(host::dropFetched)
    }

    /** A program that [look] looks at and leaves for [SoloistHost.swap]; [asked]: how the user came by it. */
    protected fun take(asked: Job, look: () -> SoloistTrouble?) {
        if (job != null) return
        job = Job.FILE
        refused = null
        work.execute {
            val wrong = look()
            seen()
            later(0) { job = null; refused = wrong?.let { asked to it }; if (wrong == null && now.state(0)?.paused != false) takeNew() }
        }
    }

    private fun takeNew() {
        if (!hasNew || job != null || closed || now.state(0)?.paused == false) return
        hold(Job.FILE) {
            host.swap()
            val v = host.version()
            later(0) { version = v }
        }
    }

    /** False: [key] cannot be one. It goes into Soloist's own store once, and nothing of it stays here. */
    fun saveKey(key: String): Boolean {
        val line = SoloistText.keyLine(key) ?: return false
        if (job != null) { line.fill(0); return true }
        hold(Job.KEY) { try { refuse(Job.KEY, host.saveKey(line)) } finally { line.fill(0) } }
        return true
    }

    /** Waits for the user to pick the device in Spotify's app, with the account that is to be Soloist's from then on. */
    fun pair() = hold(Job.PAIR) {
        try {
            host.pair()?.use { p ->
                pairing = p
                thread(name = "siren-soloist-out", isDaemon = true) { p.drain() }
                val until = ms() + times.pair
                while (p.exit == null && ms() < until && !closed) Thread.sleep(LOOK_MS)
                p.exit?.let { if (it != 0 && pairing != null) refuse(Job.PAIR, SoloistTrouble(SoloistTrouble.Kind.ENDED, it)) }
            }
        } catch (e: IOException) { refuse(Job.PAIR, SoloistTrouble(SoloistTrouble.Kind.BLOCKED, SoloistText.refused(e))) } finally { pairing = null }
    }
    @Volatile private var pairing: SoloistHost.Program? = null
    /** The user does not want to wait for it any more: all is as before. */
    fun stopPairing() { pairing.also { pairing = null }?.stop() }

    /** Takes away the program, the key, the session and the cache; the switch is off then. */
    fun erase() {
        stopFetching()
        if (job != null) return
        on = false
        hold(Job.ERASE) { runCatching { net.submit {}.get(3, TimeUnit.SECONDS) }; host.erase(); lastId.id = ""; later(0) { version = null; deviceId = null; lastTier = null } }
    }

    // ---- what Spotify's rules ask of it

    /** The commands told last, and what became of them. */
    private val controls = SoloistControls(::ms)

    private fun send(command: String, name: String? = null, value: Any = 0) {
        // (a question has no result of its own: what it asks for comes)
        val told = if (command == ASK) null else controls.told(command)
        val r = run ?: return told?.let(controls::notSent) ?: Unit
        val mine = turn
        mouth.execute {
            val sent = r.socket?.send(SoloistText.command(command, name, value))
            if (sent == true) return@execute
            later(0) { told?.let(controls::notSent); if (sent == false && mine == turn) ended(SoloistTrouble(SoloistTrouble.Kind.CUT)) }
        }
        // (a seek waits for the song itself, which may take its time)
        if (told != null) later(times.result) { if (controls.late(told) && mine == turn && command != SEEK && command != VOLUME) askState() }
    }

    /** Soloist answered: it does [command], or "": it refused one. */
    private fun answered(command: String) {
        if (command.isNotEmpty()) return controls.taken(command)
        val t = controls.refused() ?: return
        // (a volume that was not taken: what it is is known)
        if (t.command == VOLUME) { volumeTo = -1; return listener.onVolume() }
        if (t.command in OPTIONS) {
            if (t.command != SHUFFLE) repeatTo = null
            return listener.onOptionRefused(t.command == SHUFFLE)
        }
        // (sought again meanwhile: that one stands)
        if (t.command != SEEK || !controls.waits(SEEK)) listener.onRefused(t.command)
    }

    /** For the report: what it was told last and what it answered, what changed by others, what can be asked of it now, and its own level. */
    fun controlsLine(): String = controls.line() + "; can " + now.actions.joinToString(" ").ifEmpty { "nothing known" } + "; its volume " + (now.volume.takeIf { it >= 0 } ?: "not known")

    private val level = SoloistLevel({ k -> run?.player?.level(k) }, ::ms) { ms, f -> runCatching { steps.schedule(f, ms, TimeUnit.MILLISECONDS) } }
    private val skips: SkipFade = SkipFade(later) { to, ms, word -> level.fade(to, ms) { if (word == "out") later(0) { quiet() } } }
    private fun quiet() = skips.quiet()

    /** A soft start's length while it waits for the sound; 0: none does. */
    private var rising = 0
    /** Paused at the end of a fade: the level comes back once it is silent. */
    private var quietPause = false

    private fun rise() { val ms = rising; rising = 0; level.fade(1f, ms) }
    private fun loudAgain() { if (quietPause) { quietPause = false; level.set(1f) } }

    /** Siren's own level over the fades, 0–1 as its bar shows it. */
    fun setLevel(k: Float) = k.coerceIn(0f, 1f).let { level.over(it * it) }

    override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) {
        rising = 0
        if (!wasPlaying) {
            quietPause = false
            if (now.state(0) == null) { level.set(1f); return listener.onNothingLoaded() }
            if (fadeMs > 0) { skips.drop(); level.set(0f); rising = fadeMs; later(times.answer) { if (rising > 0) rise() } } else level.set(1f)
            return send("play")
        }
        if (fadeMs <= 0) return send("pause")
        skips.drop()
        level.fade(0f, fadeMs) { itself ->
            if (itself) later(0) { quietPause = true; send("pause"); later(times.answer, ::loudAgain) }
        }
    }

    override fun next() = send("skip_next")
    override fun previous() = send("skip_prev")
    override fun seek(ms: Long) = send(SEEK, "position_ms", ms.coerceAtLeast(0))
    override fun askState() = send(ASK)

    private fun can(action: String) = ready && now.active && action in now.actions

    override fun setShuffle(on: Boolean): Boolean {
        if (!can("shuffle")) return false
        later(0) { if (now.shuffle != on) send(SHUFFLE, "enabled", on) }
        return true
    }

    /** The repeat that was asked for, told from then on: it takes two commands, and in between Soloist may be at another one. */
    private var repeatTo: Int? = null
    private var repeats = 0

    /** Spotify's documentation says which of the two goes first ("WebSocket API"). */
    override fun setRepeat(mode: Int): Boolean {
        if (!can("set_repeat")) return false
        later(0) {
            if ((repeatTo ?: now.repeat) == mode) return@later
            repeatTo = mode
            val (mine, nth) = turn to ++repeats
            if (mode == 2) { send(REPEAT_PLACE, "enabled", false); send(REPEAT_SONG, "enabled", true) }
            else { send(REPEAT_SONG, "enabled", false); send(REPEAT_PLACE, "enabled", mode == 1) }
            // (it did not come to that: what it does is shown again)
            later(times.result) { if (mine == turn && nth == repeats && repeatTo != null) { repeatTo = null; tells(now.active) } }
        }
        return true
    }

    /** The volume that was asked for last, until Soloist says one of its own; and when that was. */
    private var volumeTo = -1
    private var volumeAt = 0L
    override val volume: Int get() = if (volumeTo >= 0) volumeTo else now.volume

    /** [n] is one that a bar has only passed through: another one was asked for since. */
    private fun passes(n: Int) = volumeTo >= 0 && n != volumeTo && ms() - volumeAt < times.result

    override fun setVolume(percent: Int): Boolean {
        if (!ready || !now.active) return false
        volumeTo = percent.coerceIn(0, 100)
        volumeAt = ms()
        send(VOLUME, "volume", volumeTo)
        // (where Siren makes the sound itself, Soloist only passes the number on)
        run?.player?.volume(volumeTo)
        return true
    }
    override fun restoreVolume() = level.set(1f)
    override fun fade(to: Float, ms: Int, tag: String) { if (tag == "end") skips.drop(); level.fade(to.coerceIn(0f, 1f), ms.coerceAtLeast(1)) }

    override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) {
        rising = 0; quietPause = false
        controls.started()
        if (ready && playingHere) return skips.skip(currentId, send)
        skips.drop()
        level.set(1f)
        send()
    }

    /** Spotify does not know the id any more: it is looked for again, and until then this is not to be used. */
    override fun restart() {
        if (!ready) return
        ready = false
        lostId = deviceId
        looks = 0
        step = Step.STARTING
        listener.onChange()
        find(turn)
    }

    override fun wake() { if (step == Step.NOT_LISTED && looks > times.looks.size) { looks = times.looks.size; find(turn) } }

    override fun close() {
        closed = true
        stopPairing()
        stopFetching()
        turn++
        work.shutdown(); mouth.shutdown(); net.shutdown(); steps.shutdownNow()
        run?.end(); begun?.end()
        run = null
    }

    private fun one(name: String): ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, name).apply { isDaemon = true } }

    companion object {
        const val SEEK = "seek"
        private const val SHUFFLE = "set_shuffle"
        private const val REPEAT_PLACE = "set_repeat_context"
        private const val REPEAT_SONG = "set_repeat_track"
        const val VOLUME = "set_volume"
        /** What says nothing of the song. */
        val OPTIONS = setOf(SHUFFLE, REPEAT_PLACE, REPEAT_SONG, VOLUME)
        private const val ASK = "get_state"
        private const val LOOK_MS = 50L
        private val RESTS = setOf(Step.OFF, Step.NO_FILE, Step.NO_KEY, Step.SIGNED_OUT)
        /** After a pause was told, until the sound is surely over. */
        private const val REST_MS = 300L
    }
}
