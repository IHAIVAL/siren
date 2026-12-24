package com.oneuibook.siren.next.watch.install

import android.os.SystemClock
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.WatchApp
import com.oneuibook.siren.next.core.ffi.WatchKey
import com.oneuibook.siren.next.core.ffi.WatchListener
import com.oneuibook.siren.next.core.ffi.WatchPut
import com.oneuibook.siren.next.core.ffi.WatchStep
import com.oneuibook.siren.next.core.ffi.WatchTrouble
import com.oneuibook.siren.next.core.ffi.watchPair
import com.oneuibook.siren.next.core.ffi.watchPut
import com.oneuibook.siren.next.watch.SirenWatch
import com.oneuibook.siren.next.watch.WatchSaid
import com.oneuibook.siren.next.watch.WatchSeen
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The core's two calls (core/siren-ffi, watch.rs): each holds its thread until it is done. */
internal interface WatchAdb {
    fun pair(at: Place, code: String): String
    fun put(at: Place, app: WatchApp, heard: WatchListener): WatchPut
}

internal class CoreAdb(private val key: WatchKey) : WatchAdb {
    override fun pair(at: Place, code: String) = watchPair(at.address(), code, key)
    override fun put(at: Place, app: WatchApp, heard: WatchListener) = watchPut(at.address(), key, app, heard)
}

/**
 * Siren's watch app put on the watch from here (docs/WATCH_INSTALL_PLAN.md 6 and 7): the watch found on the Wi-Fi, its six digits
 * asked for unless it knows this phone, the app sent, and "installed" said only when the watch's Siren itself says so over
 * Bluetooth. It goes on while its page is open ([stop]). On the main thread; the core's calls on [work].
 */
