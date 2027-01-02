package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.ui.MenuEntry
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/*
 * Asks the sources for the search page, while a term is typed and once it is sent (search redesign S2): one place per
 * source for both, so what the letters brought is what Enter shows. What is asked and when: [SearchPeek]. This is the
 * part the Rust core's search takes over (RC5); the page only reads [SearchAnswers] and calls [SearchTaps].
 */

/** What each source has for the search page now; kept with the search, so a page opened from a result leaves it as it is. */
@Stable
internal class SearchAnswers {
    /** Suggested terms for the letters typed. */
    var terms by mutableStateOf<List<String>>(emptyList())
    private val local = mutableStateOf<Answer?>(null)
    private val spotify = mutableStateOf<Answer?>(null)
    private val ytm = mutableStateOf<Answer?>(null)
    /** One kind's own list from YouTube Music's filter. */
    var kindList by mutableStateOf<Found?>(null)
    /** Bumped when a source that failed is to be asked again. */
    var again by mutableStateOf(0)
    private var of: SearchScope? = null
    /** The search ([SearchState.run] and its term) that YouTube Music's rows lead, Spotify's not having come in time ([SearchPlan.order]). */
    var ytmFirst by mutableStateOf<String?>(null)
        private set
    private val turn = Mutex()
    /** The liked songs the term finds ([LikedLoad]). */
    var liked by mutableStateOf<LikedFound?>(null)
        private set
    /** Done once [liked] is the term's on the page: no source's rows show before, so the liked ones never come in over them. */
    @Volatile private var likedThere = CompletableDeferred(Unit)

    /** [q] is on the page, looked for in [from]: whether its liked songs are still to be found. */
    fun expect(q: String, from: List<Source>): Boolean {
        if (liked?.let { it.q == q && it.from == from } == true) return false
        if (likedThere.isCompleted) likedThere = CompletableDeferred()
        return true
    }

    /** The liked songs of the term; they stay as they are while it is on the page, also when one of them is liked no more. */
    suspend fun putLiked(l: LikedFound) = turn.withLock {
        withContext(Dispatchers.Default) { merge(ytmFirst != null, likes = l) }
        liked = l
        likedThere.complete(Unit)
    }

    fun of(src: Source) = when (src) {
        Source.LOCAL -> local
        Source.SPOTIFY -> spotify
        Source.YTM -> ytm
    }

    /**
     * [src] has [a]. Which of its songs the other sources have too is worked out first, off the main thread, and one
     * answer after the other, so no song is seen twice for a frame and none of it falls on one.
     */
    suspend fun put(src: Source, a: Answer) {
        if (a.found == null) { of(src).value = a; return }
        likedThere.await()
        turn.withLock {
            withContext(Dispatchers.Default) { merge(ytmFirst != null, src, a.found) }
            of(src).value = a
        }
    }

    /** [put] for a part of an answer, off the main thread already. */
    fun putPart(src: Source, a: Answer) {
        // (left out while the liked songs are still looked for: the whole answer follows)
        if (!likedThere.isCompleted) return
        merge(ytmFirst != null, src, a.found)
        of(src).value = a
    }

    /** One kind's own list from YouTube Music has come. */
    suspend fun putKind(f: Found) = turn.withLock {
        withContext(Dispatchers.Default) { merge(ytmFirst != null, Source.YTM, f) }
        kindList = f
    }

    private fun merge(ytmFirst: Boolean, src: Source? = null, f: Found? = null, likes: LikedFound? = liked) {
        SearchMerge.of(likes?.lists.orEmpty() + SearchPlan.order(SearchMerge.SHOWN, ytmFirst).mapNotNull { s -> (if (s == src) f else of(s).value?.found)?.songs })
    }

    /** Spotify was waited for long enough: [search] shows YouTube Music's rows, and what Spotify brings comes after them. */
    suspend fun lead(search: String) = turn.withLock {
        withContext(Dispatchers.Default) { merge(ytmFirst = true) }
        ytmFirst = search
    }

    /** Another scope's answers are not this one's. */
    fun scoped(scope: SearchScope) { if (of != scope) { if (of != null) forget(); of = scope } }

    /** [src]'s account is gone, or another one's: nothing it answered stays, and it is asked again as it is now. */
    fun gone(src: Source) {
        of(src).value = null
        if (src == Source.YTM) kindList = null
        again++
    }

    fun forget() {
        terms = emptyList()
        kindList = null
        ytmFirst = null
        liked = null
        for (s in Source.entries) of(s).value = null
    }
}

