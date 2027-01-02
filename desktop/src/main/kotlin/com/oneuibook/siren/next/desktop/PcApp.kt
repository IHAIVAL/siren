package com.oneuibook.siren.next.desktop

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.AppleWeb
import com.oneuibook.siren.next.browse.ArtistArt
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.SearchMerge
import com.oneuibook.siren.next.desktop.app.Ahead
import com.oneuibook.siren.next.desktop.app.Dpapi
import com.oneuibook.siren.next.desktop.app.Exclusive
import com.oneuibook.siren.next.desktop.app.FileWindows
import com.oneuibook.siren.next.desktop.app.Following
import com.oneuibook.siren.next.desktop.app.KeptSongs
import com.oneuibook.siren.next.desktop.app.LabelTry
import com.oneuibook.siren.next.desktop.app.Loudness
import com.oneuibook.siren.next.desktop.app.Opened
import com.oneuibook.siren.next.desktop.app.OwnFiles
import com.oneuibook.siren.next.desktop.app.PcOutputs
import com.oneuibook.siren.next.desktop.app.PcPreviews
import com.oneuibook.siren.next.desktop.app.PcSpotifyAccount
import com.oneuibook.siren.next.desktop.app.PcYtmAccount
import com.oneuibook.siren.next.desktop.app.SoundPlaces
import com.oneuibook.siren.next.desktop.app.hearsOutputs
import com.oneuibook.siren.next.desktop.app.hearsSpotify
import com.oneuibook.siren.next.desktop.app.hostOfPlays
import com.oneuibook.siren.next.desktop.app.lookAtNetwork
import com.oneuibook.siren.next.desktop.app.makeArt
import com.oneuibook.siren.next.desktop.app.makeLocal
import com.oneuibook.siren.next.desktop.app.makeLyrics
import com.oneuibook.siren.next.desktop.app.makeServers
import com.oneuibook.siren.next.desktop.app.makeUpNext
import com.oneuibook.siren.next.desktop.app.marker
import com.oneuibook.siren.next.desktop.app.restoreMixed
import com.oneuibook.siren.next.desktop.app.takeOver
import com.oneuibook.siren.next.desktop.app.wordsOf
import com.oneuibook.siren.next.desktop.design.Beat
import com.oneuibook.siren.next.desktop.ffi.pickFolder
import com.oneuibook.siren.next.desktop.ffi.savingBattery
import com.oneuibook.siren.next.desktop.ffi.stayAwake
import com.oneuibook.siren.next.desktop.share.FilmEngine
import com.oneuibook.siren.next.desktop.share.ShareOut
import com.oneuibook.siren.next.desktop.share.WindowsFilms
import com.oneuibook.siren.next.desktop.ffi.windowSight
import com.oneuibook.siren.next.desktop.ffi.windowsColour
import com.oneuibook.siren.next.desktop.ffi.WebPlayerInterface
import com.oneuibook.siren.next.desktop.link.LinkNet
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.desktop.link.WindowsNames
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.desktop.meter.StartTimes
import com.oneuibook.siren.next.desktop.screens.settings.LosslessHint
import com.oneuibook.siren.next.desktop.screens.settings.News
import com.oneuibook.siren.next.desktop.screens.tour.AppTour
import com.oneuibook.siren.next.desktop.shell.CardFace
import com.oneuibook.siren.next.desktop.shell.ShellState
import com.oneuibook.siren.next.keep.ArtistSoon
import com.oneuibook.siren.next.keep.SoonDevice
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.link.LinkShare
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.lyrics.LyricOffsets
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsPins
import com.oneuibook.siren.next.lyrics.VideoOcr
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playback.SameSong
import com.oneuibook.siren.next.playback.SleepTimer
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.playlist.SharedLikes
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.preview.PreviewFeed
import com.oneuibook.siren.next.settings.AccentFit
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.SongNames
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.SpotifyMapping
import com.oneuibook.siren.next.spotify.SpotifyOpen
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.spotify.soloist.OneSpotifyDevice
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble
import com.oneuibook.siren.next.spotify.soloist.SoloistView
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.OutputLabel
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmItx
import com.oneuibook.siren.next.ytm.YtmRadio
import com.oneuibook.siren.next.ytm.quality
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Siren on the PC behind the shared screens: what the phone's SirenApp.onCreate makes, with this PC's own files, players
 * and folders. [dir]: where it keeps its data. Made on the window's thread, before the window. [http]: how Spotify is reached, [scrobbles]: Last.fm and ListenBrainz.
 * What plays, and what comes next, is the phone's own too (LocalPlayback, SpotifyPlayback and PlayRouter over the core).
 * [names]: who finds the user's other Sirens on the network, [places]: who knows this PC's sound outputs.
 */
