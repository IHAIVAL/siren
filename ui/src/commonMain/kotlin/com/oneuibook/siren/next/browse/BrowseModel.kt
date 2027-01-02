package com.oneuibook.siren.next.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executor

/** What the browse side asks of the rest of the app (the shell owns playback and the player). */
interface BrowseActions {
    /** An album, playlist or artist from [offsetUri] (old m.openItem / playAt). */
    fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int)
    /** A bare list of songs (liked songs, search results, home rows). */
    fun playUris(uris: List<String>, index: Int)
    /** On-device songs ([ids]: their track ids) from the [index]-th; [sourceKey]: the album or artist they play from. */
    fun playLocal(ids: List<String>, index: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false) {}
    /** YouTube Music songs played from their streams by this phone's player (user 12-12 "직접받기"), from the [index]-th. */
    fun playYtm(songs: List<com.oneuibook.siren.next.ytm.YtmItem>, index: Int) = playYtm(songs, index, null, null)
    /** [playYtm] from a page: [placeUri] / [placeTitle] the album, playlist or artist it plays from ("ytm:" + browse id). */
    fun playYtm(songs: List<com.oneuibook.siren.next.ytm.YtmItem>, index: Int, placeUri: String?, placeTitle: String?) {}
    /** The permission to read the device's music files (the system asks). */
    /** A song's menu: right after the playing song, or (not [next]) after those put there before. */
    fun enqueue(e: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry, next: Boolean): com.oneuibook.siren.next.core.ffi.Added =
        com.oneuibook.siren.next.core.ffi.Added.NO
    /** The same with several songs, in their order, at once. */
    fun enqueueAll(l: List<com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry>, next: Boolean): com.oneuibook.siren.next.core.ffi.Added =
        com.oneuibook.siren.next.core.ffi.Added.NO
    /** A YouTube Music song's radio, named [name]: the song plays, its radio follows. */
    fun ytmRadio(song: com.oneuibook.siren.next.ytm.YtmItem, name: String) {}
    fun askLocalPermission() {}
    fun openPlayer()
    /** Spotify sign-in (the shell opens the browser). */
    fun login()
    /** The account popup's tiles. */
    fun sleepTimer() {}
    fun checkUpdate() {}
    /** The sleep timer's time left while it runs ("12:30"), shown on its tile in the accent; null when off. */
    fun sleepStatus(): String? = null
    /** A newer version is known: a dot on the update tile. */
    fun updateKnown(): Boolean = false
    /**
     * Songs of any source from the [index]-th, each played where it is, as the place [uri] named [title] (the unified
     * library's likes); [shuffle]: the rest in a random order.
     */
    fun playSongs(songs: List<com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry>, index: Int, uri: String, title: String, shuffle: Boolean) {}
    /** A shared playlist ([com.oneuibook.siren.next.playlist.UnifiedPlaylists]) from its [index]-th song (PORT_PLAN 3.2). */
    fun playShared(id: String, index: Int, shuffle: Boolean) {}
    /** [s], a song file of another of the user's devices ([com.oneuibook.siren.next.local.LocalSong.lent]), alone. */
    fun playLent(s: com.oneuibook.siren.next.local.LocalSong) {}
    /** The song file of the row [it], alone: this device's, or another's. */
    fun playFile(it: BrowseItem) {
        val far = com.oneuibook.siren.next.local.LocalSong.lent(it.id, it.title, it.artistName.ifEmpty { it.subtitle }, it.albumName, it.durationMs, "")
        if (far != null) playLent(far) else playLocal(listOf(it.id), 0)
    }
    /** Sign-in for a source other than Spotify (N11, N12). */
    fun signIn(source: Source) {}
    /** Spotify was signed out in Settings: the shell lets go of what was playing. */
    fun loggedOut() {}
    /** Settings > Lyrics changed ([com.oneuibook.siren.next.settings.LyricsPrefs]); [clearCache]: drop the kept lyrics too. */
    fun lyricsChanged(clearCache: Boolean) {}
    /** A settings backup was read in: the shell reads its settings again (the page recreates the activity after this). */
    fun settingsRestored() {}
}

/** The pages' actions for what stands outside them (the player's song info); null where nothing can be played. */
val LocalBrowseActions = androidx.compose.runtime.staticCompositionLocalOf<BrowseActions?> { null }

/** The signed-in user's profile (avatar, name), per source. */
data class Profile(val name: String, val image: String?, val product: String = "", val id: String = "")

/** Where a tab's pages stand: the tab's root page, then what was opened from it. */
sealed interface Route {
    data class Detail(val item: BrowseItem) : Route
    data class Artist(val item: BrowseItem) : Route
    /** A list of songs or entities: liked, top:short_term, saved albums… */
    data class Listing(val title: String, val kind: String) : Route
    data class Settings(val page: String) : Route
    /** The recap; [local]: on its local side (the plays not from Spotify). */
    data class Recap(val local: Boolean, val all: Boolean = false, val period: Int = 2) : Route
    /** An artist's releases in full, with the discography chip picked ([filter]). */
    data class Releases(val all: List<BrowseItem>, val filter: Int) : Route
    /** The shared playlists ([id] null), or one of them (old UnifiedPlaylistsPage / UnifiedPlaylistDetailPage). */
    data class Shared(val id: String?) : Route
    /** Home's 최근 재생 in full (2.11.1, user 12-15 "최근재생 8개도 꽤 적은거 같은데 모두 보기 창 넣어서"). */
    data object Recent : Route
    /** 미리듣기, the songs swiped through (docs/PREVIEW_FEED_PLAN.md). */
    data object Preview : Route
}

/** A page tab: the fixed ones and the places the bottom bar can hold ([NavTabs]). */
enum class Tab { HOME, EXPLORE, LIBRARY, SEARCH, SONGS, PLAYLISTS, ALBUMS, ARTISTS, SHARED, RECAP, SETTINGS, PREVIEW }

/**
 * The browse side's state (one per app): its Spotify reads, the liked songs, the profile, the chosen source, and each
 * tab's page stack. Composables read it; nothing here draws.
 */
