package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.ffi.Candidate
import com.oneuibook.siren.next.core.ffi.ytmAppleTerm
import com.oneuibook.siren.next.core.ffi.ytmPick
import com.oneuibook.siren.next.core.ffi.ytmPickAllowingNamedApart
import com.oneuibook.siren.next.core.ffi.ytmSpotifyQueries
import com.oneuibook.siren.next.core.ffi.ytmWanted
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.core.ffi.Wanted as CoreWanted

/**
 * A YouTube Music song handed to a source that can play it (user 12-11: YouTube Music is browsed, never played). The
 * song is looked up by title and first artist on Spotify, Apple Music or the phone, the way a shared playlist's song is
 * found in another source (MixedQueue.Backend.findOnSpotify / findLocal, [UnifiedPlaylists.sameSong]). Nothing here
 * fetches or plays YouTube audio. The rules are the core's (core/siren-match, ytm.rs).
 */
object YtmMatch {
    /** What to look for: the song as another source would name it. */
    data class Wanted(val title: String, val artist: String, val durationMs: Long, val videoId: String)

    /** What to look for, or null for an album, artist or playlist. A video's title loses its MV tags and "Artist - ". */
    fun wanted(item: YtmItem): Wanted? = if (!item.playable) null else
        ytmWanted(item.kind == YtmKind.VIDEO, item.title.wire(), item.artist.wire(), item.durationMs)?.let { Wanted(it.title, it.artist, it.durationMs, item.id) }

    /**
     * Spotify's search texts, tried in order until one finds the song: the strict form, then "title artist", then the
     * title alone. The looser two are for an artist Spotify names otherwise (아이유 / IU), whose song the strict
     * form misses; a song found by them is taken only as [pickAllowingNamedApart] allows.
     */
    fun spotifyQueries(w: Wanted): List<String> = ytmSpotifyQueries(w.wire())

    /** Apple Music's catalogue search term. */
    fun appleTerm(w: Wanted): String = ytmAppleTerm(w.wire())

    /**
     * [pick], else the first candidate with the same title and nearly the same length (both known, within 3 s): a song
     * whose artist another source spells otherwise. Null when neither: the caller then says it was not found.
     */
    fun <T> pickAllowingNamedApart(w: Wanted, candidates: List<T>, title: (T) -> String, artist: (T) -> String, durationMs: (T) -> Long): T? =
        ytmPickAllowingNamedApart(w.wire(), candidates.map { Candidate(title(it).wire(), artist(it).wire(), durationMs(it)) })?.let { candidates[it.toInt()] }

    /**
     * The first candidate that is this song: the same title and artist ([UnifiedPlaylists.sameSong]) and lengths within
     * 15 s when both are known. Null when there is none.
     */
    fun <T> pick(w: Wanted, candidates: List<T>, title: (T) -> String, artist: (T) -> String, durationMs: (T) -> Long): T? =
        ytmPick(w.wire(), candidates.map { Candidate(title(it).wire(), artist(it).wire(), durationMs(it)) })?.let { candidates[it.toInt()] }

    private fun Wanted.wire() = CoreWanted(title.wire(), artist.wire(), durationMs)
}
