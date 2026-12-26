package com.oneuibook.siren.next.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.SpotifyHistory
import com.oneuibook.siren.next.browse.SpotifyStats
import com.oneuibook.siren.next.browse.read
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Settings > Spotify account > Spotify 청취 통계 (2.0.0 b68 item 10): Spotify's own stats screen (T1); asking Spotify
 * for the data files, bringing their history in and taking it out again (T2), and the account data's saved songs into
 * the ✓ (item 9 F7). The files are read on the phone only.
 */
@Composable
fun SpotifyStatsGroup(m: BrowseModel) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<RecapStore.ImportInfo?>(null) }
    LaunchedEffect(tick) { info = withContext(Dispatchers.IO) { RecapStore.importInfo(ctx) } }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        busy = true
        val app = ctx.applicationContext
        Thread({
            val r = runCatching { SpotifyHistory.read(app, uris) }.getOrNull()
            val n = runCatching { if (r == null || r.plays.isEmpty()) -1 else RecapStore.importHistory(app, r.plays) }.getOrDefault(-1)
            // (F7: YourLibrary.json's saved songs: their ✓ at once, before the liked list has been read through)
            val liked = r?.liked.orEmpty()
            if (liked.isNotEmpty()) m.liked.learn(liked)
            main.post {
                busy = false; tick++; m.refresh++
                val say = listOfNotNull(if (n >= 0) app.getString(R.string.stats_import_done, n) else null,
                    if (liked.isNotEmpty()) app.getString(R.string.stats_import_liked, liked.size) else null)
                Toast.makeText(app, if (say.isEmpty()) app.getString(R.string.stats_import_fail) else say.joinToString("\n"), Toast.LENGTH_LONG).show()
            }
        }, "siren-history").apply { isDaemon = true }.start()
    }
    Group(stringResource(R.string.stats_group)) {
        GroupRow(stringResource(R.string.stats_open), BIcon.RECAP, stringResource(R.string.stats_open_path), { SpotifyStats.open(ctx) })
        GroupRow(stringResource(R.string.stats_request), BIcon.GLOBE, stringResource(R.string.stats_request_sub), { SpotifyStats.openPrivacy(ctx) })
        val i = info
        GroupRow(stringResource(R.string.stats_import), BIcon.DOWNLOAD, when {
            busy -> stringResource(R.string.stats_importing)
            i == null -> stringResource(R.string.stats_import_none)
            else -> stringResource(R.string.stats_import_has, i.plays, SpotifyStats.span(i.from, i.until))
        }, { if (!busy) pick.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "text/plain")) })
        if (i != null && !busy) GroupRow(stringResource(R.string.stats_clear), BIcon.CLOSE, onClick = {
            Thread({ RecapStore.clearImport(ctx.applicationContext); main.post { tick++; m.refresh++ } }, "siren-history").start()
        })
    }
    Caption(stringResource(R.string.stats_note))
}
