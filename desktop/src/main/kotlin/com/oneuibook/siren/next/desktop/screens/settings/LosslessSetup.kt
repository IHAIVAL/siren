package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Dialog
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PLAIN
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.soft
import com.oneuibook.siren.next.spotify.soloist.SetUp
import com.oneuibook.siren.next.spotify.soloist.SoloistView
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Job
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import kotlinx.coroutines.delay

/** A step of the first setup; the one to be done is `selected`. */
internal const val TAG_SETUP_STEP = "pc_setup_step"

/**
 * Spotify's lossless for the first time: four steps, one of them to be done, the ones before it with a tick and the ones after it faint
 * (docs/SOLOIST_SCREENS.md 3). It goes on by itself, and where it stands is on the disk: closed and opened again it is where it was.
 */
@Composable
internal fun LosslessSetup(app: PcApp) {
    val s = app.soloist
    val v = SoloistView(s)
    val at = v.setUp
    /** A step gone back to; the next change of [at] is the way on again. */
    var back by remember(at) { mutableStateOf<SetUp?>(null) }
    val now = back ?: at
    Dialog("lossless", stringResource(R.string.sol_setup), "", null, { app.shell.setup = false; if (s.job == Job.PAIR) s.stopPairing() }, width = 520) { dismiss ->
        for (step in SetUp.entries) {
            val done = step < at || step == SetUp.LOSSLESS && s.quality?.lossless == true
            StepRow(step, done, step == now, if (done && step != now) { { back = step } } else if (step == at && back != null) { { back = null } } else null)
            if (step == now) Column(Modifier.fillMaxWidth().padding(start = 46.dp, end = 14.dp, bottom = 14.dp)) {
                when (step) {
                    SetUp.FILE -> ProgramStep(app, v)
                    SetUp.KEY -> KeyStep(app, v)
                    SetUp.CONNECT -> ConnectStep(app, v)
                    SetUp.LOSSLESS -> LosslessStep(app, v, dismiss)
                }
            }
        }
    }
}

@Composable
private fun StepRow(step: SetUp, done: Boolean, now: Boolean, open: (() -> Unit)?) {
    val look = LocalLook.current
    val name = stringResource(when (step) { SetUp.FILE -> R.string.sol_s1; SetUp.KEY -> R.string.sol_s2; SetUp.CONNECT -> R.string.sol_s3; SetUp.LOSSLESS -> R.string.sol_s4 })
    Row(Modifier.fillMaxWidth().heightIn(min = 38.dp).testTag(TAG_SETUP_STEP).semantics { selected = now }.then(if (open != null) Modifier.hit(open, mark = Mark.TABLE) else Modifier).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).background(if (now || done) look.accent else look.soft, CircleShape), contentAlignment = Alignment.Center) {
            if (done) Icon(BIcon.CHECK, Color.White, Modifier.size(12.dp)) else Words("${step.ordinal + 1}", ink(12f, if (now) Color.White else look.text2, STRONG))
        }
        Words(name, ink(if (now) 15f else Sizes.BODY, if (now) look.text else if (done || open != null) look.text2 else look.text3, if (now) STRONG else PLAIN), Modifier.padding(start = 14.dp))
    }
}

