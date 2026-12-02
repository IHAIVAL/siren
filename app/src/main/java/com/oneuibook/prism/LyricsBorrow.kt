package com.oneuibook.prism

import android.content.Context

/**
 * Borrowed timing (user 2026-12-01, "같은 노래인데 라이브 버전이면 시작부만 맞추면 엥간한건 맞고든"): a live or other
 * version of a song without synced lyrics of its own takes the synced lyrics of another version (the loose lookup,
 * [LyricsSearch.loose]) and shows them timed, not as plain text:
 *  - the first sung line is moved to where this recording's singing is guessed to start ([guessStartMs]) or, once the
 *    user said so while listening, to where it really starts ([setStartHere], kept per song in `lyr_borrow_<id>`);
 *  - the lines after it keep the other version's spacing, scaled by the ratio of the two lengths only for sped-up /
 *    slowed / nightcore versions ([isSpeedVersion]); a live version is played at about the same tempo, and its extra
 *    length is mostly applause and talk, so scaling would spread the lines over it;
 *  - the per-song nudge (`lyr_off_<id>`, the lyrics menu's ±0.25 s) still applies on top;
 *  - the shown lyrics start with a note that the timing is approximate.
 * Nothing here listens to the audio: Spotify's audio is protected and never reaches the app.
 */
object LyricsBorrow {
    private const val PREF = "lyr_borrow_"
    /** The guessed start moves the first line later by this share of the extra length… */
    const val GUESS_SHARE = 3
    /** …and by no more than this. */
    const val GUESS_MAX_MS = 10_000L
    /** "The singing starts now" is pressed about this late: the first line is put this much earlier. */
    const val REACTION_MS = 250L

    private val SPEED = Regex("(?i)\\b(sped\\s?up|speed\\s?up|slowed|nightcore|daycore)\\b|배속|倍速")
    /** Credit lines some providers put before the song ("作词 : …", "Composer: …"). */
    private val CREDIT = Regex("(?i)^\\s*(作词|作詞|作曲|编曲|編曲|词|詞|曲|lyrics?|lyricist|composer|written by|arranged by|producer)\\s*[:：]")

    /** A version played faster or slower than the original: its lyrics are scaled by the two lengths. */
    @JvmStatic
    fun isSpeedVersion(title: String?): Boolean = title != null && SPEED.containsMatchIn(title)

    /** Index of the first line that is sung (not blank, not a credit line), or -1. */
    @JvmStatic
    fun firstSung(r: Lyrics.Result?): Int {
        if (r == null) return -1
        for (i in r.lines.indices) {
            val s = r.lines[i].text ?: continue
            if (s.isBlank() || CREDIT.containsMatchIn(s)) continue
            return i
        }
        return -1
    }

    /**
     * Where this recording's first sung line is guessed to start: the other version's first line time plus a third of
     * the extra length (at most [GUESS_MAX_MS]); a shorter recording or an unknown length keeps the other version's time.
     */
    @JvmStatic
    fun guessStartMs(firstMs: Long, srcDurationMs: Long, trackDurationMs: Long): Long {
        if (srcDurationMs <= 0 || trackDurationMs <= 0) return firstMs
        val extra = trackDurationMs - srcDurationMs
        if (extra <= 0) return firstMs
        return firstMs + Math.min(GUESS_MAX_MS, extra / GUESS_SHARE)
    }

