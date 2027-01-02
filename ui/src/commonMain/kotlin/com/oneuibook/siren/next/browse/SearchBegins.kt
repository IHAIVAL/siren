package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ytm.YtmAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The rows under an empty search field ([SearchPlan.begin]): explore's and home's own, with what those read already. A row
 * is read once it is on the screen, and takes no room while nothing is in it.
 */
internal object SearchBegins {
    const val TAG = "search_begin_"

    @Composable
    fun Row(m: BrowseModel, a: BrowseActions, b: SearchPlan.Begin) = Column(Modifier.testTag(TAG + b.name)) {
        val tile = ExploreRows.shelfDp(rememberWin().w).dp
        when (b) {
            SearchPlan.Begin.MOODS -> YtmHome.rememberMoods(0).feed?.groups.orEmpty().filter { it.second.isNotEmpty() }.forEach { (title, links) ->
                SectionTitle(title.ifEmpty { stringResource(R.string.ytm_moods) }, mark = com.oneuibook.siren.next.state.Source.YTM)
                YtmHome.MoodTiles(m, links, tile)
            }
            SearchPlan.Begin.NEW -> {
                val feed = YtmHome.rememberNewMusic(0).feed
                Covers(m, a, UnifiedRow.NEW_MUSIC.title, feed) { m.unifiedHome.picks.newMusic(feed) }
            }
            SearchPlan.Begin.ARTISTS -> {
                val ctx = LocalContext.current
                Covers(m, a, UnifiedRow.LIKELY.title, null) { m.unifiedHome.picks.artists(ctx, FeedPicks.NONE, ask = false) }
            }
            SearchPlan.Begin.FILE_GENRES, SearchPlan.Begin.FILE_FOLDERS -> Files(m, b, tile)
        }
    }

    /** What the kept answers give of [load], for the accounts there are now. */
    @Composable
    private fun Covers(m: BrowseModel, a: BrowseActions, title: Int, key: Any?, load: () -> List<BrowseItem>) {
        val who = YtmAuth.account.collectAsState().value?.name to (m.refresh >= 0 && m.loggedIn())
        var l by remember(who) { mutableStateOf<List<BrowseItem>>(emptyList()) }
        LaunchedEffect(who, key) { l = withContext(Dispatchers.IO) { runCatching { m.spotify.fromSaved(load) }.getOrDefault(emptyList()) } }
        if (l.isNotEmpty()) MarkedRail(m, a, title, 0, l, rememberRailDp())
    }

    @Composable
    private fun Files(m: BrowseModel, b: SearchPlan.Begin, tile: androidx.compose.ui.unit.Dp) {
        val lib = m.local ?: return
        val st by lib.state.collectAsState()
        LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
        val by = LocalShelves.remembered(lib) ?: return
        val l = remember(st.songs, by) { if (b == SearchPlan.Begin.FILE_GENRES) LocalShelves.genres(st.songs, by) else LocalShelves.folders(st.songs, by) }
        if (l.isEmpty()) return
        if (b == SearchPlan.Begin.FILE_GENRES) LocalShelves.GenresRow(m, R.string.exp_device_genres, 0, l, tile)
        else LocalShelves.FoldersRow(m, R.string.exp_device_folders, 0, l, rememberRailDp())
    }
}
