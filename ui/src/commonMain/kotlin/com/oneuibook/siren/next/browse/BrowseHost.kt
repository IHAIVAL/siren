package com.oneuibook.siren.next.browse

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.rememberDeferredTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.ui.LocalMenus
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.look.glassSource
import com.oneuibook.siren.next.settings.Ground
import dev.chrisbanes.haze.rememberHazeState
import java.io.File

/**
 * The browse side as one composable for the shell's pages pane: the current tab's page stack (each tab keeps its own,
 * its root kept alive while hidden), back to close a page, the account popup over it. [padding]: room the shell's bars
 * take at the bottom. [accent]: Settings' accent colour.
 */
@Composable
internal fun BrowseHost(
    m: BrowseModel,
    a: BrowseActions,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(),
    accent: Color? = null,
    /** The playing cover's colours (main, second, vivid) for the page wash; empty: none. */
    cover: List<Int> = emptyList(),
    /** false: the shell draws [ItemSheets] itself, over the player too (the plateau's ＋ and ⋮). */
    sheets: Boolean = true,
    /** true while the pages are under the player, or it is on its way over them: what moves on them by itself (home's glow, the playing song's bars) holds. */
    paused: () -> Boolean = { false },
    /** The player stands open over all of the pages (true), or is shut (false); null on its way: they stay as they are ([PageFlow.beneath]). */
    beneath: () -> Boolean? = { false },
    /** [padding] as the search page has it, whose bar is never folded. */
    search: PaddingValues = padding,
    /** Where the search field has a pill of its own at the foot of the search tab's pages (beside the standing bar): they end behind it. */
    field: PillPlace? = null,
    /** The pages stand as a card on the ground, beside the library's column ([CardsFrame], [PageTurn]). null: no column. */
    card: PageCard? = null,
) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { if (Images.dir == null) Images.dir = File(ctx.cacheDir, "browse_img") }
    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val rgb by m.app.rgb.collectAsState()
    val dark = m.app.dark(isSystemInDarkTheme()).also { theme.length }
    val look = Look(dark, accent ?: m.app.accent(ctx, dark, accentKey, m.coverAccent).also { rgb.hashCode() })
    val holder = rememberSaveableStateHolder()
    val wash = rememberWash(if (Ground.now == Ground.COLOUR) cover else emptyList(), dark) { Ground.strength / Ground.FULL.toFloat() }
    // (the playing cover as the ground: in its colours)
    m.cards.Tell(wash, look, m.ground.takeIf { Ground.now == Ground.PICTURE })
    val itemMenu: (BrowseItem) -> Unit = remember(m) { { m.menu.open(it) } }
    CompositionLocalProvider(LocalLook provides look, LocalItemMenu provides itemMenu, LocalTileGrow provides m.grow, LocalHomeWash provides wash) {
        val stack = m.stack()
        // (b32, user "화면 전환될때마다 홈화면 1프레임씩 뜸": the page was looked up in the stack as it is NOW, so after a
        // pop the page still fading out had no route left and drew the tab's first page, home, for its whole exit;
        // the route is part of what is shown, so a leaving page stays itself)
        val key = Shown(m.tab, stack.size, stack.lastOrNull())
        // (3.15.0: a page opened from a tile grows out of it and goes back into it, [TileGrow]; while a finger swipes
        // back, the page under it is made ready behind the one on top, which stays the one shown. 3.16.1: a page is made
        // ready before its way starts, [PageFlow])
        val flow = remember(m) { PageFlow(key, m.grow).also { m.flow = it } }
        flow.hz = LocalView.current.display?.refreshRate?.takeIf { it >= 30f } ?: 60f
        flow.paused = paused
        flow.beside = card != null
        flow.want(key)
        flow.keep(if (stack.isEmpty()) null else Shown(m.tab, stack.size - 1, stack.getOrNull(stack.size - 2)))
        LaunchedEffect(flow, beneath) { snapshotFlow(beneath).collect { b -> if (b != null) flow.beneath = b } }
        LaunchedEffect(flow.making) { flow.made() }
        LaunchedEffect(flow.missing) { flow.fill() }
        LaunchedEffect(m.grow.ways) { m.grow.look() }
        val ui = rememberCoroutineScope()
        val peek = remember(flow) { BackPeek(m, flow, ui) }
        // (2.5.1 A-1: home's glow brightens and dims slowly while home's own page is showing and the wash is on)
        val homeShown = m.tab == Tab.HOME && stack.isEmpty()
        val shown by rememberUpdatedState(homeShown)
        val home = remember { Shown(Tab.HOME, 0, null) }
        val breath = rememberWashBreath { shown && !paused() && flow.stands(home) && wash.seen }
        // (a menu or a sheet over the pages takes Back itself, whichever of them was put on the screen last; so does the
        // player standing open over all of them)
        val over by remember(beneath) { derivedStateOf { beneath() == true } }
        com.oneuibook.siren.next.ui.Own { PeekingBackHandler(peek, enabled = !over && LocalMenus.current?.open != true && (stack.isNotEmpty() || m.accountOpen || m.tab == Tab.SEARCH)) {
            m.grow.asks()
            when {
                m.accountOpen -> m.accountOpen = false
                // (the search field's page: Back closes the sources' menu, then drops the picked kind (S2), then leaves
                // search as its ✕ does, old onExitSearch)
                stack.isEmpty() && m.tab == Tab.SEARCH && m.backFirst?.invoke() != true -> if (!m.search.back()) m.closeSearch()
                // (b32, user "가사에서 뒤로 가기 하고 싶은데 설정만 뒤로 가짐")
                else -> if (m.backFirst?.invoke() != true) m.back()
            }
            peek.done()
        } }
        // (user 12-13 "공용플리 직접 곡추가": while songs are picked for a shared playlist, the search tab's rows are check
        // boxes, its pages leave room at the foot for the pick bar, and the bar is the bottom bar's glass over them)
        val pick = m.songPick?.takeIf { m.tab == Tab.SEARCH }
        val pickBack = rememberHazeState()
        // (the field's pill is there on the search page alone)
        val low = field != null && m.searching
        val searchPad = remember(search, field) { if (field == null) search else FootPadding(search) { field.room().dp } }
        val pagePad = remember(searchPad, pick == null) { if (pick == null) searchPad else FootPadding(searchPad) { searchPad.calculateBottomPadding() + SongPick.ROOM_DP.dp } }
        // (the pages opened from the results while songs are picked: the pick bar's room, and none for the field)
        val pickPad = remember(padding, pick == null) { if (pick == null) padding else FootPadding(padding) { padding.calculateBottomPadding() + SongPick.ROOM_DP.dp } }
        val pane = remember(m) { { m.grow.pane } }
        Box(modifier) {
            val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)
            val pages = rememberDeferredTransition(flow.state, "pages")
            LaunchedEffect(pages.currentState, pages.targetState, flow.peeked) { if (flow.still) flow.rest() }
            // (begun anew as the way starts: after the way's own clock, whose frames it goes by)
            LaunchedEffect(flow.busy, flow.still) { flow.land() }
            DisposableEffect(flow) { onDispose { flow.left() } }
            // (the playing cover, in a layer of its own: as one goes over into the next this is all that is drawn)
            if (Ground.now == Ground.PICTURE) Spacer(Modifier.fillMaxSize().testTag(TAG_GROUND).then(if (pick != null) Modifier.glassSource(pickBack) else Modifier).graphicsLayer { }.ground(m.ground, dark, pane))
            pages.AnimatedContent(Modifier.fillMaxSize().keysTo { !m.accountOpen }.onPlaced { m.grow.pane = it }.then(if (pick != null) Modifier.glassSource(pickBack) else Modifier), transitionSpec = {
                val forward = targetState.tab == initialState.tab && targetState.depth > initialState.depth
                val back = targetState.tab == initialState.tab && targetState.depth < initialState.depth
                val z = flow.height(targetState)
                // (which page is let go of is [PageFlow]'s to say, not the way's)
                val stay = ExitTransition.KeepUntilTransitionsFinished
                // (a page being made ready stands where it will be; how it comes is chosen when it does)
                val waits = targetState == flow.state.pendingTargetState
                if (flow.beside || waits || m.grow.rises(initialState, targetState) || m.grow.rises(targetState, initialState)) ContentTransform(EnterTransition.None, stay, z, null)
                else when {
                    forward -> (slideInHorizontally(tween(350, easing = ease)) { it / 4 } + fadeIn(tween(250))) togetherWith fadeOut(tween(200)) + stay
                    back -> fadeIn(tween(250)) togetherWith slideOutHorizontally(tween(300, easing = ease)) { it / 4 } + fadeOut(tween(200)) + stay
                    else -> fadeIn(tween(180)) togetherWith fadeOut(tween(120)) + stay
                }.apply { targetContentZIndex = z }
            }) { me -> val ground = m.groundOf(me); GrownPage(m.grow, flow, me, pages, ground) { OnGround(ground, look, flow, me, pane) {
                val (tab, depth, route) = me
                @Suppress("NAME_SHADOWING") val padding = whileSeen(if (tab == Tab.SEARCH && route == null) pagePad else if (tab == Tab.SEARCH || field == null) pickPad else padding)
                // the wash behind home and explore, and every page opened from explore (old AlbumTint / Page.albumWash)
                val washed = tab == Tab.EXPLORE || (tab == Tab.HOME && route == null)
                val t0 = FrameStats.begin(if (route == null) "root.compose" else "page.compose")
                holder.SaveableStateProvider("$tab/$depth/${route?.hashCode() ?: 0}") { CompositionLocalProvider(LocalWash provides if (washed) rememberPageWash(wash) else null, LocalWashBreath provides if (tab == Tab.HOME && route == null) breath else null,
                    LocalCardGlass provides (tab == Tab.HOME && route == null), LocalSongPick provides if (tab == Tab.SEARCH) pick else null,
                    LocalCardFoot provides card?.ends, LocalPillPlace provides (field?.takeIf { tab == Tab.SEARCH && route == null } ?: LocalPillPlace.current)) {
                    // (내 기기 음악: its own home, explore, library and lists, old `if (LocalMusic.on()) localHome(p)`)
                    val local = m.source == com.oneuibook.siren.next.state.Source.LOCAL && m.local != null
                    // (every source as one, docs/UNIFIED_MODE_PLAN.md U4–U5: its own home, explore, library and lists)
                    val all = m.unified
                    // (YouTube Music, docs/YTM_MODE.md: the library and its list tabs read the signed-in account)
                    val ytm = m.source == com.oneuibook.siren.next.state.Source.YTM
                    fun lib(kind: String) = if (all) UnifiedPages.KIND + kind else YtmLibraryPages.kindFor(m.source, kind)
                    if (route == null && all && tab == Tab.HOME) UnifiedHomePage(m, a, padding)
                    else if (route == null && all && tab == Tab.EXPLORE) UnifiedExplore.Page(m, a, padding)
                    else if (route == null && local && LocalPages.root(tab) != null) LocalPages.Root(m, a, tab, padding)
                    // (YouTube Music: its own home feed and explore page, user 12-12 "유튜브 뮤직 메인 소스")
                    else if (route == null && ytm && YtmHome.root(tab) != null) YtmHome.Root(m, a, tab, padding)
                    else if (route == null) when (tab) {
                        Tab.HOME -> HomePage(m, a, padding, m.refresh)
                        Tab.EXPLORE -> ExplorePage(m, a, padding, m.refresh)
                        Tab.LIBRARY -> if (all) UnifiedLibraryRoot(m, a, padding) else if (ytm) YtmLibraryRoot(m, a, padding) else LibraryPage(m, a, padding, m.refresh)
                        Tab.SEARCH -> SearchPage(m, a, padding)
                        Tab.SONGS -> ListingPage(m, a, Route.Listing(stringResource(R.string.lib_liked), lib("liked")), padding, root = true)
                        Tab.PLAYLISTS -> ListingPage(m, a, Route.Listing(stringResource(R.string.lib_playlists), lib("playlists")), padding, root = true)
                        Tab.ALBUMS -> ListingPage(m, a, Route.Listing(stringResource(R.string.lib_albums), lib("albums")), padding, root = true)
                        Tab.ARTISTS -> ListingPage(m, a, Route.Listing(stringResource(R.string.lib_artists), lib("artists")), padding, root = true)
                        Tab.SHARED -> SharedListPage(m, a, padding, root = true)
                        Tab.RECAP -> RecapPage(m, a, Route.Recap(m.source != com.oneuibook.siren.next.state.Source.SPOTIFY), padding, root = true)
                        Tab.SETTINGS -> com.oneuibook.siren.next.settings.SettingsPage(m, a, "main", padding, root = true)
                        Tab.PREVIEW -> com.oneuibook.siren.next.preview.PreviewPage(m, a, padding, root = true)
                    } else Page(m, a, route, padding)
                } }
                FrameStats.end(if (route == null) "root.compose" else "page.compose", t0)
            } } }
            if (card != null) CardsFrame(m.cards, card, look)
            if (pick != null) PickBar(pick, pickBack, cover.takeIf { it.size >= 2 },
                Modifier.align(Alignment.BottomCenter).pageStart(LocalPageHead.current).padding((if (low) searchPad else padding).let { p -> remember(p) { FootPadding(PaddingValues(horizontal = 12.dp)) { p.calculateBottomPadding() + 10.dp } } }),
                onAdd = { m.finishPick() }, onCancel = { m.closeSearch() })
            AccountPopup(m, a)
            if (sheets) ItemSheets(m, a)
        }
    }
}

