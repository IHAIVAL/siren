package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.ytm.YtmFallback

/**
 * The top result's card when YouTube Music puts a user's upload first (the search set 01-02: "방탄소년단 봄날" showed a
 * stranger's "[MP3] BTS (방탄소년단) – 봄날 (Spring Day)" over BTS' own, which was in the same answer). Nothing is asked for it.
 */
internal object SearchOwn {
    /**
     * The artist's own recording among [rows] of the song that [top], an upload by a user, says it is: the upload's title
     * has the recording's title and artist in it. [top] itself when there is none, when it is no upload, and when [q]
     * asks for a version (live, cover, lyrics …) the recording is not. A song's own audio comes before a video.
     */
    fun of(q: String, top: Hit, rows: List<Hit>): Hit {
        val said = top.ytm?.takeIf { it.videoType.endsWith("_UGC") }?.title ?: return top
        val name = SongName(said, "")
        return rows.filter { h ->
            val y = h.ytm
            y != null && (y.official || y.videoType.endsWith("_ATV")) && name.says(title(y.title)) && artists(y.artist).any(name::says) &&
                !YtmFallback.otherVersion(said + " " + q, y.title) && !YtmFallback.otherVersion(y.title, q)
        }.minByOrNull { if (it.ytm!!.videoType.endsWith("_ATV")) 0 else 1 } ?: top
    }

    private val BRACKETS = Regex("[(（\\[]([^)）\\]]*)[)）\\]]")
    /** A title without what stands in brackets. */
    private fun title(t: String) = BRACKETS.replace(t, " ").trim().ifEmpty { t }
    private val AND = Regex("\\s*(?:,|&| 및 )\\s*")
    /** "비비 (BIBI)": either name; of several artists, any. */
    private fun artists(a: String) = BRACKETS.findAll(a).map { it.groupValues[1] }.toList() + title(a).split(AND)
}
