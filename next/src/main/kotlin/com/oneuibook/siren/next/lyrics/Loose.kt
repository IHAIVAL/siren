package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.looseBaseTitle
import com.oneuibook.siren.next.core.ffi.looseFind
import com.oneuibook.siren.next.core.ffi.looseIsInstrumental
import com.oneuibook.siren.next.core.wire

/**
 * The loose lookup (old LyricsSearch.loose, L1-B4; user 12-01: a live recording showed "no lyrics"): when nothing had
 * lyrics for the song, the lyrics of another version of the same song, of any length. Same base title ([baseTitle]) and
 * the same main artist only; up to three candidates are loaded in score order (the studio version before versions
 * tagged live, remix, acoustic…), the first synced one wins, else the first plain one. Synced lyrics of another length
 * are marked [Lyrics.loose] and shown with borrowed timing ([LyricsBorrow]). Off with `lyr_loose` (on by default, no
 * settings row in 0.20.0); never for karaoke / instrumental titles. Worker thread.
 * (core/siren-lyrics, find/loose.rs)
 */
class Loose(
    private val providers: List<SyncProvider>,
    private val enabled: () -> Boolean = { true },
    /** The lyric version's tempo (old TrackBpm.forVersion), 0 when unknown. */
    private val srcBpm: (artist: String, title: String, durationMs: Long) -> Float = { _, _, _ -> 0f },
) {
    /** [ids]: the switched-on synced providers in the user's order (null: all). */
    fun find(q: LyricsQuery, wantKo: Boolean, ids: List<String>? = null): Lyrics? {
        if (!enabled()) return null
        val got = looseFind(providers.map { it.core() }, q.wire(), wantKo, ids) ?: return null
        val r = got.lyrics.app()
        // (user 12-02) the lyric version's tempo, to space its lines on this recording's
        if (!r.synced || !r.loose) return r
        return r.copy(srcBpm = runCatching { srcBpm(got.cand.artist, got.cand.title, got.cand.durationMs) }.getOrDefault(0f))
    }

    companion object {
        const val PREF = "lyr_loose"

        /**
         * The base title: everything in brackets — (), [], {}, （）, ［］, 【】, 〈〉, 《》 — or between tildes (~…~, 〜…〜)
         * removed, then everything after a spaced dash (" - "). 「」 and 『』 stay (often part of the title).
         */
        fun baseTitle(title: String?): String = looseBaseTitle(title.wire())

        /** A karaoke / instrumental title: the loose lookup never looks for lyrics of these. */
        fun isInstrumentalTitle(title: String?): Boolean = looseIsInstrumental(title.wire())
    }
}
