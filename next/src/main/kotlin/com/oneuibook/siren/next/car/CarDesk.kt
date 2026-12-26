package com.oneuibook.siren.next.car

import android.content.SharedPreferences
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import org.json.JSONObject

/** The song last played on this phone and the place it played from: what a car goes on with when the player holds nothing. */
class LastHere(private val prefs: SharedPreferences) {
    data class Last(val track: String, val title: String, val artist: String, val image: String?, val place: String, val placeName: String)
    private var now: Last? = null
    private var read = false

    @Synchronized fun get(): Last? {
        if (!read) {
            read = true
            now = runCatching { JSONObject(prefs.getString(KEY, null)!!).run { Last(getString("t"), getString("n"), optString("a"), optString("i").ifEmpty { null }, optString("p"), optString("q")) } }.getOrNull()
        }
        return now
    }

    /** [s] plays here. */
    @Synchronized fun played(s: PlayerState) {
        val t = s.track ?: return
        val l = Last(t.id.value, t.title, t.artist, t.artUrl, s.context.uri.orEmpty(), s.context.name)
        if (l == get()) return
        now = l
        prefs.edit().putString(KEY, JSONObject().put("t", l.track).put("n", l.title).put("a", l.artist).put("i", l.image.orEmpty()).put("p", l.place).put("q", l.placeName).toString()).apply()
    }
    private companion object { const val KEY = "last" }
}

/**
 * What the car's picks and its ▶ do (docs/ANDROID_AUTO_PLAN.md 5.1, 5.2). A song picked in the car plays on this phone,
 * whose sound the car has; the same song picked on the phone goes on following the player shown. Until it sounds, the
 * session says it is coming ([waiting]): the car's screen answers at once, and Android lets an app that nobody has open
 * keep its playback service only when it says so within seconds. Everything on the main thread.
 */
class CarDesk(private val port: Port, private val shelf: CarShelf, private val last: LastHere) {
    interface Port {
        val state: PlayerState
        /** Whether the session shows [s]'s song: not while this phone is only another device's remote. */
        fun shows(s: PlayerState): Boolean
        /** The next song plays on this phone, whatever it is the remote of now. */
        fun here()
        fun toggle()
        fun play(l: LastHere.Last)
        fun clock(): Long
        fun later(ms: Long, f: () -> Unit)
        /** [f] on a thread that may wait, then its answer to [then] here. */
        fun <T> read(f: () -> T, then: (T) -> Unit)
        /** [waiting] changed. */
        fun changed()
        /** A word on the car's screen. */
        fun tell(what: Int)
        fun tell(text: String)
    }
    /** The song on its way: [uid], the player's id of it ("": not known); [id], its row's. */
    class Waiting(val id: String, val uid: String, val title: String, val artist: String, val image: String?)

    var waiting: Waiting? = null
        private set
    /** The row picked last. */
    private var picked = ""
    private var seq = 0
    private var before: String? = null
    private var since = 0L
    private var sent = false

    /** A row of the car's lists was tapped. */
    fun pick(id: String) {
        if (id == CarShelf.GO_ON) { resume(); return }
        if (shelf.has(id)) { val n = begin(null); go(n, runCatching { shelf.pick(id) }); return }
        look(Waiting(id, "", "", "", null)) { shelf.pick(id) }
    }

    /** "OO 틀어 줘": what the words find plays. */
    fun say(w: Said) = look(Waiting(SAID, "", w.words, "", null)) { shelf.said(w) }

    private fun look(w: Waiting, find: () -> CarShelf.Pick?) {
        val n = begin(w)
        port.read({ runCatching(find) }) { go(n, it) }
    }

    private fun go(n: Int, found: Result<CarShelf.Pick?>) {
        if (n != seq) return
        val p = found.getOrNull()
        if (p == null) {
            drop()
            (found.exceptionOrNull() as? CarShelf.NoPlay)?.let { port.tell(it.why) } ?: port.tell(R.string.load_failed)
            return
        }
        picked = p.row.id
        waiting = Waiting(p.row.id, p.row.song, p.row.title, p.row.sub, p.row.image)
        port.changed()
        start { p.play() }
    }

