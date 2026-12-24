package com.oneuibook.siren.next.desktop

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.desktop.SpotifySoloist.Job
import com.oneuibook.siren.next.settings.OneUiSwitch
import com.oneuibook.siren.next.ui.SirenField
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** 설정 > 소리 > Spotify 무손실 재생: how Soloist stands, and the steps the user takes for it. What it says is [SoloistView]'s. */
@Composable
fun SoloistPage(app: PcApp) {
    val s = app.soloist
    val v = SoloistView(s, app.device.hifi)
    fun open(page: String) { runCatching { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) } }
    fun say(id: Int) = Toast.makeText(app, id, Toast.LENGTH_LONG).show()

    Caption(stringResource(R.string.sol_intro))
    Group(null) {
        var on by remember { mutableStateOf(s.on) }
        GroupRow(stringResource(R.string.sol_use), BIcon.WAVE) { OneUiSwitch(on && s.on) { on = it; app.useSoloist(it) } }
        GroupSeparator()
        // (something at the row's end, if nothing: the words get lines of their own below, and are never cut)
        GroupRow(stringResource(R.string.set_status), BIcon.INFO, words(v.status)) {}
        if (v.stuck) {
            GroupSeparator()
            GroupRow(stringResource(R.string.retry), BIcon.REPEAT, onClick = { s.tryAgain() })
        }
        if (v.connected) {
            GroupSeparator()
            GroupRow(stringResource(R.string.sol_quality), BIcon.HEADPHONES, v.arrives ?: stringResource(R.string.sol_quality_none))
        }
    }
    if (v.connected) {
        if (v.lossy) Caption(stringResource(R.string.sol_not_lossless))
        Caption(stringResource(R.string.sol_how_t) + "\n" + stringResource(R.string.sol_how, SoloistView.NAME))
    }
    Caption(stringResource(R.string.sol_net_note))

    Group(stringResource(R.string.sol_1)) { GroupRow(stringResource(R.string.sol_key_page), BIcon.GLOBE, "developer.spotify.com", { open(SoloistView.KEY_PAGE) }) }
    Caption(stringResource(R.string.sol_key_page_note))

    Group(stringResource(R.string.sol_2)) {
        GroupRow(words(v.fetch), BIcon.DOWNLOAD, v.file?.let { words(it) }, { if (s.job == Job.FETCH) s.stopFetching() else s.fetch() })
        GroupSeparator()
        val title = stringResource(R.string.sol_file_pick)
        GroupRow(title, BIcon.STORAGE, onClick = { if (s.job == null) pickZip(title)?.let(s::take) })
        GroupSeparator()
        GroupRow(stringResource(R.string.sol_file_page), BIcon.GLOBE, "developer.spotify.com", { open(SoloistView.FILE_PAGE) })
        GroupSeparator()
        GroupRow(stringResource(R.string.sol_notices), BIcon.GLOBE, "developer.spotify.com", { open(SoloistView.NOTICES_PAGE) })
    }
    Caption(stringResource(R.string.sol_file_note))

    Group(stringResource(R.string.sol_3)) {
        // (not a saved state: what is typed here is nowhere but here, and gone once it is handed over)
        val key = remember { TextFieldState() }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) { SirenField(key, stringResource(R.string.sol_key_field), secret = true) }
        GroupRow(stringResource(R.string.sol_key_save), BIcon.KEY, v.key?.let { words(it) }, {
            when {
                s.job != null -> {}
                !s.hasFile -> say(R.string.sol_need_file)
                s.saveKey(key.text.toString().trim()) -> wipe(key)
                else -> say(R.string.sol_key_bad)
            }
        })
    }
    Caption(stringResource(R.string.sol_key_note))

    Group(stringResource(R.string.sol_4)) {
        GroupRow(stringResource(R.string.sol_pair), BIcon.DEVICE, v.pair?.let { words(it) }, {
            when {
                s.job == Job.PAIR -> s.stopPairing()
                s.job != null -> {}
                !v.canPair -> say(if (s.hasFile) R.string.sol_need_key else R.string.sol_need_file)
                else -> s.pair()
            }
        })
    }
    Caption(stringResource(R.string.sol_pair_note, SoloistView.NAME))

    Group(null) { GroupRow(stringResource(R.string.sol_erase), BIcon.CLOSE, v.erase?.let { words(it) }, { app.eraseSoloist() }) }
    Caption(stringResource(R.string.sol_erase_note))
}

@Composable
private fun words(l: SoloistView.Line): String {
    val with = l.with.map { if (it is SoloistView.Line) words(it) else it }
    return if (with.isEmpty()) stringResource(l.id) else stringResource(l.id, *with.toTypedArray())
}

@OptIn(ExperimentalComposeUiApi::class)
private fun wipe(key: TextFieldState) { key.clearText(); key.undoState.clearHistory() }

/** Windows' own window for picking the zip; null: closed. */
private fun pickZip(title: String): File? {
    val d = FileDialog(null as Frame?, title, FileDialog.LOAD)
    // (the one for Linux or the Mac too: seen and picked, it is told what it is, not looked for in an empty window)
    d.file = "*.zip;*.tar.gz;*.tgz"
    d.isVisible = true
    return d.files.firstOrNull()
}
