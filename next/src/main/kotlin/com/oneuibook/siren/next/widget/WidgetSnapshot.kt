package com.oneuibook.siren.next.widget

import android.content.SharedPreferences
import com.oneuibook.siren.next.state.PlayerState

/**
 * 2.5.2 B-4: what the home screen widget shows, kept apart from the player's own state. It is written to the app's
 * preferences each time it changes, so a widget drawn after the process was ended (by the system, or a restart of the
 * phone) still names the last song, shown paused. Nothing here is a token, an account or a link: a song key, its
 * title, artist and album, and whether a cover file was written for that song.
 */
data class WidgetSnapshot(
    /** The song's id ("local:12", "spotify:…", "apple:songs:…"); "" with no song. */
    val key: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val playing: Boolean = false,
    /** The cover file ([NowPlayingWidget.coverFile]) holds this song's cover ("" none). */
    val artKey: String = "",
) {
    val hasSong: Boolean get() = key.isNotEmpty()
    val hasArt: Boolean get() = hasSong && artKey == key

    fun write(p: SharedPreferences) {
        p.edit().putString(P_KEY, key).putString(P_TITLE, title).putString(P_ARTIST, artist).putString(P_ALBUM, album)
            .putBoolean(P_PLAYING, playing).putString(P_ART, artKey).apply()
    }

    companion object {
        const val PREFS = "now_playing_widget"
        private const val P_KEY = "key"
        private const val P_TITLE = "title"
        private const val P_ARTIST = "artist"
        private const val P_ALBUM = "album"
        private const val P_PLAYING = "playing"
        private const val P_ART = "art"

        fun read(p: SharedPreferences): WidgetSnapshot = WidgetSnapshot(
            p.getString(P_KEY, "") ?: "", p.getString(P_TITLE, "") ?: "", p.getString(P_ARTIST, "") ?: "",
            p.getString(P_ALBUM, "") ?: "", p.getBoolean(P_PLAYING, false), p.getString(P_ART, "") ?: "")

        /**
         * What the widget shows for [s], with [kept] the snapshot written before. With no song in the player (the
         * process just started and nothing is loaded yet), the kept song stays, shown paused; a song keeps the cover
         * written for it until a new one is ready. Pure, for tests.
         */
        fun of(s: PlayerState, kept: WidgetSnapshot): WidgetSnapshot {
            val t = s.track ?: return kept.copy(playing = false)
            val key = t.id.value
            return WidgetSnapshot(key, t.title, t.artist, t.album, s.playback.playing, if (kept.artKey == key) key else "")
        }

        /** The snapshot once [key]'s cover was written to the cover file. */
        fun withArt(w: WidgetSnapshot, key: String): WidgetSnapshot = if (w.key == key) w.copy(artKey = key) else w
    }
}
