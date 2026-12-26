package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.DeezerHit
import com.oneuibook.siren.next.core.ffi.IsrcFrom
import com.oneuibook.siren.next.core.ffi.IsrcSearch
import com.oneuibook.siren.next.core.ffi.deezerAllowed
import com.oneuibook.siren.next.core.ffi.deezerByLength
import com.oneuibook.siren.next.core.ffi.deezerByLengthPick
import com.oneuibook.siren.next.core.ffi.deezerPick
import com.oneuibook.siren.next.core.wire
import org.json.JSONObject
import java.io.File

/**
 * A song's ISRC for Apple Music's lyrics (2.0.0 b68 item 8, plan L1; user 12-07 23:58 KST "ㅇㅇ", with the new host
 * api.deezer.com): what the app already has at hand comes first ([AppleTtml]'s `isrcOf`); else Deezer's public search
 * (no key, no sign-in; only the title and the artist are sent). A hit is this recording when its artist matches, its
 * length is within 2 s of the track's and its title is the track's or that title in another script (the lyrics server and
 * Deezer keep some Japanese songs under romanized titles, "hanauranai" for 花占い). The Spotify developer API is never asked.
 *
 * What was found is kept per song in [file] (files/, so the song keeps it); "Deezer answered, nothing fits" for
 * three days. A request that failed (no answer, an error answer) is not kept. (core/siren-lyrics, find/isrc.rs)
 */
class IsrcFind(http: LyricsHttp, file: File?, clock: (() -> Long)? = null) {
    internal val core = IsrcSearch.open(LyricsHttp.net(http), file?.path?.wire(), MAX_SONGS.toUInt(), clock?.let(::ticking))

    /** Where an ISRC came from, for the self-test line (L6). */
    enum class From { KEPT, SAVED, DEEZER, NONE }

    /** [isrc] null: none; [why]: when none, what Deezer's answer came to ("no answer", "no artist + length match"). */
    data class Got(val isrc: String?, val from: From, val why: String = "")

    /**
     * What is kept for the song [key]: its ISRC, [NONE] for Deezer's recent "nothing fits", null for nothing kept. Never
     * asks. (b84: the "" a search by title alone kept before is not taken: such a song is searched again.)
     */
    fun saved(key: String): String? = core.saved(key.wire())

    /** What is kept for the song [key] goes: the next [find] asks again. */
    fun forget(key: String) = core.forget(key.wire())

    /** The song's ISRC: kept, else Deezer's search (this asks the network: a worker thread). */
    fun find(q: LyricsQuery): Got = core.find(q.wire()).let { g ->
        Got(g.isrc, when (g.from) { IsrcFrom.KEPT -> From.KEPT; IsrcFrom.SAVED -> From.SAVED; IsrcFrom.DEEZER -> From.DEEZER; IsrcFrom.NONE -> From.NONE }, g.why)
    }

    /** One search item. */
    data class Hit(val id: Long, val title: String, val artist: String, val durationMs: Long, val isrc: String?)

    companion object {
        const val FILE = "lyrics_isrc.json"
        const val MAX_SONGS = 5000

        /** What is kept for "Deezer answered, nothing fits". */
        const val NONE = "-"

        /** Deezer's search for [artist]'s recordings within 2 s of [durationMs]. */
        fun byLength(artist: String, durationMs: Long): String = deezerByLength(artist.wire(), durationMs)

        /** https, Deezer's host exactly, no user part, the default port. */
        fun allowed(url: String?): Boolean = deezerAllowed(url.wire())

        /** From the artist-and-length search (b84): the one recording whose length is nearest the track's; none when two are about as near. */
        fun byLengthPick(o: JSONObject, q: LyricsQuery): Hit? = deezerByLengthPick(o.toString().wire(), q.wire())?.app()

        /** The hit that is this recording: the artist matches and the length is within 2 s; a matching title first. */
        fun pick(o: JSONObject, q: LyricsQuery): Hit? = deezerPick(o.toString().wire(), q.wire())?.app()

        private fun DeezerHit.app() = Hit(id, title, artist, durationMs, isrc)
    }
}
