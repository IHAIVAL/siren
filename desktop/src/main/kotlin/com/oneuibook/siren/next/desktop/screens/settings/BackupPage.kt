package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.app.backup
import com.oneuibook.siren.next.desktop.app.saveBackup
import com.oneuibook.siren.next.desktop.app.takeBackup
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.WordButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The settings to a file and back (the phone's Storage > Backup). */
internal fun backupRows(app: PcApp): List<Settings> = listOf(Settings(R.string.backup_group,
    Setting.Own(R.string.backup_export, R.string.backup_import, R.string.backup_note, R.string.pc_backup_across) { BackupFiles(app) },
    Setting.Turn(R.string.backup_with_lyrics, on = { app.backup().withLyrics() }) { app.backup().setWithLyrics(it) }))

@Composable
private fun BackupFiles(app: PcApp) {
    val scope = rememberCoroutineScope()
    // (one of Windows' windows at a time)
    var busy by remember { mutableStateOf(false) }
    fun go(what: PcApp.() -> Unit) {
        if (busy) return
        busy = true
        scope.launch { try { withContext(Dispatchers.IO) { app.what() } } finally { busy = false } }
    }
    SettingRow(stringResource(R.string.backup_export)) { WordButton(stringResource(R.string.pc_backup_save), enabled = !busy) { go { saveBackup() } } }
    SettingRow(stringResource(R.string.backup_import)) { WordButton(stringResource(R.string.pc_backup_pick), enabled = !busy) { go { takeBackup() } } }
    Note(stringResource(R.string.pc_backup_across), Modifier.padding(top = 8.dp), lines = 8)
    Note(stringResource(R.string.backup_note), Modifier.padding(top = 4.dp, bottom = 8.dp), lines = 8)
}
