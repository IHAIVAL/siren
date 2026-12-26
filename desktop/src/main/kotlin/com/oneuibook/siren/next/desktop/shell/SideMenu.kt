package com.oneuibook.siren.next.desktop.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.PLAIN
import com.oneuibook.siren.next.desktop.design.PageBar
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.melt
import com.oneuibook.siren.next.desktop.design.named
import com.oneuibook.siren.next.desktop.design.raised
import com.oneuibook.siren.next.desktop.design.small
import com.oneuibook.siren.next.desktop.design.under
import com.oneuibook.siren.next.desktop.design.wheel
import com.oneuibook.siren.next.desktop.screens.lapsed
import com.oneuibook.siren.next.desktop.screens.library.Keeps
import com.oneuibook.siren.next.desktop.screens.library.KeptItem
import com.oneuibook.siren.next.desktop.screens.library.newPlaylist
import com.oneuibook.siren.next.desktop.screens.library.rememberKept
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.settings.NEW
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal const val TAG_SIDE = "pc_side"
/** One of the kept playlists in it. */
internal const val TAG_SIDE_LIST = "pc_side_list"

/** Where the user is, as the left menu names it: the page that is open where the menu has it ([has]), else the one it was opened from. */
private fun BrowseModel.at(has: (String) -> Boolean): String? {
    fun name(r: Route) = when (r) {
        is Route.Listing -> r.kind
        is Route.Detail -> r.item.uri
        is Route.Artist -> r.item.uri
        is Route.Shared -> "shared:" + r.id
        is Route.Settings -> "settings"
        is Route.Preview -> "preview"
        else -> null
    }
    stack().asReversed().firstNotNullOfOrNull { r -> name(r)?.takeIf(has) }?.let { return it }
    return when (tab) { Tab.HOME -> "home"; Tab.EXPLORE -> "explore"; Tab.PREVIEW -> "preview"; Tab.LIBRARY -> if (stack().isEmpty()) Keeps.PLAYLISTS else null; else -> null }
}

