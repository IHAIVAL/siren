package com.oneuibook.siren.next.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.keep.ArtistAhead
import com.oneuibook.siren.next.keep.ArtistKeep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Settings > Storage > 가수 페이지 (ARTIST_PAGE_PLAN K8): made ready ahead on or off, how many of my artists are kept
 * and their size, and deleting them (made again as pages are opened and by the next run). Not in the settings backup:
 * it can all be had again.
 */
@Composable
fun ArtistKeepGroup(m: BrowseModel) {
    val ctx = LocalContext.current
    val keep = remember { ArtistKeep.of(ctx) }
    var on by remember { mutableStateOf(ArtistAhead.enabled(ctx)) }
    var tick by remember { mutableIntStateOf(0) }
    var line by remember { mutableStateOf("…") }
    val cleared = stringResource(R.string.cleared)
    LaunchedEffect(tick) {
        line = withContext(Dispatchers.IO) {
            val n = keep.mineIds().count { keep.get(it) != null }
            ctx.getString(R.string.artist_keep_count, n, mb(keep.bytes() + keep.seenBytes()))
        }
    }
    Group(stringResource(R.string.artist_keep_group)) {
        Toggle(BIcon.ARTIST, stringResource(R.string.artist_keep_on), on) {
            on = it; m.prefs.edit().putBoolean(ArtistAhead.PREF, it).apply()
        }
        GroupRow(stringResource(R.string.artist_keep_status), BIcon.STORAGE, line, { tick++ })
        GroupRow(stringResource(R.string.artist_keep_clear), BIcon.CLOSE, onClick = {
            keep.clear()
            m.spotify.pinDir?.listFiles()?.forEach { it.delete() }
            tick++
            Toast.makeText(ctx, cleared, Toast.LENGTH_SHORT).show()
        })
    }
    Caption(stringResource(R.string.artist_keep_note))
}

private fun mb(b: Long) = if (b < 1024 * 1024) "%d KB".format(b / 1024) else "%.1f MB".format(b / (1024.0 * 1024.0))
