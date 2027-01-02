package com.oneuibook.siren.next.playback

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.RepeatMode

/**
 * The Media3 player the session shows: a view of [PlayerState] (the source plays the sound itself, e.g. the Web
 * Playback page), commands handed to [PlayerControls]. [invalidateState] is called whenever the store changes.
 */
class StorePlayer(private val state: () -> PlayerState, private val controls: PlayerControls) : SimpleBasePlayer(Looper.getMainLooper()) {

    /** Who sent the command being handled (the session sets it: the controller's package), for the self-test (item 20 G3). */
    @Volatile var sender: () -> String? = { null }

    /**
     * 2.5.2 B-3: the lyric line being sung, when Settings > Lyrics puts it on the lock screen ([LockLyrics]); null: none.
     * It takes the artist's place as "♪ line" (the second row of the lock screen's media controls, user 12-11 with a
     * Samsung photo), and the title row shows "title · artist" as the display title; the title and album stay the song's. Everything that reads this session (the notification,
     * Bluetooth, watches, other apps' scrobblers) sees the line as the artist while it is on, which the setting says.
     * Siren's own scrobbling and recap read the store, not the session.
     */
    @Volatile var lyricLine: () -> String? = { null }

    /**
     * 3.3.0 E5 (user card 12-20 01:54 KST "재생 표시 전부 + 앨범 목록"): the picture the notification and the lock screen
     * show for a song in place of its own (the user's cover, a square: MyMotionStore.coverKey); null: [Track.artUrl].
     */
    @Volatile var artOf: (com.oneuibook.siren.next.state.Track) -> String? = { null }

    /** Whether the session shows [PlayerState]'s song: with the car's browser there it lives on where the app holds none ([SessionGate]). */
    @Volatile var shows: (PlayerState) -> Boolean = { true }

    /** The system's routing session of the device that plays ([com.oneuibook.siren.next.output.RemoteRoute.id]); null: none. */
    @Volatile var routeId: () -> String? = { null }

    /** Android Auto (car/): a song on its way, shown until it is there; the car's id of the playing song; songs can be picked. */
    @Volatile var waiting: () -> com.oneuibook.siren.next.car.CarDesk.Waiting? = { null }
    @Volatile var idOf: (com.oneuibook.siren.next.state.Track) -> String? = { null }
    @Volatile var picks: () -> Boolean = { false }
    /** ▶ with no song shown, from an app: true, it was seen to. */
    @Volatile var resume: (String?) -> Boolean = { false }
    /** ⏸ while a song is on its way. */
    @Volatile var letGo: () -> Unit = {}
    /**
     * The songs after the playing one stand in the session as its queue (AA2): a car's screen has a list of them. Only
     * while a car is on, so whatever else reads the session (the notification, Bluetooth, a watch) finds it as before.
     */
    @Volatile var queued: () -> Boolean = { false }
    /** A picture of a song of the queue that the car may read; [jump]: the i-th song of [PlayerState.upNext] plays. */
    @Volatile var pictureOf: (com.oneuibook.siren.next.state.Track) -> Uri? = { null }
    @Volatile var jump: (Int) -> Unit = {}

    /** The state the session shows. */
    private fun shown(): PlayerState = state().let { if (it.track == null || shows(it)) it else PlayerState() }

    /** The queue as the session has it now, made once for each list. */
    private class Ahead(val of: List<com.oneuibook.siren.next.state.Track>, val now: String, val songs: List<com.oneuibook.siren.next.state.Track>, val items: List<MediaItemData>)
    private var ahead: Ahead? = null