/** The menu at the window's left (docs/PC_FOUNDATION_PLAN.md 4.6): with its names, or ([names] false) as icons. It stands on what the caller gives it. [gone]: something was opened. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SideMenu(app: PcApp, names: Boolean, modifier: Modifier = Modifier, gone: () -> Unit = {}) {
    val m = app.browse
    val look = LocalLook.current
    val list = rememberLazyListState()
    val mode = m.mode
    val kept = rememberKept(app, Keeps.PLAYLISTS, mode, list)
    val fixed = remember(app, mode) { listOf(ThisPc.KIND, "settings", "preview") + listOf(Keeps.LIKED, Keeps.ALBUMS, Keeps.ARTISTS).map { Keeps.route(app, it).kind } }
    // (only the place it plays from: the rest of the player's state is another with every second)
    val from by remember(app) { app.store.state.map { it.playsFrom() }.distinctUntilChanged() }.collectAsState(app.store.value.playsFrom())
    val at = m.at { x -> x in fixed || kept.rows.orEmpty().any { x == (it.shared?.let { id -> "shared:$id" } ?: it.item.uri) } }
    fun go(f: () -> Unit) { app.shell.leave(); gone(); f() }
    fun place(t: Tab) = go { if (m.tab != t || m.stack().isNotEmpty()) m.show(t, emptyList()) }
    Column(modifier.fillMaxHeight().padding(start = if (names) 8.dp else 0.dp, end = if (names) 8.dp else 0.dp, bottom = 4.dp).testTag(TAG_SIDE),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth().melt().wheel(list)) {
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (names) 0.dp else 4.dp)) {
                item(key = "home") { SideItem(stringResource(R.string.tab_home), names, at == "home", { place(Tab.HOME) }) { Icon(BIcon.HOME, it, Modifier.size(18.dp)) } }
                item(key = "explore") { SideItem(stringResource(R.string.tab_explore), names, at == "explore", { place(Tab.EXPLORE) }) { Icon(BIcon.EXPLORE, it, Modifier.size(18.dp)) } }
                item(key = "preview") { SideItem(stringResource(R.string.preview_title), names, at == "preview", { place(Tab.PREVIEW) }) { Icon(BIcon.WAVE, it, Modifier.size(18.dp)) } }
                label("here", R.string.pc_this, names)
                item(key = "pc") {
                    SideItem(stringResource(R.string.pc_music), names, at == ThisPc.KIND, { go { m.show(Tab.LIBRARY, listOf(ThisPc.route(app))) } }) { GlyphIcon(Glyph.DEVICE_PC, it, Modifier.size(19.dp)) }
                }
                if (names) item(key = "add") {
                    FlowRow(Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WordButton(stringResource(R.string.pc_folder_add), icon = BIcon.PLUS, ground = look.small(look.raised), rim = look.cardRim) { app.addFolder() }
                        WordButton(stringResource(R.string.net_add), icon = BIcon.PLUS, ground = look.small(look.raised), rim = look.cardRim) { app.shell.server = NEW }
                    }
                }
                label("library", R.string.tab_library, names)
                for ((k, icon) in listOf(Keeps.LIKED to BIcon.HEART, Keeps.ALBUMS to BIcon.ALBUM, Keeps.ARTISTS to BIcon.ARTIST)) item(key = k) {
                    val r = Keeps.route(app, k)
                    SideItem(r.title, names, at == r.kind, { go { m.show(Tab.LIBRARY, listOf(r)) } }) { Icon(icon, it, Modifier.size(18.dp)) }
                }
                if (names) item(key = "lists") {
                    Label(stringResource(R.string.lib_playlists), at == Keeps.PLAYLISTS, { go { Keeps.open(app, Keeps.PLAYLISTS) } }) { newPlaylist(app) }
                } else item(key = "lists") { Box(Modifier.padding(vertical = 4.dp).size(24.dp, 1.dp).background(look.separator)) }
                val rows = kept.rows.orEmpty()
                items(rows.size, key = { "$it:" + rows[it].item.uri }, contentType = { "playlist" }) { i ->
                    val it = rows[i]
                    ListItem(app, it, names, at == (it.shared?.let { id -> "shared:$id" } ?: it.item.uri), it.plays(from)) { go { m.show(Tab.LIBRARY, emptyList()); m.openItem(it.item, null) } }
                }
                if (names && (kept.failed != null || kept.lost)) item(key = "again") { WordLink(stringResource(R.string.retry), Modifier.padding(top = 4.dp)) { kept.again() } }
                if (names && kept.signIn != null) item(key = "signin") {
                    if (kept.signIn == com.oneuibook.siren.next.state.Source.SPOTIFY && lapsed(app)) Words(stringResource(R.string.connect_again), ink(12.5f, look.text2, line = 1.4f), Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp), lines = 4)
                    WordLink(stringResource(if (kept.signIn == com.oneuibook.siren.next.state.Source.YTM) R.string.ytm_signin else R.string.connect_spotify), Modifier.padding(top = 4.dp)) {
                        if (kept.signIn == com.oneuibook.siren.next.state.Source.YTM) app.google.signIn() else app.account.signIn()
                    }
                }
            }
            if (names) PageBar(list)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = if (names) 0.dp else 20.dp, vertical = 2.dp).height(1.dp).background(look.separator))
        SideItem(stringResource(R.string.tab_settings), names, at == "settings", { go { m.show(Tab.LIBRARY, listOf(Route.Settings("main"))) } }) { Icon(BIcon.SETTINGS, it, Modifier.size(18.dp)) }
    }
}

private fun LazyListScope.label(key: String, text: Int, names: Boolean) { if (names) item(key = "label:$key") { Label(stringResource(text)) } }

/** What a part of the menu is called. [open]: its own page, [on]: which is there; [add]: ＋ at its end. */
@Composable
private fun Label(text: String, on: Boolean = false, open: (() -> Unit)? = null, add: (() -> Unit)? = null) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(26.dp).padding(start = if (open != null) 5.dp else 12.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (open != null) WordLink(text, size = Sizes.SMALL, weight = STRONG, on = on, onClick = open) else Words(text, ink(Sizes.SMALL, look.text2, STRONG))
        Box(Modifier.weight(1f))
        if (add != null) IconButton(BIcon.PLUS, stringResource(R.string.upl_create), ink = look.text2, size = 13, box = 26, onClick = add)
    }
}

