package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.borrowApplies
import com.oneuibook.siren.next.core.ffi.borrowForTrack
import com.oneuibook.siren.next.core.ffi.borrowGuessStartMs
import com.oneuibook.siren.next.core.ffi.borrowIsLooseLength
import com.oneuibook.siren.next.core.ffi.borrowIsSpeedVersion
import com.oneuibook.siren.next.core.ffi.borrowOtherLength
import com.oneuibook.siren.next.core.ffi.borrowRateFor
import com.oneuibook.siren.next.core.ffi.borrowRateFromBpm
import com.oneuibook.siren.next.core.wire

/**
 * Borrowed timing (old LyricsBorrow, user 12-01 "같은 노래인데 라이브 버전이면 시작부만 맞추면 엥간한건 맞고든"): synced
 * lyrics of another version of the song (another length: the loose lookup [Loose], or picked by hand) are shown timed for
 * this recording, not as they are:
 *  - the first sung line is moved to where this recording's singing is guessed to start ([guessStartMs]: half the extra
 *    length later, user 12-02 "/2로", at most 10 s) or, once the user said so while listening ("가사 여기서
 *    시작"), to where it really starts (kept per song, `lyr_borrow_<id>`, [LyricOffsets]);
 *  - the lines after it keep the other version's spacing, scaled by the ratio of the two lengths only for sped-up /
 *    slowed / nightcore versions ([isSpeedVersion]); other versions by the ratio of the two tempos when both are known
 *    and differ by 2 % or more ([rateFromBpm]);
 *  - the per-song nudge (Aa's ±0.25 s) still applies on top;
 *  - the shown lyrics start with a note that the timing is approximate.
 * The timing is worked out in the core (core/siren-lyrics, borrow.rs). Nothing here listens to the audio: Spotify's audio never reaches the app.
 */
object LyricsBorrow {
    /** "The singing starts now" is pressed about this late: the first line is put this much earlier. */
    const val REACTION_MS = 250L

    /** A version played faster or slower than the original: its lyrics are scaled by the two lengths. */
    fun isSpeedVersion(title: String?): Boolean = borrowIsSpeedVersion(title.wire())

    /** Another recording: both lengths known and more than 4.5 s apart (the strict lookups' limit). */
    fun otherLength(trackDurationMs: Long, srcDurationMs: Long): Boolean = borrowOtherLength(trackDurationMs, srcDurationMs)

    /** Not known to be the same recording (an unknown length counts as another). */
    fun isLooseLength(trackDurationMs: Long, srcDurationMs: Long): Boolean = borrowIsLooseLength(trackDurationMs, srcDurationMs)

    /** Where this recording's first sung line is guessed to start, [rate] lyrics seconds per playback second. */
    fun guessStartMs(firstMs: Long, srcDurationMs: Long, trackDurationMs: Long, rate: Double = 1.0): Long =
        borrowGuessStartMs(firstMs, srcDurationMs, trackDurationMs, rate)

    /** Lyrics seconds per playback second from two tempos, or null when they tell nothing. */
    fun rateFromBpm(trackBpm: Float, srcBpm: Float): Double? = borrowRateFromBpm(trackBpm, srcBpm)

    /** The rate for a song: the lengths' ratio for a sped-up / slowed version, else the tempos' ([rateFromBpm]), else 1. */
    fun rateFor(title: String?, srcDurationMs: Long, trackDurationMs: Long, trackBpm: Float = 0f, srcBpm: Float = 0f): Double =
        borrowRateFor(title.wire(), srcDurationMs, trackDurationMs, trackBpm, srcBpm)

    /** True when [r] is shown with borrowed timing: synced lyrics of another version, by its mark or its length. */
    fun applies(r: Lyrics?, trackDurationMs: Long): Boolean = r != null && borrowApplies(r.wire(), trackDurationMs)

    /**
     * [r] timed for this recording (see the class comment), with [note] as a first line at 0. [title] and
     * [trackDurationMs] are the playing song's, [savedStartMs] the start the user marked (−1: none); [r] is returned as
     * it is when it doesn't borrow timing.
     */
    fun forTrack(r: Lyrics?, title: String?, trackDurationMs: Long, savedStartMs: Long, note: String?, trackBpm: Float = 0f): Lyrics? =
        if (r == null || !r.synced) r else borrowForTrack(r.wire(), title.wire(), trackDurationMs, savedStartMs, note.wire(), trackBpm)?.app() ?: r
}
