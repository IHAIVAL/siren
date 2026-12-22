package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.Kind
import com.oneuibook.siren.next.core.ffi.Row
import com.oneuibook.siren.next.core.ffi.fallbackAlbumQuery
import com.oneuibook.siren.next.core.ffi.fallbackAlbums
import com.oneuibook.siren.next.core.ffi.fallbackLacksVersion
import com.oneuibook.siren.next.core.ffi.fallbackOtherVersion
import com.oneuibook.siren.next.core.ffi.fallbackPick
import com.oneuibook.siren.next.core.ffi.fallbackQuery
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.core.ffi.Want as CoreWant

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

    /** Signed in to YouTube Music (a test's own answer). */
    @Volatile var signedIn: () -> Boolean = { YtmAuth.signedIn }

    /** The switch as the user left it: on unless switched off. */
    fun chosen(prefs: SharedPreferences): Boolean = prefs.getBoolean(PREF, true)

    /**
     * 폴백 모드 works: switched on and signed in to YouTube Music (user 12-13 "그럼 지금 사이렌 구현은 유튜브 무직 로그인이
     * 필수가 아니야?" then "ㅇㅇ": sign-in is required; signed out, Korea's search answers without one song, self test
     * 12-13 15:50). Signed out it is off, and on again by itself once signed in.
     */
    fun on(prefs: SharedPreferences): Boolean = chosen(prefs) && signedIn()
    fun set(prefs: SharedPreferences, on: Boolean) = prefs.edit().putBoolean(PREF, on).apply()

    /** The switch is turned [to]: kept; true when YouTube Music's sign-in has to come first (it stays off until then). */
    fun turn(prefs: SharedPreferences, to: Boolean): Boolean { set(prefs, to); return to && !signedIn() }

    /** Says that 폴백 모드 stopped with the sign-out, set by the app. */
    @Volatile var onStopped: (() -> Unit)? = null

    /** YouTube Music was signed out of: 폴백 모드, when it was working, has stopped, and that is said. */
    fun signedOut(prefs: SharedPreferences) { if (chosen(prefs)) onStopped?.invoke() }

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
                    val art: String? = null, val album: String = "", val albumId: String = "",
                    /**
                     * False: the list itself says Spotify can't play this song for this account (the web player's
                     * "playability", the Web API's is_playable). 2.8.2, user 12-13 "넘겨놓고 찾는건 어색하잖아": such a song
                     * is never asked of Spotify, and is looked up before its turn.
                     */
                    val playable: Boolean = true,
                    /**
                     * The list said [playable] in so many words (a row without the field is taken as playable, and says
                     * nothing). 2.10.2, user 12-14 "스포티파이 재생되는걸 갑자기 넘겨버림" (LOOM, every song playable here):
                     * a song its list says Spotify plays is not taken for one Spotify passed over by the order alone.
                     */
                    val listed: Boolean = false)

    private const val KEEP = 4000
    private val names = object : LinkedHashMap<String, Want>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Want>?): Boolean = size > KEEP
    }

    /** A Spotify song row was made: its name is kept for a later fallback. */
    fun saw(uri: String, title: String, artist: String, durationMs: Long, art: String? = null, album: String = "", albumId: String = "",
            playable: Boolean? = null) {
        if (!uri.startsWith("spotify:track:") || title.isBlank()) return
        synchronized(names) {
            val old = names[uri]
            // (a row with no picture, the player's own song, doesn't take the picture a list gave; a row that does not
            // say whether the song can play leaves what a list said)
            names[uri] = Want(uri, title, artist, if (durationMs > 0) durationMs else old?.durationMs ?: 0L,
                art ?: old?.art, album.ifEmpty { old?.album.orEmpty() }, albumId.ifEmpty { old?.albumId.orEmpty() },
                playable ?: old?.playable ?: true, playable != null || old?.listed == true)
        }
    }

    /** Songs Spotify passed over or refused on this phone ([ListFallback]), while the app runs. */
    private val cantHere: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Spotify did not play [uri] on this phone. */
    fun noteCant(uri: String) { if (cantHere.add(uri)) bump() }

    /** Spotify can't play [uri]: its list said so for this account, or it was passed over on this phone. */
    fun unplayable(uri: String): Boolean = wanted(uri)?.playable == false || uri in cantHere

    /** Counts up whenever what is known of a song changes (found, not found, can't play): the rows showing it read again. */
    val changes = kotlinx.coroutines.flow.MutableStateFlow(0)
    private fun bump() { changes.value = changes.value + 1 }

    /**
     * What a list says of a Spotify song before it is played (2.8.2, user 12-13 "그럼 재생 안되는 곡좀 미리 표기해주라니까",
     * "풀백 작동도 미리 표기"): it plays on Spotify; Spotify can't and YouTube Music has it (폴백 모드 will play it); Spotify
     * can't and it is being looked for; Spotify can't and nothing else will play it (폴백 모드 off, or on YouTube Music
     * neither).
     */
    enum class Ahead { PLAYS, STAND_IN, LOOKING, CANT }

    fun ahead(uri: String, on: Boolean, now: Long): Ahead = when {
        !unplayable(uri) -> Ahead.PLAYS
        !on -> Ahead.CANT
        else -> when (known(uri, now)) { true -> Ahead.STAND_IN; false -> Ahead.CANT; null -> Ahead.LOOKING }
    }

    /** Looks a listed song up in the background, set by the app: a row that shows a song Spotify can't play asks once. */
    @Volatile var finder: ((Want) -> Unit)? = null

    /** The stand-in playing: the player's id of it, and the list song (its Spotify uri) it plays for. */
    @Volatile private var standingFor: Pair<String, String>? = null
    fun stoodFor(playerKey: String, uri: String) { standingFor = playerKey to uri }
    /** The list song [playerKey] (the player's song) stands in for, when it is the stand-in. */
    fun standsFor(playerKey: String): String? = standingFor?.takeIf { it.first == playerKey }?.second

    /**
     * The list's song the player's song [playerKey] ("ytm:" + video id) has stood in for, or null: its names and length
     * are what its lyrics are looked up with (b106).
     */
    fun listSong(playerKey: String): Want? {
        val vid = playerKey.removePrefix("ytm:")
        if (vid == playerKey || vid !in standIns) return null
        standingFor?.takeIf { it.first == playerKey }?.let { return wanted(it.second) }
        return hits.entries.firstOrNull { it.value.id == vid }?.let { wanted(it.key) }
    }

    /** What an earlier lookup of [uri] came to: true found, false not on YouTube Music (for [MISS_MS]), null not looked up. */
    fun known(uri: String, now: Long): Boolean? = when {
        hits.containsKey(uri) -> true
        misses[uri]?.let { now - it < MISS_MS } == true -> false
        fails[uri]?.let { now - it < FAIL_MS } == true -> false
        else -> null
    }

    /** The row found for [uri] by an earlier lookup. */
    fun hit(uri: String): YtmItem? = hits[uri]

    fun wanted(uri: String): Want? = synchronized(names) { names[uri] }

    /** What to search YouTube Music for: the title and the first artist. */
    fun query(w: Want): String = fallbackQuery(w.wire())

    /**
     * The row of [found] that is [w], or null when none surely is (core/siren-match, fallback.rs, with each round's
     * reasons): never a user's upload or another version; by title and artist, by one of them when the other is written in
     * another script, or by a title that is the other's reading, within the lengths each allows.
     */
    fun pick(w: Want, found: List<YtmItem>): YtmItem? = fallbackPick(w.wire(), found.map { it.row() })?.let { found[it.toInt()] }

    /** [found] names a version (a cover, a live take, a remix, …) that the [want]ed title does not. */
    fun otherVersion(want: String, found: String): Boolean = fallbackOtherVersion(want.wire(), found.wire())

    /** The [want]ed title names a version of its own ("- Giorno Ver.") and [found] does not hold every word of it. */
    fun lacksVersion(want: String, found: String): Boolean = fallbackLacksVersion(want.wire(), found.wire())

    private fun Want.wire() = CoreWant(title.wire(), artist.wire(), album.wire(), durationMs)

    private fun YtmItem.row() = Row(when (kind) { YtmKind.SONG -> Kind.SONG; YtmKind.VIDEO -> Kind.VIDEO; else -> Kind.PAGE },
        id.wire(), title.wire(), subtitle.wire(), artist.wire(), album.wire(), durationMs, videoType.wire())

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
    /** Songs whose search came without one song row, and when: not asked again for [FAIL_MS]. */
    private val fails = java.util.concurrent.ConcurrentHashMap<String, Long>()
    const val FAIL_MS = 60_000L

    /** A list's song was found on YouTube Music (its Spotify uri, the video id): written down in the app's song links. */
    @Volatile var paired: ((String, String) -> Unit)? = null

    /** The last lookups and what they came to, for the self test (song names; nothing of the account). */
    val log = com.oneuibook.siren.next.playback.RingLog(60) { logClock() }
    /** The log's clock (a test has no phone clock). */
    internal var logClock: () -> Long = { android.os.SystemClock.elapsedRealtime() }

    /**
     * [w] on YouTube Music (blocking: a worker thread). [songs]: the Songs search's rows (songs' own audio, with their
     * albums and lengths); [all]: the plain search's rows (the top result, songs without lengths, music videos), asked
     * only when the songs alone don't have it. What was found is kept, so a song met again (⏮, a list played twice)
     * starts at once.
     */
    fun lookup(w: Want, now: Long, songs: (String) -> List<YtmItem>, all: (String) -> List<YtmItem>,
               albums: (Want) -> List<YtmItem> = { emptyList() }): Found {
        hits[w.uri]?.let { return Found.Song(it) }
        misses[w.uri]?.let { if (now - it < MISS_MS) return Found.None }
        fails[w.uri]?.let { if (now - it < FAIL_MS) return Found.Failed }
        val q = query(w)
        var failed: Exception? = null
        val first = try { songs(q) } catch (e: Exception) { failed = e; emptyList() }
        var rows = first
        var y = pick(w, rows)
        var via = ""
        if (y == null) {
            rows = first + (try { all(q) } catch (e: Exception) { failed = failed ?: e; emptyList() })
            y = pick(w, rows)
        }
        // (2.8.2, user 12-13 "당연히 있는 노래를 못찾고 있음": the phone's search answered without one song row while the
        // song's album was there and its page listed the song: the song is read from its album's page)
        if (y == null) {
            val fromAlbums = try { albums(w) } catch (e: Exception) { failed = failed ?: e; emptyList() }
            if (fromAlbums.isNotEmpty()) { via = " (from its album's page)"; y = pick(w, fromAlbums); rows = rows + fromAlbums }
        }
        fun line(r: YtmItem) = "${r.videoType.removePrefix("MUSIC_VIDEO_TYPE_").ifEmpty { r.kind.name }} '${r.title.take(40)}' by '${r.artist.take(24)}' ${r.durationMs / 1000}s" +
            if (r.album.isNotEmpty()) " on '${r.album.take(28)}'" else ""
        // (no row at all is not "YouTube Music has no such song": the search came back empty or without songs; asked again next time)
        if (y == null && (rows.isEmpty() || failed != null)) {
            // (an answer that came, without one row, is not asked again for a minute; a request that failed is, next time)
            if (failed == null) { fails[w.uri] = now; bump() }
            log.add("search gave no song rows for '${w.title}' / '${w.artist}'" + (failed?.let { ": ${it.javaClass.simpleName} ${it.message.orEmpty().take(60)}" } ?: ""))
            return Found.Failed
        }
        // (b108, user 12-13 "없는건 아닌데 못잡네": a song not taken shows more of what was answered, and its own album)
        log.add("want '${w.title}' / '${w.artist}' ${w.durationMs / 1000}s" + (if (w.album.isNotEmpty()) " on '${w.album.take(28)}'" else "") + ": " +
            (if (y != null) "took " + line(y) + via else "none of ${rows.size} rows [" + rows.distinctBy { it.id }.take(NONE_ROWS).joinToString("; ") { line(it) } + "]"))
        if (y == null) { misses[w.uri] = now; bump(); return Found.None }
        hits[w.uri] = y
        paired?.invoke(w.uri, y.id)
        bump()
        return Found.Song(y)
    }

    /** What to search YouTube Music's albums for: the song's album and its first artist, when the album is known and is not the song's own name. */
    fun albumQuery(w: Want): String? = fallbackAlbumQuery(w.wire())

    /**
     * [w]'s song rows read from album pages (blocking): the albums a search for the song ([query]) and for its album
     * ([albumQuery]) answers ([albumsFor]), those by the song's artist or named as the song or its album, the likeliest
     * three of them opened ([tracks]: an album page's songs).
     */
    fun albumTracks(w: Want, albumsFor: (String) -> List<YtmItem>, tracks: (String) -> List<YtmItem>): List<YtmItem> {
        val seen = LinkedHashMap<String, YtmItem>()
        for (q in listOfNotNull(query(w), albumQuery(w)).distinct())
            for (a in runCatching { albumsFor(q) }.getOrDefault(emptyList())) if (a.kind == YtmKind.ALBUM) seen.putIfAbsent(a.id, a)
        val albums = seen.values.toList()
        val out = ArrayList<YtmItem>()
        // (b106, user 12-13: the search showed Coda's BLOODY STREAM single and the song was still not found; which pages
        // were opened and what each listed goes to the self test's row)
        val opened = ArrayList<String>()
        for (a in fallbackAlbums(w.wire(), albums.map { it.row() }).map { albums[it.toInt()] }) {
            val page = runCatching { tracks(a.id) }
            val list = page.getOrDefault(emptyList())
            opened += "'${a.title.take(36)}' " + (page.exceptionOrNull()?.let { "failed: ${it.javaClass.simpleName} ${it.message.orEmpty().take(50)}" }
                ?: "${list.size} rows, ${list.count { it.playable }} to play [" + list.take(3).joinToString("; ") { "'${it.title.take(28)}' by '${it.artist.take(16)}' ${it.durationMs / 1000}s" } + "]")
            for (t in list) if (t.playable && out.none { it.id == t.id }) out += t
        }
        log.add("album pages for '${w.title}': ${seen.size} albums answered, opened " + opened.joinToString(" | ").ifEmpty { "none" })
        return out
    }

    /** A song not taken: this many of the answered rows go to the log. */
    const val NONE_ROWS = 8

    /** The account behind the searches changed (signed in or out): what was not found is looked for again. */
    fun forgetMisses() { misses.clear(); fails.clear(); bump() }

    /** Tests: nothing kept from the songs and lookups before. */
    internal fun forgetLookups() { synchronized(names) { names.clear() }; hits.clear(); misses.clear(); fails.clear(); cantHere.clear() }
}
