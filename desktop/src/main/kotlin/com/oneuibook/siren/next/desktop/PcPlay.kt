package com.oneuibook.siren.next.desktop

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyMapping
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmParse
import java.util.concurrent.Executor
import kotlin.math.abs

/**
 * The one way to the PC's two players for the screens (the phone's PlayRouter): Siren's own for the user's files and YouTube
 * Music's songs ([files]), and Spotify's web player ([spotify]). One of them plays at a time; what it does is written into
 * [store]. A stand-in until stage RC4, as [PcPlayer] is. On the window's thread.
 */
class PcPlay(
    private val store: PlayerStore, private val files: PcPlayer, private val spotify: SpotifyPc, private val library: PcLibrary, private val io: Executor,
    /** Asks the disk or the network. */
    private val quality: (LocalSong) -> Quality?,
    /** The Spotify player's own next songs. */
    private val ahead: (TrackId, List<Track>) -> Unit,
    /** It did not play: "file", "output" or what [SpotifyPc.onError] says, and why. */
    private val failed: (where: String, why: String) -> Unit,
    /** More songs YouTube Music would play after [seed], or after those [page] came with (null: none), and the next page's name; asks the network. */
    private val radio: (seed: LocalSong, page: String?) -> Pair<List<LocalSong>, String?>? = { _, _ -> null },
    /** The queue's ∞ is on. */
    private val autoplay: () -> Boolean = { false },
) : PlayRouter {
    enum class Owner { NONE, FILES, SPOTIFY }

    var owner = Owner.NONE
        private set
    private val main = Handler(Looper.getMainLooper())
    private val clock = SystemClock::elapsedRealtime
    private var place = PlayContext(ContextKind.NONE)
    private var told: String? = null
    /** The user's seek in Spotify's song: what its player says of the place before it went there is not heard. */
    private var seekTo = 0L
    private var seekUntil = 0L

    init {
        files.changed = { main.post { showFile() } }
        spotify.onState = { s, asked -> main.post { showSpotify(s, asked) } }
        spotify.onGone = { main.post { if (owner == Owner.SPOTIFY) store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = it.playback.positionAt(clock()), reportedAtMs = clock())) } } }
        spotify.onError = { where, why -> main.post { failed(where, why) } }
        tick()
    }

    // ---- the user's files and YouTube Music's songs

    override fun playLocal(list: List<LocalSong>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {
        val songs = list.filter { it.ytm != null || library.file(it.trackId.value) != null }
        val at = songs.indexOf(list.getOrNull(index))
        if (at < 0) return failed("file", "")
        newList()
        place = when {
            sourceKey == null -> PlayContext(ContextKind.QUEUE, sourceTitle.orEmpty())
            sourceKey.startsWith(YTM) || sourceKey.startsWith(RADIO) -> PlayContext(placeKind(sourceKey), sourceTitle.orEmpty(), list.first().art.ifEmpty { null }, sourceKey, list.size)
            sourceKey.startsWith(LocalSong.ARTIST_PREFIX) -> PlayContext(ContextKind.ARTIST, sourceTitle.orEmpty(), list.first().art.ifEmpty { null }, sourceKey, list.size)
            else -> PlayContext(ContextKind.ALBUM, sourceTitle.orEmpty(), list.first().art.ifEmpty { null }, sourceKey, list.size)
        }
        take(Owner.FILES)
        // (a list asked for shuffled starts anywhere in it)
        files.play(songs, if (shuffle && index == 0) songs.indices.random() else at, shuffle || store.value.shuffle)
        files.repeat(store.value.repeat)
    }

    private fun placeKind(key: String): ContextKind = when (if (key.startsWith(YTM)) YtmParse.kindOf(key.removePrefix(YTM), "") else null) {
        YtmKind.ALBUM -> ContextKind.ALBUM
        YtmKind.ARTIST -> ContextKind.ARTIST
        else -> ContextKind.PLAYLIST
    }

    // ---- what YouTube Music plays on with

    /** The songs the ∞ added: they play from nowhere the user picked. */
    private val added = HashSet<String>()
    private var page: String? = null
    private var asking = false
    private var lists = 0

    private fun newList() { lists++; added.clear(); page = null; asking = false }

    private val isRadio: Boolean get() = place.uri?.startsWith(RADIO) == true

    /** [seed] plays (or plays on), and its radio after it. */
    fun playRadio(seed: LocalSong, name: String) {
        val key = RADIO + (seed.ytm ?: return)
        if (owner != Owner.FILES || files.now.song?.ytm != seed.ytm) return playLocal(listOf(seed), 0, key, name)
        newList()
        place = PlayContext(ContextKind.PLAYLIST, name, seed.art.ifEmpty { null }, key)
        files.only()
    }

    /** False: this player is not the one playing. */
    fun playNext(song: LocalSong): Boolean = (owner == Owner.FILES && files.now.song != null).also { if (it) files.insert(song) }

    /** Near a radio's end, and at the end of a list of YouTube Music's songs with the ∞ on, the songs after it are asked for. */
    private fun extend(n: PcPlayer.Now) {
        val last = n.queue.lastOrNull()?.takeIf { it.ytm != null && n.song?.ytm != null } ?: return
        if (asking || n.queue.size - 1 - n.index > (if (isRadio) RADIO_AHEAD else 0)) return
        if (!isRadio && (!autoplay() || n.repeat != RepeatMode.OFF)) return
        asking = true
        val my = lists
        io.execute {
            val more = runCatching { radio(last, page) }.getOrNull()
            main.post {
                if (my != lists) return@post
                page = more?.second?.ifEmpty { null }
                val have = files.now.queue.mapNotNullTo(HashSet()) { it.ytm }
                val songs = more?.first.orEmpty().filter { s -> s.ytm != null && have.add(s.ytm) }.take(RADIO_TAKE)
                // (none came: not asked again and again while this song plays)
                if (songs.isEmpty()) return@post
                asking = false
                if (!isRadio) songs.mapTo(added) { it.trackId.value }
                files.add(songs)
            }
        }
    }

    private fun take(o: Owner) {
        if (owner != o) {
            if (owner == Owner.FILES) files.pause()
            if (owner == Owner.SPOTIFY) spotify.pause()
        }
        owner = o
        sound()
    }

    /** (the library may have learnt a file's cover since the song was queued) */
    private fun track(s: LocalSong): Track = (library.song(s.trackId.value) ?: s).track()

    /** The file's player is the one heard, and something in it changed. */
    private fun showFile() {
        if (owner != Owner.FILES) return
        val n = files.now
        val song = n.song ?: return
        val now = clock()
        val at = files.positionMs()
        val order = n.queue.drop(n.index + 1) + if (n.repeat == RepeatMode.ALL) n.queue.take(n.index) else emptyList()
        val id = song.trackId
        val fresh = store.value.track?.id != id
        val next = order.take(AHEAD).map(::track)
        val from = if (id.value in added) PlayContext(ContextKind.AUTOPLAY, place.name) else place
        store.update { s ->
            val t = s.track?.takeIf { it.id == id } ?: track(song)
            val b = if (s.track?.id == id) s else s.withTrack(t, s.palette)
            b.copy(upNext = next, context = from, shuffle = files.shuffleAsked, repeat = files.repeatAsked,
                playback = b.playback.copy(playing = n.playing, positionMs = at, reportedAtMs = now, durationMs = files.durationMs(), heardMs = -1))
        }
        if (fresh || store.value.fileQuality == null) readQuality(id, song)
        n.error.let { e -> if (e != null && e != told) failed(when { e == PcPlayer.NO_OUTPUT -> "output"; e == PcPlayer.HELD -> "held"; song.ytm != null -> "stream"; else -> "file" }, e); told = e }
        extend(n)
    }

    /** What a song's quality is being asked for. */
    private var reading: TrackId? = null

    private fun readQuality(id: TrackId, song: LocalSong) {
        // (a stream's is asked on the network, and the player tells of itself many times till it comes)
        if (reading == id) return
        reading = id
        io.execute {
            val q = quality(song)
            main.post {
                if (reading == id) reading = null
                if (q != null) store.update { if (it.track?.id == id && it.fileQuality != q) it.copy(fileQuality = q) else it }
            }
        }
    }

    /** The bar's clock and the player's drift apart while a song is opened or the output is another. */
    private fun tick() {
        main.postDelayed({
            if (owner == Owner.FILES && files.now.playing && abs(store.value.playback.positionAt(clock()) - files.positionMs()) > DRIFT_MS) showFile()
            tick()
        }, TICK_MS)
    }

    // ---- Spotify

    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int, positionMs: Long, here: Boolean) {
        take(Owner.SPOTIFY)
        seekUntil = 0
        spotify.play(contextUri, offsetUri, fallbackUris, fallbackIndex, positionMs)
    }

    override fun playUris(uris: List<String>, index: Int, positionMs: Long, here: Boolean) {
        take(Owner.SPOTIFY)
        seekUntil = 0
        spotify.play(null, null, uris, index, positionMs)
    }

    private fun showSpotify(state: SdkState, asked: Boolean) {
        val track = SpotifyMapping.trackOf(state) ?: return
        if (owner != Owner.SPOTIFY) {
            // (played here from the phone: it takes over; a pause of ours still being said does not)
            if (state.paused) return
            take(Owner.SPOTIFY)
        }
        // (its player starts at its full level)
        if (volume < 1f && store.value.track?.id != track.id) sound()
        val now = clock()
        if (now < seekUntil && abs(state.positionMs - seekTo) > NEAR_MS) return
        val snap = SpotifyMapping.fromSdk(state, "", "")
        store.update { s -> withSpotify(s, track, snap.playing, state, snap.repeat, snap.contextUri, now, asked) }
        val next = state.next.mapNotNull(SpotifyMapping::trackOf)
        if (next.isNotEmpty()) ahead(track.id, next)
    }

    private fun withSpotify(s: PlayerState, track: Track, playing: Boolean, state: SdkState, repeat: RepeatMode, uri: String?, now: Long, asked: Boolean): PlayerState {
        val same = s.track?.id == track.id
        val b = if (same) s else s.withTrack(track, s.palette)
        val bar = s.playback.positionAt(now)
        // (as the phone: near enough, the bar keeps its own clock and only the lyrics follow what was heard)
        val keep = same && playing && s.playback.playing && abs(bar - state.positionMs) < NEAR_MS
        val at = Playback(playing, if (keep) bar else state.positionMs, now, durationMs = state.durationMs.takeIf { it > 0 } ?: track.durationMs, seekMark = s.playback.seekMark,
            heardMs = if (keep) state.positionMs else -1, heardAtMs = now)
        val context = if (s.context.uri == uri && uri != null) s.context else SpotifyMapping.contextOf(uri)
        return b.copy(playback = at, shuffle = if (asked) s.shuffle else state.shuffle, repeat = if (asked) s.repeat else repeat, context = context)
    }

    // ---- the buttons

    override fun toggle() {
        val s = store.value
        when (owner) {
            Owner.FILES -> files.toggle()
            Owner.SPOTIFY -> if (s.playback.playing) { held(false); spotify.pause() } else { held(true); spotify.resume() }
            Owner.NONE -> {}
        }
    }

    /** The button shows at once what was asked; the player's own word follows. */
    private fun held(playing: Boolean) = store.update { s ->
        val now = clock()
        s.copy(playback = s.playback.copy(playing = playing, positionMs = s.playback.positionAt(now), reportedAtMs = now, heardMs = -1))
    }

    override fun next() = if (owner == Owner.SPOTIFY) spotify.next() else files.next()

    override fun previous() {
        if (owner != Owner.SPOTIFY) return files.previous()
        if (store.value.playback.positionAt(clock()) > RESTART_MS) seek(0) else spotify.previous()
    }

    override fun seek(ms: Long) {
        val now = clock()
        store.update { it.copy(playback = it.playback.copy(positionMs = ms, reportedAtMs = now, heardMs = -1).seeked()) }
        if (owner == Owner.SPOTIFY) { seekTo = ms; seekUntil = now + SEEK_WAIT_MS; spotify.seek(ms) } else files.seek(ms)
    }

    override fun toggleShuffle() {
        val on = !store.value.shuffle
        store.update { it.copy(shuffle = on) }
        if (owner == Owner.SPOTIFY) spotify.shuffle(on) else files.shuffle(on)
    }

    override fun cycleRepeat() {
        val to = when (store.value.repeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }
        store.update { it.copy(repeat = to) }
        if (owner == Owner.SPOTIFY) spotify.repeat(SpotifyMapping.repeatName(to)) else files.repeat(to)
    }

    /** The [i]-th row of 이어서 재생, when the files' player has the queue. */
    fun jump(i: Int) {
        val n = files.now
        if (n.queue.isNotEmpty()) files.jump((n.index + 1 + i) % n.queue.size)
    }

    /** The sleep timer's way out. */
    fun level(k: Float) { fade = k; sound() }
    private var fade = 1f

    /** How loud the user has it, 0–1: Siren's own sound, not Windows'. */
    var volume = 1f
        set(v) { field = v.coerceIn(0f, 1f); sound() }

    // (a file's samples are multiplied by it, and half as loud to the ear is about a quarter of them; Spotify's player has its own way)
    private fun sound() = if (owner == Owner.SPOTIFY) spotify.level(fade * volume) else files.level(fade * volume * volume)

    /** Spotify was signed out: its song goes from the player. */
    fun forgetSpotify() {
        if (owner != Owner.SPOTIFY) return
        owner = Owner.NONE
        store.update { PlayerState(shuffle = it.shuffle, repeat = it.repeat) }
    }

    private companion object {
        const val AHEAD = 50
        const val TICK_MS = 400L
        const val DRIFT_MS = 120L
        const val NEAR_MS = 1200L
        const val SEEK_WAIT_MS = 2000L
        const val RESTART_MS = 3000L
        const val YTM = "ytm:"
        // ---- the phone's (LocalPlayback)
        const val RADIO = "ytmradio:"
        const val RADIO_AHEAD = 2
        const val RADIO_TAKE = 25
    }
}
