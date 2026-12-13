package com.oneuibook.siren.next.lyrics

import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateMapOf
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.TrackId

/**
 * Each song's lyric timing as the user set it, kept (P4 4.1; it lasted only until the app closed before 0.0.10):
 *  - [shift]: Aa's ±0.25 s and "가사 여기서 시작" on the song's own lyrics. The lyrics' clock is the song's position less
 *    the shift. Kept as the old nudge (`lyr_off_<id>`, lyrics time = position + nudge, so nudge = −shift), within ±60 s;
 *  - [start]: where the singing starts in this recording for lyrics of another version ([LyricsBorrow]), marked by "가사
 *    여기서 시작" (`lyr_borrow_<id>`). Marking it clears the shift, which was relative to the old start (old setStartHere).
 * The keys are the old app's (a Spotify song by its own id), so a backup of 0.20.0's settings brings them along.
 * Read into the maps for the songs the player follows ([follow]); the screens read the maps (Compose state).
 */
class LyricOffsets(private val prefs: SharedPreferences) {
    val shift = mutableStateMapOf<TrackId, Long>()
    val start = mutableStateMapOf<TrackId, Long>()
    private val read = HashSet<TrackId>()

    /** The songs on screen and next: their kept values are read (main thread). */
    fun follow(ids: List<TrackId>) {
        for (id in ids) {
            if (!read.add(id)) continue
            val n = prefs.getLong(OFF + key(id), 0L)
            if (n != 0L) shift[id] = -n else shift.remove(id)
            val s = prefs.getLong(BORROW + key(id), -1L)
            if (s >= 0) start[id] = s else start.remove(id)
        }
    }

    /** The song's shift ([shift]'s value), 0 for none. */
    fun shiftOf(id: TrackId?): Long = id?.let { shift[it] } ?: 0L

    /** The start the user marked for another version's lyrics, −1 for none. */
    fun startOf(id: TrackId?): Long = id?.let { start[it] } ?: -1L

    fun setShift(id: TrackId, v: Long) {
        read += id
        val c = v.coerceIn(-MAX_NUDGE_MS, MAX_NUDGE_MS)
        if (c == 0L) { shift.remove(id); prefs.edit().remove(OFF + key(id)).apply() }
        else { shift[id] = c; prefs.edit().putLong(OFF + key(id), -c).apply() }
    }

    /** "The singing starts now" for another version's lyrics: the shift goes (old LyricsBorrow.setStartHere). */
    fun setStart(id: TrackId, positionMs: Long) {
        if (positionMs < 0) return
        read += id
        start[id] = positionMs; shift.remove(id)
        prefs.edit().putLong(BORROW + key(id), positionMs).remove(OFF + key(id)).apply()
    }

    /** Back to the guessed start, and no shift (old clearStart). */
    fun clearStart(id: TrackId) {
        read += id
        start.remove(id); shift.remove(id)
        prefs.edit().remove(BORROW + key(id)).remove(OFF + key(id)).apply()
    }

    companion object {
        const val OFF = "lyr_off_"
        const val BORROW = "lyr_borrow_"
        /** Old LyricsSync.MAX_NUDGE_MS. */
        const val MAX_NUDGE_MS = 60_000L

        /** The old app's key for a song: a Spotify song's own id; another source's whole id. */
        fun key(id: TrackId): String = if (id.source == Source.SPOTIFY) id.local else id.value
    }
}
