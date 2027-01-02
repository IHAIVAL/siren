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
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.output.LocalRoutes
import com.oneuibook.siren.next.playback.PlaybackService
import com.oneuibook.siren.next.playback.StorePlayer
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.ytm.quality
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import com.oneuibook.siren.next.spotify.soloist.tells
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Quality
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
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
     * the album's uri ("spotify:album:…" / "ytm:MPRE…" / a file's [com.oneuibook.siren.next.art.MotionStore.localAlbum] / "apple:album:…"), its artist and its name; b83 item 8, its editor's notes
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
    /** YouTube Music songs that are videos: their pictures in the player (docs/VIDEO_PLAN.md). */
    lateinit var videos: com.oneuibook.siren.next.playback.SongVideos
        internal set // tests put in one whose pictures are made up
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
    private lateinit var names: com.oneuibook.siren.next.spotify.SongNames
    lateinit var lyrics: LyricsStore
    /** Lyrics linked to a song by hand (the Aa menu's "가사 직접 연결"). */
    lateinit var lyricsLink: com.oneuibook.siren.next.lyrics.LyricsLink
        internal set
    /** The song whose lyrics are being linked by hand (the sheet is open), or null. */
    var linking by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.state.Track?>(null)
    /** The song whose lyrics are being written or edited by hand ("가사 직접 입력·편집", old LyricsEdit). */
    var editing by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.state.Track?>(null)
    /** What the share screen is up for: a song's lyrics ("가사 공유", a long press on a line), a song, an album or a playlist. */
    var sharing by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.browse.ShareJob?>(null)
    /** 3.2.0 C3: the "내 움직이는 커버" sheet's song / album, or null. */
    var myMotionAsk by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.browse.MyMotionAsk?>(null)
    /** 3.3.0 E3: the cover edit screen, over everything (a photo of the user's cover, a shared playlist's cover). */
    var coverEdit by androidx.compose.runtime.mutableStateOf<com.oneuibook.siren.next.browse.CoverEditJob?>(null)
    /** Spotify 무손실 as the screens see it; [com.oneuibook.siren.next.spotify.soloist.SpotifyLossless.player] is null until a build brings one. */
    lateinit var lossless: com.oneuibook.siren.next.spotify.soloist.SpotifyLossless
        internal set
    /** This phone's lossless player of Spotify and what it is together with the web player; null where it cannot be had: the web player alone, as ever. */
    var soloist: com.oneuibook.siren.next.spotify.soloist.PhoneLossless? = null
        private set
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
            remoteRoute?.app(v)
            soloist?.screen(v)
            if (::dormant.isInitialized) dormant.look()
        }
    /** When the app last left the screen. */
    private var leftAt = 0L
    /** The test app's sleep mode, the one gate for everything the app does by itself (the release app: always awake). */
    lateinit var dormant: com.oneuibook.siren.next.rest.Dormant
        private set
    /** 2.8.7: the other Connect device's songs followed with the app off screen, for the session's card ([com.oneuibook.siren.next.spotify.AwayFollow]). */
    private lateinit var away: com.oneuibook.siren.next.spotify.AwayFollow
    /** Whether the device this phone only found playing is live, so that the session shows its song too ([gate]). */
    lateinit var remoteCard: com.oneuibook.siren.next.playback.RemoteCard
        private set
    /** The device that plays, made known to Android by name (the media card, the Now Bar); null before Android 16. */
    var remoteRoute: com.oneuibook.siren.next.output.RemoteRoute? = null
        private set
    /** Its system side, which the system's binding finds here ([com.oneuibook.siren.next.output.RemoteRouteService]). */
    internal var routePhone: com.oneuibook.siren.next.output.RouterPhone? = null
        private set
    private val outputs by lazy { com.oneuibook.siren.next.output.OutputPick(this) }
    /** Song tempos (old TrackBpm): the quality line's BPM; [com.oneuibook.siren.next.playback.TrackBpm.forVersion] for borrowed lyrics. */
    lateinit var tempo: com.oneuibook.siren.next.playback.TrackBpm
        private set
    /** The sleep timer (⋮ > 슬립 타이머, the account popup's tile): pauses, fading the in-app player out first. */
    val sleep: com.oneuibook.siren.next.playback.SleepTimer get() = play.sleep
    /** On-device music (N11): the library, its player, and the one way to the player's commands for both sources. */
    lateinit var library: com.oneuibook.siren.next.local.PhoneLibrary
    /** The user's music servers inside 내 기기 음악 (docs/NETWORK_SOURCES_PLAN.md). */
    lateinit var net: com.oneuibook.siren.next.net.NetMusic
        internal set
    lateinit var local: com.oneuibook.siren.next.local.LocalPlayback
        internal set
    /** Spotify's songs that Siren plays itself. */
    private val pipe = com.oneuibook.siren.next.local.PipeVoice
    lateinit var play: com.oneuibook.siren.next.playback.PlayRouter
        internal set
    /** 2.5.2 B-3: the lyric line for the lock screen (off unless Settings > Lyrics turns it on). */
    lateinit var lockLyrics: com.oneuibook.siren.next.playback.LockLyrics
        private set
    /** Shared playlists and the app's own likes (＋), PORT_PLAN 3.1–3.2. */
    lateinit var playlists: com.oneuibook.siren.next.playlist.UnifiedPlaylists
        internal set
    /** A shared playlist playing: Spotify and on-device songs in one queue (PORT_PLAN 3.2). */
    val mixed: com.oneuibook.siren.next.playlist.MixedQueue get() = play.mixed
    /** The app's likes and playlist adds, sent to Spotify in batches (PORT_PLAN 3.3). */
    lateinit var sync: com.oneuibook.siren.next.spotify.SpotifySync
        internal set
    /** YouTube Music likes, given to the account when signed in (the app's own like stays either way). */
    lateinit var ytmLikes: com.oneuibook.siren.next.ytm.YtmLikes
    /** Siren 링크: the user's other Sirens on the same Wi-Fi (hand over, remote). */
    lateinit var link: com.oneuibook.siren.next.link.Link
        internal set
    /** "다른 기기로 보내기", as the shared screens ask for it. */
    var giving: com.oneuibook.siren.next.link.Giving? = null
        get() = field ?: if (::link.isInitialized) link else null
        internal set
    /** Signed in to Spotify by another way than its page ([com.oneuibook.siren.next.link.Handover]): the activity there is, goes on as after it. */
    var spotifyCame: () -> Unit = {}
    /** Siren 링크 L3: shared playlists, the app's likes and lyric links kept the same on the user's paired Sirens. */
    val share = com.oneuibook.siren.next.link.LinkShare(this)
    /** Android Auto: the lists and picks of the car's screen (car/). */
    val car by lazy { com.oneuibook.siren.next.car.Car(this) }
    /** Lyrics linked by hand (kept in files/). */
    lateinit var lyricPins: com.oneuibook.siren.next.lyrics.LyricsPins
    val io = Executors.newFixedThreadPool(4)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: ListenableFuture<MediaController>? = null
    /** The behaviour tests play on this phone with no media service to bind to (Robolectric answers the bind with no name). */
    internal var noSession = false

    /** "Headphones gone" that is only the sound moving to an output picked in Siren (3.8.1): nothing pauses. */
    private fun ownSwitch(): Boolean = ::routes.isInitialized && routes.switching()

    private fun fallbackOn(): Boolean = com.oneuibook.siren.next.ytm.YtmFallback.on(getSharedPreferences("siren", Context.MODE_PRIVATE))

    /**
     * A list shows a song Spotify can't play: it is looked up on YouTube Music, so its row can say whether 폴백 모드
     * will play it (2.8.2, user 12-13 "풀백 작동도 미리 표기"). One at a time, off the playing lookups' threads, a few
     * waiting at most (the rows on screen; a long list's others ask when they are scrolled to).
     */
    private fun lookForMark(w: com.oneuibook.siren.next.ytm.YtmFallback.Want) {
        if (!fallbackOn() || com.oneuibook.siren.next.ci.Ci.on || android.os.Build.FINGERPRINT == "robolectric") return
        if (markWaiting.size >= 6 || !markWaiting.add(w.uri)) return
        markIo.execute { try { sameSong.onYtm(w) } catch (_: Exception) {} finally { markWaiting.remove(w.uri) } }
    }
    private val markIo by lazy { Executors.newSingleThreadExecutor() }
    private val markWaiting: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Siren 링크 (plan §6, 3): another device's song file this one doesn't have, as the same song on YouTube Music by
     * 폴백 모드's pick rules (a worker thread); null when there is none.
     */
    fun ytmSame(title: String, artist: String, durationMs: Long): com.oneuibook.siren.next.ytm.YtmItem? =
        (sameSong.onYtm(com.oneuibook.siren.next.ytm.YtmFallback.Want("link:$title|$artist", title, artist, durationMs))
            as? com.oneuibook.siren.next.ytm.YtmFallback.Found.Song)?.item

    /** A short note on screen, from any thread. */
    internal fun say(text: String) { main.post { car.said(text); android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show() } }

    /** A play the user asked for that went nowhere says why on screen (b25 failed silently). */
    private fun sayProblem(p: SpotifyPlayback.Problem) {
        // (2.0.0 item 30: another phone's or tablet's Siren that did not answer is said as such, with what to do)
        val sirenThere = (p.code == SpotifyPlayback.TRANSFER_FAILED || p.code == SpotifyPlayback.REMOTE_GONE) &&
            com.oneuibook.siren.next.spotify.DeviceNames.isSirenName(p.detail)
        if (sirenThere) say(getString(R.string.play_siren_asleep, p.detail)) else
        say(when (p.code) {
            0 -> car.noDevice() ?: getString(R.string.play_failed_device)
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

    /**
     * Machine translation (old Lyrics.find's last step, off unless an engine is chosen in Settings > Lyrics): only the
     * lines the sources left without a translation, into the app's language. The lookup's thread.
     */
    private fun machineTranslate(r: com.oneuibook.siren.next.lyrics.Lyrics): com.oneuibook.siren.next.lyrics.Lyrics? =
        com.oneuibook.siren.next.lyrics.MachineTranslate.lay(this, getSharedPreferences("siren", Context.MODE_PRIVATE), r)

    /** The keyless machine translation laid on the synced lyrics at once (its own thread, so the lookup goes on). */
    private val quickIo by lazy { Executors.newSingleThreadExecutor() }

    /**
     * BitChord study 12-12 (user: add, off by default): with the keyless engine chosen, the synced lyrics shown early get
     * its lines at once ("Google 기계 번역" in the source sheet); the web translation looked for after them replaces
     * them when it comes (the lookup goes on from the untranslated lyrics). Null when there is nothing to do.
     */
    private fun quickMachine(s: com.oneuibook.siren.next.lyrics.Lyrics, key: String): java.util.concurrent.Future<*>? {
        if (!com.oneuibook.siren.next.lyrics.MachineTranslate.quickWanted(getSharedPreferences("siren", Context.MODE_PRIVATE), s)) return null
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

    /**
     * The system wants memory: the lyrics' line pictures go but for those on screen ([com.oneuibook.siren.next.ui.LyricsMemory]),
     * and the page kept made under the one shown (docs/ALBUM_STUTTER_PLAN.md S3) while the app is on the screen: in the
     * background Android drops its pictures by itself, and Compose lets go of nothing until the app is back.
     * Android 14 and later says so only as the app leaves the screen and in the background; before, also while it runs short.
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        @Suppress("DEPRECATION")
        if (level >= TRIM_MEMORY_RUNNING_LOW) com.oneuibook.siren.next.ui.LyricsMemory.letGo()
        @Suppress("DEPRECATION")
        if ((level == TRIM_MEMORY_RUNNING_LOW || level == TRIM_MEMORY_RUNNING_CRITICAL) && ::browse.isInitialized) browse.letGo()
    }

    /** (the language, of the phone or of Siren alone: songs are called in it, and Spotify's page speaks it) */
    override fun onConfigurationChanged(c: android.content.res.Configuration) {
        super.onConfigurationChanged(c)
        if (!::names.isInitialized) return
        io.execute { if (names.speaks()) { com.oneuibook.siren.next.spotify.SpotifyOpen.reword(); main.post { browse.refresh++ } } }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        com.oneuibook.siren.next.ui.LyricsMemory.letGo()
        if (::browse.isInitialized) browse.letGo()
    }

    override fun onCreate() {
        super.onCreate()
        // (the test builds' second process, which only opens Vulkan and ends: nothing of the app is there)
        if (BuildConfig.TEST_APP && getProcessName().endsWith(com.oneuibook.siren.next.ci.GraphicsCheck.PROCESS)) return
        com.oneuibook.siren.next.ci.Startup.processStarted(this)
        com.oneuibook.siren.next.selftest.Exits.install(this)
        com.oneuibook.siren.next.core.PhoneTrust.open()
        val prefs = getSharedPreferences("siren", Context.MODE_PRIVATE)
        dormant = com.oneuibook.siren.next.rest.Dormant(this, main, restHost)
        store = PlayerStore()
        lyricOffsets = com.oneuibook.siren.next.lyrics.LyricOffsets(prefs)
        lossless = com.oneuibook.siren.next.spotify.soloist.SpotifyLossless(prefs)
        com.oneuibook.siren.next.ytm.YtmAuth.init(prefs)
        // (does YouTube still take the account? One that it does not is renewed from the sign-in's own page; the pages say it when that fails)
        com.oneuibook.siren.next.ytm.Ytm.run {
            if (http === com.oneuibook.siren.next.spotify.UrlHttp || session != null)
                http = com.oneuibook.siren.next.ytm.YtmSession(renew = { com.oneuibook.siren.next.ytm.YtmLogin.renewed(this@SirenApp) }, over = {})
        }
        com.oneuibook.siren.next.ytm.YtmFallback.finder = { w -> lookForMark(w) }
        // (user 12-13: 폴백 모드 needs YouTube Music's sign-in; signed out, it stops and says so. The stand-in playing
        // plays on to its end, no other is looked up or started)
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
        soloist = losslessOf(prefs)
        spotify = SpotifyPlayback(
            store, api, prefs, soloist?.device ?: SpotifyWebDevice,
            io = { io.execute(it) },
            later = { ms, f -> main.postDelayed(f, ms) },
            clock = SystemClock::elapsedRealtime,
        )
        SpotifyWebDevice.tokenSource = { auth.token() }
        SpotifyWebDevice.signedIn = { auth.loggedIn }
        SpotifyWebDevice.playingHere = { spotify.inAppActive && store.value.playback.playing }
        SpotifyWebDevice.expireToken = { auth.expire() }
        if (BuildConfig.TEST_APP) SpotifyWebDevice.setRest(prefs.getBoolean(SpotifyWebDevice.PREF_REST, false))
        val hears = object : com.oneuibook.siren.next.spotify.soloist.OneSpotifyDevice.Listener {
            override fun onReady(deviceId: String) = spotify.onDeviceReady(deviceId)
            override fun onMoved(from: String, id: String, going: Boolean) {
                val at = spotify.reportedDevice?.id
                when {
                    // (what plays is another source's, or another device's of the account)
                    spotify.yielded || at != null && at != from && at != id -> {}
                    going -> spotifyGoesOn()
                    at == null -> spotify.onDeviceReady(id)
                    !store.value.playback.playing -> spotify.transfer(com.oneuibook.siren.next.spotify.Device(id, soloist?.device?.connectName.orEmpty(), "Computer"), play = false) {}
                }
            }
            override fun onNothingLoaded() = spotifyGoesOn()
            override fun onQuality() { if (::link.isInitialized) link.tellOfMe() }
            override fun onVolume() { if (::link.isInitialized) link.tellOfMe() }
            override fun onOptionRefused(shuffle: Boolean) = spotify.optionRefused(shuffle)
            // (as the web player's refusals below: a seek goes once more, and only then it is said)
            override fun onRefused(command: String) {
                val quiet = !spotify.inAppActive || spotify.quietErrors()
                if (!quiet && command == com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.SEEK && spotify.retryRefusedSeek()) return
                // (the bar and the button go back to what it does)
                soloist?.device?.askState()
                if (!quiet) say(getString(R.string.play_device_error, getString(R.string.why_player_refused)))
            }
            override fun onState(state: SdkState) {
                spotify.onSdkState(state)
                // (0.0.12 feedback C) the player's own next songs at the head of 이어서 재생, before Spotify's queue answers
                if (::upNext.isInitialized && spotify.inAppActive && !(::play.isInitialized && mixed.isActive)) com.oneuibook.siren.next.spotify.SpotifyMapping.trackOf(state)?.let { now ->
                    upNext.fromPlayer(now.id, state.next.mapNotNull { com.oneuibook.siren.next.spotify.SpotifyMapping.trackOf(it) })
                }
                // (a shared playlist's Spotify song: its end is read here, old UnifiedPlaylist.onSpotifyWebState)
                main.post { if (::play.isInitialized) mixed.onSpotifyState(state.trackId, state.paused, state.positionMs, state.durationMs) }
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
        soloist?.also { phone ->
            lossless.player = phone
            Quality.ofSpotify = { phone.one.quality }
            phone.tells(object : com.oneuibook.siren.next.spotify.soloist.PhoneLossless.App {
                override val here get() = spotify.inAppActive
                override val playing get() = store.value.playback.playing
                override val othersPlay get() = link.peers.value.any { it.playing }
                override fun pause() = spotify.pauseHere()
                override fun play() = spotify.toggle()
                override fun came(song: String, lossless: Boolean) = this@SirenApp.lossless.hint.heard(song, lossless)
            }, hears)
        } ?: SpotifyWebDevice.tells(hears)
        // a play the user asked for that went nowhere says why on screen (b25 failed silently)
        spotify.onProblem = { p -> main.post { if (::play.isInitialized) play.problem(p) else sayProblem(p) } }
        // On-device music (old LocalMusic): starting it pauses Spotify, and a Spotify play stops it (PlayRouter)
        library = com.oneuibook.siren.next.local.PhoneLibrary(this, io, prefs, finder = Executors.newSingleThreadExecutor { r -> Thread(r, "local-find") })
        net = com.oneuibook.siren.next.net.NetMusic(this, prefs, library)
        library.onReload = { io.execute { net.publish() } }
        library.netFile = { t -> t.net?.let { n -> com.oneuibook.siren.next.local.FileFacts(bytes = net.size(n), place = net.sources.get(n.substringBefore('.'))?.name ?: t.lender?.let { link.lenderName(t) }.orEmpty(), added = t.added) } }
        com.oneuibook.siren.next.local.LocalArt.netMissing = { f -> net.makeArt(f) }
        val focus = com.oneuibook.siren.next.local.LocalFocus(this, { local.onFocusChange(it) }, { if (!ownSwitch()) local.onNoisy() })
        local = com.oneuibook.siren.next.local.LocalPlayback(store, library, prefs,
            open = { t ->
                t.ytm?.let { com.oneuibook.siren.next.local.SongVoice.openYtm(this, it, io) }
                    ?: t.net?.let { n -> com.oneuibook.siren.next.local.SongVoice.openNet(this, io, net, n) }
                    ?: com.oneuibook.siren.next.local.SongVoice.open(this, t)
            },
            focus = focus, clock = SystemClock::elapsedRealtime,
            place = getSharedPreferences(com.oneuibook.siren.next.local.PlaceKept.FILE, Context.MODE_PRIVATE),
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
            sound = com.oneuibook.siren.next.local.LocalSound(prefs) { uri, done -> gainTags(uri, io, done) },
            later = { ms, f -> main.postDelayed(f, ms) })
        library.gain = { t ->
            val rg = com.oneuibook.siren.next.local.ReplayGain
            // (the song that plays from here, with nothing kept off it: 유선 무손실 plays it as it is)
            if (!rg.on(prefs) || store.value.output.remote || store.value.track?.id != t.trackId || com.oneuibook.siren.next.output.WiredLossless.state.value.acting) null
            else { gainTags(t.uri, Runnable::run, null); rg.cached(t.uri)?.takeUnless { it.isEmpty() }?.let { 20 * kotlin.math.log10(rg.factor(it, rg.mode(prefs)).coerceAtLeast(0.0001f)) } }
        }
        local.onFailed = { if (store.value.track?.let { link.sayFailed(it.id.value) } != true) say(getString(R.string.playback_failed)) }
        // (music servers, plan 4: a song whose server isn't there is dimmed, passed over, and said when it is tapped)
        local.playable = { t -> t.net?.let { net.playable(it) } ?: true }
        local.onUnreachable = { t -> if (t?.lender == null || !link.sayAway(t)) { say(getString(R.string.net_away)); net.check(again = true) } }
        local.onAhead = { t, next, later -> net.playing(t.net, next?.net, later) }
        local.onStreamHeld = { if (store.value.track?.let { link.sayHeld(it.id.value) } != true) say(getString(R.string.stream_held)) }
        // (YouTube Music's up-next after a list of its songs, and a song's radio, user 12-12; signed in: the account's own)
        val ytmRadio by lazy { com.oneuibook.siren.next.ytm.YtmRadio(com.oneuibook.siren.next.ytm.Ytm.catalog) }
        local.radio = { seed, cont, done ->
            io.execute {
                val page = if (ci) null else runCatching { if (cont != null) ytmRadio.more(cont) else ytmRadio.start(seed.ytm!!) }.getOrNull()
                val songs = page?.songs.orEmpty().map { com.oneuibook.siren.next.local.LocalSong.ofYtm(it) }
                main.post { done(songs, page?.continuation) }
            }
        }
        local.onTakeOver = { spotify.yieldToOther() }
        play = com.oneuibook.siren.next.playback.PlayRouter(local, spotify, object : com.oneuibook.siren.next.playback.PlayRouter.Host {
            override fun io(job: () -> Unit) = io.execute(job)
            override fun main(job: () -> Unit) { main.post(job) }
            override fun say(res: Int, title: String?) = this@SirenApp.say(if (title == null) getString(res) else getString(res, title))
            override fun onlySpotify() {
                val name = if (::link.isInitialized) com.oneuibook.siren.next.output.Outputs.nameOf(store.value.output, link.peers.value, link.friends.value) else ""
                this@SirenApp.say(if (name.isBlank()) getString(R.string.queue_only_spotify) else getString(R.string.queue_only_spotify_on, name))
            }

            override fun order() = com.oneuibook.siren.next.playback.PlayOrder.kept(prefs)
            override fun fallbackOn() = this@SirenApp.fallbackOn()
            override fun product() = if (::browse.isInitialized) browse.profile.value?.product else null
            override fun looksAhead() = !com.oneuibook.siren.next.ci.Ci.on && android.os.Build.FINGERPRINT != "robolectric"
            override fun lookUp(w: com.oneuibook.siren.next.ytm.YtmFallback.Want) = sameSong.onYtm(w)
            override fun prepare(videoId: String) { runCatching { com.oneuibook.siren.next.ytm.YtmStream.resolve(videoId) } }
            override fun place(uri: String): Pair<String, String?>? {
                if (!::browse.isInitialized) return null
                val p = uri.split(":")
                return runCatching { com.oneuibook.siren.next.browse.Items.item(browse.spotify.get(if (p[1] == "playlist") "/playlists/${p[2]}" else "/albums/${p[2]}")) }.getOrNull()
                    ?.let { it.title to it.image }
            }
            override fun playedFrom(i: Int) = upNext.playedFrom(i)
            override fun problem(p: SpotifyPlayback.Problem) = sayProblem(p)
            override fun pageLevel(k: Float) { SpotifyWebDevice.setLevel(k); pipe.setLevel(k) }

            override fun libraryRead() = library.state.value.loaded
            override fun file(e: Entry) = library.song("local:" + e.id) ?: library.songs.firstOrNull { it.uri == e.uri }
            override fun borrowed(s: com.oneuibook.siren.next.local.LocalSong) = if (::link.isInitialized) link.borrowed(s) else s
            override fun loggedIn() = auth.loggedIn
            override fun findLocal(e: Entry) = sameSong.onPhone(e)
            override fun findOnSpotify(e: Entry, done: (Entry?) -> Unit) {
                io.execute { val found = sameSong.onSpotify(e); main.post { done(found) } }
            }
            // (roadmap P3, user "이름만 같은 곡은 확인 후 재생"): a sheet over the player, yes plays the stand-in
            override fun confirm(e: Entry, same: Entry, answer: (Boolean) -> Unit) {
                browse.menu.ask(com.oneuibook.siren.next.browse.ItemMenu.Ask(
                    title = getString(R.string.upl_ask_title),
                    subtitle = getString(R.string.upl_ask_subtitle, same.title, same.artist),
                    art = same.art.ifEmpty { e.art }.ifEmpty { null },
                    yes = getString(if (same.local) R.string.upl_ask_yes_local else R.string.upl_ask_yes_spotify),
                    no = getString(R.string.upl_ask_no), answer = answer))
            }
        })
        scope.launch { store.state.collect { play.watch() } }
        val awake = com.oneuibook.siren.next.playback.SleepAwake(this)
        val sleep = play.sleep.also { t -> t.changed = { awake.look(t.active(), t.remainingMs(), store.value) } }
        scope.launch { store.state.collect { sleep.changed() } }
        // (유선 무손실: it is for songs of the user's own playing here and Spotify's that come through the pipe, and its badge for
        // what was measured of this very song)
        val wired = com.oneuibook.siren.next.output.WiredLossless
        local.wired = wired
        wired.start(this, prefs, here = { wired.own(store.value) }, changed = { soundAgain() })
        scope.launch { combine(store.state, pipe.plays) { s, _ -> wired.own(s) }.distinctUntilChanged().collect { wired.look() } }
        // (before the web player's page is made, which then need not be)
        soloist?.let { phone -> dormant.whenAwake { phone.begin() } }
        scope.launch {
            // (Spotify's lossless player may say only after the song began what it comes in)
            val songs = soloist?.let { phone -> combine(store.state, phone.quality) { s, _ -> s } } ?: store.state
            combine(songs.map { it to Quality.of(it) }.distinctUntilChangedBy { Triple(it.second, wired.own(it.first), it.first.track?.id?.source) }, wired.state, pipe.plays) { (s, q), w, _ -> wired.own(s) && wired.badge(w, q, s.track?.id?.source == com.oneuibook.siren.next.state.Source.SPOTIFY) }
                .collect { com.oneuibook.siren.next.ui.QualityBadge.wired = it }
        }
        dormant.whenAwake { scope.launch { while (true) { kotlinx.coroutines.delay(1000); play.watch() } } }
        // (old PlaybackGuard, PORT_PLAN P1: unplugged headphones pause Spotify in Siren's own player too)
        runCatching {
            registerReceiver(object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context, i: android.content.Intent) {
                    if (i.action == android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY && !ownSwitch()) {
                        val pauses = prefs.getBoolean(com.oneuibook.siren.next.local.LocalPlayback.PREF_UNPLUG, true) || (pipe.plays.value && wired.pausesUnplugged)
                        val sounds = store.value.let { it.playback.playing && !it.output.remote }
                        com.oneuibook.siren.next.playback.EventLogs.buds.add("headphones gone" + if (!sounds) ", nothing playing here" else if (pauses) ", paused" else ", plays on (setting off)")
                        play.onNoisy(pauses)
                    }
                }
            }, android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        }
        // (2.8.7, user 12-13 "커넥트로 타기기에 보낸 후 곡 넘어갔을때 상단바에서 안바뀌는게 그대로네": the device the playback
        // was sent to is asked on with the app off screen, while the phone's screen is on)
        away = com.oneuibook.siren.next.spotify.AwayFollow({ if (ci) 0L else spotify.awayPollMs() }, { force -> spotify.look(force) },
            { ms, r -> main.postDelayed(r, ms) }, { main.removeCallbacks(it) })
        away.app(onScreen)
        remoteCard = com.oneuibook.siren.next.playback.RemoteCard(
            on = { prefs.getBoolean(com.oneuibook.siren.next.playback.RemoteCard.PREF, true) },
            clock = SystemClock::elapsedRealtime, later = { ms, r -> main.postDelayed(r, ms) }, cancel = { main.removeCallbacks(it) },
            canAsk = { !ci && auth.loggedIn && !api.backedOff() }, ask = { spotify.look(force = true) },
            changed = { if (!gating) sessionAgain() })
        remoteCard.app(onScreen)
        if (android.os.Build.VERSION.SDK_INT >= 36) nameRemotes(com.oneuibook.siren.next.output.RouterPhone(this).also { routePhone = it })
        // (the channel of the notification a remote had up to 3.17, gone from the phone's settings with it)
        runCatching { getSystemService(android.app.NotificationManager::class.java)?.deleteNotificationChannel("remote") }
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
        sessionPlayer.shows = ::shows
        sessionPlayer.routeId = { remoteRoute?.id }
        sessionPlayer.waiting = { car.desk.waiting }
        sessionPlayer.letGo = { car.desk.pause() }
        sessionPlayer.idOf = car::idOf
        sessionPlayer.picks = { car.heard }
        sessionPlayer.resume = car::play
        sessionPlayer.queued = { car.on }
        sessionPlayer.pictureOf = car::queuePicture
        sessionPlayer.jump = car::jump
        SpotifyWebDevice.windowless = { car.pageHome() }
        SpotifyWebDevice.onAlone = car::noteAlone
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
            spotifyOf = if (ci) null else { t -> sameSong.spotifyOf(t) })
        videos = com.oneuibook.siren.next.ytm.PhoneVideos.of(this, prefs)
        com.oneuibook.siren.next.browse.Images.local = { key, px -> com.oneuibook.siren.next.local.LocalArt.load(this, key, px) }
        routes = LocalRoutes(this)
        com.oneuibook.siren.next.playback.BudsSigns.listen(this)
        routes.localSong = { store.value.track?.id?.source?.phonePlayer == true }
        // the browse pages' model, once per app (N9/N10, browse thread): pages, settings, likes, scrobbling
        browse = com.oneuibook.siren.next.browse.BrowseModel(
            com.oneuibook.siren.next.spotify.SpotifyBrowse(api, java.io.File(cacheDir, "browse")), prefs, { auth.loggedIn }, io, auth,
            // (2.0.0 item 9, F3: one liked list for the ✓ and Pregen, read on its own thread, paced)
            likedFile = java.io.File(com.oneuibook.siren.next.pregen.Pregen.dir(this), com.oneuibook.siren.next.pregen.Pregen.LIST_FILE),
            likedIo = Executors.newSingleThreadExecutor { Thread(it, "siren-liked").apply { isDaemon = true } },
            editsFile = java.io.File(filesDir, "spotify_edits.json"),
        )
        browse.local = library
        // (this phone's own web player tells of a new song every few minutes with the screen off: no page is started for that)
        names = com.oneuibook.siren.next.spotify.SongNames(store, browse.spotify, prefs, { io.execute(it) }) {
            onScreen && (!spotify.inAppActive || soloist?.chosen == true)
        }
        names.speaks()
        if (!ci) { browse.links = sameSong.links; browse.elsewhere = sameSong }
        com.oneuibook.siren.next.browse.SearchMerge.first = { has -> com.oneuibook.siren.next.playback.PlayOrder.from(has, prefs, sameSong.usable()) }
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
        if (!ci) browse.preview = com.oneuibook.siren.next.preview.PhonePreviews.feed(this, io, ::ownSwitch)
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
                if (appleId != null || com.oneuibook.siren.next.art.MotionStore.byName(uri)) { if (cover) motion.followPage(key, find); notes.follow(key, find) }
            }
        }
        val ttmlMisses = com.oneuibook.siren.next.lyrics.Misses(java.io.File(cacheDir, "lyrics_ttml_miss.json"), com.oneuibook.siren.next.lyrics.AppleTtml.MISS_TTL_MS)
        // (2.0.0 b68 L1: an ISRC not at hand from Deezer's public search, kept per song in files/)
        val isrcFind = com.oneuibook.siren.next.lyrics.IsrcFind(LyricsHttp.URL, java.io.File(filesDir, com.oneuibook.siren.next.lyrics.IsrcFind.FILE))
        val pick = SyncPick.default(LyricsHttp.URL, isrcOf, ttmlMisses, isrcFind,
            ytmLyrics = { v -> com.oneuibook.siren.next.ytm.Ytm.catalog.lyrics(v) })
        val fill = Fill.default(LyricsHttp.URL, java.io.File(cacheDir, "lyrics_miss.json"), com.oneuibook.siren.next.ytm.YtmStream::details)
        // (old L1-B4: another version's lyrics when nothing had any; `lyr_loose`, on by default, no settings row in 0.20.0)
        val loose = com.oneuibook.siren.next.lyrics.Loose(pick.providers,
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
        // (the .lrc beside a song on the user's own music server, or that came with one from their other device, comes before every provider)
        fun fileWords(q: com.oneuibook.siren.next.lyrics.LyricsQuery, wantKo: Boolean) = q.key.takeIf { it.startsWith("local:") }?.let {
            val words = if (it.startsWith("local:net.")) runCatching { net.words(it.removePrefix("local:net.")) }.getOrNull() else keptSongs.words(it)
            com.oneuibook.siren.next.lyrics.FileWords.of(words, getString(R.string.net_lyrics), q.durationMs, wantKo)
        }
        fun wantKo() = korean && browse.lyrics.koTrans()
        fun syncIds() = browse.lyrics.asked(sync = true)
        // (what is laid on the synced lyrics found, or found without any)
        fun laid(q: com.oneuibook.siren.next.lyrics.LyricsQuery, key: String, synced: com.oneuibook.siren.next.lyrics.Lyrics?): com.oneuibook.siren.next.lyrics.Lyrics? {
            // (2.0.0 b68 Q1: the synced lyrics show at once, the translation is laid on when it comes)
            synced?.let { lyrics.early(key, it) }
            // (Q3: a song skipped past goes no further than what it has)
            if (lyrics.stopped(key)) return synced
            val quick = synced?.let { quickMachine(it, key) }
            return fill.run(q, synced, wantKo(), key, browse.lyrics.asked(sync = false), loose = { lq -> loose.find(lq, wantKo(), syncIds()) }, stop = { lyrics.stopped(key) })
                ?.let { com.oneuibook.siren.next.lyrics.LyricsText.fitEnds(it, q.durationMs) }
                ?.let { r ->
                    if (lyrics.stopped(key)) return@let r
                    // (the quick lines are kept by the engine's memory: waited for, so they are not asked twice)
                    quick?.let { f -> runCatching { f.get(com.oneuibook.siren.next.lyrics.MachineTranslate.GWEB_LIMIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS) } }
                    machineTranslate(r) ?: r
                }
        }
        lyrics = LyricsStore(java.io.File(cacheDir, com.oneuibook.siren.next.settings.LYRICS_DIR), Executors.newSingleThreadExecutor(), { q, key ->
            if (ci) return@LyricsStore com.oneuibook.siren.next.ci.CiSpotify.lyrics()
            com.oneuibook.siren.next.lyrics.LyricsTrail.begin(key)
            laid(q, key, com.oneuibook.siren.next.lyrics.FileWords.first(fileWords(q, wantKo())) { pick.find(q, wantKo(), syncIds(), key) })
        }, pinned = { id -> pins.shown(id.value) }, forget = { fill.forget(it); ttmlMisses.forget(it); isrcFind.forget(it) }, pinnedTrack = { t -> lyricsLink.shown(t) },
            // (2.0.0 b68 Q3: the songs ahead on a thread of their own, so the playing song's lookup comes first)
            aheadIo = Executors.newSingleThreadExecutor(),
            heard = { key -> com.oneuibook.siren.next.lyrics.SourcesHeard.of(pick.reach(key), fill.reach(key)) },
            lay = { q, key, l -> com.oneuibook.siren.next.lyrics.LyricsTrail.begin(key); laid(q, key, l) },
            // (user 12-24 "싱크가사 최우선이 애플이어야 하는데": a song kept with another's lyrics asks Apple alone again)
            first = pick.first({ if (ci) emptyList() else syncIds() }, ::wantKo, own = { q -> fileWords(q, wantKo()) != null }, lay = ::laid))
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
        val madePron = com.oneuibook.siren.next.lyrics.MadePron(lyrics, Executors.newSingleThreadExecutor(), com.oneuibook.siren.next.lyrics.TransMemory::open) {
            korean && !ci && android.os.Build.FINGERPRINT != "robolectric" && browse.lyrics.online()
        }
        lyrics.onFound = { t, r ->
            madePron.add(t, r)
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
            },
            kept = { t -> lyrics.kept(t.id) })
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
                names.follow(s)
                if (t != null && t.id != tempoFor) {
                    tempoFor = t.id
                    tempo.request(t) { bpm -> main.post { store.update { st -> if (st.track?.id == t.id && st.bpm != bpm) st.copy(bpm = bpm) else st } } }
                }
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
                // (and so is the Spotify list a stand-in of 폴백 모드 plays for)
                play.follow()
                // (an on-device or YouTube Music song's queue is its player's own)
                if (!mixed.isActive && src != com.oneuibook.siren.next.state.Source.LOCAL && src != com.oneuibook.siren.next.state.Source.YTM) upNext.follow(s)
                // listening recap and scrobbling count a song once per start (browse thread, N10)
                com.oneuibook.siren.next.browse.RecapStore.onState(this@SirenApp, s.track, s.playback.playing)
                browse.scrobbler.onState(s.track, s.playback.playing)
                // (0.0.15 home-recent R1/R2: the place and the songs played go to the front of home's rows)
                browse.onState(s)
            }
        }
        // (2.5.2 B-3) the lyric line on the lock screen (standard session metadata), when Settings > Lyrics turns it on
        lockLyrics = com.oneuibook.siren.next.playback.LockLyrics(prefs, { store.value }, { id -> lyrics.lyrics.value[id] },
            { id -> lyricOffsets.shiftOf(id) }, SystemClock::elapsedRealtime, { ms, f -> main.postDelayed(f, ms) }, { sessionPlayer.changed() }, { car.lyricLine() })
        sessionPlayer.lyricLine = { lockLyrics.line }
        scope.launch { store.state.collect { lockLyrics.follow() } }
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
            com.oneuibook.siren.next.widget.TimedLyrics({ id -> lyricOffsets.startOf(id) }) { s, raw, start ->
                com.oneuibook.siren.next.lyrics.LyricsBorrow.forTrack(raw, s.track?.title, s.track?.durationMs ?: 0L, start, null, s.bpm ?: 0f) ?: raw
            }) { id -> lyricOffsets.shiftOf(id) }
        // the car: the song last played here, and its lists as the phone's pages change
        scope.launch { store.state.collect { car.follow() } }
        scope.launch { androidx.compose.runtime.snapshotFlow { browse.mode }.collect { car.follow() } }
        scope.launch { browse.checks.collect { car.buttons() } }
        scope.launch { link.peers.collect { nameRemote(store.value) } }
        // the watch's Now Bar, on a phone whose watch has Siren (docs/WATCH_PLAN.md 8)
        dormant.whenAwake { com.oneuibook.siren.next.watch.Watch.follow(this) }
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
         * the most: it plays on without this app. One only found playing elsewhere holds nothing, unless the session shows
         * it ([remoteCard]: the user controls it from there), the same hour.
         */
        override fun held() = (store.value.playback.playing && elsewhere() && (spotify.sentAway || link.remote.on || remoteCard.live) && SystemClock.elapsedRealtime() - leftAt < FOLLOW_MS) ||
            // (a car connected: the drive is a use of the app, playing or not)
            car.on || link.busy || com.oneuibook.siren.next.link.StayOn.up || soloist?.busy == true || com.oneuibook.siren.next.watch.Watch.busy || com.oneuibook.siren.next.selftest.SelfTest.running || com.oneuibook.siren.next.pregen.Pregen.running ||
            // (a music server just added or scanned again by hand: read to its end)
            net.scanningForUser || net.keep.busy ||
            // (paused by a call: the song goes on after it)
            (store.value.track != null && getSystemService(android.media.AudioManager::class.java)?.mode.let { it != null && it != android.media.AudioManager.MODE_NORMAL })
        override fun rest() {
            gate(store.value)
            link.rest()
            soloist?.sleep()
            SpotifyWebDevice.stop()
            com.oneuibook.siren.next.spotify.SpotifyOpen.rest()
        }
        override fun rise() { gate(store.value); link.wake() }
    }

    /** Spotify's lossless player on this phone, where the build holds what it takes and Android lets it run. */
    private fun losslessOf(prefs: android.content.SharedPreferences): com.oneuibook.siren.next.spotify.soloist.PhoneLossless? {
        val runtime = com.oneuibook.siren.next.spotify.soloist.LinuxRuntime(this)
        if (runtime.unusable != null) return null
        return com.oneuibook.siren.next.spotify.soloist.PhoneLossless(prefs,
            com.oneuibook.siren.next.spotify.soloist.PhoneSoloist(this, { SpotifyWebDevice.nameOf(this) }, runtime),
            com.oneuibook.siren.next.spotify.soloist.PhoneWeb(this),
            devices = { com.oneuibook.siren.next.spotify.SpotifyMapping.devices(api.call("GET", "/me/player/devices")) },
            signedIn = { auth.loggedIn },
            later = { ms, f -> main.postDelayed(f, ms) },
            clock = SystemClock::elapsedRealtime,
            // (headphones that are out: the app's own ear below hears it for both of Spotify's players)
            focus = { changed -> com.oneuibook.siren.next.local.LocalFocus(this, changed, {}) },
            wifi = com.oneuibook.siren.next.local.LocalVoice.Wifi(this)::keep)
    }

    /** Spotify's player here went away with its song, or has none: the song shown goes on from where the bar stands. */
    private fun spotifyGoesOn() {
        val s = store.value
        val id = s.track?.id?.takeIf { it.source == com.oneuibook.siren.next.state.Source.SPOTIFY }?.local ?: return
        val uri = "spotify:track:$id"
        val at = s.playback.positionAt(SystemClock.elapsedRealtime())
        val place = s.context.uri?.takeIf { it.startsWith("spotify:playlist:") || it.startsWith("spotify:album:") }
        if (place != null) spotify.playContext(place, uri, listOf(uri), 0, at, here = true) else spotify.playUris(listOf(uri), 0, at, here = true)
    }

    /** Whether the app shows [s] itself, by its media session. */
    fun holdsSession(s: PlayerState): Boolean = !noSession && shows(s)

    /** Whether [s]'s song is the session's to show ([com.oneuibook.siren.next.playback.SessionGate]). */
    fun shows(s: PlayerState): Boolean = com.oneuibook.siren.next.playback.SessionGate.wanted(s, false, sentAway(), ::remoteCard.isInitialized && remoteCard.live)
    private fun sentAway() = ::spotify.isInitialized && spotify.sentAway

    /** [gate] is asking [remoteCard] itself: its answer is used right there. */
    private var gating = false
    /** The gate once more with no new state: a found remote's time is over, the switch, or a car came or went. */
    internal fun sessionAgain() = gate(store.value)

    /** [phone]: the system, or a test's. */
    internal fun nameRemotes(phone: com.oneuibook.siren.next.output.RemoteRoute.Phone) {
        remoteRoute = com.oneuibook.siren.next.output.RemoteRoute(phone, SystemClock::elapsedRealtime, { ms, r -> main.postDelayed(r, ms) }, { main.removeCallbacks(it) },
            pick = { outputs.pick(it) }, changed = { sessionPlayer.changed() }, byItself = { link.remote.byItself }).also { it.app(onScreen) }
    }

    /** The other device whose song the session shows, and those a pick in the phone's own list of outputs can go to. */
    private fun nameRemote(s: PlayerState) {
        val r = remoteRoute ?: return
        if (!::link.isInitialized || !::routes.isInitialized) return
        val spot = if (dormant.awake && shows(s)) com.oneuibook.siren.next.output.RemoteRoute.spot(s.output, link.peers.value) else null
        // (a system that will not have it takes the card's name only, never the card)
        runCatching { r.follow(spot, if (spot == null) emptyList() else outputs.spots()) }
            .onFailure { com.oneuibook.siren.next.playback.EventLogs.mediaKeys.add("route: " + it.javaClass.simpleName) }
    }

    /**
     * A song there: a session (notification, lock screen), whatever plays it, another device too while it is live (user
     * 12-25, [com.oneuibook.siren.next.playback.SessionGate]). The player it shows comes first: a service that somebody
     * else is still bound to (a watch, a widget app) lives on after [stopService], and must have let the song go by then
     * (the user's second card, 12-25).
     */
    private fun gate(s: PlayerState) {
        if (::remoteCard.isInitialized) {
            val own = com.oneuibook.siren.next.playback.SessionGate.wanted(s, false, sentAway())
            gating = true
            // (in the car a song that plays elsewhere is not shown, docs/ANDROID_AUTO_PLAN.md 5.1)
            remoteCard.follow(s, barred = own || !dormant.awake || car.on || (::link.isInitialized && link.remote.lost), told = ::link.isInitialized && link.remote.on)
            gating = false
        }
        nameRemote(s)
        if (::sessionPlayer.isInitialized) sessionPlayer.changed()
        val here = dormant.awake && holdsSession(s)
        if (here && controller == null) {
            controller = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        } else if (!here && controller != null) {
            controller?.let { MediaController.releaseFuture(it) }
            controller = null
            stopService(Intent(this, PlaybackService::class.java))
        }
        // No audio focus of the app's own (b30 "재생 안되고", proven on the emulator 12-05: the app took focus as the
        // state turned playing, the WebView's Chromium then asked for it for the SDK's sound, the app heard "lost" and
        // paused, every time). The in-app device's sound is the WebView's, and Chromium holds focus for it: another
        // player or a call pauses it, a prompt ducks it, and the SDK reports the pause. Old 0.20.0 asked for none on a
        // play either (SpotifyWeb.Bridge.onState only when the state was not already playing).
    }

    /**
     * Shared playlists and the app's likes ([com.oneuibook.siren.next.playlist.SharedLikes], as on the PC), and Siren 링크.
     * What waited an hour goes now (old SpotifySync.onAppEvent at app start).
     */
    private fun wireShared(prefs: android.content.SharedPreferences, ci: Boolean) {
        val shared = com.oneuibook.siren.next.playlist.SharedLikes(this, prefs, { api.browseWaitMs() },
            spotify = { !ci && auth.loggedIn }, ytm = { !ci && com.oneuibook.siren.next.ytm.YtmAuth.signedIn }, say = { say(it) })
        playlists = shared.playlists
        sync = shared.sync
        ytmLikes = shared.ytmLikes
        // (Siren 링크: the user's other Sirens on the same Wi-Fi; off until Settings > 내 Siren 기기)
        link = com.oneuibook.siren.next.link.Link(this)
        link.install()
        com.oneuibook.siren.next.watch.Watch.start(this)
        if (!ci) dormant.whenAwake { shared.start() }
        // back online (roadmap P2): what stopped for no network or a server error goes again now, not at the next start
        if (!ci) dormant.whenAwake { runCatching {
            getSystemService(android.net.ConnectivityManager::class.java)?.registerDefaultNetworkCallback(
                object : android.net.ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: android.net.Network) {
                        main.post { if (dormant.awake) { shared.onNetworkBack(); lyrics.onNetworkBack(store.value); com.oneuibook.siren.next.spotify.SpotifyOpen.networkBack() } }
                    }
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

    /** Reads the ReplayGain tags of the song at [uri] on [on]: a file's, or a music server's (its head and tail over the network, plan 5.1). */
    private fun gainTags(uri: String, on: java.util.concurrent.Executor, done: (() -> Unit)?) {
        val n = uri.takeIf { it.startsWith("net:") }?.removePrefix("net:")
        if (n != null) com.oneuibook.siren.next.local.ReplayGain.loadNet(uri, net.size(n), { from, len -> net.part(n, from, len) }, on, { f -> main.post(f) }, done)
        else com.oneuibook.siren.next.local.ReplayGain.load(this, uri, on, { f -> main.post(f) }, done)
    }

    /** A sound setting changed, or 유선 무손실 begins or ends: what plays hears it at once. Main thread. */
    internal fun soundAgain() { local.soundChanged(); local.queueChanged(); pipe.soundChanged() }

    /**
     * A settings backup was read in: what holds a setting since the app started reads it again (the pages do as the activity
     * is made anew, which follows). The rest reads its settings each time. Main thread.
     */
    fun settingsRestored() {
        com.oneuibook.siren.next.settings.Looks.load(browse.prefs)
        com.oneuibook.siren.next.settings.CanvasLook.load(browse.prefs)
        com.oneuibook.siren.next.settings.Fonts.load(browse.prefs, java.io.File(filesDir, "fonts"))
        browse.settingsAgain()
        videos.again()
        com.oneuibook.siren.next.output.WiredLossless.again()
        lyricOffsets.again(listOfNotNull(store.value.track?.id) + store.value.upNext.take(1).map { it.id })
        if (BuildConfig.TEST_APP) SpotifyWebDevice.setRest(browse.prefs.getBoolean(SpotifyWebDevice.PREF_REST, false))
        // (the sound's own, the up-next list's, and albums in several discs as one)
        soundAgain()
        library.reload()
        lockLyrics.follow()
        // (the lyrics in the file are on the disk now: they are read from there)
        lyrics.reset(store.value, clearDisk = false)
        browse.refresh++
    }

    /** Another of the user's devices changed how this one looks (Siren 링크): it shows at once. Main thread. */
    fun looksCame(keys: Set<String>) {
        browse.looksCame(keys)
        if (com.oneuibook.siren.next.playback.SongVideos.PREF_ON in keys) videos.again()
    }

    /** The song files the user's other devices sent here. */
    internal val keptSongs by lazy { com.oneuibook.siren.next.local.KeptSongs(this, library) }

    /** The same song on another source ([com.oneuibook.siren.next.playback.SameSong]). */
    internal val sameSong by lazy { com.oneuibook.siren.next.playback.SameSong(this, com.oneuibook.siren.next.ci.Ci.on) }

    /**
     * The app's queue as it was when the app last closed (user "이어가"), back without playing: not over something already
     * playing, and forgotten when its playlist or its song is gone.
     */
    private fun restoreMixed(prefs: android.content.SharedPreferences) {
        val k = com.oneuibook.siren.next.playlist.MixedQueue.PREF_SAVED
        val saved = prefs.getString(k, null) ?: return
        val of = com.oneuibook.siren.next.core.ffi.sharedSavedPlaylist(saved.wire())
        val s = store.value
        if (s.playback.playing || mixed.isActive) return
        val pl = of?.let { browse.playlists?.get(it) }
        if ((of != null && pl == null) || !mixed.restore(saved, pl)) prefs.edit().remove(k).apply()
    }

    /**
     * The store Apple's albums are looked for in first: the Spotify account's country as last read, else the phone's.
     * One place for the app and the self test (2.8.2: the self test read it another way and could find a cover in a
     * store the app did not ask).
     */
    fun appleCountry(): String = runCatching { browse.spotify.saved("/me")?.optString("country") }.getOrNull()?.takeIf { it.length == 2 }
        ?: java.util.Locale.getDefault().country

    /** A row of 이어서 재생 tapped (Siren 링크: a remote's row plays on the device it is the remote of). */
    fun playFromQueue(i: Int) { if (!::link.isInitialized) play.playFromQueue(i) else if (!queueToSiren(i)) link.jump(i) }

    /**
     * The row is a song of another source in the app's own queue, whose Spotify songs play on another Siren's own player (this
     * device follows it by Spotify Connect, which passes such a song over): that Siren takes the whole queue over the link, from
     * that song, and this device is its remote ([com.oneuibook.siren.next.link.Link.joinOwner]). False: the row plays as ever.
     */
    private fun queueToSiren(row: Int): Boolean {
        if (link.remote.on || !mixed.isActive || link.ownerThere() == null) return false
        val songs = mixed.fullQueue()
        val at = mixed.index + 1 + row
        if (songs.getOrNull(at)?.source.let { it == null || it == com.oneuibook.siren.next.playlist.UnifiedPlaylists.SRC_SPOTIFY }) return false
        val from = store.value.context
        if (!link.joinOwner()) return false
        mixed.play(songs, from, at, false)
        return true
    }

    /** The rows of 이어서 재생 that are the app's own queue's (0: another player's list), and what the user does to them. */
    fun queueLeft(): Int = if (::link.isInitialized && link.remote.on) 0 else mixed.left
    fun queueRemove(i: Int, t: com.oneuibook.siren.next.state.Track) = mixed.remove(i, t.id)
    fun queueMove(i: Int, t: com.oneuibook.siren.next.state.Track, to: Int) = mixed.move(i, t.id, to)

    /** What plays, as a shared playlist's songs: the whole of the app's own queue, else the playing song and those after it. */
    fun queueEntries(): List<com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry> {
        if (queueLeft() > 0) return mixed.fullQueue()
        val s = store.value
        return (listOfNotNull(s.track) + s.upNext).mapNotNull { com.oneuibook.siren.next.playlist.AppLike.entryOf(this, it) }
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