class BrowseModel(
    val spotify: SpotifyBrowse,
    val prefs: SharedPreferences,
    val loggedIn: () -> Boolean,
    private val io: Executor,
    /** Spotify's sign-in, for Settings > Spotify account (null: that page shows only the sign-in button). */
    val auth: com.oneuibook.siren.next.spotify.SpotifyAuth? = null,
    /** The network the scrobbler uses (tests answer from fixtures). */
    scrobbleHttp: com.oneuibook.siren.next.spotify.Http = com.oneuibook.siren.next.spotify.UrlHttp,
    /** Where the liked list is kept, and the thread it is read on (2.0.0 item 9, F3; null: in memory, on [io]). */
    likedFile: java.io.File? = null,
    likedIo: Executor? = null,
    /** Where changes to playlists on Spotify are kept until they are saved there ([SpotifyEdits]; null: nowhere). */
    editsFile: java.io.File? = null,
) {
    /** Last.fm / ListenBrainz (Settings > Playback > Scrobble); the player calls [com.oneuibook.siren.next.scrobble.Scrobbler.onState]. */
    val scrobbler = com.oneuibook.siren.next.scrobble.Scrobbler(prefs, scrobbleHttp, io)
    /** Theme and accent (Settings > Appearance); the shell reads them too. */
    val app = com.oneuibook.siren.next.settings.AppPrefs(prefs)
    /** The songs of different sources found to be the same (the app sets it; null: nothing is written down). */
    var links: com.oneuibook.siren.next.core.ffi.SongLinkFile? = null
    /** The same song from another source, for a song's menu (the app sets it; null: no such row). */
    var elsewhere: Elsewhere? = null
    /** The preview feed (docs/PREVIEW_FEED_PLAN.md); the app sets it (null: it has none, and nothing leads to it). */
    var preview: com.oneuibook.siren.next.preview.PreviewFeed? by mutableStateOf(null)
    /** Settings > Lyrics, read by the player's lyrics code too. */
    val lyrics = com.oneuibook.siren.next.settings.LyricsPrefs(prefs) { java.util.Locale.getDefault().language == "ko" }
    /** The playing cover's colour for the "album" accent (0: none yet); the shell sets it. */
    var coverAccent by mutableStateOf(0)

    /** The pages in a colour of their own (an album's, an artist's), while they are made. */
    internal val pageColours = androidx.compose.runtime.mutableStateMapOf<Shown, androidx.compose.ui.graphics.Color>()
    /** That of the page shown now, not yet of the one being made ready ([TileGrow.shown]); null: it stands on the theme's ground. */
    internal val pageColour: androidx.compose.ui.graphics.Color? get() = pageColours[grow.shown ?: stack().let { Shown(tab, it.size, it.lastOrNull()) }]

    /** Settings > Spotify account > sign out: the sign-in, the kept answers and the profile go. */
    fun logout(a: BrowseActions) = logout(a::loggedOut)

    fun logout(loggedOut: () -> Unit) {
        auth?.logout()
        io.execute { spotify.erase("/") }
        _profile.value = null
        liked.forget()
        spotifyEdits.clear()
        genreCovers.forget()
        search.answers.gone(Source.SPOTIFY)
        likesIn?.let { io.execute { it.spotifyOut() } }
        loggedOut()
        refresh++
    }

    val liked = LikedSongs(spotify, io, prefs, likedFile, likedIo ?: io)

    /**
     * The ✓ in song lists: Spotify's likes and the app's own (＋, any source; PORT_PLAN 3.1). Spotify songs by their bare
     * id, songs on this phone as "local:<n>" (their item ids). 0.20.0 showed the app's likes only.
     */
    val checks: StateFlow<Set<String>> by lazy {
        val out = MutableStateFlow(liked.ids.value)
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate)
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            val app = playlists?.likedIds ?: kotlinx.coroutines.flow.MutableStateFlow(emptySet())
            kotlinx.coroutines.flow.combine(liked.ids, app) { s, a -> s + a.map { if (it.source == Source.SPOTIFY) it.local else it.value } }
                .collect { out.value = it }
        }
        out
    }
    val homePrefs = HomePrefs(prefs)
    val homeHides = HomeHides(prefs)
    /** The unified home's rows (Settings > 홈·탐색 화면 while [unified]) and what it read last. */
    val unifiedHome by lazy { UnifiedHome(this) }
    val search = SearchState(prefs)
    /** The covers of the search page's genre tiles. */
    val genreCovers by lazy { GenreCovers(spotify, prefs) }

    /** Work a page starts that goes on when the page is left; on the main thread. */
    internal val ui = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate)

    private var covers: kotlinx.coroutines.Job? = null

    /** The app came on the screen or left it: the genre tiles' covers are seen to while it is there, not beside a search. */
    fun onScreen(on: Boolean) {
        preview?.onScreen(on)
        if (on) sendKept() else spotifyEdits.tell()
        covers?.cancel()
        covers = if (on && loggedIn()) ui.launch(Dispatchers.IO) { genreCovers.fill { tab != Tab.SEARCH && loggedIn() } } else null
    }

    /**
     * A tapped YouTube Music song whose address is being asked for ([YtmTaps]): the rows' playing mark and the music bar
     * are its from the tap on; null: none, they are the player's song's.
     */
    var opening by mutableStateOf<com.oneuibook.siren.next.ytm.YtmItem?>(null)

    /** The player has [track] now: the mark is its own from here. */
    fun opened(track: String?) { if (track != null && track == opening?.let { "ytm:" + it.id }) opening = null }
    val menu = ItemMenu(spotify, io) { profile.value?.id }

    /** Shared playlists and the app's likes (PORT_PLAN 3.1–3.2); the app sets it. */
    var playlists: com.oneuibook.siren.next.playlist.UnifiedPlaylists? = null
    /** What goes to Spotify in batches (PORT_PLAN 3.3); the app sets it. */
    var sync: com.oneuibook.siren.next.spotify.SpotifySync? = null

    /** On-device music (the pages of 내 기기 음악 read it); the app sets it. */
    var local: com.oneuibook.siren.next.local.LocalLibrary? = null

    /** The account popup (N10) is open. */
    var accountOpen by mutableStateOf(false)

    /**
     * What has Back before a page does (old MainActivity.onBackPressed: np.backStep, the player's lyrics / queue / song
     * info / turned cover, before the pages'): the player sets it; true = it took the Back.
     */
    var backFirst: (() -> Boolean)? = null
    /** Whether [backFirst] would take a Back now (asked while a finger is still swiping back). */
    var backHeld: (() -> Boolean)? = null

    private val _profile = MutableStateFlow<Profile?>(null)
    val profile: StateFlow<Profile?> = _profile

    /** The source chosen in the account popup's toggle; kept across starts. While [unified], the one whose home shows. */
    var source by mutableStateOf(keptSource())
        private set

    /** Every source as one ([BrowseMode.UNIFIED]); off until it is picked, kept across starts. */
    var unified by mutableStateOf(keptUnified())
        private set

    private fun keptSource() = Source.ofPrefix(prefs.getString("source", "") ?: "") ?: Source.SPOTIFY
    private fun keptUnified() = prefs.getBoolean(PREF_UNIFIED, false) && source != Source.LOCAL

    /** The settings were put in from outside (a backup): what was read of them at the start is read again. Main thread. */
    fun settingsAgain() {
        app.again()
        nav.again()
        search.again()
        homeHides.again()
        source = keptSource()
        unified = keptUnified()
        localShowNow = keptLocalShow()
    }

    /** Counts the times another of the user's devices changed how this one looks, for what reads such a setting as it is drawn. */
    var looked by mutableStateOf(0)
        private set

    /** These settings of how it looks ([com.oneuibook.siren.next.settings.LookKeys]) are others now. Main thread. */
    fun looksCame(keys: Set<String>) {
        com.oneuibook.siren.next.settings.Looks.load(prefs)
        com.oneuibook.siren.next.settings.Fonts.looks(prefs)
        app.again()
        looked++
        if (keys.any(com.oneuibook.siren.next.settings.LookKeys::home)) refresh++
    }

    val mode: BrowseMode get() = if (unified) BrowseMode.UNIFIED else BrowseMode.of(source)

    fun pickMode(m: BrowseMode) {
        val s = m.source
        if (s != null) { pickSource(s); return }
        if (source == Source.LOCAL) pickSource(nav.nextSource(Source.LOCAL))
        if (!unified) search.startAll()
        unified = true
        prefs.edit().putBoolean(PREF_UNIFIED, true).putBoolean(NavTabs.PREF_LAST_UNIFIED, true).apply()
        takeYtmLikes()
    }

    fun pickSource(s: Source) {
        if (s == source && !unified) return
        source = s
        unified = false
        val e = prefs.edit().putString("source", s.prefix).putBoolean(PREF_UNIFIED, false)
        if (s != Source.LOCAL) e.putString(NavTabs.PREF_LAST_STREAM, s.prefix).putBoolean(NavTabs.PREF_LAST_UNIFIED, false)
        e.apply()
    }

    /** What brings in the likes given in the services' own apps; the app sets it. */
    var likesIn: com.oneuibook.siren.next.playlist.LikesIn? = null

    /** YouTube Music's likes come into the app's while [unified], about once a day; [shown]: the likes are on the screen. */
    fun takeYtmLikes(shown: Boolean = false) {
        val l = likesIn ?: return
        if (unified && com.oneuibook.siren.next.ytm.YtmAuth.signedIn && l.ytmDue(shown)) io.execute { l.ytm() }
    }

    val nav = NavTabs(prefs)

    /** The tab search was opened from: the search field's ✕ goes back there (old onExitSearch). */
    var beforeSearch = Tab.HOME
        private set
    /** The search field's ✕: the field empties and the page search was opened from is back (old Dock.setSearchMode(false)). */
    fun closeSearch() {
        search.type("")
        songPick = null
        tab = if (beforeSearch == Tab.SEARCH) Tab.HOME else beforeSearch
    }

    /**
     * Songs being checked on the search page for a shared playlist ([SongPick], user 12-13 "공용플리 직접 곡추가 기능");
     * null when search is plain. Leaving search ends it.
     */
    var songPick by mutableStateOf<SongPick?>(null)
        private set

    /** The shared playlist's "곡 추가": search opens at once (its field takes the keyboard) with every song row checkable. */
    fun pickSongsFor(p: com.oneuibook.siren.next.playlist.UnifiedPlaylists.Playlist) {
        val from = if (tab == Tab.SEARCH) beforeSearch else tab
        if (tab == Tab.SEARCH) stacks.getValue(Tab.SEARCH).clear()
        search.type("")
        songPick = SongPick.of(p) { menu.say(it) }
        select(Tab.SEARCH)
        search.writing = true
        beforeSearch = from
    }

    /**
     * The pick bar's Add: the checked songs go in the playlist, search closes and the playlist's page is back, saying how
     * many went in. Returns that number (0: nothing was checked, or the playlist is gone).
     */
    fun finishPick(): Int {
        val pick = songPick ?: return 0
        val n = playlists?.let { pick.addTo(it) } ?: 0
        stacks.getValue(Tab.SEARCH).clear()
        closeSearch()
        if (n > 0) menu.say(com.oneuibook.siren.next.R.string.upl_pick_done, n.toString()) else if (pick.count > 0) menu.say(com.oneuibook.siren.next.R.string.action_failed)
        return n
    }

    /** The songs of the page on top being picked, put elsewhere and taken out ([SongEdit]); null: they play. Leaving the page ends it. */
    internal val songEdit: SongEdit? get() = editing?.takeIf { it.route === stack().lastOrNull() }
    private var editing by mutableStateOf<SongEdit?>(null)

    /** The page on top, which has the list [of], starts it, with the song [first] picked. */
    internal fun editSongs(of: String, first: String? = null, ended: () -> Unit = {}) { endEdit(); editing = SongEdit(stack().lastOrNull(), of, first, ended) }
    fun endEdit() { val e = editing ?: return; editing = null; e.ended() }
    /** The user's playlists on Spotify whose songs are edited so. */
    internal val spotifyEdits = SpotifyEdits(this, editsFile)

    /** The app is there again: what it could not tell Spotify goes now. */
    fun sendKept() = spotifyEdits.resume()

    /** A bottom-bar place tapped: its tab (again: back to its root), or the source switch. */
    fun go(kind: String) {
        if (kind == NavTabs.SOURCE) { pickMode(nav.nextMode(mode)); return }
        NavTabs.tabOf(kind)?.let { select(it) }
    }

    /** The profile the account card and the home avatar show for [s] (only Spotify's until the other sources arrive). */
    fun profileFor(s: Source): Profile? = when (s) {
        Source.SPOTIFY -> profile.value
        Source.YTM -> com.oneuibook.siren.next.ytm.YtmAuth.account.value?.let { Profile(it.name, it.photo.ifEmpty { null }) }
        else -> null
    }

    /**
     * The account popup's sources, in the toggle's order (user 12-05: 내 기기 음악 / Spotify / Apple Music / YouTube Music;
     * Apple Music went with its playback, user 12-12 "애플뮤직의 재생 클라이언트 기능을 제거").
     */
    val sources = listOf(Source.LOCAL, Source.SPOTIFY, Source.YTM)

    /** The account popup's places: every source as one, then [sources]. */
    val modes = BrowseMode.entries.toList()

    /** The account picture's swipe between [modes]; kept here because the page it is on changes with the place. */
    val accountSwipe = AccountSwipe({ modes.size }, { modes.indexOf(mode) }) { pickMode(modes[it]) }

    /** What the unified library shows. */
    val shown = UnifiedShown(this)

    /** Copies a service's playlist into a new shared one of the same name and songs (its picture is the first song's, as any's); says how it went. */
    fun bring(playlist: BrowseItem) {
        val pls = playlists ?: return
        menu.say(com.oneuibook.siren.next.R.string.upl_bringing)
        io.execute {
            runCatching {
                val songs = UnifiedLibrary.songsOf(this, playlist)
                val p = pls.create(playlist.title, null) ?: throw IllegalStateException("not made")
                pls.addEntries(p.id, songs)
            }.fold({ menu.say(com.oneuibook.siren.next.R.string.upl_brought, playlist.title) }, { menu.say(com.oneuibook.siren.next.R.string.upl_bring_failed) })
        }
    }

    var tab by mutableStateOf(StartPage.tab(prefs, nav.places.value))
    /** The preview feed is the page shown ([com.oneuibook.siren.next.preview.PreviewPage]): the bottom bar is folded there. */
    val previewing: Boolean get() = stack().let { if (it.isEmpty()) tab == Tab.PREVIEW else it.last() == Route.Preview }
    /** Bumped by pull to refresh: the pages load again from Spotify. */
    var refresh by mutableStateOf(0)
    /** Counts the playlists made here on Spotify and those taken out of the library there, for the lists of them to be read again. */
    var made by mutableStateOf(0)
        internal set

    /**
     * Pull to refresh: what was kept is dropped and the pages load again; while Spotify asks the app to wait the kept
     * answers stay (a reload would only fail, old HomePage.onPullRefresh). (API diet A5) Only my own lists go, as the old
     * invalidateUserCache: albums, artists and songs (kept a week or a day) are not asked again for a pull.
     */
    fun pullRefresh() {
        refreshedAt = android.os.SystemClock.elapsedRealtime()
        HomeMeter.pull()
        com.oneuibook.siren.next.ytm.YtmAges.clear()
        io.execute {
            if (spotify.browseWaitMs() <= 0L) spotify.forget("/me/", "/playlists/")
            refresh++
        }
    }
    @Volatile private var refreshedAt = Long.MIN_VALUE / 2

    /**
     * The last pull's lists are still loading (Fable 0.0.13 b62 analysis, fix 2: a second pull 0.7 s later asked
     * everything twice): a pull now only springs back. For at most [REFRESH_BUSY_MS], so a list that hangs never
     * blocks the next pull for good.
     */
    fun refreshBusy(): Boolean {
        val since = android.os.SystemClock.elapsedRealtime() - refreshedAt
        return since < 1_000L || (since < REFRESH_BUSY_MS && spotify.pageLoads.get() > 0)
    }
    private val stacks = Tab.entries.associateWith { mutableStateListOf<Route>() }
    fun stack(t: Tab = tab): List<Route> = stacks.getValue(t)
    /** The search page itself is shown, with its field. A page opened from the results is one like any other, with the tabs (user 2027-01-02). */
    val searching: Boolean by androidx.compose.runtime.derivedStateOf { tab == Tab.SEARCH && stack().isEmpty() }
    fun open(r: Route) {
        endEdit()
        (r as? Route.Detail)?.item?.let(::knowYtm)
        (r as? Route.Artist)?.item?.let(::knowYtm)
        stacks.getValue(tab) += r
        grow.opened(tab, stacks.getValue(tab).size, r)
    }
    /** The pages that come out of the tile that was tapped, and go back into it. */
    internal val grow = TileGrow()
    /** The playing cover behind the pages (Settings > 바탕). */
    internal val ground = PagesGround()
    /** What the pages and the player beside them lie on. */
    internal val cards = CardsGround()
    /** Which page is shown, and which stays made under it. */
    internal var flow: PageFlow? = null
    /** The system runs short of memory: the page under the one shown goes. Main thread. */
    fun letGo() { flow?.letGo() }
    /** The page of [from], when it is the one on top, gives way to that of [to], the same on another source: Back goes where it came from. */
    fun swap(from: BrowseItem, to: BrowseItem) {
        val s = stacks.getValue(tab)
        val top = when (val r = s.lastOrNull()) { is Route.Detail -> r.item; is Route.Artist -> r.item; else -> null }
        if (top?.uri != from.uri) return
        knowYtm(to)
        val was = s.last()
        s[s.lastIndex] = if (to.isArtist) Route.Artist(to) else Route.Detail(to)
        grow.swapped(tab, s.size, was, s.last())
    }
    /** [t] with [pages] open on it, as they were (the PC's back and forward). */
    fun show(t: Tab, pages: List<Route>) {
        val s = stacks.getValue(t)
        if (s.toList() != pages) { s.clear(); s += pages }
        if (t != tab) select(t)
    }
    fun back(): Boolean {
        // (its songs being edited: that ends first)
        if (songEdit != null) { endEdit(); return true }
        val s = stacks.getValue(tab)
        if (s.isEmpty()) return false
        s.removeAt(s.lastIndex)
        return true
    }
    /** A tab tapped again: back to its root page. */
    fun select(t: Tab) {
        endEdit()
        if (t == tab) { stacks.getValue(t).clear(); return }
        // (another tab while songs are picked: the pick ends, as leaving search does)
        if (t != Tab.SEARCH) songPick = null
        if (t == Tab.SEARCH) beforeSearch = tab
        tab = t
        // (the touch that opens search is one on its field; over results that are still there, or a page of theirs, it is not)
        search.writing = searching && search.committed == null
        StartPage.seen(prefs, t)
    }

    /**
     * A YouTube Music album, playlist or artist from a shelf opens its page (agreed with the home thread 12-12; the same
     * route as [openItem]); a song or video does nothing here: its list plays it ([BrowseActions.playYtm]).
     */
    fun openYtm(it: com.oneuibook.siren.next.ytm.YtmItem) {
        if (!it.playable && it.id.isNotEmpty()) openItem(com.oneuibook.siren.next.ytm.Ytm.item(it), null)
    }

    /** A song, an album, playlist or artist from a list: a song plays, the others open their page (old openItem). */
    fun openItem(it: BrowseItem, a: BrowseActions?) {
        when {
            // (on-device music, old m.openItem: a song plays alone, an album or an artist opens its list)
            it.type == com.oneuibook.siren.next.local.LocalLibrary.TYPE_TRACK -> a?.playFile(it)
            // (YouTube Music, docs/YTM_MODE.md: a song plays from its stream, an album or playlist opens its page)
            com.oneuibook.siren.next.ytm.Ytm.isYtmSong(it) -> a?.playYtm(listOf(com.oneuibook.siren.next.ytm.Ytm.ytmItem(it)), 0)
            it.type == com.oneuibook.siren.next.ytm.Ytm.TYPE_ARTIST -> open(Route.Artist(it))
            com.oneuibook.siren.next.ytm.Ytm.isYtm(it) -> open(Route.Detail(it))
            com.oneuibook.siren.next.local.LocalLibrary.isLocal(it) -> open(Route.Detail(it))
            // (a shared playlist, as a recent tile: its own page)
            isSharedPlace(it.uri) -> open(Route.Shared(it.uri.removePrefix(com.oneuibook.siren.next.playlist.UnifiedPlaylists.URI_PREFIX)))
            it.type == "liked" -> open(Route.Listing(LIKED_TITLE, "liked"))
            it.isTrack || it.type == "episode" || it.type == "chapter" -> a?.playUris(listOf(it.uri), 0)
            it.isArtist -> open(Route.Artist(it))
            else -> open(Route.Detail(it))
        }
    }

    /**
     * Plays [list] from [i]: the liked songs as Spotify's own liked-songs place (so the recent grid and the player name
     * it), anything else as a plain list.
     */
    fun playList(a: BrowseActions, kind: String, list: List<BrowseItem>, i: Int) {
        val uris = list.map { it.uri }
        val me = profile.value?.id
        if (kind == "liked" && !me.isNullOrEmpty()) a.playContext("spotify:user:$me:collection", uris.getOrNull(i), uris, i)
        else a.playUris(uris, i)
    }

    fun playLiked(a: BrowseActions, list: List<BrowseItem>, i: Int) = playList(a, "liked", list, i)

    // ---- places seen playing (the recent grid's first tiles, before Spotify's history has them)
    var seenVersion by mutableStateOf(0)
        private set

    /** Read from the settings once, then kept here (0.0.15 home-recent: the first draw parsed it on the main thread each time). */
    @Volatile private var seenList: List<SeenPlace>? = null

    fun seen(): List<SeenPlace> = seenList ?: runCatching {
        val a = JSONArray(prefs.getString("home_seen", null) ?: "[]")
        // (an Apple Music place kept before its source went, 12-12, is left out: no page opens it any more)
        (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.takeIf { it.length() == 3 }?.let { SeenPlace(it.optString(0), it.optString(1), it.optString(2).ifEmpty { null }) } }
            .filter { placeKept(it.uri) }
    }.getOrDefault(emptyList()).also { seenList = it }

    /**
     * A song started from a place (album, playlist, artist, the liked songs): it goes to the front of home's recent grid
     * at once (user 12-01 "최근 재생에 추가 안됨"; Spotify lists a play only after a while). [onState] calls it (0.0.15
     * home-recent R1: nothing did, so the grid never changed). A place already in front whose name came late gets it.
     */
    fun notePlaying(contextUri: String, title: String, image: String?) {
        if (!placeKept(contextUri)) return
        val l = seen()
        val front = l.firstOrNull()
        if (front?.uri == contextUri && (front.title.isNotEmpty() || title.isEmpty()) && (front.image != null || image == null)) return
        // (3.7.1 album tile: a tile moved to the front again keeps the name and picture it had when the new ones are
        // empty; the album place now passes none for a song that is not the album's)
        val kept = l.firstOrNull { it.uri == contextUri }
        val head = if (front?.uri == contextUri) SeenPlace(contextUri, title.ifEmpty { front.title }, front.image ?: image)
            else SeenPlace(contextUri, title.ifEmpty { kept?.title ?: "" }, image ?: kept?.image)
        // (YouTube Music's are counted apart: Spotify's home doesn't show them, and has as many of its own as before)
        val (ytm, rest) = l.filter { it.uri != contextUri }.partition { isYtmPlace(it.uri) }
        val here = isYtmPlace(contextUri)
        val keep = (ytm.take(if (here) SEEN_KEEP - 1 else SEEN_KEEP) + rest.take(if (here) SEEN_KEEP else SEEN_KEEP - 1)).mapTo(HashSet()) { it.uri }
        val next = listOf(head) + l.filter { it.uri in keep }
        seenList = next
        val a = JSONArray()
        next.forEach { a.put(JSONArray().put(it.uri).put(it.title).put(it.image ?: "")) }
        prefs.edit().putString("home_seen", a.toString()).apply()
        seenVersion++
    }

    /**
     * A place a recent tile can be made of: Spotify's (album, playlist, artist, liked songs), an on-device album or artist
     * (0.0.17 recent-local L1, as 0.20.0's RecentSeen.note: "lalbum…", "lartist:").
     */
    private fun placeKept(uri: String): Boolean = uri == "liked" || uri.endsWith(":collection") || uri.startsWith("spotify:playlist:") ||
        uri.startsWith("spotify:album:") || uri.startsWith("spotify:artist:") || isLocalPlace(uri) || isSharedPlace(uri) || isYtmPlace(uri)

    // ---- YouTube Music's places (the unified home's recent tiles)

    /** The albums, playlists and artists of YouTube Music opened in this run: the player says a place's name, not its picture. */
    private val ytmKnown = HashMap<String, String>()
    private fun knowYtm(it: BrowseItem) {
        val image = it.image ?: return
        if (com.oneuibook.siren.next.ytm.Ytm.isYtm(it) && !com.oneuibook.siren.next.ytm.Ytm.isYtmSong(it)) ytmKnown[it.uri] = image
    }

    /** The picture of the place [uri]; an album played without its page opened has its song's. */
    private fun ytmImage(uri: String, t: com.oneuibook.siren.next.state.Track): String? = ytmKnown[uri]
        ?: seen().firstOrNull { it.uri == uri }?.image
        ?: listOf(YtmLibraryPages.PLAYLISTS, YtmLibraryPages.ALBUMS, YtmLibraryPages.ARTISTS)
            .firstNotNullOfOrNull { k -> YtmLibraryPages.kept(k)?.firstOrNull { "ytm:" + it.id == uri }?.thumb?.ifEmpty { null } }
        ?: t.artUrl.takeIf { ytmType(uri) == com.oneuibook.siren.next.ytm.Ytm.TYPE_ALBUM && t.id.source == Source.YTM }

    /** What a browse id of YouTube Music is the page of. */
    private fun ytmType(uri: String): String = uri.removePrefix("ytm:").let {
        if (it.startsWith("MPRE")) com.oneuibook.siren.next.ytm.Ytm.TYPE_ALBUM
        else if (it.startsWith("UC") || it.startsWith("MPLA")) com.oneuibook.siren.next.ytm.Ytm.TYPE_ARTIST
        else com.oneuibook.siren.next.ytm.Ytm.TYPE_PLAYLIST
    }

    /** A YouTube Music place seen playing as a tile of the unified home. */
    fun ytmPlace(e: SeenPlace): BrowseItem? =
        if (isYtmPlace(e.uri)) BrowseItem(ytmType(e.uri), e.uri.removePrefix("ytm:"), e.uri, e.title, image = e.image, bigImage = e.image) else null

    /**
     * A shared playlist seen playing as a recent tile (2.11.1, user 12-15 "메인 홈에 통합 플리 안나오는거 아직도", as 0.20.0's
     * RecentSeen kept "upl:"): its name and cover as they are now; null when it was deleted.
     */
    fun sharedPlace(e: SeenPlace): BrowseItem? {
        if (!isSharedPlace(e.uri)) return null
        val p = playlists?.get(e.uri.removePrefix(com.oneuibook.siren.next.playlist.UnifiedPlaylists.URI_PREFIX)) ?: return null
        return BrowseItem("playlist", p.id, e.uri, p.name, p.desc, p.coverArt().ifEmpty { null } ?: e.image)
    }

    /**
     * An on-device place seen playing as a recent tile (0.0.17 recent-local L3–L4): the album or artist of 내 기기 음악,
     * with the name and picture kept when it played (no reading); null when the music can't be read (no permission, the
     * library not read yet) or the album / artist is no longer on the phone.
     */
    fun localPlace(e: SeenPlace): BrowseItem? {
        if (!isLocalPlace(e.uri)) return null
        val lib = local ?: return null
        val st = lib.state.value
        val songs = lib.tracksFor(e.uri)
        // (a music server's need neither the permission nor the phone's files read)
        if (songs.isEmpty() || (!st.permitted || !st.loaded) && songs.none { it.server != null }) return null
        val album = com.oneuibook.siren.next.local.LocalLibrary.isAlbumKey(e.uri)
        val g = com.oneuibook.siren.next.local.LocalLibrary.groupItem(e.uri, songs, album)
        return g.copy(title = e.title.ifEmpty { g.title }, image = e.image ?: g.image)
    }

    /** The on-device song [t] without a place (played straight from a list of songs): its album, as 0.20.0 did (L2). */
    private var lastLooseLocal: String? = null
    private fun looseLocalAlbum(t: com.oneuibook.siren.next.state.Track) {
        if (t.id.value == lastLooseLocal) return
        val song = local?.songs?.firstOrNull { it.trackId == t.id } ?: return
        lastLooseLocal = t.id.value
        notePlaying(song.albumKey, song.albumGroup ?: song.album, song.art.ifEmpty { null } ?: t.artUrl)
    }

    // ---- what the app played (0.0.15 home-recent R1–R3)
    private var lastState: com.oneuibook.siren.next.state.PlayerState? = null
    /** A song played since Spotify's history was last asked for (R3). */
    @Volatile var playedSinceHistory = false
        private set
    /** When this run last asked for Spotify's history (R3); 0: not yet. */
    @Volatile var historyAskedAt = 0L
        private set
    /** Which on-device songs the lists show ([com.oneuibook.siren.next.local.LocalLibrary.SHOW]); kept. */
    private var localShowNow by mutableStateOf(keptLocalShow())
    private fun keptLocalShow() = prefs.getString(com.oneuibook.siren.next.local.LocalLibrary.SHOW, null) ?: com.oneuibook.siren.next.local.LocalLibrary.SHOW_ALL
    var localShow: String
        get() = localShowNow
        set(v) { localShowNow = v; prefs.edit().putString(com.oneuibook.siren.next.local.LocalLibrary.SHOW, v).apply() }

    var heardVersion by mutableStateOf(0)
        private set
    @Volatile private var heardList: List<BrowseItem>? = null

    /**
     * Each state of the player (SirenApp's one subscription): the place it plays from goes to the front of the recent grid
     * as it plays (R1), a Spotify song heard [HEARD_MS] or more goes to the front of "최근·많이 들은 곡" when the next one
     * comes (R2), and a play marks the history to be asked again (R3). Main thread.
     */
    fun onState(s: com.oneuibook.siren.next.state.PlayerState, now: Long = android.os.SystemClock.elapsedRealtime()) {
        val t = s.track
        val uri = s.context.uri
        if (t != null && s.playback.playing && !uri.isNullOrEmpty()) {
            // (3.7.1, user 12-21 "앨범 이미지 잘못나옴": a Spotify album place keeps going while Spotify's autoplay, a
            // YouTube stand-in or a Siren link list plays songs from elsewhere; the album's tile and page head got the
            // playing song's cover. A Spotify album takes the song's picture and album name only when the song is its own)
            val album = if (uri.startsWith("spotify:album:")) t.id.source == Source.SPOTIFY && t.albumId.isNotEmpty() &&
                t.albumId == uri.removePrefix("spotify:album:") else uri.startsWith("lalbum")
            val name = s.context.name.ifEmpty { if (album) t.album else "" }
            // (2.11.3, user "웹 플리를 가져오나 커버 실종": a playlist or artist whose own picture the player does not give
            // kept the playing song's cover as its tile and page head (J-Pop Mix under King Gnu's album); only an album's
            // songs carry its picture)
            notePlaying(uri, name, s.context.artUrl ?: if (isYtmPlace(uri)) ytmImage(uri, t) else if (album) t.artUrl else null)
            lastLooseLocal = null
        } else if (t != null && s.playback.playing && t.id.source == Source.LOCAL) looseLocalAlbum(t)
        if (t != null && s.playback.playing) playedSinceHistory = true
        val prev = lastState
        val pt = prev?.track
        if (pt != null && pt.id != t?.id && prev.playback.positionAt(now) >= HEARD_MS) {
            if (pt.id.source == Source.SPOTIFY) noteHeard(pt)
            noteHeardAll(pt)
        }
        lastState = s
    }

    /** The songs the app played lately, newest first (R2). */
    fun heardByApp(): List<BrowseItem> = heardList ?: readSongs("home_heard_app").also { heardList = it }

    private fun readSongs(key: String): List<BrowseItem> = runCatching {
        val a = JSONArray(prefs.getString(key, null) ?: "[]")
        (0 until a.length()).mapNotNull { i ->
            a.optJSONObject(i)?.let { o ->
                BrowseItem(o.optString("y").ifEmpty { "track" }, o.optString("id"), o.optString("uri"), o.optString("t"), o.optString("a"), o.optString("i").ifEmpty { null },
                    durationMs = o.optLong("d"), albumName = o.optString("al"))
            }
        }
    }.getOrDefault(emptyList())

    private fun keepSongs(key: String, l: List<BrowseItem>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("uri", it.uri).put("t", it.title).put("a", it.subtitle).put("i", it.image ?: "")
            .put("d", it.durationMs).put("al", it.albumName).apply { if (!it.isTrack) put("y", it.type) }) }
        prefs.edit().putString(key, a.toString()).apply()
    }

    /** [heardByApp] of every source, for the unified home. */
    var heardAllVersion by mutableStateOf(0)
        private set
    @Volatile private var heardAllList: List<BrowseItem>? = null
    fun heardByAppAll(): List<BrowseItem> = heardAllList
        ?: (if (prefs.contains(HEARD_ALL)) readSongs(HEARD_ALL) else heardByApp()).also { heardAllList = it }

    private fun noteHeardAll(t: com.oneuibook.siren.next.state.Track) {
        // (a file's address is the library's to say when the row is made)
        val item = com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromTrack(t, if (t.id.source == Source.LOCAL) t.id.value else null)?.toItem() ?: return
        val next = (listOf(item) + heardByAppAll().filter { it.id != item.id }).take(HEARD_ALL_KEEP)
        heardAllList = next
        keepSongs(HEARD_ALL, next)
        heardAllVersion++
    }

    private fun noteHeard(t: com.oneuibook.siren.next.state.Track) {
        val id = t.id.local
        val item = BrowseItem("track", id, "spotify:track:$id", t.title, t.artist, t.artUrl, durationMs = t.durationMs, albumName = t.album)
        val next = (listOf(item) + heardByApp().filter { it.id != id }).take(HEARD_KEEP)
        heardList = next
        keepSongs("home_heard_app", next)
        heardVersion++
    }

    /**
     * Home shows the recent grid: Spotify's history is kept 6 hours (API_MIN_PLAN C4), but once a song has played since
     * it was asked and [HISTORY_AGAIN_MS] have passed, it is asked once more (R3: what played on other devices comes in).
     * Off the main thread.
     */
    fun historyDue(now: Long = android.os.SystemClock.elapsedRealtime()): Boolean {
        if (historyAskedAt == 0L) { historyAskedAt = now; return false }
        if (!playedSinceHistory || now - historyAskedAt < HISTORY_AGAIN_MS) return false
        spotify.forget(HomeRows.RECENT_PREFIX)
        historyAskedAt = now
        playedSinceHistory = false
        return true
    }

    /** The self-test's line (R4). */
    fun recentLine(now: Long = android.os.SystemClock.elapsedRealtime()): String {
        val l = seen()
        return "seen ${l.size} places" + (l.firstOrNull()?.let { " (front ${it.uri.substringBeforeLast(':')}" + (if (it.title.isEmpty()) ", no name" else "") + ")" } ?: "") +
            ", app heard ${heardByApp().size} songs, history asked " +
            (if (historyAskedAt == 0L) "not yet this run" else "${(now - historyAskedAt) / 60_000} min ago") +
            (if (playedSinceHistory) ", played since" else "")
    }

    init {
        // (what YouTube Music found for one account is not shown to the next)
        com.oneuibook.siren.next.ytm.YtmAuth.whenGone { forgetYtmSearches(); ui.launch { search.answers.gone(Source.YTM) } }
    }

    init {
        // (Spotify ended the sign-in: the open page shows the way back in. What was kept stays, unlike in [logout]: who comes
        // back is the same person, and need not wait for every list again)
        auth?.onLapse = { ui.launch { if (!loggedIn()) { _profile.value = null; refresh++ } } }
    }

    /** Shown pages ask this when they appear; once per process, then from the cache. */
    fun loadProfile() = io.execute {
        val o = runCatching { spotify.fromSaved { spotify.get("/me") } }.getOrNull()
        if (o != null) _profile.value = profileOf(o)
        runCatching { spotify.get("/me") }.getOrNull()?.let { p -> _profile.value = profileOf(p).also { sync?.signedIn(it.id) } }
    }

    companion object {
        /** Title of the liked-songs page when opened from a tile (the page reads its own string). */
        const val LIKED_TITLE = ""
        const val PREF_UNIFIED = "unified"
        /** How long the last pull's loading can hold off the next pull. */
        const val REFRESH_BUSY_MS = 20_000L
        /** A song heard this long goes to the front of "최근·많이 들은 곡" (R2). */
        const val HEARD_MS = 30_000L
        const val HEARD_KEEP = 20
        private const val HEARD_ALL = "home_heard_all"
        private const val HEARD_ALL_KEEP = 30
        /** Places seen playing that are kept: the sources' homes each take theirs from one list (0.0.17 L1, H4). */
        const val SEEN_KEEP = 30
        fun isYtmPlace(uri: String): Boolean = uri.startsWith("ytm:")
        fun isSharedPlace(uri: String): Boolean = uri.startsWith(com.oneuibook.siren.next.playlist.UnifiedPlaylists.URI_PREFIX)
        fun isLocalPlace(uri: String): Boolean = uri.startsWith("lalbum") || uri.startsWith(com.oneuibook.siren.next.local.LocalSong.ARTIST_PREFIX)
        /** Spotify's history asked again after a play and this long (R3). */
        const val HISTORY_AGAIN_MS = 30L * 60_000
        fun profileOf(o: JSONObject) = Profile(o.optString("display_name").ifEmpty { o.optString("id") }, Items.image(o, 160),
            o.optString("product"), o.optString("id"))
    }
}

