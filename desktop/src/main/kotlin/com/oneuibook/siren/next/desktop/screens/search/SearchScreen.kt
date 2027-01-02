package com.oneuibook.siren.next.desktop.screens.search

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.LocalSongPick
import com.oneuibook.siren.next.browse.SearchAsk
import com.oneuibook.siren.next.browse.SearchAvail
import com.oneuibook.siren.next.browse.SearchKind
import com.oneuibook.siren.next.browse.SearchLoads
import com.oneuibook.siren.next.browse.SearchPage
import com.oneuibook.siren.next.browse.SearchParts
import com.oneuibook.siren.next.browse.SearchPlan
import com.oneuibook.siren.next.browse.SearchTaps
import com.oneuibook.siren.next.browse.SearchUi
import com.oneuibook.siren.next.browse.Skeleton
import com.oneuibook.siren.next.browse.TableFrame
import com.oneuibook.siren.next.browse.count
import com.oneuibook.siren.next.browse.rememberTableTop
import com.oneuibook.siren.next.browse.songs
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PageTitle
import com.oneuibook.siren.next.desktop.design.ScrollPage
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
/**
 * What is searched for in the window's upper row: where it is looked for and which kind, then by what is typed ([SearchUi], the phone's
 * own rules) the recent terms and the genres; the suggested terms beside the first songs; or the top result beside the songs, with the
 * albums, artists and playlists in shelves under them. "노래" alone is a table.
 */
@Composable
internal fun SearchScreen(app: PcApp, a: BrowseActions, w: Float, foot: Float) {
    val m = app.browse
    // (songs being picked for a shared playlist: the page with their ticks)
    if (LocalSongPick.current != null) { SearchPage(m, a, PaddingValues(bottom = foot.dp)); return }
    val s = m.search
    val liked = m.checks.collectAsState()
    val scope = s.scope(m.mode)
    val got = s.answers
    remember(scope) { got.scoped(scope) }
    val device by app.folders.state.collectAsState()
    val ytmIn = YtmAuth.account.collectAsState().value != null
    val sections: () -> List<Source> = { SearchPlan.sections(scope, SearchAvail(local = device.permitted, spotify = m.loggedIn(), ytm = ytmIn)) }
    SearchLoads(m, s, scope, sections)
    val room = w - 2 * Sizes.EDGE
    val cols = if (room >= THREE) 3 else if (room >= TWO) 2 else 1
    val ui by remember(s, scope, cols, ytmIn) {
        derivedStateOf {
            val q = s.text.trim()
            val ask = SearchAsk(q, sent = q.isNotEmpty() && !s.typing, scope, SearchPlan.order(sections(), got.ytmFirst == s.searched), s.kind, false, cols)
            SearchUi.of(ask, got.terms, ytmIn, got.kindList, got.liked) { got.of(it).value }
        }
    }
    val taps = remember(s) { mutableStateOf(SearchTaps(m, a, s)) }
    val list = rememberLazyListState()
    // (another term, scope, kind or shape starts at the top; a page opened from here comes back to where it was)
    var top by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(list, taps) {
        snapshotFlow { ui.let { "${it.ask.scope.key} ${it.view} ${it.kind} ${it.ask.q}" } }.collect { k ->
            if (k != top) { if (top.isNotEmpty()) { list.requestScrollToItem(0); taps.value = SearchTaps(m, a, s) }; top = k }
        }
    }
    val u = ui
    val use = SearchUse(app, a, room, u, taps.value)
    val songs = u.takeIf { it.view == SearchUi.View.RESULTS && it.kind == SearchKind.SONGS }?.rows?.takeIf { it.isNotEmpty() }
    val table = songs?.let { SearchParts.table(m, a, it, taps.value, liked, list) }
    val title = u.ask.q.ifEmpty { stringResource(R.string.search) }
    val head: LazyListScope.() -> Unit = {
        if (System.getenv("AU") != null) item(key = "boxed") { use.Boxed(s, title) } else {
        item(key = "title") { PageTitle(title) }
        item(key = "filters") { use.Filters(s) } }
    }
    if (table != null) {
        TableFrame(rememberTableTop(table, title), list, foot.dp, 0) {
            table.t.count(this) { head(); item(key = "gap") { Spacer(Modifier.height(10.dp)) }; songs(table) }
            if (u.songBones > 0) item(key = "bones") { Skeleton.TableRows(u.songBones, table.cols.side) }
            use.failed(this)
        }
        return
    }
    ScrollPage(list, wash = 0) {
        head()
        when (u.view) {
            // (no genres where Spotify isn't searched: its tiles are Spotify searches)
            SearchUi.View.EMPTY -> use.begin(s, m.genreCovers.takeIf { SearchPlan.genres(scope) }, this)
            SearchUi.View.NO_SOURCE -> item(key = "none") { Note(stringResource(R.string.pc_search_none), Modifier.padding(horizontal = Sizes.EDGE.dp, vertical = 18.dp)) }
            SearchUi.View.LIST -> use.typed(s, this)
            SearchUi.View.RESULTS -> use.results(s, this)
        }
    }
}

/** Two and three columns beside each other, dp of the page between its sides. */
private const val TWO = 560f
private const val THREE = 1000f

internal const val TAG_SEARCH_SCOPE = "pc_search_scope"
internal const val TAG_SEARCH_KIND = "pc_search_kind"
internal const val TAG_SEARCH_TERM = "pc_search_term"
internal const val TAG_SEARCH_ROW = "pc_search_row"
internal const val TAG_SEARCH_TOP = "pc_search_top"
