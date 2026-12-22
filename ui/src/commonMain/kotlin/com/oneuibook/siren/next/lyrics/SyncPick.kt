package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.ProviderPick
import com.oneuibook.siren.next.core.ffi.lyricsLengthGroup
import com.oneuibook.siren.next.core.ffi.lyricsRank
import com.oneuibook.siren.next.core.wire

/**
 * Which synced lyrics a song gets (§3.3, user 12-05, replaces word sync → popularity):
 *  1. the lyrics' recording is as long as the track (within 3 s); far off goes to the back,
 *  2. word sync before line sync,
 *  3. the first sung line starts closest to where the vocals start,
 *  4. source order.
 *
 * Nobody tells the app where the vocals start, so rule 3 takes the candidates' own answer: the median of their first
 * sung lines. Starts within 0.5 s of each other count as the same, so rule 4 decides between them.
 * Foreign lyrics with Korean lines in the originals' places come last of all (old rule, "Cry Baby"); plain lyrics only
 * when nobody has synced ones. The order is worked out in the core (core/siren-lyrics, rank.rs).
 */
object SyncOrder {
    /** A provider's answer with its place in the source order. */
    data class Cand(val lyrics: Lyrics, val order: Int)

    /** [cands] best first; unsynced ones are left out. */
    fun rank(cands: List<Cand>, trackMs: Long): List<Cand> = lyricsRank(cands.map { it.lyrics.wire() }, cands.map { it.order }, trackMs).map { cands[it.toInt()] }

    /** 0 as long as the track, 1 unknown, 2 far off. */
    fun lengthGroup(l: Lyrics, trackMs: Long): Int = lyricsLengthGroup(l.srcDurationMs, trackMs)
}

/**
 * Asks every provider at once and keeps the best answer by [SyncOrder] (core/siren-lyrics, find/sync.rs). It does not wait
 * for all of them (2.0.0 b68 Q2, "가사 매칭속도도 좀"): an answer its provider is sure of ([SyncProvider.decisive]) ends the
 * wait at once; else the first synced answer whose length fits gives the others [graceMs] more; never more than [waitMs]
 * in all (null: the app's own times).
 */
class SyncPick(val providers: List<SyncProvider>, waitMs: Long? = null, graceMs: Long? = null) {
    private val core = ProviderPick(providers.map { it.core() }, waitMs?.toULong(), graceMs?.toULong())

    /** [ids]: Settings > Lyrics' switched-on providers in the user's order (null: all, the built-in order). */
    fun find(q: LyricsQuery, wantKorean: Boolean, ids: List<String>? = null, key: String? = null): Lyrics? =
        core.find(q.wire(), wantKorean, ids, key?.wire())?.app()

    companion object {
        /**
         * The source order (user 12-02, "NetEase 먼저"): NetEase, LRCLIB, QQ Music, Kugou; Apple Music's TTML before them
         * (0.0.17 T4: picked by ISRC it is this very recording), then upstream Prism's (12-12): LyricsPlus, BetterLyrics,
         * Portato, Unison, a YouTube Music song's own tab. [isrcOf], [misses], [isrcs]: see [AppleTtml]; [ytmLyrics]: [YtmLyricsSource].
         */
        fun default(http: LyricsHttp, isrcOf: (String) -> String? = { null }, misses: Misses? = null, isrcs: IsrcFind? = null,
                    ytmLyrics: (String) -> String? = { null }) =
            SyncPick(listOf(AppleTtml(http, isrcOf, misses, isrcs = isrcs),
                // (12-12, upstream Prism's sources: word-sync backups after Apple's TTML, [MoreSync])
                LyricsPlus(http, isrcOf), BetterLyrics(http, portato = false), BetterLyrics(http, portato = true), Unison(http), YtmLyricsSource(ytmLyrics),
                NetEase(http), Lrclib(http), QqMusic(http), Kugou(http)))
    }
}
