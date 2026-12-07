package com.oneuibook.siren.next.lyrics

import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

/**
 * Which synced lyrics a song gets (§3.3, user 12-05, replaces word sync → popularity):
 *  1. the lyrics' recording is as long as the track (within [LENGTH_OK_MS]); far off goes to the back,
 *  2. word sync before line sync,
 *  3. the first sung line starts closest to where the vocals start,
 *  4. source order.
 *
 * Nobody tells the app where the vocals start, so rule 3 takes the candidates' own answer: the median of their first
 * sung lines. Starts within [START_TIE_MS] of each other count as the same, so rule 4 decides between them.
 * Foreign lyrics with Korean lines in the originals' places come last of all (old rule, "Cry Baby"); plain lyrics only
 * when nobody has synced ones.
 */
object SyncOrder {
    const val LENGTH_OK_MS = 3000L
    const val START_TIE_MS = 500L

    /** A provider's answer with its place in the source order. */
    data class Cand(val lyrics: Lyrics, val order: Int)

    /** [cands] best first; unsynced ones are left out. */
    fun rank(cands: List<Cand>, trackMs: Long): List<Cand> {
        val synced = cands.filter { it.lyrics.synced && it.lyrics.lines.isNotEmpty() }
        val starts = synced.map { it.lyrics.firstStartMs }.filter { it >= 0 }.sorted()
        val vocal = if (starts.isEmpty()) -1L else starts[starts.size / 2]
        return synced.sortedWith(compareBy<Cand>(
            { if (LyricsText.mixedKorean(it.lyrics)) 1 else 0 },
            { lengthGroup(it.lyrics, trackMs) },
            { if (it.lyrics.wordSynced) 0 else 1 },
            { startBucket(it.lyrics, vocal) },
            { it.order },
        ))
    }

    /** 0 as long as the track, 1 unknown, 2 far off. */
    fun lengthGroup(l: Lyrics, trackMs: Long): Int = when {
        trackMs <= 0 || l.srcDurationMs <= 0 -> 1
        kotlin.math.abs(l.srcDurationMs - trackMs) <= LENGTH_OK_MS -> 0
        else -> 2
    }

    private fun startBucket(l: Lyrics, vocal: Long): Long {
        val s = l.firstStartMs
        if (vocal < 0 || s < 0) return Long.MAX_VALUE
        return kotlin.math.abs(s - vocal) / START_TIE_MS
    }
}

/** Asks every provider at once and keeps the best answer by [SyncOrder]. */
class SyncPick(val providers: List<SyncProvider>, private val io: ExecutorService, private val waitMs: Long = 9000) {

    /** [ids]: Settings > Lyrics' switched-on providers in the user's order (null: all, the built-in order). */
    fun find(q: LyricsQuery, wantKorean: Boolean, ids: List<String>? = null, key: String? = null): Lyrics? {
        val providers = if (ids == null) providers else ids.mapNotNull { id -> providers.firstOrNull { it.id == id } }
        if (providers.isEmpty()) return null
        val tasks = providers.map { p -> Callable { runCatching { p.lookup(q, wantKorean) }.getOrNull() } }
        val futures = runCatching { io.invokeAll(tasks, waitMs, TimeUnit.MILLISECONDS) }.getOrNull() ?: return null
        val cands = futures.mapIndexedNotNull { i, f ->
            val r = if (f.isCancelled) null else runCatching { f.get() }.getOrNull()
            // (0.0.7 feedback 12: what each provider answered, for the source sheet's details)
            if (r == null || r.lines.isEmpty()) {
                LyricsTrail.add(key, LyricsTrail.Step(providers[i].id, if (f.isCancelled) LyricsTrail.What.TIMEOUT else LyricsTrail.What.NONE))
                return@mapIndexedNotNull null
            }
            val l = if (wantKorean && providers[i].id == "lrclib") LyricsText.mergeDualKorean(r) else r
            SyncOrder.Cand(l, i)
        }
        val best = SyncOrder.rank(cands, q.durationMs).firstOrNull()?.lyrics
            ?: cands.firstOrNull { !it.lyrics.synced && it.lyrics.lines.isNotEmpty() }?.lyrics
            ?: return null
        cands.forEach { c ->
            LyricsTrail.add(key, LyricsTrail.Step(providers[c.order].id, if (c.lyrics === best) LyricsTrail.What.USED else LyricsTrail.What.OTHER, LyricsTrail.syncKind(c.lyrics)))
        }
        return LyricsText.fitEnds(best, q.durationMs)
    }

    companion object {
        /**
         * The source order (user 12-02, "NetEase 먼저"): NetEase, LRCLIB, QQ Music, Kugou; Apple Music's TTML before them
         * (0.0.17 T4: picked by ISRC it is this very recording). [isrcOf], [misses], [isrcs]: see [AppleTtml].
         */
        fun default(http: LyricsHttp, io: ExecutorService, isrcOf: (String) -> String? = { null }, misses: Misses? = null, isrcs: IsrcFind? = null) =
            SyncPick(listOf(AppleTtml(http, isrcOf, misses, isrcs = isrcs), NetEase(http), Lrclib(http), QqMusic(http), Kugou(http)), io)
    }
}
