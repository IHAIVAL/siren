package com.oneuibook.siren.next.lyrics

import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

/**
 * The loose lookup (old LyricsSearch.loose, L1-B4; user 12-01: a live recording showed "no lyrics"): when nothing had
 * lyrics for the song, the lyrics of another version of the same song, of any length. Same base title ([baseTitle]) and
 * the same main artist only; up to three candidates are loaded in score order (the studio version before versions
 * tagged live, remix, acoustic…), the first synced one wins, else the first plain one. Synced lyrics of another length
 * are marked [Lyrics.loose] and shown with borrowed timing ([LyricsBorrow]). Off with `lyr_loose` (on by default, no
 * settings row in 0.20.0); never for karaoke / instrumental titles. Worker thread.
 */
class Loose(
    private val providers: List<SyncProvider>,
    private val io: ExecutorService,
    private val enabled: () -> Boolean = { true },
    /** The lyric version's tempo (old TrackBpm.forVersion), 0 when unknown. */
    private val srcBpm: (artist: String, title: String, durationMs: Long) -> Float = { _, _, _ -> 0f },
) {
    /** [ids]: the switched-on synced providers in the user's order (null: all). */
    fun find(q: LyricsQuery, wantKo: Boolean, ids: List<String>? = null): Lyrics? {
        if (!enabled() || isInstrumentalTitle(q.title)) return null
        val base = baseTitle(q.title)
        val artist = q.primary
        val baseKey = LyricsText.norm(base)
        if (baseKey.isEmpty() || artist.isEmpty()) return null
        val ps = if (ids == null) providers else ids.mapNotNull { id -> providers.firstOrNull { it.id == id } }
        if (ps.isEmpty()) return null
        val bq = q.copy(title = base)
        val tasks = ps.map { p ->
            Callable {
                // (old collect: Kugou's own keyword is "artist-title")
                val k = if (p.id == "kugou") "$artist-$base" else "$artist $base"
                runCatching { p.candidates(k, bq) }.getOrDefault(emptyList())
            }
        }
        val found = runCatching { io.invokeAll(tasks, LyricsLink.PROVIDER_TIMEOUT_MS, TimeUnit.MILLISECONDS) }.getOrNull().orEmpty()
            .flatMap { f -> if (f.isCancelled) emptyList() else runCatching { f.get() }.getOrDefault(emptyList()) }
        val fits = found.filter { LyricsText.norm(baseTitle(it.title)) == baseKey && LyricsLink.artistLevel(q.artist, it.artist) == 0 }
        val order = ps.map { it.id }
        // (user 12-01, borrowed timing): the studio version first; another live recording's timing helps less
        val ranked = fits.withIndex().sortedWith(compareBy(
            { LyricsLink.score(q.title, q.artist, q.durationMs, it.value) },
            { order.indexOf(it.value.provider).let { i -> if (i < 0) order.size else i } },
            { it.index })).map { it.value }
            .sortedBy { if (LyricsText.versionMismatch(base, it.title)) 1 else 0 }
        var plain: Lyrics? = null
        for (c in ranked.take(3)) {
            val p = ps.firstOrNull { it.id == c.provider } ?: continue
            var r = runCatching { p.load(c, wantKo) }.getOrNull()?.takeIf { it.lines.isNotEmpty() } ?: continue
            if (wantKo && p.id == "lrclib") r = LyricsText.mergeDualKorean(r)
            r = LyricsText.fitEnds(r.copy(srcDurationMs = maxOf(0L, c.durationMs)), c.durationMs)
            val loose = LyricsBorrow.isLooseLength(q.durationMs, c.durationMs)
            if (r.synced) {
                // (user 12-02) the lyric version's tempo, to space its lines on this recording's
                return r.copy(loose = loose, srcBpm = if (loose) runCatching { srcBpm(c.artist, c.title, c.durationMs) }.getOrDefault(0f) else 0f)
            }
            if (plain == null) plain = r.copy(loose = loose)
        }
        return plain
    }

    companion object {
        const val PREF = "lyr_loose"

        private val BRACKETS = listOf("()", "[]", "{}", "（）", "［］", "【】", "〈〉", "《》").map { p ->
            val o = p[0]; val c = p[1]
            Regex("\\$o[^\\$o\\$c]*\\$c")
        }
        private val TILDES = Regex("[~〜～][^~〜～]*[~〜～]")
        private val SPACES = Regex("\\s+")
        private val INSTRUMENTAL = Regex("(?i)\\b(instrumental|inst\\.?|off\\s?vocal|karaoke|backing track)\\b|カラオケ|インスト|반주|노래방")

        /**
         * The base title: everything in brackets — (), [], {}, （）, ［］, 【】, 〈〉, 《》 — or between tildes (~…~, 〜…〜)
         * removed, then everything after a spaced dash (" - "). 「」 and 『』 stay (often part of the title).
         */
        fun baseTitle(title: String?): String {
            var s = title ?: return ""
            while (true) {
                var t = s
                for (r in BRACKETS) t = r.replace(t, " ")
                t = TILDES.replace(t, " ")
                if (t == s) break
                s = t
            }
            val dash = s.indexOf(" - ")
            if (dash >= 0) s = s.substring(0, dash)
            return SPACES.replace(s, " ").trim()
        }

        /** A karaoke / instrumental title: the loose lookup never looks for lyrics of these. */
        fun isInstrumentalTitle(title: String?): Boolean = title != null && INSTRUMENTAL.containsMatchIn(title)
    }
}
