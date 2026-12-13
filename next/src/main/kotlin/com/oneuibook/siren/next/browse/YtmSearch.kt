package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The search page's YouTube Music chip (integration 12-11): YouTube Music's songs and videos for the term, read signed
 * out ([YtmCatalog]). A tapped row plays from YouTube Music itself (user 12-12 "직접받기": its stream, by this phone's
 * player, the list's songs after it as the queue, [com.oneuibook.siren.next.ytm.YtmStream]); when YouTube gives no
 * playable stream for it, the same song from this phone or Spotify plays instead ([YtmHandoff]), and when neither has
 * it the row says why. Nothing signs in to YouTube.
 */

/** The row type of a YouTube Music song in the search list (no song menu: it is not a Spotify or phone song). */
const val YTM_ROW = "ytm_track"
const val TAG_YTM_NOTE = "ytm_note"
/** The line under a signed-out search that came without songs. */
const val TAG_YTM_SIGN_IN = "ytm_sign_in"

private sealed interface YtmLoad {
    data object Loading : YtmLoad
    data class Ok(val songs: List<YtmItem>, val all: YtmSearch = YtmSearch()) : YtmLoad
    data object Failed : YtmLoad
}

/** What a tapped row is doing: being looked for, or why nothing played. */
private sealed interface YtmRowState {
    data object Opening : YtmRowState
    data object Finding : YtmRowState
    data class Missing(val why: YtmHandoff.Miss) : YtmRowState
}

/** The songs read from a search's albums' pages, by the search's words (not read twice for one term). */
private val albumRows = SearchPeek.Memo<List<YtmItem>>()
/** Whether the kept answers were asked signed in: an account's search is another answer than a signed-out one. */
@Volatile internal var keptSignedIn: Boolean? = null

/** The songs to list: the top result when it is a song or video, then songs, then videos, each once. */
internal fun ytmRows(r: YtmSearch): List<YtmItem> =
    (listOfNotNull(r.top?.takeIf { it.playable }) + r.songs + r.videos).distinctBy { it.id }

@Composable
internal fun YtmSearchResults(m: BrowseModel, a: BrowseActions, q: String, max: Int) {
    val ctx = LocalContext.current
    val catalog = Ytm.catalog
    var again by remember { mutableStateOf(0) }
    var got by remember(q) { mutableStateOf<YtmLoad>(YtmLoad.Loading) }
    val signedIn = com.oneuibook.siren.next.ytm.YtmAuth.account.collectAsState().value != null
    LaunchedEffect(q, again, signedIn) {
        if (keptSignedIn != signedIn) { if (keptSignedIn != null) { SearchPeek.ytm.clear(); albumRows.clear() }; keptSignedIn = signedIn }
        got = YtmLoad.Loading
        got = withContext(Dispatchers.IO) {
            try {
                // (the live preview's answer for this term, when it has one: not asked twice, b83 round item 2)
                val r = SearchPeek.ytm.get(q) ?: catalog.search(q).also { SearchPeek.ytm.put(q, it) }
                // (2.8.2, user 12-13 "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴": an answer without one
                // song or video row still has the albums, and their pages their songs: those are listed)
                val rows = ytmRows(r).ifEmpty { if (r.albums.isEmpty()) emptyList() else albumRows.get(q) ?: catalog.albumSongs(r, q).also { albumRows.put(q, it) } }
                YtmLoad.Ok(rows, r)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e // the term changed or the page left: not a failed search, so no "search failed" line
            } catch (e: Exception) {
                YtmLoad.Failed
            }
        }
    }
    val rows = remember(q) { mutableStateMapOf<String, YtmRowState>() }
    val scope = rememberCoroutineScope()
    when (val g = got) {
        YtmLoad.Loading -> Skeleton.TrackRows(8)
        YtmLoad.Failed -> Box(Modifier.pressable(Press.ROW, { again++ })) {
            Caption(ctx.getString(R.string.ytm_search_failed) + " · " + ctx.getString(R.string.retry))
        }
        is YtmLoad.Ok -> {
            if (g.songs.isEmpty() && g.all.artists.isEmpty() && g.all.albums.isEmpty() && g.all.playlists.isEmpty()) { Caption(ctx.getString(R.string.no_results)); return }
            Column {
                // (b106, user 12-13 with a signed-in phone's page: "검색하면 나오는구만", the songs still not seen. They were
                // there, 20 of them, under the three rails and off a phone's first screen. Songs first, as Spotify's
                // results are; the rails after them)
                if (g.songs.isNotEmpty()) {
                    SectionTitle(ctx.getString(R.string.songs))
                    Box(Modifier.testTag(TAG_YTM_NOTE)) { Caption(ctx.getString(R.string.ytm_search_note)) }
                }
                val shown = g.songs.take(minOf(max, 30))
                shown.forEachIndexed { i, s ->
                    val row = BrowseItem(YTM_ROW, s.id, "ytm:" + s.id, s.title, s.subtitle.ifEmpty { s.artist }, s.thumb.ifEmpty { null },
                        durationMs = s.durationMs, artistName = s.artist)
                    TrackRow(row, false, {
                        if (rows[s.id] == YtmRowState.Finding || rows[s.id] == YtmRowState.Opening) return@TrackRow
                        rows[s.id] = YtmRowState.Opening
                        val signedIn = m.loggedIn()
                        val local = m.local?.state?.value?.takeIf { it.permitted && it.loaded }?.songs
                            ?.map { YtmHandoff.Candidate(it.trackId.value, it.title, it.artist, it.durationMs) }
                        scope.launch {
                            // (the address asked once here; the player takes the remembered one)
                            val direct = withContext(Dispatchers.IO) { runCatching { YtmStream.resolve(s.id) }.getOrNull() }
                            if (direct != null) { rows.remove(s.id); a.playYtm(shown, i); return@launch }
                            rows[s.id] = YtmRowState.Finding
                            val r = withContext(Dispatchers.IO) {
                                YtmHandoff.find(s, local, signedIn, { text -> spotifyTracks(m, text) }, { t1, a1, t2, a2 -> UnifiedPlaylists.sameSong(t1, a1, t2, a2) })
                            }
                            when (r) {
                                is YtmHandoff.Result.Local -> { rows.remove(s.id); a.playLocal(listOf(r.id), 0) }
                                is YtmHandoff.Result.Spotify -> { rows.remove(s.id); a.playUris(listOf(r.uri), 0) }
                                is YtmHandoff.Result.Missing -> rows[s.id] = YtmRowState.Missing(r.why)
                            }
                        }
                    })
                    when (val st = rows[s.id]) {
                        YtmRowState.Opening -> Caption(ctx.getString(R.string.ytm_opening))
                        YtmRowState.Finding -> Caption(ctx.getString(R.string.ytm_finding))
                        is YtmRowState.Missing -> Caption(ctx.getString(missText(st.why)))
                        null -> {}
                    }
                }
                // (an answer without one song, signed out: on the user's phone YouTube Music gave a signed-out search
                // no song row at all and a signed-in one twenty, self test 12-13 15:50)
                if (g.songs.isEmpty() && !signedIn) Box(Modifier.testTag(TAG_YTM_SIGN_IN)) { Caption(ctx.getString(R.string.ytm_search_sign_in)) }
                // (YTM pages: the term's artists, albums and playlists open their YouTube Music pages, as Spotify's do)
                ResultRail(ctx.getString(R.string.artists), g.all.artists.map { YtmPages.related(it) }, m, a)
                ResultRail(ctx.getString(R.string.albums), g.all.albums.map { YtmPages.release(it, false).copy(subtitle = it.subtitle) }, m, a)
                ResultRail(ctx.getString(R.string.playlists), g.all.playlists.map { Ytm.item(it) }, m, a)
            }
        }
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

private fun missText(why: YtmHandoff.Miss): Int = when (why) {
    YtmHandoff.Miss.NOT_A_SONG -> R.string.ytm_miss_not_song
    YtmHandoff.Miss.NOT_FOUND -> R.string.ytm_miss_not_found
    YtmHandoff.Miss.SIGNED_OUT -> R.string.ytm_miss_signed_out
    YtmHandoff.Miss.SPOTIFY_FAILED -> R.string.ytm_miss_failed
}
