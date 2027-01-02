package com.oneuibook.siren.next.local

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.core.ffi.Focus as FocusChange
import com.oneuibook.siren.next.core.ffi.Curve
import com.oneuibook.siren.next.core.ffi.Look
import com.oneuibook.siren.next.core.ffi.PlayBrain
import com.oneuibook.siren.next.core.ffi.PlayShell
import com.oneuibook.siren.next.core.ffi.Setting
import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.spotify.SpotifyMapping
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.core
import com.oneuibook.siren.next.state.keep
import com.oneuibook.siren.next.ytm.YtmStream
import java.util.Random

/**
 * One song being played (in the app [SongVoice], the core's engine; a made-up one in tests). The callbacks come on the main
 * thread.
 */
interface Voice {
    /** Plays once the file is ready ([prepared] is told), from [seekTo] ms; [play] false: stays paused there. */
    fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit)
    fun start()
    fun pause()
    fun seekTo(ms: Long)
    /** The levels of its two channels, 1 being the song's own (balance, ReplayGain and the sleep timer multiplied). */
    fun setVolume(left: Float, right: Float)
    /**
     * Its own level over [setVolume], 1 at first: from [from] (null: from where it is) to [to] in [ms] (0: at once), and it
     * stays there.
     */
    fun fade(curve: FadeCurve, from: Float?, to: Float, ms: Int)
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

/** What the on-device player asks of the wired lossless mode (output/WiredLossless.kt on a phone; a PC has none). */
interface WiredRules {
    /** The output runs in this mode: crossfade, fades, ReplayGain, balance and the sleep timer's level leave the songs alone. */
    val acting: Boolean get() = false
    /** The switch is on and the phone's music goes to a USB device: the next song of the user's own may want it. */
    val near: Boolean get() = false
    /** A plug pulled out pauses, whatever the setting says: also just after the mode ended, which the pull itself does. */
    val pausesUnplugged: Boolean get() = false
}

