package com.oneuibook.siren.next.desktop

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Chip
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.desktop.SoloistCheck.Need
import com.oneuibook.siren.next.desktop.SoloistCheck.Step
import com.oneuibook.siren.next.ui.SirenField
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Locale

/** Spotify's own pages: the user makes the key and gets the file there, Siren fetches neither. */
private const val KEY_PAGE = "https://developer.spotify.com/dashboard/soloist"
private const val FILE_PAGE = "https://developer.spotify.com/documentation/soloist/reference/downloads-and-updates"

/** 설정 > 정보 > Soloist 확인: the steps of [SoloistCheck] from top to bottom, each with what came of it. */
@Composable
fun SoloistPage(app: PcApp) {
    val c = app.soloist
    val r = c.results
    fun open(page: String) { runCatching { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) } }
    fun say(id: Int) = Toast.makeText(app, id, Toast.LENGTH_LONG).show()

    /** One thing to tap, with what it does now, lacks, or found ([came]). */
    @Composable fun Act(name: Int, icon: BIcon, s: Step, came: String?, tap: () -> Unit) {
        val lacks = c.need?.takeIf { it.first == s }?.second
        val pairs = c.busy == Step.PAIR && (s == Step.EXCLUSIVE && c.way == SoloistWay.EXCLUSIVE || s == Step.PASSTHROUGH && c.way == SoloistWay.PASSTHROUGH)
        GroupRow(stringResource(name), icon, when {
            c.busy == s -> stringResource(if (s == Step.PAIR) R.string.sol_pair_wait else R.string.sol_busy)
            pairs -> stringResource(R.string.sol_pair_wait)
            lacks != null -> stringResource(needs(lacks))
            else -> came
        }, tap)
    }

    Caption(stringResource(R.string.sol_intro))

    Group(stringResource(R.string.sol_1)) { GroupRow(stringResource(R.string.sol_key_page), BIcon.GLOBE, "developer.spotify.com", { open(KEY_PAGE) }) }
    Caption(stringResource(R.string.sol_key_page_note))

    Group(stringResource(R.string.sol_2)) {
        GroupRow(stringResource(R.string.sol_file_page), BIcon.GLOBE, "developer.spotify.com", { open(FILE_PAGE) })
        GroupSeparator()
        val title = stringResource(R.string.sol_file_pick)
        Act(R.string.sol_file_pick, BIcon.DOWNLOAD, Step.FILE, file(r)) { if (c.busy == null) pickZip(title)?.let(c::take) }
    }
    Caption(stringResource(R.string.sol_file_note))

    Group(stringResource(R.string.sol_3)) {
        // (not a saved state: what is typed here is nowhere but here, and gone once it is handed over)
        val key = remember { TextFieldState() }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) { SirenField(key, stringResource(R.string.sol_key_field), secret = true) }
        Act(R.string.sol_key_save, BIcon.KEY, Step.KEY, when {
            r.keyRefused != null -> stringResource(R.string.sol_blocked, "${r.keyRefused}")
            c.hasKey -> stringResource(R.string.sol_key_ok)
            r.keyExit != null -> stringResource(R.string.sol_key_failed)
            else -> null
        }) {
            if (c.busy == null) {
                val typed = key.text.toString().trim()
                if (!c.hasFile || c.saveKey(typed)) { if (c.hasFile) wipe(key) else say(R.string.sol_need_file) } else say(R.string.sol_key_bad)
            }
        }
    }
    Caption(stringResource(R.string.sol_key_note))

    val now = r.last
    Group(stringResource(R.string.sol_4)) {
        Act(R.string.sol_start, BIcon.PLAY, Step.START, now?.let { started(it, c.running) }) { c.start() }
        if (now?.answeredMs != null) {
            GroupSeparator()
            Act(R.string.sol_pair, BIcon.DEVICE, Step.PAIR, stringResource(if (now.signedInAtOnce || now.pairedMs != null) R.string.sol_paired else R.string.sol_pair_no)) { c.pair() }
            GroupSeparator()
            Ask(R.string.sol_firewall, r.firewall, SoloistAnswer.SHOWN to R.string.sol_shown, SoloistAnswer.NOT_SHOWN to R.string.sol_not_shown, tap = c::firewall)
        }
        if (c.busy == null && now != null && (now.answeredMs == null || now.exit != null || !r.paired) && c.lines.isNotEmpty()) {
            GroupSeparator()
            var shown by remember { mutableStateOf(false) }
            GroupRow(stringResource(R.string.sol_details), BIcon.LIST, onClick = { shown = !shown })
            if (shown) {
                Caption(stringResource(R.string.sol_details_note))
                Words(c.lines.takeLast(60).joinToString("\n"))
            }
        }
    }
    Caption(stringResource(R.string.sol_4_note))

    Group(stringResource(R.string.sol_5)) {
        Act(R.string.sol_quality, BIcon.WAVE, Step.LOSSLESS, r.qualities?.let { q ->
            if (r.lossless) stringResource(R.string.sol_lossless_yes) + (q.last { it.tier == "lossless" }.bits?.let { " · $it bit" } ?: "")
            else stringResource(R.string.sol_lossless_no, q.lastOrNull()?.tier ?: "?")
        }) { c.quality() }
    }
    Caption(stringResource(R.string.sol_5_note))

    Group(stringResource(R.string.sol_fade_t)) {
        Fade(R.string.sol_fade_windows, r.fadeWindows, { came -> Act(R.string.sol_fade_windows, BIcon.SLIDERS, Step.FADE_WINDOWS, came) { c.fadeWindows() } }, c::heardWindows)
        GroupSeparator()
        Fade(R.string.sol_fade_soloist, r.fadeSoloist, { came -> Act(R.string.sol_fade_soloist, BIcon.SLIDERS, Step.FADE_SOLOIST, came) { c.fadeSoloist() } }, c::heardSoloist)
    }
    Caption(stringResource(R.string.sol_fade_note))

    Group(stringResource(R.string.sol_web_t)) { Act(R.string.sol_web, BIcon.SPOTIFY, Step.WEB, r.web?.let { web(it) }) { c.webApi() } }
    Caption(stringResource(R.string.sol_web_note))

    Group(stringResource(R.string.sol_8)) {
        fun of(w: SoloistWay) = r.starts.lastOrNull { it.way == w }
        Act(R.string.sol_exclusive, BIcon.HEADPHONES, Step.EXCLUSIVE, of(SoloistWay.EXCLUSIVE)?.let { started(it, c.way == SoloistWay.EXCLUSIVE) }) { c.restart(SoloistWay.EXCLUSIVE) }
        if (c.way == SoloistWay.EXCLUSIVE || r.exclusiveStatus != null) {
            GroupSeparator()
            Act(R.string.sol_exclusive_listen, BIcon.PLAY, Step.EXCLUSIVE, r.exclusiveFade?.let { stringResource(R.string.sol_done) }) { c.listenExclusive() }
            if (r.exclusiveFade != null) {
                Ask(R.string.sol_heard, r.exclusiveHeard, SoloistAnswer.SOUNDS to R.string.sol_sounds, SoloistAnswer.SILENT to R.string.sol_mute, tap = c::heardExclusive)
                Ask(R.string.sol_fade_how, r.exclusiveFade.answer, SoloistAnswer.SMOOTH to R.string.sol_smooth, SoloistAnswer.STEPS to R.string.sol_steps, SoloistAnswer.NO_CHANGE to R.string.sol_no_change, tap = c::heardExclusiveFade)
            }
        }
        GroupSeparator()
        Act(R.string.sol_pass, BIcon.SLIDERS, Step.PASSTHROUGH, of(SoloistWay.PASSTHROUGH)?.let { started(it, c.way == SoloistWay.PASSTHROUGH) }) { c.restart(SoloistWay.PASSTHROUGH) }
        if (c.way == SoloistWay.PASSTHROUGH || r.passVolumes != null) {
            GroupSeparator()
            Act(R.string.sol_pass_count, BIcon.SLIDERS, Step.PASSTHROUGH, r.passVolumes?.let { stringResource(R.string.sol_done) }) { c.countVolumes() }
            if (r.passVolumes != null) Ask(R.string.sol_pass_how, r.passHeard, SoloistAnswer.SAME_LOUDNESS to R.string.sol_same, SoloistAnswer.LOUDNESS_MOVED to R.string.sol_moved, tap = c::heardPass)
        }
        GroupSeparator()
        Act(R.string.sol_sleep, BIcon.CLOCK, Step.SLEEP, r.afterSleep?.let { alive(it) }) { c.stillThere(sleep = true) }
        GroupSeparator()
        Act(R.string.sol_wifi, BIcon.LINK, Step.WIFI, r.afterWifi?.let { alive(it) }) { c.stillThere(sleep = false) }
    }
    Caption(stringResource(R.string.sol_8_note))

    Group(stringResource(R.string.sol_report)) {
        GroupRow(stringResource(R.string.sol_copy), BIcon.LIST, onClick = { copy(c.results.text()); say(R.string.copied) })
        Words(r.text())
    }
    Caption(stringResource(R.string.sol_report_note))

    Group(null) {
        if (c.running || c.busy != null) {
            GroupRow(stringResource(R.string.sol_stop), BIcon.PAUSE, onClick = { c.stop() })
            GroupSeparator()
        }
        GroupRow(stringResource(R.string.sol_erase), BIcon.CLOSE, if (c.busy == Step.ERASE) stringResource(R.string.sol_busy) else null, { c.erase() })
    }
    Caption(stringResource(R.string.sol_erase_note))
}

