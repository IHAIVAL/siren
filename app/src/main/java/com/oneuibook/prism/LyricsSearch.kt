package com.oneuibook.prism

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.function.Consumer

/** One lyrics candidate from a provider's search (L1-B2). */
class LyricsCandidate(
    /** A `Lyrics.SRC_*` provider id. */
    @JvmField val provider: String,
    /** The provider's own id (NetEase song id, QQ songmid, Kugou id, Musixmatch commontrack_id, LRCLIB id). */
    @JvmField val id: String,
    @JvmField val title: String,
    @JvmField val artist: String,
    @JvmField val album: String,
    /** Length in ms, 0 when unknown. */
    @JvmField val durationMs: Long,
    /** [SYNC_YES], [SYNC_NO] or [SYNC_UNKNOWN]. */
    @JvmField val synced: Int,
) {
    /** Kugou: the accesskey the download needs. */
    @JvmField var accessKey: String? = null
    /** LRCLIB: the lyrics come with the search answer. */
    @JvmField var syncedText: String? = null
    @JvmField var plainText: String? = null

    companion object {
        const val SYNC_UNKNOWN = -1
        const val SYNC_NO = 0
        const val SYNC_YES = 1
    }
}

/**
 * Lyrics search outside the automatic lookup (docs/LYRICS_DIRECTIVE_L1.md 4.1–4.2):
 *  - NetEase search with its fallback endpoint (L1-A3),
 *  - candidates from LRCLIB, NetEase, QQ Music, Kugou (and Musixmatch with a key), ranked by [score] (L1-B2, B3),
 *  - loading one candidate's lyrics ([load]),
 *  - the loose lookup: lyrics of another version of the same song, of any length ([loose], L1-B4).
 */
object LyricsSearch {
    private const val TAG = "SirenLyrics"
    /** Each provider's search gets this long (L1-B2). */
    private const val PROVIDER_TIMEOUT_MS = 6000L
    /** Same song when the lengths are this close (the strict lookups' limit). */
    const val SAME_LENGTH_MS = 4500L
    const val PREF_LOOSE = "lyr_loose"

    /** Candidate providers, in their tie-break order (L1-B3). */
    @JvmField
    val ORDER = listOf(Lyrics.SRC_LRCLIB, Lyrics.SRC_NETEASE, Lyrics.SRC_QQ, Lyrics.SRC_KUGOU, Lyrics.SRC_MUSIXMATCH)

    // ------------------------------------------------------------------------------------------- titles and score

    private val BRACKETS = listOf("()", "[]", "{}", "（）", "［］", "【】", "〈〉", "《》").map { p ->
        val o = p[0]; val c = p[1]
        Regex("\\$o[^\\$o\\$c]*\\$c")
    }
    private val TILDES = Regex("[~〜～][^~〜～]*[~〜～]")
    private val SPACES = Regex("\\s+")
    private val INSTRUMENTAL = Regex(
        "(?i)\\b(instrumental|inst\\.?|off\\s?vocal|karaoke|backing track)\\b|カラオケ|インスト|반주|노래방")

    /**
     * The base title (L1-B4): everything in brackets — (), [], {}, （）, ［］, 【】, 〈〉, 《》 — or between tildes
     * (~…~, 〜…〜) removed, then everything after a spaced dash (" - "). 「」 and 『』 stay (often part of the title).
     */
    @JvmStatic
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
    @JvmStatic
    fun isInstrumentalTitle(title: String?): Boolean = title != null && INSTRUMENTAL.containsMatchIn(title)

    /** 0 same title key, 1 one contains the other, 2 otherwise (keys: norm(cleanTitle(…))). */
    @JvmStatic
    fun titleLevel(a: String?, b: String?): Int {
        val x = Lyrics.norm(Lyrics.cleanTitle(a ?: ""))
        val y = Lyrics.norm(Lyrics.cleanTitle(b ?: ""))
        if (x == y) return 0
        if (x.isNotEmpty() && y.isNotEmpty() && (x.contains(y) || y.contains(x))) return 1
        return 2
    }

