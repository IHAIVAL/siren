package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.SpotifyHistory
import com.oneuibook.siren.next.browse.SpotifyStats
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.WordButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Spotify's own history from the files it mails (the phone's Spotify account > 청취 통계; Spotify's stats screen itself is in its mobile app only). */
internal fun statsRows(app: PcApp): List<Settings> = listOf(Settings(R.string.stats_group,
    Setting.Own(R.string.stats_import, R.string.stats_request, R.string.stats_request_sub, R.string.stats_clear, R.string.stats_note) { StatsFiles(app) }))

@Composable
private fun StatsFiles(app: PcApp) {
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<RecapStore.ImportInfo?>(null) }
    LaunchedEffect(tick) { info = withContext(Dispatchers.IO) { RecapStore.importInfo(app) } }
    fun go(what: () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { withContext(Dispatchers.IO) { what() } } finally { busy = false; tick++ }
            app.browse.refresh++
        }
    }
    SettingRow(stringResource(R.string.stats_request), stringResource(R.string.stats_request_sub)) { WordButton(stringResource(R.string.pc_set_open)) { app.web(SpotifyStats.PRIVACY) } }
    val i = info
    SettingRow(stringResource(R.string.stats_import), when {
        busy -> stringResource(R.string.stats_importing)
        i == null -> stringResource(R.string.stats_import_none)
        else -> stringResource(R.string.stats_import_has, i.plays, SpotifyStats.span(i.from, i.until))
    }) {
        if (i != null) WordButton(stringResource(R.string.pc_storage_clear), Modifier.padding(end = 8.dp), enabled = !busy) { go { RecapStore.clearImport(app) } }
        WordButton(stringResource(R.string.pc_backup_pick), enabled = !busy) { go { app.takeHistory() } }
    }
    Note(stringResource(R.string.stats_note), Modifier.padding(top = 8.dp, bottom = 8.dp), lines = 14)
}

/** Asks which files, and brings in what they hold: the plays, and the saved songs' ✓ at once. Not on the window's thread. */
internal fun PcApp.takeHistory() {
    val files = runCatching { windows.open(getString(R.string.stats_import), getString(R.string.pc_stats_kind), listOf("zip", "json"), many = true) }
        .getOrElse { say(getString(R.string.action_failed)); return }
    if (files.isEmpty()) return
    val r = SpotifyHistory.merge(files.mapNotNull { f -> runCatching { SpotifyHistory.readFile(f.name, f.inputStream()) }.getOrNull() })
    val n = runCatching { if (r.plays.isEmpty()) -1 else RecapStore.importHistory(this, r.plays) }.getOrDefault(-1)
    if (r.liked.isNotEmpty()) browse.liked.learn(r.liked)
    val said = listOfNotNull(if (n >= 0) getString(R.string.stats_import_done, n) else null, if (r.liked.isNotEmpty()) getString(R.string.stats_import_liked, r.liked.size) else null)
    say(if (said.isEmpty()) getString(R.string.stats_import_fail) else said.joinToString("\n"))
}