/** Text as it is, small. */
@Composable
private fun Words(text: String) = BasicText(text, Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp), style = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, color = LocalLook.current.text2))

/** A question for the user's eyes or ears, answered with a tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ask(question: Int, now: SoloistAnswer?, vararg answers: Pair<SoloistAnswer, Int>, tap: (SoloistAnswer) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp)) {
        BasicText(stringResource(question), Modifier.padding(bottom = 8.dp), style = TextStyle(fontSize = 15.sp, color = LocalLook.current.text))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((a, name) in answers) Chip(stringResource(name), a == now) { tap(a) }
        }
    }
}

@Composable
private fun Fade(name: Int, f: SoloistFade?, row: @Composable (String?) -> Unit, tap: (SoloistAnswer) -> Unit) {
    row(f?.let { stringResource(if (it.failed || it.sounds == 0) R.string.sol_failed else R.string.sol_done) })
    if (f != null && !f.failed) Ask(R.string.sol_fade_how, f.answer, SoloistAnswer.SMOOTH to R.string.sol_smooth, SoloistAnswer.STEPS to R.string.sol_steps, SoloistAnswer.NO_CHANGE to R.string.sol_no_change, tap = tap)
}

private fun needs(n: Need) = when (n) {
    Need.FILE -> R.string.sol_need_file
    Need.KEY -> R.string.sol_need_key
    Need.START -> R.string.sol_need_start
    Need.PAIR -> R.string.sol_need_pair
    Need.SONG -> R.string.sol_need_song
    Need.LONGER_SONG -> R.string.sol_need_longer
    Need.SIREN_SIGNED_IN -> R.string.sol_need_siren
}

/** An exit code as Windows shows it. */
private fun code(n: Int) = if (n in 0..255) "$n" else "0x%08X".format(Locale.ROOT, n)

