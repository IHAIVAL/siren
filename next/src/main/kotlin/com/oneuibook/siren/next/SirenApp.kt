package com.oneuibook.siren.next

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.output.LocalRoutes
import com.oneuibook.siren.next.playback.PlaybackService
import com.oneuibook.siren.next.playback.PlayerControls
import com.oneuibook.siren.next.playback.StorePlayer
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.lyrics.Fill
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.lyrics.SyncPick

/** The app's single objects (one store, one Spotify client, one session), wired once. */
class SirenApp : Application() {
    lateinit var store: PlayerStore
        private set
    lateinit var auth: SpotifyAuth
        private set
    lateinit var api: SpotifyApi
        private set
    lateinit var spotify: SpotifyPlayback
        internal set // the behaviour tests drive one that answers from fixtures
    lateinit var sessionPlayer: StorePlayer
        private set
    lateinit var art: TrackArtStore
    /**
     * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 3, user 12-21 "움직이는 커버도 전용 미러 필요", card 12-22 01:38 KST "플레이어 화면만"):
     * the art of Apple's moving covers, made from each clip's first picture ([com.oneuibook.siren.next.art.Clip.still]): its
     * cover, colours and mirror sheet, for the player's stage while that clip shows. Lists, the bar, the widget and the
     * notification keep [art].
     */
    lateinit var motionArt: TrackArtStore
        internal set // tests put in a store with a made-up cover
    lateinit var routes: LocalRoutes
        internal set
    /** Spotify Canvas, the songs' looping clips (docs/CANVAS_PLAN.md), asked and kept with the art. */
    lateinit var canvas: com.oneuibook.siren.next.art.CanvasStore
    /** 2.5.2 M1–M6: Apple Music's moving covers, where a song has no Canvas. */
    lateinit var motion: com.oneuibook.siren.next.art.MotionStore
        internal set // tests put in one over a made-up Spotify
    /**
     * 3.2.0 C1–C6 (docs/CUSTOM_MOTION_PLAN.md): the user's own moving covers, bound to a song or an album on this device;
     * shown before Canvas and Apple's (user card 12-19 19:21 KST "내 영상 먼저").
     */
    lateinit var myMotion: com.oneuibook.siren.next.art.MyMotionStore
        internal set // tests put in one that reads made-up files
    /**
     * b83 item 7: an album page's square moving cover asked for ([com.oneuibook.siren.next.art.MotionStore.followPage]):
     * the album's uri ("spotify:album:…" / "apple:album:…"), its artist and its name; b83 item 8, its editor's notes
     * too ([notes]). [cover] false: the page shows no cover (Apple's album list), its notes only.
     */
    var followAlbumPage: (uri: String, artist: String, name: String, cover: Boolean) -> Unit = { _, _, _, _ -> }
        internal set
    /** b83 item 8: Apple Music's editor's notes on album pages (Spotify albums too, by the same Apple album). */
    lateinit var notes: com.oneuibook.siren.next.art.AlbumNotes
        internal set // tests put in one that reads made-up notes
    /** How the clips are played (tests: a player that needs no surface and a made-up frame). */
    var clips: com.oneuibook.siren.next.playback.ClipPlayers = com.oneuibook.siren.next.playback.MediaClips
        internal set
    /**
     * "가사 여기서 시작" / "지금 시작" / Aa's ±0.25 s: how far each song's lyrics are moved (ms, later = positive), and
     * where another version's lyrics start (old lyr_off_ / lyr_borrow_, kept per song).
     */
    lateinit var lyricOffsets: com.oneuibook.siren.next.lyrics.LyricOffsets
        internal set
    /** b67 C1/C2: the lyrics' one clock (page, preview, translation follow, a tap on a line). */
    val lyricClock = com.oneuibook.siren.next.state.LyricClock()
    lateinit var browse: com.oneuibook.siren.next.browse.BrowseModel
        internal set // the behaviour tests put in a signed-in fixture library
    lateinit var lyrics: LyricsStore
    /** Lyrics linked to a song by hand (the Aa menu's "가사 직접 연결"). */
    lateinit var lyricsLink: com.oneuibook.siren.next.lyrics.LyricsLink
        internal set
    /** The song whose lyrics are being linked by hand (the sheet is open), or null. */
    var linking by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.state.Track?>(null)
    /** The song whose lyrics are being written or edited by hand ("가사 직접 입력·편집", old LyricsEdit). */
    var editing by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.state.Track?>(null)
    /** The song whose "가사 공유" line list is up (old shareLyricsMenu). */
    var sharing by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.browse.ShareLines?>(null)
    /** 3.2.0 C3: the "내 움직이는 커버" sheet's song / album, or null. */
    var myMotionAsk by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.browse.MyMotionAsk?>(null)
    /** 3.3.0 E3: the cover edit screen, over everything (a photo of the user's cover, a shared playlist's cover). */
    var coverEdit by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.browse.CoverEditJob?>(null)
    /** The song whose "가사 출처" sheet is up. */
    var lyricsInfo by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.state.Track?>(null)
    /** "이어서 재생": Spotify's queue, or the rest of the playlist / album (b30). */
    lateinit var upNext: com.oneuibook.siren.next.spotify.UpNext
        internal set // tests put in a store with made-up lyrics

    val main = Handler(Looper.getMainLooper())
    /** An activity of the app is on screen (MainActivity onStart / onStop; speed plan S2: work made ahead slows down). */
    @Volatile var onScreen = false
        set(v) {
            if (field && !v) leftAt = SystemClock.elapsedRealtime()
            field = v
            if (::away.isInitialized) away.app(v)
            if (::remoteCard.isInitialized) remoteCard.app(v)
            if (::dormant.isInitialized) dormant.look()
        }
    /** When the app last left the screen. */
    private var leftAt = 0L
    /** The test app's sleep mode, the one gate for everything the app does by itself (the release app: always awake). */
    lateinit var dormant: com.oneuibook.siren.next.rest.Dormant
        private set
    /** 2.8.7: the other Connect device's songs followed with the app off screen, for the session's card ([com.oneuibook.siren.next.spotify.AwayFollow]). */
    private lateinit var away: com.oneuibook.siren.next.spotify.AwayFollow
    /** User 12-23: the notification while this phone is only another device's remote (no media session then, [gate]). */
    lateinit var remoteCard: com.oneuibook.siren.next.playback.RemoteCard
        private set
    /** Song tempos (old TrackBpm): the quality line's BPM; [com.oneuibook.siren.next.playback.TrackBpm.forVersion] for borrowed lyrics. */
    lateinit var tempo: com.oneuibook.siren.next.playback.TrackBpm
        private set
    /** The sleep timer (⋮ > 슬립 타이머, the account popup's tile): pauses, fading the in-app player out first. */
    val sleep by lazy { com.oneuibook.siren.next.playback.SleepTimer(store, { play.toggle() }, { k -> play.setLevel(k) { SpotifyWebDevice.setLevel(it) } }, main) }
    /** On-device music (N11): the library, its player, and the one way to the player's commands for both sources. */
    lateinit var library: com.oneuibook.siren.next.local.LocalLibrary
    /** The user's music servers inside 내 기기 음악 (docs/NETWORK_SOURCES_PLAN.md). */
    lateinit var net: com.oneuibook.siren.next.net.NetMusic
        internal set
    lateinit var local: com.oneuibook.siren.next.local.LocalPlayback
        internal set
    lateinit var play: com.oneuibook.siren.next.playback.PlayRouter
        internal set
    /** 2.5.2 B-3: the lyric line for the lock screen (off unless Settings > Lyrics turns it on). */
    lateinit var lockLyrics: com.oneuibook.siren.next.playback.LockLyrics
        private set
    /** Shared playlists and the app's own likes (＋), PORT_PLAN 3.1–3.2. */
    lateinit var playlists: com.oneuibook.siren.next.playlist.UnifiedPlaylists
        internal set
    /** A shared playlist playing: Spotify and on-device songs in one queue (PORT_PLAN 3.2). */
    lateinit var mixed: com.oneuibook.siren.next.playlist.MixedQueue
        internal set
    /** The app's likes and playlist adds, sent to Spotify in batches (PORT_PLAN 3.3). */
    lateinit var sync: com.oneuibook.siren.next.spotify.SpotifySync
        internal set
    /** YouTube Music likes, given to the account when signed in (the app's own like stays either way). */
    lateinit var ytmLikes: com.oneuibook.siren.next.ytm.YtmLikes
    /** Siren 링크: the user's other Sirens on the same Wi-Fi (hand over, remote). */
    lateinit var link: com.oneuibook.siren.next.link.Link
        internal set
    /** Siren 링크 L3: shared playlists, the app's likes and lyric links kept the same on the user's paired Sirens. */
    val share = com.oneuibook.siren.next.link.LinkShare(this)
    /** Lyrics linked by hand (kept in files/). */
    lateinit var lyricPins: com.oneuibook.siren.next.lyrics.LyricsPins
    val io = Executors.newFixedThreadPool(4)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: ListenableFuture<MediaController>? = null
    /** The behaviour tests play on this phone with no media service to bind to (Robolectric answers the bind with no name). */
    internal var noSession = false

    /** 폴백 모드 inside the Spotify list playing: which of its songs YouTube Music plays in Spotify's place. */
    private val listFallback = com.oneuibook.siren.next.ytm.ListFallback(SystemClock::elapsedRealtime,
        known = { com.oneuibook.siren.next.ytm.YtmFallback.known(it, SystemClock.elapsedRealtime()) },
        noted = { com.oneuibook.siren.next.ytm.YtmFallback.noteCant(it) },
        say = { com.oneuibook.siren.next.ytm.YtmFallback.log.add("list: $it") },
        check = { spotify.askState() })
    /** A stand-in is being looked up and its song is shown in the player meanwhile: the song shown before it, to put back. */
    private var lookingBack: com.oneuibook.siren.next.state.PlayerState? = null
    private var looking = false
    /** One stand-in at a time: a newer one, or another play, makes an older lookup's answer stale. */
    private var standInGen = 0
    /** While a stand-in plays: its id, where the list plays from and the list's songs after it ([standInOverlay]). */
    private var standInId: com.oneuibook.siren.next.state.TrackId? = null
    private var standInContext: com.oneuibook.siren.next.state.PlayContext? = null
    private var standInAfter: List<com.oneuibook.siren.next.state.Track> = emptyList()
    /** Where Spotify last said it plays from, on this phone. */
    private var lastSpotifyContext: com.oneuibook.siren.next.state.PlayContext? = null
    private var lastSawTrack: com.oneuibook.siren.next.state.TrackId? = null

    /** "Headphones gone" that is only the sound moving to an output picked in Siren (3.8.1): nothing pauses. */
    private fun ownSwitch(): Boolean = ::routes.isInitialized && routes.switching()

    private fun fallbackOn(): Boolean = com.oneuibook.siren.next.ytm.YtmFallback.on(getSharedPreferences("siren", Context.MODE_PRIVATE))

    /** 폴백 모드 on with an account that can't play through Spotify at all: every play goes to YouTube Music. */
    private fun fallbackAlways(): Boolean {
        val product = if (::browse.isInitialized) browse.profile.value?.product else null
        return fallbackOn() && com.oneuibook.siren.next.ytm.YtmFallback.cantPlay(product)
    }

    private fun repeatAll(): Boolean = store.value.repeat == com.oneuibook.siren.next.state.RepeatMode.ALL

    /** The list place of the stand-in playing now, or null. */
    private fun standInNow(): Int? = listFallback.standIn.takeIf { it >= 0 && standInId != null && store.value.track?.id == standInId && local.owns }

    private fun forgetStandIn() { standInGen++; standInId = null; standInContext = null; standInAfter = emptyList(); looking = false; lookingBack = null }

