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
    /** A song's timing was set HERE: the Drive sync sends it (Siren 링크 L3b). */
    @Volatile var changed: ((TrackId) -> Unit)? = null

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

    /** The settings were put in from outside (a backup): [ids]' values are read again, the others' when they are followed. */
    fun again(ids: List<TrackId>) { shift.clear(); start.clear(); read.clear(); follow(ids) }

    /** The song's shift ([shift]'s value), 0 for none. */
    fun shiftOf(id: TrackId?): Long = id?.let { shift[it] } ?: 0L

    /** The start the user marked for another version's lyrics, −1 for none. */
    fun startOf(id: TrackId?): Long = id?.let { start[it] } ?: -1L

    fun setShift(id: TrackId, v: Long) {
        read += id
        val c = v.coerceIn(-MAX_NUDGE_MS, MAX_NUDGE_MS)
        if (c == 0L) { shift.remove(id); prefs.edit().remove(OFF + key(id)).apply() }
        else { shift[id] = c; prefs.edit().putLong(OFF + key(id), -c).apply() }
        changed?.invoke(id)
    }

    /** "The singing starts now" for another version's lyrics: the shift goes (old LyricsBorrow.setStartHere). */
    fun setStart(id: TrackId, positionMs: Long) {
        if (positionMs < 0) return
        read += id
        start[id] = positionMs; shift.remove(id)
        prefs.edit().putLong(BORROW + key(id), positionMs).remove(OFF + key(id)).apply()
        changed?.invoke(id)
    }

    /** Back to the guessed start, and no shift (old clearStart). */
    fun clearStart(id: TrackId) {
        read += id
        start.remove(id); shift.remove(id)
        prefs.edit().remove(BORROW + key(id)).remove(OFF + key(id)).apply()
        changed?.invoke(id)
    }

    // ---- Siren 링크 L3b: the Drive sync's side (any thread: the kept values; [onMain] puts the shown ones right)

    /** The song's kept shift (as [shift]) and start (−1: none). */
    fun kept(id: TrackId): Pair<Long, Long> = -prefs.getLong(OFF + key(id), 0L) to prefs.getLong(BORROW + key(id), -1L)

    /** Another device's timing for the song; not [changed]. */
    fun putKept(id: TrackId, shiftMs: Long, startMs: Long, onMain: (Runnable) -> Unit) {
        val c = shiftMs.coerceIn(-MAX_NUDGE_MS, MAX_NUDGE_MS)
        val e = prefs.edit()
        if (c == 0L) e.remove(OFF + key(id)) else e.putLong(OFF + key(id), -c)
        if (startMs >= 0) e.putLong(BORROW + key(id), startMs) else e.remove(BORROW + key(id))
        e.apply()
        onMain(Runnable {
            if (id !in read) return@Runnable
            if (c != 0L) shift[id] = c else shift.remove(id)
            if (startMs >= 0) start[id] = startMs else start.remove(id)
        })
    }

    /** Every song with a timing kept here (the first sync reads them all). */
    fun keptIds(): List<TrackId> = prefs.all.keys.mapNotNull { k ->
        val s = when { k.startsWith(OFF) -> k.removePrefix(OFF); k.startsWith(BORROW) -> k.removePrefix(BORROW); else -> return@mapNotNull null }
        runCatching { if (':' in s) TrackId(s) else TrackId.of(Source.SPOTIFY, s) }.getOrNull()
    }.distinct()

    companion object {
        const val OFF = "lyr_off_"
        const val BORROW = "lyr_borrow_"
        /** Old LyricsSync.MAX_NUDGE_MS. */
        const val MAX_NUDGE_MS = 60_000L

        /** The old app's key for a song: a Spotify song's own id; another source's whole id. */
        fun key(id: TrackId): String = if (id.source == Source.SPOTIFY) id.local else id.value
    }
}
