package com.oneuibook.siren.next.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.browse.HomePrefs
import com.oneuibook.siren.next.browse.UnifiedRow
import com.oneuibook.siren.next.state.Source

/** 설정 > 홈·탐색 화면: the rows home shows and their order, the chosen mode's (on the PC too). */
@Composable
internal fun HomeRowsSetting(m: BrowseModel) = if (m.unified) UnifiedRows(m) else HomeRowsLook(m)

/** The rows of Spotify's home and the order of the user's five. */
@Composable
private fun HomeRowsLook(m: BrowseModel) {
    val hp = m.homePrefs
    var version by remember { mutableIntStateOf(0) }
    val titles = mapOf("recap" to R.string.home_recap, "recent" to R.string.home_recent,
        "made" to R.string.home_mixes, "again" to R.string.home_again, "today" to R.string.home_today,
        "newforyou" to R.string.home_new_for_you, "playlists" to R.string.home_playlists, "foryou" to R.string.home_heard,
        "liked" to R.string.lib_liked, "savedalbums" to R.string.exp_saved_albums, "artists" to R.string.home_artists,
        "artistrecords" to R.string.home_artist_records_rows, "newalbums" to R.string.exp_new_albums, "charts" to R.string.home_charts)
    fun icon(id: String) = when (id) {
        "recap" -> BIcon.RECAP; "artists", "artistrecords" -> BIcon.ARTIST; "playlists" -> BIcon.LIST; "liked" -> BIcon.HEART
        "savedalbums", "newalbums", "today", "newforyou" -> BIcon.ALBUM; "charts" -> BIcon.WAVE
        "made" -> BIcon.INFINITY; "again" -> BIcon.REPEAT; else -> BIcon.CLOCK
    }
    // (user 12-01: every row the home shows)
    Group(stringResource(R.string.set_home_sections)) {
        HomePrefs.ROWS.forEach { id ->
            var on by remember(version) { mutableStateOf(hp.on(id)) }
            GroupRow(stringResource(titles.getValue(id)), icon(id)) { OneUiSwitch(on) { on = it; hp.set(id, it); m.refresh++ } }
        }
    }
    val order = remember(version) { hp.order() }
    val up = stringResource(R.string.nav_move_up); val down = stringResource(R.string.nav_move_down)
    Group(stringResource(R.string.home_order)) {
        order.forEachIndexed { i, key ->
            if (i > 0) GroupSeparator()
            GroupRow(stringResource(titles.getValue(key))) {
                MoveButton(true, i > 0, up) { hp.setOrder(order.toMutableList().also { l -> l[i] = l[i - 1].also { l[i - 1] = l[i] } }); version++; m.refresh++ }
                MoveButton(false, i < order.size - 1, down) { hp.setOrder(order.toMutableList().also { l -> l[i] = l[i + 1].also { l[i + 1] = l[i] } }); version++; m.refresh++ }
            }
        }
    }
    Group(null) { GroupRow(stringResource(R.string.home_order_reset), BIcon.REPEAT, onClick = { m.prefs.edit().remove("home_order").apply(); version++; m.refresh++ }) }
}

/** 통합 모드: the unified home's rows, each with the source it is from, and the order of the ones that show. */
@Composable
private fun UnifiedRows(m: BrowseModel) {
    val home = m.unifiedHome
    var version by remember { mutableIntStateOf(0) }
    val order = remember(version) { home.order() }
    fun changed() { version++; m.refresh++ }
    @Composable fun sourceName(r: UnifiedRow) = r.source?.let { stringResource(when (it) {
        Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm; Source.LOCAL -> R.string.nav_source_local
    }) }
    Group(stringResource(R.string.set_home_sections)) {
        var recap by remember { mutableStateOf(m.homePrefs.on("recap")) }
        GroupRow(stringResource(R.string.home_recap), BIcon.RECAP) { OneUiSwitch(recap) { recap = it; m.homePrefs.set("recap", it); m.refresh++ } }
        UnifiedRow.entries.forEach { r ->
            var on by remember { mutableStateOf(home.on(r)) }
            GroupRow(stringResource(r.title), r.icon, sourceName(r)) {
                Box(Modifier.padding(start = 10.dp)) { OneUiSwitch(on) { on = it; home.set(r, it); changed() } }
            }
        }
    }
    val shown = order.filter { home.on(it) }
    val up = stringResource(R.string.nav_move_up); val down = stringResource(R.string.nav_move_down)
    fun swap(x: UnifiedRow, y: UnifiedRow) {
        home.setOrder(order.map { if (it == x) y else if (it == y) x else it })
        changed()
    }
    if (shown.isNotEmpty()) Group(stringResource(R.string.home_order)) {
        shown.forEachIndexed { i, r ->
            if (i > 0) GroupSeparator()
            GroupRow(stringResource(r.title), value = sourceName(r)) {
                MoveButton(true, i > 0, up) { swap(r, shown[i - 1]) }
                MoveButton(false, i < shown.size - 1, down) { swap(r, shown[i + 1]) }
            }
        }
    }
    Group(null) { GroupRow(stringResource(R.string.home_order_reset), BIcon.REPEAT, onClick = { home.resetOrder(); changed() }) }
}
