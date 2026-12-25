package com.oneuibook.siren.next.watch

import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The phone's side of the watch app (docs/WATCH_PLAN.md 3): takes the watch's presses to the player and tells an open
 * watch app what plays. With no watch app on screen it does nothing at all: it starts with a watch's
 * [WatchAsk.OPEN] and ends with its [WatchAsk.CLOSE], a watch out of reach, or [WatchWire.LEASE_MS] without a word.
 *
 * Told only what changed: the place in the song runs on the watch by itself, a new one goes out after a seek or a stall
 * ([DRIFT_MS]). A new song's picture goes before its name, so the watch changes both at once. On the main thread.
 */
class WatchDesk(
    private val player: Player,
    private val port: Port,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val work: CoroutineDispatcher,
) {
    /** What the desk needs of the player. */
    interface Player {
        val state: StateFlow<PlayerState>
        val art: StateFlow<Map<TrackId, Art>>
        /** Changes when a song's lyrics are found, linked by hand or moved. */
        val lyricsChanged: Flow<*>
        /** Changes when a like is given or taken back anywhere; [liked]: the playing song's (the store's own is written on screen only). */
        val likesChanged: Flow<*>
        fun liked(): Boolean
        /** The song's lyrics as the preview shows them, and how far they are moved (ms, later positive); null: none (yet). */
        fun lyrics(s: PlayerState): Words?
        fun volume(): Int
        fun setVolume(pct: Int)
        fun toggle()
        fun next()
        fun previous()
        fun seek(ms: Long)
        fun like()
        /** Changes when a device comes or goes or the sound moves on the phone. */
        val outputsChanged: Flow<*>
        /** Where the sound is: its name and icon. */
        fun output(s: PlayerState): Pair<String, String>
        /** The output list as it is known now; [look]: Spotify's devices asked for anew, [then] when they are there. */
        fun outputs(): WatchOutputs
        fun look(then: () -> Unit)
        /** A device the user picked on the watch; nothing if it is not in the list any more. */
        fun pickOutput(key: String)
        /** The key of the list a watch opens first; a list by its key ([WatchShelf.load]: blocks, never throws); a row's small picture. */
        fun firstShelf(): String
        fun shelf(key: String): WatchShelf.Shelf
        suspend fun thumb(image: String): ByteArray?
    }
    class Words(val lines: List<LyricsTimeline.Shown>, val synced: Boolean, val shiftMs: Long)

    interface Port {
        /** Sends to the watch [node]; [lost] when it can't be reached. */
        fun send(node: String, path: String, bytes: ByteArray, lost: () -> Unit)
    }

    private class Watch(val node: String, val px: Int) {
        var job: Job? = null
        var until = 0L
        var picture = ""
        var now: WatchNow? = null
        var words: WatchLyrics? = null
        /** The tile looks for a moment, the app is not open: no lyrics for it. */
        var glance = false
        /** Its output list is open; what it shows. */
        var listing = false
        var outputs: WatchOutputs? = null
        /** The small pictures it has. */
        val thumbs = HashSet<String>()
        /** The open watch app's last question not answered yet. */
        var echo = 0L
    }
    private val watches = HashMap<String, Watch>()
    val open: Boolean get() = watches.isNotEmpty()

    /** The lists read lately, by key: a tap plays the very rows the watch shows. */
    private val shelves = object : LinkedHashMap<String, WatchShelf.Shelf>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WatchShelf.Shelf>?) = size > SHELVES
    }

    fun ask(node: String, a: WatchAsk) {
        when (a.what) {
            WatchAsk.OPEN -> open(node, a)
            WatchAsk.CLOSE -> close(node)
            WatchAsk.OUTPUTS -> watches[node]?.let { w ->
                w.echo = a.at
                w.listing = a.arg == 1L
                w.outputs = null
                // (the phone's own outputs at once, Spotify's devices when it has answered; asked once each time the list is opened)
                if (w.listing) { outputs(w); player.look { if (watches[node] === w) { w.outputs = null; outputs(w) } } }
                tell(w, answer = true)
            }
            WatchAsk.BROWSE -> watches[node]?.let { w ->
                w.echo = a.at
                tell(w, answer = true)
                scope.launch { browse(w, a.have, a.arg.toInt().coerceAtLeast(0)) }
            }
            else -> {
                watches[node]?.echo = a.at
                scope.launch { act(a); watches[node]?.let { tell(it, answer = true) } }
            }
        }
    }

    private fun open(node: String, a: WatchAsk) {
        val was = watches[node]
        if (was != null) {
            // (a glance while the app is open changes nothing for the app)
            if (a.arg != 1L) was.glance = false
            was.until = maxOf(was.until, clock() + lease(was))
            was.echo = a.at
            was.picture = a.have
            // (the watch app was started again: it has nothing any more)
            if (a.have.isEmpty()) { was.words = null; was.listing = false; was.thumbs.clear() }
            scope.launch { tell(was, answer = true); extras(was) }
            return
        }
        val w = Watch(node, a.px).apply { glance = a.arg == 1L; until = clock() + lease(this); echo = a.at; picture = a.have }
        watches[node] = w
        w.job = scope.launch {
            launch {
                while (true) { val left = w.until - clock(); if (left <= 0) break; delay(left) }
                close(node)
            }
            combine(player.state, player.art, player.lyricsChanged, player.likesChanged, player.outputsChanged) { _, _, _, _, _ -> }.conflate().collect {
                song(w)
                tell(w, answer = w.echo != 0L)
                outputs(w)
                extras(w)
                delay(PACE_MS)
            }
        }
    }

    private fun lease(w: Watch) = if (w.glance) WatchWire.GLANCE_MS else WatchWire.LEASE_MS

    private fun close(node: String) { watches.remove(node)?.job?.cancel() }

    private suspend fun act(a: WatchAsk) {
        if (a.what == WatchAsk.PICK) { player.pickOutput(a.have); return }
        if (a.what == WatchAsk.PLAY) { play(a.have, a.arg.toInt()); return }
        // (the press started the app: the song it had last comes back in a moment, as for the widget's buttons)
        if (player.state.value.track == null) withTimeoutOrNull(WAIT_MS) { player.state.first { it.track != null } } ?: return
        when (a.what) {
            WatchAsk.TOGGLE -> player.toggle()
            WatchAsk.NEXT -> player.next()
            WatchAsk.PREVIOUS -> player.previous()
            WatchAsk.LIKE -> player.like()
            WatchAsk.VOLUME -> player.setVolume(a.arg.toInt().coerceIn(0, 100))
            WatchAsk.SEEK -> player.seek(a.arg.coerceAtLeast(0))
        }
    }

    /** Another song than the watch has: its picture first, waited for a moment. */
    private suspend fun song(w: Watch) {
        val t = player.state.value.track ?: return
        if (w.picture == t.id.value) return
        if (w.now != null && w.now?.key != t.id.value && player.art.value[t.id] == null)
            withTimeoutOrNull(ART_WAIT_MS) { player.art.first { it[t.id] != null || player.state.value.track?.id != t.id } }
        picture(w)
    }

    private suspend fun picture(w: Watch) {
        val t = player.state.value.track ?: return
        if (w.picture == t.id.value) return
        val art = player.art.value[t.id] ?: return
        val jpeg = withContext(work) { runCatching { WatchPainter.jpeg(art, w.px) }.getOrNull() } ?: return
        if (watches[w.node] !== w) return
        w.picture = t.id.value
        send(w, WatchWire.ART, WatchPicture(t.id.value, jpeg).bytes())
    }

    private fun tell(w: Watch, answer: Boolean) {
        val n = now(player.state.value)
        val last = w.now
        if (!answer && last != null && n.sameBut(last) && kotlin.math.abs(n.positionMs - last.positionAt(n.clock)) < DRIFT_MS) return
        w.now = n
        // (told of another song, the watch lets go of the lyrics it has)
        if (w.words?.key != n.key) w.words = null
        send(w, WatchWire.NOW, n.copy(echo = w.echo).bytes())
        w.echo = 0
    }

    /** The output list, while it is open on the watch and when it changed. */
    private fun outputs(w: Watch) {
        if (!w.listing) return
        val o = player.outputs()
        if (o == w.outputs) return
        w.outputs = o
        send(w, WatchWire.OUTPUTS, o.bytes())
    }

    /** [have] rows of the list [key] are on the watch: the next ones, and their pictures as they are read. */
    private suspend fun browse(w: Watch, key: String, have: Int) {
        val k = key.ifEmpty { player.firstShelf() }
        // (opened anew: read again, what the phone keeps of it answers at once)
        var s = shelves[k]?.takeIf { have > 0 } ?: withContext(work) { player.shelf(k) }
        while (have >= s.rows.size) s = grown(s) ?: break
        if (s.rows.isNotEmpty()) shelves[k] = s
        if (watches[w.node] !== w) return
        val part = s.rows.drop(have).take(PAGE)
        fun name(image: String) = Integer.toHexString(image.hashCode())
        send(w, WatchWire.LIST, WatchList(k, s.title, part.map { r -> r.shown.copy(thumb = r.image?.let(::name).orEmpty()) }, s.playable, s.sources, have,
            // (a page that could not be read ends the list: the watch would ask for it on and on)
            have + part.size < s.rows.size || s.next != null && part.isNotEmpty(), s.note).bytes())
        // (a few at a time: the first rows have theirs while the rest are fetched)
        for (few in part.mapNotNull { it.image }.distinct().filter { name(it) !in w.thumbs }.chunked(THUMBS)) {
            val got = few.map { u -> scope.async { u to player.thumb(u) } }.awaitAll().mapNotNull { (u, b) -> b?.let { name(u) to it } }.toMap()
            if (watches[w.node] !== w) return
            if (got.isEmpty()) continue
            w.thumbs += got.keys
            send(w, WatchWire.THUMBS, WatchThumbs(got).bytes())
        }
    }

    /** [s] with its next page; null: there is none, or it could not be read. */
    private suspend fun grown(s: WatchShelf.Shelf): WatchShelf.Shelf? {
        val next = s.next ?: return null
        val n = withContext(work) { runCatching { next() }.getOrNull() } ?: return null
        return WatchShelf.Shelf(s.title, s.rows + n.rows, s.sources, s.note, n.next, s.playable, s.play)
    }

    /** By the user's own tap, on the output the phone plays on now. */
    private suspend fun play(key: String, row: Int) {
        val s = shelves[key] ?: withContext(work) { player.shelf(key) }
        val songs = s.rows.map { it.item }
        when (row.toLong()) {
            WatchAsk.ALL -> if (s.playable && songs.isNotEmpty()) s.play(songs, 0, false)
            WatchAsk.SHUFFLED -> if (s.playable && songs.isNotEmpty()) s.play(songs, 0, true)
            else -> if (s.rows.getOrNull(row)?.shown?.open?.isEmpty() == true) s.play(songs, row, false)
        }
    }

    private suspend fun extras(w: Watch) {
        picture(w)
        if (w.glance) return
        val s = player.state.value
        val t = s.track ?: return
        val had = w.words
        val l = player.lyrics(s)
        val x = withContext(work) { pack(t.id.value, l) }
        // (the same lyrics again, or none while the watch knows of none)
        if (x == had || (x.lines.isEmpty() && had?.key != x.key)) return
        if (watches[w.node] !== w) return
        w.words = x
        val b = x.bytes()
        if (b.size <= WatchWire.MAX_BYTES) send(w, WatchWire.LYRICS, b)
    }

    private fun send(w: Watch, path: String, b: ByteArray) = port.send(w.node, path, b) { scope.launch { if (watches[w.node] === w) close(w.node) } }

    internal fun now(s: PlayerState): WatchNow {
        val at = clock()
        val t = s.track ?: return WatchNow(clock = at)
        val out = player.output(s)
        return WatchNow(
            key = t.id.value, title = t.title, artist = t.artist, playing = s.playback.playing,
            // (where the player itself says it is: the lyrics' own time)
            positionMs = s.playback.heardAt(at), durationMs = if (s.playback.durationMs > 0) s.playback.durationMs else t.durationMs, clock = at,
            liked = player.liked(), volume = player.volume(),
            output = out.first, outputGlyph = out.second,
            base = s.palette.base, accent = s.palette.glow.firstOrNull() ?: 0xFFFFFFFF.toInt(),
        )
    }

    companion object {
        /** At most one round of news this often. */
        const val PACE_MS = 200L
        /** The song is this far from where the watch has it: told. */
        const val DRIFT_MS = 400L
        const val ART_WAIT_MS = 900L
        const val WAIT_MS = 3000L
        /** Rows sent at once; pictures sent at once (each some 4 KB, a message is at most [WatchWire.MAX_BYTES]); lists kept. */
        const val PAGE = 30
        const val THUMBS = 6
        const val SHELVES = 12

        /** [l] for the watch; no lines: the song has none. */
        internal fun pack(key: String, l: Words?): WatchLyrics {
            if (l == null) return WatchLyrics(key, false, emptyList())
            fun t(ms: Long) = if (ms < 0) ms else (ms + l.shiftMs).coerceAtLeast(0)
            return WatchLyrics(key, l.synced, l.lines.map { x ->
                WatchLyrics.Line(t(x.startMs), t(x.endMs), x.text, x.caption.orEmpty(), x.spans.map { WatchLyrics.Span(it.toChar, t(it.startMs), t(it.endMs)) })
            })
        }
    }
}