    /**
     * A copy of [r] whose first sung line starts at [startMs] and whose other lines keep their distance to it divided
     * by [rate] (lyrics seconds per playback second). Lines before it (credits) keep their order, clamped at 0.
     */
    @JvmStatic
    fun retime(r: Lyrics.Result, startMs: Long, rate: Double): Lyrics.Result {
        val f = firstSung(r)
        val first = if (f >= 0) r.lines[f].time else 0L
        val k = if (rate.isNaN() || rate <= 0.0) 1.0 else rate
        fun at(t: Long): Long = Math.max(0L, startMs + Math.round((t - first) / k))
        val d = Lyrics.Result()
        d.synced = r.synced
        d.source = r.source
        d.transEngine = r.transEngine
        d.loose = r.loose
        d.pinned = r.pinned
        d.srcDurationMs = r.srcDurationMs
        d.copyright = r.copyright
        d.trackingUrl = r.trackingUrl
        d.webPage = r.webPage
        d.webName = r.webName
        for (l in r.lines) {
            val words = l.words?.map { w -> Lyrics.Word(at(w.start), Math.max(1L, Math.round(w.duration / k)), w.text) }
            val end = if (l.explicitEnd) Math.max(at(l.time) + 1, at(l.endTime)) else 0L
            val n = Lyrics.Line(at(l.time), end, l.text, l.trans, words)
            n.pron = l.pron
            if (!l.explicitEnd) n.endTime = if (l.endTime > 0) at(l.endTime) else 0L
            d.lines.add(n)
        }
        return d
    }

    /** The rate for a song: the two lengths' ratio for a sped-up / slowed version, else 1. */
    @JvmStatic
    fun rateFor(title: String?, srcDurationMs: Long, trackDurationMs: Long): Double {
        if (!isSpeedVersion(title)) return 1.0
        return LyricsSync.rateFromLength(srcDurationMs, trackDurationMs) ?: 1.0
    }

    // ------------------------------------------------------------------------------------------- per-song start

    /** The playback position the user marked as the start of the singing, or -1. */
    @JvmStatic
    fun savedStart(c: Context?, trackId: String?): Long {
        val ctx = c ?: Img.appContext ?: return -1L
        if (trackId == null) return -1L
        return MainActivity.prefs(ctx).getLong(PREF + trackId, -1L)
    }

    /**
     * "The singing starts now": the first sung line is shown from [positionMs] on. Clears the nudge, which was relative
     * to the old start. Returns false when there is nothing to align.
     */
    @JvmStatic
    fun setStartHere(c: Context?, trackId: String?, positionMs: Long): Boolean {
        val ctx = c ?: Img.appContext ?: return false
        if (trackId == null || positionMs < 0) return false
        MainActivity.prefs(ctx).edit().putLong(PREF + trackId, positionMs).remove("lyr_off_$trackId").apply()
        LyricsSync.invalidate(trackId)
        return true
    }

    /** Back to the guessed start (and no nudge). */
    @JvmStatic
    fun clearStart(c: Context?, trackId: String?) {
        val ctx = c ?: Img.appContext ?: return
        if (trackId == null) return
        MainActivity.prefs(ctx).edit().remove(PREF + trackId).remove("lyr_off_$trackId").apply()
        LyricsSync.invalidate(trackId)
    }

    /** True when [r] is shown with borrowed timing (synced lyrics of another version). */
    @JvmStatic
    fun applies(r: Lyrics.Result?): Boolean = r != null && r.synced && r.loose && firstSung(r) >= 0

    /**
     * [r] timed for this recording (see the class comment), with [note] as a first line at 0. [trackTitle] and
     * [trackDurationMs] are the playing song's; [r] is returned as it is when it doesn't borrow timing.
     */
    @JvmStatic
    fun forTrack(c: Context?, trackId: String?, trackTitle: String?, trackDurationMs: Long, r: Lyrics.Result?, note: String?): Lyrics.Result? {
        if (r == null || !applies(r)) return r
        val rate = rateFor(trackTitle, r.srcDurationMs, trackDurationMs)
        val first = r.lines[firstSung(r)].time
        val saved = savedStart(c, trackId)
        val start = when {
            saved >= 0 -> saved
            rate != 1.0 -> Math.round(first / rate)
            else -> guessStartMs(first, r.srcDurationMs, trackDurationMs)
        }
        val d = retime(r, start, rate)
        if (!note.isNullOrEmpty()) d.lines.add(0, Lyrics.Line(0, note))
        return d
    }
}
