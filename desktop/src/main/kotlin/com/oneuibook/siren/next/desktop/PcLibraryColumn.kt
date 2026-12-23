package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.NameRow
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.PlaylistForm
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Sheet
import com.oneuibook.siren.next.browse.SourceMarks
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedPages
import com.oneuibook.siren.next.browse.YtmLibraryPages
import com.oneuibook.siren.next.browse.rememberLikes
import com.oneuibook.siren.next.browse.rememberListing
import com.oneuibook.siren.next.browse.rememberSourceLists
import com.oneuibook.siren.next.browse.sharedLine
import com.oneuibook.siren.next.look.frosted
import com.oneuibook.siren.next.spotify.ApiError
import com.oneuibook.siren.next.state.Source
import dev.chrisbanes.haze.HazeState
import org.json.JSONObject
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The library at the window's left, glass over the pages' own background: what the user keeps, by kind; [width] under
 * 100 dp, its covers only. [now]: its width on the way there, what is in it is laid out once for [width]. [foot]: what is under it.
 */
@Composable
internal fun LibraryColumn(app: PcApp, layout: PcLayout, width: Float, now: () -> Float, back: HazeState, foot: () -> Float = { 0f }) {
    val m = app.browse
    val look = LocalLook.current
    val glow = rememberGlow(app)
    val open = width >= 100f
    val local = !m.unified && m.source == Source.LOCAL
    val ytm = !m.unified && m.source == Source.YTM
    val kinds = if (local) listOf("albums", "artists") else listOf("playlists", "albums", "artists")
    var picked by remember { mutableStateOf("playlists") }
    val kind = picked.takeIf { it in kinds } ?: kinds.first()
    Box(Modifier.layout { mm, c ->
        val p = mm.measure(Constraints.fixed(now().dp.roundToPx(), (c.maxHeight - foot().dp.roundToPx()).coerceAtLeast(0)))
        layout(p.width, p.height) { p.place(0, 0) }
    }.padding(start = PcLayout.GAP.dp, top = PcLayout.GAP.dp, bottom = PcLayout.GAP.dp, end = 4.dp).testTag(TAG_LIBRARY)
        .frosted(back, SHAPE, look.dark, wash = glow)) {
        Column(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).requiredWidth((width - PcLayout.GAP - 4f).dp).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().height(60.dp).padding(start = if (open) 8.dp else 0.dp, end = if (open) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
                RowButton(BIcon.LIBRARY, stringResource(R.string.tab_library), m.tab == Tab.LIBRARY, plain = true) { m.go(NavTabs.LIBRARY) }
                if (open) {
                    BasicText(stringResource(R.string.tab_library), Modifier.padding(start = 4.dp).weight(1f), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = look.text), maxLines = 1)
                    if (m.unified || local || !ytm && m.loggedIn()) RowButton(BIcon.PLUS, stringResource(if (m.unified) R.string.upl_create else if (local) R.string.pc_folder_add else R.string.pl_create), false, plain = true) {
                        if (m.unified) newShared(m) else if (local) app.addFolder() else newPlaylist(app)
                    }
                    RowButton(BIcon.CHEVRON, stringResource(R.string.pc_library_narrow), false, flip = true, plain = true) { layout.narrow(true) }
                }
            }
            if (open) Row(Modifier.padding(start = 10.dp, end = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in kinds) Box(Modifier.height(44.dp).pressable(Press.ICON, { picked = k }), contentAlignment = Alignment.Center) {
                    BasicText(stringResource(NavTabs.label(k, m.mode)), Modifier.background(if (k == kind) look.accent else chosen(false), CircleShape).lit(CircleShape).padding(horizontal = 12.dp, vertical = 8.dp),
                        style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = if (k == kind) Color.White else look.text), maxLines = 1)
                }
            }
            // (with room for its names, but narrow by the user's hand: the way back to them)
            else if (layout.narrow) Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) { RowButton(BIcon.CHEVRON, stringResource(R.string.pc_library_widen), false, plain = true) { layout.narrow(false) } }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val state = rememberLazyListState()
                when {
                    m.unified -> UnifiedRows(app, kind, open, state)
                    local -> LocalRows(app, kind, open, state)
                    ytm -> YtmRows(app, kind, open, state)
                    !m.loggedIn() -> if (open) BasicText(stringResource(R.string.lib_signin), Modifier.padding(18.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
                    else -> SpotifyRows(app, kind, open, state)
                }
            }
        }
        CloseAccount(m)
    }
}

