package com.oneuibook.siren.next.desktop

import android.content.SharedPreferences
import androidx.activity.compose.BackStack
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.AccountButton
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.rememberListing
import com.oneuibook.siren.next.look.frosted
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.SearchField
import dev.chrisbanes.haze.HazeState

/** How the window is laid out (docs/RUST_PC_PLAN.md §11 Q8), the user's choice in 설정 > 테마와 색. A window under [WIDE] dp is a phone's in each. */
class PcLayout(private val prefs: SharedPreferences) {
    /** 1: a tablet's, the places in the bar below; 2: the places and the search field in a row above, the library at the left (the first choice once it is finished). */
    var kind by mutableIntStateOf(prefs.getInt("pc_layout", 1).coerceIn(1, 2))
        private set
    /** The library's column shows its covers only, by the user's hand. */
    var narrow by mutableStateOf(prefs.getBoolean("pc_library_narrow", false))
        private set
    /** Counts the asks for the search field (Ctrl+K). */
    var searchAsked by mutableIntStateOf(0)
        private set

    fun choose(k: Int) { kind = k.coerceIn(1, 2); prefs.edit().putInt("pc_layout", kind).apply() }
    fun narrow(on: Boolean) { narrow = on; prefs.edit().putBoolean("pc_library_narrow", on).apply() }
    fun search(m: BrowseModel) { if (m.tab != Tab.SEARCH) m.select(Tab.SEARCH); searchAsked++ }

    companion object {
        const val WIDE = 840f
        const val OPEN_FROM = 1200f
        const val LIBRARY = 280f
        const val COVERS = 76f
        /** The pages keep this much beside an open library, or it goes down to its covers. */
        const val PAGES_MIN = 420f
        const val ROW = 60f
        const val GAP = 8f
        /** What the row keeps over the pages. */
        const val HEAD = ROW + GAP

        /** The library's width beside pages that have [pane] dp with it, in a window [window] dp wide. */
        fun library(window: Float, pane: Float, narrow: Boolean): Float =
            if (narrow || window < OPEN_FROM || pane - LIBRARY < PAGES_MIN) COVERS else LIBRARY
    }
}

private val SHAPE = RoundedCornerShape(26.dp)

@Composable
private fun chosen(on: Boolean): Color = LocalLook.current.let { if (on) it.accent.copy(alpha = if (it.dark) 0.24f else 0.14f) else it.text.copy(alpha = 0.08f) }

@Composable
private fun RowButton(icon: BIcon, label: String, on: Boolean, enabled: Boolean = true, flip: Boolean = false, plain: Boolean = false, size: Float = 44f, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(Modifier.size(size.dp).pressable(Press.ICON, if (enabled) onClick else null, label).then(if (plain) Modifier else Modifier.background(chosen(on), CircleShape)), contentAlignment = Alignment.Center) {
        Icon(icon, if (on) look.accent else if (enabled) look.text else look.text3, Modifier.size(24.dp).graphicsLayer { scaleX = if (flip) -1f else 1f }, size = 22f)
    }
}

/** The row over the pages: back and forward, home and explore, the search field, the account (settings are in it). */
@Composable
internal fun PlacesRow(app: PcApp, layout: PcLayout, w: Float, back: HazeState, modifier: Modifier) {
    val m = app.browse
    val look = LocalLook.current
    val s by app.store.state.collectAsState()
    val searching = m.tab == Tab.SEARCH
    val focus = remember { FocusRequester() }
    val focused = LocalFocusManager.current
    LaunchedEffect(layout.searchAsked) { if (layout.searchAsked > 0) runCatching { focus.requestFocus() } }
    // (left by a place or by back: the keys go to the player again)
    LaunchedEffect(searching) { if (!searching) focused.clearFocus() }
    Row(modifier.padding(start = 4.dp, top = PcLayout.GAP.dp, end = PcLayout.GAP.dp).fillMaxWidth().height(PcLayout.ROW.dp).testTag(TAG_ROW)
        .frosted(back, SHAPE, look.dark, wash = if (s.track != null) s.palette.glow.take(2) else null).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RowButton(BIcon.BACK, "back", false, enabled = m.stack().isNotEmpty() || searching, plain = true) { BackStack.back() }
        RowButton(BIcon.BACK, "forward", false, enabled = m.hasForward, flip = true, plain = true) { m.forward() }
        Spacer(Modifier.width(4.dp))
        for (k in listOf(NavTabs.HOME, NavTabs.EXPLORE)) {
            RowButton(NavTabs.icon(k, m.source), stringResource(NavTabs.label(k, m.source)), NavTabs.tabOf(k) == m.tab) { m.go(k) }
            Spacer(Modifier.width(8.dp))
        }
        Row(Modifier.weight(1f).height(44.dp).background(look.text.copy(alpha = 0.08f), CircleShape).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.SEARCH, look.text2, Modifier.size(20.dp))
            SearchField(m.search, look.dark, look.accent, {}, Modifier.padding(start = 10.dp).weight(1f).height(44.dp).focusRequester(focus)
                .onFocusChanged { if (it.isFocused && m.tab != Tab.SEARCH) m.select(Tab.SEARCH) }.testTag(TAG_SEARCH))
            if (searching) Box(Modifier.size(40.dp).pressable(Press.ICON, { m.closeSearch() }, "close"), contentAlignment = Alignment.Center) { Icon(BIcon.CLOSE, look.text2, Modifier.size(20.dp), size = 18f) }
            else if (w >= 480f) BasicText("Ctrl K", Modifier.padding(end = 10.dp), style = TextStyle(fontSize = 11.sp, color = look.text2))
        }
        Spacer(Modifier.width(10.dp))
        AccountButton(m)
    }
}

