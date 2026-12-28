package com.oneuibook.siren.next.ytm

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.Kind
import com.oneuibook.siren.next.core.ffi.Row
import com.oneuibook.siren.next.core.ffi.Failed
import com.oneuibook.siren.next.core.ffi.KnownListener
import com.oneuibook.siren.next.core.ffi.KnownSongs
import com.oneuibook.siren.next.core.ffi.ListSong
import com.oneuibook.siren.next.core.ffi.Ordinary
import com.oneuibook.siren.next.core.ffi.LookedUp
import com.oneuibook.siren.next.core.ffi.RowKind
import com.oneuibook.siren.next.core.ffi.YtmAnswer
import com.oneuibook.siren.next.core.ffi.YtmPages
import com.oneuibook.siren.next.core.ffi.YtmRow
import com.oneuibook.siren.next.core.ffi.YtmSearches
import com.oneuibook.siren.next.core.ffi.YtmStreams
import com.oneuibook.siren.next.core.ffi.fallbackAlbumQuery
import com.oneuibook.siren.next.core.ffi.fallbackAnswers
import com.oneuibook.siren.next.core.ffi.fallbackCantPlay
import com.oneuibook.siren.next.core.ffi.fallbackLacksVersion
import com.oneuibook.siren.next.core.ffi.fallbackOtherVersion
import com.oneuibook.siren.next.core.ffi.fallbackPick
import com.oneuibook.siren.next.core.ffi.fallbackQuery
import com.oneuibook.siren.next.core.ffi.fallbackWholesale
import com.oneuibook.siren.next.core.wire
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import com.oneuibook.siren.next.core.ffi.Want as CoreWant

/**
 * 폴백 모드 (2.8.0, user 12-12 "스포티파이면 폴백모드 안내 후 유튜브 로그인", meaning confirmed: when Spotify can't play —
 * a free account, the request limit, no device — the same song plays from YouTube Music). The switch is in the Spotify
 * card of Settings > 계정 and on the first-run guide; on by default.
 *
 * Spotify plays are asked with uris only, so the songs' names come from the lists they were shown in ([saw], called by
 * every Spotify song row as it is made). A wanted song is searched on YouTube Music by title and artist and the row
 * that surely is it is taken ([pick], [lookup]); it then plays as any YouTube Music song does. Which song of a list
 * is played this way, and how the list goes on after it, is the core's (siren-play's stand_in.rs).
 */
object YtmFallback {
    const val PREF = "ytm_fallback"

    /** What the core knows of the songs: their names, which Spotify can't play here, what lookups came to (siren-play's known.rs). */
    internal val songs = KnownSongs(object : KnownListener {
        override fun changed() = changes.update { it + 1 }
        override fun log(line: String) = log.add(line)
    })

    /** The video ids played in place of Spotify's songs (user 12-12 "현재 재생중인 곡 재생소스 확인법 필요함"): the quality line says so. */
    fun isStandIn(videoId: String): Boolean = videoId.isNotEmpty() && songs.isStandIn("ytm:$videoId".wire())

    /** What the stand-in [videoId] is when it is a video of ordinary YouTube, not the recording itself; else null. */
    fun ordinary(videoId: String): Ordinary? = if (videoId.isEmpty()) null else songs.ordinaryOf("ytm:$videoId".wire())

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
    fun cantPlay(product: String?): Boolean = fallbackCantPlay(product?.wire())

    /** A Spotify play problem that the fallback answers: not a moment's wait, not another device that is gone. */
    fun answers(code: Int): Boolean = fallbackAnswers(code)

