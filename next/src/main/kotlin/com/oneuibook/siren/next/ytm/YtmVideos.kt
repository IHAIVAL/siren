package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.playback.VideoClip
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track

/** The app's part of [SongVideos]: which songs are YouTube videos, their pictures' player, and the network they are fetched over. */
object YtmVideos {
    fun of(app: SirenApp, prefs: SharedPreferences): SongVideos {
        lateinit var videos: SongVideos
        videos = SongVideos(prefs, ::isVideo, { clip -> YtmPlayer(clip, Songs(app, clip) { videos }) }, { t -> app.art.wide(t) }, { res -> app.say(app.getString(res)) })
        follow(app, videos)
        return videos
    }

    /**
     * A YouTube Music song that is a video (a music video, an upload), by the kind YouTube Music gave it ([YtmStream.noteType]);
     * where that is not known any more (a queue from before the app was closed), by its cover: a video's is a picture of it.
     */
    fun isVideo(t: Track): Boolean {
        if (t.id.source != Source.YTM) return false
        val type = YtmStream.typeOf(t.id.local)
        return if (type.isNotEmpty()) type != SONG else t.artUrl?.let { YtmArt.videoId(it) } != null
    }

    private const val SONG = "MUSIC_VIDEO_TYPE_ATV"

    /** Whether the network in use asks for money, as it changes; none: as if it did. */
    private fun follow(app: SirenApp, videos: SongVideos) {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, c: NetworkCapabilities) {
                    videos.metered = !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                }
                override fun onLost(network: Network) { videos.metered = true }
            }, app.main)
        }
    }

    /** One clip's song, as the player's store has it. */
    private class Songs(private val app: SirenApp, private val clip: VideoClip, private val videos: () -> SongVideos) : YtmPlayer.Host {
        override fun place(): SongPlace? {
            clip.heard?.let { at -> return at()?.let { SongPlace(it.ms, it.playing, it.mark) } }
            val s = app.store.value
            if (s.track?.id != clip.id || s.output.remote) return null
            return SongPlace(s.playback.heardAt(SystemClock.elapsedRealtime()), s.playback.playing, s.playback.seekMark)
        }
        override fun askPlace() { app.main.post { app.local.sync() } }
        override fun most() = if (videos().metered) YtmPlayer.MOST_METERED else YtmPlayer.MOST
        override fun lost() = if (clip.heard != null) clip.gone() else videos().lost(clip.id)
        override fun film(): YtmFilm = YtmStream.film(clip.id.local)
    }
}
