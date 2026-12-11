package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.apple.ApplePlayback
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.RepeatMode

/**
 * The one way to the player's commands, whichever source has the song (old Player.toggle / next / …: `if (local())
 * LocalMusic.… else Spotify`). Starting one source lets the other go, so two never sound together.
 */
class PlayRouter(private val local: LocalPlayback, private val spotify: SpotifyPlayback, private val apple: ApplePlayback? = null) : PlayerControls {
    val localOwns: Boolean get() = local.owns
    /** Apple Music's page plays the current song (PORT_PLAN P6, old AppleMusic.owns()). */
    val appleOwns: Boolean get() = apple?.owns == true

    /**
     * A shared playlist playing (PORT_PLAN 3.2, old `if (UnifiedPlaylist.isActive())` in Player.next / prev / setShuffle):
     * ⏭ ⏮ and shuffle go to its queue; any other play turns it off (old clearActive).
     */
    var mixed: com.oneuibook.siren.next.playlist.MixedQueue? = null
    private val mixedOn: com.oneuibook.siren.next.playlist.MixedQueue? get() = mixed?.takeIf { it.isActive }

    override fun toggle() {
        // (after a restart the shared playlist's queue is back, its song not loaded yet: ▶ plays it, user "이어가")
        if (mixed?.resume() == true) return
        when { local.owns -> local.toggle(); appleOwns -> apple!!.toggle(); else -> spotify.toggle() }
    }
    override fun next() { val q = mixedOn; when { q != null -> q.next(); local.owns -> local.next(); appleOwns -> apple!!.next(); else -> spotify.next() } }
    override fun previous() { val q = mixedOn; when { q != null -> q.prev(); local.owns -> local.previous(); appleOwns -> apple!!.previous(); else -> spotify.previous() } }
    override fun seek(ms: Long) = when { local.owns -> local.seek(ms); appleOwns -> apple!!.seek(ms); else -> spotify.seek(ms) }
    override fun toggleShuffle() { val q = mixedOn; when { q != null -> q.toggleShuffle(); local.owns -> local.toggleShuffle(); appleOwns -> apple!!.toggleShuffle(); else -> spotify.toggleShuffle() } }
    override fun cycleRepeat() { repeat() }

    /** Off → all → one; the mode it is now. */
    fun repeat(): RepeatMode = when { local.owns -> local.cycleRepeat(); appleOwns -> apple!!.cycleRepeat(); else -> spotify.cycleRepeat() }

    /** The sleep timer's fade: the level of this phone's own sound (Apple's page has none of Siren's: no fade, as 0.20.0). */
    fun setLevel(k: Float, web: (Float) -> Unit) { if (local.owns) local.setLevel(k) else if (!appleOwns) web(k) }

    fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {
        mixed?.clearActive()
        local.stopForOther()
        apple?.yieldToOther()
        spotify.playContext(contextUri, offsetUri, fallbackUris, fallbackIndex)
    }

    fun playUris(uris: List<String>, index: Int) {
        mixed?.clearActive()
        local.stopForOther()
        apple?.yieldToOther()
        spotify.playUris(uris, index)
    }

    /** Apple Music songs from [start], or a whole [collection] (the page lets the other sources go first). */
    fun playApple(tracks: List<com.oneuibook.siren.next.state.Track>, start: Int, collection: ApplePlayback.Collection?, context: com.oneuibook.siren.next.state.PlayContext) {
        mixed?.clearActive()
        apple?.play(tracks, start, collection, context)
    }

    /** On-device songs from the [index]-th; [sourceKey] / [sourceTitle]: the album or artist they are played from. */
    fun playLocal(list: List<LocalSong>, index: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false) {
        mixed?.clearActive()
        local.play(list, index, sourceKey, sourceTitle, shuffle)
    }

    /**
     * Headphones unplugged (or a Bluetooth headset gone) while Spotify plays in Siren's own player (this device): pause,
     * as for on-device songs (old PlaybackGuard: Settings > 재생 > 이어폰을 빼면 일시정지). Spotify on another device or in
     * the Spotify app is that app's to handle. On-device songs are paused by [LocalPlayback.onNoisy].
     */
    fun onNoisy(on: Boolean, playing: Boolean) {
        // (Apple Music's page plays on this phone too: paused the same way. 0.20.0 left it playing; user 12-07 "ㅇㅇ")
        if (unplugPausesApple(on, appleOwns, playing)) { apple!!.toggle(); return }
        if (!appleOwns && unplugPausesSpotify(on, local.owns, spotify.inAppActive, playing)) spotify.toggle()
    }

    companion object {
        fun unplugPausesApple(on: Boolean, appleOwns: Boolean, playing: Boolean) = on && appleOwns && playing
        fun unplugPausesSpotify(on: Boolean, localOwns: Boolean, inApp: Boolean, playing: Boolean) = on && !localOwns && inApp && playing
    }
}
