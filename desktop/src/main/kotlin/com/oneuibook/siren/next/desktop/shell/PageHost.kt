package com.oneuibook.siren.next.desktop.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.ExploreFit
import com.oneuibook.siren.next.browse.ExplorePage
import com.oneuibook.siren.next.browse.LocalExploreFit
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.Keeps
import com.oneuibook.siren.next.browse.LocalBrowseActions
import com.oneuibook.siren.next.browse.LocalItemMenu
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalNowPlaying
import com.oneuibook.siren.next.browse.LocalPageHead
import com.oneuibook.siren.next.browse.LocalPageW
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.LocalSheetGround
import com.oneuibook.siren.next.browse.LocalSongPick
import com.oneuibook.siren.next.browse.LocalWash
import com.oneuibook.siren.next.browse.Page
import com.oneuibook.siren.next.browse.PageHead
import com.oneuibook.siren.next.browse.PickBar
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Shown
import com.oneuibook.siren.next.browse.SongPick
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedExplore
import com.oneuibook.siren.next.browse.YtmHome
import com.oneuibook.siren.next.browse.nowPlaying
import com.oneuibook.siren.next.browse.rememberWash
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.screens.home.HomeScreen
import com.oneuibook.siren.next.desktop.screens.library.LibraryScreen
import com.oneuibook.siren.next.desktop.screens.library.route
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.desktop.screens.pc.ThisPcScreen
import com.oneuibook.siren.next.desktop.screens.preview.PreviewScreen
import com.oneuibook.siren.next.desktop.screens.search.SearchScreen
import com.oneuibook.siren.next.desktop.screens.settings.FEEDBACK
import com.oneuibook.siren.next.desktop.screens.settings.FeedbackPage
import com.oneuibook.siren.next.desktop.screens.settings.KEYS
import com.oneuibook.siren.next.desktop.screens.settings.KeysPage
import com.oneuibook.siren.next.desktop.screens.settings.LICENSE
import com.oneuibook.siren.next.desktop.screens.settings.LicenseText
import com.oneuibook.siren.next.desktop.screens.settings.NEWS
import com.oneuibook.siren.next.desktop.screens.settings.NewsPage
import com.oneuibook.siren.next.desktop.screens.settings.SettingsScreen
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ytm.YtmFallback
import java.io.File

/**
 * What the page's sheet shows, [w] dp wide: the PC's own screens, and inside the same sheet the shared pages that have none yet
 * (explore, artists, the unified pages). One gives way to another in a tenth of a second; each keeps where it was scrolled to.
 */
