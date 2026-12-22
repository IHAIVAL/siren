package com.oneuibook.siren.next.browse

import android.content.Context
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The app's own play history, by song and month (old Recap): each song counted once when it starts playing, from every
 * source. The local recap shows the plays not from Spotify; the song info panel reads one song's history ([statsFor]).
 * Kept in filesDir/recap_v1.json, at most [MAX] song-month buckets (then the [KEEP] played last; 2.0.0 item 10 T3: it was
 * 600 / 500, a few months of listening).
 *
 * Spotify's own history brought in (2.0.0 item 10 T2, [importHistory]) is kept beside it in [IMPORT_FILE], by song and month
 * too; everything that reads Spotify's plays (the summaries, a song's history) reads both, and where a song's month is in
 * both, the larger count only (the plays Siren counted are in Spotify's history as well: one side, never both).
 */
object RecapStore {
    const val FILE = "recap_v1.json"
    /** Spotify's own history, imported (T2). */
    const val IMPORT_FILE = "recap_spotify.json"
    const val MAX = 6000
    const val KEEP = 5000

    /** One song in one month (yyyy-MM). Summaries reuse it for artists and albums (then [name] is theirs). */
    data class Entry(
        val id: String, val uri: String, val name: String, val artist: String, val album: String, val art: String,
        val durationMs: Long, val plays: Int, val listenedMs: Long, val lastPlayedAt: Long, val ym: String,
    )

    class Summary(val totalPlays: Int, val totalMs: Long, val topTracks: List<Entry>, val topArtists: List<Entry>, val topAlbums: List<Entry>)

    /** Your own history of one song (all sources), for the song info panel. */
    class SongStats(
        val plays: Int, val listenedMs: Long, val firstYm: String?, val lastPlayedAt: Long,
        /** Plays in each of the last 12 months, oldest first; [11] is this month. */
        val months: IntArray,
        /** Its place among your top songs / the artist's among your top artists, this month and this year (0: not there). */
        val rankMonth: Int, val rankYear: Int, val artistRankMonth: Int, val artistRankYear: Int,
        /** Your most played songs by the same artist (all time, up to 5, may include this one). */
        val artistTop: List<Entry>,
        /** Plays per song name on the same album (all time), by lower-case name. */
        val albumPlays: Map<String, Int>,
    )

    enum class Period { MONTH, YEAR, ALL }

    private val lock = Any()
    private var cache: MutableList<Entry>? = null
    /** The imported history (null: not read yet), when it was imported and its plays' span, and the two lists together. */
    private var imported: List<Entry>? = null
    private var importInfo: ImportInfo? = null
    private var merged: List<Entry>? = null
    private var file: File? = null
    private val io = Executors.newSingleThreadExecutor { Thread(it, "recap").apply { isDaemon = true } }
    @Volatile private var lastCounted: String? = null
    /** The clock (tests set it). */
    @JvmStatic var now: () -> Long = System::currentTimeMillis

    fun ym(at: Long = now()): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(at))

    /** A Spotify song's uri from its track id; other sources' ids are their own uri. */
    fun uriOf(t: Track): String {
        val v = t.id.value
        return if (v.startsWith(Source.SPOTIFY.prefix + ":")) "spotify:track:" + v.substringAfter(':') else v
    }

    /**
     * Called by the player on every playback state: counts the song once when it is first seen playing (old
     * Recap.spotifyState / LocalMusic.recordPlay). Writes off the main thread.
     */
    fun onState(c: Context, t: Track?, playing: Boolean) {
        if (t == null || !playing || t.title.isEmpty()) return
        if (t.id.value == lastCounted) return
        lastCounted = t.id.value
        val app = c.applicationContext ?: c
        val at = now()
        io.execute { record(app, t, at) }
    }

    /** Counts one play of [t] (on the calling thread). */
    fun record(c: Context, t: Track, at: Long = now()) {
        if (t.title.isEmpty()) return
        val m = ym(at)
        val dur = if (t.durationMs > 10_000L) t.durationMs else 195_000L
        synchronized(lock) {
            val list = load(c)
            val i = list.indexOfFirst { it.id == t.id.value && it.ym == m }
            val old = list.getOrNull(i)
            val e = old?.copy(plays = old.plays + 1, listenedMs = old.listenedMs + dur, lastPlayedAt = at, art = old.art.ifEmpty { t.artUrl.orEmpty() })
                ?: Entry(t.id.value, uriOf(t), t.title, t.artist, t.album, t.artUrl.orEmpty(), dur, 1, dur, at, m)
            if (i >= 0) list[i] = e else list += e
            merged = null
            if (list.size > MAX) {
                list.sortByDescending { it.lastPlayedAt }
                while (list.size > KEEP) list.removeAt(list.lastIndex)
            }
            save(c)
        }
    }

    private fun isSpotify(e: Entry) = e.uri.startsWith("spotify:") || e.id.startsWith("spotify:") || e.id.startsWith(SpotifyHistory.NAME_PREFIX)

    /** Totals and top songs, artists and albums of [period]; [localOnly]: the plays not from Spotify (the local recap). */
    fun summary(c: Context, period: Period, localOnly: Boolean): Summary {
        val curYm = ym()
        val curY = curYm.take(4)
        val tracks = LinkedHashMap<String, Entry>()
        val artists = LinkedHashMap<String, Entry>()
        val albums = LinkedHashMap<String, Entry>()
        var plays = 0
        var ms = 0L
        fun add(map: MutableMap<String, Entry>, key: String, e: Entry, name: String) {
            val x = map[key]
            map[key] = x?.copy(plays = x.plays + e.plays, listenedMs = x.listenedMs + e.listenedMs) ?: e.copy(name = name)
        }
        synchronized(lock) {
            for (e in if (localOnly) load(c) else all(c)) {
                if (localOnly && isSpotify(e)) continue
                if (period == Period.MONTH && e.ym != curYm) continue
                if (period == Period.YEAR && !e.ym.startsWith(curY)) continue
                plays += e.plays
                ms += e.listenedMs
                add(tracks, e.id, e, e.name)
                if (e.artist.isNotEmpty()) add(artists, e.artist, e, e.artist)
                if (e.album.isNotEmpty()) add(albums, e.album, e, e.album)
            }
        }
        fun top(m: Map<String, Entry>) = m.values.sortedByDescending { it.plays }
        return Summary(plays, ms, top(tracks), top(artists), top(albums))
    }

    fun statsFor(c: Context, t: Track): SongStats {
        val id = t.id.value
        val cal = Calendar.getInstance().apply { timeInMillis = now(); add(Calendar.MONTH, -11) }
        val f = SimpleDateFormat("yyyy-MM", Locale.US)
        val last12 = List(12) { f.format(cal.time).also { cal.add(Calendar.MONTH, 1) } }
        val months = IntArray(12)
        var plays = 0; var ms = 0L; var first: String? = null; var last = 0L
        val byArtist = LinkedHashMap<String, Entry>()
        val albumPlays = LinkedHashMap<String, Int>()
        synchronized(lock) {
            for (e in all(c)) {
                if (e.id == id) {
                    plays += e.plays; ms += e.listenedMs; last = maxOf(last, e.lastPlayedAt)
                    if (first == null || e.ym < first!!) first = e.ym
                    val k = last12.indexOf(e.ym)
                    if (k >= 0) months[k] += e.plays
                }
                if (t.artist.isNotEmpty() && t.artist == e.artist) byArtist[e.id] = byArtist[e.id]?.let { it.copy(plays = it.plays + e.plays) } ?: e
                if (t.album.isNotEmpty() && t.album == e.album && e.name.isNotEmpty()) {
                    val k = e.name.lowercase(Locale.ROOT)
                    albumPlays[k] = (albumPlays[k] ?: 0) + e.plays
                }
            }
        }
        val month = summary(c, Period.MONTH, false)
        val year = summary(c, Period.YEAR, false)
        fun rank(l: List<Entry>, key: String, byId: Boolean) =
            if (key.isEmpty()) 0 else l.indexOfFirst { key == if (byId) it.id else it.name } + 1
        return SongStats(plays, ms, first, last, months, rank(month.topTracks, id, true), rank(year.topTracks, id, true),
            rank(month.topArtists, t.artist, false), rank(year.topArtists, t.artist, false),
            byArtist.values.sortedByDescending { it.plays }.take(5), albumPlays)
    }

    /** The [n] songs played last, newest first (the feedback page's "last plays", old PlayWatch.recent). */
    fun recent(c: Context, n: Int): List<Entry> = synchronized(lock) { load(c).sortedByDescending { it.lastPlayedAt }.take(n) }

    /** Forgets what was read (tests, and a restore of the settings backup). */
    fun reset() = synchronized(lock) { cache = null; file = null; lastCounted = null; imported = null; importInfo = null; merged = null }

    // ---- Spotify's own history (2.0.0 item 10 T2)

    /** The imported history: plays, the first and last play, when it was imported. */
    class ImportInfo(val plays: Int, val from: Long, val until: Long, val at: Long)

    /**
     * Spotify's history read from its files ([SpotifyHistory]) becomes the imported history, in place of any imported
     * before (a newer export holds all of an older one). Plays of at least [SpotifyHistory.MIN_PLAY_MS] count; every
     * play's time adds to the time listened. Returns the plays counted. On the calling thread.
     */
    fun importHistory(c: Context, plays: List<SpotifyHistory.Play>): Int {
        val buckets = LinkedHashMap<String, Entry>()
        var n = 0
        var from = Long.MAX_VALUE; var until = 0L
        for (p in plays) {
            val m = ym(p.at)
            val k = p.id + "\u0000" + m
            val counted = if (p.ms >= SpotifyHistory.MIN_PLAY_MS) 1 else 0
            if (counted == 0 && p.ms <= 0) continue
            n += counted
            from = minOf(from, p.at); until = maxOf(until, p.at)
            val x = buckets[k]
            buckets[k] = if (x == null) Entry(p.id, p.uri, p.name, p.artist, p.album, "", p.ms, counted, p.ms, p.at, m)
                else x.copy(plays = x.plays + counted, listenedMs = x.listenedMs + p.ms, lastPlayedAt = maxOf(x.lastPlayedAt, p.at),
                    durationMs = maxOf(x.durationMs, p.ms), album = x.album.ifEmpty { p.album }, uri = x.uri.ifEmpty { p.uri })
        }
        val list = buckets.values.filter { it.plays > 0 || it.listenedMs > 0 }
        val info = ImportInfo(n, if (n == 0) 0L else from, until, now())
        synchronized(lock) {
            val a = JSONArray()
            for (e in list) a.put(JSONObject().put("id", e.id).put("uri", e.uri).put("name", e.name).put("artist", e.artist).put("album", e.album)
                .put("dur", e.durationMs).put("plays", e.plays).put("ms", e.listenedMs).put("ts", e.lastPlayedAt).put("ym", e.ym))
            runCatching {
                val f = File(c.filesDir, IMPORT_FILE)
                val tmp = File(f.path + ".tmp")
                tmp.writeText(JSONObject().put("plays", info.plays).put("from", info.from).put("until", info.until).put("at", info.at)
                    .put("items", a).toString())
                tmp.renameTo(f)
            }
            imported = list; importInfo = info; merged = null
        }
        return n
    }

    /** The imported history goes. */
    fun clearImport(c: Context) = synchronized(lock) {
        File(c.filesDir, IMPORT_FILE).delete()
        imported = emptyList(); importInfo = null; merged = null
    }

    /** What was imported (null: nothing). */
    fun importInfo(c: Context): ImportInfo? = synchronized(lock) { loadImport(c); importInfo }

    /** Spotify's plays (imported and Siren's own) of the months starting with [ymPrefix] ("2026-12", "2025"; null: all). */
    fun history(c: Context, ymPrefix: String?): Summary {
        val tracks = LinkedHashMap<String, Entry>()
        val artists = LinkedHashMap<String, Entry>()
        val albums = LinkedHashMap<String, Entry>()
        var plays = 0; var ms = 0L
        fun add(map: MutableMap<String, Entry>, key: String, e: Entry, name: String) {
            val x = map[key]
            map[key] = x?.copy(plays = x.plays + e.plays, listenedMs = x.listenedMs + e.listenedMs, art = x.art.ifEmpty { e.art }) ?: e.copy(name = name)
        }
        synchronized(lock) {
            for (e in all(c)) {
                if (!isSpotify(e) || (ymPrefix != null && !e.ym.startsWith(ymPrefix))) continue
                plays += e.plays; ms += e.listenedMs
                add(tracks, e.id, e, e.name)
                if (e.artist.isNotEmpty()) add(artists, e.artist, e, e.artist)
                if (e.album.isNotEmpty()) add(albums, e.album, e, e.album)
            }
        }
        fun top(m: Map<String, Entry>) = m.values.filter { it.plays > 0 }.sortedByDescending { it.plays }
        return Summary(plays, ms, top(tracks), top(artists), top(albums))
    }

    /** The years Spotify's plays span, newest first ("연도별 순위"). */
    fun historyYears(c: Context): List<String> = synchronized(lock) {
        all(c).asSequence().filter { isSpotify(it) && it.plays > 0 }.map { it.ym.take(4) }.distinct().sortedDescending().toList()
    }

    private fun loadImport(c: Context): List<Entry> {
        imported?.let { return it }
        val out = ArrayList<Entry>()
        runCatching {
            val f = File(c.filesDir, IMPORT_FILE)
            if (f.exists()) {
                val o = JSONObject(f.readText())
                val a = o.getJSONArray("items")
                for (i in 0 until a.length()) {
                    val e = a.optJSONObject(i) ?: continue
                    out += Entry(e.optString("id"), e.optString("uri"), e.optString("name"), e.optString("artist"), e.optString("album"), "",
                        e.optLong("dur"), e.optInt("plays"), e.optLong("ms"), e.optLong("ts"), e.optString("ym"))
                }
                importInfo = ImportInfo(o.optInt("plays"), o.optLong("from"), o.optLong("until"), o.optLong("at"))
            }
        }
        imported = out
        return out
    }

    /**
     * Siren's own plays and the imported ones together: a song's month in both is taken from the side with more plays
     * (Siren's covers its art), so no play is counted twice.
     */
    private fun all(c: Context): List<Entry> {
        merged?.let { return it }
        val own = load(c)
        val imp = loadImport(c)
        if (imp.isEmpty()) return own.also { merged = it }
        val byKey = LinkedHashMap<String, Entry>(own.size + imp.size)
        for (e in own) byKey[e.id + "\u0000" + e.ym] = e
        for (e in imp) {
            val k = e.id + "\u0000" + e.ym
            val x = byKey[k]
            byKey[k] = if (x == null) e else if (e.plays > x.plays) e.copy(art = x.art) else x
        }
        return byKey.values.toList().also { merged = it }
    }

    private fun load(c: Context): MutableList<Entry> {
        cache?.let { return it }
        val out = ArrayList<Entry>()
        val f = File(c.filesDir, FILE).also { file = it }
        runCatching {
            if (f.exists()) {
                val a = JSONArray(f.readText())
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    val dur = o.optLong("dur", 180_000L)
                    out += Entry(o.optString("id"), o.optString("uri"), o.optString("name"), o.optString("artist"), o.optString("album"),
                        o.optString("art"), dur, o.optInt("plays", 1), o.optLong("ms", dur), o.optLong("ts", 0L), o.optString("ym", ym()))
                }
            }
        }
        cache = out
        return out
    }

    private fun save(c: Context) {
        val l = cache ?: return
        val a = JSONArray()
        for (e in l) a.put(JSONObject().put("id", e.id).put("uri", e.uri).put("name", e.name).put("artist", e.artist).put("album", e.album)
            .put("art", e.art).put("dur", e.durationMs).put("plays", e.plays).put("ms", e.listenedMs).put("ts", e.lastPlayedAt).put("ym", e.ym))
        runCatching { (file ?: File(c.filesDir, FILE)).writeText(a.toString()) }
    }
}