    /** 0 same main artist or one contains the other (both known), 1 otherwise (keys: norm(primaryArtist(…))). */
    @JvmStatic
    fun artistLevel(a: String?, b: String?): Int {
        val x = Lyrics.norm(Lyrics.primaryArtist(a))
        val y = Lyrics.norm(Lyrics.primaryArtist(b))
        return if (x.isNotEmpty() && y.isNotEmpty() && (x == y || x.contains(y) || y.contains(x))) 0 else 1
    }

    /**
     * L1-B3, smaller is better: title level × 400 + artist level × 400 + min(length difference in s, 600)
     * (30 when a length is unknown) + 150 for plain-only lyrics + 100 for a version mismatch.
     */
    @JvmStatic
    fun score(trackTitle: String?, trackArtist: String?, trackDurationMs: Long, c: LyricsCandidate): Int {
        val diffSec = if (trackDurationMs > 0 && c.durationMs > 0) Math.abs(c.durationMs - trackDurationMs) / 1000L else 30L
        var s = titleLevel(trackTitle, c.title) * 400 + artistLevel(trackArtist, c.artist) * 400 + Math.min(diffSec, 600L).toInt()
        if (c.synced == LyricsCandidate.SYNC_NO) s += 150
        if (Lyrics.isVersionMismatch(trackTitle, c.title)) s += 100
        return s
    }

    /** Sorted by [score], ties in [ORDER] and then in the order the providers gave them. */
    @JvmStatic
    fun rank(trackTitle: String?, trackArtist: String?, trackDurationMs: Long, cands: List<LyricsCandidate>): List<LyricsCandidate> {
        val idx = cands.withIndex().associate { System.identityHashCode(it.value) to it.index }
        return cands.sortedWith(compareBy<LyricsCandidate>(
            { score(trackTitle, trackArtist, trackDurationMs, it) },
            { ORDER.indexOf(it.provider).let { i -> if (i < 0) ORDER.size else i } },
            { idx[System.identityHashCode(it)] ?: 0 }))
    }

    // ------------------------------------------------------------------------------------------- candidate search

    /** [searchNow] on a worker thread; [cb] runs on the main thread. */
    @JvmStatic
    fun search(ctx: Context?, track: Player.Track, query: String?, cb: Consumer<List<LyricsCandidate>>) {
        Spotify.IO.execute {
            val out = try { searchNow(ctx, track, query) } catch (e: Exception) { emptyList() }
            Spotify.MAIN.post { cb.accept(out) }
        }
    }

    /**
     * Candidates from the enabled providers among [ORDER], asked at the same time (6 s each), ranked for [track].
     * An empty [query] means "artist + cleaned title". Worker thread.
     */
    @JvmStatic
    fun searchNow(ctx: Context?, track: Player.Track, query: String?): List<LyricsCandidate> {
        val q = query?.trim().orEmpty()
        val artist = Lyrics.primaryArtist(track.artist)
        val title = Lyrics.cleanTitle(track.name?.trim() ?: "")
        val all = collect(ctx, artist, title, q.ifEmpty { null }, includeMusixmatch = true)
        return rank(track.name, track.artist, track.duration, all)
    }

    private class Part(val list: List<LyricsCandidate>, val responses: Int, val failures: Int)

