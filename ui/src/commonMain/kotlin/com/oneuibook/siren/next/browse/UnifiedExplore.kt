package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 통합 모드's explore: every source's in one page (3.16.0), or one source's explore page, picked by the chips over it; the last one picked is kept. */
object UnifiedExplore {
    // (another name than before 전체 was there: what was picked then was picked without it)
    private const val PREF = "uexplore_pick"
    private const val ALL = "all"
    const val TAG_SOURCES = "explore_sources"
    const val TAG_AGAIN = "explore_again"
    /** A page narrower than this has no room for the words of "새로 추천" beside the chips. */
    private const val WORDS_DP = 400f

    fun sources(m: BrowseModel): List<Source> = listOf(Source.SPOTIFY, Source.YTM, Source.LOCAL).filter { it != Source.LOCAL || m.local != null }

    /** The source to show: the one picked last; null: all of them, as before one is picked. */
    fun source(m: BrowseModel): Source? = Source.ofPrefix(m.prefs.getString(PREF, null).orEmpty())?.takeIf { it in sources(m) }

    fun pick(m: BrowseModel, s: Source?) = m.prefs.edit().putString(PREF, s?.prefix ?: ALL).apply()

    @Composable
    fun Page(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
        var now by remember { mutableStateOf(source(m)) }
        val head: ExploreHead = { again -> Sources(sources(m), now, { now = it; pick(m, it) }, again) }
        // (each source's page stays where it was scrolled to)
        rememberSaveableStateHolder().SaveableStateProvider(now?.prefix ?: ALL) {
            when (now) {
                null -> Whole(m, a, padding, head)
                Source.SPOTIFY -> ExplorePage(m, a, padding, m.refresh, head)
                Source.YTM -> YtmHome.Explore(m, a, padding, head)
                Source.LOCAL -> LocalPages.Explore(m, a, padding, head)
            }
        }
    }

    /**
     * Every source's (docs/UNIFIED_GAPS_PLAN.md 3.3): YouTube Music's moods and genres (asked for once a day), the charts
     * and the new music of the home, the phone's genres and folders. Spotify's developer API is asked nothing.
     */
    @Composable
    private fun Whole(m: BrowseModel, a: BrowseActions, padding: PaddingValues, head: ExploreHead) {
        val ctx = LocalContext.current
        val home = m.unifiedHome
        val sq = rememberRailDp()
        val tile = ExploreRows.shelfDp(rememberWin().w).dp
        var again by remember { mutableIntStateOf(0) }
        val account by YtmAuth.account.collectAsState()
        val moods = YtmHome.rememberMoods(again)
        val news = YtmHome.rememberNewMusic(again)
        val who = "${m.loggedIn()}|${account?.name ?: "-"}"
        val fresh = rememberRow(m, home.exploreNewKept, who, listOf(again, news.feed)) { home.picks.newMusic(news.feed) }
        var mine by remember { mutableStateOf(false) }
        PageEffect(again) { val any = withContext(Dispatchers.IO) { RecapStore.recent(ctx, 1).isNotEmpty() }; whenLanded { mine = any } }
        val lib = m.local
        val songs = lib?.state?.collectAsState()?.value
        PageEffect(Unit) { if (songs?.loaded == false) lib.load() }
        val by = if (lib == null) null else LocalShelves.remembered(lib)
        val genres = remember(songs?.songs, by) { by?.let { LocalShelves.genres(songs?.songs.orEmpty(), it) }.orEmpty() }
        val folders = remember(songs?.songs, by) { by?.let { LocalShelves.folders(songs?.songs.orEmpty(), it) }.orEmpty() }
        PageFrame(stringResource(R.string.tab_explore), padding, avatar = { AccountButton(m) }, onRefresh = { YtmHome.askAgain(); again++ }) {
            item(key = "head") { head(null) }
            var n = 0
            if (moods.loading) { val k = ++n; item(key = "moods0") { MoodsHead(stringResource(R.string.ytm_moods), k) { Rail(List(6) { it }, tile, ExploreRows.GAP_DP) { _, _ -> CoverCard(null, tile, null) } } } }
            moods.feed?.groups.orEmpty().filter { it.second.isNotEmpty() }.forEachIndexed { i, (title, links) ->
                val k = ++n
                item(key = "moods$i") { MoodsHead(title.ifEmpty { stringResource(R.string.ytm_moods) }, k) { YtmHome.MoodTiles(m, links, tile) } }
            }
            val charts = ++n
            item(key = "charts") { RankingsRow(m, UnifiedRow.RANKINGS.title, charts, mine, sq) }
            val shown = if (news.loading && fresh.isNullOrEmpty()) null else fresh
            if (shown?.isEmpty() != true) { val k = ++n; item(key = "new") { MarkedRail(m, a, UnifiedRow.NEW_MUSIC.title, k, shown, sq) } }
            if (genres.isNotEmpty()) { val k = ++n; item(key = "genres") { LocalShelves.GenresRow(m, R.string.exp_device_genres, k, genres, tile) } }
            if (folders.isNotEmpty()) { val k = ++n; item(key = "folders") { LocalShelves.FoldersRow(m, R.string.exp_device_folders, k, folders, sq) } }
        }
    }

    @Composable
    private fun MoodsHead(title: String, number: Int, tiles: @Composable () -> Unit) = Column(Modifier.testTag(TAG_YTM_MOODS)) {
        SectionTitle(title, number, mark = Source.YTM)
        tiles()
    }

    @Composable
    private fun Sources(all: List<Source>, now: Source?, pick: (Source?) -> Unit, again: (() -> Unit)?) {
        // (beside the player four chips are wider than the page: the row moves, and shows the last one when that is picked)
        val at = rememberScrollState()
        LaunchedEffect(at.maxValue) { if (now != null && now == all.last() && at.maxValue in 1 until Int.MAX_VALUE) at.scrollTo(at.maxValue) }
        Row(Modifier.fillMaxWidth().testTag(TAG_SOURCES).padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(at), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.search_all), now == null) { pick(null) }
                for (s in all) Chip(stringResource(when (s) {
                    Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm; Source.LOCAL -> R.string.nav_source_local
                }), s == now) { pick(s) }
            }
            if (again == null) return@Row
            Box(Modifier.padding(start = 8.dp).testTag(TAG_AGAIN)) {
                if (LocalPageW.current >= WORDS_DP) RefreshChip(again)
                else {
                    val look = LocalLook.current
                    val name = stringResource(R.string.exp_refresh)
                    Box(Modifier.size(30.dp).semantics { contentDescription = name }.pressable(Press.BUTTON, again).background(look.chip, SquircleShape), contentAlignment = Alignment.Center) {
                        Icon(BIcon.REPEAT, look.accent, Modifier.size(16.dp), size = 14f)
                    }
                }
            }
        }
    }
}
