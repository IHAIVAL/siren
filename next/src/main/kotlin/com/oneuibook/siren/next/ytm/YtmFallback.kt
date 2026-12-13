package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import com.oneuibook.siren.next.playlist.UnifiedPlaylists

/**
 * 폴백 모드 (2.8.0, user 12-12 "스포티파이면 폴백모드 안내 후 유튜브 로그인", meaning confirmed: when Spotify can't play —
 * a free account, the request limit, no device — the same song plays from YouTube Music). The switch is in the Spotify
 * card of Settings > 계정 and on the first-run guide; on by default.
 *
 * Spotify plays are asked with uris only, so the songs' names come from the lists they were shown in ([saw], called by
 * every Spotify song row as it is made). A wanted song is searched on YouTube Music by title and artist and the row
 * that surely is it is taken ([pick], [lookup]); it then plays as any YouTube Music song does. Which song of a list
 * is played this way, and how the list goes on after it, is [ListFallback]'s.
 */
object YtmFallback {
    const val PREF = "ytm_fallback"

    /**
     * The video ids played in place of Spotify's songs (user 12-12 "현재 재생중인 곡 재생소스 확인법 필요함"): the quality
     * line says such a song is a stand-in.
     */
    @Volatile var standIns: Set<String> = emptySet()

    fun isStandIn(videoId: String): Boolean = videoId.isNotEmpty() && videoId in standIns

    fun on(prefs: SharedPreferences): Boolean = prefs.getBoolean(PREF, true)
    fun set(prefs: SharedPreferences, on: Boolean) = prefs.edit().putBoolean(PREF, on).apply()

    /** A Spotify account that can't play through Siren: the Web API's player needs Premium. Unknown: not said. */
    fun cantPlay(product: String?): Boolean = !product.isNullOrEmpty() && product != "premium"

    /** A Spotify play problem that the fallback answers: not a moment's wait, not another device that is gone. */
    fun answers(code: Int, starting: Int, remote: IntArray): Boolean = code != starting && code !in remote

    /**
     * A refusal that is not about the song asked: the request limit (429), an account without Premium, no player to
     * play on (0). The songs after it go to YouTube Music without asking Spotify first, for a while.
     */
    fun wholesale(code: Int, reason: String, message: String): Boolean =
        code == 429 || code == 0 || (code == 403 && (reason.contains("PREMIUM", true) || message.contains("premium", true)))

    data class Want(val uri: String, val title: String, val artist: String, val durationMs: Long,
                    /** The song's picture and album as its list showed them, for 이어서 재생 while a stand-in plays. */
                    val art: String? = null, val album: String = "", val albumId: String = "")