    private fun ahead(s: PlayerState, now: String): List<MediaItemData> {
        if (!queued()) { ahead = null; return emptyList() }
        ahead?.let { if (it.of === s.upNext && it.now == now) return it.items }
        val songs = s.upNext.take(QUEUE)
        // (a song may stand in a list twice, its id in the session only once)
        val seen = hashMapOf(now to 1)
        val items = songs.map { t ->
            val n = seen.merge(t.id.value, 1, Int::plus)!!
            MediaItemData.Builder(if (n == 1) t.id.value else t.id.value + "#" + n)
                .setMediaItem(MediaItem.Builder().setMediaId(t.id.value).setMediaMetadata(MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist)
                    .setArtworkUri(pictureOf(t)).build()).build())
                .setDurationUs(if (t.durationMs > 0) t.durationMs * 1000 else androidx.media3.common.C.TIME_UNSET).build()
        }
        ahead = Ahead(s.upNext, now, songs, items)
        return items
    }

    /** The [i]-th song after the playing one was picked in the car: that song, wherever it stands in the list by now. */
    private fun jumpTo(i: Int) {
        val t = ahead?.songs?.getOrNull(i) ?: return
        val l = state().upNext
        val at = if (l.getOrNull(i)?.id == t.id) i else l.indexOfFirst { it.id == t.id }
        if (at >= 0) jump(at)
    }

    private fun log(what: String) = EventLogs.mediaKeys.add("session " + what + " from " + (sender() ?: "?"))

    fun changed() = invalidateState()

    private val place = SessionPlace()

    override fun getState(): State {
        val s = shown()
        val t = s.track
        val coming = waiting()
        BudsSigns.session(when {
            coming != null -> "starting, here"
            t == null -> "without a song"
            else -> (if (s.playback.playing) "playing" else "paused") + if (s.output.remote) ", remote" else ", here"
        })
        val rest = if (coming == null && t != null) ahead(s, t.id.value) else emptyList()
        val commands = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SET_SHUFFLE_MODE, Player.COMMAND_SET_REPEAT_MODE,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_METADATA, Player.COMMAND_GET_TIMELINE,
        ).addIf(Player.COMMAND_SET_MEDIA_ITEM, picks()).addIf(Player.COMMAND_SEEK_TO_MEDIA_ITEM, rest.isNotEmpty()).build()
        val b = State.Builder()
            .setAvailableCommands(commands)
            .setPlayWhenReady(s.playback.playing, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
            .setShuffleModeEnabled(s.shuffle)
            .setRepeatMode(when (s.repeat) { RepeatMode.OFF -> Player.REPEAT_MODE_OFF; RepeatMode.ALL -> Player.REPEAT_MODE_ALL; RepeatMode.ONE -> Player.REPEAT_MODE_ONE })
        if (coming != null) return b.setPlayWhenReady(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST).setPlaybackState(Player.STATE_BUFFERING)
            .setPlaylist(listOf(MediaItemData.Builder(coming.uid.ifEmpty { coming.id })
                .setMediaItem(MediaItem.Builder().setMediaId(coming.id).setMediaMetadata(MediaMetadata.Builder().setTitle(coming.title).setArtist(coming.artist)
                    .apply { coming.image?.let { setArtworkUri(Uri.parse(it.substringBefore("#song="))) } }.build()).build()).build()))
            .setCurrentMediaItemIndex(0).build()
        val now = SystemClock.elapsedRealtime()
        val off = place.off(t?.id?.value, s.playback, now)
        if (t == null) return b.setPlaybackState(Player.STATE_IDLE).build()
        val line = lyricLine()
        val meta = MediaMetadata.Builder().setTitle(t.title).setArtist(if (line != null) LockLyrics.MARK + line else t.artist).setAlbumTitle(t.album)
            // (an on-device key carries its song after "#song=": the picture's own address is what comes before)
            .apply { (runCatching { artOf(t) }.getOrNull() ?: t.artUrl)?.let { setArtworkUri(Uri.parse(it.substringBefore("#song="))) } }
            // (the artist moved off its row: the title row shows "title · artist", user 12-11 "아티스트를 제목에 병기";
            // as the display title, which Samsung's lock screen shows in the title's place, so the title itself stays)
            .apply { if (line != null) setDisplayTitle(LockLyrics.titleWithArtist(t.title, t.artist)) }
            .build()
        val item = MediaItemData.Builder(t.id.value)
            .setMediaItem(MediaItem.Builder().setMediaId(idOf(t) ?: t.id.value).setMediaMetadata(meta).build())
            .setDurationUs(if (t.durationMs > 0) t.durationMs * 1000 else androidx.media3.common.C.TIME_UNSET)
            .setIsSeekable(true)
            .build()
        // (the queue is named by the place it is of)
        if (rest.isNotEmpty() && s.context.name.isNotEmpty()) b.setPlaylistMetadata(MediaMetadata.Builder().setTitle(s.context.name).build())
        return b.setPlaylist(listOf(item) + rest)
            .setDeviceInfo(deviceOf(s))
            .setCurrentMediaItemIndex(0)
            .setPlaybackState(Player.STATE_READY)
            .setContentPositionMs { s.playback.positionAt(SystemClock.elapsedRealtime()) }
            .apply { if (off) setPositionDiscontinuity(Player.DISCONTINUITY_REASON_INTERNAL, s.playback.positionAt(now)) }
            .build()
    }

    /** The song playing is another device's and not the session's to show: its buttons are no remote for it then. */
    private fun hidden() = state().let { it.track != null && !shows(it) }

    /**
     * Where the session says the sound is: elsewhere while another device plays [s] (user 12-25: the media card is what a
     * remote shows). With no volume command among the commands Media3 makes that a remote session of a fixed volume, which
     * Android passes over for the volume keys: they stay the phone's own. The device's name is the system's to show, from
     * the routing session named here ([routeId]).
     */
    private fun deviceOf(s: PlayerState): DeviceInfo =
        if (s.output.remote) DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE).setRoutingControllerId(routeId()).build()
        else DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_LOCAL).build()

    private val done: ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        val s = shown()
        log((if (playWhenReady) "play" else "pause") + if (playWhenReady == s.playback.playing) " (already so)" else "")
        if (!playWhenReady) letGo()
        if (playWhenReady && s.track == null && resume(sender())) return done
        if (playWhenReady != s.playback.playing && !hidden()) controls.toggle()
        return done
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        log(when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> "next"
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> "previous"
            Player.COMMAND_SEEK_TO_MEDIA_ITEM -> "queue"
            else -> "seek"
        })
        if (hidden()) return done
        if (seekCommand == Player.COMMAND_SEEK_TO_MEDIA_ITEM && mediaItemIndex > 0) { jumpTo(mediaItemIndex - 1); return done }
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> controls.next()
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> controls.previous()
            else -> controls.seek(positionMs.coerceAtLeast(0))
        }
        return done
    }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
        if (!hidden() && shuffleModeEnabled != state().shuffle) controls.toggleShuffle()
        return done
    }

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
        val want = when (repeatMode) { Player.REPEAT_MODE_ALL -> RepeatMode.ALL; Player.REPEAT_MODE_ONE -> RepeatMode.ONE; else -> RepeatMode.OFF }
        if (hidden()) return done
        var guard = 0
        // the source cycles off → all → one
        while (guard++ < 3 && currentRepeat() != want) controls.cycleRepeat()
        return done
    }

    private fun currentRepeat() = state().repeat

    private companion object {
        /** As many songs of the queue as the car is sent. */
        const val QUEUE = 50
    }
}
