package com.oneuibook.siren.next.desktop

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.AlbumNotes
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.art.MyMotionStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.ContextQueue
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.KeptPics
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.SearchMerge
import com.oneuibook.siren.next.browse.YtmLibraryPages
import com.oneuibook.siren.next.core.ffi.TranslationFile
import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.core.ffi.sharedSavedPlaylist
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.desktop.ffi.SpotifyLabel
import com.oneuibook.siren.next.desktop.ffi.pickFolder
import com.oneuibook.siren.next.desktop.ffi.songQuality
import com.oneuibook.siren.next.desktop.ffi.spotifyLabel
import com.oneuibook.siren.next.desktop.shell.ShellState
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.desktop.meter.StartTimes
import com.oneuibook.siren.next.local.Focus
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.local.ReplayGain
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.lyrics.AppleTtml
import com.oneuibook.siren.next.lyrics.Fill
import com.oneuibook.siren.next.lyrics.IsrcFind
import com.oneuibook.siren.next.lyrics.LyricOffsets
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.lyrics.LyricsQuery
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.lyrics.LyricsText
import com.oneuibook.siren.next.lyrics.LyricsTitle
import com.oneuibook.siren.next.lyrics.LyricsTrail
import com.oneuibook.siren.next.lyrics.MadePron
import com.oneuibook.siren.next.lyrics.Misses
import com.oneuibook.siren.next.lyrics.SyncPick
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playback.SameSong
import com.oneuibook.siren.next.playback.SleepTimer
import com.oneuibook.siren.next.playback.SongStages
import com.oneuibook.siren.next.playback.TrackBpm
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.playlist.MixedQueue
import com.oneuibook.siren.next.playlist.SharedLikes
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.PlayReasons
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.SpotifyMapping
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.spotify.UpNext
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.OutputLabel
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmItx
import com.oneuibook.siren.next.ytm.YtmRadio
import com.oneuibook.siren.next.ytm.YtmStream
import com.oneuibook.siren.next.ytm.quality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.time.LocalDate
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/**
 * Siren on the PC behind the shared screens: what the phone's SirenApp.onCreate makes, with this PC's own files, players
 * and folders. [dir]: where it keeps its data. Made on the window's thread, before the window. [http]: how Spotify is reached.
 * What plays, and what comes next, is the phone's own too (LocalPlayback, SpotifyPlayback and PlayRouter over the core).
 * Not here yet: music servers, lyrics of a song's other versions, Canvas and Apple's moving covers.
 */