    /** Asks each enabled provider in parallel; counts their requests into this thread's lookup ([LyricsNet]). */
    private fun collect(ctx: Context?, artist: String, title: String, freeQuery: String?, includeMusixmatch: Boolean): List<LyricsCandidate> {
        val kw = freeQuery ?: "$artist $title".trim()
        if (kw.isEmpty()) return emptyList()
        val jobs = ArrayList<Pair<String, () -> List<LyricsCandidate>>>()
        if (Lyrics.isProviderEnabled(ctx, Lyrics.SRC_LRCLIB)) jobs.add(Lyrics.SRC_LRCLIB to { lrclib(artist, title, freeQuery) })
        if (Lyrics.isProviderEnabled(ctx, Lyrics.SRC_NETEASE)) jobs.add(Lyrics.SRC_NETEASE to { netEaseSongs(kw) })
        if (Lyrics.isProviderEnabled(ctx, Lyrics.SRC_QQ)) jobs.add(Lyrics.SRC_QQ to { qq(kw) })
        if (Lyrics.isProviderEnabled(ctx, Lyrics.SRC_KUGOU)) {
            val kk = freeQuery ?: (if (artist.isEmpty()) title else "$artist-$title").trim()
            jobs.add(Lyrics.SRC_KUGOU to { kugou(kk) })
        }
        if (includeMusixmatch && Lyrics.isProviderEnabled(ctx, Lyrics.SRC_MUSIXMATCH) && Lyrics.musixmatchKeySet(ctx))
            jobs.add(Lyrics.SRC_MUSIXMATCH to { Musixmatch.candidates(ctx, artist, title, freeQuery) })
        val futures = ArrayList<Future<Part>>()
        for ((_, job) in jobs) {
            futures.add(Spotify.IO.submit<Part> {
                LyricsNet.begin()
                val list = try { job() } catch (e: Exception) { emptyList() }
                Part(list, LyricsNet.responses(), LyricsNet.failures())
            })
        }
        val deadline = System.currentTimeMillis() + PROVIDER_TIMEOUT_MS
        val out = ArrayList<LyricsCandidate>()
        for (f in futures) {
            try {
                val p = f.get(Math.max(1L, deadline - System.currentTimeMillis()), TimeUnit.MILLISECONDS)
                LyricsNet.add(p.responses, p.failures)
                out.addAll(p.list)
            } catch (e: Exception) {
                f.cancel(true)
            }
        }
        return out
    }

    private fun lrclib(artist: String, title: String, freeQuery: String?): List<LyricsCandidate> {
        val base = "https://lrclib.net/api/search?"
        if (freeQuery == null) {
            val first = lrclibParse(LyricsNet.get(base + "track_name=" + Spotify.enc(title) + "&artist_name=" + Spotify.enc(artist), 5500))
            if (first.isNotEmpty()) return first
        }
        val q = freeQuery ?: "$artist $title".trim()
        return lrclibParse(LyricsNet.get(base + "q=" + Spotify.enc(q), 5500))
    }

