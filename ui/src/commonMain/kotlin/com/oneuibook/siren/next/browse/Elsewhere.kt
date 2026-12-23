package com.oneuibook.siren.next.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The same song from another source, for a song's menu (docs/UNIFIED_MODE_PLAN.md §4.2): which can play it now, finding
 * it there, and "이 곡이 아니에요". The app's own (it asks the services and the phone's music).
 */
interface Elsewhere {
    /** The other sources that can play a song of [it]'s now, in the user's order. */
    fun sources(it: BrowseItem): List<Source>
    /** [it] is on this phone too (a worker thread). */
    fun onPhone(it: BrowseItem): Boolean
    /** The player's id of [it] on [on], null when it is not there or the search failed (a worker thread; it may ask the service). */
    fun find(it: BrowseItem, on: Source): String?
    /** A song of [on] is taken for [it] already. */
    fun isFound(it: BrowseItem, on: Source): Boolean
    /** The player's id of [it] on [on] when it is taken for it already; nobody is asked. */
    fun known(it: BrowseItem, on: Source): String? = if (isFound(it, on)) find(it, on) else null
    /** That song is not [it]: not taken for it again. */
    fun reject(it: BrowseItem, on: Source)
}

/** A source's name. */
internal fun sourceName(s: Source): Int = when (s) {
    Source.SPOTIFY -> R.string.nav_source_spotify
    Source.YTM -> R.string.nav_source_ytm
    Source.LOCAL -> R.string.nav_source_local
}

/** Plays the player's song [id], [it] as another source has it. */
internal fun BrowseActions.playFound(it: BrowseItem, id: String) = when (Source.ofPrefix(id.substringBefore(':'))) {
    Source.SPOTIFY -> playUris(listOf("spotify:track:" + id.substringAfter(':')), 0)
    Source.YTM -> playYtm(listOf(YtmItem(YtmKind.SONG, id.substringAfter(':'), it.title, artist = it.artistName.ifEmpty { it.subtitle }, album = it.albumName,
        thumb = it.image.orEmpty(), durationMs = it.durationMs)), 0)
    Source.LOCAL -> playLocal(listOf(id), 0)
    null -> {}
}

/** "다른 소스로 재생": the other sources that can play the song now; below them, the ones whose song is the wrong one. */
@Composable
internal fun ElsewhereSheet(m: BrowseModel, a: BrowseActions, it: BrowseItem, there: Elsewhere) {
    val menu = m.menu
    val now = remember(it) { there.sources(it) }
    var here by remember(it) { mutableStateOf(false) }
    LaunchedEffect(it) { if (Source.LOCAL in now) here = withContext(Dispatchers.IO) { there.onPhone(it) } }
    Sheet(key = "elsewhere:" + it.uri, title = stringResource(R.string.play_elsewhere), subtitle = it.title, art = it.image, onClose = { menu.elsewhere = null }) { dismiss ->
        for (s in now) if (s != Source.LOCAL || here) {
            val name = stringResource(sourceName(s))
            val looking = stringResource(R.string.elsewhere_looking, name)
            val none = stringResource(R.string.elsewhere_none, name)
            SheetRow(name, BIcon.PLAY_SMALL) {
                dismiss()
                m.ui.launch {
                    if (!there.isFound(it, s) && s != Source.LOCAL) menu.say(looking)
                    val id = withContext(Dispatchers.IO) { runCatching { there.find(it, s) }.getOrNull() }
                    if (id == null) menu.say(none) else a.playFound(it, id)
                }
            }
        }
        for (s in now) if (there.isFound(it, s)) {
            val done = stringResource(R.string.not_this_done)
            SheetRow(stringResource(R.string.not_this_from, stringResource(sourceName(s))), BIcon.CLOSE) {
                dismiss()
                there.reject(it, s)
                menu.say(done)
            }
        }
    }
}