internal class WatchInstall(
    private val places: WatchPlaces,
    private val adb: WatchAdb,
    /** This build has the watch app in it; it, looked through ([WatchApk.take]). */
    val inside: () -> Boolean,
    private val apk: () -> Pair<WatchApk?, WatchApk.Wrong?>,
    /** The connected watches (null: unknown), and the last one's Siren's own word, both over Bluetooth. */
    val watches: suspend () -> List<WatchSeen>?,
    private val said: StateFlow<WatchSaid?>,
    private val scope: CoroutineScope,
    private val work: CoroutineDispatcher,
    private val clock: () -> Long,
    /** The name of the watch that last took this phone's key, kept between runs. */
    private val known: () -> String?,
    private val know: (String?) -> Unit,
) {
    sealed interface Stage {
        data object Idle : Stage
        /** For the watch. [long]: for a while now, time to say what may be wrong. */
        data class Looking(val note: Note? = null, val long: Boolean = false) : Stage
        /** The watch is there and shows six digits. [turn]: each time they are asked for is another number. */
        data class Code(val note: Note?, val turn: Int) : Stage
        data object Pairing : Stage
        /** [long]: its address does not come by itself and has to be typed. */
        data class Connecting(val long: Boolean = false) : Stage
        data class Sending(val percent: Int) : Stage
        data object Installing : Stage
        data object Opening : Stage
        data object SwitchingOff : Stage
        /** It is there, by adb's word. [quiet]: its Siren has not said so for a while. */
        data class Sent(val quiet: Boolean = false) : Stage
        data object Installed : Stage
        /** [word]: the watch's own for it, or which look at the app failed. */
        data class Failed(val why: Why, val word: String = "") : Stage

        val busy: Boolean get() = this != Idle && this != Installed && this !is Failed
    }

    /** Why it asks again. */
    enum class Note { WRONG_CODE, CLOSED, FORGOTTEN }

    enum class Why { NOT_INSIDE, BAD_APK, OLD_PHONE, OUTSIDE, UNREACHED, NO_KEY, NOT_A_WATCH, NEWER, OTHER_KEY, FULL, REFUSED, CUT }

    private val _stage = MutableStateFlow<Stage>(Stage.Idle)
    val stage: StateFlow<Stage> = _stage
    private val _leftOn = MutableStateFlow(false)
    /** The watch's wireless debugging was seen on and not seen going off: the page says to switch it off. */
    val leftOn: StateFlow<Boolean> = _leftOn
    /** The user's switch: wireless debugging off when done. */
    val switchOff = MutableStateFlow(true)

    /** How far the last one came, for the self test: a step's or a reason's name, nothing of the watch. */
    var last = ""
        private set

    private var job: Job? = null
    private var turns = 0
    private val digits = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val typed = MutableStateFlow<Place?>(null)

    /** [anew]: the Siren on the watch is taken away first (another key signed it). Only when the user said so. */
    fun start(anew: Boolean = false) {
        stop()
        job = scope.launch { places.start(); run(anew); places.stop() }
    }

    /** The page is left, or the user gave up. A call still going on ends by itself soon after. */
    fun stop() {
        job?.cancel()
        job = null
        places.stop()
        _stage.value = Stage.Idle
    }

    /** The digits the watch shows. False: these are not six. */
    fun code(s: String): Boolean {
        val d = s.filter { it in '0'..'9' }
        if (d.length != 6) return false
        digits.tryEmit(d)
        return true
    }

    /** The address the watch shows, when it is not found by itself. False: this is none. */
    fun address(s: String): Boolean {
        typed.value = Place.of(s) ?: return false
        return true
    }

    /** A watch has this phone's key: it may let the phone in without digits. */
    fun friend(): Boolean = known() != null

    /** The key is made anew next time, and no watch knows it. */
    fun forget() { PhoneKey.forget(); know(null) }

    private suspend fun run(anew: Boolean) {
        _stage.value = Stage.Looking()
        last = "not finished"
        val (app, wrong) = withContext(work) { apk() }
        if (app == null) return fail(when (wrong) {
            WatchApk.Wrong.NOT_INSIDE -> Why.NOT_INSIDE
            WatchApk.Wrong.OLD_PHONE -> Why.OLD_PHONE
            else -> Why.BAD_APK
        }, wrong?.name.orEmpty())

        // the watch that has this phone's key, as long as it lets the phone in with it
        var friend = known()
        var note: Note? = null
        while (true) {
            val (at, knows) = find(friend, note)
            _leftOn.value = true
            if (!knows) {
                val code = code(at, note)
                note = if (code == null && places.pairing.value == null) Note.CLOSED else null
                if (code == null) continue
                _stage.value = Stage.Pairing
                try {
                    friend = withContext(work) { adb.pair(at, code) }
                } catch (t: WatchTrouble) {
                    if (t is WatchTrouble.WrongCode) { note = Note.WRONG_CODE; continue }
                    // (the watch closed its pairing screen: what was found of it is no longer so)
                    if (t is WatchTrouble.Unreached || t is WatchTrouble.Cut) { note = Note.CLOSED; places.stop(); places.start(); continue }
                    return fail(t)
                }
                know(friend)
            }
            // (a watch just paired with takes a moment to let the phone in)
            val patience = clock() + if (knows) 0 else SETTLE_MS
            while (true) {
                val t = try { return sent(app, put(if (knows) at else connection(friend!!), app, anew)) } catch (t: WatchTrouble) { t }
                val shut = t is WatchTrouble.UnknownPhone || t is WatchTrouble.Unreached
                if (shut && clock() < patience) { delay(AGAIN_MS); continue }
                if (t is WatchTrouble.UnknownPhone || t is WatchTrouble.NotAWatch) know(null)
                if (!shut || !knows && t is WatchTrouble.Unreached) return fail(t)
                // (a friend no longer: its digits again)
                friend = null
                if (t is WatchTrouble.UnknownPhone) note = Note.FORGOTTEN
                break
            }
        }
    }

    /** A place to go to, and whether the watch there already knows this phone; else it shows its digits. */
    private suspend fun find(friend: String?, note: Note?): Pair<Place, Boolean> = coroutineScope {
        typed.value = null
        _stage.value = Stage.Looking(note, late)
        val slow = launch { delay(LONG_MS); late = true; _stage.value = Stage.Looking(note, true) }
        combine(typed, places.ready, places.pairing) { t, r, p ->
            t?.let { it to false } ?: friend?.let { r[it] }?.let { it to true } ?: p?.let { it to false }
        }.filterNotNull().first().also { slow.cancel() }
    }
    private var late = false

    /** The digits typed; null: the watch no longer shows them. */
    private suspend fun code(at: Place, note: Note?): String? {
        _stage.value = Stage.Code(note, ++turns)
        val closed = if (typed.value == null) places.pairing.dropWhile { it == at }.map { null } else emptyFlow()
        return merge(digits, closed).first()
    }

    /** Where the watch just paired with takes connections: another port than the pairing's, told under its [name]. */
    private suspend fun connection(name: String): Place = coroutineScope {
        typed.value = null
        _stage.value = Stage.Connecting()
        val slow = launch { delay(ADDRESS_MS); _stage.value = Stage.Connecting(long = true) }
        combine(typed, places.ready) { t, r -> t ?: r[name] }.filterNotNull().first().also { slow.cancel() }
    }

    /** When the core said it opens the app: what a watch's Siren says after that is said by the new one. */
    private var opened = 0L

    private suspend fun put(to: Place, app: WatchApk, anew: Boolean): WatchPut {
        _stage.value = Stage.Connecting()
        val me = currentCoroutineContext().job
        val heard = object : WatchListener {
            override fun goesOn() = me.isActive
            override fun step(now: WatchStep) {
                val s = when (now) {
                    WatchStep.Connected -> Stage.Sending(0)
                    is WatchStep.Sent -> Stage.Sending((now.bytes.toLong() * 100 / app.bytes.size).toInt())
                    WatchStep.Installing -> Stage.Installing
                    WatchStep.Opening -> Stage.Opening
                    WatchStep.SwitchingOff -> Stage.SwitchingOff
                }
                val at = clock()
                scope.launch { if (me.isActive) { if (s == Stage.Opening) opened = at; _stage.value = s } }
            }
        }
        return withContext(work) { adb.put(to, WatchApp(app.pkg, app.build, app.bytes, anew, switchOff.value), heard) }
    }

    private suspend fun sent(app: WatchApk, p: WatchPut) {
        _leftOn.value = !p.switchedOff
        last = "sent, no word from the watch's Siren" + (if (p.opened) "" else ", not opened") + (if (p.switchedOff) "" else ", wireless debugging left on")
        _stage.value = Stage.Sent()
        coroutineScope {
            val slow = launch { delay(QUIET_MS); _stage.value = Stage.Sent(quiet = true) }
            said.filterNotNull().first { it.build == app.build && it.at >= opened }
            slow.cancel()
        }
        last = "installed"
        _stage.value = Stage.Installed
    }

    private fun fail(t: WatchTrouble) = when (t) {
        is WatchTrouble.Outside -> fail(Why.OUTSIDE)
        is WatchTrouble.Unreached, is WatchTrouble.UnknownPhone, is WatchTrouble.WrongCode -> fail(Why.UNREACHED)
        is WatchTrouble.NoKey -> fail(Why.NO_KEY)
        is WatchTrouble.NotAWatch -> fail(Why.NOT_A_WATCH)
        is WatchTrouble.Newer -> fail(Why.NEWER)
        is WatchTrouble.OtherKey -> fail(Why.OTHER_KEY)
        // (nobody proved to be the watch, so of its words only what looks like the package manager's is shown)
        is WatchTrouble.Refused -> (Regex("[A-Z][A-Z0-9_]{3,60}").find(t.why)?.value.orEmpty()).let { fail(if (it.endsWith("INSUFFICIENT_STORAGE")) Why.FULL else Why.REFUSED, it) }
        is WatchTrouble.Cut, is WatchTrouble.Left -> fail(Why.CUT)
    }

    private fun fail(why: Why, word: String = "") {
        last = "$why $word".trim()
        _stage.value = Stage.Failed(why, word)
    }

    companion object {
        fun of(app: SirenApp): WatchInstall {
            val p = app.getSharedPreferences("watch", android.content.Context.MODE_PRIVATE)
            return WatchInstall(WatchFinder(app, app.main), CoreAdb(PhoneKey), { WatchApk.inside(app) }, { WatchApk.take(app) }, { SirenWatch.watches(app) }, SirenWatch.said,
                CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), Dispatchers.IO.limitedParallelism(1), SystemClock::elapsedRealtime,
                { p.getString("adb_name", null) }, { p.edit().putString("adb_name", it).apply() })
        }

        /** Not found for so long: the page says what may be wrong. */
        private const val LONG_MS = 20_000L
        /** The connection's address not heard for so long: it is asked for. */
        private const val ADDRESS_MS = 15_000L
        private const val SETTLE_MS = 8_000L
        private const val AGAIN_MS = 1_000L
        /** The watch's Siren silent for so long after it was opened: the user is asked to open it. */
        private const val QUIET_MS = 25_000L
    }
}
