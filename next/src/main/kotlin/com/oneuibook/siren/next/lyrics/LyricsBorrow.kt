package com.oneuibook.siren.next.lyrics

/**
 * Borrowed timing (old LyricsBorrow, user 12-01 "같은 노래인데 라이브 버전이면 시작부만 맞추면 엥간한건 맞고든"): synced
 * lyrics of another version of the song (another length: the loose lookup [Loose], or picked by hand) are shown timed for
 * this recording, not as they are:
 *  - the first sung line is moved to where this recording's singing is guessed to start ([guessStartMs]: half the extra
 *    length later, user 12-02 "/2로", at most [GUESS_MAX_MS]) or, once the user said so while listening ("가사 여기서
 *    시작"), to where it really starts (kept per song, `lyr_borrow_<id>`, [LyricOffsets]);
 *  - the lines after it keep the other version's spacing, scaled by the ratio of the two lengths only for sped-up /
 *    slowed / nightcore versions ([isSpeedVersion]); other versions by the ratio of the two tempos when both are known
 *    and differ by 2 % or more ([rateFromBpm]);
 *  - the per-song nudge (Aa's ±0.25 s) still applies on top;
 *  - the shown lyrics start with a note that the timing is approximate.
 * Nothing here listens to the audio: Spotify's audio never reaches the app.
 */
object LyricsBorrow {
    /** The guessed start moves the first line later by this share of the extra length (user 12-02, "/2로")… */
    const val GUESS_SHARE = 2
    /** …and by no more than this. */
    const val GUESS_MAX_MS = 10_000L
    /** "The singing starts now" is pressed about this late: the first line is put this much earlier. */
    const val REACTION_MS = 250L
    /** Same recording when the two lengths are this close (old LyricsSearch.SAME_LENGTH_MS, the strict lookups' limit). */
    const val SAME_LENGTH_MS = 4500L
    /** Old LyricsSync's rate limits and the shortest length a rate is taken from. */
    const val MIN_RATE = 0.5
    const val MAX_RATE = 2.0
    const val MIN_SPAN_MS = 30_000L

    private val SPEED = Regex("(?i)\\b(sped\\s?up|speed\\s?up|slowed|nightcore|daycore)\\b|배속|倍速")

    /** A version played faster or slower than the original: its lyrics are scaled by the two lengths. */
    fun isSpeedVersion(title: String?): Boolean = title != null && SPEED.containsMatchIn(title)

    /** Another recording: both lengths known and further apart than [SAME_LENGTH_MS] (old isLooseLength, but known). */
    fun otherLength(trackDurationMs: Long, srcDurationMs: Long): Boolean =
        trackDurationMs > 0 && srcDurationMs > 0 && Math.abs(trackDurationMs - srcDurationMs) > SAME_LENGTH_MS

    /** Old LyricsSearch.isLooseLength: not known to be the same recording (an unknown length counts as another). */
    fun isLooseLength(trackDurationMs: Long, srcDurationMs: Long): Boolean =
        !(trackDurationMs > 0 && srcDurationMs > 0 && Math.abs(trackDurationMs - srcDurationMs) <= SAME_LENGTH_MS)

    /** Index of the first line that is sung (not blank, not a credit line), or -1. */
    fun firstSung(r: Lyrics?): Int {
        if (r == null) return -1
        for (i in r.lines.indices) {
            val l = r.lines[i]
            if (l.text.isBlank() || l.credit || l.startMs < 0) continue
            return i
        }
        return -1
    }

    /**
     * Where this recording's first sung line is guessed to start: the other version's first line time plus half the extra
     * length (at most [GUESS_MAX_MS]); a shorter recording or an unknown length keeps the other version's time. At [rate]
     * (lyrics seconds per playback second) the other version's times and length are first put on this recording's clock.
     */
    fun guessStartMs(firstMs: Long, srcDurationMs: Long, trackDurationMs: Long, rate: Double = 1.0): Long {
        val k = if (rate.isNaN() || rate <= 0.0) 1.0 else rate
        val first = Math.round(firstMs / k)
        if (srcDurationMs <= 0 || trackDurationMs <= 0) return first
        val extra = trackDurationMs - Math.round(srcDurationMs / k)
        if (extra <= 0) return first
        return first + Math.min(GUESS_MAX_MS, extra / GUESS_SHARE)
    }