/** A list that loads off the main thread: what was kept first (drawn at once), then fresh. */
sealed interface Loaded<out T> {
    data object Loading : Loaded<Nothing>
    data class Ok<T>(val value: T, val fresh: Boolean) : Loaded<T>
    /** [waitMs]: Spotify asked to wait this long (429), the list is asked again when it ends; [reason] as ApiError's. */
    data class Failed(val code: Int, val message: String, val waitMs: Long = 0, val reason: String = "") : Loaded<Nothing> {
        /** Spotify asked to wait (not its day's budget): asked again by itself when the wait ends. */
        val waiting: Boolean get() = code == 429 && reason != "budget"
    }
}

/** A kept answer with nothing in it is not drawn (the row would hide, then come back when the fresh one arrives). */
private fun nothing(v: Any?): Boolean = when (v) {
    is Collection<*> -> v.isEmpty()
    is Pair<*, *> -> nothing(v.second)
    is SongPart -> v.songs.isEmpty()
    else -> false
}

/**
 * [load] run twice: once from the kept answers only (in memory at once; on disk a frame later, off the main thread; no
 * network), then for real. [key] changes start over
 * (pull to refresh passes a new one).
 */
@Composable
fun <T> rememberLoaded(spotify: SpotifyBrowse, key: Any, load: () -> T): Loaded<T> {
    var v by remember(key) {
        mutableStateOf<Loaded<T>>(runCatching { spotify.fromMemory(load) }.getOrNull()?.takeUnless(::nothing)?.let { Loaded.Ok(it, false) } ?: Loaded.Loading)
    }
    // (speed plan S3: what is kept only on disk is read here, off the main thread, a frame after the first draw)
    suspend fun saved() {
        if (v !is Loaded.Ok) withContext(Dispatchers.IO) { runCatching { spotify.fromSaved(load) }.getOrNull() }
            ?.takeUnless(::nothing)?.let { whenLanded { if (v !is Loaded.Ok) v = Loaded.Ok(it, false) } }
    }
    // (a page made ready under another one has what is kept, and asks for the rest when it is shown; a picture of a page never asks)
    PageEffect(key, under = ::saved) {
        saved()
        // (API diet A6, 0.0.8 b49 feedback 4–5: a list Spotify asked to wait for is asked again when the wait ends; what
        // was shown stays meanwhile. 0.0.12 feedback B/D: for as long as the list is on screen, not four times and then
        // grey cards for good)
        while (true) {
            val r = withContext(Dispatchers.IO) {
                spotify.pageLoads.incrementAndGet()
                try { runCatching { load() } } finally { spotify.pageLoads.decrementAndGet() }
            }
            val e = r.exceptionOrNull()
            if (e == null) { whenLanded { v = Loaded.Ok(r.getOrThrow(), true) }; break }
            val f = failedOf(e, spotify)
            whenLanded { if (v !is Loaded.Ok) v = f }
            if (!f.waiting) break
            delay(maxOf(f.waitMs, 5_000L) + 500)
        }
    }
    return v
}

