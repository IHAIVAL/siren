package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmHandoff
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmSearch
import com.oneuibook.siren.next.ytm.YtmStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The search page's YouTube Music chip (integration 12-11): YouTube Music's songs and videos for the term, read signed
 * out ([YtmCatalog]). A tapped row plays from YouTube Music itself (user 12-12 "직접받기": its stream, by this phone's
 * player, the list's songs after it as the queue, [com.oneuibook.siren.next.ytm.YtmStream]); when YouTube gives no
 * playable stream for it, the same song from this phone or Spotify plays instead ([YtmHandoff]), and when neither has
 * it the row says why. Nothing signs in to YouTube.
 */

/** The row type of a YouTube Music song or video in the search list (its menu: [ItemMenu.isYtmSong]). */
const val YTM_ROW = "ytm_track"
const val TAG_YTM_NOTE = "ytm_note"
/** The line under a signed-out search that came without songs. */
const val TAG_YTM_SIGN_IN = "ytm_sign_in"

/**
 * YouTube Music's own kinds of a search (b106, user 12-13 "빗코드 검색결과도 참고": BitChord's All / Songs / Videos /
 * Albums / Artists; its way, one filtered search a kind). Shown where YouTube Music alone is searched.
 */
enum class YtmTab(val label: Int, val params: String?) {
    ALL(R.string.search_all, null),
    SONGS(R.string.songs, com.oneuibook.siren.next.ytm.YtmCatalog.PARAMS_SONGS),
    VIDEOS(R.string.ytm_videos, com.oneuibook.siren.next.ytm.YtmCatalog.PARAMS_VIDEOS),
    ALBUMS(R.string.albums, com.oneuibook.siren.next.ytm.YtmCatalog.PARAMS_ALBUMS),
    ARTISTS(R.string.artists, com.oneuibook.siren.next.ytm.YtmCatalog.PARAMS_ARTISTS),
}

const val TAG_YTM_TABS = "ytm_tabs"
const val TAG_YTM_VIDEO = "ytm_video_row"

/** The kind picked last: kept over the searches that follow. */
internal val ytmTab = mutableStateOf(YtmTab.ALL)

private sealed interface YtmLoad {
    data object Loading : YtmLoad
    /** [songs] and [videos] of the whole answer [all], or one kind's [list]. */
    data class Ok(val songs: List<YtmItem> = emptyList(), val videos: List<YtmItem> = emptyList(), val all: YtmSearch = YtmSearch(),
                  val list: List<YtmItem> = emptyList()) : YtmLoad
    data object Failed : YtmLoad
}

private fun okOf(rows: List<YtmItem>, r: YtmSearch) = YtmLoad.Ok(ytmSongs(rows), ytmVideos(rows), r)

/** A tapped row whose stream did not come: its song is looked for elsewhere, or why nothing played. */
internal sealed interface YtmRowState {
    data object Finding : YtmRowState
    data class Missing(val why: YtmHandoff.Miss) : YtmRowState
}

/** The songs read from a search's albums' pages, by the search's words (not read twice for one term). */
private val albumRows = SearchPeek.Memo<List<YtmItem>>()
/** One kind's rows, by the kind and the search's words. */
internal val kindRows = SearchPeek.Memo<List<YtmItem>>()
/** Whether the kept answers were asked signed in: an account's search is another answer than a signed-out one. */
@Volatile internal var keptSignedIn: Boolean? = null

/** The songs to list: the top result when it is a song or video, then songs, then videos, each once. */
internal fun ytmRows(r: YtmSearch): List<YtmItem> =
    (listOfNotNull(r.top?.takeIf { it.playable }) + r.songs + r.videos).distinctBy { it.id }

/**
 * The answer's songs apart from its videos (user 12-13 "똑같은 괴꽃 검색시 뜨는 정보 차이": uploads' lyric videos and covers
 * stood above the song in one list named 노래).
 */
internal fun ytmSongs(rows: List<YtmItem>): List<YtmItem> = rows.filterNot { it.isVideo }

/** The videos, the artist's own first, each group in YouTube Music's order. */
internal fun ytmVideos(rows: List<YtmItem>): List<YtmItem> = rows.filter { it.isVideo }.let { v -> v.filter { it.official } + v.filterNot { it.official } }

private val LENGTH = Regex("^\\d{1,2}(:\\d{2}){1,2}$")

/**
 * A video row's second line: who put it up and how often it was seen ("ひとり時間 • 조회수 45만회"), without the kind word
 * YouTube Music puts first ("동영상 • …") and without the length, which has its own place at the row's end.
 */
internal fun ytmVideoLine(subtitle: String, artist: String): String {
    var parts = subtitle.split('•').map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isNotEmpty() && LENGTH.matches(parts.last())) parts = parts.dropLast(1)
    val at = if (artist.isEmpty()) -1 else parts.indexOf(artist)
    if (at > 0) parts = parts.drop(at)
    return parts.joinToString(" • ").ifEmpty { artist }
}

