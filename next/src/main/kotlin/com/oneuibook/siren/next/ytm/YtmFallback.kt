package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import com.oneuibook.siren.next.playlist.UnifiedPlaylists

/**
 * 폴백 모드 (2.8.0, user 12-12 "스포티파이면 폴백모드 안내 후 유튜브 로그인", meaning confirmed: when Spotify can't play —
 * a free account, the request limit, no device — the same song plays from YouTube Music). The switch is in the Spotify
 * card of Settings > 계정 and on the first-run guide; on by default.
 *
 * Spotify plays are asked with uris only, so the songs' names come from the lists they were shown in ([saw], called by
 * every Spotify song row as it is made). Each wanted song is searched on YouTube Music by title and artist and the
 * closest song row is taken ([pick]); it then plays as any YouTube Music song does (YtmStream, signed out).
 */
object YtmFallback {
    const val PREF = "ytm_fallback"

    /** How many songs from the tapped one on are looked up before playing (searched together; the rest follow). */
    const val AHEAD = 8

    /**
     * The video ids the last fallback play put in place of Spotify's songs (user 12-12 "현재 재생중인 곡 재생소스 확인법
     * 필요함"): the quality line says such a song is a stand-in. Replaced by the next fallback play.
     */
    @Volatile var standIns: Set<String> = emptySet()

    fun isStandIn(videoId: String): Boolean = videoId.isNotEmpty() && videoId in standIns

    fun on(prefs: SharedPreferences): Boolean = prefs.getBoolean(PREF, true)
    fun set(prefs: SharedPreferences, on: Boolean) = prefs.edit().putBoolean(PREF, on).apply()

    /** A Spotify account that can't play through Siren: the Web API's player needs Premium. Unknown: not said. */
    fun cantPlay(product: String?): Boolean = !product.isNullOrEmpty() && product != "premium"

    /** A Spotify play problem that the fallback answers: not a moment's wait, not another device that is gone. */
    fun answers(code: Int, starting: Int, remote: IntArray): Boolean = code != starting && code !in remote

    data class Want(val uri: String, val title: String, val artist: String, val durationMs: Long)

    private const val KEEP = 4000
    private val names = object : LinkedHashMap<String, Want>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Want>?): Boolean = size > KEEP
    }

    /** A Spotify song row was made: its name is kept for a later fallback. */
    fun saw(uri: String, title: String, artist: String, durationMs: Long) {
        if (!uri.startsWith("spotify:track:") || title.isBlank()) return
        synchronized(names) { names[uri] = Want(uri, title, artist, durationMs) }
    }

    fun wanted(uri: String): Want? = synchronized(names) { names[uri] }

    /** The songs to look up: from [index] on, at most [max], those whose names were seen. */
    fun wants(uris: List<String>, index: Int, max: Int = AHEAD): List<Want> =
        uris.drop(index.coerceIn(0, uris.size)).take(max).mapNotNull { wanted(it) }

    /** The most songs of a list looked up: the first [AHEAD] before playing, the rest [AHEAD] at a time while it plays. */
    const val LIST_MAX = 200

    /** What to search YouTube Music for: the title and the first artist. */
    fun query(w: Want): String = (w.title + " " + w.artist.split(Regex("\\s*(,|&|·| feat\\.? )\\s*"))[0]).trim()

    /**
     * The row of [found] that is [w], or null when none surely is (user 12-12 "풀백되는 노래 가끔 딴거 나옴": a stranger's
     * cover video "Coda - Bloody Stream A…" played for Coda's BLOODY STREAM; was: the first song of about the length, else
     * the first song). In this order:
     * 1. a song row of the same title and first artist, lengths within 15 s when both known;
     * 2. a song row of the same first artist, or of the same title, within [CLOSE_MS] (a title or a name written in
     *    another script: 千葉雄喜 / Yuki Chiba);
     * 3. a video by the same artist whose title holds the song's, lengths within 15 s (an official music video).
     */
    fun pick(w: Want, found: List<YtmItem>): YtmItem? {
        val playable = found.filter { it.playable }
        val songs = playable.filter { it.kind == YtmKind.SONG }
        val videos = playable.filter { it.kind == YtmKind.VIDEO }
        fun artistOf(y: YtmItem) = y.artist.ifEmpty { y.subtitle }
        fun gap(y: YtmItem) = if (w.durationMs <= 0 || y.durationMs <= 0) null else kotlin.math.abs(w.durationMs - y.durationMs)
        fun near(y: YtmItem) = (gap(y) ?: 0L) <= YtmMatch.LENGTH_SLACK_MS
        fun close(y: YtmItem) = gap(y)?.let { it <= CLOSE_MS } == true
        val wantTitle = UnifiedPlaylists.norm(w.title)
        val wantArtist = firstArtist(w.artist)
        fun sameArtist(y: YtmItem): Boolean {
            val all = UnifiedPlaylists.norm(artistOf(y)); val first = firstArtist(artistOf(y))
            return wantArtist.isNotEmpty() && first.isNotEmpty() && (wantArtist == first || all.contains(wantArtist) || wantArtist.contains(first))
        }
        return songs.firstOrNull { near(it) && UnifiedPlaylists.sameSong(w.title, w.artist, it.title, artistOf(it)) }
            ?: songs.firstOrNull { close(it) && (sameArtist(it) || (wantTitle.isNotEmpty() && UnifiedPlaylists.norm(it.title) == wantTitle)) }
            ?: videos.firstOrNull { near(it) && sameArtist(it) && wantTitle.isNotEmpty() && plain(it.title).contains(wantTitle) }
    }

    /** A song this close in length, by the same artist or of the same title, is the same song. */
    const val CLOSE_MS = 3_000L

    private fun firstArtist(a: String): String = UnifiedPlaylists.norm(a.split(Regex("\\s*(,|&|;|/|×| x | feat\\.? | ft\\.? |、)\\s*"))[0])

    /** A video title as letters and digits only (its brackets kept: 「夜に駆ける」). */
    private fun plain(t: String): String = t.lowercase().filter { it.isLetterOrDigit() }

    /** [wants] found on YouTube Music, in order (blocking: a worker thread). [search]: one search's rows. */
    fun resolve(wants: List<Want>, search: (String) -> List<YtmItem>): List<YtmItem> {
        if (wants.isEmpty()) return emptyList()
        val out = arrayOfNulls<YtmItem>(wants.size)
        val threads = wants.mapIndexed { i, w ->
            Thread { out[i] = runCatching { pick(w, search(query(w))) }.getOrNull() }.also { it.start() }
        }
        threads.forEach { it.join(20_000) }
        return out.filterNotNull().distinctBy { it.id }
    }
}

