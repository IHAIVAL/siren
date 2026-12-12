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

    override fun toggle() {
        // (after a restart the shared playlist's queue is back, its song not loaded yet: ▶ plays it, user "이어가")
        if (mixed?.resume() == true) return
        when { local.owns -> local.toggle(); else -> spotify.toggle() }
    }
    override fun next() {
        val q = mixedOn
        when {
            q != null -> q.next()
            local.owns -> local.next()
            // (폴백 모드 with an account that can't play through Spotify: the songs after this one from YouTube Music)
            skipFallback?.invoke() == true -> {}
            else -> { moved(); spotify.next() }
        }
    }
    override fun previous() { val q = mixedOn; when { q != null -> q.prev(); local.owns -> local.previous(); else -> { moved(); spotify.previous() } } }
    override fun seek(ms: Long) = when { local.owns -> local.seek(ms); else -> spotify.seek(ms) }
    override fun toggleShuffle() { val q = mixedOn; when { q != null -> q.toggleShuffle(); local.owns -> local.toggleShuffle(); else -> spotify.toggleShuffle() } }
    override fun cycleRepeat() { repeat() }

    /** Off → all → one; the mode it is now. */
    fun repeat(): RepeatMode = when { local.owns -> local.cycleRepeat(); else -> spotify.cycleRepeat() }

    /** The sleep timer's fade: the level of this phone's own sound. */
    fun setLevel(k: Float, web: (Float) -> Unit) { if (local.owns) local.setLevel(k) else web(k) }

    /**
     * 폴백 모드 ([com.oneuibook.siren.next.ytm.YtmFallback]): asked before Spotify is, with the songs and the tapped one;
     * true when it took the play (an account that can't play through Spotify).
     */
    var fallback: ((uris: List<String>, index: Int) -> Boolean)? = null

    /** ⏭ on Spotify, asked first: true when 폴백 모드 took it (an account that can't play through Spotify). */
    var skipFallback: (() -> Boolean)? = null

    /** The user moved Spotify to another song (⏭ ⏮, a tapped song): 폴백 모드's watch leaves that change alone. */
    var moved: () -> Unit = {}

    /** The last Spotify play asked (its songs, the tapped one, when): a play problem right after it goes to the fallback. */
    var lastAsked: Triple<List<String>, Int, Long>? = null
        private set

    /** [lastAsked] if it was asked within [withinMs] of [now], then forgotten (one problem, one fallback). */
    fun takeAsked(now: Long, withinMs: Long = 20_000L): Pair<List<String>, Int>? {
        val a = lastAsked ?: return null
        lastAsked = null
        return if (now - a.third <= withinMs) a.first to a.second else null
    }

    private fun asked(uris: List<String>, index: Int): Boolean {
        moved()
        if (uris.isEmpty()) { lastAsked = null; return false }
        lastAsked = Triple(uris, index, android.os.SystemClock.elapsedRealtime())
        return fallback?.invoke(uris, index) == true
    }

    fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {
        val at = fallbackUris.indexOf(offsetUri).takeIf { it >= 0 } ?: fallbackIndex
        if (asked(fallbackUris, at)) return
        mixed?.clearActive()
        local.stopForOther()
        spotify.playContext(contextUri, offsetUri, fallbackUris, fallbackIndex)
    }

    fun playUris(uris: List<String>, index: Int) {
        if (asked(uris, index)) return
        mixed?.clearActive()
        local.stopForOther()
        spotify.playUris(uris, index)
    }

    /** On-device songs from the [index]-th; [sourceKey] / [sourceTitle]: the album or artist they are played from. */
    fun playLocal(list: List<LocalSong>, index: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false) {
        mixed?.clearActive()
        local.play(list, index, sourceKey, sourceTitle, shuffle)
    }

    /** A YouTube Music song's radio (user 12-12): [seed] plays, its radio follows, named [name]. */
    fun playYtmRadio(seed: LocalSong, name: String) {
        mixed?.clearActive()
        local.playRadio(seed, name)
    }

    /**
     * Headphones unplugged (or a Bluetooth headset gone) while Spotify plays in Siren's own player (this device): pause,
     * as for on-device songs (old PlaybackGuard: Settings > 재생 > 이어폰을 빼면 일시정지). Spotify on another device or in
     * the Spotify app is that app's to handle. On-device songs are paused by [LocalPlayback.onNoisy].
     */
    fun onNoisy(on: Boolean, playing: Boolean) {
        if (unplugPausesSpotify(on, local.owns, spotify.inAppActive, playing)) spotify.toggle()
    }

    companion object {
        fun unplugPausesSpotify(on: Boolean, localOwns: Boolean, inApp: Boolean, playing: Boolean) = on && !localOwns && inApp && playing
    }
}
