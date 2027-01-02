package com.oneuibook.siren.next.desktop.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.oneuibook.siren.next.browse.SourceMarks
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Chip
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.PLAIN
import com.oneuibook.siren.next.desktop.design.PageBar
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Zn
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.melt
import com.oneuibook.siren.next.desktop.design.menuHead
import com.oneuibook.siren.next.desktop.design.named
import com.oneuibook.siren.next.desktop.design.raised
import com.oneuibook.siren.next.desktop.design.small
import com.oneuibook.siren.next.desktop.design.under
import com.oneuibook.siren.next.desktop.design.wheel
import com.oneuibook.siren.next.desktop.screens.home.LikedTile
import com.oneuibook.siren.next.desktop.screens.lapsed
import com.oneuibook.siren.next.desktop.screens.library.Keeps
import com.oneuibook.siren.next.desktop.screens.library.KeptItem
import com.oneuibook.siren.next.desktop.screens.library.likedCount
import com.oneuibook.siren.next.desktop.screens.library.listed
import com.oneuibook.siren.next.desktop.screens.library.newPlaylist
import com.oneuibook.siren.next.desktop.screens.library.rememberKept
import com.oneuibook.siren.next.desktop.screens.library.underName
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.settings.NEW
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.menuAnchor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal const val TAG_SIDE = "pc_side"
/** One of the kept playlists in it. */
internal const val TAG_SIDE_LIST = "pc_side_list"
/** The liked songs over them, one of the three kinds of lists, and the field one is looked for in. */
internal const val TAG_SIDE_LIKED = "pc_side_liked"
internal const val TAG_SIDE_KIND = "pc_side_kind"
internal const val TAG_SIDE_FIND = "pc_side_find"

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
    val shell = app.shell
    // (the icons are the playlists', as they always were)
    val kind = if (names) shell.keeps else Keeps.PLAYLISTS
    val find = remember { Finding() }
    val kept = key(kind) { rememberKept(app, kind, mode, list, resting = find.on) }
    val fixed = remember(app, mode) { listOf(ThisPc.KIND, "settings", "preview") + listOf(Keeps.LIKED, Keeps.ALBUMS, Keeps.ARTISTS).map { Keeps.route(app, it).kind } }
    // (only the place it plays from: the rest of the player's state is another with every second)
    val from by remember(app) { app.store.state.map { it.playsFrom() }.distinctUntilChanged() }.collectAsState(app.store.value.playsFrom())
    val at = m.at { x -> x in fixed || kept.rows.orEmpty().any { x == (it.shared?.let { id -> "shared:$id" } ?: it.item.uri) } }
    val rows = remember(kept.rows, names, find.text, shell.byName) { kept.rows.orEmpty().let { if (names) listed(it, find.text, shell.byName) else it } }
    // (by its place's name alone, that a row keeps the keyboard and the list its place as others come and go; one may be there twice)
    val keys = remember(rows) { val seen = HashMap<String, Int>(); rows.map { r -> r.item.uri.let { u -> seen.merge(u, 1, Int::plus)!!.let { n -> if (n == 1) u else "$u#$n" } } } }
    val liked = Keeps.route(app, Keeps.LIKED)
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
                    FlowRow(Modifier.fillMaxWidth().padding(start = 4.dp, end = BAR_ROOM.dp - 2.dp, top = 4.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WordButton(stringResource(R.string.pc_folder_add), icon = BIcon.PLUS, ground = look.small(look.raised), rim = look.cardRim) { app.addFolder() }
                        WordButton(stringResource(R.string.net_add), icon = BIcon.PLUS, ground = look.small(look.raised), rim = look.cardRim) { app.shell.server = NEW }
                    }
                }
                if (names) {
                    item(key = "keeps") { KeepsHead(app, kind, find, at) { go { Keeps.open(app, kind) } } }
                    item(key = "kinds") {
                        FlowRow(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            for ((k, name) in KIND_NAMES) Chip(stringResource(name), k == kind, Modifier.testTag(TAG_SIDE_KIND), sides = 9) { shell.keeps(k) }
                        }
                    }
                    if (kind == Keeps.PLAYLISTS && (!find.on || find.text.trim().lowercase() in liked.title.lowercase())) item(key = Keeps.LIKED) {
                        val n = likedCount(m, mode)
                        KeepItem(liked.title, listOfNotNull(stringResource(R.string.search_kind_playlist), n?.let { stringResource(R.string.n_tracks, it) }).joinToString(" · "), shell.oneLine, at == liked.kind, from?.let(::likedPlace) == true,
                            { go { m.show(Tab.LIBRARY, listOf(liked)) } }, null, TAG_SIDE_LIKED) { size -> LikedTile(Modifier.size(size.dp).clip(RoundedCornerShape((size / 5).dp)), size / 2) }
                    }
                } else for ((k, icon) in listOf(Keeps.LIKED to BIcon.HEART, Keeps.ALBUMS to BIcon.ALBUM, Keeps.ARTISTS to BIcon.ARTIST)) item(key = k) {
                    val r = Keeps.route(app, k)
                    SideItem(r.title, names, at == r.kind, { go { m.show(Tab.LIBRARY, listOf(r)) } }) { Icon(icon, it, Modifier.size(18.dp)) }
                }
                if (!names) item(key = "lists") { Box(Modifier.padding(vertical = 4.dp).size(24.dp, 1.dp).background(look.separator)) }
                items(rows.size, key = { "$kind:" + keys[it] }, contentType = { "playlist" }) { i ->
                    val it = rows[i]
                    val on = at == (it.shared?.let { id -> "shared:$id" } ?: it.item.uri)
                    val open = { go { m.show(Tab.LIBRARY, emptyList()); m.openItem(it.item, null) } }
                    if (names) KeepItem(it.item.title, underName(it, kind), shell.oneLine, on, it.plays(from), open, { m.menu.open(it.item) }, TAG_SIDE_LIST) { size -> KeepArt(it, kind, size) }
                    else ListItem(app, it, on, it.plays(from), open)
                }
                if (names && rows.isEmpty() && find.on && find.text.isNotBlank()) item(key = "none") {
                    Words(stringResource(R.string.no_results), ink(12.5f, look.text2), Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp), lines = 2)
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

