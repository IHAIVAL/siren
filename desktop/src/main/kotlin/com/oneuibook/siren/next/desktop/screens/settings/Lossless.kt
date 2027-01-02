package com.oneuibook.siren.next.desktop.screens.settings

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Toggle
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.spotify.soloist.SoloistView
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Job
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

internal const val TAG_LOSSLESS = "pc_lossless"
internal const val TAG_EVEN = "pc_lossless_even"

/**
 * Whether the way to lossless in Spotify's app is to be shown again (docs/SOLOIST_SCREENS.md 4): two different songs in a row came in
 * less, and none ever came lossless to this PC.
 */
internal class LosslessHint(private val prefs: SharedPreferences) {
    var due by mutableStateOf(false); private set
    private var poor: String? = null

    /** [song] plays from Soloist; [lossless] null: how it comes is not known yet. */
    fun heard(song: String?, lossless: Boolean?) {
        if (song == null || lossless == null) return
        if (lossless) { poor = null; due = false; if (!prefs.getBoolean(CAME, false)) prefs.edit().putBoolean(CAME, true).apply(); return }
        if (poor != null && poor != song && !prefs.getBoolean(CAME, false)) due = true
        poor = song
    }

    private companion object { const val CAME = "pc_lossless_came" }
}

/** Takes away all that lossless playing keeps on this PC, once the user says yes to it. */
internal fun PcApp.askErase() = browse.menu.ask(ItemMenu.Ask(getString(R.string.sol_erase_ask), getString(R.string.sol_erase_note), null, getString(R.string.sol_erase_yes), getString(R.string.cancel), BIcon.CLOSE) { if (it) eraseSoloist() })

/** Spotify's lossless in the settings: one switch with one line, one button if there is something to do, and the rest folded under it. */
@Composable
internal fun Lossless(app: PcApp) {
    val s = app.soloist
    val v = SoloistView(s)
    val title = stringResource(R.string.sol_title)
    SettingRow(title, words(v.status), Modifier.testTag(TAG_LOSSLESS)) {
        v.way?.let { way ->
            WordButton(stringResource(when (way) {
                SoloistView.Way.SET_UP -> R.string.sol_go_on
                SoloistView.Way.FETCH -> R.string.sol_fetch_new
                SoloistView.Way.RETRY -> R.string.retry
                SoloistView.Way.PAIR -> R.string.sol_pair_again
            }), Modifier.padding(end = 14.dp), main = way == SoloistView.Way.SET_UP || way == SoloistView.Way.FETCH, enabled = way == SoloistView.Way.SET_UP || s.job == null) {
                when (way) {
                    SoloistView.Way.SET_UP -> app.shell.setup = true
                    SoloistView.Way.FETCH -> s.fetch()
                    SoloistView.Way.RETRY -> s.tryAgain()
                    SoloistView.Way.PAIR -> { s.pair(); app.shell.setup = true }
                }
            }
        }
        Toggle(s.on, title) { on ->
            app.useSoloist(on)
            if (on && !(s.hasFile && s.hasKey && s.step != Step.PAIRING)) app.shell.setup = true
        }
    }
    if (s.on && s.hasFile && s.hasKey) {
        val even = stringResource(R.string.sol_even)
        var evened by remember { mutableStateOf(s.evened) }
        SettingRow(even, stringResource(R.string.sol_even_note), Modifier.testTag(TAG_EVEN)) { Toggle(evened, even) { evened = it; app.evenSoloist(it) } }
    }
    // (what is on its way, or did not come: beside the button that asked for it)
    if (s.hasFile && (s.job == Job.FETCH || s.job == Job.FILE || s.refused?.first == Job.FETCH || s.refused?.first == Job.FILE || s.hasNew)) v.file?.let {
        SettingRow(words(it)) { if (s.job == Job.FETCH) WordButton(stringResource(R.string.sol_fetch_stop)) { s.stopFetching() } else if (s.refused?.first == Job.FETCH) WordButton(stringResource(R.string.retry)) { s.fetch() } }
    } else v.soon?.let { SettingRow(stringResource(R.string.sol_soon, it.toInt())) { WordButton(stringResource(R.string.sol_fetch_new), enabled = s.job == null) { s.fetch() } } }
    if (app.hint.due) SettingRow(stringResource(R.string.sol_not_lossless)) { WordButton(stringResource(R.string.sol_how_open)) { app.shell.setup = true } }
    if (!s.hasFile && !s.hasKey) return
    var more by rememberSaveable { mutableStateOf(false) }
    WordLink(stringResource(R.string.sol_more), Modifier.padding(top = 6.dp), on = more) { more = !more }
    if (more) More(app, v)
}

@Composable
private fun More(app: PcApp, v: SoloistView) {
    val s = app.soloist
    val pick = stringResource(R.string.sol_file_pick)
    val still = s.job == null
    SettingRow(stringResource(R.string.sol_program), v.file?.let { words(it) }) {
        if (s.job != Job.FETCH) WordButton(words(v.fetch), enabled = still) { s.fetch() } else WordButton(words(v.fetch)) { s.stopFetching() }
        WordButton(pick, Modifier.padding(start = 8.dp), enabled = still) { pickZip(pick)?.let(s::take) }
    }
    SettingRow(stringResource(R.string.sol_pair), if (s.step == Step.NOT_LISTED) stringResource(R.string.sol_other_account) else null) {
        WordButton(stringResource(R.string.sol_pair_other), enabled = still && s.hasFile && s.hasKey) { s.pair(); app.shell.setup = true }
    }
    SettingRow(stringResource(R.string.sol_erase), stringResource(R.string.sol_erase_note)) { WordButton(stringResource(R.string.sol_erase), enabled = still) { app.askErase() } }
    Note(stringResource(R.string.sol_net_note), Modifier.padding(top = 10.dp))
    Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        WordLink(stringResource(R.string.sol_file_page)) { app.web(SoloistView.FILE_PAGE) }
        WordLink(stringResource(R.string.sol_notices)) { app.web(SoloistView.NOTICES_PAGE) }
    }
}

/** Windows' own window for picking the zip; null: closed. */
internal fun pickZip(title: String): File? {
    val d = FileDialog(null as Frame?, title, FileDialog.LOAD)
    // (the one for Linux or the Mac too: seen and picked, it is told what it is, not looked for in an empty window)
    d.file = "*.zip;*.tar.gz;*.tgz"
    d.isVisible = true
    return d.files.firstOrNull()
}