/** Every source's in one list, as the library's pages have them ([UnifiedPages]), each with the marks of those that have it. */
@Composable
private fun UnifiedRows(app: PcApp, kind: String, open: Boolean, state: LazyListState) {
    val m = app.browse
    val list = rememberSourceLists(m, UnifiedPages.kindOf(UnifiedPages.KIND + kind))
    val likes = rememberLikes(m, shown = false)
    // (how many: once Spotify's are all among them)
    val whole by m.liked.whole.collectAsState()
    Rows(state) {
        if (kind == "playlists") item(key = "liked") {
            Liked(if (likes == null || m.loggedIn() && !whole) "" else stringResource(R.string.pc_songs, likes.size), open) { m.open(Route.Listing(app.getString(R.string.lib_liked), UnifiedPages.LIKED)) }
        }
        itemsIndexed(list.rows.orEmpty(), key = { i, it -> "$i:${it.item.uri}" }) { _, it ->
            val shown = if (it.shared != null) sharedLine(m, it) else it.item
            ItemRow(shown, kind, open, it.sources) { m.openItem(it.item, null) }
        }
        if (list.failed.isNotEmpty()) item(key = "again") { Again { list.attempt++ } }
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
    // (read once: again when home is pulled down, a playlist is made here, or someone else signs in)
    val who by m.profile.collectAsState()
    val list = rememberListing(m, kind, state, Triple(kind, m.refresh to app.layout.made, who?.id))
    val liked by m.liked.ids.collectAsState()
    val whole by m.liked.whole.collectAsState()
    Rows(state) {
        if (kind == "playlists") item(key = "liked") {
            Liked(if (whole) stringResource(R.string.pc_songs, liked.size) else "", open) { m.open(Route.Listing(BrowseModel.LIKED_TITLE, "liked")) }
        }
        items(m, list.all, kind, open)
        if (list.failed != null) item(key = "again") { Again { list.attempt++ } }
    }
}

/** YouTube Music's, as the phone's library page reads them ([YtmLibraryPages]). */
@Composable
private fun YtmRows(app: PcApp, kind: String, open: Boolean, state: LazyListState) {
    val m = app.browse
    val account by YtmAuth.account.collectAsState()
    if (account == null) {
        if (open) BasicText(stringResource(R.string.ytm_library_signin), Modifier.padding(horizontal = 4.dp).pressable(Press.ROW, { app.ytmSignIn() }).padding(14.dp), style = TextStyle(fontSize = 13.sp, color = LocalLook.current.text2))
        return
    }
    val of = YtmLibraryPages.kindFor(Source.YTM, kind)
    var rows by remember(of) { mutableStateOf(YtmLibraryPages.kept(of)) }
    var failed by remember(of) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(of, attempt, m.refresh) {
        failed = false
        withContext(Dispatchers.IO) { runCatching { YtmLibraryPages.load(of) } }.onSuccess { rows = it }.onFailure { failed = rows == null }
    }
    val l = remember(rows) { rows.orEmpty().map(Ytm::item) }
    Rows(state) {
        if (kind == "playlists") item(key = "liked") {
            Liked("", open) { m.open(Route.Listing(app.getString(R.string.lib_liked), YtmLibraryPages.LIKED)) }
        }
        items(m, l, kind, open)
        if (failed) item(key = "again") { Again { attempt++ } }
    }
}

@Composable
private fun Rows(state: LazyListState, content: LazyListScope.() -> Unit) = LazyColumn(Modifier.fillMaxSize(), state, content = content)

private fun LazyListScope.items(m: BrowseModel, l: List<BrowseItem>, kind: String, open: Boolean) = itemsIndexed(l, key = { i, it -> "$i:${it.uri}" }) { _, it ->
    ItemRow(it, kind, open) { m.openItem(it, null) }
}

@Composable
private fun ItemRow(it: BrowseItem, kind: String, open: Boolean, marks: List<Source> = emptyList(), onClick: () -> Unit) =
    LibraryRow(it.title, if (kind == "artists") "" else it.subtitle, open, onClick, marks) {
        val round = kind == "artists"
        Art(it.image, Modifier.size(COVER.dp), if (round) CircleShape else RoundedCornerShape(10.dp), px = 160, glyph = if (round) BIcon.ARTIST else BIcon.NOTE)
    }

@Composable
private fun Liked(sub: String, open: Boolean, onClick: () -> Unit) = LibraryRow(stringResource(R.string.lib_liked), sub, open, onClick) {
    Box(Modifier.size(COVER.dp).background(LocalLook.current.accent, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { Icon(BIcon.HEART_FILL, Color.White, Modifier.size(22.dp)) }
}

/** A list did not come: the way to ask again. */
@Composable
private fun Again(retry: () -> Unit) =
    Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) { RowButton(BIcon.REPEAT, stringResource(R.string.retry), false, onClick = retry) }

/** [marks]: the services that have it, in front of the second line. */
@Composable
private fun LibraryRow(name: String, sub: String, open: Boolean, onClick: () -> Unit, marks: List<Source> = emptyList(), cover: @Composable () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp).pressable(Press.ROW, onClick, name).lit(RoundedCornerShape(16.dp)).padding(horizontal = if (open) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
        cover()
        if (open) Column(Modifier.padding(start = 10.dp).weight(1f)) {
            BasicText(name, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty() || marks.isNotEmpty()) Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (marks.isNotEmpty()) SourceMarks(marks, 14.dp, Modifier.padding(end = 5.dp))
                BasicText(sub, style = TextStyle(fontSize = 11.5.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** ＋ with every source as one: a shared playlist, which opens once it is there. */
private fun newShared(m: BrowseModel) {
    m.menu.portal[NEW] = {
        var closing by remember { mutableStateOf(false) }
        BackHandler { closing = true }
        PlaylistForm(m, null, created = { m.open(Route.Shared(it.id)) }, closing = closing) { m.menu.portal.remove(NEW) }
    }
}

/** ＋ on Spotify: a playlist of the user's own, empty and private; it opens once it is there. */
private fun newPlaylist(app: PcApp) {
    val m = app.browse
    m.menu.portal[NEW] = {
        val name = remember { TextFieldState() }
        var closing by remember { mutableStateOf(false) }
        BackHandler { closing = true }
        Sheet(NEW, stringResource(R.string.pl_create), "", null, { m.menu.portal.remove(NEW) }, closing) { dismiss ->
            NameRow(name) {
                val n = name.text.trim().toString()
                if (n.isNotEmpty()) { dismiss(); app.io.execute { make(app, n) } }
            }
        }
    }
}

private fun make(app: PcApp, name: String) {
    val m = app.browse
    runCatching { m.spotify.change("POST", "/me/playlists", JSONObject().put("name", name).put("public", false).toString()).optString("id").also { check(it.isNotEmpty()) } }
        .onSuccess { id -> app.main.post {
            app.layout.made++
            m.menu.say(R.string.pl_created)
            m.openItem(BrowseItem("playlist", id, "spotify:playlist:$id", name), null)
        } }
        .onFailure { e -> m.menu.say(if ((e as? ApiError)?.code in setOf(401, 403)) R.string.pl_relogin_scope else R.string.action_failed) }
}

private const val NEW = "pc_new_playlist"
private const val COVER = 44f
internal const val TAG_LIBRARY = "pc_library"