/** What a part of the menu is called. */
@Composable
private fun Label(text: String) = Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(26.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Words(text, ink(Sizes.SMALL, LocalLook.current.text2, STRONG))
}

/** What is looked for among the user's lists: only in those that are read already. */
@Stable
private class Finding {
    var on by mutableStateOf(false)
        private set
    val typed = TextFieldState()
    val text: String get() = if (on) typed.text.toString() else ""
    fun open() { on = true }
    fun shut() { on = false; typed.clearText() }
}

/** The list's scroll bar is there, and would take the press of a button under it. */
private const val BAR_ROOM = 10

private val KIND_NAMES = listOf(Keeps.PLAYLISTS to R.string.lib_playlists, Keeps.ALBUMS to R.string.lib_albums, Keeps.ARTISTS to R.string.lib_artists)

/** Over the user's lists: 보관함, which opens the whole page of [kind]; to look for one, how they stand, and ＋. While one is looked for, the field in its place. */
@Composable
private fun KeepsHead(app: PcApp, kind: String, find: Finding, at: String?, open: () -> Unit) {
    val look = LocalLook.current
    val shell = app.shell
    val menus = LocalMenus.current
    BackHandler(find.on) { find.shut() }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(34.dp).padding(start = if (find.on) 4.dp else 5.dp, end = if (find.on) 4.dp else BAR_ROOM.dp), verticalAlignment = Alignment.CenterVertically) {
        if (find.on) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(find) { runCatching { focus.requestFocus() } }
            Field(find.typed, stringResource(R.string.pc_keeps_find), Modifier.weight(1f).testTag(TAG_SIDE_FIND).onPreviewKeyEvent { e -> (e.key == Key.Escape).also { if (it && e.type == KeyEventType.KeyDown) find.shut() } }, icon = BIcon.SEARCH, focus = focus) {
                IconButton(BIcon.CLOSE, stringResource(R.string.pc_keeps_find_shut), ink = look.text2, size = 11, box = 24) { find.shut() }
            }
            return@Row
        }
        WordLink(stringResource(R.string.tab_library), ink = look.text, size = Sizes.BODY, weight = STRONG, on = at == kind || at == Keeps.route(app, kind).kind, onClick = open)
        Box(Modifier.weight(1f))
        IconButton(BIcon.SEARCH, stringResource(R.string.pc_keeps_find), ink = look.text2, size = 14, box = 28) { find.open() }
        IconButton(BIcon.SLIDERS, stringResource(R.string.pc_keeps_look), Modifier.menuAnchor("keeps"), ink = look.text2, size = 14, box = 28) {
            menus?.pop(listOf(menuHead(app.getString(R.string.pc_keeps_sort)),
                MenuEntry(app.getString(R.string.pc_sort_recent), checked = !shell.byName, checkable = true) { shell.byName(false) },
                MenuEntry(app.getString(R.string.pc_sort_name), checked = shell.byName, checkable = true) { shell.byName(true) },
                menuHead(app.getString(R.string.pc_keeps_view)),
                MenuEntry(app.getString(R.string.pc_keeps_covers), checked = !shell.oneLine, checkable = true) { shell.oneLine(false) },
                MenuEntry(app.getString(R.string.pc_keeps_line), checked = shell.oneLine, checkable = true) { shell.oneLine(true) }), anchor = menus.anchor("keeps"))
        }
        IconButton(BIcon.PLUS, stringResource(R.string.upl_create), ink = look.text2, size = 14, box = 28) { newPlaylist(app) }
    }
}