/**
 * Asks for the term in the field for as long as the page is up. Draws nothing, and is composed by itself for each
 * letter; the page's list reads [SearchAnswers].
 */
@Composable
internal fun SearchLoads(m: BrowseModel, s: SearchState, scope: SearchScope, sections: () -> List<Source>) {
    val from = sections()
    val got = s.answers
    val q = s.text.trim()
    val sent = q.isNotEmpty() && !s.typing
    // suggestions after 120ms; Enter or a pick searches (C6)
    PageEffect(got, q, sent) {
        if (q.isEmpty() || sent) return@PageEffect
        delay(120)
        val low = q.lowercase()
        val instant = s.history().filter { it.lowercase().contains(low) }.take(3)
        got.terms = instant
        val remote = withContext(Dispatchers.IO) { SearchState.suggest(q) }
        got.terms = (instant + remote).distinct().take(7)
        if (got.terms.isNotEmpty()) SearchTrace.suggested()
    }
    if (q.isEmpty()) return
    if (LocalSongPick.current == null) LikedLoad(m, got, q, scope, from, s.run)
    // (S3: YouTube Music beside Spotify only follows it)
    val follows = Source.SPOTIFY in from && Source.YTM in from
    for (src in from) key(scope, src) {
        when (src) {
            Source.LOCAL -> LocalLoad(m, got, q, sent)
            Source.SPOTIFY -> SpotifyLoad(m, got, q, sent, s.run)
            Source.YTM -> YtmLoad(got, q, sent, s.run, s.kind, follows)
        }
        Seen(m, got.of(src).value, src, q, sent)
    }
    if (follows && sent) Patience(got, q, s.searched)
    // (no network: asked again by itself once there is one, and only then)
    val off = sent && from.any { got.of(it).value?.off == true }
    val ctx = LocalContext.current
    PageEffect(off, got.again) {
        if (!off) return@PageEffect
        while (!Online.there(ctx)) delay(Online.LOOK_MS)
        delay(Online.SETTLE_MS)
        got.again++
    }
}

/**
 * YouTube Music's answer is there and Spotify's is not: it is waited for [SearchPlan.PATIENCE_MS] more (the two take about
 * as long, and a page that is led now by one and now by the other would look different at each search), and not at all
 * once it failed. After that YouTube Music leads this search, also when Spotify's answer comes later.
 */
@Composable
private fun Patience(got: SearchAnswers, q: String, search: String) {
    val y = got.of(Source.YTM).value?.found
    val sp = got.of(Source.SPOTIFY).value
    val wait = when {
        y == null || y.q != q || y.empty || got.ytmFirst == search -> null
        sp?.failed != null -> 0L
        sp == null || (sp.asking && (sp.found == null || sp.old)) -> SearchPlan.PATIENCE_MS
        else -> null
    }
    PageEffect(search, wait) { if (wait != null) { delay(wait); got.lead(search) } }
}

/** What comes of rows being on the page: the times (S0), and the ✓ of Spotify's songs. */
@Composable
private fun Seen(m: BrowseModel, a: Answer?, src: Source, q: String, sent: Boolean) {
    val f = a?.found ?: return
    PageEffect(f, sent) {
        if (a.old || f.empty) return@PageEffect
        if (!sent) SearchTrace.previewed(src) else if (f.q == q) SearchTrace.shown(src)
        if (src == Source.SPOTIFY && f.songs.isNotEmpty()) m.liked.check(f.songs.take(if (sent) Int.MAX_VALUE else SearchUi.PICK_SONGS).map { it.item.id })
    }
}

/**
 * The liked songs: at once, off the main thread, and before any source's rows ([SearchAnswers.put] waits for them). Looked
 * for once for a term: a like given or taken back on the page moves no row of it.
 */
@Composable
private fun LikedLoad(m: BrowseModel, got: SearchAnswers, q: String, scope: SearchScope, from: List<Source>, run: Int) {
    val looks = remember(got, q, scope, from, run) { got.expect(q, from) }
    LaunchedEffect(got, q, scope, from, run) {
        if (looks) got.putLiked(load { SearchLiked.of(m, q, from) }.getOrElse { LikedFound(q, from) })
    }
}