/** A load's failure as a [Loaded.Failed]: Spotify's code, reason and how long it asked to wait. */
fun failedOf(e: Throwable, spotify: SpotifyBrowse): Loaded.Failed {
    val api = e as? com.oneuibook.siren.next.spotify.ApiError
    val code = api?.code ?: 0
    val wait = maxOf(api?.waitMs ?: 0L, if (code == 429) spotify.browseWaitMs() else 0L)
    return Loaded.Failed(code, e.message ?: "", wait, api?.reason ?: "")
}

/** What a failed list says: Spotify's wait in minutes (or seconds), its day's budget, or the plain "couldn't load". */
fun failedText(ctx: android.content.Context, f: Loaded.Failed): String = when {
    f.code == 429 && f.reason == "budget" -> ctx.getString(com.oneuibook.siren.next.R.string.load_budget)
    f.code == 429 && f.waitMs >= 60_000 -> ctx.getString(com.oneuibook.siren.next.R.string.load_wait_min, ((f.waitMs + 59_999) / 60_000).toInt())
    f.code == 429 -> ctx.getString(com.oneuibook.siren.next.R.string.load_wait_s, maxOf(1, ((f.waitMs + 999) / 1000).toInt()))
    f.code == 403 && f.reason == "not_own_playlist" -> ctx.getString(com.oneuibook.siren.next.R.string.playlist_not_readable)
    else -> ctx.getString(com.oneuibook.siren.next.R.string.load_failed)
}
