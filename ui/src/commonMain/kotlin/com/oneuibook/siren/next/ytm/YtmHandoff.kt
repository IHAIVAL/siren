package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray

/**
 * Since 12-12 the fallback only: a song plays from YouTube's stream first ([YtmStream], user "직접받기"); when YouTube
 * gives no playable stream for it, this finds where else it plays (the search page's YouTube Music chip): the same song on this phone,
 * else on Spotify, found with [YtmMatch] (Spotify: the strict search, then looser ones, [YtmMatch.spotifyQueries]). YouTube Music itself is never played: no stream, no player request, no
 * cookie or sign-in, no hidden WebView (CLAUDE.md "하지 않는 것", roadmap 5.2). When no source has the song, [Result.Missing]
 * says why, and the search page shows that under the row.
 *
 * Where it is looked for first is the user's order ([com.oneuibook.siren.next.playback.PlayOrder]); what was found before
 * is not looked for again.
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
     * Finds [item] elsewhere, on the sources of [order] one after the other. [local]: the phone's songs to look among (null
     * when the music permission is off or the library is not read); [spotify]: Spotify's tracks for a search text (throws
     * when the search fails), asked only when [spotifySignedIn]; [known]: the song it was found to be before, as a
     * [Candidate.id]; [rejected]: the player's ids the user said are not it. Blocking (Spotify): call off the main thread.
     */
    fun find(
        item: YtmItem,
        local: List<Candidate>?,
        spotifySignedIn: Boolean,
        order: List<Source>,
        known: (Source) -> String? = { null },
        rejected: (String) -> Boolean = { false },
        spotify: (String) -> List<Candidate>,
    ): Result {
        val w = YtmMatch.wanted(item) ?: return Result.Missing(Miss.NOT_A_SONG)
        fun pick(l: List<Candidate>) = YtmMatch.pickAllowingNamedApart(w, l.filter { !rejected(playerId(it.id)) }, { it.title }, { it.artist }, { it.durationMs })
        var failed = false
        for (s in order) when (s) {
            Source.LOCAL -> if (local != null) {
                (known(s)?.takeIf { id -> local.any { it.id == id } } ?: pick(local)?.id)?.let { return Result.Local(it) }
            }
            Source.SPOTIFY -> if (spotifySignedIn) {
                known(s)?.let { return Result.Spotify(it) }
                // strict first, then looser texts for an artist Spotify names otherwise (아이유 / IU): at most three searches
                for (q in YtmMatch.spotifyQueries(w)) {
                    val found = try {
                        spotify(q)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e // the row's job was cancelled (the page left): not Spotify's failure
                    } catch (e: Exception) {
                        failed = true
                        break
                    }
                    pick(found)?.let { return Result.Spotify(it.id) }
                }
            }
            Source.YTM -> {}
        }
        return Result.Missing(if (!spotifySignedIn) Miss.SIGNED_OUT else if (failed) Miss.SPOTIFY_FAILED else Miss.NOT_FOUND)
    }

    /** The player's id of a [Candidate]: "spotify:track:x" is "spotify:x" there. */
    fun playerId(id: String): String = if (id.startsWith(TRACK)) "spotify:" + id.removePrefix(TRACK) else id

    /** A Spotify search's tracks. */
    fun candidates(a: JSONArray?): List<Candidate> = (0 until (a?.length() ?: 0)).mapNotNull { i ->
        Items.item(a?.optJSONObject(i))?.let { Candidate(it.uri, it.title, it.subtitle, it.durationMs) }
    }

    private const val TRACK = "spotify:track:"
}