internal const val TAG_GROUND = "pages_ground"

/** What the pages' pane shows: the tab, how deep, and the page itself ([route] null: the tab's first page). */
internal data class Shown(val tab: Tab, val depth: Int, val route: Route?)

@Composable
internal fun Page(m: BrowseModel, a: BrowseActions, r: Route, padding: PaddingValues) {
    when (r) {
        is Route.Detail -> {
            // (Spotify's copy of a shared playlist opens the shared playlist itself, [SharedPages.sharedOf])
            val shared = androidx.compose.runtime.remember(r.item.uri) {
                SharedPages.sharedOf(r.item, { id -> m.sync?.appPlaylistOf(id) }, { id -> m.playlists?.get(id) != null })
            }
            if (shared != null) SharedDetailPage(m, a, shared, padding)
            else PageWash(r.item.bigImage ?: r.item.image, Ground.now != Ground.NONE) {
                if (com.oneuibook.siren.next.local.LocalLibrary.isLocal(r.item)) LocalListPage(m, a, r.item, padding) else DetailPage(m, a, r.item, padding)
            }
        }
        // (the artist page has its own colour instead of the wash, ARTIST_PAGE_PLAN C2)
        is Route.Artist -> ArtistPage(m, a, r.item, padding)
        is Route.Listing -> when {
            r.kind.startsWith(LocalPages.KIND) -> LocalPages.Listing(m, a, r, padding, root = false)
            r.kind.startsWith(YtmHome.KIND) -> YtmHome.Listing(m, a, r, padding)
            else -> ListingPage(m, a, r, padding)
        }
        is Route.Releases -> ReleasesPage(m, a, r, padding)
        is Route.Recap -> RecapPage(m, a, r, padding)
        // (the rows remember what they show: made again when another device changed it; not that of the devices, where a code is typed)
        is Route.Settings -> key(if (r.page == "link") 0 else m.looked) { com.oneuibook.siren.next.settings.SettingsPage(m, a, r.page, padding) }
        is Route.Shared -> if (r.id == null) SharedListPage(m, a, padding) else SharedDetailPage(m, a, r.id, padding)
        is Route.Recent -> RecentAllPage(m, padding)
        is Route.Preview -> com.oneuibook.siren.next.preview.PreviewPage(m, a, padding)
    }
}
