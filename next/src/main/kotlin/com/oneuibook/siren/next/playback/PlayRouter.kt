package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.RepeatMode

/**
 * The one way to the player's commands, whichever source has the song (old Player.toggle / next / …: `if (local())
 * LocalMusic.… else Spotify`). Starting one source lets the other go, so two never sound together.
 */
class PlayRouter(private val local: LocalPlayback, private val spotify: SpotifyPlayback) : PlayerControls {
    val localOwns: Boolean get() = local.owns

    /**
     * A shared playlist playing (PORT_PLAN 3.2, old `if (UnifiedPlaylist.isActive())` in Player.next / prev / setShuffle):
     * ⏭ ⏮ and shuffle go to its queue; any other play turns it off (old clearActive).
     */
    var mixed: com.oneuibook.siren.next.playlist.MixedQueue? = null
    private val mixedOn: com.oneuibook.siren.next.playlist.MixedQueue? get() = mixed?.takeIf { it.isActive }

    /**
     * Siren 링크 (plan §5, the third way): while this device is another Siren's remote, the buttons go to that device
     * and a new play is played over there.
     */
    interface Remote {
        val on: Boolean
        /** toggle, next, prev, seek ([arg] ms), shuffle, repeat. */
        fun cmd(c: String, arg: Long = 0)
        fun playSpotify(contextUri: String?, uris: List<String>, index: Int)
        fun playDevice(list: List<LocalSong>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean)
        fun playRadio(seed: LocalSong, name: String)
    }
    var remote: Remote? = null
    private val far: Remote? get() = remote?.takeIf { it.on }

    override fun toggle() {
        far?.let { it.cmd("toggle"); return }
        // (after a restart the shared playlist's queue is back, its song not loaded yet: ▶ plays it, user "이어가")
        if (mixed?.resume() == true) return
        when { local.owns -> local.toggle(); else -> spotify.toggle() }
    }
    override fun next() {
        far?.let { it.cmd("next"); return }
        val q = mixedOn
        when {
            q != null -> q.next()
            // (폴백 모드: a song standing in for a Spotify list's song: the list's next song, not the stand-in's own list)
            standIn?.next() == true -> {}
            local.owns -> local.next()
            beforeMove(1) -> {}
            else -> { moved(1); spotify.next() }
        }
    }
    override fun previous() {
        far?.let { it.cmd("prev"); return }
        val q = mixedOn
        when {
            q != null -> q.prev()
            standIn?.previous() == true -> {}
            local.owns -> local.previous()
            beforeMove(-1) -> {}
            else -> { moved(-1); spotify.previous() }
        }
    }
    override fun seek(ms: Long) = when { far != null -> far!!.cmd("seek", ms); local.owns -> local.seek(ms); else -> spotify.seek(ms) }
    override fun toggleShuffle() { far?.let { it.cmd("shuffle"); return }; val q = mixedOn; when { q != null -> q.toggleShuffle(); local.owns -> local.toggleShuffle(); else -> spotify.toggleShuffle() } }
    override fun cycleRepeat() { repeat() }

    /** Off → all → one; the mode it is now. */
    fun repeat(): RepeatMode = when {
        far != null -> { far!!.cmd("repeat"); nextRepeat(shownRepeat()) }
        local.owns -> local.cycleRepeat(); else -> spotify.cycleRepeat() }

    /** The sleep timer's fade: the level of this phone's own sound. */
    fun setLevel(k: Float, web: (Float) -> Unit) { if (far != null) return; if (local.owns) local.setLevel(k) else web(k) }

    /** 폴백 모드's stand-in for a song of a Spotify list ([com.oneuibook.siren.next.ytm.ListFallback]), while one plays. */
    interface StandIn {
        /** ⏭ / ⏮ while the stand-in plays: true when the list took it. */
        fun next(): Boolean
        fun previous(): Boolean
        /** Another play took the player: the list is not followed any more. */
        fun clear()
    }
    var standIn: StandIn? = null
    /** The stand-in itself is being started: that play does not put the list away. */
    var standingIn = false