/**
 * The on-device player (old LocalMusic's playback half): the core has its queue and decides (siren-play's phone.rs); this
 * is the phone it plays on: the voices, the settings, the library, the audio focus. Main thread only.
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
    /** Runs a block after some ms on the main thread (the end-of-song watch, the ends of fades and the crossfade's tick). */
    private val later: (Long, () -> Unit) -> Unit = { _, _ -> },
    /** A small settings file for what is kept every few seconds of a song ([PlaceKept]). */
    place: SharedPreferences = prefs,
) {
    private val kept = PlaceKept(prefs, place)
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
    /** A song that isn't [playable] was asked for itself, or the queue ends or goes past one of another device's (the app says so); null: which is not known. */
    var onUnreachable: (LocalSong?) -> Unit = {}
    /**
     * The song playing and the one after it (null: none), as soon as they are known, and the [LocalSong.net] of those further
     * on: the play cache takes them.
     */
    var onAhead: (now: LocalSong, next: LocalSong?, later: List<String>) -> Unit = { _, _, _ -> }
    /** The playing song's picture changed: the art is to be made again for it (the app sets it). */
    var onArtChanged: (com.oneuibook.siren.next.state.Track) -> Unit = {}

    /** Wired lossless: while the songs go out untouched, what changes their sound is off, whatever its setting says (the app sets it). */
    internal var wired: WiredRules = object : WiredRules {}

    /** What plays and comes next, for every source ([com.oneuibook.siren.next.playback.PlayRouter] joins Spotify's player to it). */
    internal val brain = PlayBrain(Phone(), store.core)

    /** Paused by a short focus loss (a call): play again when the focus comes back. */
    val resumeOnGain: Boolean get() = brain.phoneResumesOnGain()

    /** The on-device player has the player (set when it starts or is brought back, gone when Spotify takes over). */
    val active: Boolean get() = brain.phoneActive()

    /** The song the player shows is the on-device player's (a song file, or a YouTube Music song from its stream). */
    val owns: Boolean get() = brain.phoneOwns()

    val wantedRepeat: RepeatMode get() = SpotifyMapping.repeatOf(prefs.getString("repeat", "off"))

    /** The mode the player shows. */
    internal val shownRepeat: RepeatMode get() = store.value.repeat

    fun fullQueue(): List<LocalSong> = brain.phoneQueue().songs.map(LocalSong::of)

    /**
     * [list] from its [idx]-th song; [sourceKey] / [sourceTitle]: the album or artist it is played from; [shuffle]: with
     * shuffle switched on (a list page's shuffle button, old LocalListPage: shuffle on and a random first song).
     */
    fun play(list: List<LocalSong>, idx: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false) =
        brain.phonePlay(list.map { it.core() }, idx, sourceKey, sourceTitle ?: "", shuffle)

    /**
     * A song's radio from YouTube Music (user 12-12 "곡에서 라디오 시작"): [seed] plays, its radio's songs follow, page by
     * page as they run out, under [name] ("<song> 라디오").
     */
    fun playRadio(seed: LocalSong, name: String) = brain.phonePlayRadio(seed.core(), name)

    /**
     * [song] goes right after the playing one (a YouTube Music row's "다음에 재생", user 12-13 "유튭뮤 검색 결과에도 삼점메뉴
     * 넣기"). False, and nothing changed, when this player is not the one playing: Spotify's queue takes no such song.
     */
    fun playNext(song: LocalSong): Boolean = owns.also { if (it) brain.phonePlayNext(song.core()) }

    fun toggleShuffle() = brain.phoneToggleShuffle()

    /** Off → all → one; the mode it is now. */
    fun cycleRepeat(): RepeatMode = PlayRouter.nextRepeat(store.value.repeat).also { brain.phoneCycleRepeat() }

    /** Pauses the on-device song at once (headphones removed, a call came in). */
    fun pauseNow() = brain.phonePauseNow()

    /** Hand-off to Spotify: the device player stops completely and gives up the audio focus. */
    fun stopForOther() = brain.phoneStopForOther()

    /** Copies the player's state into the store (only while an on-device song is the current one). */
    fun sync() = brain.phoneSync()

    fun toggle() = brain.phoneToggle()
    fun next() = brain.phoneNext()
    fun previous() = brain.phonePrevious()

    /** The song before, wherever this one is playing (a swipe on the cover). */
    fun prevTrack() = brain.phonePreviousTrack()

    fun seek(ms: Long) = brain.phoneSeek(ms)

    /** The level of this player's sound, 0..1 (the sleep timer's fade). */
    fun setLevel(k: Float) = brain.phoneLevel(k)

    /** Jumps to the [i]-th song of the songs after this one. */
    fun jumpUpNext(i: Int) = brain.phoneJump(i)

    /** An album's picture changed (the user's own cover): the queue's songs of it and the playing one take it. Main thread. */
    fun artChanged(albumKey: String, art: String) = brain.phoneArtChanged(albumKey, art)

    /** The song a swipe to [dir] brings (old Player.neighbor: the queue wraps). */
    fun neighbor(dir: Int): LocalSong? = brain.phoneNeighbor(dir)?.let(LocalSong::of)

    /** A sound setting changed (balance, ReplayGain, its mode): the playing song at once, its tags read if needed. */
    fun soundChanged() = brain.phoneSoundChanged()

    /** The queue or the repeat mode changed: the song prepared to follow may be the wrong one now. */
    fun queueChanged() = brain.phoneQueueChanged()

    /** A focus change (android.media.AudioManager's values). */
    fun onFocusChange(change: Int) = brain.phoneFocus(when (change) {
        GAIN -> FocusChange.GAIN
        LOSS -> FocusChange.LOSS
        LOSS_TRANSIENT -> FocusChange.LOSS_TRANSIENT
        else -> FocusChange.OTHER
    })

    /** Headphones unplugged or a Bluetooth headset gone: pause, so the song doesn't come out of the speaker. */
    fun onNoisy() = brain.phoneUnplugged()

    /** Keeps the on-device queue and where it is, so the next start of the app picks up there (paused). */
    fun saveState(full: Boolean) = brain.phoneSave(full)

    /** After the library is read: nothing playing yet and the last thing played was on the device: it is back, paused. */
    fun restore() = brain.phoneRestore()

    /** What the core asks of this phone. A player that is gone or broken answers as one that stands still. */
    private inner class Phone : PlayShell {
        private val voices = HashMap<ULong, Voice>()
        /** The YouTube Music songs' last [level]: how loud one is comes with its address, after the voice was given its level. */
        private val told = HashMap<ULong, Pair<String, Float>>()
        private fun on(voice: ULong, what: (Voice) -> Unit) { voices[voice]?.let { v -> runCatching { what(v) } } }

        override fun clock() = this@LocalPlayback.clock()
        override fun later(ms: Long, token: ULong) = this@LocalPlayback.later(ms) { brain.due(token) }
        override fun draws(n: UInt): List<UInt> = random().let { r -> (n.toInt() downTo 2).map { r.nextInt(it).toUInt() } }

        override fun text(name: String): String? = prefs.getString(name, null)
        override fun flag(name: String, or: Boolean) = when {
            name == LocalSound.PREF_FADE_PAUSE && wired.acting -> false
            name == PREF_UNPLUG && wired.pausesUnplugged -> true
            else -> prefs.getBoolean(name, or)
        }
        override fun number(name: String, or: Int) = if (name == LocalSound.PREF_XFADE && alone()) 0 else prefs.getInt(name, or)
        /** No two songs at once: the one that sounds, or the one after it, goes out by itself. */
        private fun alone() = wired.acting || (wired.near && store.value.upNext.firstOrNull()?.id?.source == Source.LOCAL)
        override fun long(name: String, or: Long) = if (name == PlaceKept.POS) kept.pos(or) else prefs.getLong(name, or)
        override fun keep(settings: List<Setting>) = kept.keep(settings)

        override fun open(voice: ULong, song: PhoneSong): Boolean {
            voices[voice] = open(LocalSong.of(song)) ?: return false
            return true
        }
        override fun prepare(voice: ULong, seekTo: Long, play: Boolean) {
            voices[voice]?.prepare(seekTo, play, { told[voice]?.let { (uri, k) -> level(voice, uri, k) }; brain.prepared(voice) }, { brain.completed(voice) }, { brain.failed(voice) })
        }
        override fun start(voice: ULong) = on(voice) { it.start() }
        override fun pause(voice: ULong) = on(voice) { it.pause() }
        override fun seek(voice: ULong, ms: Long) = on(voice) { it.seekTo(ms) }
        override fun level(voice: ULong, uri: String, level: Float) = on(voice) { v ->
            if (uri.startsWith(YTM)) told[voice] = uri to level
            if (wired.acting && !uri.startsWith(YTM)) v.setVolume(1f, 1f)
            else sound.gains(uri).let { v.setVolume(it[0] * level, it[1] * level) }
        }
        override fun fade(voice: ULong, curve: Curve, from: Float?, to: Float, ms: Int) = on(voice) { it.fade(when (curve) {
            Curve.SMOOTH -> FadeCurve.SMOOTH
            Curve.CROSS_IN -> FadeCurve.CROSS_IN
            Curve.CROSS_OUT -> FadeCurve.CROSS_OUT
        }, from, to, ms) }
        override fun follow(voice: ULong, next: ULong?): Boolean =
            runCatching { voices[voice]?.follow(next?.let { voices[it] ?: return false }) }.getOrNull() ?: false
        override fun release(voice: ULong) { told.remove(voice); voices.remove(voice)?.let { v -> runCatching { v.release() } } }
        override fun look(voice: ULong): Look = voices[voice].let { v ->
            Look(runCatching { v?.playing }.getOrNull() ?: false, runCatching { v?.position }.getOrNull() ?: 0L, runCatching { v?.duration }.getOrNull() ?: 0L)
        }
        override fun requestFocus() = focus.request()
        override fun abandonFocus() = focus.abandon()
        override fun readGains(uri: String, now: Boolean) = sound.prefetch(uri, if (now) ({ brain.apply() }) else null)
        override fun readQuality(song: PhoneSong) {
            val s = LocalSong.of(song)
            quality(s) { q -> brain.quality(s.trackId.value, q?.core()) }
        }
        override fun forgetStream(videoId: String) { YtmStream.forget(videoId) }

        override fun playable(song: PhoneSong) = playable(LocalSong.of(song))
        override fun librarySize() = library.songs.size.toUInt()
        override fun library(): List<PhoneSong> = library.songs.filter { !it.twin && playable(it) }.map { it.core() }
        override fun find(files: List<Long>, net: List<String>): List<PhoneSong> {
            val (ids, keys) = files.toHashSet() to net.toHashSet()
            // (another device's songs are in no list of this one's)
            return (library.songs.filter { s -> s.net?.let { it in keys } ?: (s.id in ids) } + keys.mapNotNull { library.lent("local:net.$it") }).map { it.core() }
        }
        override fun hasRadio() = radio != null
        override fun askRadio(seed: PhoneSong, cont: String?, ticket: ULong) {
            radio?.invoke(LocalSong.of(seed), cont) { songs, page -> brain.radio(ticket, songs.map { it.core() }, page) }
        }

        override fun takeOver() = onTakeOver()
        override fun sayFailed() = onFailed()
        override fun sayHeld() = onStreamHeld()
        override fun sayUnreachable(song: PhoneSong?) = onUnreachable(song?.let(LocalSong::of))
        override fun ahead(now: PhoneSong, next: PhoneSong?, later: List<String>) = onAhead(LocalSong.of(now), next?.let(LocalSong::of), later)
        override fun artChanged(song: PhoneSong) = onArtChanged(LocalSong.of(song).track())
        override fun holdsNext() = this@LocalPlayback.holdsNext()
        override fun foreign() = this@LocalPlayback.foreign()
        override fun endOfSong() = this@LocalPlayback.endOfSong()
        override fun ended() = this@LocalPlayback.ended()
    }

    companion object {
        const val PREF_UNPLUG = "pause_on_unplug"
        const val PREF_RESUME = "resume_after_focus"
        /** The queue's ∞ (old pref "autoplay"): the phone's library after its files, YouTube Music's up-next after its songs. */
        const val PREF_AUTOPLAY = "autoplay"

        private const val YTM = LocalSound.YTM

        // android.media.AudioManager.AUDIOFOCUS_*
        const val GAIN = 1
        const val LOSS = -1
        const val LOSS_TRANSIENT = -2
    }
}