    /** What ▶ and "이어서 듣기" go on with; null: nothing was ever played. */
    fun next(): CarShelf.Resume? {
        val s = port.state
        val t = s.track
        if (t != null && port.shows(s)) return CarShelf.Resume(s.context.name.ifEmpty { t.title }, t.title, s.context.artUrl ?: t.artUrl)
        return last.get()?.let { CarShelf.Resume(it.placeName.ifEmpty { it.title }, it.title, it.image) }
    }

    /** ▶ with no song shown, or the row that says it. */
    fun resume() {
        val s = port.state
        if (s.track != null && port.shows(s)) { if (!s.playback.playing) port.toggle(); return }
        val l = last.get()
        val n = begin(Waiting(CarShelf.GO_ON, l?.track.orEmpty(), l?.title.orEmpty(), l?.artist.orEmpty(), l?.image))
        // (Spotify keeps no queue for an app that was closed: its last song and place are asked for again. The phone's own
        // queues come back by themselves a moment after the start)
        if (l != null && l.track.startsWith(Source.SPOTIFY.prefix + ":") && (l.place.isEmpty() || l.place.startsWith("spotify:"))) start { port.play(l) }
        else { if (s.track != null) port.here(); queue(n, port.clock()) }
    }

    private fun queue(n: Int, from: Long) {
        if (n != seq) return
        val s = port.state
        when {
            s.track != null && port.shows(s) -> { sent = true; if (!s.playback.playing) port.toggle() }
            port.clock() - from >= QUEUE_MS -> { drop(); port.tell(R.string.car_nothing_yet) }
            else -> port.later(STEP_MS) { queue(n, from) }
        }
    }

    private fun begin(w: Waiting?): Int {
        val n = ++seq
        before = port.state.track?.id?.value
        since = port.clock()
        sent = false
        if (w != null) { waiting = w; port.changed() }
        port.later(LONG_MS) { if (n == seq) drop() }
        return n
    }

    private fun start(play: () -> Unit) {
        val n = seq
        sent = true
        port.here()
        play()
        port.later(SAME_MS) { if (n == seq) follow(port.state) }
    }

    /** The player's state changed. */
    fun follow(s: PlayerState) {
        val w = waiting ?: return
        val t = s.track?.id?.value ?: return
        if (!sent || !s.playback.playing || !port.shows(s)) return
        // (the old song still plays while the new one is on its way; after a while it is the same song again)
        if (t == w.uid || t != before || port.clock() - since >= SAME_MS) drop()
    }

    /** A song of the queue was picked in the car: what the app says of it is for the car too. */
    fun touched() { if (waiting == null) { seq++; since = port.clock() } }

    /** ⏸ while a song is on its way: it is let go. */
    fun pause() { if (waiting != null) { seq++; drop() } }

    /** The play came to nothing, and why was said. */
    fun failed() = drop()

    /** Whether what the app says on the phone's screen now is about something asked for in the car. */
    fun asked(): Boolean = seq > 0 && port.clock() - since < ASKED_MS

    fun left() { seq++; picked = ""; drop() }

    /** The id the session gives [t] for the car's "now playing" mark: its row's in the list picked from. */
    fun idOf(t: Track): String? {
        if (picked.isEmpty()) return null
        if (mark?.first != t.id.value || mark?.second != picked) mark = Triple(t.id.value, picked, shelf.rowOf(t.id.value, picked))
        return mark?.third
    }
    private var mark: Triple<String, String, String?>? = null

    private fun drop() { if (waiting != null) { waiting = null; port.changed() } }

    private companion object {
        const val SAID = "said"
        /** The last queue comes back within this, as for the widget's ▶. */
        const val QUEUE_MS = 3000L
        const val STEP_MS = 150L
        const val SAME_MS = 8000L
        const val LONG_MS = 45_000L
        const val ASKED_MS = 60_000L
    }
}