    private const val KEEP = 4000
    private val names = object : LinkedHashMap<String, Want>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Want>?): Boolean = size > KEEP
    }

    /** A Spotify song row was made: its name is kept for a later fallback. */
    fun saw(uri: String, title: String, artist: String, durationMs: Long, art: String? = null, album: String = "", albumId: String = "") {
        if (!uri.startsWith("spotify:track:") || title.isBlank()) return
        synchronized(names) {
            val old = names[uri]
            // (a row with no picture, the player's own song, doesn't take the picture a list gave)
            names[uri] = Want(uri, title, artist, if (durationMs > 0) durationMs else old?.durationMs ?: 0L,
                art ?: old?.art, album.ifEmpty { old?.album.orEmpty() }, albumId.ifEmpty { old?.albumId.orEmpty() })
        }
    }

    fun wanted(uri: String): Want? = synchronized(names) { names[uri] }

    /** What to search YouTube Music for: the title and the first artist. */
    fun query(w: Want): String = (w.title + " " + w.artist.split(Regex("\\s*(,|&|·| feat\\.? )\\s*"))[0]).trim()

    /**
     * The row of [found] that is [w], or null when none surely is. User 12-12 "풀백되는 노래 가끔 딴거 나옴" (a stranger's
     * cover video "Coda - Bloody Stream A…" played for Coda's BLOODY STREAM) and 12-13 "곡 누르면 정식곡 안나오고 다른거
     * 나옴". What YouTube Music's search really answers (CI probe 12-13): every row comes as a "song", uploads by anyone
     * included ("SPIN (Cover)", "SPIN - Kroi (slowed + reverb)"), told apart only by its video type. So:
     * - an upload by a user ([upload]) is never taken, nor a row whose title names another version ([otherVersion]:
     *   cover, live, remix, slowed, karaoke, …) that the wanted title does not;
     * - a song's own audio comes before a music video;
     * and of what is left, in this order:
     * 1. the same title and artist, lengths within 15 s when both known;
     * 2. the same title, or the same artist, within [CLOSE_MS], when the other of the two is written in another script
     *    (千葉雄喜 / Yuki Chiba; 死ぬか生きるか / Shinuka Ikiruka);
     * 3. a video by the same artist whose title holds the song's, lengths within 15 s (an official music video).
     */
    fun pick(w: Want, found: List<YtmItem>): YtmItem? {
        val rows = found.filter { it.playable && !upload(it) && !otherVersion(w.title, it.title) }.distinctBy { it.id }
            .sortedBy { if (it.videoType.endsWith("_ATV")) 0 else 1 }
        val songs = rows.filter { it.kind == YtmKind.SONG }
        fun artistOf(y: YtmItem) = y.artist.ifEmpty { y.subtitle }
        fun gap(y: YtmItem) = if (w.durationMs <= 0 || y.durationMs <= 0) null else kotlin.math.abs(w.durationMs - y.durationMs)
        fun near(y: YtmItem) = (gap(y) ?: 0L) <= YtmMatch.LENGTH_SLACK_MS
        fun close(y: YtmItem) = gap(y)?.let { it <= CLOSE_MS } == true
        val wantTitle = UnifiedPlaylists.norm(w.title)
        val wantArtists = artistNames(w.artist)
        fun sameArtist(y: YtmItem): Boolean {
            val theirs = artistNames(artistOf(y))
            return wantArtists.any { a -> theirs.any { b -> a == b || (a.length >= 3 && b.contains(a)) || (b.length >= 3 && a.contains(b)) } }
        }
        fun sameTitle(y: YtmItem) = wantTitle.isNotEmpty() && UnifiedPlaylists.norm(y.title) == wantTitle
        // (the same name written in another script, never another name in the same one: "SPIN" by Kroi is not "Spin"
        // by Kurt Darren of the same length, nor is an artist's other song of the same length this one)
        fun otherScript(a: String, b: String) = latin(a) != latin(b)
        // (of several, the song's own audio first, then the nearest in length; a row of no known length after those)
        return songs.filter { near(it) && sameTitle(it) && sameArtist(it) }
            .minWithOrNull(compareBy({ if (it.videoType.endsWith("_ATV")) 0 else 1 }, { gap(it) ?: YtmMatch.LENGTH_SLACK_MS }))
            ?: songs.firstOrNull { close(it) && ((sameTitle(it) && otherScript(w.artist, artistOf(it))) || (sameArtist(it) && otherScript(w.title, it.title))) }
            ?: rows.firstOrNull { near(it) && sameArtist(it) && wantTitle.isNotEmpty() && plain(it.title).contains(wantTitle) }
    }

    /** Written in Latin letters only (no kana, kanji or Hangul). */
    private fun latin(s: String): Boolean = s.none { it.isLetter() && it.code > 0x24F }

    /** A song this close in length, by the same artist or of the same title, is the same song. */
    const val CLOSE_MS = 3_000L

    /** A user's own upload (a lyric video, a cover, an edit), by what YouTube Music says the video is; a podcast's episode. */
    fun upload(y: YtmItem): Boolean = y.videoType.endsWith("_UGC") || y.videoType.contains("PODCAST")

    private val VERSION_WORDS = Regex("\\b(cover(ed)?|remix(ed)?|live|slowed|reverb|sped ?up|nightcore|karaoke|instrumental|inst|acoustic|" +
        "off ?vocal|tv ?size|8d|lyrics?|reaction|amv|mad|piano|guitar|drum|ver(sion)?)\\b", RegexOption.IGNORE_CASE)
    private val VERSION_MARKS = listOf("커버", "라이브", "가사", "자막", "カバー", "ライブ", "歌ってみた", "弾いてみた", "叩いてみた", "カラオケ", "歌詞")

    /** [found] names a version (a cover, a live take, a remix, …) that the [want]ed title does not. */
    fun otherVersion(want: String, found: String): Boolean =
        VERSION_WORDS.findAll(found).any { !want.contains(it.value, ignoreCase = true) } || VERSION_MARKS.any { found.contains(it) && !want.contains(it) }

    /**
     * An artist line's names: each artist, and for "sana (sajou no hana)" both the name and the one in brackets
     * (YouTube Music and Spotify each list such an artist under either).
     */
    private fun artistNames(a: String): Set<String> {
        val out = LinkedHashSet<String>()
        for (part in a.split(Regex("\\s*(,|&|;|/|×| x | feat\\.? | ft\\.? |、| 및 | and )\\s*"))) {
            UnifiedPlaylists.norm(part).let { if (it.isNotEmpty()) out += it }
            Regex("[(（\\[]([^)）\\]]+)[)）\\]]").findAll(part).forEach { m -> plain(m.groupValues[1]).let { if (it.isNotEmpty()) out += it } }
        }
        return out
    }

    /** A video title as letters and digits only (its brackets kept: 「夜に駆ける」). */
    private fun plain(t: String): String = t.lowercase().filter { it.isLetterOrDigit() }

    /** What a lookup came to. */
    sealed interface Found {
        data class Song(val item: YtmItem) : Found
        /** YouTube Music answered and none of its rows surely is the song. */
        object None : Found
        /** The search itself failed (no network, YouTube Music refused): not kept, asked again next time. */
        object Failed : Found
    }

    private val hits = java.util.concurrent.ConcurrentHashMap<String, YtmItem>()
    private val misses = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** A song not found is looked for again after this long. */
    const val MISS_MS = 10 * 60_000L

    /** The last lookups and what they came to, for the self test (song names; nothing of the account). */
    val log = com.oneuibook.siren.next.playback.RingLog(24) { logClock() }
    /** The log's clock (a test has no phone clock). */
    internal var logClock: () -> Long = { android.os.SystemClock.elapsedRealtime() }

    /**
     * [w] on YouTube Music (blocking: a worker thread). [songs]: the Songs search's rows (songs' own audio, with their
     * albums and lengths); [all]: the plain search's rows (the top result, songs without lengths, music videos), asked
     * only when the songs alone don't have it. What was found is kept, so a song met again (⏮, a list played twice)
     * starts at once.
     */
    fun lookup(w: Want, now: Long, songs: (String) -> List<YtmItem>, all: (String) -> List<YtmItem>): Found {
        hits[w.uri]?.let { return Found.Song(it) }
        misses[w.uri]?.let { if (now - it < MISS_MS) return Found.None }
        val q = query(w)
        var failed: Exception? = null
        val first = try { songs(q) } catch (e: Exception) { failed = e; emptyList() }
        var rows = first
        var y = pick(w, rows)
        if (y == null) {
            rows = first + (try { all(q) } catch (e: Exception) { failed = failed ?: e; emptyList() })
            y = pick(w, rows)
        }
        fun line(r: YtmItem) = "${r.videoType.removePrefix("MUSIC_VIDEO_TYPE_").ifEmpty { r.kind.name }} '${r.title.take(40)}' by '${r.artist.take(24)}' ${r.durationMs / 1000}s"
        if (y == null && rows.isEmpty() && failed != null) {
            log.add("search failed '${w.title}' / '${w.artist}': ${failed.javaClass.simpleName} ${failed.message.orEmpty().take(60)}")
            return Found.Failed
        }
        log.add("want '${w.title}' / '${w.artist}' ${w.durationMs / 1000}s: " +
            (if (y != null) "took " + line(y) else "none of ${rows.size} rows [" + rows.take(4).joinToString("; ") { line(it) } + "]"))
        if (y == null) { misses[w.uri] = now; return Found.None }
        hits[w.uri] = y
        return Found.Song(y)
    }

    /** Tests: nothing kept from the lookups before. */
    internal fun forgetLookups() { hits.clear(); misses.clear() }
}