/** This device's songs: at once, no wait (nothing is asked over the network), off the main thread (search speed plan R10). */
@Composable
private fun LocalLoad(m: BrowseModel, got: SearchAnswers, q: String, sent: Boolean) {
    val to = got.of(Source.LOCAL)
    val lib = m.local
    if (lib == null) { LaunchedEffect(q) { to.value = Answer(Found(q), sent = sent) }; return }
    val st by lib.state.collectAsState()
    LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
    LaunchedEffect(st.songs, st.loaded, q, sent) {
        val rows = lib.find(st.songs, q)
        got.put(Source.LOCAL, if (rows.isEmpty() && st.permitted && !st.loaded) Answer(null, asking = true) else Answer(Found.ofLocal(q, rows), sent = sent))
    }
}

/**
 * Spotify: the letters' answer once, [SearchPeek.WAIT_MS] after the last key, and not while [SearchPeek.ENOUGH] rows
 * kept for fewer letters fit; a search sent asks the same address ([SearchState.PATH]), so an answer the letters had is
 * its too. What is kept for the term, or fits of a shorter one, is on the page before anything is asked (R2). A search
 * that Spotify asked to wait for is asked again when the wait ends.
 */
@Composable
private fun SpotifyLoad(m: BrowseModel, got: SearchAnswers, q: String, sent: Boolean, run: Int) {
    val to = got.of(Source.SPOTIFY)
    val logged = m.loggedIn()
    val sp = m.spotify
    val ctx = LocalContext.current
    PageEffect(q, sent, run, got.again, logged) {
        if (!logged) { to.value = Answer(null, sent = sent, failed = SearchFailure(SearchProblem.SIGN_IN).takeIf { sent }); return@PageEffect }
        val path = path(q)
        val before = to.value ?: Answer(null)
        val mine = before.found?.takeIf { it.q == q && it.whole && before.sent }
        val own = mine ?: withContext(Dispatchers.IO) { kept(sp, q, disk = sent) }
        if (own != null) got.put(Source.SPOTIFY, Answer(own, sent = sent, kept = mine != null && before.kept))
        if (!sent) {
            if (own == null) {
                val fits = withContext(Dispatchers.IO) { narrowed(sp, q) }
                val asks = SearchPeek.asks(q)
                got.put(Source.SPOTIFY, if (fits != null) Answer(fits, asking = asks && fits.size < SearchPeek.ENOUGH) else before.waiting(q, asks, forSent = false))
                if (!asks || (fits != null && fits.size >= SearchPeek.ENOUGH)) return@PageEffect
            }
            delay(if (sp.webNow(path)) SearchPeek.WAIT_MS else SearchPeek.WAIT_DEVELOPER_MS)
            // (not while Spotify asks to wait; a preview that failed shows nothing, the search sent with Enter says why)
            val r = if (sp.browseWaitMs() > 0) null else asks(Source.SPOTIFY) { Found.ofSpotify(q, sp.get(path)) }.getOrNull()
            if (r != null || own == null) got.put(Source.SPOTIFY, Answer(r))
            return@PageEffect
        }
        if (own == null) to.value = before.waiting(q, asking = true, forSent = true)
        while (true) {
            sp.pageLoads.incrementAndGet()
            val old = java.util.concurrent.atomic.AtomicBoolean()
            val r = try { asks(Source.SPOTIFY) { Found.ofSpotify(q, sp.getSent(path) { old.set(true) }) } } finally { sp.pageLoads.decrementAndGet() }
            val off = (r.isFailure || old.get()) && !Online.there(ctx)
            if (r.isFailure || old.get()) SearchTrace.failed(Source.SPOTIFY)
            r.getOrNull()?.let { got.put(Source.SPOTIFY, Answer(it, sent = true, kept = old.get(), off = off)); return@PageEffect }
            val f = failedOf(r.exceptionOrNull()!!, sp)
            val why = SearchPlan.problem(f.code, f.reason, m.loggedIn()).let { if (it == SearchProblem.FAILED && off) SearchProblem.OFFLINE else it }
            if (own != null) got.put(Source.SPOTIFY, Answer(own, sent = true, kept = true, off = off))
            else to.value = Answer(null, sent = true, failed = SearchFailure(why, f.code, f.waitMs), off = why == SearchProblem.OFFLINE)
            if (!f.waiting) return@PageEffect
            delay(maxOf(f.waitMs, 5_000L) + 500)
        }
    }
}

private fun path(q: String) = SearchState.PATH + SpotifyBrowse.enc(q)

/** [work] off the main thread; its failure is a value, a cancelled wait is not. */
private suspend fun <T> load(work: () -> T): Result<T> = withContext(Dispatchers.IO) { runCatching(work).onFailure { if (it is CancellationException) throw it } }

/** [load] of a question to [src]; one that is given up, since something else is looked for by now, is counted. */
private suspend fun <T> asks(src: Source, work: () -> T): Result<T> =
    try { load(work) } catch (e: CancellationException) { SearchTrace.dropped(src); throw e }

