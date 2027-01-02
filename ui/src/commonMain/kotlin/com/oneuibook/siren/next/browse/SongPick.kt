package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.look.frosted
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Songs being picked for a shared playlist (user 12-13 "공용플리 직접 곡추가 기능 => 바로 검색메뉴 호출해서 체크후
 * 추가하기"): the playlist's "곡 추가" opens search with this set; every song row there, and on the pages opened from it,
 * wears a check box in place of its ⋯ and a tap checks it instead of playing; one Add puts all the checked ones in, in
 * the order they were checked. Songs from any source (this phone, Spotify, YouTube Music songs and videos, user 12-13
 * "영상으로 올라오는 라이브 버전도 추가 가능하게"). A song the playlist already has shows a faint check and is not added twice.
 */
class SongPick(
    /** The shared playlist the songs go to, and its name for the bar. */
    val playlistId: String,
    val name: String,
    /** Its songs' uris when the pick started. */
    val existing: Set<String>,
    /** A short notice at the foot (the app's [ItemMenu.say]). */
    val say: (Int) -> Unit = {},
) {
    /** The checked songs, in the order they were checked. */
    val picked = mutableStateListOf<UnifiedPlaylists.Entry>()

    val count: Int get() = picked.size

    fun has(uri: String): Boolean = picked.any { it.uri == uri }

    /** Already in the playlist: not checked again. */
    fun inPlaylist(uri: String): Boolean = uri in existing

    /** A row tapped: checked, or unchecked when it was; false for a song already in the playlist (nothing changes). */
    fun toggle(e: UnifiedPlaylists.Entry): Boolean {
        if (inPlaylist(e.uri)) return false
        val i = picked.indexOfFirst { it.uri == e.uri }
        if (i >= 0) picked.removeAt(i) else picked += e
        return true
    }

    /** Puts the checked songs in the playlist ([UnifiedPlaylists.addEntries]: Spotify's copy with the next batch); how many went in. */
    fun addTo(pls: UnifiedPlaylists): Int = if (picked.isEmpty()) 0 else pls.addEntries(playlistId, picked.toList())

    companion object {
        fun of(p: UnifiedPlaylists.Playlist, say: (Int) -> Unit = {}): SongPick = SongPick(p.id, p.name, p.tracks.mapTo(HashSet()) { it.uri }, say)

        const val TAG_BAR = "song_pick_bar"
        const val TAG_ADD = "song_pick_add"
        const val TAG_CANCEL = "song_pick_cancel"
        const val TAG_BOX = "song_pick_box"
        const val TAG_VIDEOS = "song_pick_videos"
        /** Room the bar takes over the pages' foot (the bar 64dp, 10dp above the bottom bar). */
        const val ROOM_DP = 82
    }
}

/** Set on the search tab while songs are picked ([BrowseModel.songPick]); null everywhere else. */
val LocalSongPick = staticCompositionLocalOf<SongPick?> { null }

/** A row's check box in pick mode: a squircle, the accent with a white ✓ when checked; faint and checked when [already]. */
@Composable
fun PickBox(on: Boolean, already: Boolean) {
    val look = LocalLook.current
    val say = if (already) "in playlist" else if (on) "checked" else "unchecked"
    Box(Modifier.padding(start = 6.dp, end = 8.dp).size(24.dp).testTag(SongPick.TAG_BOX).semantics { contentDescription = say }
        .alpha(if (already) 0.38f else 1f)
        .then(if (on || already) Modifier.background(if (already) look.text2 else look.accent, SquircleShape)
            else Modifier.border(1.6.dp, look.text3, SquircleShape)),
        contentAlignment = Alignment.Center) {
        if (on || already) Icon(BIcon.CHECK, if (already) Color.White else look.onAccent, Modifier.size(18.dp), size = 14f)
    }
}

/**
 * The bar over a page's foot while its songs are picked: the bottom bar's frosted glass ([frosted], over [back]), ✕, [title]
 * with [line] under it ([lit]: in the accent), then what is done with them ([end]).
 */
@Composable
internal fun FootBar(back: HazeState?, wash: List<Int>?, modifier: Modifier, tag: String, closeTag: String, close: String, onClose: () -> Unit, title: String, line: String, lit: Boolean,
                     end: @Composable RowScope.() -> Unit) {
    val look = LocalLook.current
    Row(modifier.fillMaxWidth().height(64.dp).testTag(tag).frosted(back, SquircleShape, look.dark, wash = wash)
        .padding(start = 6.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).testTag(closeTag).pressable(Press.ICON, onClose, close),
            contentAlignment = Alignment.Center) { Icon(BIcon.CLOSE, look.text2, Modifier.size(22.dp), size = 16f) }
        Column(Modifier.weight(1f).padding(start = 4.dp, end = 10.dp)) {
            BasicText(title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(line, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 12.5.sp, color = if (lit) look.accent else look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}

/**
 * The bar over the search while songs are picked ([FootBar]): ✕ (stop, back to the playlist), "Add to <name>" with how
 * many are checked, and the accent Add pill (faint until one is).
 */
@Composable
fun PickBar(pick: SongPick, back: HazeState?, wash: List<Int>?, modifier: Modifier, onAdd: () -> Unit, onCancel: () -> Unit) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val n = pick.count
    FootBar(back, wash, modifier, SongPick.TAG_BAR, SongPick.TAG_CANCEL, ctx.getString(R.string.cancel), onCancel, ctx.getString(R.string.upl_pick_title, pick.name),
        if (n == 0) ctx.getString(R.string.upl_pick_hint) else ctx.getString(R.string.upl_pick_count, n), n > 0) {
        Row(Modifier.height(42.dp).testTag(SongPick.TAG_ADD).alpha(if (n == 0) 0.45f else 1f)
            .pressable(Press.BUTTON, { if (pick.count > 0) onAdd() }).background(look.accent, SquircleShape).padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.PLUS, Color.White, Modifier.size(18.dp), size = 15f)
            BasicText(ctx.getString(R.string.upl_pick_add), Modifier.padding(start = 5.dp),
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
        }
    }
}

/**
 * Under YouTube Music's results while songs are picked (user 12-13 "영상으로 올라오는 라이브 버전도 추가 가능하게"): the
 * term's videos from YouTube Music's Videos filter, official videos and uploads such as live versions, which the plain
 * answer keeps only a few of; each a checkable row. Nothing when there are none or the search fails.
 */
@Composable
fun PickVideos(q: String) {
    val ctx = LocalContext.current
    var got by remember(q) { mutableStateOf<List<YtmItem>?>(null) }
    LaunchedEffect(q) { got = withContext(Dispatchers.IO) { runCatching { Ytm.catalog.searchVideos(q) }.getOrDefault(emptyList()) } }
    val l = got
    if (l == null) { Skeleton.TrackRows(3); return }
    if (l.isEmpty()) return
    Column(Modifier.testTag(SongPick.TAG_VIDEOS)) {
        SectionTitle(ctx.getString(R.string.upl_pick_videos))
        l.forEach { v ->
            TrackRow(BrowseItem(YTM_ROW, v.id, "ytm:" + v.id, v.title, v.subtitle.ifEmpty { v.artist }, v.thumb.ifEmpty { null },
                durationMs = v.durationMs, artistName = v.artist), false, {}, marks = listOf(com.oneuibook.siren.next.state.Source.YTM), line = ytmVideoLine(v.subtitle, v.artist))
        }
    }
}
