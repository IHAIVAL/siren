package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Shown
import com.oneuibook.siren.next.state.Track

/**
 * A lyric line as a picture to share has it: what is sung, its translation, and when it is sung (null: lyrics without times).
 * [right]: the other singer's side, as on the lyrics page ([LyricsTimeline.Shown.right]); [behind]: the background vocals under it.
 */
data class ShareLine(val text: String, val trans: String? = null, val sung: ShareSung? = null, val right: Boolean = false, val behind: String? = null) {
    companion object {
        /** Some of [lines] on each side. */
        fun duet(lines: List<ShareLine>) = lines.any { it.right } && lines.any { !it.right }
        /** [lines] as they stand together: a duet as on the page; all on one side: as any song's, on the left and without background vocals. */
        fun together(lines: List<ShareLine>) = if (duet(lines)) lines else lines.map { it.copy(right = false, behind = null) }
    }
}

/** A line's own time in the song: its letters are sung from [startMs] on, piece by piece ([LyricsTimeline.Shown.spans]); it is over at [endMs]. */
data class ShareSung(val startMs: Long, val spans: List<LyricsTimeline.Span>, val endMs: Long = spans.lastOrNull()?.endMs ?: startMs)

/**
 * What the share sheet is up for (docs/LYRICS_SHARE_PLAN.md; the phone's share/ShareScreen, the PC's desktop/…/share/ShareWindow).
 * A song's lyrics: [lines] to choose from, [at] the one chosen as it opens (-1: none). A song, album or playlist: no
 * lines, [link] what is sent without a picture, and with one. [track]: the song, for the cover the player shows it with.
 * [song]: the song shared, playing or not, for the clip the player shows with it (docs/SHARE_CLIP_PLAN.md); null: not a song.
 * [file]: the user's own file it is, read on this device: its sound and the file can go too (docs/SHARE_SOUND_PLAN.md).
 * Null for any other song: Spotify's and YouTube Music's sound goes into nothing that is shared.
 */
class ShareJob(
    val title: String, val artist: String, val artUrl: String?, val track: Track? = null,
    val lines: List<ShareLine> = emptyList(), val at: Int = -1, val link: String = "", val song: Track? = null,
    file: LocalSong? = null,
) {
    /** (YouTube Music's songs have the same player, but are no files; one lent by another of the user's devices is read there, not here) */
    val file: LocalSong? = file?.takeIf { it.ytm == null && it.lender == null }

    companion object {
        /** The most lines on a picture (5 until the user's "좀 늘려줘", 12-25): as many as a story holds in every look, translations too, at letters still read. */
        const val MOST = 8

        /** [words]' lines that can go on a picture: the lyrics page's, no credits, notes or blanks. (Not the preview's: it knows no sides, user 12-26 "공유할때 좌우로 안떠".) */
        fun rows(words: Lyrics): List<Shown> = LyricsTimeline.shown(words, sing = false, preview = false).filter { !it.credit }

        /** The longest a line is taken to last where only its start is known and the next one is far. */
        private const val LINE_MS = 4_500L

        /** [t]'s lyrics [words], the line [at] of their [rows] chosen. [late]: how much later than the lyrics say the song has them ([com.oneuibook.siren.next.lyrics.LyricOffsets.shift]). [file]: as the class's. */
        fun lyrics(t: Track, words: Lyrics, at: Int, late: Long = 0, file: LocalSong? = null) =
            ShareJob(t.title, t.artist, t.artUrl, t, rows(words).map { ShareLine(it.text, it.caption, sung(it, late), it.right, it.behind?.text) }, at, song = t, file = file)

        private fun sung(l: Shown, late: Long): ShareSung? {
            val last = l.spans.lastOrNull()?.takeIf { l.startMs >= 0 } ?: return null
            // (its last word may be held on to until the line is over)
            val end = maxOf(last.endMs, minOf(l.endMs, l.startMs + LINE_MS))
            return ShareSung(l.startMs + late, if (late == 0L) l.spans else l.spans.map { it.copy(startMs = it.startMs + late, endMs = it.endMs + late) }, end + late)
        }

        /** The row sung at [posMs] (as [Lyrics.lineAt]); -1 before the first and for lyrics without times. */
        fun sung(rows: List<Shown>, posMs: Long): Int = rows.indexOfLast { it.startMs in 0..posMs + 80 }

        /** The one of [rows] that stands as line [i] on the lyrics [page]; -1 for a credit line. */
        fun rowOf(rows: List<Shown>, page: List<Shown>, i: Int): Int {
            val line = page.getOrNull(i)?.takeIf { !it.credit } ?: return -1
            val n = page.take(i).count { !it.credit }
            return if (rows.getOrNull(n)?.text == line.text) n else rows.indexOfFirst { it.text == line.text }
        }
    }
}