/** Spotify's kept answer for just [q]: in memory, and with [disk] what is saved. Nothing is sent. */
private fun kept(spotify: SpotifyBrowse, q: String, disk: Boolean): Found? {
    val read = { Found.ofSpotify(q, spotify.get(path(q))) }
    return runCatching { spotify.fromMemory(read) }.getOrNull() ?: if (disk) runCatching { spotify.fromSaved(read) }.getOrNull()?.takeUnless { it.empty } else null
}

/**
 * Search speed plan R3: the rows of a kept answer for fewer of [q]'s letters that still fit: of the longest that has
 * [SearchPeek.ENOUGH], else of the longest that has any. From memory only.
 */
private fun narrowed(spotify: SpotifyBrowse, q: String): Found? {
    var few: Found? = null
    for (t in SearchPeek.shorter(q)) {
        val f = kept(spotify, t, disk = false)?.fitting(q) ?: continue
        if (f.size >= SearchPeek.ENOUGH) return f
        if (few == null && f.size > 0) few = f
    }
    return few
}

/** The songs read from a search's albums' pages, by the search's words (not read twice for one term). */
private val albumRows = SearchPeek.Memo<List<YtmItem>>()
/** One kind's rows, by the kind and the search's words. */
internal val kindRows = SearchPeek.Memo<List<YtmItem>>()
/** Whether the kept answers were asked signed in: an account's search is another answer than a signed-out one. */
@Volatile internal var keptSignedIn: Boolean? = null
/** An account's answers go with it ([YtmAuth.whenGone]). */
internal fun forgetYtmSearches() { SearchPeek.ytm.clear(); albumRows.clear(); kindRows.clear() }

/**
 * YouTube Music: the letters' answer signed out, [SearchPeek.WAIT_MS] after the last key; a search sent takes that one
 * ([SearchPeek.ytm]) or asks. What the first of its two requests brings is drawn at once (R4). [follows]: beside Spotify
 * (S3) it is asked for a search sent only, the typing list is full without it and its letters' answers hold no songs;
 * and only its whole answer is shown, the first half's songs change places when the other comes. With a kind picked, that kind's own list too (b106, user 12-13 "빗코드 검색결과도 참고": one filtered search a kind).
 */
@Composable
private fun YtmLoad(got: SearchAnswers, q: String, sent: Boolean, run: Int, kind: SearchKind?, follows: Boolean) {
    val to = got.of(Source.YTM)
    val signedIn = YtmAuth.account.collectAsState().value != null
    val ctx = LocalContext.current
    PageEffect(q, sent, run, got.again, signedIn, follows) {
        if (keptSignedIn != signedIn) { if (keptSignedIn != null) forgetYtmSearches(); keptSignedIn = signedIn }
        if (follows && !sent) { to.value = null; return@PageEffect }
        val before = to.value ?: Answer(null)
        val own = SearchPeek.ytm.get(q)
        val asks = own == null && (sent || SearchPeek.asks(q))
        if (own != null) got.put(Source.YTM, Answer(Found.ofYtm(q, own), sent = sent, asking = sent && ytmRows(own).isEmpty() && own.albums.isNotEmpty()))
        else {
            val fits = if (sent) null else SearchPeek.shorter(q).firstNotNullOfOrNull { t -> SearchPeek.ytm.get(t)?.let { Found.ofYtm(t, it).fitting(q) }?.takeIf { it.songs.isNotEmpty() || it.videos.isNotEmpty() } }
            got.put(Source.YTM, if (fits != null) Answer(fits, asking = asks) else before.waiting(q, asks, forSent = sent))
            if (!asks) return@PageEffect
            if (!sent) delay(SearchPeek.WAIT_MS)
        }
        val r = asks(Source.YTM) {
            val catalog = ytmFor(sent)
            val whole = own ?: catalog.search(q) { p -> if (!follows && isActive && ytmRows(p).isNotEmpty()) got.putPart(Source.YTM, Answer(Found.ofYtm(q, p, whole = false), asking = true, sent = sent)) }.also { SearchPeek.ytm.put(q, it) }
            // (2.8.2, user 12-13 "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴": an answer without one song or
            // video row still has the albums, and their pages their songs: a search sent lists those)
            val rows = ytmRows(whole).ifEmpty { if (!sent || whole.albums.isEmpty()) emptyList() else albumRows.get(q) ?: catalog.albumSongs(whole, q).also { albumRows.put(q, it) } }
            Found.ofYtm(q, whole, rows)
        }
        val off = r.isFailure && sent && !Online.there(ctx)
        if (r.isFailure && sent) SearchTrace.failed(Source.YTM)
        got.put(Source.YTM, r.fold({ Answer(it, sent = sent) }, { Answer(null, sent = sent, failed = SearchFailure(if (off) SearchProblem.OFFLINE else SearchProblem.FAILED).takeIf { sent }, off = off) }))
    }
    val params = when (kind) {
        SearchKind.SONGS -> YtmCatalog.PARAMS_SONGS
        SearchKind.VIDEOS -> YtmCatalog.PARAMS_VIDEOS
        SearchKind.ALBUMS -> YtmCatalog.PARAMS_ALBUMS
        SearchKind.ARTISTS -> YtmCatalog.PARAMS_ARTISTS
        else -> null
    }
    // (its rows come after the whole answer's of that kind, so nothing on the page changes place)
    val known = to.value?.found?.takeIf { sent && it.q == q && it.whole }
    PageEffect(q, sent, run, got.again, signedIn, kind, known) {
        got.kindList = null
        if (!sent || kind == null || params == null || known == null) return@PageEffect
        val k = kind.name + "\n" + q
        val r = load { kindRows.get(k) ?: ytmFor(true).searchList(q, params).also { kindRows.put(k, it) } }
        got.putKind(Found.ofYtmKind(q, kind, known.of(kind), r.getOrDefault(emptyList()).take(KIND_ROWS)))
    }
}

