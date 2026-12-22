package com.oneuibook.siren.next.wear

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchClock
import com.oneuibook.siren.next.watch.WatchLyrics
import com.oneuibook.siren.next.watch.WatchNow
import com.oneuibook.siren.next.watch.WatchOutputs
import com.oneuibook.siren.next.watch.WatchPicture
import com.oneuibook.siren.next.watch.WatchWire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The way to the phone's Siren ([PlayServicesPhone]; tests: a made-up one). Answers on the main thread. */
interface Phone {
    fun listen(on: (path: String, bytes: ByteArray) -> Unit)
    fun unlisten()
    /** Sends [ask]; [failed] when it did not go. */
    fun send(ask: WatchAsk, failed: (Lost) -> Unit)
    enum class Lost { NO_PHONE, NO_SIREN }
}

/**
 * What the watch shows: the phone's song as it was last told, run on by the watch's own clock. While the app is on screen
 * ([show] to [hide]) the phone tells it every change; off screen nothing is asked, kept open or run.
 */
class WatchModel(private val phone: Phone, private val scope: CoroutineScope, private val clock: () -> Long, private val decode: (ByteArray) -> Bitmap?) {
    enum class Link { CONNECTING, OK, NO_PHONE, NO_SIREN, NO_ANSWER }

    var link by mutableStateOf(Link.CONNECTING)
        private set
    var now by mutableStateOf(WatchNow())
        private set
    var picture by mutableStateOf<Pair<String, Bitmap>?>(null)
        private set
    var lyrics by mutableStateOf<WatchLyrics?>(null)
        private set
    /** The volume while the crown turns it (0–100), and a count of its turns; the phone's own word otherwise. */
    var volume by mutableIntStateOf(-1)
        private set
    var turns by mutableIntStateOf(0)
        private set

    /** The open output list; null: closed, or the phone has not sent it yet. */
    var outputs by mutableStateOf<WatchOutputs?>(null)
        private set
    /** The picked device's row until the sound is there; [stuck]: it did not get there. */
    var going by mutableStateOf<String?>(null)
        private set
    var stuck by mutableStateOf<String?>(null)
        private set
    private var move: Job? = null

    /** The next song's picture, come before its name: both are shown at once. */
    private var coming: Pair<String, Bitmap>? = null

    private val phoneClock = WatchClock()
    private var px = 450
    private var running: Job? = null
    private var waiting: Job? = null
    private var sending: Job? = null
    /** Pressed here, not answered yet: what the phone says of before the press does not undo it on screen. */
    private var pressedAt = 0L

    fun show(px: Int) {
        if (running != null) return
        this.px = px
        phone.listen(::heard)
        running = scope.launch { while (true) { open(); delay(WatchWire.RENEW_MS) } }
        // (off screen with the list open the phone was told to forget it)
        if (listing) openOutputs()
    }

    fun hide() {
        val r = running ?: return
        r.cancel(); running = null
        waiting?.cancel(); waiting = null
        phone.send(WatchAsk(WatchAsk.CLOSE)) {}
        phone.unlisten()
    }

    /** Asked again after "not connected" (a tap on the message). */
    fun retry() { if (running != null) { link = Link.CONNECTING; open() } }

    private fun open() = say(WatchAsk(WatchAsk.OPEN, px = px, have = picture?.first.orEmpty(), at = clock()))

    private fun say(a: WatchAsk) {
        phone.send(a) { lost ->
            waiting?.cancel()
            link = if (lost == Phone.Lost.NO_PHONE) Link.NO_PHONE else Link.NO_SIREN
        }
        if (waiting?.isActive != true) waiting = scope.launch { delay(ANSWER_MS); link = Link.NO_ANSWER }
    }

    private fun heard(path: String, b: ByteArray) {
        when (path) {
            WatchWire.NOW -> WatchNow.of(b)?.let { n ->
                val at = clock()
                phoneClock.heard(n.clock, n.echo, at)
                waiting?.cancel()
                link = Link.OK
                // (sent before the phone knew of the press just made here)
                if (pressedAt != 0L && n.echo < pressedAt && at - pressedAt < HOLD_MS) return
                pressedAt = 0
                now = n
                coming?.takeIf { it.first == n.key }?.let { picture = it; coming = null }
                if (sending?.isActive != true) volume = n.volume
                if (lyrics?.key != n.key) lyrics = null
            }
            WatchWire.ART -> WatchPicture.of(b)?.let { p -> decode(p.jpeg)?.let { b -> if (p.key == now.key) picture = p.key to b else coming = p.key to b } }
            WatchWire.LYRICS -> WatchLyrics.of(b)?.let { lyrics = it }
            WatchWire.OUTPUTS -> WatchOutputs.of(b)?.let { o ->
                if (!listing) return
                outputs = o
                val there = o.rows.firstOrNull { it.current }?.key
                if (there != null && there == going) { move?.cancel(); going = null }
                if (there == stuck) stuck = null
            }
        }
    }

    /** Where the song is now, by the phone's clock. */
    fun position(): Long = now.positionAt(phoneClock.phone(clock()))

    private fun press(what: String, arg: Long = 0, shown: WatchNow = now) {
        pressedAt = clock()
        now = shown
        say(WatchAsk(what, arg, at = pressedAt))
    }

    private fun placed(ms: Long) = now.copy(positionMs = ms, clock = phoneClock.phone(clock()))

    fun toggle() = press(WatchAsk.TOGGLE, shown = placed(position()).copy(playing = !now.playing))
    fun next() = press(WatchAsk.NEXT)
    fun previous() = press(WatchAsk.PREVIOUS)
    fun like() = press(WatchAsk.LIKE, shown = now.copy(liked = !now.liked))
    fun seek(ms: Long) = press(WatchAsk.SEEK, ms, placed(ms))

    /** The crown or bezel turned by [steps]: shown at once, sent at most every [VOLUME_MS]. False: there is no volume to set. */
    fun turn(steps: Int): Boolean {
        turns++
        if (volume < 0) return false
        volume = (volume + steps).coerceIn(0, 100)
        if (sending?.isActive != true) sending = scope.launch {
            var sent = -1
            while (sent != volume) { sent = volume; say(WatchAsk(WatchAsk.VOLUME, sent.toLong(), at = clock())); delay(VOLUME_MS) }
        }
        return true
    }

    private var listing = false

    /** The output list opened: the phone sends it, and again whenever it changes, until [closeOutputs]. */
    fun openOutputs() {
        listing = true
        outputs = null; going = null; stuck = null
        say(WatchAsk(WatchAsk.OUTPUTS, 1, at = clock()))
    }

    fun closeOutputs() {
        if (!listing) return
        listing = false
        move?.cancel(); going = null
        say(WatchAsk(WatchAsk.OUTPUTS, 0, at = clock()))
    }

    /** The sound to the row [key], by the user's own tap only. */
    fun pick(key: String) {
        val r = outputs?.rows?.firstOrNull { it.key == key } ?: return
        if (r.current || !r.enabled || going == key) return
        going = key; stuck = null
        say(WatchAsk(WatchAsk.PICK, have = key, at = clock()))
        move?.cancel()
        move = scope.launch { delay(MOVE_MS); going = null; stuck = key }
    }

    companion object {
        /** The phone gives a system switch 4 s before it says no (LocalRoutes.VERIFY_MS); a Connect device may take longer. */
        const val MOVE_MS = 8000L
        /** No word from the phone this long after a question: its Siren is not running. */
        const val ANSWER_MS = 5000L
        const val HOLD_MS = 1500L
        const val VOLUME_MS = 150L
    }
}
