package com.oneuibook.siren.next.lyrics

import java.util.concurrent.ExecutorCompletionService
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

/**
 * Asks every provider at once and keeps the best answer by [SyncOrder]. It does not wait for all of them (2.0.0 b68 Q2,
 * "가사 매칭속도도 좀": LRCLIB alone could take 12 s while Apple had answered in 0.3 s): an answer its provider is sure of
 * ([SyncProvider.decisive]: Apple's word sync by the ISRC) ends the wait at once; else the first synced answer whose
 * length fits gives the others [graceMs] more; never more than [waitMs] in all. The ones not waited for are cancelled.
 */
class SyncPick(
    val providers: List<SyncProvider>, private val io: ExecutorService, private val waitMs: Long = WAIT_MS, private val graceMs: Long = GRACE_MS,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** [ids]: Settings > Lyrics' switched-on providers in the user's order (null: all, the built-in order). */
    fun find(q: LyricsQuery, wantKorean: Boolean, ids: List<String>? = null, key: String? = null): Lyrics? {
        val providers = if (ids == null) providers else ids.mapNotNull { id -> providers.firstOrNull { it.id == id } }
        if (providers.isEmpty()) return null
        val n = providers.size
        val t0 = clock()
        val ecs = ExecutorCompletionService<Pair<Int, Lyrics?>>(io)
        val futures = runCatching { providers.mapIndexed { i, p -> ecs.submit { i to runCatching { p.lookup(q, wantKorean) }.getOrNull() } } }.getOrNull() ?: return null
        val got = arrayOfNulls<Lyrics>(n)
        val done = BooleanArray(n)
        val ms = LongArray(n) { -1 }
        var deadline = t0 + waitMs
        var cut = false
        var left = n
        while (left > 0) {
            val wait = deadline - clock()
            if (wait <= 0) break
            val f = runCatching { ecs.poll(wait, TimeUnit.MILLISECONDS) }.getOrNull() ?: break
            left--
            val (i, r) = runCatching { f.get() }.getOrNull() ?: continue
            done[i] = true; got[i] = r; ms[i] = clock() - t0
            if (r == null || r.lines.isEmpty() || !r.synced) continue
            if (runCatching { providers[i].decisive(q, r) }.getOrDefault(false)) { cut = left > 0; break }
            if (SyncOrder.lengthGroup(r, q.durationMs) != 2) {
                val d = clock() + graceMs
                if (d < deadline) { deadline = d; cut = true }
            }
        }
        futures.forEach { if (!it.isDone) it.cancel(true) }
        val cands = (0 until n).mapNotNull { i ->
            val r = got[i]
            // (0.0.7 feedback 12: what each provider answered, for the source sheet's details; Q6: how long it took)
            if (r == null || r.lines.isEmpty()) {
                val what = if (done[i]) LyricsTrail.What.NONE else if (cut) LyricsTrail.What.CUT else LyricsTrail.What.TIMEOUT
                LyricsTrail.add(key, LyricsTrail.Step(providers[i].id, what, ms = ms[i]))
                return@mapNotNull null
            }
            val l = if (wantKorean && providers[i].id == "lrclib") LyricsText.mergeDualKorean(r) else r
            SyncOrder.Cand(l, i)
        }
        val best = SyncOrder.rank(cands, q.durationMs).firstOrNull()?.lyrics
            ?: cands.firstOrNull { !it.lyrics.synced && it.lyrics.lines.isNotEmpty() }?.lyrics
            ?: return null
        cands.forEach { c ->
            LyricsTrail.add(key, LyricsTrail.Step(providers[c.order].id, if (c.lyrics === best) LyricsTrail.What.USED else LyricsTrail.What.OTHER,
                LyricsTrail.syncKind(c.lyrics), ms[c.order]))
        }
        return LyricsText.fitEnds(best, q.durationMs)
    }

    companion object {
        /**
         * The source order (user 12-02, "NetEase 먼저"): NetEase, LRCLIB, QQ Music, Kugou; Apple Music's TTML before them
         * (0.0.17 T4: picked by ISRC it is this very recording), then upstream Prism's (12-12): LyricsPlus, BetterLyrics,
         * Portato, Unison, a YouTube Music song's own tab. [isrcOf], [misses], [isrcs]: see [AppleTtml]; [ytmLyrics]: [YtmLyricsSource].
         */
        fun default(http: LyricsHttp, io: ExecutorService, isrcOf: (String) -> String? = { null }, misses: Misses? = null, isrcs: IsrcFind? = null,
                    ytmLyrics: (String) -> String? = { null }) =
            SyncPick(listOf(AppleTtml(http, isrcOf, misses, isrcs = isrcs),
                // (12-12, upstream Prism's sources: word-sync backups after Apple's TTML, [MoreSync])
                LyricsPlus(http, isrcOf), BetterLyrics(http, portato = false), BetterLyrics(http, portato = true), Unison(http), YtmLyricsSource(ytmLyrics),
                NetEase(http), Lrclib(http), QqMusic(http), Kugou(http)), io)

        /** The longest wait for the providers (Q2, my default; was 9 s). */
        const val WAIT_MS = 6000L
        /** How much longer the others are waited for once a synced answer of the right length came (Q2, my default). */
        const val GRACE_MS = 1500L
        /** Threads a lookup wants: one per provider (Q2, ten since 12-12), two lookups at once (Q3: the playing song's and one ahead). */
        const val THREADS = 20
    }
}
