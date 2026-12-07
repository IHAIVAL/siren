package com.oneuibook.siren.next.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.SpotifyStats

/** Settings > Spotify account > Spotify 청취 통계 (2.0.0 b68 item 10): Spotify's own stats screen (T1). */
@Composable
fun SpotifyStatsGroup(@Suppress("UNUSED_PARAMETER") m: BrowseModel) {
    val ctx = LocalContext.current
    Group(stringResource(R.string.stats_group)) {
        GroupRow(stringResource(R.string.stats_open), BIcon.RECAP, stringResource(R.string.stats_open_path), { SpotifyStats.open(ctx) })
    }
}
