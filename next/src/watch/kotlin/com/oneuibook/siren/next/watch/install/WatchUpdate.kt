package com.oneuibook.siren.next.watch.install

import android.content.SharedPreferences
import com.oneuibook.siren.next.watch.WatchOffer
import com.oneuibook.siren.next.watch.WatchSeen
import com.oneuibook.siren.next.watch.WatchTold
import com.oneuibook.siren.next.watch.WatchTold.How
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The watch's Siren goes along with the phone's (user 12-25 00:27 KST "ㅇㅇ"; docs/WATCH_INSTALL_PLAN.md 4.5): when this app is
 * opened after an update and the watch still has the older one, the one that came inside this app is sent over Bluetooth, and
 * the watch puts it in its own place. No Wi-Fi, no wireless debugging. A watch whose Siren cannot do that yet is told of once
 * ([notice]). "Done" is said only when the new one itself says so.
 *
 * Once every watch has this build nothing of it runs until the phone's next update. On the main thread; files on [work].
 */
internal class WatchUpdate(
    private val way: Way,
    /** This build has the watch app in it; it, looked through ([WatchApk.take]). */
    private val inside: () -> Boolean,
    private val apk: () -> Pair<WatchApk?, WatchApk.Wrong?>,
    private val watches: suspend () -> List<WatchSeen>?,
    /** The user is putting it there by hand just now ([WatchInstall]). */
    private val byHand: () -> Boolean,
    private val mine: Long,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
    private val work: CoroutineDispatcher,
) {
    /** The way to a watch over its own link. */
    interface Way {
        /** [apk] to the watch [node], [path] saying what it is ([WatchOffer.path]). True: all of it went. Given up when cancelled. */
        suspend fun send(node: String, path: String, apk: ByteArray): Boolean
    }

    sealed interface Stage {
        data object Idle : Stage
        data object Sending : Stage
        /** The watch has it and puts it in place. */
        data object Installing : Stage
        /** It has it and says nothing more. */
        data object Quiet : Stage
        /** Siren is open there: once it is closed. */
        data object Later : Stage
        /** The watch asks the user. */
        data object Tap : Stage
        data object Done : Stage
        /** [word]: the watch's own for it, or which look at the app failed. */
        data class Failed(val why: Why, val word: String = "") : Stage
    }

    /** [BY_HAND]: this once it goes over wireless debugging ([WatchInstall]). */
    enum class Why { BY_HAND, BAD_APK, CUT, FULL, DECLINED, REFUSED }

    /** What the user is told when it does not go by itself, wherever in the app they are. */
    enum class Notice { BY_HAND, TAP, FAILED }

    private val _stage = MutableStateFlow<Stage>(Stage.Idle)
    val stage: StateFlow<Stage> = _stage
    private val _notice = MutableStateFlow<Notice?>(null)
    val notice: StateFlow<Notice?> = _notice
    fun noticed() { _notice.value = null }

    /** Something goes on that ends by itself: the test app stays awake for it. */
    val busy: Boolean get() = _stage.value.let { it == Stage.Sending || it == Stage.Installing }
    /** How the last one went, for the self test: a stage's name, nothing of the watch. */
    var last = ""
        private set

    private var job: Job? = null
    private var to: String? = null
    private val words = Channel<Pair<WatchTold, Long>>(Channel.UNLIMITED)

    /** The app is in use: a watch left behind by the phone's update is brought along. Every call but the first after one costs nothing. */
    fun follow() {
        if (job?.isActive == true || prefs.getLong(SETTLED, 0) == mine || !inside()) return
        job = scope.launch {
            // (the app's own start goes first)
            delay(CALM_MS)
            val done = HashSet<String>()
            while (true) {
                val all = watches().orEmpty()
                // (none here now, or its Siren not known: looked again at the app's next start)
                if (all.isEmpty() || byHand()) return@launch
                val old = all.filter { it.build != null && it.build < mine && it.node !in done }
                val w = old.firstOrNull { it.updates }
                if (w == null) {
                    if (old.isNotEmpty()) settle(Notice.BY_HAND) else if (all.all { it.build != null }) settle(null)
                    return@launch
                }
                val tries = if (prefs.getLong(TRIED, 0) == mine) prefs.getInt(TRIES, 0) else 0
                // (this app was gone each time before the watch had it)
                if (tries >= TRIES_MOST) { settle(Notice.FAILED); return@launch }
                prefs.edit().putLong(TRIED, mine).putInt(TRIES, tries + 1).apply()
                val f = run(w, byItself = true)
                if (f == null) { done += w.node; continue }
                // (out of reach, or put down on the way: again at the app's next start, a few times)
                if (f.why != Why.CUT || tries + 1 >= TRIES_MOST) settle(when (f.why) { Why.BY_HAND -> Notice.BY_HAND; Why.DECLINED -> null; else -> Notice.FAILED })
                return@launch
            }
        }
    }

    private fun settle(n: Notice?) {
        prefs.edit().putLong(SETTLED, mine).apply()
        if (n != null) _notice.value = n
    }

    /** By the user's own tap. */
    fun start() {
        job?.cancel()
        _stage.value = Stage.Sending
        job = scope.launch {
            val w = watches().orEmpty().firstOrNull { it.updates && it.build != null && it.build < mine }
            if (w == null) _stage.value = Stage.Idle else run(w, byItself = false)
        }
    }

    /** The page has said how it ended. */
    fun seen() { if (_stage.value == Stage.Done || _stage.value is Stage.Failed) _stage.value = Stage.Idle }

    /** The Siren of the watch [node], itself of [build], says how it goes with what it was sent. */
    fun told(node: String, t: WatchTold, build: Long) {
        if (job?.isActive == true && node == to) words.trySend(t to build)
        // (it is done, or not, after this app was closed and opened again)
        else if (t.how == How.IN && build == mine && _stage.value != Stage.Idle) _stage.value = Stage.Done
    }

    /** Null: the watch has it. */
    private suspend fun run(w: WatchSeen, byItself: Boolean): Stage.Failed? {
        _stage.value = Stage.Sending
        last = "not finished"
        val (app, wrong) = withContext(work) { apk() }
        if (app == null) return fail(Why.BAD_APK, wrong?.name.orEmpty())
        to = w.node
        while (words.tryReceive().isSuccess) { }
        val all = withTimeoutOrNull(SEND_MS) { way.send(w.node, WatchOffer(app.build, app.bytes.size.toLong(), app.sum).path, app.bytes) } == true
        if (all) _stage.value = Stage.Installing
        // (it may not want it, or have it already, and says so while the way closes; one gone away says nothing)
        var patience: Long? = if (all) QUIET_MS else SOON_MS
        while (true) {
            val p = patience
            val (t, build) = (if (p == null) words.receive() else withTimeoutOrNull(p) { words.receive() }) ?: run {
                if (!all && _stage.value == Stage.Sending) return fail(Why.CUT)
                stand(Stage.Quiet); patience = null
                continue
            }
            when (t.how) {
                How.IN -> if (build >= mine) { stand(Stage.Done); return null }
                How.HERE -> { stand(Stage.Installing); patience = QUIET_MS }
                // (it has all of it: offered again, nothing is sent)
                How.LATER -> { stand(Stage.Later); patience = null; prefs.edit().putInt(TRIES, 0).apply() }
                How.TAP -> { stand(Stage.Tap); patience = null; if (byItself) settle(Notice.TAP) }
                How.BARRED -> return fail(Why.BY_HAND)
                How.BAD -> return fail(Why.CUT)
                How.FULL -> return fail(Why.FULL)
                How.DECLINED -> return fail(Why.DECLINED)
                // (one of another key has no way here at all, so of its words only what looks like the package manager's is shown)
                How.REFUSED -> return fail(Why.REFUSED, Regex("[A-Z][A-Z0-9_]{3,60}").find(t.word)?.value.orEmpty())
            }
        }
    }

    private fun stand(s: Stage) { last = s.toString(); _stage.value = s }
    private fun fail(why: Why, word: String = "") = Stage.Failed(why, word).also(::stand)

    companion object {
        /** The build every watch has by now, or was told of. */
        internal const val SETTLED = "update_settled"
        private const val TRIED = "update_tried"
        private const val TRIES = "update_tries"
        private const val TRIES_MOST = 3
        private const val CALM_MS = 5_000L
        /** 4 MB over Bluetooth takes a minute or two. */
        private const val SEND_MS = 10 * 60_000L
        private const val SOON_MS = 8_000L
        /** Sent for so long and no word of it. */
        private const val QUIET_MS = 60_000L
    }
}