    /**
     * A refusal that is not about the song asked: the request limit (429), an account without Premium, no player to
     * play on (0). The songs after it go to YouTube Music without asking Spotify first, for a while.
     */
    fun wholesale(code: Int, reason: String, message: String): Boolean = fallbackWholesale(code, reason.wire(), message.wire())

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
                    val listed: Boolean = false) {
        internal fun core() = ListSong(uri.wire(), title.wire(), artist.wire(), durationMs, art?.wire(), album.wire(), albumId.wire(), playable, listed)
        companion object {
            internal fun of(w: ListSong) = Want(w.uri, w.title, w.artist, w.durationMs, w.art, w.album, w.albumId, w.playable, w.listed)
        }
    }

    /** A Spotify song row was made: its name is kept for a later fallback. [playable]: what its list says, null when it says nothing. */
    fun saw(uri: String, title: String, artist: String, durationMs: Long, art: String? = null, album: String = "", albumId: String = "",
            playable: Boolean? = null) = songs.saw(Want(uri, title, artist, durationMs, art, album, albumId).core(), playable)

    /** Spotify did not play [uri] on this phone. */
    fun noteCant(uri: String) = songs.noteCant(uri.wire())

    /** Spotify can't play [uri]: its list said so for this account, or it was passed over on this phone. */
    fun unplayable(uri: String): Boolean = songs.unplayable(uri.wire())

    /** Counts up whenever what is known of a song changes (found, not found, can't play): the rows showing it read again. */
    val changes = MutableStateFlow(0)

    /**
     * What a list says of a Spotify song before it is played (2.8.2, user 12-13 "그럼 재생 안되는 곡좀 미리 표기해주라니까",
     * "풀백 작동도 미리 표기"): it plays on Spotify; Spotify can't and YouTube Music has it (폴백 모드 will play it); Spotify
     * can't and it is being looked for; Spotify can't and nothing else will play it (폴백 모드 off, or on YouTube Music
     * neither).
     */
    enum class Ahead { PLAYS, STAND_IN, LOOKING, CANT }

    fun ahead(uri: String, on: Boolean, now: Long): Ahead = Ahead.entries[songs.ahead(uri.wire(), on, now).ordinal]

    /** Looks a listed song up in the background, set by the app: a row that shows a song Spotify can't play asks once. */
    @Volatile var finder: ((Want) -> Unit)? = null

    /** The player's song [playerKey] ("ytm:" + video id, a file's id) plays in the place of the list's song [uri]. */
    fun stoodFor(playerKey: String, uri: String) = songs.standsIn(playerKey.wire(), uri.wire())
    /** The list song [playerKey] (the player's song) stands in for, when it is the stand-in. */
    fun standsFor(playerKey: String): String? = songs.standsFor(playerKey.wire())

    /**
     * The list's song the player's song [playerKey] has stood in for, or null: its names and length
     * are what its lyrics are looked up with (b106).
     */
    fun listSong(playerKey: String): Want? = songs.listSong(playerKey.wire())?.let(Want::of)

    /** What an earlier lookup of [uri] came to: true found, false not on YouTube Music (for [MISS_MS]), null not looked up. */
    fun known(uri: String, now: Long): Boolean? = songs.known(uri.wire(), now)

    /** The row found for [uri] by an earlier lookup. */
    fun hit(uri: String): YtmItem? = songs.hit(uri.wire())?.app()

    fun wanted(uri: String): Want? = songs.wanted(uri.wire())?.let(Want::of)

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

        fun core() = LookedUp((this as? Song)?.item?.core(), this === Failed)
    }

    /** A song not found is looked for again after this long, one whose search came without one song row after this long. */
    const val MISS_MS = 10 * 60_000L
    const val FAIL_MS = 60_000L

    /** The last lookups and what they came to, for the self test (song names; nothing of the account). */
    val log = com.oneuibook.siren.next.playback.RingLog(60) { logClock() }
    /** The log's clock (a test has no phone clock). */
    internal var logClock: () -> Long = { android.os.SystemClock.elapsedRealtime() }

    /**
     * [w] on YouTube Music (blocking: a worker thread). [songs]: the Songs search's rows (songs' own audio, with their
     * albums and lengths); [all]: the plain search's rows (the top result, songs without lengths, music videos), asked
     * only when the songs alone don't have it. What was found is kept, so a song met again (⏮, a list played twice)
     * starts at once. [ordinary]: what asks ordinary YouTube when the account gets no songs at all (docs/YT_PLAIN_PLAN.md).
     */
    fun lookup(w: Want, now: Long, songs: (String) -> List<YtmItem>, all: (String) -> List<YtmItem>,
               albums: (Want) -> List<YtmItem> = { emptyList() }, ordinary: YtmStreams? = null): Found {
        val l = this.songs.lookUp(w.core(), now, object : YtmSearches {
            override fun songs(query: String) = answer { songs(query) }
            override fun all(query: String) = answer { all(query) }
            override fun albumSongs(w: ListSong) = answer { albums(Want.of(w)) }
        }, ordinary)
        return l.song?.let { Found.Song(it.app()) } ?: if (l.failed) Found.Failed else Found.None
    }

    /** What [ask] answers, or how it failed. */
    private fun answer(ask: () -> List<YtmItem>): YtmAnswer = try { YtmAnswer(ask().map { it.core() }, null) }
        catch (e: Exception) { YtmAnswer(emptyList(), Failed(e.javaClass.simpleName.wire(), e.message.wire())) }

    /** What to search YouTube Music's albums for: the song's album and its first artist, when the album is known and is not the song's own name. */
    fun albumQuery(w: Want): String? = fallbackAlbumQuery(w.wire())

    /**
     * [w]'s song rows read from album pages (blocking): the albums a search for the song ([query]) and for its album
     * ([albumQuery]) answers ([albumsFor]), those by the song's artist or named as the song or its album, the likeliest
     * three of them opened ([tracks]: an album page's songs).
     */
    fun albumTracks(w: Want, albumsFor: (String) -> List<YtmItem>, tracks: (String) -> List<YtmItem>): List<YtmItem> =
        songs.albumTracks(w.core(), object : YtmPages {
            override fun albums(query: String) = answer { albumsFor(query) }
            override fun tracks(album: String) = answer { tracks(album) }
        }).map { it.app() }

    /** The account behind the searches changed (signed in or out): what was not found is looked for again. */
    fun forgetMisses() = songs.forgetMisses()

    /** Tests: nothing kept from the songs and lookups before. */
    internal fun forgetLookups() = songs.forget()
}

private fun YtmItem.core() = YtmRow(RowKind.entries[kind.ordinal], id.wire(), title.wire(), subtitle.wire(), artist.wire(), album.wire(), albumId.wire(),
    artistId.wire(), thumb.wire(), durationMs, videoType.wire())

private fun YtmRow.app() = YtmItem(YtmKind.entries[kind.ordinal], id, title, subtitle, artist, album, albumId, artistId, thumb, durationMs, videoType)
