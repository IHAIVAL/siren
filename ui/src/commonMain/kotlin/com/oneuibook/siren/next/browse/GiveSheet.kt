package com.oneuibook.siren.next.browse

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Parcel
import com.oneuibook.siren.next.core.ffi.ParcelState
import com.oneuibook.siren.next.link.Giving
import com.oneuibook.siren.next.link.ended
import com.oneuibook.siren.next.link.wordsOf
import com.oneuibook.siren.next.local.LocalSong

/** Song files to be sent to another of the user's devices, with the heading its sheet shows (a song's name, or the album's). */
class GivePick(val songs: List<LocalSong>, val subtitle: String, val art: String?)

/** Those of [items] whose files can be sent to another of the user's devices; none also while this one is paired with none. */
internal fun givable(ctx: Context, items: List<BrowseItem>): List<LocalSong> {
    val app = ctx.applicationContext as? SirenApp ?: return emptyList()
    if (app.giving?.givable != true) return emptyList()
    val by = app.library.byId()
    return items.mapNotNull { by[it.id]?.takeIf(LocalSong::own) }
}

/** "다른 기기로 보내기" for [songs]; [name], [art]: what they are of. */
internal fun giveEntry(ctx: Context, menu: ItemMenu, songs: List<LocalSong>, name: String, art: String?) =
    com.oneuibook.siren.next.ui.MenuEntry(ctx.getString(R.string.give_title), BIcon.DEVICE) { menu.giving = GivePick(songs, name, art) }

/**
 * "다른 기기로 보내기" (docs/SIREN_LINK_PLAN.md L4): the user's other Sirens in reach; the files of [pick] go to the one that is
 * tapped, and how far they are stands under it while the sheet is open. It goes on without the sheet, and is said when it is done.
 */
@Composable
internal fun GiveSheet(menu: ItemMenu, giving: Giving, pick: GivePick) {
    val peers by giving.peers.collectAsState()
    val parcels by giving.parcels.collectAsState()
    // (what ended before the sheet came is of other songs)
    DisposableEffect(giving) { giving.parcelsSeen(); onDispose { giving.parcelsSeen() } }
    val asked = remember(pick) { mutableStateListOf<String>() }
    val n = stringResource(R.string.n_tracks, pick.songs.size)
    val heading = if (pick.songs.size > 1 && n != pick.subtitle) "${pick.subtitle} · $n" else pick.subtitle
    Sheet(key = "give:" + pick.hashCode(), title = stringResource(R.string.give_title), subtitle = heading,
        art = pick.art, onClose = { menu.giving = null }) {
        if (peers.isEmpty()) Said(stringResource(R.string.give_nobody))
        for (p in peers) {
            // (a Siren from before this knows of no files)
            if (!p.files) { SheetRow(stringResource(R.string.give_old, p.name), BIcon.DEVICE, color = LocalLook.current.text3, glyph = giving.glyph(p)) {}; continue }
            val mine = parcels.filter { it.sent && it.peer == p.id }
            SheetRow(p.name, BIcon.DEVICE, glyph = giving.glyph(p)) {
                // (not twice at once; again once it ended, with the songs that did not get there)
                if (p.id !in asked || mine.all { it.ended }) { if (p.id !in asked) asked += p.id; giving.give(p, pick.songs) }
            }
            for (x in mine) ParcelRows(giving, x)
        }
        // (its device is out of reach now)
        for (x in parcels) if (x.sent && peers.none { it.id == x.peer }) ParcelRows(giving, x)
        Said(stringResource(R.string.give_note))
    }
}

/** How far [p] is, and the way to stop it. */
@Composable
private fun ParcelRows(giving: Giving, p: Parcel) {
    Said(wordsOf(LocalContext.current, p), Modifier.testTag(TAG_PARCEL))
    if (!p.ended) SheetRow(stringResource(R.string.give_stop), BIcon.CLOSE) { giving.stopParcel(p.id) }
}

/** A line to read in a sheet. */
@Composable
internal fun Said(text: String, modifier: Modifier = Modifier) {
    LocalDesk.current?.let { it.AskLine(text, modifier, true); return }
    BasicText(text, modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 10.dp), style = TextStyle(fontSize = 14.sp, color = LocalLook.current.text2, lineHeight = 20.sp))
}

const val TAG_PARCEL = "give_parcel"