@Composable
private fun SideItem(label: String, names: Boolean, on: Boolean, onClick: () -> Unit, menu: (() -> Unit)? = null, tag: String = "", plays: Boolean = false, lead: @Composable (Color) -> Unit) {
    val look = LocalLook.current
    if (!names) {
        Box(Modifier.size(40.dp).testTag(tag).hit(onClick, label, menu = menu).named(label).semantics { selected = on }.background(if (on) look.under else Color.Transparent, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            lead(if (on) look.accent else look.text)
        }
        return
    }
    Box(Modifier.fillMaxWidth().height(Sizes.ITEM.dp).testTag(tag).hit(onClick, mark = Mark.TABLE, menu = menu).semantics { selected = on }.background(if (on) look.under else Color.Transparent, SquircleShape)) {
        if (on) Box(Modifier.align(Alignment.CenterStart).size(3.dp, 16.dp).background(look.accent, RoundedCornerShape(2.dp)))
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { lead(if (on) look.accent else look.text) }
            Words(label, ink(Sizes.BODY, if (plays) look.accent else look.text, if (on) STRONG else PLAIN), Modifier.weight(1f).padding(start = 10.dp))
            if (plays) PlaysSign(Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun ListItem(app: PcApp, it: KeptItem, names: Boolean, on: Boolean, plays: Boolean, onClick: () -> Unit) =
    SideItem(it.item.title, names, on, onClick, { app.browse.menu.open(it.item) }, TAG_SIDE_LIST, plays) { _ ->
        Art(it.item.image, Modifier.then(if (plays && !names) Modifier.playsRing(LocalLook.current.accent) else Modifier).size(if (names) 24.dp else 28.dp), RoundedCornerShape(if (names) 5.dp else 6.dp), px = 160)
    }

/** The place the playing song is from; null: nothing plays, or it says none. */
internal fun PlayerState.playsFrom(): String? = context.uri?.takeIf { track != null && it.isNotEmpty() }

/** Whether what plays is from this list. */
internal fun KeptItem.plays(from: String?): Boolean = from != null && (item.uri == from || shared != null && UnifiedPlaylists.URI_PREFIX + shared == from)

internal const val TAG_PLAYS = "pc_side_plays"

/** The sign of what plays, which does not move: a menu that stands asks for no frames. */
@Composable
internal fun PlaysSign(modifier: Modifier = Modifier) {
    val ink = LocalLook.current.accent
    Canvas(modifier.size(12.dp).testTag(TAG_PLAYS)) {
        val w = 2.4.dp.toPx()
        val gap = (size.width - 3 * w) / 2f
        floatArrayOf(0.55f, 0.95f, 0.72f).forEachIndexed { i, k -> drawRoundRect(ink, Offset(i * (w + gap), size.height * (1f - k)), Size(w, size.height * k), CornerRadius(w / 2f)) }
    }
}

/** The same round a cover that stands alone. */
private fun Modifier.playsRing(ink: Color) = testTag(TAG_PLAYS).drawWithContent {
    drawContent()
    val w = 2.dp.toPx()
    val r = 9.dp.toPx()
    drawRoundRect(ink, Offset(-w * 1.5f, -w * 1.5f), Size(size.width + 3 * w, size.height + 3 * w), CornerRadius(r), style = Stroke(w))
}
