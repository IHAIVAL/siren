package com.oneuibook.siren.next.playlist

import android.content.SharedPreferences
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.core.ffi.SeenLikes
import com.oneuibook.siren.next.core.ffi.LikeService
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Companion.PREF_LIKES_TAKEN
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Companion.SRC_SPOTIFY
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Companion.SRC_YTM
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.LikedList
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmLibrary
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The likes given in Spotify's and YouTube Music's own apps, taken into the app's likes (docs/UNIFIED_MODE_PLAN.md §4.4).
 * They only come in (user 12-13 "빼지 않음"): a like taken back there stays here, and one taken back here does not return
 * with a list the service has not changed yet. Spotify's come with the list the ✓ reads anyway, no request of their own;
 * YouTube Music's are read for the unified mode ([ytmDue]).
 *
 * Not on the main thread.
 */
class LikesIn(
    dir: File,
    private val prefs: SharedPreferences,
    private val playlists: UnifiedPlaylists,
    /** YouTube Music's liked songs now; null when signed out. */
    private val ytm: () -> YtmLibrary.Read?,
    /** Tells of a song's uri whether its like was taken back in the app and its service was not told of it yet. */
    private val takenBack: () -> (String) -> Boolean,
    /** Whether the app's take-backs go to Spotify at all. */
    private val sends: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
) {
    companion object {
        /** When YouTube Music's likes were last read. */
        const val PREF_YTM_AT = "likes_ytm_at"
        const val YTM_MS = 24 * 3_600_000L
        /** The same while the likes are on the screen. */
        const val YTM_SHOWN_MS = 10 * 60_000L
    }

    private val seen by lazy { SeenLikes.open(dir.absolutePath.wire()) }
    private val reading = AtomicBoolean(false)

    /** Spotify's liked songs as just read ([com.oneuibook.siren.next.browse.LikedSongs.onWhole]); how many came in. */
    fun spotify(tracks: List<JSONObject>): Int {
        val songs = tracks.mapNotNull { o ->
            Entry.fromItem(Items.item(o))?.copy(isrc = o.optJSONObject("external_ids")?.optString("isrc").orEmpty())
        }
        val taken = prefs.getBoolean(PREF_LIKES_TAKEN, false)
        // (the first list kept, by an app that never told Spotify of a take-back: which of its songs those are is not known)
        val unsure = taken && !sends() && !seen.knows(SRC_SPOTIFY)
        val n = take(SRC_SPOTIFY, songs, tracks.size < LikedList.MAX, taken, if (unsure) { _ -> true } else takenBack())
        if (!taken) prefs.edit().putBoolean(PREF_LIKES_TAKEN, true).apply()
        return n
    }

    fun ytmDue(shown: Boolean): Boolean = now() - prefs.getLong(PREF_YTM_AT, 0L) !in 0L until (if (shown) YTM_SHOWN_MS else YTM_MS)

    /** YouTube Music's liked songs are read and come in; how many did. Nothing when they can't be read. */
    fun ytm(): Int {
        if (!reading.compareAndSet(false, true)) return 0
        try {
            val r = runCatching { ytm.invoke() }.getOrNull() ?: return 0
            val n = take(SRC_YTM, r.rows.mapNotNull { Entry.fromItem(Ytm.item(it)) }, r.whole, false, takenBack())
            prefs.edit().putLong(PREF_YTM_AT, now()).apply()
            return n
        } finally {
            reading.set(false)
        }
    }

    private fun take(source: String, songs: List<Entry>, whole: Boolean, taken: Boolean, held: (String) -> Boolean): Int =
        playlists.takeLikes(LikeService(source, songs.map { it.wire() }, whole, taken,
            songs.filter { held(it.uri) }.mapNotNull { it.trackId()?.value?.wire() }), seen)

    /** Signed out of Spotify: the next account's liked songs are another list. */
    fun spotifyOut() = seen.forget(SRC_SPOTIFY)

    fun ytmOut() {
        seen.forget(SRC_YTM)
        prefs.edit().remove(PREF_YTM_AT).apply()
    }
}