/**
 * 폴백 모드 past the tapped song (user 12-12 "넘기기 했을때 폴백이 안되고 걍 건너뛰어버림", recording: ⏭ onto songs Spotify
 * can't play here; Spotify passed over each at 0:00 after ~3 s, and nothing went to YouTube Music). Fed every player
 * state while Spotify plays on this phone; says which songs YouTube Music should play instead:
 * - a song Spotify left by itself (not the user's ⏭ ⏮, not its end) without ever playing: that one, then the one
 *   playing now and those after it;
 * - a song that stays at its start "playing" for [stallMs]: that one and those after it.
 * Once a stand-in played, nothing more until another song plays on Spotify.
 */
class FallbackWatch(private val stallMs: Long = STALL_MS) {
    private var track: com.oneuibook.siren.next.state.Track? = null
    private var since = 0L
    private var progressed = false
    private var playing = false
    private var userMove = false
    private var fired = false

    /** The user moved to another song (⏭ ⏮, a tapped song): the next song change is theirs. */
    fun moved() { userMove = true }

    /** Forget the song watched (nothing plays on Spotify here; a stand-in started). */
    fun reset() { track = null; progressed = false; playing = false; userMove = false; fired = false }

    /**
     * [s]: the player's state; [here]: Spotify plays on this phone's own player; [heardMs]: the furthest place this phone's
     * player itself reported for the song shown (not the bar's own clock, which runs on while a song is stuck). The songs
     * to play from YouTube Music, first one first, or null.
     */
    fun feed(s: com.oneuibook.siren.next.state.PlayerState, here: Boolean, heardMs: Long, now: Long): List<com.oneuibook.siren.next.state.Track>? {
        val t = s.track
        if (t == null || t.id.source != com.oneuibook.siren.next.state.Source.SPOTIFY || !here) { reset(); return null }
        val pos = heardMs
        val left = track
        if (left == null || left.id != t.id) {
            // (a song that was to play, never did, and that the user didn't leave: Spotify passed over it)
            val passedOver = left != null && playing && !progressed && !userMove && !fired
            track = t; since = now; progressed = pos >= PLAYED_MS; playing = s.playback.playing; userMove = false
            if (passedOver) { fired = true; return listOf(left!!, t) + s.upNext }
            return null
        }
        if (pos >= PLAYED_MS) { progressed = true; fired = false }
        if (!s.playback.playing) { since = now; return null }
        playing = true
        if (!progressed && !fired && now - since >= stallMs) { fired = true; return listOf(t) + s.upNext }
        return null
    }

    companion object {
        /** A song at its start this long while "playing" can't be played here. */
        const val STALL_MS = 8_000L
        /** Played: past this much of it. */
        const val PLAYED_MS = 1_000L
    }
}
