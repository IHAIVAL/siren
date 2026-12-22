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
     * 2. the same title within [CLOSE_MS], when the artist is written in another script (千葉雄喜 / Yuki Chiba); or the
     *    same artist and the same album within [CLOSE_MS] with the title in another script, when one row only is so;
     *    or a title that is the other's reading (2b, below);
     * 3. a video by the same artist whose title holds the song's as whole words, lengths within 15 s (an official
     *    music video).
     *
     * 2.8.2, user 12-13 on b106 "블러디 스트림 대체곡인데 왜 죠죠 그 피의 운명이 나오는거야": Coda's BLOODY STREAM played as
     * ジョジョ その血の記憶〜END OF THE WORLD by JO☆STARS ～TOMMY,Coda,JIN～. Rule 2 took "the same artist at the same
     * length, the title in another script" for the same song with no word that the titles were one: any other song of
     * the artist's, or of a group the artist sings in, of that length. Now the album has to be the same too; a song
     * not surely found is not played.
     *
     * 2.8.5, user 12-13 on b108 "없는건 아닌데 못잡네" (ジョジョ〜その血の運命 and 裏切り者のレクイエム - Giorno Ver. marked 재생
     * 불가; YouTube has both). The live probe's rows for the two (run 49096664320): the songs are the first row of
     * their searches, as 'JOJO SONO CHINO SADAME' by '富永TOMMY弘明' and 'Uragirimonono Requiem Giorno Ver.' by
     * '菅野祐悟', a second later each: the title in Latin letters and the artist in kanji, the other way round from
     * Spotify's list, so neither name was the same and no rule took them. Rule 2b: a title that is the other's reading
     * ([KanaReading]: its hiragana and its Latin words in place, no room left over), within [CLOSE_MS], by the same
     * artist or by one artist written in the other script; of several, the row of the song's album, else none unless
     * they are one song. ジョジョ その血の記憶 ("JoJo Sonochino Kioku～end of THE WORLD～", four artists) does not read as
     * その血の運命, and no Japanese title reads as BLOODY STREAM.
     */
    fun pick(w: Want, found: List<YtmItem>): YtmItem? {
        val rows = found.filter { it.playable && !upload(it) && !otherVersion(w.title, it.title) && !lacksVersion(w.title, it.title) }.distinctBy { it.id }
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
        val wantAlbum = UnifiedPlaylists.norm(w.album)
        fun sameAlbum(y: YtmItem) = wantAlbum.isNotEmpty() && UnifiedPlaylists.norm(y.album) == wantAlbum
        // (the title's words whole in a video's: "SPIN" is not in "Spinning Around")
        val wantWords = words(w.title)
        fun holdsTitle(y: YtmItem) = wantWords.isNotBlank() && words(y.title).contains(wantWords)
        // (the same name written in another script, never another name in the same one: "SPIN" by Kroi is not "Spin"
        // by Kurt Darren of the same length, nor is an artist's other song of the same length this one)
        fun otherScript(a: String, b: String) = latin(a) != latin(b)
        // (of several, the song's own audio first, then the nearest in length; a row of no known length after those)
        return songs.filter { near(it) && sameTitle(it) && sameArtist(it) }
            .minWithOrNull(compareBy({ if (it.videoType.endsWith("_ATV")) 0 else 1 }, { gap(it) ?: YtmMatch.LENGTH_SLACK_MS }))
            // (the artist under another script's name: the row of the song's album, else the one artist so named; two
            // artists with that title at that length, one is a cover and which is not known)
            ?: songs.filter { close(it) && sameTitle(it) && otherScript(w.artist, artistOf(it)) }
                .let { c -> c.firstOrNull { sameAlbum(it) } ?: c.takeIf { it.distinctBy { y -> artistNames(artistOf(y)) }.size == 1 }?.first() }
            ?: songs.filter { close(it) && sameArtist(it) && sameAlbum(it) && otherScript(w.title, it.title) }.singleOrNull()
            // (the title's reading, by the same artist or by one artist under the other script's name)
            ?: songs.filter { close(it) && KanaReading.same(w.title, it.title) && (sameArtist(it) ||
                (otherScript(w.artist, artistOf(it)) && wantArtists.size == artistNames(artistOf(it)).size)) }
                .let { c -> c.firstOrNull { sameAlbum(it) } ?: c.takeIf { it.distinctBy { y -> UnifiedPlaylists.norm(y.title) to artistNames(artistOf(y)) }.size == 1 }?.first() }
            ?: rows.firstOrNull { near(it) && sameArtist(it) && holdsTitle(it) }
    }

    /** A title as its words, a space each side of every one: lowercase, whatever is not a letter or digit a gap. */
    private fun words(t: String): String = " " + t.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim() + " "

    /** Written in Latin letters only (no kana, kanji or Hangul). */
    private fun latin(s: String): Boolean = s.none { it.isLetter() && it.code > 0x24F }

    /** A song this close in length, by the same artist or of the same title, is the same song. */
    const val CLOSE_MS = 3_000L

    /** A user's own upload (a lyric video, a cover, an edit), by what YouTube Music says the video is; a podcast's episode. */
    fun upload(y: YtmItem): Boolean = y.videoType.endsWith("_UGC") || y.videoType.contains("PODCAST")

    private val VERSION_WORDS = Regex("\\b(cover(ed)?|remix(ed)?|mix|live|slowed|reverb|sped ?up|nightcore|karaoke|instrumental|inst|acoustic|" +
        "off ?vocal|tv ?size|8d|lyrics?|reaction|amv|mad|piano|guitar|drum|orgel|music ?box|lo-?fi|arrange(d|ment)?|edit|demo|ver(sion)?)\\b", RegexOption.IGNORE_CASE)
    // (原曲歌手 "original singer: …": a karaoke label's take, b106's log: その血の運命 played as 歌っちゃ王's)
    private val VERSION_MARKS = listOf("커버", "라이브", "가사", "자막", "カバー", "ライブ", "歌ってみた", "弾いてみた", "叩いてみた", "カラオケ", "歌詞",
        "原曲歌手", "オルゴール", "ガイド", "インスト", "リミックス", "アレンジ")

    /**
     * [found] names a version (a cover, a live take, a remix, …) that the [want]ed title does not. 3.8.1: a part that
     * only says it is the song as released ("(Original Mix)", "- Single Version", "- Album Ver.") names none.
     */
    fun otherVersion(want: String, found: String): Boolean {
        val f = found.replace(TITLE_PART) { m -> if (asReleased(m.value)) " " else m.value }
        return VERSION_WORDS.findAll(f).any { !want.contains(it.value, ignoreCase = true) } || VERSION_MARKS.any { f.contains(it) && !want.contains(it) }
    }

    /** A title's part in brackets, or after " - " up to the next part. */
    private val TITLE_PART = Regex("[(（\\[【][^)）\\]】]*[)）\\]】]| - (?:(?! - )[^(（\\[【])*")

    /** Every word of [part] is [PLAIN_VERSION]'s and one says which release ("Mix" or "Ver." alone does not). */
    private fun asReleased(part: String): Boolean {
        val ws = words(part).trim().split(' ')
        return ws.all { it in PLAIN_VERSION } && ws.any { it == "single" || it == "album" || it == "original" }
    }

    /**
     * The [want]ed title names a version of its own (after " - ", or in brackets: "- Giorno Ver.", "(EDM ARRANGE VER.)")
     * and [found] does not hold every word of it. b106's log: 裏切り者のレクイエム - Giorno Ver. played as the Diavolo Ver.,
     * CRAZY NOISY BIZARRE TOWN - EDM ARRANGE VER. as the song without it.
     */
    fun lacksVersion(want: String, found: String): Boolean {
        val parts = ArrayList<String>()
        want.indexOf(" - ").let { if (it > 0) parts += want.substring(it + 3) }
        Regex("[(（\\[【]([^)）\\]】]*)[)）\\]】]").findAll(want).forEach { parts += it.groupValues[1] }
        val have = words(found)
        // ("- Single Version", "(Original Mix)", "- Album Ver.": the song as it is everywhere, nothing to hold)
        return parts.filter { p -> VERSION_WORDS.containsMatchIn(p) || VERSION_MARKS.any { p.contains(it) } }
            .map { p -> words(p).trim().split(' ').filter { it.isNotEmpty() } }.filter { ws -> ws.any { it !in PLAIN_VERSION } }
            .any { ws -> ws.any { !have.contains(" $it ") } }
    }
    private val PLAIN_VERSION = setOf("single", "album", "original", "version", "ver", "mix", "the")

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
    /** Songs whose search came without one song row, and when: not asked again for [FAIL_MS]. */
    private val fails = java.util.concurrent.ConcurrentHashMap<String, Long>()
    const val FAIL_MS = 60_000L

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
        bump()
        return Found.Song(y)
    }

    /** What to search YouTube Music's albums for: the song's album and its first artist, when the album is known and is not the song's own name. */
    fun albumQuery(w: Want): String? = w.album.trim().takeIf { it.isNotEmpty() && UnifiedPlaylists.norm(it) != UnifiedPlaylists.norm(w.title) }
        ?.let { (it + " " + w.artist.split(Regex("\\s*(,|&|·| feat\\.? )\\s*"))[0]).trim() }

    /**
     * [w]'s song rows read from album pages (blocking): the albums a search for the song ([query]) and for its album
     * ([albumQuery]) answers ([albumsFor]), those by the song's artist or named as the song or its album, the likeliest
     * [MAX_ALBUMS] of them opened ([tracks]: an album page's songs).
     */
    fun albumTracks(w: Want, albumsFor: (String) -> List<YtmItem>, tracks: (String) -> List<YtmItem>): List<YtmItem> {
        val seen = LinkedHashMap<String, YtmItem>()
        for (q in listOfNotNull(query(w), albumQuery(w)).distinct())
            for (a in runCatching { albumsFor(q) }.getOrDefault(emptyList())) if (a.kind == YtmKind.ALBUM) seen.putIfAbsent(a.id, a)
        val wantTitle = UnifiedPlaylists.norm(w.title)
        val wantAlbum = UnifiedPlaylists.norm(w.album)
        val artists = artistNames(w.artist)
        fun score(a: YtmItem): Int {
            val by = plain(a.artist + " " + a.subtitle)
            val t = UnifiedPlaylists.norm(a.title)
            val named = if (wantAlbum.isNotEmpty() && t == wantAlbum) 2 else if (t == wantTitle) 2 else if (wantTitle.length >= 3 && plain(a.title).contains(wantTitle)) 1 else 0
            val artist = if (artists.any { it.length >= 2 && by.contains(it) }) 3 else 0
            return named + artist
        }
        val out = ArrayList<YtmItem>()
        // (b106, user 12-13: the search showed Coda's BLOODY STREAM single and the song was still not found; which pages
        // were opened and what each listed goes to the self test's row)
        val opened = ArrayList<String>()
        for (a in seen.values.filter { score(it) >= 2 }.sortedByDescending { score(it) }.take(MAX_ALBUMS)) {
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

    /** At most this many album pages are opened for one song. */
    const val MAX_ALBUMS = 3

    /** The account behind the searches changed (signed in or out): what was not found is looked for again. */
    fun forgetMisses() { misses.clear(); fails.clear(); bump() }

    /** Tests: nothing kept from the lookups before. */
    internal fun forgetLookups() { hits.clear(); misses.clear(); fails.clear(); cantHere.clear() }
}
