package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import android.os.SystemClock
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.YtmFilm
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.playback.VideoClip
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track

/** The app's part of [SongVideos]: which songs are YouTube videos, and their pictures' player. */
object YtmVideos {
    /**
     * What shows the pictures on this device: [vp9]: it decodes VP9 too, not H.264 alone, of which no step above [h264] is taken;
     * [pictures]: its decoder for one song's film, where that song is as heard. [rest]: nobody can see them, so they stand still.
     */
    class Device(val h264: Int, val vp9: () -> Boolean, val rest: () -> Boolean = { false }, val pictures: (film: YtmFilm, song: () -> SongPlace?) -> FilmPictures)

    /** [say]: a line (a string's id) to the user. */
    fun of(app: SirenApp, prefs: SharedPreferences, device: Device, say: (Int) -> Unit): SongVideos {
        lateinit var videos: SongVideos
        videos = SongVideos(prefs, ::isVideo, { clip -> YtmPlayer(clip, Songs(app, clip, device) { videos }) }, { t -> app.art.wide(t) }, say)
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

    /** One clip's song, as the player's store has it. */
    private class Songs(private val app: SirenApp, private val clip: VideoClip, private val device: Device, private val videos: () -> SongVideos) : YtmPlayer.Host {
        override fun place(): SongPlace? {
            clip.heard?.let { at -> return at()?.let { SongPlace(it.ms, it.playing, it.mark) } }
            val s = app.store.value
            if (s.track?.id != clip.id || s.output.remote || device.rest()) return null
            return SongPlace(s.playback.heardAt(SystemClock.elapsedRealtime()), s.playback.playing, s.playback.seekMark)
        }
        override fun askPlace() { app.main.post { app.local.sync() } }
        override fun most() = if (videos().metered) YtmPlayer.MOST_METERED else YtmPlayer.MOST
        override fun lost() = if (clip.heard != null) clip.gone() else videos().lost(clip.id)
        override fun film(): YtmFilm = YtmStream.film(clip.id.local)
        override fun pictures(film: YtmFilm) = device.pictures(film, ::place)
        override val vp9 get() = device.vp9()
        override val h264 get() = device.h264
    }
}
