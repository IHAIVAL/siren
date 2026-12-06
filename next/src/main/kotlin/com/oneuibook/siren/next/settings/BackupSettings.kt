package com.oneuibook.siren.next.settings

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** The lyrics folder the player keeps its found lyrics in (SirenApp: cacheDir/lyrics). */
const val LYRICS_DIR = "lyrics"

/**
 * Settings > Storage > Backup (old StoragePage backup group): save the settings (and the lyrics, when on) to a file the
 * user picks, read them back from one; sign-ins and keys never go in. After a read the app starts its screen again.
 */
@Composable
internal fun BackupGroup(m: BrowseModel, a: BrowseActions) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val b = remember { SettingsBackup(m.prefs, File(ctx.cacheDir, LYRICS_DIR), ctx.filesDir) }
    val io = remember { Executors.newSingleThreadExecutor() }
    val main = remember { Handler(Looper.getMainLooper()) }
    fun say(s: String, long: Boolean = false) = main.post { Toast.makeText(app, s, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show() }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) io.execute {
            val songs = runCatching { app.contentResolver.openOutputStream(u, "wt")?.use { b.writeTo(it) } ?: -1 }.getOrDefault(-1)
            say(when {
                songs < 0 -> app.getString(R.string.action_failed)
                songs > 0 -> app.getString(R.string.backup_saved_lyrics, songs)
                else -> app.getString(R.string.backup_saved)
            })
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) io.execute {
            val got = runCatching { app.contentResolver.openInputStream(u)?.use { b.readFrom(it) } }.getOrNull()
            if (got == null) { say(app.getString(R.string.backup_bad_file), true); return@execute }
            say(if (got.songs > 0) app.getString(R.string.backup_restored_lyrics, got.settings, got.songs) else app.getString(R.string.backup_restored, got.settings))
            main.post {
                a.settingsRestored()
                (ctx as? Activity)?.takeIf { !it.isFinishing && !it.isDestroyed }?.recreate()
            }
        }
    }
    var lyr by remember { mutableStateOf(b.withLyrics()) }
    Group(stringResource(R.string.backup_group)) {
        GroupRow(stringResource(R.string.backup_export), BIcon.DOWNLOAD, onClick = {
            save.launch("siren-settings-" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".json")
        })
        Toggle(BIcon.LYRICS, stringResource(R.string.backup_with_lyrics), lyr) { lyr = it; b.setWithLyrics(it) }
        GroupRow(stringResource(R.string.backup_import), BIcon.STORAGE, onClick = {
            open.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        })
    }
    Caption(stringResource(R.string.backup_note))
}