    @JvmStatic
    fun lrclibParse(body: String?): List<LyricsCandidate> {
        if (body == null) return emptyList()
        val a = try { JSONArray(body) } catch (e: Exception) { return emptyList() }
        val out = ArrayList<LyricsCandidate>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            if (o.optBoolean("instrumental", false)) continue
            val synced = if (o.isNull("syncedLyrics")) "" else o.optString("syncedLyrics", "")
            val plain = if (o.isNull("plainLyrics")) "" else o.optString("plainLyrics", "")
            if (synced.isEmpty() && plain.isEmpty()) continue
            val c = LyricsCandidate(Lyrics.SRC_LRCLIB, o.optString("id", ""), o.optString("trackName", ""),
                o.optString("artistName", ""), o.optString("albumName", ""),
                Math.round(o.optDouble("duration", 0.0) * 1000.0),
                if (synced.isNotEmpty()) LyricsCandidate.SYNC_YES else LyricsCandidate.SYNC_NO)
            c.syncedText = synced
            c.plainText = plain
            out.add(c)
        }
        return out
    }

    private fun qq(kw: String): List<LyricsCandidate> = qqParse(LyricsNet.get(
        "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?w=" + Spotify.enc(kw) + "&p=1&n=8&format=json", 5500))

    @JvmStatic
    fun qqParse(body: String?): List<LyricsCandidate> {
        if (body == null) return emptyList()
        val o = try { JSONObject(body) } catch (e: Exception) { return emptyList() }
        val list = o.optJSONObject("data")?.optJSONObject("song")?.optJSONArray("list") ?: return emptyList()
        val out = ArrayList<LyricsCandidate>()
        for (i in 0 until list.length()) {
            val it = list.optJSONObject(i) ?: continue
            val mid = it.optString("songmid", "")
            if (mid.isEmpty()) continue
            out.add(LyricsCandidate(Lyrics.SRC_QQ, mid, it.optString("songname", ""), names(it.optJSONArray("singer")),
                it.optString("albumname", ""), it.optLong("interval", 0) * 1000L, LyricsCandidate.SYNC_UNKNOWN))
        }
        return out
    }

    private fun kugou(kw: String): List<LyricsCandidate> = kugouParse(LyricsNet.get(
        "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=" + Spotify.enc(kw), 5500))

    /**
     * Kugou's lyrics search. Title and artist are read from `song` and `singer`; candidates without a title are left
     * out (the field names are not yet checked against a real answer, docs/PROGRESS.md L1-B).
     */
    @JvmStatic
    fun kugouParse(body: String?): List<LyricsCandidate> {
        if (body == null) return emptyList()
        val o = try { JSONObject(body) } catch (e: Exception) { return emptyList() }
        val a = o.optJSONArray("candidates") ?: return emptyList()
        val out = ArrayList<LyricsCandidate>()
        for (i in 0 until a.length()) {
            val c = a.optJSONObject(i) ?: continue
            val id = c.optString("id", "")
            val key = c.optString("accesskey", "")
            val title = c.optString("song", "").trim()
            if (id.isEmpty() || key.isEmpty() || title.isEmpty()) continue
            val cand = LyricsCandidate(Lyrics.SRC_KUGOU, id, title, c.optString("singer", "").trim(), "",
                c.optLong("duration", 0), LyricsCandidate.SYNC_UNKNOWN)
            cand.accessKey = key
            out.add(cand)
        }
        return out
    }

    // ------------------------------------------------------------------------------------------- loading one

    /** [load] on a worker thread; [cb] runs on the main thread (null when nothing could be loaded). */
    @JvmStatic
    fun load(ctx: Context?, cand: LyricsCandidate, wantKoSub: Boolean, cb: Consumer<Lyrics.Result?>) {
        Spotify.IO.execute {
            val r = try { load(ctx, cand, wantKoSub) } catch (e: Exception) { null }
            Spotify.MAIN.post { cb.accept(r) }
        }
    }

    /** One candidate's lyrics, with [Lyrics.Result.srcDurationMs] set to the candidate's length. Worker thread. */
    @JvmStatic
    fun load(ctx: Context?, cand: LyricsCandidate, wantKoSub: Boolean): Lyrics.Result? {
        val r: Lyrics.Result? = when (cand.provider) {
            Lyrics.SRC_LRCLIB -> Lyrics.parse(cand.syncedText ?: "", cand.plainText ?: "")?.also { it.source = "LRCLIB" }
            Lyrics.SRC_NETEASE -> cand.id.toLongOrNull()?.let { Lyrics.netEaseLyrics(it, wantKoSub) }
            Lyrics.SRC_QQ -> Lyrics.qqLyrics(cand.id, wantKoSub)
            Lyrics.SRC_KUGOU -> cand.accessKey?.let { Lyrics.kugouLyrics(cand.id, it) }
            Lyrics.SRC_MUSIXMATCH -> Musixmatch.load(ctx, cand)
            else -> null
        }
        if (r == null || r.lines.isEmpty()) return null
        r.srcDurationMs = Math.max(0L, cand.durationMs)
        if (wantKoSub) Lyrics.extractDualKoreanLines(r)
        return Lyrics.finish(r, cand.durationMs, wantKoSub)
    }

    // ------------------------------------------------------------------------------------------- loose lookup

    @JvmStatic
    fun looseEnabled(ctx: Context?): Boolean {
        val c = ctx ?: Img.appContext ?: return true
        return MainActivity.prefs(c).getBoolean(PREF_LOOSE, true)
    }

    /** Different recordings when both lengths are known and further apart than [SAME_LENGTH_MS]. */
    @JvmStatic
    fun isLooseLength(trackDurationMs: Long, srcDurationMs: Long): Boolean =
        !(trackDurationMs > 0 && srcDurationMs > 0 && Math.abs(trackDurationMs - srcDurationMs) <= SAME_LENGTH_MS)

    /**
     * L1-B4: lyrics of another version of the same song when the strict lookup found nothing. Same base title and the
     * same main artist only; up to three candidates are loaded in score order (versions tagged live, remix, acoustic… after
     * the others), the first synced one wins, else the first plain one. Off with the `lyr_loose` setting; never for karaoke / instrumental titles. Worker thread.
     */
    @JvmStatic
    fun loose(ctx: Context?, track: Player.Track, wantKoSub: Boolean): Lyrics.Result? {
        if (!looseEnabled(ctx) || isInstrumentalTitle(track.name)) return null
        val base = baseTitle(track.name)
        val artist = Lyrics.primaryArtist(track.artist)
        val baseKey = Lyrics.norm(base)
        if (baseKey.isEmpty() || artist.isEmpty()) return null
        // Musixmatch only with a key known to get synced lyrics (plain partial lyrics are no help here)
        val found = collect(ctx, artist, base, null, includeMusixmatch = Musixmatch.syncConfirmed(ctx))
        val fits = found.filter { Lyrics.norm(baseTitle(it.title)) == baseKey && artistLevel(track.artist, it.artist) == 0 }
        var plain: Lyrics.Result? = null
        // (user 2026-12-01, borrowed timing): the studio version first; another live recording's timing helps less
        val studioFirst = rank(track.name, track.artist, track.duration, fits).sortedBy { if (Lyrics.isVersionMismatch(base, it.title)) 1 else 0 }
        for (c in studioFirst.take(3)) {
            val r = try { load(ctx, c, wantKoSub) } catch (e: Exception) { null } ?: continue
            r.loose = isLooseLength(track.duration, c.durationMs)
            if (r.synced) return r
            if (plain == null) plain = r
        }
        return plain
    }

    /**
     * NetEase song search. `api/search/get/web` first; when its `result` is not an object (it sometimes comes back as
     * an encrypted string) or has no `songs`, `api/cloudsearch/pc` once. Both answer shapes are read
     * (`duration`/`dt`, `artists`/`ar`). A request that got no answer is not repeated. Empty list when nothing.
     */
    @JvmStatic
    fun netEaseSongs(keyword: String): List<LyricsCandidate> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return emptyList()
        val first = try {
            LyricsNet.get("https://music.163.com/api/search/get/web?s=" + Spotify.enc(kw) + "&type=1&limit=10", 5500)
        } catch (e: Exception) {
            return emptyList()
        }
        parseNetEaseSongs(first)?.let {
            debugLog("netease search: web")
            return it
        }
        val second = try {
            LyricsNet.get("https://music.163.com/api/cloudsearch/pc?s=" + Spotify.enc(kw) + "&type=1&limit=10", 5500)
        } catch (e: Exception) {
            return emptyList()
        }
        val songs = parseNetEaseSongs(second) ?: return emptyList()
        debugLog("netease search: cloudsearch")
        return songs
    }

    /** Songs from either NetEase answer shape; null when the body has no `result` object with a `songs` array. */
    @JvmStatic
    fun parseNetEaseSongs(body: String?): List<LyricsCandidate>? {
        if (body == null) return null
        val o = try { JSONObject(body) } catch (e: Exception) { return null }
        val res = o.opt("result") as? JSONObject ?: return null
        val songs = res.optJSONArray("songs") ?: return null
        val out = ArrayList<LyricsCandidate>(songs.length())
        for (i in 0 until songs.length()) {
            val s = songs.optJSONObject(i) ?: continue
            val id = s.optLong("id", -1)
            if (id <= 0) continue
            val dur = if (s.has("duration")) s.optLong("duration", 0) else s.optLong("dt", 0)
            val artists = s.optJSONArray("artists") ?: s.optJSONArray("ar")
            val album = (s.optJSONObject("album") ?: s.optJSONObject("al"))?.optString("name", "") ?: ""
            out.add(LyricsCandidate(Lyrics.SRC_NETEASE, id.toString(), s.optString("name", ""), names(artists), album,
                dur, LyricsCandidate.SYNC_UNKNOWN))
        }
        return out
    }

    /** "A, B" from `[{"name": "A"}, {"name": "B"}]`. */
    internal fun names(a: JSONArray?): String {
        if (a == null) return ""
        val sb = StringBuilder()
        for (i in 0 until a.length()) {
            val n = a.optJSONObject(i)?.optString("name", "")?.trim().orEmpty()
            if (n.isEmpty()) continue
            if (sb.isNotEmpty()) sb.append(", ")
            sb.append(n)
        }
        return sb.toString()
    }

    /** Debug builds only; never the search words, a URL or lyrics. */
    private fun debugLog(msg: String) {
        if (BuildConfig.DEBUG) try { Log.d(TAG, msg) } catch (_: Throwable) {}
    }
}
