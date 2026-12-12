package com.oneuibook.siren.next.ytm

/**
 * Since 12-12 the fallback only: a song plays from YouTube's stream first ([YtmStream], user "직접받기"); when YouTube
 * gives no playable stream for it, this finds where else it plays (the search page's YouTube Music chip): the same song on this phone,
 * else on Spotify, found with [YtmMatch] (Spotify: the strict search, then looser ones, [YtmMatch.spotifyQueries]). YouTube Music itself is never played: no stream, no player request, no
 * cookie or sign-in, no hidden WebView (CLAUDE.md "하지 않는 것", roadmap 5.2). When no source has the song, [Result.Missing]
 * says why, and the search page shows that under the row.
 *
 * The phone is asked first (no network, no Spotify budget), then Spotify. Apple Music is not asked: its search runs in
 * its WebView, which this hand-off does not start.
 */
object YtmHandoff {
    /** One song another source has: its id there (a phone song's track id, a Spotify uri), its name and length. */
    data class Candidate(val id: String, val title: String, val artist: String, val durationMs: Long)

    /** Why nothing plays. */
    enum class Miss {
        /** Not a song or video (an album, artist or playlist), or a video whose title held no song name. */
        NOT_A_SONG,
        /** Looked for on the phone and on Spotify, and neither had it. */
        NOT_FOUND,
        /** Not on the phone (or the phone's music not allowed) and Spotify signed out, so nowhere else to look. */
        SIGNED_OUT,
        /** Not on the phone, and Spotify's search failed (no connection, a wait, the day's budget). */
        SPOTIFY_FAILED,
    }

    sealed interface Result {
        data class Local(val id: String) : Result
        data class Spotify(val uri: String) : Result
        data class Missing(val why: Miss) : Result
    }

    /**
     * Finds [item] elsewhere. [local]: the phone's songs to look among (null when the music permission is off or the
     * library is not read); [spotify]: Spotify's tracks for a search text (throws when the search fails), asked only
     * when [spotifySignedIn]. Blocking (Spotify): call off the main thread.
     */
    fun find(
        item: YtmItem,
        local: List<Candidate>?,
        spotifySignedIn: Boolean,
        spotify: (String) -> List<Candidate>,
        sameSong: (String?, String?, String?, String?) -> Boolean,
    ): Result {
        val w = YtmMatch.wanted(item) ?: return Result.Missing(Miss.NOT_A_SONG)
        if (local != null) {
            YtmMatch.pickAllowingNamedApart(w, local, { it.title }, { it.artist }, { it.durationMs }, sameSong)
                ?.let { return Result.Local(it.id) }
        }
        if (!spotifySignedIn) return Result.Missing(Miss.SIGNED_OUT)
        // strict first, then looser texts for an artist Spotify names otherwise (아이유 / IU): at most three searches
        for (q in YtmMatch.spotifyQueries(w)) {
            val found = try {
                spotify(q)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e // the row's job was cancelled (the page left): not Spotify's failure
            } catch (e: Exception) {
                return Result.Missing(Miss.SPOTIFY_FAILED)
            }
            YtmMatch.pickAllowingNamedApart(w, found, { it.title }, { it.artist }, { it.durationMs }, sameSong)
                ?.let { return Result.Spotify(it.id) }
        }
        return Result.Missing(Miss.NOT_FOUND)
    }
}