    /**
     * A Spotify list is asked for ([com.oneuibook.siren.next.ytm.ListFallback] keeps it): its place (a playlist or album
     * uri, or null), its songs and the tapped one (exact false: none was tapped, the list's own play button). True when
     * 폴백 모드 took the play (nothing plays through Spotify now).
     */
    var listAsked: ((contextUri: String?, uris: List<String>, index: Int, exact: Boolean) -> Boolean)? = null

    /**
     * ⏭ (1) or ⏮ (-1) while Spotify plays, before it is sent: true when 폴백 모드 took it (the song that way is one
     * Spotify can't play here, so its stand-in starts and Spotify is not asked to move).
     */
    var beforeMove: (dir: Int) -> Boolean = { false }

    /** The user moved Spotify to another song: ⏭ (1) or ⏮ (-1). */
    var moved: (dir: Int) -> Unit = {}

    private fun asked(contextUri: String?, uris: List<String>, index: Int, exact: Boolean = true): Boolean = listAsked?.invoke(contextUri, uris, index, exact) == true

    /** [positionMs], [here]: a song handed over from another Siren (2.10.3, [SpotifyPlayback.playContext]). */
    fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int, positionMs: Long = 0, here: Boolean = false) {
        val at = fallbackUris.indexOf(offsetUri).takeIf { it >= 0 } ?: fallbackIndex
        far?.let { it.playSpotify(contextUri, fallbackUris.ifEmpty { listOfNotNull(offsetUri) }, if (fallbackUris.isEmpty()) 0 else at); return }
        if (asked(contextUri, fallbackUris, at, offsetUri != null)) return
        mixed?.clearActive()
        local.stopForOther()
        spotify.playContext(contextUri, offsetUri, fallbackUris, fallbackIndex, positionMs, here)
    }

    fun playUris(uris: List<String>, index: Int, positionMs: Long = 0, here: Boolean = false) {
        far?.let { it.playSpotify(null, uris, index); return }
        if (asked(null, uris, index)) return
        mixed?.clearActive()
        local.stopForOther()
        spotify.playUris(uris, index, positionMs, here)
    }

    /** On-device songs from the [index]-th; [sourceKey] / [sourceTitle]: the album or artist they are played from. */
    fun playLocal(list: List<LocalSong>, index: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false) {
        if (!standingIn) far?.let { it.playDevice(list, index, sourceKey, sourceTitle, shuffle); return }
        // (a dimmed song: what plays now plays on)
        if (!standingIn && local.refuses(list, index, shuffle)) return
        // (폴백 모드's own stand-in leaves the list it stands in, and a shared playlist's queue, as they are)
        if (!standingIn) { mixed?.clearActive(); standIn?.clear() }
        local.play(list, index, sourceKey, sourceTitle, shuffle)
    }

    /** A YouTube Music song right after the playing one; false when the phone's player is not the one playing. */
    fun playNext(song: LocalSong): Boolean = if (far != null) false else local.playNext(song)

    /** A YouTube Music song's radio (user 12-12): [seed] plays, its radio follows, named [name]. */
    fun playYtmRadio(seed: LocalSong, name: String) {
        far?.let { it.playRadio(seed, name); return }
        mixed?.clearActive()
        standIn?.clear()
        local.playRadio(seed, name)
    }

    /**
     * Headphones unplugged (or a Bluetooth headset gone) while Spotify plays in Siren's own player (this device): pause,
     * as for on-device songs (old PlaybackGuard: Settings > 재생 > 이어폰을 빼면 일시정지). Spotify on another device or in
     * the Spotify app is that app's to handle. On-device songs are paused by [LocalPlayback.onNoisy].
     */
    fun onNoisy(on: Boolean, playing: Boolean) {
        // (3.8.1: another Siren plays and this one is its remote: nothing sounds here)
        if (far != null) return
        if (unplugPausesSpotify(on, local.owns, spotify.inAppActive, playing)) spotify.pauseHere()
    }

    /** The remote's repeat button: the mode shown now, for the next one (the device playing answers with its own). */
    var shownRepeat: () -> RepeatMode = { RepeatMode.OFF }

    companion object {
        fun nextRepeat(r: RepeatMode) = when (r) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }

        fun unplugPausesSpotify(on: Boolean, localOwns: Boolean, inApp: Boolean, playing: Boolean) = on && !localOwns && inApp && playing
    }
}