/** The library at the window's left: what the user keeps, by kind; [width] under 100 dp, its covers only. */
@Composable
internal fun LibraryColumn(app: PcApp, layout: PcLayout, width: Float) {
    val m = app.browse
    val look = LocalLook.current
    val s by app.store.state.collectAsState()
    val open = width >= 100f
    val local = m.source == Source.LOCAL
    val kinds = if (local) listOf("albums", "artists") else listOf("playlists", "albums", "artists")
    var picked by remember { mutableStateOf("playlists") }
    val kind = picked.takeIf { it in kinds } ?: kinds.first()
    val glow = s.palette.glow.take(2).takeIf { s.track != null && it.size == 2 }
    val face = if (glow == null) Brush.verticalGradient(listOf(look.card, look.card))
        else Brush.verticalGradient(glow.map { c -> Color(c).copy(alpha = if (look.dark) 0.22f else 0.12f) })
    Box(Modifier.width(width.dp).fillMaxHeight().background(look.bg).padding(start = PcLayout.GAP.dp, top = PcLayout.GAP.dp, bottom = PcLayout.GAP.dp, end = 4.dp).testTag(TAG_LIBRARY)) {
        Column(Modifier.fillMaxSize().clip(SHAPE).background(look.card).background(face)) {
            Row(Modifier.fillMaxWidth().height(60.dp).padding(start = if (open) 8.dp else 0.dp, end = if (open) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
                RowButton(BIcon.LIBRARY, stringResource(R.string.tab_library), m.tab == Tab.LIBRARY, plain = true) { m.go(NavTabs.LIBRARY) }
                if (open) {
                    BasicText(stringResource(R.string.tab_library), Modifier.padding(start = 4.dp).weight(1f), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = look.text), maxLines = 1)
                    RowButton(BIcon.CHEVRON, "narrow", false, flip = true, plain = true) { layout.narrow(true) }
                }
            }
            if (open) Row(Modifier.padding(start = 10.dp, end = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in kinds) Box(Modifier.height(44.dp).pressable(Press.ICON, { picked = k }), contentAlignment = Alignment.Center) {
                    BasicText(stringResource(NavTabs.label(k, m.source)), Modifier.background(chosen(k == kind), CircleShape).padding(horizontal = 12.dp, vertical = 8.dp),
                        style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = if (k == kind) look.accent else look.text), maxLines = 1)
                }
            }
            // (with room for its names, but narrow by the user's hand: the way back to them)
            else if (layout.narrow) Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) { RowButton(BIcon.CHEVRON, "widen", false, plain = true) { layout.narrow(false) } }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val state = rememberLazyListState()
                when {
                    local -> LocalRows(app, kind, open, state)
                    !m.loggedIn() -> if (open) BasicText(stringResource(R.string.lib_signin), Modifier.padding(18.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
                    else -> SpotifyRows(app, kind, open, state)
                }
            }
        }
    }
}

@Composable
private fun LocalRows(app: PcApp, kind: String, open: Boolean, state: LazyListState) {
    val st by app.folders.state.collectAsState()
    val l = remember(st.songs, kind) { LocalPages.groups(st.songs, kind == "albums") }
    Rows(state) { items(app.browse, l, kind, open) }
}

@Composable
private fun SpotifyRows(app: PcApp, kind: String, open: Boolean, state: LazyListState) {
    val m = app.browse
    // (read once: again when home is pulled down, or signed in as someone else)
    val who by m.profile.collectAsState()
    val list = rememberListing(m, kind, state, Triple(kind, m.refresh, who?.id))
    Rows(state) {
        if (kind == "playlists") item(key = "liked") {
            val look = LocalLook.current
            LibraryRow(stringResource(R.string.lib_liked), "", open, { m.open(Route.Listing(BrowseModel.LIKED_TITLE, "liked")) }) {
                Box(Modifier.size(COVER.dp).background(look.accent, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { Icon(BIcon.HEART_FILL, Color.White, Modifier.size(22.dp)) }
            }
        }
        items(m, list.all, kind, open)
        if (list.failed != null) item(key = "again") {
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) { RowButton(BIcon.REPEAT, stringResource(R.string.retry), false) { list.attempt++ } }
        }
    }
}

@Composable
private fun Rows(state: LazyListState, content: LazyListScope.() -> Unit) = LazyColumn(Modifier.fillMaxSize(), state, content = content)

private fun LazyListScope.items(m: BrowseModel, l: List<BrowseItem>, kind: String, open: Boolean) = itemsIndexed(l, key = { i, it -> "$i:${it.uri}" }) { _, it ->
    LibraryRow(it.title, if (kind == "artists") "" else it.subtitle, open, { m.openItem(it, null) }) {
        val round = kind == "artists"
        Art(it.image, Modifier.size(COVER.dp), if (round) CircleShape else RoundedCornerShape(10.dp), px = 160, glyph = if (round) BIcon.ARTIST else BIcon.NOTE)
    }
}

@Composable
private fun LibraryRow(name: String, sub: String, open: Boolean, onClick: () -> Unit, cover: @Composable () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(56.dp).pressable(Press.ROW, onClick, name).padding(horizontal = if (open) 12.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
        cover()
        if (open) Column(Modifier.padding(start = 10.dp).weight(1f)) {
            BasicText(name, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) BasicText(sub, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 11.5.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private const val COVER = 44f
internal const val TAG_ROW = "pc_places"
internal const val TAG_SEARCH = "pc_search"
internal const val TAG_LIBRARY = "pc_library"