class PcApp(val dir: File, http: Http = UrlHttp, val home: PcPlace = PcPlace.of(dir),
            soloistFiles: SoloistFiles = SoloistFiles(File(dir, "soloist")), val settings: PcSettings = PcSettings(File(dir, "settings")), scrobbles: Http = UrlHttp,
            names: LinkNet = LinkNet(::WindowsNames), val out: SongOut = SongOut(), places: SoundPlaces = SoundPlaces.Windows) : SirenApp(File(dir, "app")), AutoCloseable {
    private val http = Http { method, url, headers, body -> http.request(method, url, headers, body).also { Meter.start.mark("Spotify answered") } }
    val prefs: SharedPreferences = getSharedPreferences("siren", Context.MODE_PRIVATE)
    val language = PcLanguage(prefs)
    internal val shell = ShellState(prefs)
    internal val hint = LosslessHint(prefs)
    val trail by lazy { PcTrail(browse) }
    val desk = PcDesk()
    val shortcuts by lazy { PcKeys(this) }
    /** How large everything in the window is. */
    val zoom = Zoom(settings) { say(getString(R.string.pc_zoom_now, it)) }
    val wheels = Wheels()
    /** What the window is painted with, for its title bar ([Main]); null: not known yet. */
    var painted by mutableStateOf<Look?>(null)
    /** Windows' accent colour, 0xRRGGBB; null: none is known. */
    private var windowsColour by mutableStateOf<Int?>(null)
    /** How Windows is asked for it; a test has its own. */
    internal var askColour: () -> Int? = { runCatching { windowsColour()?.toInt() }.getOrNull() }
    /** What the wave and the rainbow move by. */
    internal val beat = Beat()
    /** What this PC can sound on, and the one the user picked for Siren. */
    internal val outputs = PcOutputs(settings, places, one("siren-outputs")) { main.post(it) }
    val voices = PcVoices(out)
    internal val previews = PcPreviews(this)
    val folders: PcLibrary
    private val shared: SharedLikes
    val api: SpotifyApi
    /** Spotify's players in this app (its web player, and Soloist when the user has it: 설정 > 소리), the one device they are together, and what is made of it and of the account's other devices. */
    val spotify: SpotifyPc
    val soloist: PcSoloist
    val device: OneSpotifyDevice
    val connect: SpotifyPlayback
    /** What Spotify's songs are called, whoever plays them. */
    val songNames: SongNames
    /** The Spotify account. */
    val account = PcSpotifyAccount(this)
    val ytm: PcYtm
    /** The browser engine; a test has one made up. */
    internal var browser: () -> WebPlayerInterface? = { spotify.web }
    /** Spotify's own web pages, read unseen ([SpotifyOpen]). */
    val spotifyOpen = PcSpotifyOpen(prefs) { browser() }
    /** Google's results and the browser for a song's lyrics. */
    val lyricsWeb = PcLyricsWeb.of(this, one("siren-lyrics-link")).also { it.install() }
    /** The YouTube Music account. */
    val google: PcYtmAccount
    internal val ytmRadio by lazy { YtmRadio(Ytm.catalog) }
    val sleep: SleepTimer get() = play.sleep
    internal val sameSong by lazy { SameSong(this, quiet = false) }
    val keys: MediaKeys
    val tray: PcTray
    val update = PcUpdate(home, one("siren-update"))
    /** Its own files, its place on this PC, and what is newer. */
    val own = OwnFiles(this)
    /** The files opened with Siren in Explorer. */
    val opened = Opened(this)
    /** Files that did not open, and when: passed over for a while. */
    internal val broken = ConcurrentHashMap<String, Long>()
    /** The user's other Sirens on the same Wi-Fi (Siren 링크), and what is kept the same on them. */
    val link: Link
    override val giving get() = link
    /** The song files they sent here. */
    internal val kept = KeptSongs(this)
    val share: LinkShare
    /** The lyrics the user linked to a song, here or on another of their Sirens. */
    internal val lyricPins = LyricsPins(File(filesDir, "lyrics_pin"))
    val loud = Loudness(prefs, object : Loudness.Other {
        override val plays get() = store.value.output.remote
        // (another Siren's own, where that one says it, as on the phone)
        private val siren get() = store.value.output.kind == OutputDevice.Kind.SIREN
        override val volume get() = if (siren) link.remote.volume else connect.remoteVolume
        override fun set(percent: Int, done: Boolean) = if (siren) link.remote.setVolume(percent) else connect.setRemoteVolume(percent, done)
    // (a file's samples are multiplied by it, and half as loud to the ear is about a quarter of them; Spotify's player has its own way)
    }, here = { voices.level = it * it; local.soundChanged() }, page = { device.setLevel(it) })
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** The switch of 독점 출력, and the way the user's own songs go out now. */
    internal val exclusive = Exclusive(settings, out, scope) { local.soundChanged(); local.queueChanged() }
    internal val clipRest = ClipRest(scope)
    internal val following = Following(this, scope)
    /** False while the window is minimized or in the tray. */
    var visible: Boolean by following::visible
    /** The liked songs made ready while nobody uses the PC. */
    internal val ahead = Ahead(this, scope)
    private var lookedAt = Long.MIN_VALUE / 2

    init {
        BuildConfig.VERSION_NAME = VERSION
        SecureVault.seal = Dpapi
        YtmAuth.init(prefs)
        // (nothing here is pulled down to be asked for sooner: YouTube Music's pages are read each time they are opened)
        com.oneuibook.siren.next.ytm.YtmAges.againMs = 0L
        YtmItx.init(this)
        YtmFallback.onStopped = { say(getString(R.string.fallback_signed_out)) }
        takeOver(PcVault(File(dir, "vault")), settings, prefs)
        Looks.totalAtFirst = true
        Ground.atFirst = Ground.PICTURE
        Looks.load(prefs)
        CanvasLook.load(prefs)
        CardFace.load(prefs)
        Fonts.load(prefs, File(dir, "fonts"))
        lookAtColour()
        Meter.start.mark("settings")
        store = PlayerStore()
        folders = PcLibrary(File(dir, "music"), prefs) { getString(R.string.unknown_artist) }
        library = folders
        makeServers()
        lyricOffsets = LyricOffsets(prefs)
        auth = SpotifyAuth(prefs, http)
        api = SpotifyApi(auth, prefs, http)
        makeArt()
        browse = BrowseModel(SpotifyBrowse(api, File(cacheDir, "browse")), prefs, { auth.loggedIn }, io, auth,
            likedFile = File(filesDir, LIKED), likedIo = one("siren-liked"), scrobbleHttp = scrobbles, editsFile = File(filesDir, "spotify_edits.json"))
        browse.local = folders
        shared = SharedLikes(this, prefs, { api.browseWaitMs() }, spotify = { auth.loggedIn }, ytm = { YtmAuth.signedIn }, say = ::say)
        playlists = shared.playlists
        sync = shared.sync
        ytmLikes = shared.ytmLikes
        // (no Spotify there yet: the user's own music is what there is to see)
        if (!auth.loggedIn && !prefs.contains("source")) browse.pickSource(Source.LOCAL)
        makeLyrics()
        Meter.start.mark("library")
        spotify = SpotifyPc(io, account.backend)
        SpotifyOpen.init(prefs, spotifyOpen)
        browse.spotify.web = SpotifyOpen
        ytm = PcYtm({ spotify.web }, spotify::note).also { it.comes = { spotify.step != SpotifyPc.Step.NO_ENGINE } }
        // (a test's own web stays)
        google = PcYtmAccount(this, ytm) { spotify.step != SpotifyPc.Step.NO_ENGINE }
        if (Ytm.http === UrlHttp || Ytm.http is com.oneuibook.siren.next.ytm.YtmSession) Ytm.http = google.session
        val later = { ms: Long, f: () -> Unit -> main.postDelayed(f, ms); Unit }
        soloist = PcSoloist(soloistFiles, { SpotifyMapping.devices(api.call("GET", "/me/player/devices")) }, { auth.loggedIn }, later = later,
            lastId = object : SpotifySoloist.Kept {
                override var id: String get() = prefs.getString("pc_soloist_id", "")!!; set(v) { prefs.edit().putString("pc_soloist_id", v).apply() }
            }, old = File(dir, "soloist-probe"))
        soloist.even(prefs.getBoolean(SOLOIST_EVEN, false))
        device = OneSpotifyDevice(spotify, soloist, later)
        Quality.ofSpotify = { device.quality }
        Quality.wayOf = { wordsOf(exclusive.way, it) }
        OutputDevice.alsoHere = { Pc.isHere(it.name, it.type) }
        connect = SpotifyPlayback(store, api, prefs, device, io = { io.execute(it) }, later = { ms, f -> main.postDelayed(f, ms) }, clock = SystemClock::elapsedRealtime)
        songNames = SongNames(store, browse.spotify, prefs, { io.execute(it) }) { !connect.inAppActive || device.hifi }
        songNames.speaks()
        device.listener = hearsSpotify()
        outputs.listener = hearsOutputs()
        connect.onProblem = { p -> main.post { play.problem(p) } }
        local = makeLocal()
        play = PlayRouter(local, connect, hostOfPlays())
        browse.preview = PreviewFeed.of(this, previews)
        loud.tell()
        browse.links = sameSong.links
        browse.elsewhere = sameSong
        SearchMerge.first = { has -> PlayOrder.from(has, prefs, sameSong.usable()) }
        YtmFallback.finder = marker()
        makeUpNext()
        link = Link(this, PcLink(this, names))
        share = LinkShare(this, { link }, { lyricPins })
        val windows = one("siren-keys").asCoroutineDispatcher()
        keys = MediaKeys(this, scope, windows)
        tray = PcTray(this, scope, windows)
        following.start()
        Meter.start.mark("players")
    }

    /** Fills the first page: what this PC has of the user's, and what is kept of the accounts. The players come after it ([startPlayers]). */
    fun begin() {
        Toast.shown = { browse.menu.say(it) }
        // (its queue from last time, not playing; then the app's own that was over it)
        // (the servers' songs as they were last read come first: some may be in that queue)
        net.start { folders.load { main.post { Meter.start.mark("own songs"); local.restore(); restoreMixed(); opened.queueBack.complete(Unit) } }; lookAtNetwork() }
        shared.start()
        sync.onAppEvent()
        browse.sendKept()
    }

    /** What nobody waits for before the first page is there: the output, and Spotify's and YouTube Music's hidden pages. */
    fun startPlayers() {
        out.goTo(outputs.picked?.id)
        outputs.start()
        opened.outputThere.complete(Unit)
        device.begin(prefs.getBoolean(SOLOIST, false))
        share.install()
        link.install()
        scope.launch { link.remote.volumes.collect { loud.again() } }
        thread(name = "siren-start", isDaemon = true) {
            spotify.start(File(dir, "web"))
            main.post(::openSpotify)
            // (as the phone: what the first song would otherwise wait for; and whether YouTube still knows the account, with its name)
            if (YtmAuth.signedIn) {
                google.ask()
                google.wake()
            }
        }
    }

    /** While the window is seen, and Spotify is in use, its web page is there before a list asks it. */
    internal fun openSpotify() = SpotifyOpen.foreground(visible && auth.loggedIn)

    /** Videos can be shown from now on, as far as Windows reads them; they stand still while nobody sees [window]. */
    fun startClips(window: Long) {
        inSight = { windowSight(window).unseen == null }
        clipRest.unseen = {
            val s = windowSight(window)
            clipRest.though = s.though
            s.unseen ?: if (savingBattery()) "Windows saves the battery" else null
        }
        clipRest.awake = ::stayAwake
        MediaClips.engine = WindowsClips
        films = WindowsFilms
        videos = PcVideos.of(this, prefs, WindowsClips::open)
        // (an artist's photo that moves, from Apple's catalog as on the phone)
        ArtistArt.webMotion = { id, cc -> AppleWeb.artistMotion(id, cc) }
        following.again()
    }

    /** From now on Siren also looks up by itself what may be wanted next: a test never does. [scale]: how large the screen is drawn. */
    fun startAhead(scale: Float) {
        SoonDevice.scale = scale
        ArtistSoon.off = false
        VideoOcr.off = false
        ahead.start()
    }

    /** Whether anybody can see the window; any thread. */
    @Volatile internal var inSight: () -> Boolean = { true }

    /** The screen stays on, as while a video is watched, for as long as this runs and the window is in sight (스탠바이 모드). */
    internal suspend fun keepAwake() {
        while (true) {
            withContext(Dispatchers.IO) { if (inSight()) clipRest.awake() }
            delay(ClipRest.EVERY_MS)
        }
    }

    /** What writes films to share; null: none here. */
    internal var films: FilmEngine? = null
    /** Where what is shared goes. */
    internal val shareOut by lazy { ShareOut(File(cacheDir, "share")) }

    /** The first page was there [ms] after the start: counted and kept for the report. [user]: someone sits before it, no check of the build. */
    fun started(ms: Long, user: Boolean = true) {
        val usedBefore = (settings.int(STARTS) ?: 0) > 0
        if (user && AppTour.first(prefs, usedBefore)) shell.tour = AppTour.Step.MUSIC
        if (News.unseen(prefs, usedBefore)) say(getString(R.string.pc_news_there, VERSION))
        settings[STARTS] = "${(settings.int(STARTS) ?: 0) + 1}"
        settings[START_LOG] = StartTimes.log(settings[START_LOG], ms)
    }

    // ---- one computer, whichever of its players has Spotify

    /** Spotify's own app on this computer has the account's playback, though the player here that can bring lossless is ready. */
    private val besideLossless: Boolean get() = !local.owns && device.hifi && device.ready && store.value.output.let { it.remote && !it.elsewhere }

    /** The user picked this PC in the output menu. (Spotify's app on it is this PC too: only a better player takes over from it.) */
    fun toThisPc() { if (link.remote.on) link.giveBack() else if (store.value.output.elsewhere || besideLossless) connect.takeHere() }

    /** A song is about to be started: it goes to the player that can bring lossless, not to Spotify's app beside it. */
    fun startsHere() { if (besideLossless) connect.playNextHere() }

    /** ▶/⏸; what stands still in Spotify's app beside Siren goes on in Siren's own player when that can bring lossless. */
    fun toggle() { if (besideLossless && !store.value.playback.playing && store.value.track != null) connect.takeHere(play = true) else play.toggle() }

    /** Siren in another language at once: the window draws itself anew ([PcLanguage.now]), and what had read its words before reads them again. */
    fun speak(l: String, keepLyrics: Boolean = false) {
        val korean = PcLanguage.korean
        language.pick(l)
        tray.reword()
        // (songs without a name for their artist have the app's word there)
        folders.regroup()
        browse.refresh++
        io.execute { if (songNames.speaks()) { SpotifyOpen.reword(); main.post { browse.refresh++ } } }
        // (translations into Korean are looked for in Korean alone)
        if (korean != PcLanguage.korean && !keepLyrics) lyrics.reset(store.value, clearDisk = true)
    }

    // ---- Soloist (설정 > 소리)

    fun useSoloist(on: Boolean) { prefs.edit().putBoolean(SOLOIST, on).apply(); device.turn(on) }

    /** Spotify evens out how loud its songs are, or not; a song that plays stops for it and goes on. True: it does. */
    fun evenSoloist(on: Boolean): Boolean { prefs.edit().putBoolean(SOLOIST_EVEN, on).apply(); return soloist.even(on) }

    fun eraseSoloist() { prefs.edit().putBoolean(SOLOIST, false).apply(); soloist.erase() }

    /** Its file works 90 days: said once a day while few of them are left. */
    internal fun tellAge(today: LocalDate = LocalDate.now()) {
        if (!soloist.on) return
        val old = soloist.trouble?.kind == SoloistTrouble.Kind.OLD
        val left = soloist.daysLeft?.coerceAtLeast(0) ?: 0
        if (!old && (soloist.daysLeft == null || left >= SoloistView.SOON_DAYS)) return
        if (prefs.getString("pc_soloist_told", "") == "$today") return
        prefs.edit().putString("pc_soloist_told", "$today").apply()
        say(if (old) getString(R.string.sol_say_old) else getString(R.string.sol_say_soon, left.toInt()))
    }

    // ---- the account's other devices

    /** The window is in front of the user: what the account plays elsewhere is asked, now and then, and what waited to be sent goes. */
    fun inFront() {
        lookAtColour()
        val now = SystemClock.elapsedRealtime()
        if (now - lookedAt < LOOK_AGAIN_MS) return
        lookedAt = now
        tellAge()
        // (nothing here says that the network is back, as Android does)
        shared.start()
        shared.onNetworkBack()
        lyrics.onNetworkBack(store.value)
        sync.onAppEvent()
        browse.sendKept()
        if (auth.loggedIn) connect.onForeground()
        io.execute { lookAtNetwork() }
    }

    // ---- Windows' accent colour

    val hasWindowsColour: Boolean get() = windowsColour != null

    /** Read again whenever the window comes to the front: where it was changed is another window. */
    internal fun lookAtColour() { windowsColour = askColour() }

    /** Android's own two for the accent, which the shared look asks for as "dynamic". */
    override fun getColor(id: Int): Int {
        val c = windowsColour ?: return super.getColor(id)
        return when (id) {
            android.R.color.system_accent1_300 -> AccentFit.fit(c or OPAQUE, dark = true)
            android.R.color.system_accent1_600 -> AccentFit.fit(c or OPAQUE, dark = false)
            else -> super.getColor(id)
        }
    }

    internal fun quiet(name: String) = { r: Runnable -> Thread(r, name).apply { isDaemon = true } }
    internal fun one(name: String): ExecutorService = Executors.newSingleThreadExecutor(quiet(name))

    // ---- what the shared screens ask of it

    @Composable override fun output(): OutputLabel {
        val s by store.state.collectAsState()
        val sirens by link.peers.collectAsState()
        val friends by link.friends.collectAsState()
        return if (s.output.elsewhere) Outputs.label(s.output, null, sirens = sirens, friends = friends) else OutputLabel(stringResource(R.string.pc_this), Glyph.DEVICE_PC)
    }

    /** The picture of the device [o], as in the list of devices. */
    fun glyphOf(o: OutputDevice): Glyph = Outputs.label(o, null, sirens = link.peers.value, friends = link.friends.value).glyph

    override fun playFromQueue(i: Int) { if (!queueToSiren(i)) link.jump(i) }
    /** As the phone's SirenApp.queueToSiren: a row of another source in a queue whose Spotify songs play on another Siren's player. */
    private fun queueToSiren(row: Int): Boolean {
        if (link.remote.on || !play.mixed.isActive || link.ownerThere() == null) return false
        val songs = play.mixed.fullQueue()
        val at = play.mixed.index + 1 + row
        if (songs.getOrNull(at)?.source.let { it == null || it == com.oneuibook.siren.next.playlist.UnifiedPlaylists.SRC_SPOTIFY }) return false
        val from = store.value.context
        if (!link.joinOwner()) return false
        play.mixed.play(songs, from, at, false)
        return true
    }
    override fun queueLeft(): Int = if (link.remote.on) 0 else play.mixed.left
    override fun queueRemove(i: Int, t: Track) = play.mixed.remove(i, t.id)
    override fun queueMove(i: Int, t: Track, to: Int) = play.mixed.move(i, t.id, to)
    /** What plays, as a shared playlist's songs (the phone's). */
    fun queueEntries(): List<Entry> = if (queueLeft() > 0) play.mixed.fullQueue() else store.value.let { listOfNotNull(it.track) + it.upNext }.mapNotNull { AppLike.entryOf(this, it) }

    override fun toggleSing() {
        val l = (store.value.track?.let { lyrics.lyrics.value[it.id] } as? LyricsFor.Found)?.lyrics
        store.update { it.withSing(!it.singOn, l?.hasPron == true) }
    }

    override fun shared() { say(getString(R.string.copied)) }

    /** What the user was told last (for [SelfCheck]). */
    @Volatile var said: String? = null
        private set
    /** Told where the user looks already: only kept. */
    internal fun noted(text: String) { said = text }
    fun forgetSaid() { said = null }
    fun say(text: String) = main.post { said = text; Toast.makeText(this, text, Toast.LENGTH_SHORT).show() }

    /** Once on this PC: the window is drawn without the graphics card ([software]), so it is slow whatever Siren does. */
    fun sayIfSoftware(software: Boolean?) {
        if (software != true || prefs.getBoolean(TOLD_SOFTWARE, false)) return
        prefs.edit().putBoolean(TOLD_SOFTWARE, true).apply()
        say(getString(R.string.pc_software))
    }

    // ---- the PC's own

    /** Opens Windows' window for a folder; the one chosen is read from then on. */
    fun addFolder() = thread(name = "siren-pick", isDaemon = true) {
        val f = runCatching { pickFolder(getString(R.string.pc_pick_folder)) }.getOrNull() ?: return@thread
        val l = folders.scan.value.folders
        if (f !in l) folders.useFolders(l + f)
    }

    /** Windows' own windows for opening and saving files; a test has its own. */
    internal var windows: FileWindows = FileWindows.Own

    val label = LabelTry()

    /** How the window takes a finger ([Touch]), for the report. */
    var touch = "not asked"

    /** What Windows said to the colours of the window's title bar, and to F11, for the report. */
    var frame = "not dressed"

    override fun close() {
        ahead.close()
        link.rest()
        clipRest.close()
        scope.cancel()
        keys.close()
        tray.close()
        folders.close()
        SpotifyOpen.rest()
        lyricsWeb.close()
        if (local.owns) local.pauseNow()
        local.saveState(true)
        outputs.close()
        voices.close()
        device.close()
        // (what was set last is on disk before this returns)
        prefs.edit().commit()
    }

    companion object {
        /** Where the liked songs are kept, for the ✓ and for what is made ahead. */
        internal const val LIKED = "liked.json"

        /** The switch of Spotify's Soloist, off until the user sets it. */
        const val SOLOIST = "pc_soloist"
        /** Whether Spotify evens out the loudness of what Soloist plays; off until the user sets it. */
        const val SOLOIST_EVEN = "pc_soloist_even"

        /** How often Siren was opened on this PC, and how long the last times took to the first page. */
        internal const val STARTS = "starts"
        internal const val START_LOG = "start_log"
        private const val TOLD_SOFTWARE = "pc_told_software"

        private const val OPAQUE = 0xFF000000.toInt()
        private const val LOOK_AGAIN_MS = 30_000L

        val dataDir: File get() = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "Siren")
    }
}