    /**
     * 2.8.2 (user 12-13 "넘겨놓고 찾는건 어색하잖아"): while [w] is looked up, the player shows it, paused at 0, not the song
     * Spotify went on to (which has let go). Spotify's own states are not read meanwhile ([looking]).
     */
    private fun showLooking(w: com.oneuibook.siren.next.ytm.YtmFallback.Want) {
        val s = store.value
        if (!looking) lookingBack = s
        looking = true
        val t = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId.of(com.oneuibook.siren.next.state.Source.SPOTIFY, w.uri.removePrefix("spotify:track:")),
            w.title, w.artist, w.album, w.durationMs, w.art, albumId = w.albumId)
        if (s.track?.id != t.id) store.update { it.withTrack(t, it.palette).let { n -> n.copy(playback = n.playback.copy(playing = false, positionMs = 0, reportedAtMs = SystemClock.elapsedRealtime())) } }
    }

    /** The lookup is over and nothing plays in its place: the song shown before it is back, paused. */
    private fun endLooking(restore: Boolean) {
        val back = lookingBack
        looking = false; lookingBack = null
        if (restore && back != null && !local.owns) back.track?.let { t ->
            store.update { it.withTrack(t, back.palette, back.upNext).let { n -> n.copy(playback = back.playback.copy(playing = false, positionMs = back.playback.positionAt(SystemClock.elapsedRealtime()), reportedAtMs = SystemClock.elapsedRealtime())) } }
        }
    }

    /** The songs after the list's [from]-th that Spotify can't play here are looked up now (and their streams asked for), before their turn. */
    /**
     * A list shows a song Spotify can't play: it is looked up on YouTube Music, so its row can say whether 폴백 모드
     * will play it (2.8.2, user 12-13 "풀백 작동도 미리 표기"). One at a time, off the playing lookups' threads, a few
     * waiting at most (the rows on screen; a long list's others ask when they are scrolled to).
     */
    private fun lookForMark(w: com.oneuibook.siren.next.ytm.YtmFallback.Want) {
        if (!fallbackOn() || com.oneuibook.siren.next.ci.Ci.on || android.os.Build.FINGERPRINT == "robolectric") return
        if (markWaiting.size >= 6 || !markWaiting.add(w.uri)) return
        markIo.execute { try { lookUp(w) } catch (_: Exception) {} finally { markWaiting.remove(w.uri) } }
    }
    private val markIo by lazy { Executors.newSingleThreadExecutor() }
    private val markWaiting: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private fun lookAhead(from: Int) {
        if (!fallbackOn() || com.oneuibook.siren.next.ci.Ci.on || android.os.Build.FINGERPRINT == "robolectric") return
        val fb = com.oneuibook.siren.next.ytm.YtmFallback
        for (u in listFallback.ahead(from)) fb.wanted(u)?.let { w ->
            io.execute {
                val f = lookUp(w)
                fb.log.add("looked up ahead '${w.title.take(40)}': " + (if (f is com.oneuibook.siren.next.ytm.YtmFallback.Found.Song) "found" else if (f is com.oneuibook.siren.next.ytm.YtmFallback.Found.None) "not there" else "no answer"))
                if (f is com.oneuibook.siren.next.ytm.YtmFallback.Found.Song) runCatching { com.oneuibook.siren.next.ytm.YtmStream.resolve(f.item.id) }
            }
        }
    }

    /**
     * What [com.oneuibook.siren.next.ytm.ListFallback] says, done: a song of the list from YouTube Music, or the list from
     * Spotify again. [fresh]: Spotify was just found not to play the song (said on screen); [budget]: how many songs
     * that are on neither may be passed in a row.
     */
    private fun goList(act: com.oneuibook.siren.next.ytm.ListFallback.Act?, fresh: Boolean = false, budget: Int = 12) {
        val lf = listFallback
        when (act) {
            null -> {}
            is com.oneuibook.siren.next.ytm.ListFallback.Act.Spotify -> {
                val uris = lf.uris
                val ctx = lf.contextUri
                val uri = uris.getOrNull(act.index) ?: return
                com.oneuibook.siren.next.ytm.YtmFallback.log.add("list #${act.index} from Spotify again (dir ${act.dir})")
                forgetStandIn()
                lookAhead(act.index)
                // (Spotify's own half of the router's play: the list kept stays, asked with the way it was moving)
                lf.asked(ctx, uris, act.index, act.dir)
                local.stopForOther()
                if (ctx != null) spotify.playContext(ctx, uri, uris, act.index) else spotify.playUris(uris, act.index)
            }
            is com.oneuibook.siren.next.ytm.ListFallback.Act.StandIn -> standIn(act, fresh, budget)
        }
    }

    /** The list's song [act] names, looked up on YouTube Music and played from there; not found: said, and the list goes on. */
    private fun standIn(act: com.oneuibook.siren.next.ytm.ListFallback.Act.StandIn, fresh: Boolean, budget: Int) {
        val fb = com.oneuibook.siren.next.ytm.YtmFallback
        val lf = listFallback
        val uri = lf.uris.getOrNull(act.index) ?: return
        val gen = ++standInGen
        fb.log.add("list #${act.index} of ${lf.uris.size} stands in (dir ${act.dir}" + (if (act.parked) ", Spotify went on" else "") + (if (fresh) ", found out now" else "") + ")")
        // (Spotify went on to another song by itself: it lets go at once, so that song is not heard while this one is looked up)
        if (act.parked && spotify.inAppActive && !local.owns) spotify.yieldToOther()
        // (on neither: the list goes on in the way it was moving; a tapped song leaves things as they are)
        fun onward() {
            val next = if (budget > 0) lf.notFound(act, repeatAll(), fallbackAlways()) else null
            if (next == null) endLooking(restore = true)
            goList(next, false, budget - 1)
        }
        // (폴백 모드 went off meanwhile, signed out of YouTube Music: nothing is looked up, the list goes on with Spotify's songs)
        if (!fallbackOn()) { onward(); return }
        val w = fb.wanted(uri)
        // (an episode, the owner's own file: nothing to look for)
        if (w == null) { onward(); return }
        val already = fb.known(uri, SystemClock.elapsedRealtime())
        // (not looked up yet: said, and the player shows the song being looked for instead of the one Spotify went on to)
        if (already == null) {
            if (fresh || act.parked) say(getString(R.string.fallback_looking, w.title))
            if (act.parked && !local.owns) showLooking(w)
        }
        io.execute {
            val found = lookUp(w)
            main.post {
                if (gen != standInGen) return@post
                when (found) {
                    is com.oneuibook.siren.next.ytm.YtmFallback.Found.Song -> startStandIn(act, found.item)
                    else -> {
                        // (said once: a song known to be on neither is passed quietly the next time round; a tapped one is always answered)
                        if (already == null || act.dir == 0) say(getString(if (found is com.oneuibook.siren.next.ytm.YtmFallback.Found.Failed) R.string.fallback_failed else R.string.fallback_none, w.title))
                        onward()
                    }
                }
            }
        }
    }

    /** [w] on YouTube Music: the Songs search first, the plain search when that doesn't have it (a worker thread). */
    private fun lookUp(w: com.oneuibook.siren.next.ytm.YtmFallback.Want): com.oneuibook.siren.next.ytm.YtmFallback.Found {
        val c = com.oneuibook.siren.next.ytm.Ytm.catalog
        val fb = com.oneuibook.siren.next.ytm.YtmFallback
        // (the plain search's answer is asked once: its songs first, its albums when it has no song for this)
        val asked = HashMap<String, com.oneuibook.siren.next.ytm.YtmSearch>()
        fun plain(q: String) = asked.getOrPut(q) { c.search(q) }
        return synchronized(lookLock) {
            fb.lookup(w, SystemClock.elapsedRealtime(),
                songs = { q -> c.searchList(q, com.oneuibook.siren.next.ytm.YtmCatalog.PARAMS_SONGS) },
                all = { q -> plain(q).let { r -> listOfNotNull(r.top) + r.songs + r.videos } },
                albums = { want -> fb.albumTracks(want, { q -> plain(q).albums }, { id -> c.detail(id, com.oneuibook.siren.next.ytm.YtmKind.ALBUM).tracks }) })
        }
    }
    /**
     * Siren 링크 (plan §6, 3): another device's song file this one doesn't have, as the same song on YouTube Music by
     * 폴백 모드's pick rules (a worker thread); null when there is none.
     */
    fun ytmSame(title: String, artist: String, durationMs: Long): com.oneuibook.siren.next.ytm.YtmItem? =
        (lookUp(com.oneuibook.siren.next.ytm.YtmFallback.Want("link:$title|$artist", title, artist, durationMs))
            as? com.oneuibook.siren.next.ytm.YtmFallback.Found.Song)?.item

    /** One lookup at a time: a song looked up ahead and then wanted at once is asked for once. */
    private val lookLock = Any()

    private fun startStandIn(act: com.oneuibook.siren.next.ytm.ListFallback.Act.StandIn, item: com.oneuibook.siren.next.ytm.YtmItem) {
        val fb = com.oneuibook.siren.next.ytm.YtmFallback
        val lf = listFallback
        looking = false; lookingBack = null
        fb.standIns = fb.standIns + item.id
        lf.standingIn(act.index)
        // (a row read off an album's page signed in comes without its length, self test 12-13 "0s (from its album's
        // page)": the list's song's length until the player knows the recording's)
        val song = com.oneuibook.siren.next.local.LocalSong.ofYtm(if (item.durationMs > 0) item else item.copy(durationMs = fb.wanted(lf.uris[act.index])?.durationMs ?: 0L))
        standInId = song.trackId
        // (the list's row of the song it plays for wears the playing mark, b106)
        fb.stoodFor(song.trackId.value, lf.uris[act.index])
        // (a shared playlist's Spotify song: the place and the next songs are that playlist's)
        val shared = if (::mixed.isInitialized && mixed.isActive) mixed.place() else null
        standInAfter = shared?.second ?: lf.after(act.index).mapNotNull { u ->
            fb.wanted(u)?.let { com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId.of(com.oneuibook.siren.next.state.Source.SPOTIFY, u.removePrefix("spotify:track:")),
                it.title, it.artist, it.album, it.durationMs, it.art, albumId = it.albumId) }
        }
        val ctxUri = lf.contextUri
        // (Spotify's place comes without its name, and the name is asked while its song plays: a stand-in that starts
        // before that had none, user b106 "풀백에서 재생목록 이름 안뜨는 문제")
        val place = com.oneuibook.siren.next.ytm.StandInPlace.of(ctxUri, lf.uris.size, listOfNotNull(store.value.context, lastSpotifyContext))
        standInContext = shared?.first ?: place
        play.standingIn = true
        try { play.playLocal(listOf(song), 0, null, standInContext?.name?.ifEmpty { null } ?: "YouTube Music") } finally { play.standingIn = false }
        store.update { standInOverlay(it) }
        val gen = standInGen
        // (the playlist's or album's name and picture, when the player did not have them: read the way its page reads it)
        if (shared == null && ctxUri != null && com.oneuibook.siren.next.ytm.StandInPlace.nameless(place) && ::browse.isInitialized) io.execute {
            val p = ctxUri.split(":")
            val it = runCatching { com.oneuibook.siren.next.browse.Items.item(browse.spotify.get(if (p[1] == "playlist") "/playlists/${p[2]}" else "/albums/${p[2]}")) }.getOrNull()
            if (it != null) main.post {
                if (gen != standInGen) return@post
                standInContext = standInContext?.copy(name = it.title, artUrl = standInContext?.artUrl ?: it.image)
                store.update { s -> standInOverlay(s) }
            }
        }
        // (the song after it, when it too needs a stand-in, is looked up while this one plays)
        (lf.from(act.index, if (act.dir < 0) -1 else 1, repeatAll(), fallbackAlways()) as? com.oneuibook.siren.next.ytm.ListFallback.Act.StandIn)?.let { n ->
            fb.wanted(lf.uris[n.index])?.let { w -> io.execute { lookUp(w) } }
        }
        lookAhead(act.index)
    }

    /**
     * The player state while a stand-in plays (user 12-13 "플리에서 풀백곡 누르면 다음재생이 플리가 아님"): it plays from the
     * list's own place, and the songs after it are the list's.
     */
    private fun standInOverlay(s: com.oneuibook.siren.next.state.PlayerState): com.oneuibook.siren.next.state.PlayerState {
        val id = standInId ?: return s
        val ctx = standInContext ?: return s
        if (listFallback.standIn < 0 || s.track?.id != id) return s
        return if (s.context == ctx && s.upNext == standInAfter) s else s.copy(context = ctx, upNext = standInAfter)
    }

    /** The stand-in's song ended by itself: the list's next song; false when this is not a stand-in's end to take. */
    private fun standInEnded(): Boolean {
        val k = standInNow() ?: return false
        // (repeat one: the phone's player plays it again itself)
        if (local.wantedRepeat == com.oneuibook.siren.next.state.RepeatMode.ONE) return false
        val act = listFallback.from(k, 1, local.wantedRepeat == com.oneuibook.siren.next.state.RepeatMode.ALL, fallbackAlways())
        if (act == null) {
            // (the list is over: a shared playlist's queue goes on with its own next song; else the player stops)
            if (::mixed.isInitialized && mixed.isActive) { listFallback.clear(); forgetStandIn(); return mixed.onEnded() }
            return false
        }
        goList(act)
        return true
    }

    /** A short note on screen, from any thread. */
    private fun say(text: String) { main.post { android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show() } }

    /**
     * Machine translation (old Lyrics.find's last step, off unless an engine is chosen in Settings > Lyrics): only the
     * lines the sources left without a translation, into the app's language. The lookup's thread.
     */
    private fun machineTranslate(r: com.oneuibook.siren.next.lyrics.Lyrics): com.oneuibook.siren.next.lyrics.Lyrics? {
        val mt = com.oneuibook.siren.next.lyrics.MachineTranslate
        val prefs = getSharedPreferences("siren", Context.MODE_PRIVATE)
        val e = mt.engine(prefs)
        if (e == mt.OFF || r.transBy != null) return null
        val target = mt.targetLang(java.util.Locale.getDefault().language)
        if (mt.allTranslated(r, target)) return null
        val name = mt.engineName(e, getString(R.string.mt_engine_device), gwebName = getString(R.string.mt_by_gweb))
        return mt.fill(r, e, target, name) { src, all -> mt.ask(this, prefs, e, src, all, target) }
    }

    /** The keyless machine translation laid on the synced lyrics at once (its own thread, so the lookup goes on). */
    private val quickIo by lazy { Executors.newSingleThreadExecutor() }

    /**
     * BitChord study 12-12 (user: add, off by default): with the keyless engine chosen, the synced lyrics shown early get
     * its lines at once ("Google 기계 번역" in the source sheet); the web translation looked for after them replaces
     * them when it comes (the lookup goes on from the untranslated lyrics). Null when there is nothing to do.
     */
    private fun quickMachine(s: com.oneuibook.siren.next.lyrics.Lyrics, key: String): java.util.concurrent.Future<*>? {
        val mt = com.oneuibook.siren.next.lyrics.MachineTranslate
        if (!mt.quickFirst(mt.engine(getSharedPreferences("siren", Context.MODE_PRIVATE))) || s.transBy != null) return null
        if (mt.allTranslated(s, mt.targetLang(java.util.Locale.getDefault().language))) return null
        return quickIo.submit { machineTranslate(s)?.let { if (!lyrics.stopped(key)) lyrics.earlyMore(key, it) } }
    }

    /**
     * 3.6.0 item 3: an on-device album's cover given in "커버 편집" is bound by the album's own key and shows in its lists
     * too (its songs' rows, its tile, the home's); the songs may have been read before this. The behaviour tests call it
     * again for their own library and store.
     */
    internal fun wireLocalCovers() {
        myMotion.localAlbum = { t -> library.albumKeyOf(t.id) }
        myMotion.localNames = { k -> library.tracksFor(k).map { it.artist to (it.albumGroup ?: it.album) }.distinct() }
        library.myCover = { k, songs -> myMotion.localCover(k, songs.map { it.artist to (it.albumGroup ?: it.album) }.distinct()) }
        library.remakeArt()
    }

    override fun onCreate() {
        super.onCreate()
        com.oneuibook.siren.next.ci.Startup.processStarted(this)
        com.oneuibook.siren.next.selftest.Exits.install(this)
        val prefs = getSharedPreferences("siren", Context.MODE_PRIVATE)
        dormant = com.oneuibook.siren.next.rest.Dormant(this, main, restHost)
        store = PlayerStore()
        lyricOffsets = com.oneuibook.siren.next.lyrics.LyricOffsets(prefs)
        com.oneuibook.siren.next.ytm.YtmAuth.init(prefs)
        com.oneuibook.siren.next.ytm.YtmFallback.finder = { w -> lookForMark(w) }
        // (user 12-13: 폴백 모드 needs YouTube Music's sign-in; signed out, it stops and says so. The stand-in playing
        // plays on to its end, no other is looked up or started)
        com.oneuibook.siren.next.ytm.YtmFallback.paired = { uri, video -> if (uri.startsWith("spotify:track:")) sameSong("spotify:" + uri.removePrefix("spotify:track:"), "ytm:$video") }
        com.oneuibook.siren.next.ytm.YtmFallback.onStopped = { say(getString(R.string.fallback_signed_out)) }
        // (YouTube Music through InnerTubeX, signed in: built on the first song that asks)
        com.oneuibook.siren.next.ytm.YtmItx.init(this)
        // (2.8.5, user 12-13 "걍 유튜브 뮤직 컨텐츠를 누르고 재생까지 오래걸림": what the first song would wait for is made
        // ready now, in the background, when YouTube Music is signed in to; no song is asked about)
        if (!com.oneuibook.siren.next.ci.Ci.on && com.oneuibook.siren.next.ytm.YtmAuth.signedIn) dormant.whenAwake { io.execute { runCatching { com.oneuibook.siren.next.ytm.YtmStream.warm() } } }
        // (YTM mode: a kept account whose name and picture were never read gets them once, in the background)
        if (com.oneuibook.siren.next.ytm.YtmAuth.account.value?.name?.isEmpty() == true)
            dormant.whenAwake { Thread { runCatching { com.oneuibook.siren.next.ytm.Ytm.library.account() } }.start() }
        // (the emulator checks' build talks to a made-up Spotify, see ci/Ci.kt)
        val ci = com.oneuibook.siren.next.ci.Ci.on
        val http = if (ci) com.oneuibook.siren.next.ci.CiSpotify.http else com.oneuibook.siren.next.spotify.UrlHttp
        if (ci) {
            com.oneuibook.siren.next.ci.CiSpotify.files = filesDir
            prefs.edit().putString("client_id", "ci").putString("granted_scope", "streaming").apply()
            SecureVault.put(prefs, "refresh_token", "ci")
            com.oneuibook.siren.next.browse.Images.fetch = com.oneuibook.siren.next.ci.CiSpotify::image
        }
        auth = SpotifyAuth(prefs, http)
        api = SpotifyApi(auth, prefs, http)
        spotify = SpotifyPlayback(
            store, api, prefs, SpotifyWebDevice,
            io = { io.execute(it) },
            later = { ms, f -> main.postDelayed(f, ms) },
            clock = SystemClock::elapsedRealtime,
        )
        SpotifyWebDevice.tokenSource = { auth.token() }
        SpotifyWebDevice.signedIn = { auth.loggedIn }
        SpotifyWebDevice.playingHere = { spotify.inAppActive && store.value.playback.playing }
        SpotifyWebDevice.expireToken = { auth.expire() }
        SpotifyWebDevice.listener = object : SpotifyWebDevice.Listener {
            override fun onReady(deviceId: String) = spotify.onDeviceReady(deviceId)
            override fun onState(state: SdkState) {
                spotify.onSdkState(state)
                // (0.0.12 feedback C) the player's own next songs at the head of 이어서 재생, before Spotify's queue answers
                if (::upNext.isInitialized && spotify.inAppActive && !(::mixed.isInitialized && mixed.isActive)) com.oneuibook.siren.next.spotify.SpotifyMapping.trackOf(state)?.let { now ->
                    upNext.fromPlayer(now.id, state.next.mapNotNull { com.oneuibook.siren.next.spotify.SpotifyMapping.trackOf(it) })
                }
                // (a shared playlist's Spotify song: its end is read here, old UnifiedPlaylist.onSpotifyWebState)
                main.post { if (::mixed.isInitialized) mixed.onSpotifyState(state.trackId, state.paused, state.positionMs, state.durationMs) { it() } }
            }
            override fun onNoState() = spotify.onSdkLost()
            override fun onError(kind: String, message: String) {
                if (com.oneuibook.siren.next.spotify.PlayReasons.quietPlayerError(kind, spotify.inAppActive) || (kind == "playback_error" && spotify.quietErrors())) {
                    com.oneuibook.siren.next.playback.EventLogs.connect.add("in-app player $kind, not shown (not playing here)")
                    return
                }
                // (2.10.5: a seek sent while the song still loaded goes again by itself; user "이거 뜨면서 처음으로 돌아감")
                if (com.oneuibook.siren.next.spotify.PlayReasons.kind(0, "", message) == com.oneuibook.siren.next.spotify.PlayReasons.Kind.REFUSED &&
                    spotify.retryRefusedSeek()) {
                    com.oneuibook.siren.next.playback.EventLogs.connect.add("in-app player refused a seek, sent again")
                    return
                }
                // (2.11.1, user 12-15 "갑자기 소리 안나": the player lost its song, e.g. when the phone left the Wi-Fi;
                // the song is played on it again from where it was, without a word)
                if (com.oneuibook.siren.next.spotify.PlayReasons.kind(0, "", message) == com.oneuibook.siren.next.spotify.PlayReasons.Kind.LOST_LIST &&
                    spotify.relist()) {
                    com.oneuibook.siren.next.playback.EventLogs.connect.add("in-app player lost its song, played again here")
                    return
                }
                say(getString(R.string.play_device_error, playWhy(0, "", message) ?: message.ifBlank { kind }))
            }
        }
        // a play the user asked for that went nowhere says why on screen (b25 failed silently)
        spotify.onProblem = onProblem@{ p ->
            // (폴백 모드: a play just asked that Spotify couldn't start: the song asked for plays from YouTube Music, and the
            // list goes on after it. Not for a play on another device: nothing is moved to this phone unasked. A late
            // problem of a play whose song already plays finds no ask waiting, b97.)
            val elsewhere = spotify.reportedDevice != null && !spotify.inAppActive
            if (fallbackOn() && ::play.isInitialized && !elsewhere &&
                com.oneuibook.siren.next.ytm.YtmFallback.answers(p.code, SpotifyPlayback.STARTING, intArrayOf(SpotifyPlayback.REMOTE_GONE, SpotifyPlayback.TRANSFER_FAILED))) {
                listFallback.refused(com.oneuibook.siren.next.ytm.YtmFallback.wholesale(p.code, p.detail, p.message))?.let { act ->
                    com.oneuibook.siren.next.ytm.YtmFallback.log.add("Spotify refused the play asked: " + p.code + " " + p.reason.ifEmpty { p.detail }.take(40))
                    goList(act, fresh = true)
                    return@onProblem
                }
            }
            // (2.0.0 item 30: another phone's or tablet's Siren that did not answer is said as such, with what to do)
            val sirenThere = (p.code == SpotifyPlayback.TRANSFER_FAILED || p.code == SpotifyPlayback.REMOTE_GONE) &&
                com.oneuibook.siren.next.spotify.DeviceNames.isSirenName(p.detail)
            if (sirenThere) say(getString(R.string.play_siren_asleep, p.detail)) else
            say(when (p.code) {
                0 -> getString(R.string.play_failed_device)
                SpotifyPlayback.NO_SOUND -> getString(R.string.play_no_sound, p.detail.ifBlank { getString(R.string.play_no_sound_unknown) })
                SpotifyPlayback.REMOTE_GONE -> getString(R.string.play_remote_gone, p.detail)
                SpotifyPlayback.STARTING -> getString(R.string.play_starting)
                SpotifyPlayback.TRANSFER_FAILED -> playWhy(-1, p.reason, p.message)?.let { getString(R.string.play_transfer_failed_why, p.detail, it) }
                    ?: getString(R.string.play_transfer_failed, p.detail)
                // (2.0.0 item 24 E4: Spotify's reason in words; an unknown one still shows its code and reason)
                else -> playWhy(p.code, p.detail, p.message)?.let { getString(R.string.play_failed_why, it) }
                    ?: getString(R.string.play_failed_code, listOf(p.code.toString(), p.detail).filter { it.isNotBlank() }.joinToString(" "))
            })
        }
        // On-device music (old LocalMusic): starting it pauses Spotify, and a Spotify play stops it (PlayRouter)
        library = com.oneuibook.siren.next.local.LocalLibrary(this, io, prefs, finder = Executors.newSingleThreadExecutor { r -> Thread(r, "local-find") })
        net = com.oneuibook.siren.next.net.NetMusic(this, prefs, library)
        library.onReload = { io.execute { net.publish() } }
        com.oneuibook.siren.next.local.LocalArt.netMissing = { f -> net.makeArt(f) }
        val focus = com.oneuibook.siren.next.local.LocalFocus(this, { local.onFocusChange(it) }, { if (!ownSwitch()) local.onNoisy() })
        local = com.oneuibook.siren.next.local.LocalPlayback(store, library, prefs,
            open = { t ->
                t.ytm?.let { com.oneuibook.siren.next.local.SongVoice.openYtm(this, it, io) }
                    ?: t.net?.let { n -> com.oneuibook.siren.next.local.SongVoice.openNet(this, io) { net.dataSource(n) } }
                    ?: com.oneuibook.siren.next.local.SongVoice.open(this, t)
            },
            focus = focus, clock = SystemClock::elapsedRealtime,
            quality = { t, done ->
                io.execute {
                    // (a YouTube Music song: the format its stream plays, the address asked once for both)
                    val y = t.ytm
                    val n = t.net
                    val q = when {
                        y != null -> com.oneuibook.siren.next.ytm.YtmStream.resolve(y)?.quality()
                        n != null -> net.probe(n)?.let { com.oneuibook.siren.next.local.LocalQuality.read(it, net.size(n)) }
                        else -> com.oneuibook.siren.next.local.LocalQuality.read(this, t.uri)
                    }
                    main.post { done(q) }
                }
            },
            sound = com.oneuibook.siren.next.local.LocalSound(prefs) { uri, done ->
                // (a music server's song: its head and tail read over the network, plan 5.1)
                val n = uri.takeIf { it.startsWith("net:") }?.removePrefix("net:")
                if (n != null) com.oneuibook.siren.next.local.ReplayGain.loadNet(uri, net.size(n), { from, len -> net.part(n, from, len) }, io, { f -> main.post(f) }, done)
                else com.oneuibook.siren.next.local.ReplayGain.load(this, uri, io, { f -> main.post(f) }, done)
            },
            later = { ms, f -> main.postDelayed(f, ms) })
        local.onFailed = { say(getString(R.string.playback_failed)) }
        // (music servers, plan 4: a song whose server isn't there is dimmed, passed over, and said when it is tapped)
        local.playable = { t -> t.net?.let { net.playable(it) } ?: true }
        local.onUnreachable = { say(getString(R.string.net_away)); net.check(again = true) }
        local.onAhead = { t, next -> net.playing(t.net, next?.net) }
        local.onStreamHeld = { say(getString(R.string.stream_held)) }
        // (YouTube Music's up-next after a list of its songs, and a song's radio, user 12-12; signed in: the account's own)
        val ytmRadio by lazy { com.oneuibook.siren.next.ytm.YtmRadio(com.oneuibook.siren.next.ytm.Ytm.catalog) }
        local.radio = { seed, cont, done ->
            io.execute {
                val page = if (ci) null else runCatching { if (cont != null) ytmRadio.more(cont) else ytmRadio.start(seed.ytm!!) }.getOrNull()
                val songs = page?.songs.orEmpty().map { com.oneuibook.siren.next.local.LocalSong.ofYtm(it) }
                main.post { done(songs, page?.continuation) }
            }
        }
        local.endOfSong = { sleep.consumeEndOfSong() }
        local.holdsNext = { sleep.endOfSong }
        sleep.onHoldNext = { local.queueChanged() }
        local.onTakeOver = { spotify.yieldToOther() }
        play = com.oneuibook.siren.next.playback.PlayRouter(local, spotify)
        // (폴백 모드, ListFallback: the Spotify list asked for is kept with its order; an account that can't play through
        // Spotify, or a Spotify that just refused everything, goes to YouTube Music at once)
        play.listAsked = { ctx, uris, i, exact ->
            forgetStandIn()
            listFallback.asked(ctx, uris, i, 0, exact)
            // (2.8.2: a song the list itself says Spotify can't play, or that Spotify passed over before, is not asked of it)
            if (fallbackOn() && i in uris.indices && (fallbackAlways() || listFallback.down || (exact && listFallback.cant(uris[i])))) {
                goList(com.oneuibook.siren.next.ytm.ListFallback.Act.StandIn(i, 0), fresh = true); true
            } else { lookAhead(i); false }
        }
        // (2.8.2: ⏭ / ⏮ onto a song Spotify can't play here: its stand-in at once, Spotify is not asked to move first)
        play.beforeMove = { d ->
            val act = if (!fallbackOn() || !spotify.inAppActive || (d < 0 && store.value.playback.positionAt(SystemClock.elapsedRealtime()) > 3000)) null
                else listFallback.step(d, store.value.shuffle)
            if (act != null) goList(act, fresh = true)
            act != null
        }
        // (⏮ past 3 s only goes back to the song's start: not a move to another song)
        play.moved = { d -> if (d > 0 || store.value.playback.positionAt(SystemClock.elapsedRealtime()) <= 3000) listFallback.moved(d) }
        play.standIn = object : com.oneuibook.siren.next.playback.PlayRouter.StandIn {
            override fun next(): Boolean {
                val k = standInNow() ?: return false
                // (the list's last song with repeat off: ⏭ has nowhere to go)
                goList(listFallback.from(k, 1, repeatAll(), fallbackAlways()))
                return true
            }
            override fun previous(): Boolean {
                val k = standInNow() ?: return false
                if (store.value.playback.positionAt(SystemClock.elapsedRealtime()) > 3000) return false
                val act = listFallback.from(k, -1, repeatAll(), fallbackAlways()) ?: return false
                goList(act)
                return true
            }
            override fun clear() { listFallback.clear(); forgetStandIn() }
        }
        // (user 12-12 "넘기기 했을때 폴백이 안되고 걍 건너뛰어버림", 12-13 "풀백 안하고 스킵됨": every state of Spotify's song on
        // this phone goes to the list's watch, which says when a song was passed over or can't start here)
        fun watchFallback() {
            val s = store.value
            val t = s.track
            val here = spotify.inAppActive && !play.localOwns
            // (a stand-in is being looked up: the song shown is the one looked for, not Spotify's)
            if (looking) return
            // (2.11.0: a remote of another Siren plays nothing here: the song shown is that device's)
            val remoteHere = ::link.isInitialized && link.remote.on
            if (t == null || t.id.source != com.oneuibook.siren.next.state.Source.SPOTIFY || !here || remoteHere) { listFallback.away(); return }
            val fb = com.oneuibook.siren.next.ytm.YtmFallback
            fun uriOf(x: com.oneuibook.siren.next.state.Track) = "spotify:track:" + x.id.local
            val next = s.upNext.filter { it.id.source == com.oneuibook.siren.next.state.Source.SPOTIFY }
            lastSpotifyContext = s.context
            val changed = t.id != lastSawTrack
            if (changed) {
                lastSawTrack = t.id
                (listOf(t) + next).forEach { fb.saw(uriOf(it), it.title, it.artist, it.durationMs, it.artUrl, it.album, it.albumId) }
            }
            val now = SystemClock.elapsedRealtime()
            val act = listFallback.spotify(uriOf(t), t.title, t.artist, s.playback.playing, s.playback.positionAt(now),
                if (t.durationMs > 0) t.durationMs else s.playback.durationMs, spotify.heardMs(t.id.local), s.shuffle,
                s.repeat == com.oneuibook.siren.next.state.RepeatMode.ONE, s.context.uri, next.map(::uriOf))
            if (act != null && fallbackOn()) goList(act, fresh = true)
            else if (changed && listFallback.spotifyAt >= 0) lookAhead(listFallback.spotifyAt)
        }
        scope.launch { store.state.collect { watchFallback() } }
        dormant.whenAwake { scope.launch { while (true) { kotlinx.coroutines.delay(1000); watchFallback() } } }
        // (old PlaybackGuard, PORT_PLAN P1: unplugged headphones pause Spotify in Siren's own player too)
        runCatching {
            registerReceiver(object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context, i: android.content.Intent) {
                    if (i.action == android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY && !ownSwitch())
                        play.onNoisy(prefs.getBoolean(com.oneuibook.siren.next.local.LocalPlayback.PREF_UNPLUG, true), store.value.playback.playing)
                }
            }, android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        }
        // (2.8.7, user 12-13 "커넥트로 타기기에 보낸 후 곡 넘어갔을때 상단바에서 안바뀌는게 그대로네": the device the playback
        // was sent to is asked on with the app off screen, while the phone's screen is on)
        away = com.oneuibook.siren.next.spotify.AwayFollow({ if (ci) 0L else spotify.awayPollMs() }, { force -> spotify.refresh(force) },
            { ms, r -> main.postDelayed(r, ms) }, { main.removeCallbacks(it) })
        away.app(onScreen)
        remoteCard = com.oneuibook.siren.next.playback.RemoteCard(
            on = { prefs.getBoolean(com.oneuibook.siren.next.playback.RemoteCard.PREF, true) && !com.oneuibook.siren.next.playback.RemoteCardFace.blocked(this) },
            clock = SystemClock::elapsedRealtime, later = { ms, r -> main.postDelayed(r, ms) }, cancel = { main.removeCallbacks(it) },
            hasCover = { id -> art.ready.value[id]?.cover != null },
            canAsk = { !ci && auth.loggedIn && !api.backedOff() }, ask = { spotify.refresh(force = true) },
            face = com.oneuibook.siren.next.playback.RemoteCardFace(this) { id -> art.ready.value[id]?.cover })
        remoteCard.app(onScreen)
        runCatching {
            registerReceiver(object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context, i: android.content.Intent) { (i.action == android.content.Intent.ACTION_SCREEN_ON).let { away.screen(it); remoteCard.screen(it) } }
            }, android.content.IntentFilter().apply { addAction(android.content.Intent.ACTION_SCREEN_ON); addAction(android.content.Intent.ACTION_SCREEN_OFF) })
        }
        library.onArt = { key, picture -> main.post { local.artChanged(key, picture) } }
        local.onArtChanged = { art.remake(it) }
        // (the songs are read at start when the permission is there; the last on-device queue comes back, paused)
        // (then the shared playlist's queue it played from, user "이어가": ▶ goes on with it)
        // (the music servers' kept scans first: the queue kept from last time may hold their songs)
        if (!ci) dormant.whenAwake { net.start { library.load { main.post { local.restore(); restoreMixed(prefs) } } } }
        sessionPlayer = StorePlayer({ store.value }, play)
        // (covers are read on their own two threads, the mirrors made one at a time on another)
        art = if (ci) TrackArtStore(cacheDir, Executors.newSingleThreadExecutor(), Executors.newFixedThreadPool(2), fetch = com.oneuibook.siren.next.ci.CiSpotify::image)
            else TrackArtStore(cacheDir, Executors.newSingleThreadExecutor(), Executors.newFixedThreadPool(2))
        art.local = { com.oneuibook.siren.next.local.LocalArt.load(this, it, TrackArtStore.MAX_COVER_PX) }
        // (old MirrorDisk.likedDir: the liked songs' mirrors made ahead, files/, P5 Pregen)
        art.likedDir = java.io.File(filesDir, TrackArtStore.LIKED_DIR)
        // (3.2.0 C2: the user's own moving covers, kept in files/; a square one's first picture is the player's cover,
        // mirror, background and bottom bar picture for its songs, user card 12-19 20:27 KST "첫 장면으로 바꾸기")
        myMotion = com.oneuibook.siren.next.art.MyMotionStore(java.io.File(filesDir, com.oneuibook.siren.next.art.MyMotionStore.DIR),
            java.io.File(filesDir, com.oneuibook.siren.next.art.MyMotionStore.COVER_DIR), java.io.File(filesDir, com.oneuibook.siren.next.art.MyMotionStore.RECORD),
            Executors.newSingleThreadExecutor())
        myMotion.tidy()
        wireLocalCovers()
        art.artOf = { t -> myMotion.coverKey(t) }
        // (3.3.0 E5: the notification and the lock screen show it too, and an album's own picture shows the user's cover in lists)
        sessionPlayer.artOf = { t -> myMotion.coverKey(t) }
        com.oneuibook.siren.next.browse.Images.swap = { u -> myMotion.albumCover(u) }
        // (3.3.0 E4: a wide photo's cover with its own sides beside it)
        art.wideOf = { key -> myMotion.wideFile(key)?.let { f -> com.oneuibook.siren.next.local.LocalArt.load(this, "file://" + f.path, TrackArtStore.MAX_COVER_PX) } }
        // (Canvas: asked through the web player's page, which is off in the tests and the emulator checks' build)
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        canvas = com.oneuibook.siren.next.art.CanvasStore(java.io.File(cacheDir, com.oneuibook.siren.next.art.CanvasStore.DIR), Executors.newSingleThreadExecutor(),
            ask = { uri -> if (ci) null else com.oneuibook.siren.next.spotify.SpotifyOpen.canvas(uri)?.let { com.oneuibook.siren.next.art.CanvasStore.Answer(it.url, it.url == null && it.raw.isNotEmpty() && !it.type.startsWith("IMAGE", true)) } },
            mode = { com.oneuibook.siren.next.art.CanvasStore.Mode.of(prefs.getString(com.oneuibook.siren.next.art.CanvasStore.PREF, null)) },
            metered = { cm == null || cm.isActiveNetworkMetered },
            likedDir = java.io.File(filesDir, com.oneuibook.siren.next.art.CanvasStore.LIKED_DIR),
            recordFile = java.io.File(filesDir, com.oneuibook.siren.next.art.CanvasStore.RECORD),
            // (b97, user 12-12 "유튜브 뮤직모드에서 canvas 왜 안떠?": a YouTube Music song's Canvas is its Spotify twin's,
            // found by title, artist and length with Spotify's search (the web player's, as the hand-off's), never the dev API)
            spotifyOf = if (ci) null else { t -> ytmSpotifyId(t) })
        com.oneuibook.siren.next.browse.Images.local = { key, px -> com.oneuibook.siren.next.local.LocalArt.load(this, key, px) }
        routes = LocalRoutes(this)
        routes.localSong = { store.value.track?.id?.source?.phonePlayer == true }
        // the browse pages' model, once per app (N9/N10, browse thread): pages, settings, likes, scrobbling
        browse = com.oneuibook.siren.next.browse.BrowseModel(
            com.oneuibook.siren.next.spotify.SpotifyBrowse(api, java.io.File(cacheDir, "browse")), prefs, { auth.loggedIn }, io, auth,
            // (2.0.0 item 9, F3: one liked list for the ✓ and Pregen, read on its own thread, paced)
            likedFile = java.io.File(com.oneuibook.siren.next.pregen.Pregen.dir(this), com.oneuibook.siren.next.pregen.Pregen.LIST_FILE),
            likedIo = Executors.newSingleThreadExecutor { Thread(it, "siren-liked").apply { isDaemon = true } },
        )
        browse.local = library
        // (ARTIST_PAGE_PLAN K5: "my" artists' page answers kept in the data folder too)
        browse.spotify.pinDir = java.io.File(filesDir, "keep/browse")
        browse.spotify.pinned = { p -> com.oneuibook.siren.next.browse.ArtistLoad.artistOf(p)?.let { com.oneuibook.siren.next.keep.ArtistKeep.of(this).isMine(it) } == true }
        // (the emulator checks' build asks no one outside: no Apple artist pages)
        if (ci) com.oneuibook.siren.next.browse.ArtistArt.net = com.oneuibook.siren.next.browse.ArtistArt.Net { _, _ -> null }
        // (PORT_PLAN P6: Spotify's web player reads the catalog first, and again while the developer API asks to wait)
        com.oneuibook.siren.next.spotify.SpotifyOpen.init(this, prefs, ci)
        browse.spotify.web = com.oneuibook.siren.next.spotify.SpotifyOpen
        // (0.0.17 b67 A4: the artists' release lists kept before the fix are asked again, once)
        com.oneuibook.siren.next.keep.ArtistAhead.forgetOldReleases(prefs, browse.spotify)
        // (0.0.14 b63: its web player answers kept some of my lists empty for hours; asked again once, from the developer API)
        if (prefs.getInt("browse_reset", 0) < 15) {
            browse.spotify.forget("/me/", "/playlists/")
            // (and every song b63 wrote down as having no Canvas, which a wrong answer or host had made it say)
            runCatching { canvas.forgetNone() }
            prefs.edit().putInt("browse_reset", 15).apply()
        }
        wireShared(prefs, ci)
        // the source's own Korean lines are looked for in a Korean app only (old rule), and only when Settings > Lyrics
        // wants them; providers in the user's order, switched-off ones skipped
        val korean = java.util.Locale.getDefault().language == "ko"
        // (0.0.17 T1: Apple Music's TTML by the song's ISRC, only from what is already at hand: a kept Spotify /tracks/{id}
        // answer (the song info panel's); nothing is asked of Spotify for it)
        val isrcOf: (String) -> String? = { key ->
            runCatching {
                val id = com.oneuibook.siren.next.state.TrackId(key)
                when (id.source) {
                    com.oneuibook.siren.next.state.Source.SPOTIFY -> browse.spotify.saved("/tracks/${id.local}")?.optJSONObject("external_ids")?.optString("isrc")
                    else -> null
                }
            }.getOrNull()?.trim()?.ifEmpty { null }
        }
        // (2.5.2 M1–M6, user 12-12 "ㅇㅇ 다 추가해": Apple Music's moving covers, with no sign-in and no token: the album by
        // the iTunes search with the artist and the album name both the same, then its public album page. The signed-in
        // web player's MusicKit route went with Apple Music playback, user 12-12 "애플뮤직의 재생 클라이언트 기능을 제거")
        run {
            val am = com.oneuibook.siren.next.art.AppleMotion
            val noNet = ci || android.os.Build.FINGERPRINT == "robolectric"
            val country = { appleCountry() }
            val canvasMode = { com.oneuibook.siren.next.art.CanvasStore.Mode.of(prefs.getString(com.oneuibook.siren.next.art.CanvasStore.PREF, null)) }
            // (2.9.5, user 12-14 "영상 끄면 그것도 꺼지는거야": the moving covers' own switch only; Canvas off no longer
            // turns them off. Off a metered network unless Canvas is set to "항상")
            val shows = { !noNet && prefs.getBoolean(com.oneuibook.siren.next.settings.Looks.APPLE_MOTION, true) }
            // (b97, user 12-12 "bitchord 구현법을 참고해 걍 안되는건 전부" and "항상" to the card: Apple's catalog with the
            // web player's anonymous token always first (art/AppleWeb.kt, CLAUDE.md's exception), the public page after it)
            val web = com.oneuibook.siren.next.art.AppleWeb
            // (2.8.2, user 12-13 "음직이는 머시기 아직도 안됨": the account's store, then the US and the Japanese one)
            val findAlbum = { artist: String, name: String ->
                val (id, why, retry) = am.albumAnywhere(artist, name, country(), if (noNet) null else { a, n, c -> web.searchAlbum(a, n, c) })
                com.oneuibook.siren.next.art.MotionStore.Look(id.ifEmpty { null }, why, retry)
            }
            if (!noNet) com.oneuibook.siren.next.browse.ArtistArt.webMotion = { id, cc -> web.artistMotion(id, cc) }
            motion = com.oneuibook.siren.next.art.MotionStore(java.io.File(cacheDir, com.oneuibook.siren.next.art.MotionStore.DIR), Executors.newSingleThreadExecutor(),
                albumOf = { t -> findAlbum(t.artist, t.album) },
                squareOf = { album ->
                    val lang = java.util.Locale.getDefault().language
                    val (url, why, retry) = am.squareAnywhere(album, country(), if (noNet) null else { id, c -> web.albumSquare(id, c, lang) })
                    com.oneuibook.siren.next.art.MotionStore.Look(url, why, retry)
                },
                asking = { shows() && !(canvasMode() != com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS && (cm == null || cm.isActiveNetworkMetered)) },
                shows = shows,
                recordFile = java.io.File(filesDir, com.oneuibook.siren.next.art.MotionStore.RECORD))
            // (3.7.2, docs/CANVAS_ROUND_PLAN.md 3: each moving cover's own art from its first picture, as the songs' own
            // art is made: the playing song and the next two, its mirror sheets kept on the disk apart from the covers')
            val motionDir = java.io.File(cacheDir, com.oneuibook.siren.next.art.MotionStore.DIR)
            motionArt = TrackArtStore(java.io.File(cacheDir, "motion_art"), Executors.newSingleThreadExecutor(), Executors.newSingleThreadExecutor())
            motionArt.ownOnly = true
            motionArt.local = { key -> com.oneuibook.siren.next.local.LocalArt.load(this, key, TrackArtStore.MAX_COVER_PX, within = motionDir) }
            motionArt.artOf = { t -> motion.ready.value[t.id]?.still?.let { f -> "file://" + f.path + "?v=" + f.lastModified() } }
            // (a clip found after its song came: its art is made then)
            scope.launch { motion.ready.collect { motionArt.follow(store.value) } }
            // (b83 item 8: the notes from the album's public page in the device's language; never a web player token. The
            // Apple Music page's own MusicKit went with Apple Music playback)
            notes = com.oneuibook.siren.next.art.AlbumNotes(java.io.File(filesDir, com.oneuibook.siren.next.art.AlbumNotes.FILE), Executors.newSingleThreadExecutor(),
                albumOf = { key, find -> motion.appleAlbum(key, find) },
                read = { id ->
                    val lang = java.util.Locale.getDefault().language
                    val w = if (noNet) null else web.album(id, country(), lang).first?.notes
                    if (w != null) Triple(w, "", false) else am.pageNotes(id, country(), lang)
                },
                asking = { !noNet })
            followAlbumPage = { uri, artist, name, cover ->
                val appleId = uri.removePrefix("apple:album:").takeIf { uri.startsWith("apple:album:") && it.isNotEmpty() && it.all { c -> c.isDigit() } }
                val find = {
                    if (appleId != null) com.oneuibook.siren.next.art.MotionStore.Look(appleId) else findAlbum(artist, name)
                }
                val key = com.oneuibook.siren.next.art.MotionStore.pageKey(uri)
                if (appleId != null || uri.startsWith("spotify:album:")) { if (cover) motion.followPage(key, find); notes.follow(key, find) }
            }
        }
        val ttmlMisses = com.oneuibook.siren.next.lyrics.Misses(java.io.File(cacheDir, "lyrics_ttml_miss.json"), com.oneuibook.siren.next.lyrics.AppleTtml.MISS_TTL_MS)
        // (2.0.0 b68 L1: an ISRC not at hand from Deezer's public search, kept per song in files/)
        val isrcFind = com.oneuibook.siren.next.lyrics.IsrcFind(LyricsHttp.URL, java.io.File(filesDir, com.oneuibook.siren.next.lyrics.IsrcFind.FILE))
        val pick = SyncPick.default(LyricsHttp.URL, Executors.newFixedThreadPool(SyncPick.THREADS), isrcOf, ttmlMisses, isrcFind,
            ytmLyrics = { v -> com.oneuibook.siren.next.ytm.YtmLyrics.read(com.oneuibook.siren.next.ytm.Ytm.catalog, v) })
        val fill = Fill.default(LyricsHttp.URL, java.io.File(cacheDir, "lyrics_miss.json"), com.oneuibook.siren.next.ytm.YtmStream::details)
        // (old L1-B4: another version's lyrics when nothing had any; `lyr_loose`, on by default, no settings row in 0.20.0)
        val loose = com.oneuibook.siren.next.lyrics.Loose(pick.providers, Executors.newFixedThreadPool(4),
            enabled = { prefs.getBoolean(com.oneuibook.siren.next.lyrics.Loose.PREF, true) })
        // (lyrics linked by hand are kept in files/, not the cache: clearing the lyrics cache keeps them, old LyricsPin)
        val pins = com.oneuibook.siren.next.lyrics.LyricsPins(java.io.File(filesDir, "lyrics_pin"))
        lyricPins = pins
        // (Siren 링크 L3: after the pins and the link exist)
        if (!ci) share.install()
        // (a Latin title's own-script one, for Namuwiki and the searches: old LyricsTitle, files/lyrics_titles.json)
        com.oneuibook.siren.next.lyrics.LyricsTitle.file = java.io.File(filesDir, com.oneuibook.siren.next.lyrics.LyricsTitle.FILE)
        // (old LyricsTransMemory: the machine translations made, files/lyrics_trans_mem.json)
        com.oneuibook.siren.next.lyrics.TransMemory.file = java.io.File(filesDir, com.oneuibook.siren.next.lyrics.TransMemory.FILE)
        com.oneuibook.siren.next.lyrics.LyricsTitle.lookup = com.oneuibook.siren.next.lyrics.LyricsTitle.Lookup(
            com.oneuibook.siren.next.lyrics.Genius(LyricsHttp.URL), { "genius" in browse.lyrics.asked(sync = false) },
            pick.providers.firstOrNull { it.id == "netease" }, pick.providers.firstOrNull { it.id == "qq" })
        // (the .lrc beside a song on the user's own music server comes before every provider)
        fun fileWords(q: com.oneuibook.siren.next.lyrics.LyricsQuery, wantKo: Boolean) = q.key.takeIf { it.startsWith("local:net.") }?.let {
            com.oneuibook.siren.next.lyrics.FileWords.of(runCatching { net.words(it.removePrefix("local:net.")) }.getOrNull(), getString(R.string.net_lyrics), q.durationMs, wantKo)
        }
        lyrics = LyricsStore(java.io.File(cacheDir, com.oneuibook.siren.next.settings.LYRICS_DIR), Executors.newSingleThreadExecutor(), { q, key ->
            if (ci) return@LyricsStore com.oneuibook.siren.next.ci.CiSpotify.lyrics()
            val lp = browse.lyrics
            val wantKo = korean && lp.koTrans()
            com.oneuibook.siren.next.lyrics.LyricsTrail.begin(key)
            val sync = lp.asked(sync = true)
            // (2.0.0 b68 Q1: the synced lyrics show at once, the translation is laid on when it comes)
            val synced = com.oneuibook.siren.next.lyrics.FileWords.first(fileWords(q, wantKo)) { pick.find(q, wantKo, sync, key) }?.also { lyrics.early(key, it) }
            // (Q3: a song skipped past goes no further than what it has)
            if (lyrics.stopped(key)) return@LyricsStore synced
            val quick = synced?.let { quickMachine(it, key) }
            fill.run(q, synced, wantKo, key, lp.asked(sync = false), loose = { lq -> loose.find(lq, wantKo, sync) }, stop = { lyrics.stopped(key) })
                ?.let { com.oneuibook.siren.next.lyrics.LyricsText.fitEnds(it, q.durationMs) }
                ?.let { r ->
                    if (lyrics.stopped(key)) return@let r
                    // (the quick lines are kept by the engine's memory: waited for, so they are not asked twice)
                    quick?.let { f -> runCatching { f.get(com.oneuibook.siren.next.lyrics.MachineTranslate.GWEB_LIMIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS) } }
                    machineTranslate(r) ?: r
                }
        }, pinned = { id -> pins.shown(id.value) }, forget = { fill.forget(it); ttmlMisses.forget(it) }, pinnedTrack = { t -> lyricsLink.shown(t) },
            // (2.0.0 b68 Q3: the songs ahead on a thread of their own, so the playing song's lookup comes first)
            aheadIo = Executors.newSingleThreadExecutor(),
            // (2.0.0 b68 L4: lyrics found before the song's ISRC was known are looked up once more when it is)
            isrcKnown = { k -> com.oneuibook.siren.next.lyrics.AppleTtml.ID !in browse.lyrics.asked(sync = true) || isrcOf(k) != null || !isrcFind.saved(k).isNullOrEmpty() },
            lateIsrc = { t -> com.oneuibook.siren.next.lyrics.AppleTtml.ID in browse.lyrics.asked(sync = true) &&
                (isrcOf(t.id.value) != null || isrcFind.find(com.oneuibook.siren.next.lyrics.LyricsQuery(t.artist, t.title, t.album, t.durationMs, t.id.value)).isrc != null) })
        // Lyric videos (old LyricsVideoOcr): after synced lyrics in another language come without Korean lines, a fan
        // lyric video's burned-in lines are read in the background (Wi-Fi, charging, Settings > Lyrics) and put on them
        val videoOcr = com.oneuibook.siren.next.lyrics.VideoOcr
        videoOcr.appContext = this
        // (old Lyrics.addLateTranslation: lyrics linked by hand stay as linked)
        videoOcr.amend = { id, f -> pins.shown(id) == null && lyrics.amend(com.oneuibook.siren.next.state.TrackId(id), f) }
        // (0.0.15 OCR O1: a reading asked by hand of a song linked by hand goes in its pin, as the translation picked)
        videoOcr.byHandPut = { t, video, title, cues -> lyricsLink.putVideo(t, video, title, cues) }
        // (b106: 폴백 모드's stand-in is asked for as the list's song it plays for; the recording's own length when
        // YouTube Music gave one)
        lyrics.asks = { t ->
            com.oneuibook.siren.next.ytm.YtmFallback.listSong(t.id.value)?.let { w ->
                com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId.of(com.oneuibook.siren.next.state.Source.SPOTIFY, w.uri.removePrefix("spotify:track:")),
                    w.title, w.artist, w.album, if (t.durationMs > 0) t.durationMs else w.durationMs, w.art ?: t.artUrl, albumId = w.albumId)
            } ?: t
        }
        lyrics.onFound = { t, r ->
            val lp = browse.lyrics
            if (!ci && r.synced && korean && lp.koTrans() && "youtube" in lp.asked(sync = false) && videoOcr.enabled(this)
                && videoOcr.startsByItself(r, { videoOcr.reapplies(this, r, t.id.value) }, { pins.shown(t.id.value) != null })) videoOcr.request(this, t)
        }
        // (old Pregen: the liked songs' lyrics and mirrors made ahead in the background; the job set up, or taken away)
        if (!ci) runCatching { com.oneuibook.siren.next.pregen.Pregen.schedule(this) }
        // (user 12-22: a newer release told by a notification, checked once a day)
        if (!ci) runCatching { com.oneuibook.siren.next.settings.UpdateNotice.schedule(this) }
        lyricsLink = com.oneuibook.siren.next.lyrics.LyricsLink(pins, pick.providers,
            com.oneuibook.siren.next.lyrics.Namuwiki(LyricsHttp.URL, null), com.oneuibook.siren.next.lyrics.Genius(LyricsHttp.URL), LyricsHttp.URL, io,
            auto = { q ->
                val wantKo = korean && browse.lyrics.koTrans()
                com.oneuibook.siren.next.lyrics.FileWords.first(fileWords(q, wantKo)) { pick.find(q, wantKo, browse.lyrics.asked(sync = true)) }
            },
            wantKo = { korean && browse.lyrics.koTrans() },
            pastedLabel = { getString(R.string.lyrics_src_pasted) },
            changed = { t -> lyrics.again(t) },
            // (0.0.9 feedback 7) synced lyrics picked alone: the automatic translation on them (no other version's lyrics)
            fillAuto = { q, base, key ->
                if (ci) null else fill.run(q, base, korean && browse.lyrics.koTrans(), key, browse.lyrics.asked(sync = false))
                    ?.let { r -> machineTranslate(r) ?: r }
            })
        val yt = com.oneuibook.siren.next.lyrics.YouTube(LyricsHttp.URL, com.oneuibook.siren.next.ytm.YtmStream::details)
        lyricsLink.captions = { _, video ->
            yt.fromVideo(com.oneuibook.siren.next.lyrics.YouTube.Video(video, video, "", 0L, false), null, korean && browse.lyrics.koTrans())
        }
        lyricsLink.readVideo = { t, video -> videoOcr.readNow(this, t, video) { code -> browse.menu.say(videoOcr.outcomeText(code)) } }
        upNext = com.oneuibook.siren.next.spotify.UpNext(store, { api.call("GET", "/me/player/queue") },
            fallback = { uri, id, title ->
                com.oneuibook.siren.next.browse.ContextQueue.after(browse.spotify, uri, id, title)?.map {
                    com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId.of(com.oneuibook.siren.next.state.Source.SPOTIFY, it.id),
                        it.title, it.subtitle, it.albumName, it.durationMs, it.image, albumId = it.albumUri.substringAfter("spotify:album:", ""))
                }
            },
            nameOf = { uri ->
                // (the playlist is asked the way its page asks it, so a list played from its page costs no request)
                val p = uri.split(":")
                when {
                    p.size == 3 && p[1] == "playlist" -> browse.spotify.get("/playlists/${p[2]}").let { o ->
                        o.optString("name").ifEmpty { null }?.let { it to maxOf(0, com.oneuibook.siren.next.browse.Items.total(o)) }
                    }
                    p.size == 3 && p[1] == "album" -> browse.spotify.get("/albums/${p[2]}").let { o ->
                        o.optString("name").ifEmpty { null }?.let { it to maxOf(0, o.optInt("total_tracks", 0)) }
                    }
                    else -> null
                }
            },
            io = { io.execute(it) }, later = { ms, f -> main.postDelayed(f, ms) }, clock = SystemClock::elapsedRealtime)
        browse.spotify.onQueueAdd = { main.post { upNext.changed() } }
        // the quality line's tempo (old TrackBpm): asked when the song changes, written to the store when found
        val offline = ci || android.os.Build.FINGERPRINT == "robolectric"
        tempo = com.oneuibook.siren.next.playback.TrackBpm(
            if (offline) LyricsHttp { _, _, _ -> null } else LyricsHttp.URL, io, java.io.File(cacheDir, com.oneuibook.siren.next.playback.TrackBpm.FILE),
            uriOf = { t -> library.songs.firstOrNull { it.id.toString() == t.id.local }?.uri },
            readHead = { u -> com.oneuibook.siren.next.playback.TrackBpm.head { contentResolver.openInputStream(android.net.Uri.parse(u)) } },
            isrcOf = { id -> runCatching { browse.spotify.saved("/tracks/$id")?.optJSONObject("external_ids")?.optString("isrc") }.getOrNull()?.trim()?.ifEmpty { null } })
        var tempoFor: com.oneuibook.siren.next.state.TrackId? = null
        // (BitChord study 12-12: the songs ahead get their art and lyrics a moment after a song change, not during its slide)
        val stages = com.oneuibook.siren.next.playback.SongStages(SystemClock::elapsedRealtime) { ms, f -> main.postDelayed(f, ms) }
        fun followAhead(s: com.oneuibook.siren.next.state.PlayerState) {
            val SS = com.oneuibook.siren.next.playback.SongStages
            art.follow(if (stages.due(SS.ART_AHEAD_MS)) s else s.copy(upNext = s.upNext.take(SS.ART_AT_ONCE)))
            // (2.8.7, user 12-13 "계속 재생중에 있는거정도는 좋아요 아니어도 미러 미리 처리해": the songs after those, onto the disk)
            if (stages.due(SS.ART_AHEAD_MS)) art.followFar(s.upNext.drop(s.prebuild.size - (if (s.track != null) 1 else 0)))
            val lyricsAhead = stages.due(SS.LYRICS_AHEAD_MS)
            // (2.0.0 b68 item 17 R5) the playing and next song's artist page made ready
            if (lyricsAhead) com.oneuibook.siren.next.keep.ArtistSoon.follow(this@SirenApp, s)
            lyrics.follow(s, ahead = lyricsAhead)
        }
        scope.launch {
            store.state.collect { s ->
                val t = s.track
                if (t != null && t.id != tempoFor) {
                    tempoFor = t.id
                    tempo.request(t) { bpm -> main.post { store.update { st -> if (st.track?.id == t.id && st.bpm != bpm) st.copy(bpm = bpm) else st } } }
                }
                sessionPlayer.changed()
                gate(s)
                dormant.look()
                if (::away.isInitialized) away.changed()
                stages.follow(s.track?.id) { followAhead(store.value) }
                followAhead(s)
                canvas.follow(s)
                motion.follow(s)
                motionArt.follow(s)
                myMotion.follow(s)
                lyricOffsets.follow(listOfNotNull(s.track?.id) + s.upNext.take(1).map { it.id })
                // (a shared playlist's queue is its own: where it plays from and what comes next, old playingSourceUri "upl:")
                val src = s.track?.id?.source
                mixed.follow(s.track?.id, s.playback.playing)
                // (폴백 모드's stand-in for a song of a Spotify list: the list's own place and next songs)
                if (listFallback.standIn >= 0) standInOverlay(s).let { o -> if (o !== s) store.update { standInOverlay(it) } }
                if (mixed.isActive) mixed.overlay(s).let { o -> if (o !== s) store.update { mixed.overlay(it) } }
                // (an on-device or YouTube Music song's queue is its player's own)
                else if (src != com.oneuibook.siren.next.state.Source.LOCAL && src != com.oneuibook.siren.next.state.Source.YTM) upNext.follow(s)
                // listening recap and scrobbling count a song once per start (browse thread, N10)
                com.oneuibook.siren.next.browse.RecapStore.onState(this@SirenApp, s.track, s.playback.playing)
                browse.scrobbler.onState(s.track, s.playback.playing)
                // (0.0.15 home-recent R1/R2: the place and the songs played go to the front of home's rows)
                browse.onState(s)
            }
        }
        // (2.5.2 B-3) the lyric line on the lock screen (standard session metadata), when Settings > Lyrics turns it on
        lockLyrics = com.oneuibook.siren.next.playback.LockLyrics(prefs, { store.value }, { id -> lyrics.lyrics.value[id] },
            { id -> lyricOffsets.shiftOf(id) }, SystemClock::elapsedRealtime, { ms, f -> main.postDelayed(f, ms) }, { sessionPlayer.changed() })
        sessionPlayer.lyricLine = { lockLyrics.line }
        scope.launch { store.state.collect { lockLyrics.follow() } }
        // (the remote's card takes a cover as soon as it is there)
        scope.launch { art.ready.collect { remoteCard.look() } }
        scope.launch { lyrics.lyrics.collect { lockLyrics.follow() } }
        // Settings > Lyrics changed: look the lyrics up again
        scope.launch {
            var first = true
            browse.lyrics.version.collect { if (!first) lyrics.reset(store.value, clearDisk = false); first = false }
        }
        // (3.2.0 C2: a clip of the user's own bound or taken off: the playing and next songs' art made again, so the
        // player's cover and mirror become its first picture, or the song's own cover again)
        scope.launch {
            myMotion.changes.collect { n ->
                if (n > 0) {
                    store.value.prebuild.forEach { art.remake(it) }
                    sessionPlayer.changed()
                    library.remakeArt()
                    com.oneuibook.siren.next.browse.Images.version++
                }
            }
        }
        // (2.5.2 B-4) the home screen widgets follow the song, its cover and ▶/⏸; the card (12-13) also its lyrics and 계속 재생
        // (the card's lyrics: the lines timed as the lyrics page times them, another version's moved to this recording;
        // user 12-13 "위젯 가사 싱크 이상해")
        com.oneuibook.siren.next.widget.NowPlayingWidget.follow(this, scope, store.state, art.ready, lyrics.lyrics,
            { s, raw -> com.oneuibook.siren.next.lyrics.LyricsBorrow.forTrack(raw, s.track?.title, s.track?.durationMs ?: 0L,
                lyricOffsets.startOf(s.track?.id), null, s.bpm ?: 0f) ?: raw }) { id -> lyricOffsets.shiftOf(id) }
        // the cover's colours become the player's once its art is made (the plateau glow follows, §3.1)
        scope.launch {
            // (user 12-12 "커버도 걍 평균값 벹어": while the song's Canvas plays, its averaged still's colours)
            // (3.2.0 C2: a tall clip of the user's own in its place, before the Canvas; 3.7.2: the ⋮ "Canvas 잠시 끄기" leaves it)
            // (3.7.2, docs/CANVAS_ROUND_PLAN.md 3: an Apple moving cover in the cover's place: the colours of its own art, made
            // from its first picture, so the plateau's glow and the background are of what is seen)
            combine(store.state, art.ready, combine(canvas.ready, myMotion.ready, myMotion.hides) { c, m, h -> Triple(c, m, h) }, com.oneuibook.siren.next.art.ClipColors.ready,
                combine(motion.ready, motionArt.ready, canvas.covers) { m, a, cv -> Triple(m, a, cv) }) { s, ready, (clips, mine, photos), read, (motions, motionArts, covers) ->
                s.track?.let { t ->
                    val my = mine[t.id]
                    if (my != null) com.oneuibook.siren.next.art.ClipColors.forTrack(my, true, read, ready[t.id]?.palette)
                    // (3.3.0 E4: a photo of the user's: its own colours, no Canvas's)
                    else if (t.id in photos) ready[t.id]?.palette
                    else if (com.oneuibook.siren.next.art.ClipColors.motionShown(clips[t.id], motions[t.id], com.oneuibook.siren.next.settings.CanvasLook.clipsOn(),
                            com.oneuibook.siren.next.settings.Looks.appleMotion, com.oneuibook.siren.next.settings.Looks.motionFirst, t.id in covers))
                        motionArts[t.id]?.palette ?: ready[t.id]?.palette
                    else com.oneuibook.siren.next.art.ClipColors.forTrack(clips[t.id], com.oneuibook.siren.next.settings.CanvasLook.clipsOn(), read, ready[t.id]?.palette)
                }
            }.collect { p ->
                if (p != null && p != store.value.palette) store.update { it.copy(palette = p) }
            }
        }
        dormant.started()
    }

    /** What the sleep mode asks of the app ([com.oneuibook.siren.next.rest.Dormant]). */
    private val restHost = object : com.oneuibook.siren.next.rest.Dormant.Host {
        /** The store's song plays on another device: Spotify's, or the Siren this one is the remote of. */
        private fun elsewhere() = store.value.output.remote || link.remote.on
        override fun inUse() = onScreen || (store.value.track != null && store.value.playback.playing && !elsewhere())
        /**
         * Another device's playback that was sent there from here (the card in the status bar follows it) for an hour at
         * the most: it plays on without this app. One only found playing elsewhere holds nothing, unless its card is up
         * ([remoteCard]: the user controls it from there), the same hour.
         */
        override fun held() = (store.value.playback.playing && elsewhere() && (spotify.sentAway || link.remote.on || remoteCard.shown != null) && SystemClock.elapsedRealtime() - leftAt < FOLLOW_MS) ||
            link.busy || com.oneuibook.siren.next.selftest.SelfTest.running || com.oneuibook.siren.next.pregen.Pregen.running ||
            // (a music server just added or scanned again by hand: read to its end)
            net.scanningForUser || net.keep.busy ||
            // (paused by a call: the song goes on after it)
            (store.value.track != null && getSystemService(android.media.AudioManager::class.java)?.mode.let { it != null && it != android.media.AudioManager.MODE_NORMAL })
        override fun rest() {
            gate(store.value)
            link.rest()
            SpotifyWebDevice.stop()
            com.oneuibook.siren.next.spotify.SpotifyOpen.rest()
        }
        override fun rise() { gate(store.value); link.wake() }
    }

    /**
     * A song there: a session (notification, lock screen), whatever plays it, a remote Connect device too (2.5.0 round
     * C1, [com.oneuibook.siren.next.playback.SessionGate]; a local one, so the volume keys stay the phone's).
     */
    private fun gate(s: PlayerState) {
        val here = dormant.awake && com.oneuibook.siren.next.playback.SessionGate.wanted(s, noSession, ::spotify.isInitialized && spotify.sentAway)
        if (here && controller == null) {
            controller = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        } else if (!here && controller != null) {
            controller?.let { MediaController.releaseFuture(it) }
            controller = null
            stopService(Intent(this, PlaybackService::class.java))
        }
        // (no session while another device plays that this phone only controls: its card is an ordinary notification)
        if (::remoteCard.isInitialized) remoteCard.follow(s, barred = here || !dormant.awake || (::link.isInitialized && link.remote.lost), told = ::link.isInitialized && link.remote.on)
        // No audio focus of the app's own (b30 "재생 안되고", proven on the emulator 12-05: the app took focus as the
        // state turned playing, the WebView's Chromium then asked for it for the SDK's sound, the app heard "lost" and
        // paused, every time). The in-app device's sound is the WebView's, and Chromium holds focus for it: another
        // player or a call pauses it, a prompt ducks it, and the SDK reports the pause. Old 0.20.0 asked for none on a
        // play either (SpotifyWeb.Bridge.onState only when the state was not already playing).
    }

    /**
     * Shared playlists, the app's likes, the batches to Spotify and the ♡'s wait (PORT_PLAN 3.1–3.3), wired once: the
     * store and the ♡ queue start at once; what waited an hour goes now (old SpotifySync.onAppEvent at app start).
     */
    private fun wireShared(prefs: android.content.SharedPreferences, ci: Boolean) {
        val pl = com.oneuibook.siren.next.playlist.UnifiedPlaylists(filesDir, { getString(R.string.local_liked) })
        playlists = pl
        sync = com.oneuibook.siren.next.spotify.SpotifySync(filesDir, prefs, pl, { m, p, b -> browse.spotify.change(m, p, b) },
            canSend = { !ci && auth.loggedIn && api.browseWaitMs() <= 0 }, limited = { api.browseWaitMs() > 0 },
            userId = { browse.profile.value?.id }, io = { io.execute(it) }, main = { main.post(it) })
        ytmLikes = com.oneuibook.siren.next.ytm.YtmLikes({ com.oneuibook.siren.next.ytm.Ytm.catalog }, prefs, { io.execute(it) },
            signedIn = { !ci && com.oneuibook.siren.next.ytm.YtmAuth.signedIn })
        // (a YouTube Music song's like goes to YouTube Music when signed in; everything else to Spotify's batches as before)
        pl.sync = object : com.oneuibook.siren.next.playlist.UnifiedPlaylists.Sync {
            override fun liked(uri: String, on: Boolean) {
                if (uri.startsWith(com.oneuibook.siren.next.playlist.UnifiedPlaylists.YTM_URI)) ytmLikes.liked(uri.removePrefix(com.oneuibook.siren.next.playlist.UnifiedPlaylists.YTM_URI), on)
                else sync.liked(uri, on)
            }
            override fun added(playlistId: String, uris: List<String>) {
                val yt = com.oneuibook.siren.next.playlist.UnifiedPlaylists.YTM_URI
                if (playlistId == com.oneuibook.siren.next.playlist.UnifiedPlaylists.LIKED_ID) uris.filter { it.startsWith(yt) }.forEach { ytmLikes.liked(it.removePrefix(yt), true) }
                sync.added(playlistId, uris)
            }
            override fun deleted(playlistId: String) = sync.deleted(playlistId)
        }
        dormant.whenAwake { ytmLikes.flush() }
        browse.playlists = pl
        browse.sync = sync
        // the ♡'s likes kept while Spotify asks to wait (old Player.queueLike), sent once it lifts
        val likes = com.oneuibook.siren.next.spotify.LikeQueue(prefs, { id, on -> browse.liked.send(id, on) }, { api.browseWaitMs() },
            io = { io.execute(it) }, later = { ms, f -> main.postDelayed(f, ms) },
            tell = { h -> say(if (h != null) getString(R.string.like_queued_hours, h.toInt()) else getString(R.string.like_queued)) })
        browse.liked.waiting = likes
        browse.liked.held = { id -> sync.pendingLike("spotify:track:$id") }
        // (user 12-11 "♡ 좋아요, ＋ 플리 추가": the songs already liked on Spotify become the app's likes once, from the
        // liked list the ✓ read anyway: no request of its own)
        browse.liked.onWhole = { tracks ->
            if (!prefs.getBoolean(com.oneuibook.siren.next.playlist.UnifiedPlaylists.PREF_LIKES_TAKEN, false)) {
                pl.importLiked(tracks.mapNotNull { o ->
                    val x = com.oneuibook.siren.next.browse.Items.item(o) ?: return@mapNotNull null
                    com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromItem(x)
                        ?.copy(isrc = o.optJSONObject("external_ids")?.optString("isrc").orEmpty())
                })
                prefs.edit().putBoolean(com.oneuibook.siren.next.playlist.UnifiedPlaylists.PREF_LIKES_TAKEN, true).apply()
            }
        }
        mixed = com.oneuibook.siren.next.playlist.MixedQueue(object : com.oneuibook.siren.next.playlist.MixedQueue.Backend {
            private fun song(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry) =
                library.byId()["local:" + e.id] ?: library.songs.firstOrNull { it.uri == e.uri }
            override fun localPlayable(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry) = !library.state.value.loaded || song(e)?.let(local.playable) == true
            override fun playLocal(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry, sourceUri: String, title: String) {
                val one = song(e) ?: return
                play.playLocal(listOf(one), 0, sourceUri, title)
            }
            override fun playSpotify(uri: String, positionMs: Long) = play.playUris(listOf(uri), 0, positionMs = positionMs)
            override fun playYtm(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry, sourceUri: String, title: String) =
                play.playLocal(listOf(com.oneuibook.siren.next.local.LocalSong.ofYtm(e.id, e.title, e.artist, e.album, e.durationMs, e.art)), 0, sourceUri, title)
            override fun loggedIn() = auth.loggedIn
            // (roadmap P3: an ISRC match first, a name match only when the lengths are close)
            override fun findLocal(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry) = com.oneuibook.siren.next.playlist.UnifiedPlaylists.best(e,
                com.oneuibook.siren.next.playlist.UnifiedPlaylists.sameSongs(e.title, e.artist, library.songs, { it.title }, { it.artist }).filter { local.playable(it) }
                    .mapNotNull { com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromItem(com.oneuibook.siren.next.local.LocalLibrary.item(it)) })
            override fun findOnSpotify(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry, done: (com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry?) -> Unit) {
                io.execute {
                    val found = if (!auth.loggedIn) null else runCatching {
                        val q = if (e.isrc.isNotEmpty()) "isrc:" + e.isrc
                            else "track:\"" + e.title + "\" artist:\"" + e.artist.split(Regex("\\s*[,&;/]\\s*"))[0] + "\""
                        val a = browse.spotify.get("/search?type=track&limit=10&q=" + com.oneuibook.siren.next.spotify.SpotifyBrowse.enc(q))
                            .optJSONObject("tracks")?.optJSONArray("items")
                        // (roadmap P3: every result read, an ISRC match before a name match, and a name match only when the lengths are close)
                        val found = ArrayList<com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry>()
                        if (a != null) for (i in 0 until a.length()) {
                            val o = a.optJSONObject(i) ?: continue
                            val x = com.oneuibook.siren.next.browse.Items.item(o) ?: continue
                            val isrc = o.optJSONObject("external_ids")?.optString("isrc").orEmpty()
                            com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromItem(x)?.copy(isrc = isrc)?.let { found += it }
                        }
                        com.oneuibook.siren.next.playlist.UnifiedPlaylists.best(e, found)
                    }.getOrNull()
                    main.post { done(found) }
                }
            }
            // (roadmap P3, user "이름만 같은 곡은 확인 후 재생"): a sheet over the player, yes plays the stand-in
            override fun confirm(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry, same: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry, answer: (Boolean) -> Unit) {
                browse.menu.ask(com.oneuibook.siren.next.browse.ItemMenu.Ask(
                    title = getString(R.string.upl_ask_title),
                    subtitle = getString(R.string.upl_ask_subtitle, same.title, same.artist),
                    art = same.art.ifEmpty { e.art }.ifEmpty { null },
                    yes = getString(if (same.local) R.string.upl_ask_yes_local else R.string.upl_ask_yes_spotify),
                    no = getString(R.string.upl_ask_no), answer = answer))
            }
            override fun keep(saved: com.oneuibook.siren.next.playlist.MixedQueue.Saved?) {
                val k = com.oneuibook.siren.next.playlist.MixedQueue.PREF_SAVED
                prefs.edit().apply { if (saved == null) remove(k) else putString(k, saved.encode()) }.apply()
            }
            override fun showPaused(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry) {
                val t = e.toTrack() ?: return
                store.update { if (it.track != null) it else it.copy(track = t, playback = com.oneuibook.siren.next.state.Playback(
                    reportedAtMs = SystemClock.elapsedRealtime(), durationMs = t.durationMs)) }
            }
            override fun say(res: Int) = this@SirenApp.say(getString(res))
            override fun position() = store.value.playback.positionAt(SystemClock.elapsedRealtime())
            override fun seek(ms: Long) = play.seek(ms)
            override fun repeat() = store.value.repeat
            override fun stopped() {
                val now = SystemClock.elapsedRealtime()
                store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = 0, reportedAtMs = now)) }
            }
            override fun changed() { store.update { mixed.overlay(it) } }
        }, SystemClock::elapsedRealtime)
        play.mixed = mixed
        // (Siren 링크: the user's other Sirens on the same Wi-Fi; off until Settings > 내 Siren 기기)
        link = com.oneuibook.siren.next.link.Link(this)
        link.install()
        local.ended = { (mixed.playing(store.value.track?.id) && mixed.onEnded()) || standInEnded() }
        // (a stand-in for a Spotify list's song is that list's: YouTube Music's own up-next is not added after it)
        local.foreign = { mixed.isActive || listFallback.standIn >= 0 }
        if (!ci) dormant.whenAwake { likes.schedule() }
        // back online (roadmap P2): what stopped for no network or a server error goes again now, not at the next start
        if (!ci) dormant.whenAwake { runCatching {
            getSystemService(android.net.ConnectivityManager::class.java)?.registerDefaultNetworkCallback(
                object : android.net.ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: android.net.Network) { main.post { if (dormant.awake) { likes.onNetworkBack(); sync.onNetworkBack() } } }
                    // (the music servers are asked again; on mobile data alone, or on nothing, they are away at once)
                    override fun onCapabilitiesChanged(network: android.net.Network, c: android.net.NetworkCapabilities) {
                        if (dormant.awake) net.onNetwork(network,
                            c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) ||
                                c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN))
                    }
                    override fun onLost(network: android.net.Network) { if (dormant.awake) net.onNetwork(null, false) }
                })
        } }
    }

    /**
     * The songs of different sources found to be the same one (docs/UNIFIED_MODE_PLAN.md §4.1, files/song_links_v1.json):
     * only written down for now; what plays is looked for as before.
     */
    internal val songLinks by lazy { com.oneuibook.siren.next.core.ffi.SongLinkFile.open(filesDir.absolutePath.wire()) }

    /** The player's songs [a] and [b] are the same, by name (a worker thread). */
    private fun sameSong(a: String, b: String) { if (!com.oneuibook.siren.next.ci.Ci.on) songLinks.put(a.wire(), b.wire(), false, System.currentTimeMillis()) }

    /**
     * b97: a YouTube Music song's Spotify track id for its Canvas: the hand-off's searches ([com.oneuibook.siren.next.ytm.YtmMatch.spotifyQueries])
     * and its match (title, artist, length; a name written otherwise when the lengths agree). "" none; null not asked
     * (signed out, the search failed). Blocking.
     */
    private fun ytmSpotifyId(t: com.oneuibook.siren.next.state.Track): String? {
        if (!auth.loggedIn) return null
        val ym = com.oneuibook.siren.next.ytm.YtmMatch
        val w = com.oneuibook.siren.next.ytm.YtmMatch.Wanted(t.title, t.artist, t.durationMs, t.id.local)
        for (q in ym.spotifyQueries(w)) {
            val a = runCatching {
                browse.spotify.get("/search?type=track&limit=10&q=" + com.oneuibook.siren.next.spotify.SpotifyBrowse.enc(q)).optJSONObject("tracks")?.optJSONArray("items")
            }.getOrElse { return null } ?: continue
            val found = (0 until a.length()).mapNotNull { i -> com.oneuibook.siren.next.browse.Items.item(a.optJSONObject(i)) }
            ym.pickAllowingNamedApart(w, found, { it.title }, { it.subtitle }, { it.durationMs })
                ?.let { return it.uri.removePrefix("spotify:track:").also { id -> sameSong("spotify:$id", t.id.value) } }
        }
        return ""
    }

    /**
     * The shared playlist's queue as it was when the app last closed (user "이어가"), back without playing: not over
     * something already playing, and forgotten when its playlist or its song is gone.
     */
    private fun restoreMixed(prefs: android.content.SharedPreferences) {
        val k = com.oneuibook.siren.next.playlist.MixedQueue.PREF_SAVED
        val saved = com.oneuibook.siren.next.playlist.MixedQueue.Saved.decode(prefs.getString(k, null)) ?: return
        val s = store.value
        if (s.playback.playing || mixed.isActive) return
        val pl = browse.playlists?.get(saved.playlistId)
        if (pl == null || !mixed.restore(saved, pl, s.track?.id)) prefs.edit().remove(k).apply()
    }

    /**
     * The store Apple's albums are looked for in first: the Spotify account's country as last read, else the phone's.
     * One place for the app and the self test (2.8.2: the self test read it another way and could find a cover in a
     * store the app did not ask).
     */
    fun appleCountry(): String = runCatching { browse.spotify.saved("/me")?.optString("country") }.getOrNull()?.takeIf { it.length == 2 }
        ?: java.util.Locale.getDefault().country

    /**
     * A row of 이어서 재생 tapped (old Player.playFromActiveQueue, diff item 29): that song plays, with the list after it
     * as the fallback, from the playlist / album it plays from when there is one, else as a plain list.
     */
    fun playFromQueue(i: Int) {
        // (Siren 링크: a remote's row plays on the device it is the remote of)
        if (::link.isInitialized && link.remote.on) { link.remote.jump(i); return }
        if (mixed.isActive) { mixed.jumpTo(mixed.index + 1 + i); return }
        // (a stand-in plays: the row is the Spotify list's own song)
        standInNow()?.let { k ->
            // (the row's own song in the list: a song of no known name has no row, so rows and list places can differ)
            val uri = store.value.upNext.getOrNull(i)?.let { "spotify:track:" + it.id.local } ?: return
            val at = listFallback.uris.withIndex().firstOrNull { it.index > k && it.value == uri }?.index ?: return
            goList(listFallback.at(at, 1, fallbackAlways()))
            return
        }
        if (local.owns) { local.jumpUpNext(i); return }
        val s = store.value
        val spot = s.upNext.filter { it.id.source == com.oneuibook.siren.next.state.Source.SPOTIFY }
        val t = s.upNext.getOrNull(i)?.takeIf { it.id.source == com.oneuibook.siren.next.state.Source.SPOTIFY } ?: return
        val uris = spot.map { "spotify:track:" + it.id.local }
        val at = spot.indexOfFirst { it.id == t.id }.coerceAtLeast(0)
        upNext.playedFrom(i)
        val ctx = s.context.uri
        if (ctx != null && (ctx.contains(":playlist:") || ctx.contains(":album:"))) play.playContext(ctx, uris[at], uris, at)
        else play.playUris(uris, at)
    }

    /** Sing (§3.3): on for this song only, and only when its lyrics have a pronunciation line. */
    fun toggleSing() {
        val s = store.value
        val l = (s.track?.let { lyrics.lyrics.value[it.id] } as? LyricsFor.Found)?.lyrics
        store.update { it.withSing(!it.singOn, l?.hasPron == true) }
    }

    fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Item 24 E4: Spotify's refusal reason as a phrase for the failed-play note (null: not one Siren knows). */
    private fun playWhy(code: Int, reason: String, message: String): String? =
        when (com.oneuibook.siren.next.spotify.PlayReasons.kind(code, reason, message)) {
            com.oneuibook.siren.next.spotify.PlayReasons.Kind.NOT_CONTROLLABLE -> getString(R.string.why_not_controllable)
            com.oneuibook.siren.next.spotify.PlayReasons.Kind.PREMIUM -> getString(R.string.why_premium)
            com.oneuibook.siren.next.spotify.PlayReasons.Kind.RATE_LIMITED -> getString(R.string.why_rate_limited)
            com.oneuibook.siren.next.spotify.PlayReasons.Kind.NO_DEVICE -> getString(R.string.why_no_device)
            com.oneuibook.siren.next.spotify.PlayReasons.Kind.CANT_PLAY_THIS -> getString(R.string.why_cant_play_this)
            com.oneuibook.siren.next.spotify.PlayReasons.Kind.NO_MORE_SONGS -> getString(R.string.why_no_more_songs)
            com.oneuibook.siren.next.spotify.PlayReasons.Kind.SIGNED_OUT -> getString(R.string.why_signed_out)
            com.oneuibook.siren.next.spotify.PlayReasons.Kind.REFUSED -> getString(R.string.why_player_refused)
            com.oneuibook.siren.next.spotify.PlayReasons.Kind.LOST_LIST -> getString(R.string.why_player_lost_list)
            null -> null
        }

    private companion object {
        /** The test app off screen follows another device's playback this long ([restHost]). */
        const val FOLLOW_MS = 60 * 60_000L
    }
}
