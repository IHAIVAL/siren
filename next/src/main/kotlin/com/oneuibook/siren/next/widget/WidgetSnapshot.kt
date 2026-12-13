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
    /** The song's id ("local:12", "spotify:…"); "" with no song. */
    val key: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val playing: Boolean = false,
    /** The cover file ([NowPlayingWidget.coverFile]) holds this song's cover ("" none). */
    val artKey: String = "",
    /** The song's length; 0 unknown (the card widget's right-hand time). */
    val durationMs: Long = 0,
    /** Where the song was at [atMs] (the card widget's left-hand time, which runs on by itself while it plays). */
    val positionMs: Long = 0,
    /** The elapsed-realtime clock when [positionMs] was right. Not kept across the end of the process (0 then). */
    val atMs: Long = 0,
    /**
     * Where the song plays from, as the plateau's quality line names it (user 12-13 "위젯에서도 지금 재생소스 보이게"):
     * a [com.oneuibook.siren.next.state.Source]'s prefix, [FROM_FALLBACK] for a fallback's stand-in on YouTube Music,
     * "" when it is not known (another device's song).
     */
    val from: String = "",
    /** The cover's colour (the song's palette, its first glow), 0 not known: the played part fills the widget in it. */
    val tint: Int = 0,
) {
    val hasSong: Boolean get() = key.isNotEmpty()
    val hasArt: Boolean get() = hasSong && artKey == key

    /** Where the song is at [nowMs] (the same clock as [atMs]): run on from [positionMs] while it plays. */
    fun positionAt(nowMs: Long): Long {
        val p = if (playing && atMs > 0) positionMs + (nowMs - atMs).coerceAtLeast(0) else positionMs
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }

    fun write(p: SharedPreferences) {
        p.edit().putString(P_KEY, key).putString(P_TITLE, title).putString(P_ARTIST, artist).putString(P_ALBUM, album)
            .putBoolean(P_PLAYING, playing).putString(P_ART, artKey).putLong(P_DURATION, durationMs).putLong(P_POSITION, positionMs).putString(P_FROM, from).putInt(P_TINT, tint).apply()
    }

    companion object {
        const val PREFS = "now_playing_widget"
        private const val P_KEY = "key"
        private const val P_TITLE = "title"
        private const val P_ARTIST = "artist"
        private const val P_ALBUM = "album"
        private const val P_PLAYING = "playing"
        private const val P_ART = "art"
        private const val P_DURATION = "duration"
        private const val P_POSITION = "position"
        private const val P_FROM = "from"
        private const val P_TINT = "tint"
        const val FROM_FALLBACK = "ytm_fallback"
        /**
         * The widget's own clock is left alone while the player's reports stay this close to it (each report moves the
         * player's position a little; a seek, ⏸ or a new song is more than this and is taken at once).
         */
        const val DRIFT_MS = 1500L

        fun read(p: SharedPreferences): WidgetSnapshot = WidgetSnapshot(
            p.getString(P_KEY, "") ?: "", p.getString(P_TITLE, "") ?: "", p.getString(P_ARTIST, "") ?: "",
            p.getString(P_ALBUM, "") ?: "", p.getBoolean(P_PLAYING, false), p.getString(P_ART, "") ?: "",
            p.getLong(P_DURATION, 0), p.getLong(P_POSITION, 0), from = p.getString(P_FROM, "") ?: "", tint = p.getInt(P_TINT, 0))

        /**
         * What the widget shows for [s], with [kept] the snapshot written before. With no song in the player (the
         * process just started and nothing is loaded yet), the kept song stays, shown paused; a song keeps the cover
         * written for it until a new one is ready. The place in the song is taken from the player only when it is not
         * where the widget's own clock already has it ([DRIFT_MS]), so the player's steady reports change nothing here.
         * [standIn]: a YouTube Music song is a fallback's stand-in (its own id given). Pure, for tests.
         */
        fun of(s: PlayerState, kept: WidgetSnapshot, standIn: (String) -> Boolean = { false }): WidgetSnapshot {
            val t = s.track ?: return kept.copy(playing = false, atMs = 0)
            val key = t.id.value
            val b = s.playback
            val dur = if (b.durationMs > 0) b.durationMs else t.durationMs
            // (the plateau's own rule for the source: Quality.source)
            val src = com.oneuibook.siren.next.state.Quality.source(s)
            val from = when {
                src == null -> ""
                src == com.oneuibook.siren.next.state.Source.YTM && standIn(t.id.local) -> FROM_FALLBACK
                else -> src.prefix
            }
            val w = WidgetSnapshot(key, t.title, t.artist, t.album, b.playing, if (kept.artKey == key) key else "", dur, b.positionMs, b.reportedAtMs, from,
                s.palette.glow.firstOrNull() ?: 0)
            val steady = kept.key == key && kept.playing == b.playing && kept.durationMs == dur && kept.atMs > 0 &&
                kotlin.math.abs(kept.positionAt(b.reportedAtMs) - b.positionMs) < DRIFT_MS
            return if (steady) w.copy(positionMs = kept.positionMs, atMs = kept.atMs) else w
        }

        /** The snapshot once [key]'s cover was written to the cover file. */
        fun withArt(w: WidgetSnapshot, key: String): WidgetSnapshot = if (w.key == key) w.copy(artKey = key) else w
    }
}