/** The buttons of a step, under its words. */
@Composable
private fun Buttons(content: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { content() }

/** What went wrong, or is going on. */
@Composable
private fun Told(l: SoloistView.Line?, wrong: Boolean) { if (l != null) Words(words(l), ink(13f, if (wrong) LocalLook.current.accent else LocalLook.current.text2, line = 1.4f), Modifier.padding(top = 10.dp), lines = 5) }

@Composable
private fun ProgramStep(app: PcApp, v: SoloistView) {
    val s = app.soloist
    val look = LocalLook.current
    val pick = stringResource(R.string.sol_file_pick)
    val wrong = s.refused?.first == Job.FILE || s.refused?.first == Job.FETCH
    var more by remember { mutableStateOf(false) }
    Note(stringResource(R.string.sol_s1_note), lines = 6)
    if (s.job == Job.FETCH) Spacer(Modifier.padding(top = 12.dp).fillMaxWidth().height(4.dp).drawBehind {
        val r = CornerRadius(size.height / 2f)
        drawRoundRect(look.soft, cornerRadius = r)
        drawRoundRect(look.accent, size = Size(size.width * s.fetched, size.height), cornerRadius = r)
    })
    if (wrong || s.job == Job.FETCH || s.job == Job.FILE || s.hasFile) Told(v.file, wrong)
    Buttons {
        WordButton(words(v.fetch), main = s.job != Job.FETCH && !s.hasFile, enabled = s.job == null || s.job == Job.FETCH) { if (s.job == Job.FETCH) s.stopFetching() else s.fetch() }
        WordButton(pick, Modifier.padding(start = 8.dp), enabled = s.job == null) { pickZip(pick)?.let(s::take) }
        WordLink(stringResource(R.string.sol_more), Modifier.padding(start = 6.dp), on = more) { more = !more }
    }
    if (!more) return
    Note(stringResource(R.string.sol_file_note), Modifier.padding(top = 12.dp), lines = 8)
    Row(Modifier.padding(top = 4.dp)) {
        WordLink(stringResource(R.string.sol_file_page)) { app.web(SoloistView.FILE_PAGE) }
        WordLink(stringResource(R.string.sol_notices)) { app.web(SoloistView.NOTICES_PAGE) }
    }
}

@Composable
private fun KeyStep(app: PcApp, v: SoloistView) {
    val s = app.soloist
    var typing by remember { mutableStateOf(false) }
    var bad by remember { mutableStateOf(false) }
    Note(stringResource(R.string.sol_s2_note), lines = 6)
    if (bad) Words(stringResource(R.string.sol_key_bad), ink(13f, LocalLook.current.accent), Modifier.padding(top = 10.dp), lines = 2)
    else Told(v.key, s.refused?.first == Job.KEY)
    Buttons {
        WordButton(stringResource(R.string.sol_key_page), icon = BIcon.GLOBE) { app.web(SoloistView.KEY_PAGE) }
        // (the clipboard is looked at when this is pressed, and at no other time)
        WordButton(stringResource(R.string.sol_key_paste), Modifier.padding(start = 8.dp), main = true, enabled = s.job == null) { bad = !s.saveKey(copied()) }
        WordLink(stringResource(R.string.sol_key_type), Modifier.padding(start = 6.dp), on = typing) { typing = !typing }
    }
    if (typing) {
        // (not a saved state: what is typed here is nowhere but here, and gone once it is handed over)
        val key = remember { TextFieldState() }
        fun done() { if (s.job == null) { bad = !s.saveKey(key.text.toString().trim()); if (!bad) wipe(key) } }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(key, stringResource(R.string.sol_key_field), Modifier.weight(1f), enter = ::done, secret = true)
            WordButton(stringResource(R.string.sol_key_save), Modifier.padding(start = 8.dp), enabled = s.job == null, onClick = ::done)
        }
    }
    Note(stringResource(R.string.sol_key_note), Modifier.padding(top = 12.dp), lines = 6)
}

@OptIn(ExperimentalComposeUiApi::class)
private fun wipe(key: TextFieldState) { key.clearText(); key.undoState.clearHistory() }

@Composable
private fun ConnectStep(app: PcApp, v: SoloistView) {
    val s = app.soloist
    val stuck = v.stuck
    Note(stringResource(R.string.sol_s3_note, v.name), lines = 6)
    // (the switch was put off in between: nothing waits then)
    if (!s.on) { Buttons { WordButton(stringResource(R.string.sol_s3), main = true) { app.useSoloist(true) } }; return }
    if (stuck != null) {
        Told(stuck, true)
        Buttons {
            when (s.step) {
                Step.SIGNED_OUT -> WordButton(stringResource(R.string.connect_spotify), main = true) { if (!app.account.signIn()) { app.shell.setup = false; app.browse.open(Route.Settings("guide")) } }
                Step.NOT_LISTED -> WordButton(stringResource(R.string.sol_pair_again), main = true, enabled = s.job == null) { s.pair() }
                else -> WordButton(stringResource(R.string.retry), main = true, enabled = s.job == null) { s.tryAgain() }
            }
        }
        return
    }
    var long by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(LONG_MS); long = true }
    Words(stringResource(if (s.step == Step.STARTING) R.string.sol_starting else R.string.sol_waiting), ink(13.5f, LocalLook.current.text, STRONG), Modifier.padding(top = 12.dp))
    if (long) Note(stringResource(R.string.sol_firewall), Modifier.padding(top = 8.dp), lines = 6)
    if (s.job == Job.PAIR) Buttons { WordButton(stringResource(R.string.sol_stop_wait)) { s.stopPairing() } }
}

@Composable
private fun LosslessStep(app: PcApp, v: SoloistView, dismiss: () -> Unit) {
    val came = app.soloist.quality?.lossless == true
    Note(stringResource(R.string.sol_s4_note, v.name), lines = 6)
    if (came) Words(stringResource(R.string.sol_done, v.figures), ink(13.5f, LocalLook.current.text, STRONG), Modifier.padding(top = 12.dp), lines = 2)
    else Note(stringResource(R.string.sol_s4_play), Modifier.padding(top = 8.dp), lines = 4)
    Buttons { WordButton(stringResource(if (came) R.string.close else R.string.upd_later), main = came, onClick = dismiss) }
}

/** How long the third step waits before it says what may keep the PC out of the phone's list. */
private const val LONG_MS = 20_000L