class PcApp(val dir: File, http: Http = UrlHttp, val home: PcPlace = PcPlace.of(dir),
            soloistFiles: SoloistFiles = SoloistFiles(File(dir, "soloist")), val settings: PcSettings = PcSettings(File(dir, "settings"))) : SirenApp(File(dir, "app")), AutoCloseable {
    private val http = Http { method, url, headers, body -> http.request(method, url, headers, body).also { Meter.start.mark("Spotify answered") } }
    val prefs: SharedPreferences = getSharedPreferences("siren", Context.MODE_PRIVATE)
    internal val shell = ShellState(prefs)
    val trail by lazy { PcTrail(browse) }
    val desk = PcDesk()
    val shortcuts by lazy { PcKeys(this) }
    /** What the window is painted with, for its title bar ([Main]); null: not known yet. */
    var painted by mutableStateOf<Look?>(null)
    val out = SongOut()
    /** The output picked for the user's own songs ([SongOut.goTo]). */
    var place: String? = settings["output"]?.ifEmpty { null }
        private set
    val voices = PcVoices(out)
    val folders: PcLibrary
    private val shared: SharedLikes
    val api: SpotifyApi
    /** Spotify's players in this app (its web player, and Soloist when the user has it: 설정 > 소리), the one device they are together, and what is made of it and of the account's other devices. */
    val spotify: SpotifyPc
    val soloist: SpotifySoloist
    val device: PcSpotifyDevice
    val connect: SpotifyPlayback
    val ytm: PcYtm
    /** What every request to YouTube Music's lists goes through: is the account still taken there? */
    val ytmSession = PcYtmSession(renew = { ytm.renewed() }, over = { main.post { ytmOver = true; say(getString(R.string.pc_ytm_over)) } })
    /** YouTube no longer takes the sign-in to it: the user has to sign in again. */
    var ytmOver by mutableStateOf(false)
        private set
    private val ytmRadio by lazy { YtmRadio(Ytm.catalog) }
    val sleep: SleepTimer get() = play.sleep
    private val sameSong by lazy { SameSong(this, quiet = false) }
    val keys: MediaKeys
    val tray: PcTray
    val update = PcUpdate(home, one("siren-update"))
    /** Files that did not open, and when: passed over for a while. */
    private val broken = ConcurrentHashMap<String, Long>()
    /** How loud the user has it, 0–1: Siren's own sound, not Windows'. */
    var volume = prefs.getFloat("pc_volume", 1f).coerceIn(0f, 1f)
        set(v) { field = v.coerceIn(0f, 1f); loud() }

    /** How loud what plays now is, 0–1: Siren here, or the account's other device; under 0: that one takes no volume. */
    fun level(): Float = if (store.value.output.remote) connect.remoteVolume.let { if (it < 0) -1f else it / 100f } else volume

    private var moved by mutableIntStateOf(0)
    /** [level] for what shows it: drawn again when it was moved here, by whatever moved it. */
    val loudness: Float get() { moved; return level() }

    /** Makes it [v] loud. [done]: let go of, and kept. */
    fun setLevel(v: Float, done: Boolean) {
        moved++
        if (store.value.output.remote) { connect.setRemoteVolume((v * 100).roundToInt().coerceIn(0, 100), done); return }
        volume = v
        if (done) prefs.edit().putFloat("pc_volume", volume).apply()
    }

    /** The sleep timer's way out, for Spotify's page ([PlayRouter.Host.pageLevel]). */
    private var fade = 1f
    /** False while the window is minimized or in the tray. */
    @Volatile var visible = true
        set(v) {
            if (field == v) return
            field = v
            if (v) { resting?.cancel(); resting = null; ahead(store.value) } else rest()
        }
    private var resting: Job? = null
    /** How long the window is out of sight, or a song plays there, before the pictures are let go: a glance away costs nothing. */
    internal var restAfterMs = 5_000L
    /** Has the covers, mirrors and lyrics made that a state needs; set by [follow]. */
    private var ahead: (PlayerState) -> Unit = {}
    private var lookedAt = Long.MIN_VALUE / 2
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        BuildConfig.VERSION_NAME = VERSION
        SecureVault.seal = Dpapi
        YtmAuth.init(prefs)
        YtmItx.init(this)
        YtmFallback.onStopped = { say(getString(R.string.fallback_signed_out)) }
        takeOver(PcVault(File(dir, "vault")), settings, prefs)
        Looks.load(prefs)
        CanvasLook.load(prefs)
        Meter.start.mark("settings")
        store = PlayerStore()
        folders = PcLibrary(File(dir, "music"), prefs) { getString(R.string.unknown_artist) }
        library = folders
        lyricOffsets = LyricOffsets(prefs)
        auth = SpotifyAuth(prefs, http)
        api = SpotifyApi(auth, prefs, http)
        art()
        browse = BrowseModel(SpotifyBrowse(api, File(cacheDir, "browse")), prefs, { auth.loggedIn }, io, auth,
            likedFile = File(filesDir, "liked.json"), likedIo = one("siren-liked"))
        browse.local = folders
        shared = SharedLikes(this, prefs, { api.browseWaitMs() }, spotify = { auth.loggedIn }, ytm = { YtmAuth.signedIn }, say = ::say)
        playlists = shared.playlists
        sync = shared.sync
        ytmLikes = shared.ytmLikes
        // (no Spotify there yet: the user's own music is what there is to see)
        if (!auth.loggedIn && !prefs.contains("source")) browse.pickSource(Source.LOCAL)
        lyrics()
        Meter.start.mark("library")
        spotify = SpotifyPc(io, account)
        ytm = PcYtm({ spotify.web }, spotify::note)
        // (a test's own web stays)
        if (Ytm.http === UrlHttp || Ytm.http is PcYtmSession) Ytm.http = ytmSession
        val later = { ms: Long, f: () -> Unit -> main.postDelayed(f, ms); Unit }
        soloist = SpotifySoloist(soloistFiles, { SpotifyMapping.devices(api.call("GET", "/me/player/devices")) }, { auth.loggedIn }, later = later,
            lastId = object : SpotifySoloist.Kept {
                override var id: String get() = prefs.getString("pc_soloist_id", "")!!; set(v) { prefs.edit().putString("pc_soloist_id", v).apply() }
            }, old = File(dir, "soloist-probe"))
        device = PcSpotifyDevice(spotify, soloist, later)
        Quality.ofSpotify = { device.quality }
        OutputDevice.alsoHere = { Pc.isHere(it.name, it.type) }
        connect = SpotifyPlayback(store, api, prefs, device, io = { io.execute(it) }, later = { ms, f -> main.postDelayed(f, ms) }, clock = SystemClock::elapsedRealtime)
        device.listener = heard()
        connect.onProblem = { p -> main.post { play.problem(p) } }
        local = files()
        play = PlayRouter(local, connect, host())
        loud()
        browse.links = sameSong.links
        browse.elsewhere = sameSong
        SearchMerge.first = { has -> PlayOrder.from(has, prefs, sameSong.usable()) }
        YtmFallback.finder = ::lookForMark
        upNext()
        val windows = one("siren-keys").asCoroutineDispatcher()
        keys = MediaKeys(this, scope, windows)
        tray = PcTray(this, scope, windows)
        follow()
        Meter.start.mark("players")
    }

    fun goTo(p: String?) {
        place = p
        settings["output"] = p.orEmpty()
        out.goTo(p)
    }

    /** Fills the first page: what this PC has of the user's, and what is kept of the accounts. The players come after it ([startPlayers]). */
    fun begin() {
        com.oneuibook.siren.next.settings.PcSettings.page = { _, page, padding, root -> PcSettingsPage(this, page, padding, root) }
        Toast.shown = { browse.menu.say(it) }
        // (its queue from last time, not playing; then the app's own that was over it)
        folders.load { main.post { Meter.start.mark("own songs"); local.restore(); restoreMixed() } }
        shared.start()
        sync.onAppEvent()
    }

    /** What nobody waits for before the first page is there: the output, and Spotify's and YouTube Music's hidden pages. */
    fun startPlayers() {
        out.goTo(place)
        device.begin(prefs.getBoolean(SOLOIST, false))
        thread(name = "siren-start", isDaemon = true) {
            spotify.start(File(dir, "web"))
            // (as the phone: what the first song would otherwise wait for; and whether YouTube still knows the account, with its name)
            if (YtmAuth.signedIn) {
                askYtmAccount()
                wakeYtm()
            }
        }
    }

    /** The first page was there [ms] after the start: counted and kept for the report. */
    fun started(ms: Long) {
        settings[STARTS] = "${(settings.int(STARTS) ?: 0) + 1}"
        settings[START_LOG] = StartTimes.log(settings[START_LOG], ms)
    }

    /** Whether something newer is out, once a day and without a word when that cannot be told; only for the Siren that lies at its place. */
    fun lookForUpdate(now: Long = System.currentTimeMillis()) {
        if (!home.installed || !prefs.getBoolean(PcUpdate.AUTO, true) || now - prefs.getLong("pc_update_last", 0) in 0 until 24 * 3_600_000L) return
        prefs.edit().putLong("pc_update_last", now).apply()
        update.look(quiet = true)
    }

    // ---- its own files

    /** Which of Siren's own files are not there ([PcPlace.missing]); empty: all are, or it runs from a build. */
    var missing by mutableStateOf(emptyList<String>()); private set

    /** Looks for them, and says once which one is missing: Siren opens without it, and something in it does not work. */
    suspend fun lookForMissing() {
        val lost = withContext(Dispatchers.IO) { home.here?.let(PcPlace::missing).orEmpty() }
        if (lost.isNotEmpty() && lost != missing) say(missingLine(lost))
        missing = lost
    }

    /** Why the last move to its place did not happen, for as long as this Siren runs; null: there was none, or it did. */
    var notPlaced by mutableStateOf<String?>(null); private set
    private var lostThere: String? = null

    /** Started in place of one that could not take over; [lost]: the file that was missing there. (Kept for the settings: words over the window are gone after a moment.) */
    fun fellBack(lost: String?) {
        lostThere = lost?.substringAfterLast('/')
        val why = if (lost != null) getString(R.string.pc_place_missing, lostThere!!) else getString(R.string.pc_fell_back)
        notPlaced = why
        if (missing.isEmpty()) say(why)
    }

    fun missingLine(lost: List<String>): String =
        lost.first().substringAfterLast('/').let { if (lost.size == 1) getString(R.string.pc_missing, it) else getString(R.string.pc_missing_more, it, lost.size - 1) }

    // ---- YouTube Music

    /** Why the part that asks for the account's songs did not get ready, the first time; null: it did, or was not needed yet. */
    @Volatile private var ytmBroke: String? = null

    /** What the first song would otherwise wait for. (InnerTubeX apart and first: [YtmStream.warm] keeps to itself what went wrong with it.) */
    private fun wakeYtm() {
        runCatching { YtmItx.warm() }.onFailure { e -> if (ytmBroke == null) ytmBroke = Pc.words(e) }
        runCatching { YtmStream.warm() }
    }

    /** Sees to it that YouTube takes the account before its songs are asked for ([PcYtmSession.sure]). A worker thread. */
    private fun askYtmAccount() = ytmSession.sure { Ytm.library.account() }

    /** The YouTube Music songs that are on their way, or did not come. */
    val coming = SongComing(SystemClock::elapsedRealtime) { v -> SongWhy.of(YtmStream.lastMiss, YtmStream.known(v) != null, YtmAuth.signedIn, ytmSession.isOver) }

    /** Opens Google's sign-in for YouTube Music. */
    fun ytmSignIn() {
        if (spotify.step == SpotifyPc.Step.NO_ENGINE) { say(getString(R.string.pc_no_webview)); return }
        ytm.signIn(getString(R.string.pc_ytm_sign_in_title)) { what ->
            when {
                what == null -> {}
                what.isNotEmpty() -> say(getString(R.string.pc_ytm_sign_in_failed, what))
                else -> io.execute {
                    main.post { ytmOver = false; if (!browse.unified) browse.pickSource(Source.YTM); browse.refresh++ }
                    runCatching { Ytm.library.account() }
                    wakeYtm()
                }
            }
        }
    }

    fun ytmSignOut() { YtmAuth.signOut(); ytm.forget(); ytmOver = false; YtmLibraryPages.forget() }

    // ---- the user's files and YouTube Music's songs, in the phone's player

    private fun files() = LocalPlayback(store, folders, prefs,
        open = { t ->
            t.ytm?.let { v -> voices.stream({ coming.told(v, it) }) { if (!YtmStream.ready(v)) askYtmAccount(); YtmStream.open(v) } }
                ?: folders.file(t.trackId.value)?.let { f -> voices.file(f.file) { broken[t.trackId.value] = SystemClock.elapsedRealtime() } }
        },
        // (Windows lets every app sound beside the others)
        focus = object : Focus { override fun request() = true; override fun abandon() {} },
        clock = SystemClock::elapsedRealtime,
        quality = { t, done -> io.execute { val q = qualityOf(t); main.post { done(q) } } },
        sound = LocalSound(prefs) { uri, done ->
            // (a file of this PC's is a "net:" song, see PcLibrary)
            folders.file("local:" + uri.replaceFirst(':', '.'))?.let { File(it.file) }
                ?.let { f -> ReplayGain.loadNet(uri, f.length(), { from, len -> part(f, from, len) }, io, { main.post(it) }, done) }
        },
        later = { ms, f -> main.postDelayed(f, ms) }).also { l ->
        l.playable = { t -> t.net == null || folders.file(t.trackId.value) != null && broken[t.trackId.value].let { it == null || SystemClock.elapsedRealtime() - it > BROKEN_MS } }
        // (of a YouTube Music song the window says why, and keeps saying it: [SongNote])
        l.onFailed = { if (store.value.track?.id?.source == Source.YTM) said = getString(R.string.playback_failed) else say(getString(R.string.pc_file_failed)) }
        l.onUnreachable = { say(getString(R.string.pc_file_failed)) }
        l.onStreamHeld = { say(getString(R.string.stream_held)) }
        l.radio = { seed, page, done ->
            io.execute {
                val r = runCatching { if (page != null) ytmRadio.more(page) else ytmRadio.start(seed.ytm!!) }.getOrNull()
                val songs = r?.songs.orEmpty().map { LocalSong.ofYtm(it) }
                main.post { done(songs, r?.continuation) }
            }
        }
        l.onTakeOver = connect::yieldToOther
        // (the song stands where it was and goes on from there when asked)
        voices.onNoOutput = { l.pauseNow(); l.sync(); say(getString(R.string.pc_no_output)) }
    }

    private val markIo = one("siren-marks")
    private val marks: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** A list shows a song Spotify can't play: whether YouTube Music has it, one after the other, a few waiting at most (the phone's). */
    private fun lookForMark(w: YtmFallback.Want) {
        if (!YtmFallback.on(prefs) || marks.size >= 6 || !marks.add(w.uri)) return
        markIo.execute { try { sameSong.onYtm(w) } catch (_: Exception) {} finally { marks.remove(w.uri) } }
    }

    private fun part(f: File, from: Long, len: Int): ByteArray? = runCatching {
        RandomAccessFile(f, "r").use { r -> r.seek(from.coerceAtLeast(0)); ByteArray(minOf(len.toLong(), r.length() - r.filePointer).toInt()).also(r::readFully) }
    }.getOrNull()

    // (a file's samples are multiplied by it, and half as loud to the ear is about a quarter of them; Spotify's player has its own way)
    private fun loud() {
        voices.level = volume * volume
        local.soundChanged()
        device.setLevel(fade * volume)
    }

    /** The app's own queue as it was when the app last closed, back without playing (the phone's SirenApp.restoreMixed). */
    private fun restoreMixed() {
        val saved = prefs.getString(MixedQueue.PREF_SAVED, null) ?: return
        if (store.value.playback.playing || play.mixed.isActive) return
        val of = sharedSavedPlaylist(saved.wire())
        val pl = of?.let(playlists::get)
        if (of != null && pl == null || !play.mixed.restore(saved, pl)) prefs.edit().remove(MixedQueue.PREF_SAVED).apply()
    }

    // ---- what the players' rules ask of this app

    private fun host() = object : PlayRouter.Host {
        override fun io(job: () -> Unit) = this@PcApp.io.execute(job)
        override fun main(job: () -> Unit) { this@PcApp.main.post(job) }
        override fun say(res: Int, title: String?) = this@PcApp.say(if (title == null) getString(res) else getString(res, title)).let {}
        override fun order() = PlayOrder.kept(prefs)
        override fun fallbackOn() = YtmFallback.on(prefs)
        override fun product() = browse.profile.value?.product
        override fun looksAhead() = true
        override fun lookUp(w: YtmFallback.Want) = sameSong.onYtm(w)
        override fun prepare(videoId: String) { runCatching { YtmStream.resolve(videoId) } }
        override fun place(uri: String): Pair<String, String?>? {
            val p = uri.split(":")
            return runCatching { Items.item(browse.spotify.get(if (p[1] == "playlist") "/playlists/${p[2]}" else "/albums/${p[2]}")) }.getOrNull()?.let { it.title to it.image }
        }
        override fun playedFrom(i: Int) = upNext.playedFrom(i)
        override fun problem(p: SpotifyPlayback.Problem) = sayProblem(p)
        override fun pageLevel(k: Float) { fade = k; device.setLevel(fade * volume) }
        override fun libraryRead() = library.state.value.loaded
        override fun file(e: Entry) = folders.song("local:" + e.id) ?: library.songs.firstOrNull { it.uri == e.uri }
        override fun loggedIn() = auth.loggedIn
        override fun findLocal(e: Entry) = sameSong.onPhone(e)
        override fun findOnSpotify(e: Entry, done: (Entry?) -> Unit) = this@PcApp.io.execute { val found = sameSong.onSpotify(e); main { done(found) } }
        override fun confirm(e: Entry, same: Entry, answer: (Boolean) -> Unit) = browse.menu.ask(ItemMenu.Ask(
            title = getString(R.string.upl_ask_title), subtitle = getString(R.string.upl_ask_subtitle, same.title, same.artist), art = same.art.ifEmpty { e.art }.ifEmpty { null },
            yes = getString(if (same.local) R.string.upl_ask_yes_local else R.string.upl_ask_yes_spotify), no = getString(R.string.upl_ask_no), answer = answer))
    }

    /** Spotify's player speaks (the phone's SpotifyWebDevice.listener). */
    private fun heard() = object : PcSpotifyDevice.Listener {
        override fun onReady(deviceId: String) { device.setLevel(fade * volume); connect.onDeviceReady(deviceId); tellAge() }
        override fun onMoved(from: String, id: String, going: Boolean) {
            device.setLevel(fade * volume)
            val at = connect.reportedDevice?.id
            when {
                // (what plays is another source's, or another device's of the account)
                connect.yielded || at != null && at != from && at != id -> {}
                going -> goOn()
                at == null -> connect.onDeviceReady(id)
                !store.value.playback.playing -> connect.transfer(Device(id, device.connectName, "Computer"), play = false) {}
            }
        }
        override fun onNothingLoaded() = goOn()
        override fun onState(state: SdkState) {
            connect.onSdkState(state)
            if (connect.inAppActive && !play.mixed.isActive) SpotifyMapping.trackOf(state)?.let { now -> upNext.fromPlayer(now.id, state.next.mapNotNull(SpotifyMapping::trackOf)) }
            play.mixed.onSpotifyState(state.trackId, state.paused, state.positionMs, state.durationMs)
        }
        override fun onNoState() = connect.onSdkLost()
        override fun onError(kind: String, message: String) {
            if (PlayReasons.quietPlayerError(kind, connect.inAppActive) || kind == "playback_error" && connect.quietErrors()) return
            when (PlayReasons.kind(0, "", message)) {
                PlayReasons.Kind.REFUSED -> if (connect.retryRefusedSeek()) return
                PlayReasons.Kind.LOST_LIST -> if (connect.relist()) return
                else -> {}
            }
            // (an account that never signed in here has nothing to be told of its player)
            if (!auth.loggedIn && kind != "sign-in") return
            say(when (kind) {
                "offline" -> getString(R.string.pc_offline)
                "account_error" -> getString(R.string.why_premium)
                "token", "authentication_error" -> getString(R.string.why_signed_out)
                "sign-in" -> getString(R.string.pc_sign_in_host, message)
                else -> playWhy(0, "", message) ?: getString(R.string.pc_spotify_failed)
            })
        }
    }

    /** The song Spotify's player here showed last, from where the bar stands: its player went away with it (the core's relist, for one that does not play). */
    private fun goOn() {
        val s = store.value
        val id = s.track?.id?.takeIf { it.source == Source.SPOTIFY }?.local ?: return
        val uri = "spotify:track:$id"
        val at = s.playback.positionAt(SystemClock.elapsedRealtime())
        val place = s.context.uri?.takeIf { it.startsWith("spotify:playlist:") || it.startsWith("spotify:album:") }
        if (place != null) connect.playContext(place, uri, listOf(uri), 0, at, here = true) else connect.playUris(listOf(uri), 0, at, here = true)
    }

    // ---- one computer, whichever of its players has Spotify

    /** Spotify's own app on this computer has the account's playback, though the player here that can bring lossless is ready. */
    private val besideLossless: Boolean get() = !local.owns && device.hifi && device.ready && store.value.output.let { it.remote && !it.elsewhere }

    /** The user picked this PC in the output menu. (Spotify's app on it is this PC too: only a better player takes over from it.) */
    fun toThisPc() { if (store.value.output.elsewhere || besideLossless) connect.takeHere() }

    /** A song is about to be started: it goes to the player that can bring lossless, not to Spotify's app beside it. */
    fun startsHere() { if (besideLossless) connect.playNextHere() }

    /** ▶/⏸; what stands still in Spotify's app beside Siren goes on in Siren's own player when that can bring lossless. */
    fun toggle() { if (besideLossless && !store.value.playback.playing && store.value.track != null) connect.takeHere(play = true) else play.toggle() }

    // ---- Soloist (설정 > 소리)

    fun useSoloist(on: Boolean) { prefs.edit().putBoolean(SOLOIST, on).apply(); device.turn(on) }

    fun eraseSoloist() { prefs.edit().putBoolean(SOLOIST, false).apply(); soloist.erase() }

    /** Its file works 90 days: said once a day while few of them are left. */
    private fun tellAge(today: LocalDate = LocalDate.now()) {
        if (!soloist.on) return
        val old = soloist.trouble?.kind == SoloistTrouble.Kind.OLD
        val left = soloist.daysLeft?.coerceAtLeast(0) ?: 0
        if (!old && (soloist.daysLeft == null || left >= SOLOIST_SOON_DAYS)) return
        if (prefs.getString("pc_soloist_told", "") == "$today") return
        prefs.edit().putString("pc_soloist_told", "$today").apply()
        say(if (old) getString(R.string.sol_say_old) else getString(R.string.sol_say_soon, left.toInt()))
    }

    // ---- the account's other devices

    /** The window is in front of the user: what the account plays elsewhere is asked, now and then, and what waited to be sent goes. */
    fun inFront() {
        val now = SystemClock.elapsedRealtime()
        if (now - lookedAt < LOOK_AGAIN_MS) return
        lookedAt = now
        tellAge()
        // (nothing here says that the network is back, as Android does)
        shared.start()
        shared.onNetworkBack()
        sync.onAppEvent()
        if (auth.loggedIn) connect.onForeground()
    }

    private fun watch() {
        scope.launch { store.state.collect { play.watch() } }
        scope.launch { while (true) { delay(1000); play.watch(); if (soloist.on && !soloist.ready) connect.reportedDevice?.let(soloist::meets) } }
        // (the phone's MainActivity.poll)
        scope.launch {
            while (true) {
                val ms = if (visible && auth.loggedIn) connect.pollMs() else 0
                delay(if (ms > 0) ms else SpotifyPlayback.POLL_MAX_MS)
                if (visible && auth.loggedIn && connect.pollMs() > 0) connect.refresh()
            }
        }
    }

    private fun quiet(name: String) = { r: Runnable -> Thread(r, name).apply { isDaemon = true } }
    private fun one(name: String): ExecutorService = Executors.newSingleThreadExecutor(quiet(name))

    // ---- the parts, as the phone makes them

    private fun art() {
        art = TrackArtStore(cacheDir, one("siren-art"), Executors.newFixedThreadPool(2, quiet("siren-cover")))
        art.local = { folders.picture(it, TrackArtStore.MAX_COVER_PX) }
        Images.dir = File(cacheDir, "browse_img")
        Images.local = { key, px -> folders.picture(key, px) }
        myMotion = MyMotionStore(File(filesDir, MyMotionStore.DIR), File(filesDir, MyMotionStore.COVER_DIR), File(filesDir, MyMotionStore.RECORD), one("siren-my-covers"))
        myMotion.tidy()
        myMotion.localAlbum = { t -> library.albumKeyOf(t.id) }
        myMotion.localNames = { k -> library.tracksFor(k).map { it.artist to (it.albumGroup ?: it.album) }.distinct() }
        art.artOf = { t -> myMotion.coverKey(t) }
        art.wideOf = { key -> myMotion.wideFile(key)?.let { folders.picture("file://" + it.path, TrackArtStore.MAX_COVER_PX) } }
        Images.swap = { u -> myMotion.albumCover(u) }
        // (nothing plays a clip on the PC yet, so none is asked for)
        val none = MotionStore.Look(null)
        canvas = CanvasStore(File(cacheDir, CanvasStore.DIR), io, { null }, { CanvasStore.Mode.OFF }, { false })
        motion = MotionStore(File(cacheDir, MotionStore.DIR), io, { none }, { none }, asking = { false })
        motionArt = TrackArtStore(File(cacheDir, "motion_art"), io)
        motionArt.ownOnly = true
        notes = AlbumNotes(File(filesDir, AlbumNotes.FILE), io, { _, _ -> none }, { Triple(null, "", false) }, asking = { false })
    }

    /** A song's ISRC from an answer of Spotify's already kept, or null. */
    private fun isrcOf(key: String): String? = runCatching {
        val id = TrackId(key)
        if (id.source != Source.SPOTIFY) null else browse.spotify.saved("/tracks/${id.local}")?.optJSONObject("external_ids")?.optString("isrc")
    }.getOrNull()?.trim()?.ifEmpty { null }

    private fun lyrics() {
        val korean = Locale.getDefault().language == "ko"
        val http = LyricsHttp.URL
        val ttmlMisses = Misses(File(cacheDir, "lyrics_ttml_miss.json"), AppleTtml.MISS_TTL_MS)
        val isrcFind = IsrcFind(http, File(filesDir, IsrcFind.FILE))
        val pick = SyncPick.default(http, ::isrcOf, ttmlMisses, isrcFind,
            ytmLyrics = { v -> Ytm.catalog.lyrics(v) })
        val fill = Fill.default(http, File(cacheDir, "lyrics_miss.json"), YtmStream::details)
        LyricsTitle.file = File(filesDir, LyricsTitle.FILE)
        lyrics = LyricsStore(File(cacheDir, "lyrics"), one("siren-lyrics"), { q, key ->
            val lp = browse.lyrics
            val wantKo = korean && lp.koTrans()
            LyricsTrail.begin(key)
            val sync = lp.asked(sync = true)
            // (the synced lyrics show at once, the translation is laid on when it comes)
            val synced = pick.find(q, wantKo, sync, key)?.also { lyrics.early(key, it) }
            if (lyrics.stopped(key)) return@LyricsStore synced
            fill.run(q, synced, wantKo, key, lp.asked(sync = false), stop = { lyrics.stopped(key) })
                ?.let { LyricsText.fitEnds(it, q.durationMs) }
        }, forget = { fill.forget(it); ttmlMisses.forget(it) }, aheadIo = one("siren-lyrics-ahead"),
            isrcKnown = { k -> AppleTtml.ID !in browse.lyrics.asked(sync = true) || isrcOf(k) != null || !isrcFind.saved(k).isNullOrEmpty() },
            lateIsrc = { t -> AppleTtml.ID in browse.lyrics.asked(sync = true) &&
                (isrcOf(t.id.value) != null || isrcFind.find(LyricsQuery(t.artist, t.title, t.album, t.durationMs, t.id.value)).isrc != null) })
        // (what comes of it is kept with each song's lyrics; its answers themselves only while the app runs)
        val said = TranslationFile.open(null, SOUNDS_KEPT)
        val madePron = MadePron(lyrics, one("siren-lyrics-sound"), { said }) { korean && browse.lyrics.online() }
        lyrics.onFound = madePron::add
        // (a song playing in place of one of Spotify's has that one's lyrics)
        lyrics.asks = { t ->
            YtmFallback.listSong(t.id.value)?.let { w ->
                Track(TrackId.of(Source.SPOTIFY, w.uri.removePrefix("spotify:track:")), w.title, w.artist, w.album, if (t.durationMs > 0) t.durationMs else w.durationMs, w.art ?: t.artUrl, albumId = w.albumId)
            } ?: t
        }
    }

    private fun upNext() {
        upNext = UpNext(store, { api.call("GET", "/me/player/queue") },
            fallback = { uri, id, title ->
                ContextQueue.after(browse.spotify, uri, id, title)?.map {
                    Track(TrackId.of(Source.SPOTIFY, it.id), it.title, it.subtitle, it.albumName, it.durationMs, it.image, albumId = it.albumUri.substringAfter("spotify:album:", ""))
                }
            },
            nameOf = { uri ->
                val p = uri.split(":")
                fun named(o: JSONObject, songs: Int) = o.optString("name").ifEmpty { null }?.let { it to maxOf(0, songs) }
                when {
                    p.size == 3 && p[1] == "playlist" -> browse.spotify.get("/playlists/${p[2]}").let { named(it, Items.total(it)) }
                    p.size == 3 && p[1] == "album" -> browse.spotify.get("/albums/${p[2]}").let { named(it, it.optInt("total_tracks", 0)) }
                    else -> null
                }
            },
            io = { io.execute(it) }, later = { ms, f -> main.postDelayed(f, ms) }, clock = SystemClock::elapsedRealtime)
        browse.spotify.onQueueAdd = { main.post { upNext.changed() } }
    }

    /**
     * The window is out of sight: a moment later the pictures nobody sees are let go, but for the playing song's; and so
     * again after each song that comes while it stays so.
     */
    private fun rest() {
        resting?.cancel()
        resting = scope.launch {
            store.state.map { it.track?.id }.distinctUntilChanged().collectLatest { id ->
                delay(restAfterMs)
                art.keepOnly(id)
                Images.clearMemory()
                KeptPics.clearMemory()
                // (their pixels are Skia's, not Java's: Java does not notice how much they are and would clean up much later)
                withContext(Dispatchers.IO) { System.gc() }
            }
        }
    }

    private fun follow() {
        watch()
        val stages = SongStages(SystemClock::elapsedRealtime) { ms, f -> main.postDelayed(f, ms) }
        val tempo = TrackBpm(LyricsHttp.URL, io, File(cacheDir, TrackBpm.FILE), uriOf = { t -> folders.file(t.id.value)?.file },
            readHead = { f -> TrackBpm.head { File(f).inputStream() } }, isrcOf = { isrcOf("spotify:$it") })
        var tempoFor: TrackId? = null
        ahead = { s ->
            // (out of sight only the playing song's: Windows' media controls show it)
            val near = if (!visible) 0 else if (stages.due(SongStages.ART_AHEAD_MS)) Int.MAX_VALUE else SongStages.ART_AT_ONCE
            art.follow(s.copy(upNext = s.upNext.take(near)))
            lyrics.follow(s, ahead = stages.due(SongStages.LYRICS_AHEAD_MS))
        }
        scope.launch {
            store.state.collect { s ->
                Meter.frames.playing = s.playback.playing
                val t = s.track
                if (t != null && t.id != tempoFor) {
                    tempoFor = t.id
                    tempo.request(t) { bpm -> main.post { store.update { if (it.track?.id == t.id && it.bpm != bpm) it.copy(bpm = bpm) else it } } }
                }
                stages.follow(t?.id) { ahead(store.value) }
                ahead(s)
                myMotion.follow(s)
                lyricOffsets.follow(listOfNotNull(t?.id) + s.upNext.take(1).map { it.id })
                play.follow()
                if (!play.mixed.isActive && t?.id?.source == Source.SPOTIFY) upNext.follow(s)
                RecapStore.onState(this@PcApp, t, s.playback.playing)
                browse.scrobbler.onState(t, s.playback.playing)
                browse.onState(s)
            }
        }
        scope.launch {
            var first = true
            browse.lyrics.version.collect { if (!first) lyrics.reset(store.value, clearDisk = false); first = false }
        }
        scope.launch {
            myMotion.changes.collect { n -> if (n > 0) { store.value.prebuild.forEach { art.remake(it) }; Images.version++ } }
        }
        // the cover's colours become the player's once its art is made
        scope.launch {
            combine(store.state, art.ready) { s, ready -> s.track?.let { ready[it.id]?.palette } }
                .collect { p -> if (p != null && p != store.value.palette) store.update { it.copy(palette = p) } }
        }
    }

    private fun qualityOf(s: LocalSong): Quality? = s.ytm?.let { v -> runCatching { YtmStream.resolve(v)?.quality() }.getOrNull() }
        ?: folders.file(s.trackId.value)?.let { runCatching { songQuality(it.file) }.getOrNull() }?.let { Quality(it.codec, it.kbps.toInt(), it.bits.toInt(), it.hz.toInt() / 1000f) }

    // ---- what the shared screens ask of it

    @Composable override fun output(): OutputLabel {
        val s by store.state.collectAsState()
        return if (s.output.elsewhere) OutputLabel(s.output.name, glyphOf(s.output.type)) else OutputLabel(stringResource(R.string.pc_this), Glyph.DEVICE_PC)
    }

    /** The picture for one of Spotify's kinds of device (the phone's Outputs.connectGlyph). */
    fun glyphOf(type: String): Glyph = when (type.lowercase(Locale.ROOT)) {
        "smartphone" -> Glyph.DEVICE_PHONE
        "tablet" -> Glyph.DEVICE_TABLET
        "computer" -> Glyph.DEVICE_PC
        else -> Glyph.SPEAKER
    }

    override fun playFromQueue(i: Int) = play.playFromQueue(i)
    override fun queueLeft(): Int = play.mixed.left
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
    fun forgetSaid() { said = null }
    fun say(text: String) = main.post { said = text; Toast.makeText(this, text, Toast.LENGTH_SHORT).show() }

    /** Once on this PC: the window is drawn without the graphics card ([software]), so it is slow whatever Siren does. */
    fun sayIfSoftware(software: Boolean?) {
        if (software != true || prefs.getBoolean(TOLD_SOFTWARE, false)) return
        prefs.edit().putBoolean(TOLD_SOFTWARE, true).apply()
        say(getString(R.string.pc_software))
    }

    // ---- Spotify's account

    private val account: SpotifyPc.Backend get() = object : SpotifyPc.Backend {
        override val signedIn: Boolean get() = auth.loggedIn
        override fun token(): String = auth.token()
        override fun expire() = auth.expire()
        override fun refused() { main.post { auth.logout(); browse.refresh++; device.signOut() } }
        override fun returned(address: String) {
            runCatching { auth.handleRedirect(Uri.parse(address)) }.fold({
                main.post {
                    browse.refresh++
                    browse.loadProfile()
                    if (!browse.unified) browse.pickSource(Source.SPOTIFY)
                    device.signedIn()
                }
            }) { e ->
                main.post { spotify.signOut() }
                // (said no on Spotify's page: nothing to tell)
                if ((e as? ApiError)?.reason != "login" || "denied" !in e.message.orEmpty()) say(getString(R.string.pc_sign_in_failed, (e as? ApiError)?.message ?: e.javaClass.simpleName))
            }
        }
    }

    /** Opens Spotify's sign-in; false: no Client ID to do it with yet. */
    fun signIn(): Boolean {
        if (!auth.configured) return false
        if (spotify.step == SpotifyPc.Step.NO_ENGINE) say(getString(R.string.pc_no_webview))
        else runCatching { auth.authorizeUrl() }.onSuccess { spotify.signIn(it, getString(R.string.pc_sign_in_title)) }.onFailure { say("${it.message}") }
        return true
    }

    /** A play the user asked for went nowhere: why (the phone's SirenApp.sayProblem). */
    private fun sayProblem(p: SpotifyPlayback.Problem) {
        say(when (p.code) {
            0 -> getString(R.string.play_failed_device)
            SpotifyPlayback.NO_SOUND -> getString(R.string.pc_no_sound, p.detail.ifBlank { getString(R.string.play_no_sound_unknown) })
            SpotifyPlayback.REMOTE_GONE -> getString(R.string.play_remote_gone, p.detail)
            SpotifyPlayback.STARTING -> getString(R.string.play_starting)
            SpotifyPlayback.TRANSFER_FAILED -> playWhy(-1, p.reason, p.message)?.let { getString(R.string.play_transfer_failed_why, p.detail, it) } ?: getString(R.string.play_transfer_failed, p.detail)
            else -> playWhy(p.code, p.detail, p.message)?.let { getString(R.string.play_failed_why, it) }
                ?: getString(R.string.play_failed_code, listOf(p.code.toString(), p.detail).filter { it.isNotBlank() }.joinToString(" "))
        })
    }

    /** Spotify's reason in words; null: not one Siren knows. */
    private fun playWhy(code: Int, reason: String, message: String): String? = when (PlayReasons.kind(code, reason, message)) {
        PlayReasons.Kind.NOT_CONTROLLABLE -> R.string.why_not_controllable
        PlayReasons.Kind.PREMIUM -> R.string.why_premium
        PlayReasons.Kind.RATE_LIMITED -> R.string.why_rate_limited
        PlayReasons.Kind.NO_DEVICE -> R.string.why_no_device
        PlayReasons.Kind.CANT_PLAY_THIS -> R.string.why_cant_play_this
        PlayReasons.Kind.NO_MORE_SONGS -> R.string.why_no_more_songs
        PlayReasons.Kind.SIGNED_OUT -> R.string.why_signed_out
        else -> null
    }?.let(::getString)

    // ---- the PC's own

    /** Opens Windows' window for a folder; the one chosen is read from then on. */
    fun addFolder() = thread(name = "siren-pick", isDaemon = true) {
        val f = runCatching { pickFolder(getString(R.string.pc_pick_folder)) }.getOrNull() ?: return@thread
        val l = folders.scan.value.folders
        if (f !in l) folders.useFolders(l + f)
    }

    /** What the try with Spotify's own app said last ([spotifyLabel]); "": it is being asked. */
    var label by mutableStateOf<String?>(null)
        private set

    /** Can the "Lossless" label of Spotify's own app be read off the screen, as a screen reader would? */
    fun tryLabel() {
        if (label == "") return
        label = ""
        thread(name = "siren-label", isDaemon = true) {
            label = runCatching { said(spotifyLabel(8_000u)) }.getOrElse { it.message ?: "$it" }
        }
    }

    /** How the window takes a finger ([Touch]), for the report. */
    var touch = "not asked"

    /** What Windows said to the colours of the window's title bar, and to F11, for the report. */
    var frame = "not dressed"

    /** For the user to send when something is wrong: no song, folder, account or token. */
    fun report(): String = listOfNotNull(
        if (Meter.drawing.software == true) "DRAWN WITHOUT THE GRAPHICS CARD: everything on the screen is slow for that alone" else null,
        "Siren PC $VERSION", Pc.system(), "core " + try { coreVersion() } catch (e: Throwable) { "$e" },
        "sound: " + out.report(), "player: " + (if (local.owns) "own" else if (store.value.track == null) "nothing" else if (store.value.output.elsewhere) "another device" else if (store.value.output.remote) "spotify's app here" else "spotify here") + (if (broken.isEmpty()) "" else ", ${broken.size} files not opened"),
        *Meter.lines(settings.int(STARTS), settings[START_LOG]).toTypedArray(),
        "folders: ${folders.scan.value.folders.size}, songs ${folders.state.value.songs.size}, unread ${folders.scan.value.unread ?: 0}",
        "spotify: ${spotify.step}, ${if (auth.loggedIn) "signed in" else "signed out"}, WebView2 ${spotify.engine}, Widevine ${spotify.widevine}",
        "soloist: ${soloistLine()}",
        "youtube music: ${if (YtmAuth.signedIn) "signed in, " + YtmItx.accountLine() else "signed out"}, " + songless("${YtmItx.lastLine ?: "no song asked"}, tokens ${YtmItx.guardLine()}" +
            listOfNotNull(YtmStream.lastMiss, YtmStream.lastBreak).joinToString("") { ", $it" }) + (ytmBroke?.let { "\nyoutube music did not get ready: $it" } ?: "") + (coming.lastLost?.let { "\n  the last song lost: " + songless(it.take(160)) } ?: ""),
        *YtmStream.starts.lines().takeLast(6).map { "  " + songless(it) }.toTypedArray(),
        *ytmSession.report().toTypedArray(), "youtube search: " + Ytm.catalog.lastSearch,
        "files: " + Pc.files() + missing.takeIf { it.isNotEmpty() }?.let { ", missing ${it.size}: " + it.take(5).joinToString() }.orEmpty(),
        "place: ${if (notPlaced != null) "fell back (${lostThere ?: "the new one did not open"}), " else ""}${if (home.installed) "installed" else if (home.here == null) "none" else "unpacked"}, there ${home.version()}, update ${update.step.value}",
        "label: ${label ?: "not tried"}", "touch: $touch, window frame: $frame", "media keys: ${keys.said}", "taskbar: ${tray.said}",
        "errors: " + spotify.errors.takeLast(8).joinToString(" | ").ifEmpty { "none" },
    ).joinToString("\n")

    /** Not what it plays, nor anything of the account. */
    private fun soloistLine(): String = listOfNotNull(soloist.step.name.lowercase(), soloist.trouble?.let { "${it.kind.name.lowercase()} ${it.number}" }, if (device.hifi) "in use" else null, if (soloist.on && !soloist.ready) soloist.looked else null,
        soloist.refused?.let { (what, why) -> "${what.name.lowercase()}: ${why.kind.name.lowercase()} ${why.number}" },
        soloist.version?.number, soloist.daysLeft?.let { "$it days left" }, soloist.programs?.let { "program files ${it.all}, not signed by Spotify ${it.strange}" }, soloist.lastTier).joinToString()

    override fun close() {
        scope.cancel()
        keys.close()
        tray.close()
        folders.close()
        if (local.owns) local.pauseNow()
        local.saveState(true)
        voices.close()
        device.close()
        // (what was set last is on disk before this returns)
        prefs.edit().commit()
    }

    companion object {
        /** Where the label's word was seen (hundredths of the window), and nothing else of what the window says. */
        internal fun said(l: SpotifyLabel): String = when {
            !l.window -> "no Spotify window"
            else -> "${l.elements} elements, ${l.waitedMs} ms" + (if (l.minimized) ", minimized" else "") + ", found ${l.found.size}" +
                l.found.take(8).joinToString("") { " [${it.word}${if (it.exact) "" else " in ${it.letters} letters"}, ${it.kind}, ${(it.across * 100).toInt()}:${(it.down * 100).toInt()}]" }
        }

        /** The switch of Spotify's Soloist, off until the user sets it. */
        const val SOLOIST = "pc_soloist"
        private const val SOLOIST_SOON_DAYS = 14

        /** How often Siren was opened on this PC, and how long the last times took to the first page. */
        private const val STARTS = "starts"
        private const val START_LOG = "start_log"
        private const val TOLD_SOFTWARE = "pc_told_software"

        /** How long a file that did not open is passed over. */
        private const val BROKEN_MS = 60_000L
        private const val LOOK_AGAIN_MS = 30_000L
        private const val SOUNDS_KEPT = 2000u

        val dataDir: File get() = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "Siren")
    }
}