/** One of the user's lists: its cover, name and [under] it what it is, or ([oneLine]) as high as a menu's item with the name alone. */
@Composable
private fun KeepItem(name: String, under: String, oneLine: Boolean, on: Boolean, plays: Boolean, onClick: () -> Unit, menu: (() -> Unit)?, tag: String, art: @Composable (Int) -> Unit) {
    if (oneLine) { SideItem(name, true, on, onClick, menu, tag, plays) { art(24) }; return }
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().height(Sizes.KEEP.dp).testTag(tag).hit(onClick, mark = Mark.TABLE, menu = menu).semantics { selected = on }.background(if (on && !Zn.a) look.under else Color.Transparent, SquircleShape)) {
        if (on && !Zn.a) OnSign()
        Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            art(Sizes.KEEP_COVER)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Words(name, ink(13.5f, if (plays) look.accent else if (Zn.a && !on) look.text.copy(alpha = 0.72f) else look.text, if (on) STRONG else PLAIN))
                Words(under, ink(12f, look.text2))
            }
            if (plays) PlaysSign(Modifier.padding(start = 8.dp))
        }
    }
}

/** The cover of [it], [size] dp; an artist's is round. The services that have it stand on it where every source is shown, as on the library's page. */
@Composable
private fun KeepArt(it: KeptItem, kind: String, size: Int) = Box {
    val artist = kind == Keeps.ARTISTS
    Art(it.item.image, Modifier.size(size.dp), if (artist) CircleShape else RoundedCornerShape((size / 5).dp), px = 160, glyph = if (artist) BIcon.ARTIST else BIcon.NOTE)
    if (it.marks.isNotEmpty() && size >= Sizes.KEEP_COVER) SourceMarks(it.marks, 14.dp, Modifier.align(Alignment.BottomStart).offset((-2).dp, 2.dp))
}

/** The bar at the start of the row whose page is open. */
@Composable
private fun BoxScope.OnSign() = Box(Modifier.align(Alignment.CenterStart).size(3.dp, 16.dp).background(LocalLook.current.accent, RoundedCornerShape(2.dp)))

@Composable
private fun SideItem(label: String, names: Boolean, on: Boolean, onClick: () -> Unit, menu: (() -> Unit)? = null, tag: String = "", plays: Boolean = false, lead: @Composable (Color) -> Unit) {
    val look = LocalLook.current
    if (!names) {
        Box(Modifier.size(40.dp).testTag(tag).hit(onClick, label, menu = menu).named(label).semantics { selected = on }.background(if (on && !Zn.a) look.under else Color.Transparent, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            lead(if (Zn.a) (if (on) look.text else look.text.copy(alpha = 0.6f)) else if (on) look.accent else look.text)
        }
        return
    }
    Box(Modifier.fillMaxWidth().height(Sizes.ITEM.dp).testTag(tag).hit(onClick, mark = Mark.TABLE, menu = menu).semantics { selected = on }.background(if (on && !Zn.a) look.under else Color.Transparent, SquircleShape)) {
        if (on && !Zn.a) OnSign()
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { lead(if (Zn.a) (if (on) look.text else look.text.copy(alpha = 0.6f)) else if (on) look.accent else look.text) }
            Words(label, ink(Sizes.BODY, if (plays) look.accent else if (Zn.a && !on) look.text.copy(alpha = 0.66f) else look.text, if (on) STRONG else PLAIN), Modifier.weight(1f).padding(start = 10.dp))
            if (plays) PlaysSign(Modifier.padding(start = 8.dp))
        }
    }
}

/** One of them in the folded menu: its cover alone. */
@Composable
private fun ListItem(app: PcApp, it: KeptItem, on: Boolean, plays: Boolean, onClick: () -> Unit) =
    SideItem(it.item.title, false, on, onClick, { app.browse.menu.open(it.item) }, TAG_SIDE_LIST, plays) { _ ->
        Art(it.item.image, Modifier.then(if (plays) Modifier.playsRing(LocalLook.current.accent) else Modifier).size(28.dp), RoundedCornerShape(6.dp), px = 160)
    }

/** The place the playing song is from; null: nothing plays, or it says none. */
internal fun PlayerState.playsFrom(): String? = context.uri?.takeIf { track != null && it.isNotEmpty() }

/** Whether the place [uri] is the liked songs, whoever's list it is. */
internal fun likedPlace(uri: String) = uri == Keeps.LIKED || uri.endsWith(":collection") || uri == UnifiedPlaylists.URI_PREFIX + UnifiedPlaylists.LIKED_ID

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
