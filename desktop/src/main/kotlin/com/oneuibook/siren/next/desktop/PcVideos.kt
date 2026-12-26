package com.oneuibook.siren.next.desktop

import android.content.SharedPreferences
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.ffi.SongBytes
import com.oneuibook.siren.next.playback.ClipPictures
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.ytm.YtmVideos

/** The PC's part of [YtmVideos]: Windows' own decoder ([open]), which reads H.264 everywhere and VP9 only where the user added it. */
internal object PcVideos {
    fun of(app: PcApp, prefs: SharedPreferences, open: (SongBytes) -> ClipPictures): SongVideos =
        YtmVideos.of(app, prefs, YtmVideos.Device(H264, { false }, { MediaClips.rest }) { film, song -> PcPictures(CoreFilm(film), song, open) }) { line ->
            app.say(app.getString(if (line == R.string.video_saving) R.string.pc_video_saving else line))
        }.apply { metered = false }

    /** As large as H.264 comes from YouTube, and a window may be that large. */
    private const val H264 = 1080
}
