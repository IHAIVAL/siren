package com.oneuibook.siren.next.playback

import android.content.SharedPreferences
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.TrackId

/**
 * 2.5.2 B-3: the lyric line being sung, for the media session's standard metadata (the system's media controls on
 * the lock screen read it from there), when the user turns it on in Settings > Lyrics. Off by default.
 *
 * Only the standard path: the line goes in as the session's artist, "♪ line" ([StorePlayer.lyricLine]), under the
 * song's own title (b79 put it in the display title, which Samsung's lock screen showed in the title's place; the
 * user wants the title kept and the line on the second row, 12-11); the title row then shows "title · artist" as the
 * display title, so the artist is still seen ([titleWithArtist]). The display subtitle is not used: AOSP's media
 * controls read only the artist for that row. While it is on, whatever reads the session (the notification, Bluetooth,
 * watches, other apps' scrobblers) gets the line as the artist; Siren's own scrobbling reads the store. No vendor lyric
 * interface (ColorOS / OPlus live lyrics, or any other) and no lock screen of Siren's own.
 *
 * With no line (lyrics still looked up, none found, not synced, borrowed timing, before the first line or in a long
 * instrumental gap) nothing is set and the session shows the song's title. A new song drops the old line at once.
 * Main thread.
 */
class LockLyrics(
    private val prefs: SharedPreferences,
    private val state: () -> PlayerState,
    private val lyricsOf: (TrackId) -> LyricsFor?,
    private val shiftOf: (TrackId) -> Long,
    private val clock: () -> Long,
    private val later: (Long, () -> Unit) -> Unit,
    /** The line changed: the session is asked to read it again. */
    private val changed: () -> Unit,
    /** While a car is on: whether the line is wanted there (the session is one for the car and the lock screen); null: no car. */
    private val car: () -> Boolean? = { null },
) {
    /** The line the session shows now (null: the song's title). */
    var line: String? = null
        private set
    private var ticking = false

    val on: Boolean get() = car() ?: prefs.getBoolean(PREF, false)

    /** The player, the lyrics or the setting changed: the line now, and the tick while a song plays. */
    fun follow() {
        update()
        if (!ticking && on && state().playback.playing && state().track != null) {
            ticking = true
            later(TICK_MS) { tick() }
        }
    }

    private fun tick() {
        val s = state()
        update()
        if (!on || !s.playback.playing || s.track == null) { ticking = false; return }
        later(TICK_MS) { tick() }
    }

    private fun update() {
        val s = state()
        val t = s.track
        val next = if (!on || t == null) null else lineFor(lyricsOf(t.id), s.playback.heardAt(clock()) - shiftOf(t.id))
        if (next != line) { line = next; changed() }
    }

    companion object {
        const val PREF = "lock_screen_lyrics"
        /** Put before the line in the artist's place, so it reads as lyrics. */
        const val MARK = "♪ "
        /** How often the line is looked at while a song plays (a line lasts seconds; the session is told only of changes). */
        const val TICK_MS = 300L
        /** Past a line's own end by this much, it is an instrumental gap: nothing shown. */
        const val GAP_MS = 4000L
        /** A line is cut to this many characters (a lock screen shows one or two rows). */
        const val MAX_CHARS = 120

        /** The title row while the line has the artist's place: "title · artist" (the title alone with no artist). */
        fun titleWithArtist(title: String, artist: String): String =
            if (artist.isBlank()) title else "$title · $artist"

        /** The line for [l] at [posMs] (the lyrics' own time, the song's offset taken off), or null. Pure, for tests. */
        fun lineFor(l: LyricsFor?, posMs: Long): String? {
            val ly = (l as? LyricsFor.Found)?.lyrics ?: return null
            // (borrowed timing from another recording is only roughly right: not put on the lock screen)
            if (!ly.synced || ly.loose) return null
            val i = ly.lineAt(posMs)
            if (i < 0) return null
            val ln = ly.lines[i]
            if (ln.explicitEnd && ln.endMs > ln.startMs && posMs > ln.endMs + GAP_MS) return null
            val text = ln.text.trim()
            return if (text.isEmpty()) null else text.take(MAX_CHARS)
        }
    }
}
