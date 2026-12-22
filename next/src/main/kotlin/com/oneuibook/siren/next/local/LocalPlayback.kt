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
    /** The player's two channel volumes, 0..1 (balance, ReplayGain, the sleep timer and the fades multiplied). */
    fun setVolume(left: Float, right: Float)
    /**
     * Gapless (old setNextMediaPlayer): [next], prepared, starts the moment this one ends; null: none. False when it
     * is refused.
     */
    fun follow(next: Voice?): Boolean
    val position: Long
    /** The file's length (ms), 0 before it is known. */
    val duration: Long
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
 * The sound (PORT_PLAN P2, old LocalMusic F1): ReplayGain and left/right balance ([LocalSound]), the pause / play fade,
 * gapless (the next song handed to the player), crossfade (the next song started near the end, the two levels crossed).
 * Bit-perfect USB output is not ported (off in 0.20.0 since 12-01, user 12-06 Q2).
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
    private val sound: LocalSound = LocalSound(prefs),
    /** Runs a block after some ms on the main thread (the end-of-song watch, the fades' steps and the crossfade's tick). */
    private val later: (Long, () -> Unit) -> Unit = { _, _ -> },
) {
    /** The on-device player is about to sound: the other source lets go (old: Spotify paused, Apple Music yields). */
    var onTakeOver: () -> Unit = {}
    /** A file could not be opened or played (old toast R.string.playback_failed). */
    var onFailed: () -> Unit = {}
    /** A YouTube Music stream broke again where it was: held there, paused (the app says so). */
    var onStreamHeld: () -> Unit = {}
    /** The sleep timer waits for the end of this song: true once, and it is over (old SleepTimer.consumeEndOfSong). */
    var endOfSong: () -> Boolean = { false }
    /** A shared playlist's queue takes the end of its song (old UnifiedPlaylist.onBackendTrackEnded): true when it did. */
    var ended: () -> Boolean = { false }
    /** The sleep timer stops at this song's end: nothing is started early (old SleepTimer.holdsNext). */
    var holdsNext: () -> Boolean = { false }
    /**
     * YouTube Music's up-next (InnerTube `next`, [com.oneuibook.siren.next.ytm.YtmRadio]): the songs after [seed]'s radio,
     * or the page after [continuation]; [done] on the main thread with the songs (empty: none) and the next page's token.
     * Null: no YouTube Music up-next (tests, and the app before it is set).
     */
    var radio: ((seed: LocalSong, continuation: String?, done: (List<LocalSong>, String?) -> Unit) -> Unit)? = null
    /** Another queue plays its songs through this player one at a time (a shared playlist): nothing is added here. */
    var foreign: () -> Boolean = { false }

    /**
     * False for a music server's song that can't be played now (its server isn't there and it isn't kept on the phone,
     * [com.oneuibook.siren.next.net.NetMusic.playable]): it is passed over, wherever the next song is looked for.
     */
    var playable: (LocalSong) -> Boolean = { true }
    /** A song that isn't [playable] was asked for itself (the app says so). */
    var onUnreachable: () -> Unit = {}
    /** The song playing and the one after it (null: none), as soon as they are known: the play cache takes them. */
    var onAhead: (now: LocalSong, next: LocalSong?) -> Unit = { _, _ -> }

    private val queue = ArrayList<LocalSong>()
    private val original = ArrayList<LocalSong>()
    private var index = 0
    private var voice: Voice? = null
    private var source: PlayContext = PlayContext(ContextKind.NONE)
    private var lastSave = Long.MIN_VALUE / 2
    // ---- YouTube Music up-next (user 12-12 "YTM 라디오 / 리스트 끝나면 이어서")
    /** The YouTube Music songs added by autoplay after the list ran out (their video ids): they play "다음 자동 재생". */
    private val autoIds = HashSet<String>()
    /** The next page of the radio playing (null: none yet, the next one starts from the last song's radio). */
    private var radioCont: String? = null
    /** A new list (play, restore) makes the answers asked for the one before stale. */
    private var listGen = 0
    private var radioAsking = false
    /** The list ran out while its up-next was still being asked for: the first song of the answer plays. */
    private var playOnRadio = false
    // ---- the sound (old LocalMusic F1)
    /** Siren's own level over the song's gains (0..1): the sleep timer's fade. */
    private var level = 1f
    /** The playing voice's own level in a crossfade or a soft pause (0..1). */
    private var mixK = 1f
    /** A soft pause is running: the voice still sounds while it fades, but it counts as paused. */
    private var pausing = false
    private var rampGen = 0
    /** The song before, fading out under the new one (null: none), and its file. */
    private var fading: Voice? = null
    private var fadingUri: String? = null
    private var fadingBase = 1f
    private var fadeStart = 0L
    private var fadeLen = 0
    private var fadeGen = 0
    /** 2.5.2 B-5: the incoming song of the running crossfade answered (prepared) and sounds. */
    private var xfReady = false
    /** The song the running crossfade started from, to go back to when the incoming one can't start. */
    private var xfFrom: LocalSong? = null
    /** No crossfade out of this voice any more (its next song failed to open): it ends the normal way. */
    private var noFadeFrom: Voice? = null
    /** The next song, prepared and handed to the voice to follow without a gap (null: none). */
    private var nextVoice: Voice? = null
    private var nextIdx = -1
    private var nextSet = false
    private var ticking = false

    /** Paused by a short focus loss (a call): play again when the focus comes back. */
    var resumeOnGain = false
        private set

    /** The on-device player has the player (set when it starts or is brought back, gone when Spotify takes over). */
    var active = false
        private set

    /** The song the player shows is the on-device player's (a song file, or a YouTube Music song from its stream). */
    val owns: Boolean get() = active && store.value.track?.id?.source?.phonePlayer == true

    val wantedRepeat: RepeatMode get() = SpotifyMapping.repeatOf(prefs.getString("repeat", "off"))

    fun fullQueue(): List<LocalSong> = ArrayList(queue)
    fun currentIndex(): Int = index

    /**
     * [list] from its [idx]-th song; [sourceKey] / [sourceTitle]: the album or artist it is played from; [shuffle]: with
     * shuffle switched on (a list page's shuffle button, old LocalListPage: shuffle on and a random first song).
     */
    /**
     * What a place the songs play from is: an on-device album, a YouTube Music album or playlist (YTM pages 12-12,
     * "ytm:" + its browse id), else an artist.
     */
    private fun placeKind(key: String): ContextKind = when {
        LocalLibrary.isAlbumKey(key) -> ContextKind.ALBUM
        key.startsWith("ytm:") -> when (com.oneuibook.siren.next.ytm.YtmParse.kindOf(key.removePrefix("ytm:"), "")) {
            com.oneuibook.siren.next.ytm.YtmKind.ALBUM -> ContextKind.ALBUM
            com.oneuibook.siren.next.ytm.YtmKind.ARTIST -> ContextKind.ARTIST
            else -> ContextKind.PLAYLIST
        }
        else -> ContextKind.ARTIST
    }

    /**
     * True (and said, [onUnreachable]) when the [idx]-th of [list] was picked and can't be played now; a shuffle starts
     * from another of its songs instead, when it has one.
     */
    fun refuses(list: List<LocalSong>, idx: Int, shuffle: Boolean = false): Boolean {
        val t = list.getOrNull(idx) ?: return false
        if (playable(t) || (shuffle && list.any(playable))) return false
        onUnreachable()
        return true
    }

    /** The first [playable] song after the playing one, from the list's start again with [wrap] (up to itself); -1 none. */
    private fun following(wrap: Boolean): Int {
        for (i in index + 1 until queue.size) if (playable(queue[i])) return i
        if (wrap) for (i in 0..minOf(index, queue.size - 1)) if (playable(queue[i])) return i
        return -1
    }

    private fun tellAhead() { queue.getOrNull(index)?.let { onAhead(it, queue.getOrNull(nextIndex())) } }

    fun play(list: List<LocalSong>, idx: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false) {
        if (list.isEmpty()) return
        if (shuffle && !store.value.shuffle) store.update { it.copy(shuffle = true) }
        source = contextOf(sourceKey, sourceTitle ?: "", list.firstOrNull()?.art, list.size)
        newList()
        original.clear(); original.addAll(list)
        queue.clear(); queue.addAll(list)
        index = idx.coerceIn(0, list.size - 1)
        if (shuffle && !playable(queue[index])) following(true).let { if (it >= 0) index = it }
        if (store.value.shuffle) shuffleRest()
        start(0)
    }

    /**
     * A song's radio from YouTube Music (user 12-12 "곡에서 라디오 시작"): [seed] plays, its radio's songs follow, page by
     * page as they run out, under [name] ("<song> 라디오").
     */
    fun playRadio(seed: LocalSong, name: String) {
        val id = seed.ytm ?: return
        val cur = queue.getOrNull(index)
        if (!owns || cur?.ytm != id || voice == null) { play(listOf(seed), 0, RADIO_PREFIX + id, name); return }
        // (the song playing: it plays on, the radio takes the place of what came after it)
        source = contextOf(RADIO_PREFIX + id, name, cur.art, 0)
        newList()
        dropNext()
        queue.clear(); queue.add(cur)
        original.clear(); original.add(cur)
        index = 0
        store.update { it.copy(context = contextNow(), upNext = upNext()) }
        saveState(true)
        maybeExtend()
    }

    /**
     * [song] goes right after the playing one (a YouTube Music row's "다음에 재생", user 12-13 "유튭뮤 검색 결과에도 삼점메뉴
     * 넣기"). False, and nothing changed, when this player is not the one playing: Spotify's queue takes no such song.
     */
    fun playNext(song: LocalSong): Boolean {
        val cur = queue.getOrNull(index) ?: return false
        if (!owns) return false
        dropNext()
        queue.add(index + 1, song)
        original.add((original.indexOf(cur) + 1).let { if (it <= 0) original.size else it }, song)
        store.update { it.copy(upNext = upNext()) }
        saveState(true)
        queueChanged()
        return true
    }

    /** Where a list plays from, by its key: an album, an artist, a song's radio, or nothing named. */
    private fun contextOf(key: String?, title: String, art: String?, count: Int): PlayContext = when {
        key == null -> PlayContext(ContextKind.NONE, title, count = count)
        key.startsWith(RADIO_PREFIX) -> PlayContext(ContextKind.PLAYLIST, title, art?.ifEmpty { null }, key)
        // (an album of this device, or a YouTube Music page's album / playlist / artist: [placeKind])
        else -> PlayContext(placeKind(key), title, art?.ifEmpty { null }, key, count)
    }

    private fun newList() {
        listGen++
        autoIds.clear()
        radioCont = null
        radioAsking = false
        playOnRadio = false
    }

    private val isRadio: Boolean get() = source.uri?.startsWith(RADIO_PREFIX) == true

    /** Where the playing song plays from: an autoplay song "다음 자동 재생", else the list's own place. */
    private fun contextNow(): PlayContext {
        val y = queue.getOrNull(index)?.ytm
        return if (y != null && y in autoIds) PlayContext(ContextKind.AUTOPLAY, source.name) else source
    }

    /**
     * YouTube Music up-next: once the list's last YouTube Music song plays (with autoplay on, the queue's ∞, and no
     * repeat), or a song's radio comes near its end, the next songs are asked for and added after it, so the queue shows
     * them before they play. Not for a shared playlist's songs (its own queue goes on) or a phone's file.
     */
    private fun maybeExtend() {
        val r = radio ?: return
        val cur = queue.getOrNull(index) ?: return
        if (cur.ytm == null || radioAsking || foreign()) return
        if (queue.size - 1 - index > (if (isRadio) RADIO_AHEAD else 0)) return
        if (!isRadio && (!prefs.getBoolean(PREF_AUTOPLAY, true) || wantedRepeat != RepeatMode.OFF)) return
        radioAsking = true
        val gen = listGen
        val seed = queue.last()
        r(seed, radioCont) { songs, cont ->
            if (gen != listGen) return@r
            radioAsking = false
            radioCont = cont?.ifEmpty { null }
            val have = queue.mapNotNullTo(HashSet()) { it.ytm }
            val add = songs.filter { s -> s.ytm != null && have.add(s.ytm) }.take(RADIO_TAKE)
            val wait = playOnRadio
            playOnRadio = false
            if (add.isEmpty()) return@r
            if (!isRadio) add.forEach { s -> s.ytm?.let(autoIds::add) }
            val end = queue.size
            queue.addAll(add)
            original.addAll(add)
            if (wait && owns && index == end - 1) { index = end; start(0); return@r }
            if (owns) {
                store.update { it.copy(upNext = upNext()) }
                saveState(true)
                queueChanged()
            }
        }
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
            queueChanged()
        }
        store.update { it.copy(shuffle = on, upNext = if (owns) upNext() else it.upNext) }
        saveState(true)
    }

    fun cycleRepeat(): RepeatMode {
        val next = when (store.value.repeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }
        prefs.edit().putString("repeat", SpotifyMapping.repeatName(next)).apply()
        store.update { it.copy(repeat = next) }
        if (owns) queueChanged()
        return next
    }

    private fun start(seekTo: Long, play: Boolean = true) {
        val t = queue[index]
        if (play) onTakeOver()
        release()
        val v = open(t)
        if (v == null) { announce(t, seekTo, playing = false); onFailed(); return }
        voice = v
        unready = v
        pendingSeekMs = -1L
        mixK = 1f
        apply()
        // (named first: what the file answers, at once or later, is then the last word on whether it plays)
        announce(t, seekTo, playing = play)
        val gen = ++generation
        var ready = false
        v.prepare(seekTo, play,
            prepared = {
                if (unready === v) unready = null
                if (voice === v) {
                    ready = true
                    // (2.10.3: a seek asked while the stream was still opening, e.g. a song handed over from another Siren)
                    val at = pendingSeekMs
                    pendingSeekMs = -1L
                    if (at >= 0) runCatching { v.seekTo(at) }
                    if (play && focus.request()) {
                        // (a song started from a pause fades in like a resume does)
                        if (sound.fadePause() && seekTo > 0) rampIn(v)
                        v.start()
                    }
                    sync()
                    watch(gen, v, -1L, 0)
                    prepareNext()
                }
            },
            completed = { ended(v) },
            failed = { failedVoice(v, ready) })
    }

    private var generation = 0
    /**
     * 2.10.3 (user 12-14 "넘어갈때마다 … 처음부터 재생됨"): the voice [start] opened, until it is prepared; a seek meanwhile
     * ([pendingSeekMs]) is made once it is (the voice itself drops a seek before then: a YouTube Music stream takes seconds).
     */
    private var unready: Voice? = null
    private var pendingSeekMs = -1L
    private var failedInRow = 0
    /** The YouTube Music song opened again after its stream broke (once a song). */
    private var streamRetry: String? = null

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

    /**
     * A voice's file ended: the playing one goes on; the one fading out under a crossfade is let go. A YouTube Music
     * stream that says it ended well before its end (user 12-12 recording: dragged to 45 %, it showed 0:00 and the next
     * song came) broke instead: it is handled as a break, never as the end of the song.
     */
    private fun ended(v: Voice) {
        if (voice === v) {
            if (queue.getOrNull(index)?.streamed == true && endedEarly(v)) { failedVoice(v, true); return }
            onComplete()
        } else if (fading === v) endFade()
    }

    /** True when [v] stopped more than [EARLY_END_MS] before its own length (the song's when it doesn't say one). */
    private fun endedEarly(v: Voice): Boolean {
        val len = runCatching { v.duration }.getOrDefault(0L).takeIf { it > 0 } ?: (store.value.track?.durationMs ?: 0L)
        return len > 0 && store.value.playback.positionAt(clock()) < len - EARLY_END_MS
    }

    private fun failedVoice(v: Voice, ready: Boolean) {
        when {
            voice === v -> {
                // (a YouTube Music stream that breaks mid-song, the network gone longer than its retries or its address
                // refused: opened once more at its place, a fresh address asked; a second break goes on as a file's)
                val cur = queue.getOrNull(index)
                // (a music server's song, plan 6: the same, its connection made again by its file system)
                val stream = cur?.ytm ?: cur?.net
                if (ready && stream != null && streamRetry != stream) {
                    streamRetry = stream
                    val at = store.value.playback.positionAt(clock())
                    val wasPlaying = store.value.playback.playing
                    cur?.ytm?.let { com.oneuibook.siren.next.ytm.YtmStream.forget(it) }
                    start(at, play = wasPlaying)
                    return
                }
                // (user 12-12 "스크롤 만지니 다음곡..?": a stream that breaks again at its place is held there, paused,
                // never skipped: ▶ opens it there once more)
                if (stream != null && (ready || streamRetry == stream)) {
                    val at = store.value.playback.positionAt(clock())
                    release()
                    holdAt(at)
                    onStreamHeld()
                    return
                }
                // (a music server found gone while its song was opened: said, and the queue goes on with a song that can play)
                val away = cur?.net != null && !playable(cur)
                if (away) onUnreachable() else onFailed()
                // (0.0.9 QA: a file that breaks while it plays left the player "playing" at its end; MediaPlayer
                // sends no completion after an error. It goes on to the next song, unless songs keep failing.)
                val wasPlaying = store.value.playback.playing
                release()
                if ((ready || away) && wasPlaying && ++failedInRow < FAIL_MAX) onComplete() else stopHere()
            }
            fading === v -> endFade()
            nextVoice === v -> dropNext()
        }
    }

    /** [t] is the playing song now: the store, with the songs after it. */
    private fun announce(t: LocalSong, at: Long, playing: Boolean) {
        val track = t.track()
        val now = clock()
        if (store.value.track?.id != track.id) streamRetry = null
        active = true
        store.update { st ->
            val changed = st.track?.id != track.id
            (if (changed) st.withTrack(track, st.palette, upNext()) else st.copy(track = track, upNext = upNext())).copy(
                playback = Playback(playing = playing, positionMs = at, reportedAtMs = now, durationMs = track.durationMs, seekMark = st.playback.seekMark),
                repeat = wantedRepeat, context = contextNow(), output = OutputDevice.THIS_PHONE,
                fileQuality = if (changed) null else st.fileQuality,
            )
        }
        quality(t) { q -> store.update { st -> if (st.track?.id == track.id) st.copy(fileQuality = q) else st } }
        // ReplayGain: the song's tags are read once, its level follows as soon as they are; the next song's ahead
        sound.prefetch(t.uri) { apply() }
        nextIndex().takeIf { it >= 0 }?.let { sound.prefetch(queue[it].uri, null) }
        if (playing) { tellAhead(); ensureTicker() }
        saveState(true)
        maybeExtend()
    }

    private fun onComplete() {
        // sleep timer set to "end of this song": stop here, nothing of the next song plays
        if (endOfSong()) { dropNext(); stopHere(); return }
        // gapless: the next song is already playing
        if (adoptNext()) return
        dropNext()
        // (a shared playlist takes the end of its song, after the gapless hand-over as in old LocalMusic.onComplete)
        if (ended()) return
        when {
            wantedRepeat == RepeatMode.ONE -> start(0)
            following(wantedRepeat == RepeatMode.ALL) >= 0 -> { index = following(true); start(0) }
            // (songs are left, none of them can be played now)
            wantedRepeat == RepeatMode.ALL -> stopHere()
            // (YouTube Music: its up-next, asked when this last song started; still on its way: it plays when it comes)
            queue.getOrNull(index)?.ytm != null && radio != null && !foreign() && (isRadio || prefs.getBoolean(PREF_AUTOPLAY, true)) -> {
                stopHere()
                playOnRadio = true
                maybeExtend()
            }
            // (the phone's library follows the phone's songs only, not a YouTube Music list)
            queue.getOrNull(index)?.ytm == null && prefs.getBoolean(PREF_AUTOPLAY, true) && library.songs.size > 1 -> {
                // autoplay: keep going with the rest of the library instead of stopping
                val rest = ArrayList(library.songs.filter { !it.twin && playable(it) })
                if (rest.isEmpty()) { stopHere(); return }
                rest.shuffle(random())
                index = queue.size
                queue.addAll(rest)
                start(0)
            }
            else -> stopHere()
        }
    }

    /** Paused at [at] with no voice: ▶ opens the song there again (a YouTube Music stream that broke twice). */
    private fun holdAt(at: Long) {
        generation++
        val now = clock()
        streamRetry = null
        store.update { if (owns) it.copy(playback = it.playback.copy(playing = false, positionMs = at, reportedAtMs = now)) else it }
        saveState(false)
    }

    private fun stopHere() {
        generation++
        val now = clock()
        store.update { if (owns) it.copy(playback = it.playback.copy(playing = false, positionMs = 0, reportedAtMs = now)) else it }
        saveState(false)
    }

    /** Pauses the on-device song at once (headphones removed, a call came in). */
    fun pauseNow() {
        abortCrossfade()
        endFade()
        pausing = false
        runCatching { voice?.takeIf { it.playing }?.pause() }
        if (mixK < 1f) { mixK = 1f; apply() }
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
            else st.copy(playback = st.playback.copy(playing = runCatching { v.playing }.getOrDefault(false) && !pausing,
                positionMs = runCatching { v.position }.getOrDefault(st.playback.positionMs), reportedAtMs = now))
        }
        // (a YouTube Music row may not say its length: the stream's own, once the player knows it)
        val t = store.value.track
        if (v != null && t != null && t.durationMs <= 0L) {
            val d = runCatching { v.duration }.getOrDefault(0L)
            if (d > 0L) store.update { st -> st.track?.takeIf { it.id == t.id }?.let { tr -> st.copy(track = tr.copy(durationMs = d), playback = st.playback.copy(durationMs = d)) } ?: st }
        }
        if (!store.value.playback.playing || now - lastSave > 3000) saveState(false)
    }

    fun toggle() {
        playOnRadio = false
        // (2.5.2 B-5: a pause while the incoming song is still opening pauses the song that is sounding)
        if (store.value.playback.playing) abortCrossfade()
        val v = voice
        if (v == null && queue.getOrNull(index)?.let(playable) == false) { onUnreachable(); return }
        if (v == null) { if (queue.isNotEmpty()) start(store.value.playback.positionAt(clock())); return }
        runCatching {
            if (v.playing && !pausing) {
                endFade()
                // soft pause: fades out, then pauses; it shows as paused at once
                if (sound.fadePause()) { rampOutAndPause(); sync(); return }
                v.pause()
            } else if (focus.request()) {
                val soft = pausing || sound.fadePause()
                pausing = false
                if (soft) rampIn(v)
                if (!v.playing) v.start()
                ensureTicker()
            }
        }
        sync()
    }

    fun next() {
        if (queue.isEmpty()) return
        playOnRadio = false
        val to = following(true)
        if (to < 0) { onUnreachable(); return }
        index = to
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
        val to = (1..queue.size).map { (index - it + queue.size) % queue.size }.firstOrNull { playable(queue[it]) } ?: run { onUnreachable(); return }
        index = to
        start(0)
    }

    fun seek(ms: Long) {
        endFade()
        if (voice != null && voice === unready) pendingSeekMs = ms
        runCatching { voice?.seekTo(ms) }
        val now = clock()
        store.update { if (owns) it.copy(playback = it.playback.copy(positionMs = ms, reportedAtMs = now).seeked()) else it }
        if (voice != null) sync()
    }

    /** The level of this player's sound, 0..1 (the sleep timer's fade). */
    fun setLevel(k: Float) {
        level = k.coerceIn(0f, 1f)
        apply()
    }

    /** Jumps to the [i]-th song of the songs after this one. */
    fun jumpUpNext(i: Int) {
        val to = index + 1 + i
        if (i < 0 || to >= queue.size) return
        if (!playable(queue[to])) { onUnreachable(); return }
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
        endFade()
        dropNext()
        noFadeFrom = null
        pausing = false
        runCatching { voice?.release() }
        voice = null
    }

    // ---- the sound: gains, fades, gapless, crossfade (old LocalMusic F1)

    /** The playing voice's volumes: the song's gains × the level × its fade (old applyChannelBalance). */
    fun apply() {
        val v = voice ?: return
        val g = sound.gains(queue.getOrNull(index)?.uri)
        val k = level * mixK
        runCatching { v.setVolume(g[0] * k, g[1] * k) }
    }

    /** A sound setting changed (balance, ReplayGain, its mode): the playing song at once, its tags read if needed. */
    fun soundChanged() {
        queue.getOrNull(index)?.let { sound.prefetch(it.uri) { apply() } }
        apply()
    }

    /**
     * The song that follows the playing one by itself, or -1 when there is none to start early: repeat-one restarts
     * the song, the sleep timer stops after this one, and the library autoplay at the end is picked when the queue
     * runs out (old nextIndex).
     */
    fun nextIndex(): Int = when {
        queue.isEmpty() || holdsNext() -> -1
        wantedRepeat == RepeatMode.ONE -> -1
        else -> following(wantedRepeat == RepeatMode.ALL)
    }

    /** Gapless: once a song plays, the next one is opened and handed over to start the moment this one ends. */
    private fun prepareNext() {
        dropNext()
        val cur = voice ?: return
        if (!sound.gapless() || sound.crossfadeMs() > 0) return
        val ni = nextIndex()
        if (ni < 0 || ni == index) return
        val n = open(queue[ni]) ?: return
        nextVoice = n
        nextIdx = ni
        val g = sound.gains(queue[ni].uri)
        runCatching { n.setVolume(g[0] * level, g[1] * level) }
        n.prepare(0, false,
            prepared = {
                if (nextVoice === n && voice === cur) {
                    if (runCatching { cur.follow(n) }.getOrDefault(false)) nextSet = true else dropNext()
                }
            },
            completed = { ended(n) },
            // (handed over only once prepared: if it breaks after taking over, it was playing)
            failed = { failedVoice(n, true) })
    }

    /** Forgets the prepared next song (the queue, the order or the repeat changed). */
    private fun dropNext() {
        val n = nextVoice ?: return
        if (nextSet) runCatching { voice?.follow(null) }
        nextVoice = null
        nextIdx = -1
        nextSet = false
        runCatching { n.release() }
    }

    /** The queue or the repeat mode changed: the song prepared to follow may be the wrong one now. */
    fun queueChanged() {
        if (voice == null) return
        prepareNext()
        tellAhead()
    }

    /** The playing song ended and the prepared one already took over (gapless): make it the playing one. */
    private fun adoptNext(): Boolean {
        val n = nextVoice
        if (n == null || !nextSet || nextIdx !in queue.indices || nextIdx != nextIndex()) return false
        val old = voice
        voice = n
        index = nextIdx
        nextVoice = null
        nextIdx = -1
        nextSet = false
        mixK = 1f
        runCatching { old?.release() }
        // (the end-of-song watch hands over a song that never sent its completion: the next one is not sounding yet)
        if (!runCatching { n.playing }.getOrDefault(true)) runCatching { n.start() }
        announce(queue[index], 0, playing = true)
        apply()
        sync()
        watch(++generation, n, -1L, 0)
        prepareNext()
        return true
    }

    /** The crossfade's tick, a few times a second while an on-device song plays (old FadeTicker). */
    private fun ensureTicker() {
        if (ticking) return
        ticking = true
        later(TICK_MS) { tick() }
    }

    private fun tick() {
        // (the store says playing from the moment a song is asked for, before its file answers)
        if (!owns || voice == null || !store.value.playback.playing) { ticking = false; return }
        crossfadeTick()
        later(TICK_MS) { tick() }
    }

    /** Crossfade: near the end of the playing song, the next one starts (old crossfadeTick). */
    fun crossfadeTick() {
        val v = voice ?: return
        if (fading != null || pausing || !owns || v === noFadeFrom) return
        val xf = sound.crossfadeMs()
        if (xf <= 0) return
        runCatching {
            if (!v.playing) return
            val dur = v.duration
            val pos = v.position
            // (short songs: at most a third of the song fades)
            val len = minOf(xf.toLong(), dur / 3)
            if (dur <= 0 || len < 1000 || dur - pos > len) return
            val ni = nextIndex()
            if (ni < 0 || ni == index) return
            beginCrossfade(ni, maxOf(500L, dur - pos).toInt())
        }
    }

    private fun beginCrossfade(ni: Int, len: Int) {
        val t = queue[ni]
        // (2.5.2 B-5: a next song that can't be opened is not tried again every tick; this song ends the normal way)
        val n = open(t) ?: run { noFadeFrom = voice; return }
        dropNext()
        val old = voice ?: return
        xfFrom = queue.getOrNull(index)
        xfReady = false
        fading = old
        fadingUri = queue.getOrNull(index)?.uri
        fadingBase = mixK
        voice = n
        index = ni
        mixK = 0f
        apply()
        fadeStart = clock()
        fadeLen = len
        val gen = ++fadeGen
        val watchGen = ++generation
        var ready = false
        announce(t, 0, playing = true)
        n.prepare(0, false,
            prepared = {
                if (voice === n) {
                    ready = true
                    xfReady = true
                    fadeStart = clock()
                    n.start()
                    sync()
                    watch(watchGen, n, -1L, 0)
                    fadeStep(gen)
                }
            },
            completed = { ended(n) },
            // (2.5.2 B-5: the incoming song failing before it sounds: back to the song that still plays)
            failed = { if (!ready && voice === n && fading != null && abortCrossfade()) onFailed() else failedVoice(n, ready) })
    }

    /**
     * 2.5.2 B-5: a crossfade whose incoming song has not started yet (it failed to open, or a pause came first) is undone:
     * the song that still sounds is the playing one again, at its own level and place, named again in the store (the
     * session and the lock screen follow it), and it ends the normal way. False when there is nothing to undo.
     */
    private fun abortCrossfade(): Boolean {
        val old = fading ?: return false
        if (xfReady) return false
        val from = xfFrom
        val back = if (from == null) -1 else queue.indexOf(from)
        val n = voice
        fadeGen++
        fading = null
        fadingUri = null
        xfFrom = null
        if (back < 0) {
            // (the queue changed under the fade and the old song is not in it any more: it stops, the new one stays)
            runCatching { old.release() }
            return false
        }
        voice = old
        index = back
        mixK = fadingBase
        noFadeFrom = old
        runCatching { n?.release() }
        val at = runCatching { old.position }.getOrDefault(0L)
        announce(queue[index], at, playing = runCatching { old.playing }.getOrDefault(false))
        apply()
        watch(++generation, old, -1L, 0)
        sync()
        return true
    }

    private fun fadeStep(gen: Int) {
        val f = fading ?: return
        if (gen != fadeGen) return
        val k = if (fadeLen <= 0) 1f else (clock() - fadeStart) / fadeLen.toFloat()
        // (2.5.2 B-5: equal power, sin / cos, so the sum of the two songs' power stays level through the middle)
        val inK = LocalSound.xfadeIn(k)
        mixK = inK
        apply()
        val g = sound.gains(fadingUri)
        val out = LocalSound.xfadeOut(k) * fadingBase * level
        runCatching { f.setVolume(g[0] * out, g[1] * out) }
        if (k >= 1f) { endFade(); return }
        later(FADE_STEP_MS) { fadeStep(gen) }
    }

    /** The old song is gone (faded out, ended, or the user moved on): released, the new one at full level. */
    private fun endFade() {
        fadeGen++
        val f = fading ?: return
        fading = null
        fadingUri = null
        xfFrom = null
        xfReady = false
        runCatching { f.release() }
        if (!pausing && mixK < 1f) { mixK = 1f; apply() }
    }

    /** Soft resume: the voice starts silent and comes up over [LocalSound.PAUSE_FADE_MS]. */
    private fun rampIn(v: Voice) {
        mixK = 0f
        apply()
        val t0 = clock()
        val gen = ++rampGen
        fun step() {
            if (v !== voice || pausing || gen != rampGen) return
            val k = (clock() - t0) / LocalSound.PAUSE_FADE_MS.toFloat()
            mixK = LocalSound.fadeCurve(k)
            apply()
            if (k < 1f) later(RAMP_STEP_MS) { step() }
        }
        step()
    }

    /** Soft pause: down over [LocalSound.PAUSE_FADE_MS], then paused (it counts as paused at once). */
    private fun rampOutAndPause() {
        val v = voice ?: return
        pausing = true
        val from = mixK
        val t0 = clock()
        val gen = ++rampGen
        fun step() {
            if (v !== voice || !pausing || gen != rampGen) return
            val k = (clock() - t0) / LocalSound.PAUSE_FADE_MS.toFloat()
            mixK = from * (1f - LocalSound.fadeCurve(k))
            apply()
            if (k < 1f) { later(RAMP_STEP_MS) { step() }; return }
            pausing = false
            runCatching { if (v.playing) v.pause() }
            mixK = 1f
            apply()
            sync()
        }
        step()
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
                // (YouTube Music songs have no file to find again: what the player shows of them is kept with the ids)
                .putString(LQ_YTM, ytmList(queue.drop(from).take(LQ_MAX) + (if (store.value.shuffle) original.take(LQ_MAX) else emptyList()), autoIds))
                .putBoolean(LQ_SHUFFLE, store.value.shuffle)
                .putString(LQ_SRC, source.uri).putString(LQ_SRC_TITLE, source.name)
        }
        e.apply()
    }

    /** After the library is read: nothing playing yet and the last thing played was on the device: it is back, paused. */
    fun restore() {
        if (store.value.track != null || store.value.playback.playing || queue.isNotEmpty()) return
        if (!prefs.getBoolean(LQ_ACTIVE, false)) return
        val byId = library.songs.filter { it.net == null }.associateBy { it.id }
        val net = library.songs.filter { it.net != null }.associateBy { it.net!! }
        val ytm = ytmOf(prefs.getString(LQ_YTM, null))
        val q = fromIds(prefs.getString(LQ_IDS, ""), byId, ytm, net)
        if (q.isEmpty()) return
        val i = prefs.getInt(LQ_INDEX, 0).coerceIn(0, q.size - 1)
        newList()
        queue.addAll(q)
        original.addAll(fromIds(prefs.getString(LQ_ORIG, ""), byId, ytm, net).ifEmpty { q })
        ytm.values.filter { it.second }.forEach { autoIds.add(it.first.ytm!!) }
        index = i
        val t = q[i]
        val pos = maxOf(0L, prefs.getLong(LQ_POS, 0L))
        val key = prefs.getString(LQ_SRC, null)
        val title = prefs.getString(LQ_SRC_TITLE, null) ?: ""
        source = contextOf(key, title, t.art, q.size)
        store.update { it.copy(shuffle = prefs.getBoolean(LQ_SHUFFLE, false)) }
        announce(t, if (t.durationMs > 0 && pos >= t.durationMs - 1000) 0 else pos, playing = false)
    }

    companion object {
        const val UP_NEXT_MAX = 50
        const val WATCH_MS = 1000L
        /** Within this of the song's length counts as its end. */
        const val END_SLACK_MS = 1500L
        /** A stream's end this long before its length is a break, not the end (YouTube Music). */
        const val EARLY_END_MS = 10_000L
        /** Looks at one place, still "playing", before the song counts as over. */
        const val STUCK_TICKS = 3
        /** Songs failing one after another: stop after this many. */
        const val FAIL_MAX = 3
        /** The crossfade's check (old FadeTicker), the crossfade's steps, the soft pause's steps. */
        const val TICK_MS = 250L
        const val FADE_STEP_MS = 40L
        const val RAMP_STEP_MS = 16L
        const val PREF_UNPLUG = "pause_on_unplug"
        const val PREF_RESUME = "resume_after_focus"
        const val LQ_IDS = "lq_ids"; const val LQ_ORIG = "lq_orig"; const val LQ_INDEX = "lq_index"; const val LQ_POS = "lq_pos"
        const val LQ_ACTIVE = "lq_active"; const val LQ_SRC = "lq_src"; const val LQ_SRC_TITLE = "lq_src_title"; const val LQ_SHUFFLE = "lq_shuffle"
        /** The kept queue's YouTube Music songs (their names, lengths and pictures), and which of them autoplay added. */
        const val LQ_YTM = "lq_ytm"
        /** The queue's ∞ (old pref "autoplay"): the phone's library after its files, YouTube Music's up-next after its songs. */
        const val PREF_AUTOPLAY = "autoplay"
        /** A song's radio's place key: this and the seed's video id. */
        const val RADIO_PREFIX = "ytmradio:"
        /** A radio asks for its next page this many songs before its end. */
        const val RADIO_AHEAD = 2
        /** Songs added from one up-next answer at most. */
        const val RADIO_TAKE = 25
        /** A YouTube Music song's token in the kept ids (MediaStore numbers stand alone). */
        private const val YTM_TOKEN = "y:"
        /** A music server song's token in the kept ids: this and its [LocalSong.net]. */
        private const val NET_TOKEN = "n:"
        /** At most this many songs of the queue are kept (around the playing one). */
        const val LQ_MAX = 2000

        // android.media.AudioManager.AUDIOFOCUS_*
        const val GAIN = 1
        const val LOSS = -1
        const val LOSS_TRANSIENT = -2

        /**
         * The ids of [l] from [from] on, at most [LQ_MAX], comma-separated: a file's MediaStore number, a YouTube Music
         * song's "y:" + its video id, a music server song's "n:" + its server and key.
         */
        fun idList(l: List<LocalSong>, from: Int): String = l.drop(maxOf(0, from)).take(LQ_MAX).joinToString(",") { s ->
            s.ytm?.let { YTM_TOKEN + it } ?: s.net?.let { NET_TOKEN + it } ?: s.id.toString()
        }

        /**
         * The songs of [ids] found in [byId] (files), [ytm] (YouTube Music songs) and [net] (music server songs, by
         * [LocalSong.net]), in order; the rest are left out.
         */
        fun fromIds(ids: String?, byId: Map<Long, LocalSong>, ytm: Map<String, Pair<LocalSong, Boolean>> = emptyMap(),
                    net: Map<String, LocalSong> = emptyMap()): List<LocalSong> =
            if (ids.isNullOrEmpty()) emptyList() else ids.split(",").mapNotNull { raw ->
                val t = raw.trim()
                when {
                    t.startsWith(YTM_TOKEN) -> ytm[t.removePrefix(YTM_TOKEN)]?.first
                    t.startsWith(NET_TOKEN) -> net[t.removePrefix(NET_TOKEN)]
                    else -> t.toLongOrNull()?.let(byId::get)
                }
            }

        /** The YouTube Music songs of [l], once each, as kept ([auto]: the video ids autoplay added). */
        fun ytmList(l: List<LocalSong>, auto: Set<String>): String {
            val a = org.json.JSONArray()
            val seen = HashSet<String>()
            for (s in l) {
                val v = s.ytm ?: continue
                if (!seen.add(v)) continue
                a.put(org.json.JSONObject().put("v", v).put("t", s.title).put("a", s.artist).put("al", s.album)
                    .put("d", s.durationMs).put("art", s.art).put("auto", v in auto))
            }
            return a.toString()
        }

        /** [ytmList]'s songs back, by video id, each with whether autoplay added it. */
        fun ytmOf(text: String?): Map<String, Pair<LocalSong, Boolean>> {
            val a = runCatching { org.json.JSONArray(text ?: return emptyMap()) }.getOrNull() ?: return emptyMap()
            val out = HashMap<String, Pair<LocalSong, Boolean>>()
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val v = o.optString("v", "")
                if (!com.oneuibook.siren.next.ytm.YtmStream.isVideoId(v)) continue
                out[v] = LocalSong.ofYtm(v, o.optString("t", ""), o.optString("a", ""), o.optString("al", ""), o.optLong("d", 0L), o.optString("art", "")) to o.optBoolean("auto", false)
            }
            return out
        }

        /** The decision for a focus change, apart from doing it. "pause", "resume" or null. */
        fun focusAction(change: Int, playing: Boolean, pausedByFocus: Boolean, resumeOn: Boolean): String? = when (change) {
            LOSS, LOSS_TRANSIENT -> if (playing) "pause" else null
            GAIN -> if (pausedByFocus && resumeOn && !playing) "resume" else null
            else -> null
        }
    }
}