/** What 0.1.x kept its own way, its sign-in and folders, is where the shared screens look for it from now on. */
internal fun takeOver(vault: PcVault, settings: PcSettings, prefs: SharedPreferences) {
    val id = vault["spotify_client"]
    val token = vault["spotify_refresh"]
    if (id != null && !prefs.contains("client_id")) {
        prefs.edit().putString("client_id", id).apply()
        if (token != null && SecureVault.put(prefs, "refresh_token", token)) prefs.edit().putString("granted_scope", SpotifyAuth.SCOPES).apply()
    }
    if (id != null) { vault.set("spotify_client", null); vault.set("spotify_refresh", null) }
    settings["music_folders"]?.let { l ->
        if (!prefs.contains(PcLibrary.FOLDERS)) prefs.edit().putString(PcLibrary.FOLDERS, l).apply()
        settings["music_folders"] = null
    }
}

/** The user's secrets, sealed by Windows for this Windows user (DPAPI); on another computer or as another user they do not open. */
private object Dpapi : SecureVault.Seal {
    override fun seal(plain: String): String? = runCatching { Base64.getEncoder().encodeToString(com.oneuibook.siren.next.desktop.ffi.seal(plain.encodeToByteArray())) }.getOrNull()
    override fun open(sealed: String): String? = runCatching { com.oneuibook.siren.next.desktop.ffi.unseal(Base64.getDecoder().decode(sealed)).decodeToString() }.getOrNull()
}

/** [said] without which song it was about: the report's own promise (pc_report_note). */
internal fun songless(said: String): String = said.replace(Regex("\\bvideo [\\w-]{11}(?![\\w-])"), "a song")
