package com.oneuibook.siren.next.ytm

/**
 * A YouTube Music song handed to a source that can play it (user 12-11: YouTube Music is browsed, never played). The
 * song is looked up by title and first artist on Spotify, Apple Music or the phone, the way a shared playlist's song is
 * found in another source (MixedQueue.Backend.findOnSpotify / findLocal, UnifiedPlaylists.sameSong). Nothing here
 * fetches or plays YouTube audio.
 */
object YtmMatch {
    /** What to look for: the song as another source would name it. */
    data class Wanted(val title: String, val artist: String, val durationMs: Long, val videoId: String)

    /** Both lengths known and further apart than this: another recording (a live take, an extended mix). */
    const val LENGTH_SLACK_MS = 15_000L

    /** Bracketed tags a video title carries that a song title does not. */
    private val VIDEO_TAG = Regex(
        "\\s*[(\\[【]\\s*(?:official|lyrics?|audio|m/?v|music video|visuali[sz]er|performance video|special video|" +
            "뮤직\\s?비디오|가사|공식)[^)\\]】]*[)\\]】]", RegexOption.IGNORE_CASE)
    private val TRAILING_MV = Regex("\\s+(?:M/?V|MV|Official (?:Music )?Video|Lyric Video)\\s*$", RegexOption.IGNORE_CASE)

    /** What to look for, or null for an album, artist or playlist. A video's title loses its MV tags and "Artist - ". */
    fun wanted(item: YtmItem): Wanted? {
        if (!item.playable) return null
        var title = item.title.trim()
        var artist = item.artist.trim()
        if (item.kind == YtmKind.VIDEO) {
            val (t, a) = cleanVideoTitle(title, artist)
            title = t; artist = a
        }
        if (title.isEmpty()) return null
        return Wanted(title, artist, item.durationMs, item.id)
    }

    /**
     * "IU 'Love wins all' MV" / "[MV] IU(아이유) _ Celebrity" / "IVE - LOVE DIVE (Official Video)": the song's own title,
     * and the artist from before the dash when the channel name did not give one that the title starts with.
     */
    fun cleanVideoTitle(title: String, channel: String): Pair<String, String> {
        var t = title.replace(VIDEO_TAG, " ").replace(TRAILING_MV, "").trim()
        var artist = channel
        val sep = Regex("\\s+[-_–—|]\\s+").find(t)
        if (sep != null) {
            val left = t.substring(0, sep.range.first).trim()
            val right = t.substring(sep.range.last + 1).trim()
            if (left.isNotEmpty() && right.isNotEmpty()) {
                // the channel is often a label ("starshipTV"): the part before the dash names the artist
                if (artist.isEmpty() || !loose(left).contains(loose(artist.substringBefore(' ')))) artist = left
                t = right
            }
        }
        // IU 'Love wins all': the title in quotes, the artist before it (a channel name is often a label's)
        Regex("(?:^|\\s)['‘“\"]([^'’”\"]{2,})['’”\"](?:\\s|$)").find(t)?.let { m ->
            val before = t.substring(0, m.range.first).trim()
            if (before.isNotEmpty()) artist = before
            t = m.groupValues[1].trim()
        }
        return t.replace(Regex("\\s{2,}"), " ").trim() to artist.trim()
    }

    private fun loose(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** The first artist only, as SirenApp's Spotify lookup splits it. */
    fun firstArtist(artist: String): String = artist.split(Regex("\\s*[,&;/]\\s*"))[0].trim()

    /** Spotify's search text for the song (the same form as SirenApp.findOnSpotify without an ISRC). */
    fun spotifyQuery(w: Wanted): String = "track:\"" + w.title + "\" artist:\"" + firstArtist(w.artist) + "\""

    /**
     * Spotify's search texts, tried in order until one finds the song: the strict form, then "title artist", then the
     * title alone. The looser two are for an artist Spotify names otherwise (아이유 / IU), whose song the strict
     * form misses; a song found by them is taken only as [acceptsNamedApart] allows.
     */
    fun spotifyQueries(w: Wanted): List<String> {
        val loose = (w.title + " " + firstArtist(w.artist)).trim()
        return listOf(spotifyQuery(w), loose, w.title.trim()).distinct()
    }

    /** Apple Music's catalogue search term. */
    fun appleTerm(w: Wanted): String = (w.title + " " + firstArtist(w.artist)).trim()

    /**
     * Whether a candidate from another source is this song: [sameSong] (UnifiedPlaylists.sameSong in the app) on title
     * and artist, and lengths within [LENGTH_SLACK_MS] when both are known.
     */
    fun accepts(
        w: Wanted, title: String, artist: String, durationMs: Long,
        sameSong: (String?, String?, String?, String?) -> Boolean,
    ): Boolean {
        if (!sameSong(w.title, w.artist, title, artist)) return false
        if (w.durationMs > 0 && durationMs > 0 && kotlin.math.abs(w.durationMs - durationMs) > LENGTH_SLACK_MS) return false
        return true
    }

    /** Same title and lengths this close: the same song though the artists are named apart (아이유 / IU). */
    const val NAMED_APART_SLACK_MS = 3_000L

    /**
     * Whether a candidate whose artist does not match is still this song: the same title as [sameSong] compares titles,
     * and both lengths known and within [NAMED_APART_SLACK_MS]. An unknown length is not taken on the title alone.
     */
    fun acceptsNamedApart(
        w: Wanted, title: String, durationMs: Long,
        sameSong: (String?, String?, String?, String?) -> Boolean,
    ): Boolean {
        // the same placeholder artist on both sides: sameSong then compares the titles only, as it normalises them
        if (!sameSong(w.title, TITLE_ONLY, title, TITLE_ONLY)) return false
        return w.durationMs > 0 && durationMs > 0 && kotlin.math.abs(w.durationMs - durationMs) <= NAMED_APART_SLACK_MS
    }

    private const val TITLE_ONLY = "a"

    /**
     * [pick], else the first candidate that [acceptsNamedApart]: a song with the same title and nearly the same length
     * whose artist another source spells otherwise. Null when neither: the caller then says it was not found.
     */
    fun <T> pickAllowingNamedApart(
        w: Wanted, candidates: List<T>, title: (T) -> String, artist: (T) -> String, durationMs: (T) -> Long,
        sameSong: (String?, String?, String?, String?) -> Boolean,
    ): T? = pick(w, candidates, title, artist, durationMs, sameSong)
        ?: candidates.firstOrNull { acceptsNamedApart(w, title(it), durationMs(it), sameSong) }

    /** The first candidate that [accepts] (each as title, artist, length), or null: the caller then says it was not found. */
    fun <T> pick(
        w: Wanted, candidates: List<T>, title: (T) -> String, artist: (T) -> String, durationMs: (T) -> Long,
        sameSong: (String?, String?, String?, String?) -> Boolean,
    ): T? = candidates.firstOrNull { accepts(w, title(it), artist(it), durationMs(it), sameSong) }
}
