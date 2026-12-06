package com.oneuibook.siren.next.local

import android.content.SharedPreferences
import com.oneuibook.siren.next.spotify.SpotifyMapping
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import java.util.Random

/**
 * One song file being played (android.media.MediaPlayer in the app, [LocalVoice.open]; a made-up one in tests). The
 * callbacks come on the main thread.
 */
interface Voice {
    /** Plays once the file is ready ([prepared] is told), from [seekTo] ms; [play] false: stays paused there. */
    fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit)
    fun start()
    fun pause()
    fun seekTo(ms: Long)
    fun setLevel(k: Float)
    val position: Long
    val playing: Boolean
    fun release()
}

/** The audio focus and the unplugged-headphones pause of the on-device player (old PlaybackGuard). */
interface Focus {
    fun request(): Boolean
    fun abandon()
}

/**
 * The on-device player (old LocalMusic's playback half): a queue of [LocalSong]s, its order as picked ([original]) and
 * shuffled, one [Voice] at a time, the state written to the [PlayerStore] the way Spotify's side writes its own.
 * Main thread only.
 *
 * Not here yet (the sound batch): crossfade, gapless, the pause fade, ReplayGain, left/right balance, bit-perfect USB.
 */
class LocalPlayback(
    private val store: PlayerStore,
    private val library: LocalLibrary,
    private val prefs: SharedPreferences,
    private val open: (LocalSong) -> Voice?,
    private val focus: Focus,
    private val clock: () -> Long,
    /** A song's own codec and figures, read off the main thread and handed back on it. */
    private val quality: (LocalSong, (Quality?) -> Unit) -> Unit = { _, _ -> },
    private val random: () -> Random = { Random() },
    /** Runs a step [ms] later on the main thread (the end-of-song watch). */
    private val later: (Long, () -> Unit) -> Unit = { _, _ -> },
) {
    /** The on-device player is about to sound: the other source lets go (old: Spotify paused, Apple Music yields). */
    var onTakeOver: () -> Unit = {}
    /** A file could not be opened or played (old toast R.string.playback_failed). */
    var onFailed: () -> Unit = {}
    /** The sleep timer waits for the end of this song: true once, and it is over (old SleepTimer.consumeEndOfSong). */
    var endOfSong: () -> Boolean = { false }
    /** A shared playlist's queue takes the end of its song (old UnifiedPlaylist.onBackendTrackEnded): true when it did. */
    var ended: () -> Boolean = { false }

    private val queue = ArrayList<LocalSong>()
    private val original = ArrayList<LocalSong>()
    private var index = 0
    private var voice: Voice? = null
    private var source: PlayContext = PlayContext(ContextKind.NONE)
    private var lastSave = Long.MIN_VALUE / 2
    /** Paused by a short focus loss (a call): play again when the focus comes back. */
    var resumeOnGain = false
        private set

    /** The on-device player has the player (set when it starts or is brought back, gone when Spotify takes over). */
    var active = false
        private set

    /** The song the player shows is the on-device player's. */
    val owns: Boolean get() = active && store.value.track?.id?.source == Source.LOCAL

    val wantedRepeat: RepeatMode get() = SpotifyMapping.repeatOf(prefs.getString("repeat", "off"))

    fun fullQueue(): List<LocalSong> = ArrayList(queue)
    fun currentIndex(): Int = index

    /**
     * [list] from its [idx]-th song; [sourceKey] / [sourceTitle]: the album or artist it is played from; [shuffle]: with
     * shuffle switched on (a list page's shuffle button, old LocalListPage: shuffle on and a random first song).
     */
    fun play(list: List<LocalSong>, idx: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false) {
        if (list.isEmpty()) return
        if (shuffle && !store.value.shuffle) store.update { it.copy(shuffle = true) }
        source = when {
            sourceKey == null -> PlayContext(ContextKind.NONE, sourceTitle ?: "", count = list.size)
            LocalLibrary.isAlbumKey(sourceKey) -> PlayContext(ContextKind.ALBUM, sourceTitle ?: "", list.firstOrNull()?.art?.ifEmpty { null }, sourceKey, list.size)
            else -> PlayContext(ContextKind.ARTIST, sourceTitle ?: "", list.firstOrNull()?.art?.ifEmpty { null }, sourceKey, list.size)
        }
        original.clear(); original.addAll(list)
        queue.clear(); queue.addAll(list)
        index = idx.coerceIn(0, list.size - 1)
        if (store.value.shuffle) shuffleRest()
        start(0)
    }

    private fun shuffleRest() {
        val cur = queue[index]
        val rest = ArrayList(queue)
        rest.remove(cur)
        rest.shuffle(random())
        queue.clear()
        queue.add(cur)
        queue.addAll(rest)
        index = 0
    }

    fun toggleShuffle() {
        val on = !store.value.shuffle
        if (queue.isNotEmpty() && owns) {
            val cur = queue[index]
            if (on) shuffleRest()
            else { queue.clear(); queue.addAll(original); index = queue.indexOf(cur).coerceAtLeast(0) }
        }
        store.update { it.copy(shuffle = on, upNext = if (owns) upNext() else it.upNext) }
        saveState(true)
    }

    fun cycleRepeat(): RepeatMode {
        val next = when (store.value.repeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }
        prefs.edit().putString("repeat", SpotifyMapping.repeatName(next)).apply()
        store.update { it.copy(repeat = next) }
        return next
    }

    private fun start(seekTo: Long, play: Boolean = true) {
        val t = queue[index]
        if (play) onTakeOver()
        release()
        val v = open(t)
        if (v == null) { announce(t, seekTo, playing = false); onFailed(); return }
        voice = v
        // (named first: what the file answers, at once or later, is then the last word on whether it plays)
        announce(t, seekTo, playing = play)
        val gen = ++generation
        var ready = false
        v.prepare(seekTo, play,
            prepared = {
                if (voice === v) {
                    ready = true
                    if (play && focus.request()) v.start()
                    sync()
                    watch(gen, v, -1L, 0)
                }
            },
            completed = { if (voice === v) onComplete() },
            failed = {
                if (voice === v) {
                    onFailed()
                    // (0.0.9 QA: a file that breaks while it plays left the player "playing" at its end; MediaPlayer
                    // sends no completion after an error. It goes on to the next song, unless songs keep failing.)
                    val wasPlaying = store.value.playback.playing
                    release()
                    if (ready && wasPlaying && ++failedInRow < FAIL_MAX) onComplete() else stopHere()
                }
            })
    }

    private var generation = 0
    private var failedInRow = 0

    /**
     * Watches the playing song once a second (0.0.9 emulator QA: Song 03 reached its end and stayed "playing" at it for
     * over a minute, no completion came). At the end of the song with the file no longer playing, or standing still there
     * for [STUCK_TICKS] looks, it is over and the next one comes as at a completion. Also keeps the store's position true.
     */
    private fun watch(gen: Int, v: Voice, lastPos: Long, still: Int) {
        later(WATCH_MS) {
            if (gen != generation || voice !== v || !owns) return@later
            val dur = store.value.track?.durationMs ?: 0L
            val pos = runCatching { v.position }.getOrDefault(0L)
            val sounding = runCatching { v.playing }.getOrDefault(false)
            val wanted = store.value.playback.playing
            val atEnd = dur > 0 && pos >= dur - END_SLACK_MS
            val stillNow = if (sounding && pos == lastPos) still + 1 else 0
            // (a song that plays on for a while ends a run of broken ones)
            if (sounding && pos > lastPos && lastPos >= 0) failedInRow = 0
            when {
                wanted && atEnd && (!sounding || stillNow >= STUCK_TICKS) -> onComplete()
                else -> {
                    if (wanted) sync()
                    watch(gen, v, pos, stillNow)
                }
            }
        }
    }

    /** [t] is the playing song now: the store, with the songs after it. */
    private fun announce(t: LocalSong, at: Long, playing: Boolean) {
        val track = t.track()
        val now = clock()
        active = true
        store.update { st ->
            val changed = st.track?.id != track.id
            (if (changed) st.withTrack(track, st.palette, upNext()) else st.copy(track = track, upNext = upNext())).copy(
                playback = Playback(playing = playing, positionMs = at, reportedAtMs = now, durationMs = track.durationMs),
                repeat = wantedRepeat, context = source, output = OutputDevice.THIS_PHONE,
                fileQuality = if (changed) null else st.fileQuality,
            )
        }
        quality(t) { q -> store.update { st -> if (st.track?.id == track.id) st.copy(fileQuality = q) else st } }
        saveState(true)
    }

    private fun onComplete() {
        // sleep timer set to "end of this song": stop here, nothing of the next song plays
        if (endOfSong()) { stopHere(); return }
        if (ended()) return
        when {
            wantedRepeat == RepeatMode.ONE -> start(0)
            index + 1 < queue.size -> { index++; start(0) }
            wantedRepeat == RepeatMode.ALL -> { index = 0; start(0) }
            prefs.getBoolean("autoplay", true) && library.songs.size > 1 -> {
                // autoplay: keep going with the rest of the library instead of stopping
                val rest = ArrayList(library.songs)
                rest.shuffle(random())
                queue.addAll(rest)
                index++
                start(0)
            }
            else -> stopHere()
        }
    }

    private fun stopHere() {
        generation++
        val now = clock()
        store.update { if (owns) it.copy(playback = it.playback.copy(playing = false, positionMs = 0, reportedAtMs = now)) else it }
        saveState(false)
    }

    /** Pauses the on-device song at once (headphones removed, a call came in). */
    fun pauseNow() {
        runCatching { voice?.takeIf { it.playing }?.pause() }
        sync()
    }

    /** Hand-off to Spotify: the device player stops completely and gives up the audio focus. */
    fun stopForOther() {
        // (Spotify plays now: the next start of the app shouldn't bring the on-device queue back over it)
        if (owns) prefs.edit().putBoolean(LQ_ACTIVE, false).apply()
        active = false
        if (voice == null) return
        release()
        resumeOnGain = false
        focus.abandon()
    }

    /** Copies the player's state into the store (only while an on-device song is the current one). */
    fun sync() {
        if (!owns) return
        val v = voice
        val now = clock()
        store.update { st ->
            if (v == null) st.copy(playback = st.playback.copy(reportedAtMs = now, positionMs = st.playback.positionAt(now)))
            else st.copy(playback = st.playback.copy(playing = runCatching { v.playing }.getOrDefault(false),
                positionMs = runCatching { v.position }.getOrDefault(st.playback.positionMs), reportedAtMs = now))
        }
        if (!store.value.playback.playing || now - lastSave > 3000) saveState(false)
    }

    fun toggle() {
        val v = voice
        if (v == null) { if (queue.isNotEmpty()) start(store.value.playback.positionAt(clock())); return }
        runCatching {
            if (v.playing) v.pause()
            else if (focus.request()) v.start()
        }
        sync()
    }

    fun next() {
        if (queue.isEmpty()) return
        index = (index + 1) % queue.size
        start(0)
    }

    fun previous() {
        if (queue.isEmpty()) return
        if (store.value.playback.positionAt(clock()) > 3000) { seek(0); return }
        prevTrack()
    }

    /** The song before, wherever this one is playing (a swipe on the cover). */
    fun prevTrack() {
        if (queue.isEmpty()) return
        index = (index - 1 + queue.size) % queue.size
        start(0)
    }

    fun seek(ms: Long) {
        runCatching { voice?.seekTo(ms) }
        val now = clock()
        store.update { if (owns) it.copy(playback = it.playback.copy(positionMs = ms, reportedAtMs = now)) else it }
        if (voice != null) sync()
    }

    /** The level of this player's sound, 0..1 (the sleep timer's fade). */
    fun setLevel(k: Float) { runCatching { voice?.setLevel(k.coerceIn(0f, 1f)) } }

    /** Jumps to the [i]-th song of the songs after this one. */
    fun jumpUpNext(i: Int) {
        val to = index + 1 + i
        if (i < 0 || to >= queue.size) return
        index = to
        start(0)
    }

    /** The songs after the playing one (old upNext: 50 at most), and the one a wrap brings when repeating all. */
    private fun upNext() = (index + 1 until minOf(queue.size, index + 1 + UP_NEXT_MAX)).map { queue[it].track() }

    /** The playing song's picture changed: the art is to be made again for it (the app sets it). */
    var onArtChanged: (com.oneuibook.siren.next.state.Track) -> Unit = {}

    /** An album's picture changed (the user's own cover): the queue's songs of it and the playing one take it. Main thread. */
    fun artChanged(albumKey: String, art: String) {
        for (i in queue.indices) if (queue[i].albumKey == albumKey) queue[i] = queue[i].copy(art = art)
        for (i in original.indices) if (original[i].albumKey == albumKey) original[i] = original[i].copy(art = art)
        if (!owns) return
        val cur = queue.getOrNull(index) ?: return
        store.update { it.copy(track = if (cur.albumKey == albumKey) cur.track() else it.track, upNext = upNext()) }
        if (cur.albumKey == albumKey) onArtChanged(cur.track())
    }

    /** The song a swipe to [dir] brings (old Player.neighbor: the queue wraps). */
    fun neighbor(dir: Int): LocalSong? = if (queue.size < 2) null else queue[(index + dir + queue.size) % queue.size]

    private fun release() {
        runCatching { voice?.release() }
        voice = null
    }

    // ---- audio focus and unplugged headphones (old PlaybackGuard, the on-device half)

    /** A focus change (android.media.AudioManager's values). */
    fun onFocusChange(change: Int) {
        if (!owns) return
        val playing = store.value.playback.playing
        when (focusAction(change, playing, resumeOnGain, prefs.getBoolean(PREF_RESUME, true))) {
            "pause" -> {
                pauseNow()
                // (a call or a prompt hands the focus back when it ends; another music app (LOSS) doesn't)
                resumeOnGain = change == LOSS_TRANSIENT
            }
            "resume" -> { resumeOnGain = false; toggle() }
            else -> if (change == LOSS) resumeOnGain = false
        }
    }

    /** Headphones unplugged or a Bluetooth headset gone: pause, so the song doesn't come out of the speaker. */
    fun onNoisy() {
        if (!prefs.getBoolean(PREF_UNPLUG, true) || !owns || !store.value.playback.playing) return
        resumeOnGain = false
        pauseNow()
    }

    // ---- the queue kept across restarts (old F1)

    /** Keeps the on-device queue and where it is, so the next start of the app picks up there (paused). */
    fun saveState(full: Boolean) {
        if (queue.isEmpty() || !owns) return
        lastSave = clock()
        val e = prefs.edit().putLong(LQ_POS, store.value.playback.positionAt(clock())).putBoolean(LQ_ACTIVE, true)
        if (full) {
            val from = maxOf(0, index - LQ_MAX / 4)
            e.putString(LQ_IDS, idList(queue, from)).putInt(LQ_INDEX, index - from)
                .putString(LQ_ORIG, if (store.value.shuffle) idList(original, 0) else "")
                .putBoolean(LQ_SHUFFLE, store.value.shuffle)
                .putString(LQ_SRC, source.uri).putString(LQ_SRC_TITLE, source.name)
        }
        e.apply()
    }

    /** After the library is read: nothing playing yet and the last thing played was on the device: it is back, paused. */
    fun restore() {
        if (store.value.track != null || store.value.playback.playing || queue.isNotEmpty()) return
        if (!prefs.getBoolean(LQ_ACTIVE, false)) return
        val byId = library.songs.associateBy { it.id }
        val q = fromIds(prefs.getString(LQ_IDS, ""), byId)
        if (q.isEmpty()) return
        val i = prefs.getInt(LQ_INDEX, 0).coerceIn(0, q.size - 1)
        queue.addAll(q)
        original.addAll(fromIds(prefs.getString(LQ_ORIG, ""), byId).ifEmpty { q })
        index = i
        val t = q[i]
        val pos = maxOf(0L, prefs.getLong(LQ_POS, 0L))
        val key = prefs.getString(LQ_SRC, null)
        val title = prefs.getString(LQ_SRC_TITLE, null) ?: ""
        source = when {
            key == null -> PlayContext(ContextKind.NONE, title, count = q.size)
            LocalLibrary.isAlbumKey(key) -> PlayContext(ContextKind.ALBUM, title, t.art.ifEmpty { null }, key, q.size)
            else -> PlayContext(ContextKind.ARTIST, title, t.art.ifEmpty { null }, key, q.size)
        }
        store.update { it.copy(shuffle = prefs.getBoolean(LQ_SHUFFLE, false)) }
        announce(t, if (t.durationMs > 0 && pos >= t.durationMs - 1000) 0 else pos, playing = false)
    }

    companion object {
        const val UP_NEXT_MAX = 50
        const val WATCH_MS = 1000L
        /** Within this of the song's length counts as its end. */
        const val END_SLACK_MS = 1500L
        /** Looks at one place, still "playing", before the song counts as over. */
        const val STUCK_TICKS = 3
        /** Songs failing one after another: stop after this many. */
        const val FAIL_MAX = 3
        const val PREF_UNPLUG = "pause_on_unplug"
        const val PREF_RESUME = "resume_after_focus"
        const val LQ_IDS = "lq_ids"; const val LQ_ORIG = "lq_orig"; const val LQ_INDEX = "lq_index"; const val LQ_POS = "lq_pos"
        const val LQ_ACTIVE = "lq_active"; const val LQ_SRC = "lq_src"; const val LQ_SRC_TITLE = "lq_src_title"; const val LQ_SHUFFLE = "lq_shuffle"
        /** At most this many songs of the queue are kept (around the playing one). */
        const val LQ_MAX = 2000

        // android.media.AudioManager.AUDIOFOCUS_*
        const val GAIN = 1
        const val LOSS = -1
        const val LOSS_TRANSIENT = -2

        /** The ids (MediaStore numbers) of [l] from [from] on, at most [LQ_MAX], comma-separated. */
        fun idList(l: List<LocalSong>, from: Int): String = l.drop(maxOf(0, from)).take(LQ_MAX).joinToString(",") { it.id.toString() }

        /** The songs of [ids] found in [byId], in order; songs no longer there are left out. */
        fun fromIds(ids: String?, byId: Map<Long, LocalSong>): List<LocalSong> =
            if (ids.isNullOrEmpty()) emptyList() else ids.split(",").mapNotNull { it.trim().toLongOrNull()?.let(byId::get) }

        /** The decision for a focus change, apart from doing it. "pause", "resume" or null. */
        fun focusAction(change: Int, playing: Boolean, pausedByFocus: Boolean, resumeOn: Boolean): String? = when (change) {
            LOSS, LOSS_TRANSIENT -> if (playing) "pause" else null
            GAIN -> if (pausedByFocus && resumeOn && !playing) "resume" else null
            else -> null
        }
    }
}
