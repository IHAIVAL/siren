package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.browse.ShareLine

/** A stretch of a song, ms. */
data class Stretch(val fromMs: Long, val lenMs: Long)

/** Which part of the user's own song sounds in the film shared of it (docs/SHARE_SOUND_PLAN.md 4). Pure. */
object SharePart {
    /** A song's part, and the most of one with its lyrics. */
    const val SONG_MS = 30_000L
    const val MOST_MS = 60_000L
    /** Before the first line and after the last one: they go dim, and all come back. */
    const val BEFORE_MS = 900L
    const val AFTER_MS = 1_600L
    const val FADE_IN_MS = 300
    const val FADE_OUT_MS = 1_000
    /** From this far into the song on, where it plays now is where the user means. */
    private const val HEARD_MS = 5_000L
    /** A part begins with the line sung there, or with one this little before its loudest place; a line longer ago than [SUNG_MS] is over. */
    private const val PULL_MS = 5_000L
    private const val SUNG_MS = 10_000L
    /** A film weighs no more than about this, whatever its length. */
    private const val MOST_BYTES = 25_000_000L
    /** The sound's bits a second. */
    const val SOUND_BITS = 192_000

    /** From before the first of [lines] until after the last, in one piece, inside a song of [songMs] (0: not known); null: not all of them have times. */
    fun ofLines(lines: List<ShareLine>, songMs: Long): Stretch? {
        val sung = lines.map { it.sung ?: return null }.ifEmpty { return null }
        val from = (sung.minOf { it.startMs } - BEFORE_MS).coerceAtLeast(0)
        val to = (sung.maxOf { it.endMs } + AFTER_MS).let { if (songMs > 0) it.coerceAtMost(songMs) else it }
        return Stretch(from, to - from).takeIf { it.lenMs > 0 }
    }

    /** Where a song's part is without having to read it: [atMs], where it plays now (-1: it does not), from the line sung there ([starts]: every line's); null: at its loudest. */
    fun heard(atMs: Long, songMs: Long, starts: List<Long>): Stretch? =
        if (atMs <= HEARD_MS) null else within(pulled(atMs, starts, SUNG_MS), songMs)

    /** The part at the song's loudest place [atMs]; not known: at 30 % of the song. */
    fun loudest(atMs: Long?, songMs: Long, starts: List<Long>): Stretch = within(pulled(atMs ?: (songMs * 3 / 10), starts, PULL_MS), songMs)

    private fun pulled(at: Long, starts: List<Long>, by: Long): Long = starts.filter { it in (at - by)..at }.maxOrNull() ?: at

    /** (a song's last seconds: the part begins before them) */
    private fun within(from: Long, songMs: Long): Stretch =
        if (songMs <= 0) Stretch(from.coerceAtLeast(0), SONG_MS) else minOf(SONG_MS, songMs).let { n -> Stretch(from.coerceIn(0, songMs - n), n) }

    /** The bits a second for the pictures of a film of [ms], [bits] where there is room for them. */
    fun bits(bits: Int, ms: Long): Int = minOf(bits.toLong(), MOST_BYTES * 8 * 1000 / ms.coerceAtLeast(1) - SOUND_BITS).toInt()
}