    /** Old LyricsSync.rateFromLength: lyrics seconds per playback second from the two lengths, or null. */
    fun rateFromLength(srcDurationMs: Long, trackDurationMs: Long): Double? {
        if (srcDurationMs <= MIN_SPAN_MS || trackDurationMs <= MIN_SPAN_MS) return null
        val r = srcDurationMs.toDouble() / trackDurationMs
        if (r < MIN_RATE || r > MAX_RATE || Math.abs(r - 1.0) < 0.01) return null
        return r
    }

    /**
     * Lyrics seconds per playback second from two tempos ([trackBpm] this recording's, [srcBpm] the lyric version's), or
     * null when either is unknown, they are within 2 %, or the ratio is out of range. A tempo read as double or half the
     * other (a common miscount) counts as the same beat.
     */
    fun rateFromBpm(trackBpm: Float, srcBpm: Float): Double? {
        if (trackBpm <= 0f || srcBpm <= 0f) return null
        var r = trackBpm.toDouble() / srcBpm
        if (r in 1.85..2.15) r /= 2 else if (r in 0.465..0.54) r *= 2
        if (Math.abs(r - 1.0) < 0.02 || r < MIN_RATE || r > MAX_RATE) return null
        return r
    }

    /** The rate for a song: the lengths' ratio for a sped-up / slowed version, else the tempos' ([rateFromBpm]), else 1. */
    fun rateFor(title: String?, srcDurationMs: Long, trackDurationMs: Long, trackBpm: Float = 0f, srcBpm: Float = 0f): Double {
        if (isSpeedVersion(title)) rateFromLength(srcDurationMs, trackDurationMs)?.let { return it }
        return rateFromBpm(trackBpm, srcBpm) ?: 1.0
    }

    /**
     * A copy of [r] whose first sung line starts at [startMs] and whose other lines keep their distance to it divided by
     * [rate] (lyrics seconds per playback second). Lines before it (credits) keep their order, clamped at 0.
     */
    fun retime(r: Lyrics, startMs: Long, rate: Double): Lyrics {
        val f = firstSung(r)
        val first = if (f >= 0) r.lines[f].startMs else 0L
        val k = if (rate.isNaN() || rate <= 0.0) 1.0 else rate
        fun at(t: Long): Long = Math.max(0L, startMs + Math.round((t - first) / k))
        return r.copy(lines = r.lines.map { l ->
            if (l.startMs < 0) return@map l
            val words = l.words?.map { w -> Word(at(w.startMs), Math.max(1L, Math.round(w.durMs / k)), w.text) }
            val end = when {
                l.explicitEnd -> Math.max(at(l.startMs) + 1, at(l.endMs))
                l.endMs > 0 -> at(l.endMs)
                else -> 0L
            }
            l.copy(startMs = at(l.startMs), endMs = end, words = words)
        })
    }

    /**
     * [r] marked as another recording's when its own length says so (lyrics linked by hand before 0.0.10 were kept
     * without the mark); as it is otherwise. A lookup's own lyrics are within [SAME_LENGTH_MS], so this changes none of them.
     */
    fun marked(r: Lyrics?, trackDurationMs: Long): Lyrics? =
        if (r != null && r.synced && !r.loose && otherLength(trackDurationMs, r.srcDurationMs)) r.copy(loose = true) else r

    /** True when [r] is shown with borrowed timing (synced lyrics of another version). */
    fun applies(r: Lyrics?): Boolean = r != null && r.synced && r.loose && firstSung(r) >= 0

    /**
     * [r] timed for this recording (see the class comment), with [note] as a first line at 0. [title] and
     * [trackDurationMs] are the playing song's, [savedStartMs] the start the user marked (−1: none); [r] is returned as
     * it is when it doesn't borrow timing.
     */
    fun forTrack(r: Lyrics?, title: String?, trackDurationMs: Long, savedStartMs: Long, note: String?, trackBpm: Float = 0f): Lyrics? {
        val m = marked(r, trackDurationMs)
        if (m == null || !applies(m)) return r
        val rate = rateFor(title, m.srcDurationMs, trackDurationMs, trackBpm, m.srcBpm)
        val first = m.lines[firstSung(m)].startMs
        val start = if (savedStartMs >= 0) savedStartMs else guessStartMs(first, m.srcDurationMs, trackDurationMs, rate)
        val d = retime(m, start, rate)
        if (note.isNullOrEmpty()) return d
        // (a dim line of its own at 0, the credit lines' look: never the sung line)
        return d.copy(lines = listOf(Line(0, 0, note, note = true)) + d.lines)
    }
}