private const val KIND_ROWS = 30
private val signedOut by lazy { YtmCatalog(UrlHttp) }
/** YouTube Music as it is asked for a search sent (the account's), and for letters typed (tests answer themselves). */
@Volatile internal var ytmFor: (sent: Boolean) -> YtmCatalog = { if (it) Ytm.catalog else signedOut }

/** What a tap on a result does. [ytm]: the songs tapped from YouTube Music, one term's. */
internal class SearchTaps(private val m: BrowseModel, private val a: BrowseActions, private val s: SearchState) {
    val ytm = YtmTaps(m, a)

    /** A row: a song plays, of its sources the first in line, that source's others after it; anything else opens. A term being typed goes to the recent ones. */
    fun tap(row: Hit) {
        val h = row.plays
        if (s.typing) s.keep(s.text)
        val q = h.queue
        when {
            q == null || h.kind == null -> m.openItem(h.item, a)
            // (a grey row says "재생 불가"; the tap says why, and plays no other song in its place)
            h.src == Source.SPOTIFY && SearchParts.cant(m, h.item.uri) -> m.menu.say(if (com.oneuibook.siren.next.ytm.YtmFallback.on(m.prefs)) R.string.search_cant_play_both else R.string.search_cant_play)
            h.src == Source.LOCAL -> a.playLocal(q.items.map { it.id }, h.at)
            h.src == Source.SPOTIFY -> a.playUris(q.items.map { it.uri }, h.at)
            else -> ytm.play(q.ytm, h.at)
        }
    }

    /**
     * The top result's 재생 and 셔플: a song plays as its row would; an artist, album or playlist plays whole. Its songs
     * are read (as its page reads them) only where they are needed: to shuffle them, and for YouTube Music.
     */
    fun play(h: Hit, shuffle: Boolean) {
        val it = h.item
        if (h.queue != null && h.kind != null) { tap(h); return }
        if (h.src == Source.SPOTIFY && !shuffle) { a.playContext(it.uri, null, emptyList(), 0); return }
        m.ui.launch {
            val songs = load { if (h.src == Source.YTM) (YtmPages.kept(it.uri) ?: YtmPages.load(it)).songs else if (it.isArtist) ArtistLoad.top(m.spotify, it) else DetailLoad.tracks(m.spotify, it) }
                .getOrDefault(emptyList())
            when {
                songs.isEmpty() -> m.menu.say(R.string.load_failed)
                h.src == Source.YTM -> songs.map { x -> Ytm.ytmItem(x) }.let { l -> a.playYtm(if (shuffle) l.shuffled() else l, 0, it.uri, it.title) }
                else -> a.playUris(SongPart.shuffled(songs), 0)
            }
        }
    }

    fun retry() { s.answers.again++ }

    /** [h]'s own source's page of it. */
    internal fun open(h: Hit) = m.openItem(h.item, a)
    internal fun choose(h: Hit, rows: List<MenuEntry>) { m.menu.choosing = ItemMenu.Choice(h.item.title, h.item.subtitle, h.item.image, rows) }
}
