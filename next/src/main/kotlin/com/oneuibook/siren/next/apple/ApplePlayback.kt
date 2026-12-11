package com.oneuibook.siren.next.apple

import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Apple Music's playback half (0.20.0 AppleMusic's "playback", "like" and "state from the page" parts): Siren hands
 * the page a queue, the page plays it with its own MusicKit, and what the page reports is written to the [PlayerStore]
 * the way the other sources write theirs. Main thread.
 *
 * Not here (as 0.20.0): the sleep timer's fade (the page's sound has no level of Siren's), crossfade, a quality line.
 */
class ApplePlayback(
    private val store: PlayerStore,
    private val page: ApplePage,
    private val clock: () -> Long,
    private val later: (Long, () -> Unit) -> Unit,
) {
    /** Apple is about to sound: the other sources let go (old: LocalMusic.stopForOther, the Spotify web player paused). */
    var onTakeOver: () -> Unit = {}
    /**
     * A play the page refused: [signedIn] false says to sign in (old toasts apple_play_failed / apple_signin_needed),
     * [code] what went wrong ([Problem.label], e.g. "queue/timeout"), for the toast of a test build and the self test.
     */
    var onFailed: (signedIn: Boolean, code: String) -> Unit = { _, _ -> }
    /** The love rating could not be changed (old toast action_failed). */
    var onLoveFailed: () -> Unit = {}

    /** Apple plays the current song: set when Siren starts Apple playback, cleared when another source starts. */
    var owner = false
        private set

    /** The song the player shows is Apple's and Apple's page makes the sound. */
    val owns: Boolean get() = owner && store.value.track?.id?.source == Source.APPLE

    /** The page's queue as tracks, and where the playing song is in it. */
    private val queue = ArrayList<Track>()
    private var index = -1

    fun fullQueue(): List<Track> = ArrayList(queue)
    fun currentIndex(): Int = index

    /** What to play as a whole instead of a list of songs: MusicKit's "playlist", "album" or "station" and its id. */
    data class Collection(val kind: String, val id: String)

    // ------------------------------------------------------------------ 2.5.2 B-2: requests in order, the page's phases

    /**
     * Each play asked of the page gets the next number: an answer, a wait for the page or a report that belongs to an
     * older one is not allowed to change what the newer one shows (two songs picked quickly, the first queue answering
     * last).
     */
    private var playGen = 0
    /** A queue was handed to the page and it has not answered yet: its reports may still be of the song before. */
    private var pending = false
    /** The song the pending queue starts with (Apple id), or null for an album / playlist / station handed over whole. */
    private var expectedId: String? = null
    /** The page's renderer went away while Apple had the player: the next ▶ hands the queue to the new page. */
    private var requeue = false
    private var requeueAtMs = 0L
    private var context: PlayContext? = null
    /** When the page was last told to stop sounding because Apple does not have the player ([onState]). */
    private var lastHush = Long.MIN_VALUE / 2

    /** Where Apple Music stands, for the self test and the screens (2.5.2 B-2: started, signed in and playable told apart). */
    enum class Phase {
        /** No page (never started, or its renderer went away). */
        NO_PAGE,
        /** The page is loading; its MusicKit has not answered. */
        LOADING,
        /** MusicKit is up, nobody signed in. */
        SIGNED_OUT,
        /** Signed in: the library can be read, a queue can be handed over. */
        READY,
        /** A queue is being handed over and the page has not answered. */
        QUEUEING,
        /** The page took the queue: play / pause / skip reach a song. */
        PLAYABLE,
    }

    fun phase(pageStarted: Boolean): Phase = phaseOf(pageStarted, page.kitUp, page.authorized, owner, pending, requeue)

    /** Another source starts (Spotify, on-device): Apple stops and lets go of the player. */
    fun yieldToOther() {
        if (!owner) return
        owner = false
        pending = false
        requeue = false
        page.command("pause", null, null)
    }

    /**
     * Plays [tracks] from [start] (Apple ids in their track ids), or a whole album / playlist / station when
     * [collection] is set; [context]: what the player says it plays from.
     */
    fun play(tracks: List<Track>, start: Int, collection: Collection?, context: PlayContext) = play(tracks, start, collection, context, 0L)

    private fun play(tracks: List<Track>, start: Int, collection: Collection?, context: PlayContext, fromMs: Long) {
        if (tracks.isEmpty() && collection == null) return
        val i = start.coerceIn(0, maxOf(0, tracks.size - 1))
        // the other sources stop first
        onTakeOver()
        owner = true
        requeue = false
        this.context = context
        val gen = ++playGen
        pending = true
        queue.clear(); queue.addAll(tracks); index = i
        val now = clock()
        val first = tracks.getOrNull(i)
        expectedId = if (collection == null) first?.let(::idOf) else null
        store.update { st ->
            val s = if (first != null) st.withTrack(first, st.palette, upNext()) else st
            s.copy(playback = Playback(playing = true, positionMs = fromMs, reportedAtMs = now, durationMs = first?.durationMs ?: s.playback.durationMs),
                context = context, output = OutputDevice.THIS_PHONE)
        }
        if (first != null) loveLater(first)
        val q = JSONObject()
        if (collection != null) q.put(collection.kind, collection.id)
        else q.put("songs", JSONArray().apply { for (t in tracks) put(idOf(t)) })
        q.put("startWith", i)
        page.whenReady {
            // (a newer play, or another source, came while the page was starting: this one is not sent at all)
            if (gen != playGen || !owner) return@whenReady
            page.command("queue", q) { _, err ->
                // an answer to a queue that is no longer the latest changes nothing
                if (gen != playGen) return@command
                pending = false
                if (err != null) {
                    val t = clock()
                    store.update { if (owns) it.copy(playback = it.playback.copy(playing = false, positionMs = it.playback.positionAt(t), reportedAtMs = t)) else it }
                    onFailed(page.authorized, note("queue", err))
                } else if (!owner) {
                    // (another source started while the page was taking the queue: MusicKit starts it anyway)
                    page.command("pause", null, null)
                } else if (fromMs > 0) {
                    page.command("seek", fromMs, null)
                }
            }
        }
    }

    fun toggle() {
        val st = store.value
        val was = st.playback.playing
        // the page went away under the song: the new page gets the queue again, from where it was
        if (!was && requeue && owner && queue.isNotEmpty()) {
            val ctx = context ?: st.context
            play(ArrayList(queue), index.coerceAtLeast(0), null, ctx, requeueAtMs)
            return
        }
        val now = clock()
        store.update { it.copy(playback = it.playback.copy(playing = !was, positionMs = it.playback.positionAt(now), reportedAtMs = now)) }
        if (was) { page.command("pause", null, null); return }
        val gen = ++toggleGen
        val send = {
            page.command("play", null) { _, err ->
                // (only the latest ▶ may put the player back to paused; "noweb": no page at all)
                if (err != null && gen == toggleGen && owns && store.value.playback.playing) {
                    val t = clock()
                    store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = it.playback.positionAt(t), reportedAtMs = t)) }
                    onFailed(page.authorized, note("play", err))
                }
            }
        }
        // before MusicKit answers, ▶ waits for it instead of reaching nothing
        if (page.kitUp) send() else page.whenReady { if (gen == toggleGen && owner && store.value.playback.playing) send() }
    }

    private var toggleGen = 0

    /**
     * The page's sign-in went away while Apple had the player (it expired, or Apple signed out): shown paused, and the
     * failure says to sign in again (the sign-in card is the way back; nothing is retried by itself).
     */
    fun onAuthLost() {
        if (!owner) return
        val now = clock()
        if (owns) store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = it.playback.positionAt(now), reportedAtMs = now)) }
        pending = false
        onFailed(false, note("auth", "lost"))
    }

    /**
     * The page's renderer went away (it crashed or the system ended it; [AppleMusic] has already let the page go): shown
     * paused where it was, and the next ▶ hands the same queue to the page that comes back. Nothing restarts the sound
     * by itself.
     */
    fun onPageGone() {
        pending = false
        if (!owner) return
        val now = clock()
        val at = store.value.playback.positionAt(now)
        if (owns) store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = at, reportedAtMs = now)) }
        requeue = queue.isNotEmpty()
        requeueAtMs = if (owns) at else 0L
        onFailed(page.authorized, note("page", "gone"))
    }

    fun next() { zero(); page.command("next", null, null) }
    fun previous() { zero(); page.command("prev", null, null) }

    private fun zero() {
        val now = clock()
        store.update { it.copy(playback = it.playback.copy(positionMs = 0, reportedAtMs = now).seeked()) }
    }

    fun seek(ms: Long) {
        val now = clock()
        store.update { it.copy(playback = it.playback.copy(positionMs = maxOf(0L, ms), reportedAtMs = now).seeked()) }
        page.command("seek", maxOf(0L, ms), null)
    }

    /** MusicKit: shuffle 0 off / 1 songs. */
    fun toggleShuffle() {
        val on = !store.value.shuffle
        store.update { it.copy(shuffle = on) }
        page.command("shuffle", if (on) 1 else 0, null)
    }

    /** Off → all → one; Siren's repeat → MusicKit's (0 none, 2 all, 1 one). */
    fun cycleRepeat(): RepeatMode {
        val next = when (store.value.repeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }
        store.update { it.copy(repeat = next) }
        page.command("repeat", kitRepeat(next), null)
        return next
    }

    /** Jumps to the [i]-th song of the songs after this one (the queue list in the player, old playQueued). */
    fun jumpUpNext(i: Int) {
        val to = index + 1 + i
        if (i < 0 || to >= queue.size) return
        zero()
        page.command("at", to, null)
    }

    /** The songs after the playing one (50 at most, as the on-device player's). */
    private fun upNext(): List<Track> = if (index < 0) emptyList() else queue.drop(index + 1).take(UP_NEXT_MAX)

    // ------------------------------------------------------------------ like = Apple's "love" rating

    private fun loveLater(t: Track) = later(800) { if (store.value.track?.id == t.id) checkLoved() }

    fun checkLoved() {
        val t = store.value.track?.takeIf { it.id.source == Source.APPLE } ?: return
        page.command("rating", JSONObject().put("id", idOf(t))) { o, _ ->
            val v = (o?.optInt("v") ?: 0) == 1
            store.update { if (it.track?.id == t.id) it.copy(track = it.track.copy(liked = v)) else it }
        }
    }

    fun toggleLove() {
        val t = store.value.track?.takeIf { it.id.source == Source.APPLE } ?: return
        val now = !t.liked
        store.update { if (it.track?.id == t.id) it.copy(track = it.track.copy(liked = now)) else it }
        page.command("rate", JSONObject().put("id", idOf(t)).put("v", if (now) 1 else 0)) { _, err ->
            if (err != null) {
                store.update { if (it.track?.id == t.id) it.copy(track = it.track.copy(liked = !now)) else it }
                onLoveFailed()
            }
        }
    }

    // ------------------------------------------------------------------ what went wrong (b65 G10)

    /**
     * One failure the page reported, kept for the self test's `apple:` playback line (b65 G10: every error string was
     * thrown away, so "Apple Music에서 재생하지 못했습니다" could not be told apart from the other causes).
     * [kind]: where it came from ("queue" the setQueue + play command, "play" MusicKit's mediaPlaybackError);
     * [code]: the page's own error text, or one the command itself gives ("timeout" 30 s with no answer, "nokit" no
     * MusicKit in the page, "noweb" no page at all). A page error carries a code or a message, never a token or cookie.
     */
    data class Problem(val kind: String, val code: String, val atMs: Long) {
        /** Short enough for a toast: "queue/timeout", or just the kind when the page gave no text. */
        val label: String get() = if (code.isEmpty()) kind else "$kind/$code"
    }

    /** The last [PROBLEMS_KEPT] failures, oldest first (written on the main thread, read by the self test's thread). */
    private val problems = CopyOnWriteArrayList<Problem>()

    fun problems(): List<Problem> = ArrayList(problems)

    /** The self test's line: the last failures, newest first ("none" when none was seen). */
    fun problemLine(): String {
        val l = problems()
        return if (l.isEmpty()) "none" else l.asReversed().joinToString(", ") { it.label }
    }

    /** How many times the page reported playback state (0: no state ever arrived). */
    @Volatile var statesSeen = 0
        private set

    /** Keeps [code] under [kind] and gives the label the toast and the self test show. */
    private fun note(kind: String, code: String?): String {
        val p = Problem(kind, (code ?: "").trim().take(CODE_MAX), clock())
        problems.add(p)
        while (problems.size > PROBLEMS_KEPT) problems.removeAt(0)
        return p.label
    }

    // ------------------------------------------------------------------ state from the page

    /** The page's MusicKit reported (playing, position, shuffle, repeat, the song, the queue when it changed). */
    fun onState(o: JSONObject) {
        statesSeen++
        if (!owner) {
            // (the page sounds while another source has the player: it is told to stop, at most every few seconds)
            val now = clock()
            if (o.optBoolean("playing") && now - lastHush >= HUSH_MS) { lastHush = now; page.command("pause", null, null) }
            return
        }
        if (requeue) return
        if (pending) {
            // a report that comes while the new queue is being handed over is of the queue before, unless it already
            // names the song the new one starts with (an album or playlist handed over whole: wait for the answer)
            val id = o.optJSONObject("item")?.optString("id").orEmpty()
            val exp = expectedId
            if (exp == null || id != exp) return
            pending = false
        }
        val it = o.optJSONObject("item")
        val now = clock()
        val before = store.value
        val expected = before.playback.positionAt(now)
        var newTrack: Track? = null
        var durationNow = 0L
        val qi = o.optInt("idx", -1)
        if (qi >= 0) index = qi
        o.optJSONArray("queue")?.let { arr ->
            val l = ArrayList<Track>()
            for (k in 0 until arr.length()) {
                val t = fromItem(arr.optJSONObject(k)) ?: continue
                // a song from the list Siren sent: keep its richer fields
                l.add(queue.firstOrNull { x -> idOf(x) == idOf(t) } ?: t)
            }
            queue.clear(); queue.addAll(l)
        }
        if (it != null && it.optString("id").isNotEmpty()) {
            val id = it.optString("id")
            val cur = before.track
            if (cur == null || cur.id.source != Source.APPLE || idOf(cur) != id) {
                newTrack = queue.firstOrNull { q -> idOf(q) == id } ?: fromItem(it)
            } else if (cur.durationMs <= 0 && it.optLong("dur", 0) > 0) durationNow = it.optLong("dur")
        }
        val playing = o.optBoolean("playing")
        val pos = o.optLong("pos", expected)
        val shuffle = o.optInt("shuffle", 0) == 1
        val repeat = repeatOf(o.optInt("repeat", kitRepeat(before.repeat)))
        val up = upNext()
        val changed = newTrack != null || durationNow > 0 || playing != before.playback.playing || shuffle != before.shuffle ||
            repeat != before.repeat || up != before.upNext || Math.abs(pos - expected) > DRIFT_MS
        if (!changed) return
        store.update { st ->
            var s = st
            if (newTrack != null) s = s.withTrack(newTrack, s.palette, up)
            else if (durationNow > 0 && s.track != null) s = s.copy(track = s.track.copy(durationMs = durationNow))
            s.copy(upNext = up, shuffle = shuffle, repeat = repeat, output = OutputDevice.THIS_PHONE,
                playback = Playback(playing = playing, positionMs = pos, reportedAtMs = now,
                    durationMs = s.track?.durationMs?.takeIf { d -> d > 0 } ?: s.playback.durationMs, seekMark = s.playback.seekMark))
        }
        if (newTrack != null) loveLater(newTrack)
    }

    /**
     * The page reported a playback error (old: the player shows paused and says the song could not be played);
     * [message] is MusicKit's mediaPlaybackError text or code, kept so the toast and the self test can name it.
     */
    fun onError(message: String) {
        // (an error of the song before, reported while another one is being handed over, is not this one's)
        if (pending && owner) { note("play", message); return }
        if (owns) {
            val now = clock()
            store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = it.playback.positionAt(now), reportedAtMs = now)) }
        }
        onFailed(true, note("play", message))
    }

    companion object {
        const val UP_NEXT_MAX = 50
        /** How many of the last failures the self test's line shows. */
        const val PROBLEMS_KEPT = 5
        /** A page error text longer than this is cut (a toast and one report line, not a log). */
        const val CODE_MAX = 60
        /** A reported position this far from where the player thinks it is gets written (old: 1500 ms). */
        const val DRIFT_MS = 1500L
        /** The page sounding while another source plays is told to pause at most this often (2.5.2 B-2). */
        const val HUSH_MS = 3000L

        /** [Phase] from what is known of the page and the player (pure, for tests). */
        fun phaseOf(pageStarted: Boolean, kitUp: Boolean, authorized: Boolean, owner: Boolean, pending: Boolean, requeue: Boolean): Phase = when {
            !pageStarted || requeue -> Phase.NO_PAGE
            !kitUp -> Phase.LOADING
            !authorized -> Phase.SIGNED_OUT
            owner && pending -> Phase.QUEUEING
            owner -> Phase.PLAYABLE
            else -> Phase.READY
        }

        /** "apple:songs:123" → "123" (old idOf). */
        fun idOf(t: Track): String = t.id.local.substringAfterLast(':')

        fun kitRepeat(r: RepeatMode): Int = when (r) { RepeatMode.ONE -> 1; RepeatMode.ALL -> 2; RepeatMode.OFF -> 0 }
        fun repeatOf(k: Int): RepeatMode = when (k) { 1 -> RepeatMode.ONE; 2 -> RepeatMode.ALL; else -> RepeatMode.OFF }

        /** artwork.url is a template: "{w}x{h}bb.{f}" (old art). */
        fun art(attrs: JSONObject?, px: Int): String? {
            val u = attrs?.optJSONObject("artwork")?.optString("url", "") ?: return null
            if (u.isEmpty()) return null
            return u.replace("{w}", px.toString()).replace("{h}", px.toString()).replace("{f}", "jpg")
        }

        /** A song resource (catalog "songs" or "library-songs") as a track; null for anything else (old track). */
        fun track(o: JSONObject?): Track? {
            if (o == null) return null
            val type = o.optString("type")
            if (type != "songs" && type != "library-songs") return null
            val a = o.optJSONObject("attributes") ?: return null
            val id = o.optString("id").ifEmpty { return null }
            return Track(TrackId.of(Source.APPLE, "$type:$id"), a.optString("name"), a.optString("artistName"), a.optString("albumName"),
                a.optLong("durationInMillis", 0), art(a, 600))
        }

        /** The page's own flat item ({id, type, name, artist, album, dur, art}) as a track (old onState's fields). */
        fun fromItem(q: JSONObject?): Track? {
            if (q == null) return null
            val id = q.optString("id").ifEmpty { return null }
            val tpl = q.optString("art", "")
            val art = if (tpl.isEmpty()) null else art(JSONObject().put("artwork", JSONObject().put("url", tpl)), 600)
            return Track(TrackId.of(Source.APPLE, q.optString("type", "songs").ifEmpty { "songs" } + ":" + id), q.optString("name"),
                q.optString("artist"), q.optString("album"), q.optLong("dur", 0), art)
        }
    }
}
