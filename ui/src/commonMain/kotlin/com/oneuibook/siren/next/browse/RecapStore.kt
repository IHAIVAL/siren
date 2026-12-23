package com.oneuibook.siren.next.browse

import android.content.Context
import com.oneuibook.siren.next.core.ffi.Month
import com.oneuibook.siren.next.core.ffi.Play
import com.oneuibook.siren.next.core.ffi.RecapFile
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import com.oneuibook.siren.next.core.ffi.Period as CorePeriod
import com.oneuibook.siren.next.core.ffi.Summary as CoreSummary

/**
 * The app's own play history, by song and month (old Recap): each song counted once when it starts playing, from every
 * source. The local recap shows the plays not from Spotify; the song info panel reads one song's history ([statsFor]).
 * Kept by the core (core/siren-sync, recap.rs) in filesDir/recap_v1.json, at most [MAX] song-month buckets (then the [KEEP] played last; 2.0.0 item 10 T3: it was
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
    /** (the core's limits) */
    const val MAX = 6000
    const val KEEP = 5000

    /** One song in one month (yyyy-MM). Summaries reuse it for artists and albums (then [name] is theirs). */
    data class Entry(
        val id: String, val uri: String, val name: String, val artist: String, val album: String, val art: String,
        val durationMs: Long, val plays: Int, val listenedMs: Long, val lastPlayedAt: Long, val ym: String,
    ) {
        internal constructor(m: Month) : this(m.id, m.uri, m.name, m.artist, m.album, m.art, m.durationMs, m.plays, m.listenedMs, m.lastPlayedAt, m.ym)
    }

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
    private var kept: RecapFile? = null
    private val io = Executors.newSingleThreadExecutor { Thread(it, "recap").apply { isDaemon = true } }
    @Volatile private var lastCounted: String? = null
    /** The clock (tests set it). */
    @JvmStatic var now: () -> Long = System::currentTimeMillis

    private fun file(c: Context): RecapFile = synchronized(lock) { kept ?: RecapFile.open(c.filesDir.absolutePath.wire(), ym()).also { kept = it } }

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
    fun record(c: Context, t: Track, at: Long = now()) = file(c).record(Play(t.id.value.wire(), uriOf(t).wire(), t.title.wire(), t.artist.wire(),
        t.album.wire(), t.artUrl.wire(), at, t.durationMs, ym(at), atNight(at)))

    private fun of(s: CoreSummary) = Summary(s.plays, s.ms, s.tracks.map { Entry(it) }, s.artists.map { Entry(it) }, s.albums.map { Entry(it) })

    /**
     * Totals and the [most] top songs, artists and albums of [period]; [localOnly]: the plays not from Spotify (the local
     * recap).
     */
    fun summary(c: Context, period: Period, localOnly: Boolean, most: Int = Int.MAX_VALUE): Summary =
        of(file(c).summary(when (period) { Period.MONTH -> CorePeriod.MONTH; Period.YEAR -> CorePeriod.YEAR; Period.ALL -> CorePeriod.ALL }, localOnly, ym(), most.toUInt()))

    fun statsFor(c: Context, t: Track): SongStats {
        val cal = Calendar.getInstance().apply { timeInMillis = now(); add(Calendar.MONTH, -11) }
        val f = SimpleDateFormat("yyyy-MM", Locale.US)
        val last12 = List(12) { f.format(cal.time).also { cal.add(Calendar.MONTH, 1) } }
        val s = file(c).stats(t.id.value.wire(), t.artist.wire(), t.album.wire(), last12)
        return SongStats(s.plays, s.listenedMs, s.firstYm, s.lastPlayedAt, s.months.toIntArray(), s.rankMonth, s.rankYear, s.artistRankMonth,
            s.artistRankYear, s.artistTop.map { Entry(it) }, s.albumPlays)
    }

    /** The [n] songs played last, newest first (the feedback page's "last plays", old PlayWatch.recent). */
    fun recent(c: Context, n: Int): List<Entry> = file(c).recent(n.toUInt()).map { Entry(it) }

    // ---- what the app's own mixes are made of (docs/UNIFIED_GAPS_PLAN.md §3.2), most played first; off the main thread

    /** The songs played most in the months [months] ([months]). */
    fun often(c: Context, months: List<String>, n: Int): List<Entry> = file(c).often(months, n.toUInt()).map { Entry(it) }

    /** The songs once played [least] times or more, and not since [before]. */
    fun missed(c: Context, before: Long, least: Int, n: Int): List<Entry> = file(c).missed(before, least, n.toUInt()).map { Entry(it) }

    /** The songs played most between ten in the evening and five in the morning. */
    fun atNight(c: Context, n: Int): List<Entry> = file(c).atNight(n.toUInt()).map { Entry(it) }

    /** The songs of [artist], alone or with others. */
    fun byArtist(c: Context, artist: String, n: Int): List<Entry> = file(c).byArtist(artist.wire(), n.toUInt()).map { Entry(it) }

    /** This month and the [n] - 1 before it. */
    fun months(n: Int): List<String> {
        val cal = Calendar.getInstance().apply { timeInMillis = now(); set(Calendar.DAY_OF_MONTH, 1) }
        return List(n) { ym(cal.timeInMillis).also { cal.add(Calendar.MONTH, -1) } }
    }

    private fun atNight(at: Long): Boolean = Calendar.getInstance().apply { timeInMillis = at }.get(Calendar.HOUR_OF_DAY).let { it >= 22 || it < 5 }

    /** Forgets what was read (tests, and a restore of the settings backup). */
    fun reset() = synchronized(lock) { kept = null; lastCounted = null }

    // ---- Spotify's own history (2.0.0 item 10 T2)

    /** The imported history: plays, the first and last play, when it was imported. */
    class ImportInfo(val plays: Int, val from: Long, val until: Long, val at: Long)

    /**
     * Spotify's history read from its files ([SpotifyHistory]) becomes the imported history, in place of any imported
     * before (a newer export holds all of an older one). Plays of at least 30 s count; every play's time adds to the time
     * listened. Returns the plays counted. On the calling thread.
     */
    fun importHistory(c: Context, plays: List<SpotifyHistory.Play>): Int {
        val month = SimpleDateFormat("yyyy-MM", Locale.US)
        return file(c).import(plays.map { Play(it.id.wire(), it.uri.wire(), it.name.wire(), it.artist.wire(), it.album.wire(), "", it.at, it.ms, month.format(Date(it.at)), atNight(it.at)) }, now())
    }

    /** The imported history goes. */
    fun clearImport(c: Context) = file(c).clearImport()

    /** What was imported (null: nothing). */
    fun importInfo(c: Context): ImportInfo? = file(c).importInfo()?.let { ImportInfo(it.plays, it.from, it.until, it.at) }

    /** Spotify's plays (imported and Siren's own) of the months starting with [ymPrefix] ("2026-12", "2025"; null: all). */
    fun history(c: Context, ymPrefix: String?, most: Int = Int.MAX_VALUE): Summary = of(file(c).history(ymPrefix.wire(), most.toUInt()))

    /** The years Spotify's plays span, newest first ("연도별 순위"). */
    fun historyYears(c: Context): List<String> = file(c).historyYears()
}