/** A row's length as "3:49", "" when YouTube Music gave none. */
internal fun ytmLength(x: YtmItem): String {
    if (x.durationMs > 0) { val s = x.durationMs / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
    return x.subtitle.split('•').map { it.trim() }.lastOrNull { LENGTH.matches(it) }.orEmpty()
}

/** A YouTube Music song or video as a list's row, with what its menu needs (its album and artist pages). */
internal fun ytmRow(s: YtmItem): BrowseItem = BrowseItem(YTM_ROW, s.id, "ytm:" + s.id, s.title, s.subtitle.ifEmpty { s.artist }, s.thumb.ifEmpty { null },
    durationMs = s.durationMs, albumUri = s.albumId, albumName = s.album, artistUri = s.artistId, artistName = s.artist)

/**
 * Tapped YouTube Music songs of one list, and what each row says when its stream does not come ([YtmTapNote]).
 *
 * Search speed plan R5: the tapped song is [BrowseModel.opening] from the tap on, so its row wears the playing mark and
 * the music bar shows its title and cover while its address is asked for; what played plays on until then. The last
 * song tapped is the one that plays. The work is the model's, not the page's: a page left meanwhile changes nothing.
 */
@Stable
internal class YtmTaps(private val m: BrowseModel, private val a: BrowseActions) {
    internal val rows = mutableStateMapOf<String, YtmRowState>()

    /** The [i]-th of [list] plays, the list's others after it. */
    fun play(list: List<YtmItem>, i: Int) {
        val s = list[i]
        if (rows[s.id] == YtmRowState.Finding || m.opening?.id == s.id) return
        rows.remove(s.id)
        m.opening = s
        SearchTrace.tapped(s.id)
        val spotifyIn = m.loggedIn()
        val local = m.local?.state?.value?.takeIf { it.permitted && it.loaded }?.songs
            ?.map { YtmHandoff.Candidate(it.trackId.value, it.title, it.artist, it.durationMs) }
        m.ui.launch {
            // (the address asked once here; the player takes the remembered one)
            val direct = withContext(Dispatchers.IO) { runCatching { YtmStream.resolve(s.id) }.getOrNull() }
            // (another song was picked meanwhile: that one plays)
            if (m.opening !== s) return@launch
            if (direct != null) {
                a.playYtm(list, i)
                // (the player's own song takes the mark over, [BrowseModel.opened]; one it refused does not keep it)
                delay(OPENED_MS)
                if (m.opening === s) m.opening = null
                return@launch
            }
            m.opening = null
            rows[s.id] = YtmRowState.Finding
            val r = withContext(Dispatchers.IO) {
                YtmHandoff.find(s, local, spotifyIn, { text -> spotifyTracks(m, text) }, { t1, a1, t2, a2 -> UnifiedPlaylists.sameSong(t1, a1, t2, a2) })
            }
            // (nothing plays over a song picked while the same one was looked for elsewhere)
            val stale = m.opening != null
            when (r) {
                is YtmHandoff.Result.Local -> { rows.remove(s.id); if (!stale) a.playLocal(listOf(r.id), 0) }
                is YtmHandoff.Result.Spotify -> { rows.remove(s.id); if (!stale) a.playUris(listOf(r.uri), 0) }
                is YtmHandoff.Result.Missing -> rows[s.id] = YtmRowState.Missing(r.why)
            }
        }
    }

    private companion object { const val OPENED_MS = 3_000L }
}

/** Under a tapped row: what is being done for it, or why nothing played. */
@Composable
internal fun YtmTapNote(taps: YtmTaps, id: String) {
    val ctx = LocalContext.current
    when (val st = taps.rows[id]) {
        YtmRowState.Finding -> Caption(ctx.getString(R.string.ytm_finding))
        is YtmRowState.Missing -> Caption(ctx.getString(missText(st.why)))
        null -> {}
    }
}

/** [tabs]: with the kinds' picker above (YouTube Music searched alone). */
@Composable
internal fun YtmSearchResults(m: BrowseModel, a: BrowseActions, q: String, max: Int, tabs: Boolean = false) {
    val ctx = LocalContext.current
    val catalog = Ytm.catalog
    var again by remember { mutableStateOf(0) }
    val tab = if (tabs) ytmTab.value else YtmTab.ALL
    var got by remember(q, tab) { mutableStateOf<YtmLoad>(YtmLoad.Loading) }
    val signedIn = com.oneuibook.siren.next.ytm.YtmAuth.account.collectAsState().value != null
    LaunchedEffect(q, again, signedIn, tab) {
        if (keptSignedIn != signedIn) { if (keptSignedIn != null) { SearchPeek.ytm.clear(); albumRows.clear(); kindRows.clear() }; keptSignedIn = signedIn }
        got = YtmLoad.Loading
        got = withContext(Dispatchers.IO) {
            try {
                if (tab != YtmTab.ALL) {
                    val k = tab.name + "\n" + q
                    return@withContext YtmLoad.Ok(list = kindRows.get(k) ?: catalog.searchList(q, tab.params).also { kindRows.put(k, it) })
                }
                // (the live preview's answer for this term, when it has one: not asked twice, b83 round item 2)
                // (R4: what the first of its two requests brings is drawn at once, the whole answer when it has come)
                val here = kotlin.coroutines.coroutineContext
                val r = SearchPeek.ytm.get(q) ?: catalog.search(q) { p -> if (here.isActive && ytmRows(p).isNotEmpty()) got = okOf(ytmRows(p), p) }.also { SearchPeek.ytm.put(q, it) }
                // (2.8.2, user 12-13 "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴": an answer without one
                // song or video row still has the albums, and their pages their songs: those are listed)
                val rows = ytmRows(r).ifEmpty { if (r.albums.isEmpty()) emptyList() else albumRows.get(q) ?: catalog.albumSongs(r, q).also { albumRows.put(q, it) } }
                okOf(rows, r)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e // the term changed or the page left: not a failed search, so no "search failed" line
            } catch (e: Exception) {
                YtmLoad.Failed
            }
        }
    }
    if (got is YtmLoad.Ok) LaunchedEffect(Unit) { SearchTrace.shown(com.oneuibook.siren.next.state.Source.YTM) }
    val menu = LocalItemMenu.current
    val taps = remember(q) { YtmTaps(m, a) }

    @Composable
    fun Songs(list: List<YtmItem>) = list.forEachIndexed { i, s ->
        val row = ytmRow(s)
        TrackRow(row, false, { taps.play(list, i) }, onMore = menu?.let { f -> { f(row) } })
        YtmTapNote(taps, s.id)
    }

    @Composable
    fun Videos(list: List<YtmItem>) = list.forEachIndexed { i, s ->
        val row = ytmRow(s)
        YtmVideoRow(row, ytmVideoLine(s.subtitle, s.artist), ytmLength(s), { taps.play(list, i) }, menu?.let { f -> { f(row) } })
        YtmTapNote(taps, s.id)
    }

    Column {
        if (tabs) {
            val all = YtmTab.entries.toList()
            SegmentedPicker(all.map { ctx.getString(it.label) }, all.indexOf(tab),
                Modifier.testTag(TAG_YTM_TABS).padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, top = 6.dp, bottom = 4.dp).fillMaxWidth()) { ytmTab.value = all[it] }
        }
        when (val g = got) {
            YtmLoad.Loading -> Skeleton.TrackRows(8)
            YtmLoad.Failed -> Box(Modifier.pressable(Press.ROW, { again++ })) {
                Caption(ctx.getString(R.string.ytm_search_failed) + " · " + ctx.getString(R.string.retry))
            }
            is YtmLoad.Ok -> when (tab) {
                YtmTab.ALL -> {
                    if (g.songs.isEmpty() && g.videos.isEmpty() && g.all.artists.isEmpty() && g.all.albums.isEmpty() && g.all.playlists.isEmpty()) { Caption(ctx.getString(R.string.no_results)); return@Column }
                    // (b106, user 12-13 with a signed-in phone's page: "검색하면 나오는구만", the songs still not seen. They were
                    // there, 20 of them, under the three rails and off a phone's first screen. Songs first, as Spotify's
                    // results are; then the videos, by themselves; the rails after them)
                    if (g.songs.isNotEmpty() || g.videos.isNotEmpty()) Box(Modifier.testTag(TAG_YTM_NOTE)) { Caption(ctx.getString(R.string.ytm_search_note)) }
                    // (with the kinds' picker a kind's whole list is one tap away: the first few of each here)
                    val nSongs = minOf(max, if (tabs) 8 else 30)
                    if (g.songs.isNotEmpty()) {
                        SectionTitle(ctx.getString(R.string.songs))
                        Songs(g.songs.take(nSongs))
                        if (tabs && g.songs.size > nSongs) ShowAll(ctx.getString(R.string.show_all)) { ytmTab.value = YtmTab.SONGS }
                    }
                    val nVideos = minOf(max, if (tabs) 5 else 3)
                    // (songs picked for a shared playlist: the term's videos are listed whole under the results, [PickVideos])
                    if (g.videos.isNotEmpty() && LocalSongPick.current == null) {
                        SectionTitle(ctx.getString(R.string.ytm_videos))
                        Videos(g.videos.take(nVideos))
                        if (tabs && g.videos.size > nVideos) ShowAll(ctx.getString(R.string.show_all)) { ytmTab.value = YtmTab.VIDEOS }
                    }
                    // (an answer without one song, signed out: on the user's phone YouTube Music gave a signed-out search
                    // no song row at all and a signed-in one twenty, self test 12-13 15:50)
                    if (g.songs.isEmpty() && g.videos.isEmpty() && !signedIn) Box(Modifier.testTag(TAG_YTM_SIGN_IN)) { Caption(ctx.getString(R.string.ytm_search_sign_in)) }
                    // (YTM pages: the term's artists, albums and playlists open their YouTube Music pages, as Spotify's do)
                    ResultRail(ctx.getString(R.string.artists), g.all.artists.map { YtmPages.related(it) }, m, a)
                    ResultRail(ctx.getString(R.string.albums), g.all.albums.map { YtmPages.release(it, false).copy(subtitle = it.subtitle) }, m, a)
                    ResultRail(ctx.getString(R.string.playlists), g.all.playlists.map { Ytm.item(it) }, m, a)
                }
                else -> {
                    val list = g.list.filter { x -> when (tab) {
                        YtmTab.ALBUMS -> x.kind == com.oneuibook.siren.next.ytm.YtmKind.ALBUM
                        YtmTab.ARTISTS -> x.kind == com.oneuibook.siren.next.ytm.YtmKind.ARTIST
                        else -> x.playable
                    } }
                    if (list.isEmpty()) {
                        Caption(ctx.getString(R.string.no_results))
                        if (!signedIn && (tab == YtmTab.SONGS || tab == YtmTab.VIDEOS)) Box(Modifier.testTag(TAG_YTM_SIGN_IN)) { Caption(ctx.getString(R.string.ytm_search_sign_in)) }
                        return@Column
                    }
                    when (tab) {
                        YtmTab.SONGS -> Songs(list.take(30))
                        // (the Videos filter's rows are videos whatever their type says; the artist's own first)
                        YtmTab.VIDEOS -> Videos((list.filter { it.official } + list.filterNot { it.official }).take(30))
                        YtmTab.ALBUMS -> list.take(30).forEach { x -> val it = YtmPages.release(x, false).copy(subtitle = x.subtitle); EntityRow(it, round = false) { m.openItem(it, a) } }
                        else -> list.take(30).forEach { x -> val it = YtmPages.related(x); EntityRow(it, round = true) { m.openItem(it, a) } }
                    }
                }
            }
        }
    }
}