@Composable
private fun file(r: SoloistResults): String? = when {
    r.zipRefused == SoloistZip.Why.NOT_FOR_WINDOWS -> stringResource(R.string.sol_file_other)
    r.zipRefused != null -> stringResource(R.string.sol_file_bad)
    r.exeSha == null -> null
    r.version?.refused != null -> stringResource(R.string.sol_blocked, "${r.version.refused}")
    r.exeGone -> stringResource(R.string.sol_file_gone)
    r.version != null && r.version.exit != 0 -> r.version.exit?.let { stringResource(R.string.sol_ended, code(it)) } ?: stringResource(R.string.sol_failed)
    else -> stringResource(R.string.sol_file_ok, r.number ?: "?", "${r.daysLeft ?: "?"}")
}

@Composable
private fun started(s: SoloistStart, running: Boolean): String? = when {
    s.refused != null -> stringResource(R.string.sol_blocked, "${s.refused}")
    s.exit == OLD -> stringResource(R.string.sol_old)
    s.exit != null -> stringResource(R.string.sol_ended, code(s.exit))
    s.unheld -> stringResource(R.string.sol_failed)
    !running -> null
    s.answeredMs == null -> stringResource(R.string.sol_silent)
    else -> stringResource(R.string.sol_started, "%.1f".format(Locale.ROOT, s.answeredMs / 1000.0))
}

@Composable
private fun web(w: SoloistWebApi): String = if (w.soundedMs == null) stringResource(R.string.sol_web_no)
    else if (w.end == null) stringResource(R.string.sol_done) else stringResource(R.string.sol_web_ok, stringResource(if (w.end == SoloistEnd.STOPPED) R.string.sol_web_stop else R.string.sol_web_on))

@Composable
private fun alive(a: SoloistAlive): String = stringResource(if (!a.socket || !a.signedIn) R.string.sol_dead else if (a.status == "playing") R.string.sol_alive else R.string.sol_alive_idle)

/** Soloist's own code for a build past its 90 days. */
private const val OLD = 10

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