@Composable
internal fun PageHost(app: PcApp, s: PlayerState, w: Float, h: Float, modifier: Modifier = Modifier) {
    val m = app.browse
    val a = LocalBrowseActions.current ?: return
    LaunchedEffect(Unit) { if (Images.dir == null) Images.dir = File(app.cacheDir, "browse_img") }
    val stack = m.stack()
    val key = Shown(m.tab, stack.size, stack.lastOrNull())
    // (before the way back over all places, which the shell has: a page opened before there was one, the search's picked kind)
    BackHandler(stack.isNotEmpty() && !app.trail.hasBack) { m.back() }
    BackHandler(m.tab == Tab.SEARCH && stack.isEmpty() && m.search.kind != null) { m.search.back() }
    val look = LocalLook.current
    val cover = s.palette.corners.take(3).takeIf { s.track != null && Ground.now != Ground.NONE }.orEmpty()
    val wash = rememberWash(cover, look.dark) { Ground.strength / Ground.FULL.toFloat() }
    val holder = rememberSaveableStateHolder()
    val pick = m.songPick?.takeIf { m.tab == Tab.SEARCH }
    val itemMenu: (BrowseItem) -> Unit = remember(m) { { m.menu.open(it) } }
    CompositionLocalProvider(LocalPageW provides w, LocalPageHead provides HEAD, LocalItemMenu provides itemMenu,
        LocalNowPlaying provides nowPlaying(m.opening, s.track?.id?.value, s.playback.playing, s.track?.let { YtmFallback.standsFor(it.id.value) }, s.track?.artUrl)) {
        Box(modifier.fillMaxSize()) {
            AnimatedContent(key, Modifier.fillMaxSize(), transitionSpec = { fadeIn(tween(Times.PAGE)) togetherWith fadeOut(tween(Times.PAGE / 2)) }, contentAlignment = Alignment.TopStart, label = "page") { me ->
                val (tab, depth, route) = me
                holder.SaveableStateProvider("$tab/$depth/${route?.hashCode() ?: 0}") {
                    // (they draw no ground of their own on a sheet that lets the cover through)
                    val old = if (tab == Tab.RECAP || route is Route.Recap) look else look.copy(page = if (LocalSheetGround.current != null) Color.Transparent else look.card)
                    val foot = if (pick != null) (SongPick.ROOM_DP + 10).dp else 0.dp
                    CompositionLocalProvider(LocalWash provides wash.takeIf { tab == Tab.HOME && route == null }, LocalSongPick provides pick) {
                        if (route == null) Root(app, a, tab, w, h, foot.value) { CompositionLocalProvider(LocalLook provides old) { it(PaddingValues(bottom = foot)) } }
                        else {
                            val kept = (route as? Route.Listing)?.let { Keeps.parse(it.kind) }
                            when {
                                route is Route.Listing && route.kind == ThisPc.KIND -> ThisPcScreen(app, a, w)
                                route is Route.Settings && route.page.startsWith(LICENSE) -> LicenseText(app, route.page.removePrefix(LICENSE))
                                route is Route.Settings && route.page == NEWS -> NewsPage(app)
                                route is Route.Settings && route.page == FEEDBACK -> FeedbackPage(app)
                                route is Route.Settings && route.page == KEYS -> KeysPage(app)
                                route is Route.Settings -> SettingsScreen(app, route.page, w)
                                route is Route.Preview -> PreviewScreen(app, a)
                                kept != null -> LibraryScreen(app, a, kept.first, kept.second, w)
                                else -> CompositionLocalProvider(LocalLook provides old) { Page(m, a, route, PaddingValues(bottom = foot)) }
                            }
                        }
                    }
                }
            }
            if (pick != null) PickBar(pick, null, cover.takeIf { it.size >= 2 }, Modifier.align(Alignment.BottomCenter).padding(10.dp).widthIn(max = 620.dp), onAdd = { m.finishPick() }, onCancel = { m.closeSearch() })
        }
    }
}

/** The first page of a place. [shared]: around a page that is still the phone's. */
@Composable
private fun Root(app: PcApp, a: com.oneuibook.siren.next.browse.BrowseActions, tab: Tab, w: Float, h: Float, foot: Float, shared: @Composable (@Composable (PaddingValues) -> Unit) -> Unit) {
    val m = app.browse
    @Composable fun page(r: Route) = shared { Page(m, a, r, it) }
    when (tab) {
        Tab.HOME -> HomeScreen(app, a, w)
        Tab.EXPLORE -> shared {
            // (by the window's width, as on a tablet, only two cards stood beside each other in the page)
            CompositionLocalProvider(LocalExploreFit provides EXPLORE) {
                when (m.mode) {
                    BrowseMode.UNIFIED -> UnifiedExplore.Page(m, a, it)
                    BrowseMode.LOCAL -> LocalPages.Root(m, a, tab, it)
                    BrowseMode.YTM -> YtmHome.Root(m, a, tab, it)
                    BrowseMode.SPOTIFY -> ExplorePage(m, a, it, m.refresh)
                }
            }
        }
        Tab.PREVIEW -> PreviewScreen(app, a)
        Tab.SEARCH -> SearchScreen(app, a, w, foot)
        Tab.LIBRARY, Tab.PLAYLISTS -> LibraryScreen(app, a, Keeps.PLAYLISTS, m.mode, w)
        Tab.ALBUMS -> LibraryScreen(app, a, Keeps.ALBUMS, m.mode, w)
        Tab.ARTISTS -> LibraryScreen(app, a, Keeps.ARTISTS, m.mode, w)
        Tab.SONGS -> page(if (m.mode == BrowseMode.LOCAL) Route.Listing(app.getString(R.string.all_songs), LocalPages.SONGS) else Keeps.route(app, Keeps.LIKED))
        Tab.SHARED -> page(Route.Shared(null))
        Tab.RECAP -> page(Route.Recap(m.source != com.oneuibook.siren.next.state.Source.SPOTIFY))
        Tab.SETTINGS -> SettingsScreen(app, "main", w)
    }
}

private val HEAD = PageHead(avatar = false)
private val EXPLORE = ExploreFit(Sizes.EXPLORE_CARD, Sizes.SECTION)