/**
 * A video's row (user 12-13 "빗코드 검색결과도 참고"): its 16:9 picture, the title, who put it up, the length at the end,
 * then its menu. The playing one wears the bars over its picture, its title in the accent, as a song's row does.
 */
@Composable
internal fun YtmVideoRow(it: BrowseItem, line: String, length: String, onClick: () -> Unit, onMore: (() -> Unit)?) {
    // (songs picked for a shared playlist: a video checks as a song's row does)
    if (LocalSongPick.current != null) { TrackRow(it, false, onClick); return }
    val look = LocalLook.current
    val now = LocalNowPlaying.current
    val active = now?.matches(it) == true
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().testTag(TAG_YTM_VIDEO).pressable(Press.ROW, onClick, onLong = onMore)
        .padding(start = 20.dp, end = if (onMore != null) 10.dp else 20.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box(Modifier.size(96.dp, 54.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
            // (YouTube's own 16:9 picture of the video, 320×180: the row's listed one may be a square cut)
            Art(com.oneuibook.siren.next.ytm.YtmArt.wide(it.id) ?: it.image, Modifier.size(96.dp, 54.dp), shape, px = 320)
            if (active) {
                Box(Modifier.size(96.dp, 54.dp).background(androidx.compose.ui.graphics.Color(0x73000000), shape))
                PlayingBars(now!!.playing, androidx.compose.ui.graphics.Color.White, Modifier.size(46.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            androidx.compose.foundation.text.BasicText(it.title, style = Type.rowTitle.copy(color = if (active) look.accent else look.text), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            androidx.compose.foundation.text.BasicText(line, Modifier.padding(top = 3.5.dp), style = Type.rowSub.copy(color = look.text2), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        if (length.isNotEmpty()) androidx.compose.foundation.text.BasicText(length, style = Type.rowSub.copy(color = look.text2), maxLines = 1)
        if (onMore != null) Icon(BIcon.MORE, look.text2, Modifier.size(40.dp).pressable(Press.ICON, onMore), size = 18f)
    }
}

/** Spotify's tracks for a search text (the same request as a shared playlist's stand-in, SirenApp.findOnSpotify). */
private fun spotifyTracks(m: BrowseModel, text: String): List<YtmHandoff.Candidate> {
    val a = m.spotify.get("/search?type=track&limit=10&q=" + SpotifyBrowse.enc(text)).optJSONObject("tracks")?.optJSONArray("items")
        ?: return emptyList()
    return (0 until a.length()).mapNotNull { i ->
        Items.item(a.optJSONObject(i))?.let { YtmHandoff.Candidate(it.uri, it.title, it.subtitle, it.durationMs) }
    }
}

internal fun missText(why: YtmHandoff.Miss): Int = when (why) {
    YtmHandoff.Miss.NOT_A_SONG -> R.string.ytm_miss_not_song
    YtmHandoff.Miss.NOT_FOUND -> R.string.ytm_miss_not_found
    YtmHandoff.Miss.SIGNED_OUT -> R.string.ytm_miss_signed_out
    YtmHandoff.Miss.SPOTIFY_FAILED -> R.string.ytm_miss_failed
}
