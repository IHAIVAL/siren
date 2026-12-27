package com.oneuibook.siren.next.browse

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.inputText
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.link.Link
import com.oneuibook.siren.next.settings.openPage
import com.oneuibook.siren.next.settings.words
import com.oneuibook.siren.next.spotify.soloist.LosslessPlayer
import com.oneuibook.siren.next.spotify.soloist.SetUp
import com.oneuibook.siren.next.spotify.soloist.SoloistView
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Job
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import com.oneuibook.siren.next.ui.SirenField

/** A step of the first setup; the one to be done is `selected`. */
internal const val TAG_SETUP_STEP = "lossless_step"
internal const val TAG_SETUP_KEY = "lossless_key"

/**
 * Spotify 무손실 for the first time (docs/SOLOIST_SCREENS.md 3): four steps, one of them to be done, the ones before it with a tick and
 * the ones after it faint. It goes on by itself, and where it stands is the player's: closed and opened again it is where it was, and
 * it is still there when the user comes back from Spotify's page or app.
 */
@Composable
internal fun LosslessSetup(app: SirenApp, a: BrowseActions) {
    val l = app.lossless
    val p = l.player?.takeIf { l.offered && l.missing == null } ?: return
    val s = p.soloist
    val v = SoloistView(s)
    Sheet("lossless", stringResource(R.string.sol_setup), "", null, { l.setup = false; if (s.job == Job.PAIR) s.stopPairing() }) { dismiss ->
        // (where it stands is asked anew when [SpotifySoloist.step] moves: that it is ready is no state of its own)
        val at = s.step.let { v.setUp }
        /** A step gone back to; the next change of [at] is the way on again. */
        var back by remember(at) { mutableStateOf<SetUp?>(null) }
        val now = back ?: at
        for (step in SetUp.entries) {
            val done = step < at || step == SetUp.LOSSLESS && s.quality?.lossless == true
            StepRow(step, done, step == now, if (done && step != now) ({ back = step }) else if (step == at && back != null) ({ back = null }) else null)
            if (step == now) Column(Modifier.fillMaxWidth().padding(start = 58.dp, end = 20.dp, bottom = 14.dp)) {
                when (step) {
                    SetUp.FILE -> ProgramStep(s, v)
                    SetUp.KEY -> KeyStep(s, v)
                    SetUp.CONNECT -> ConnectStep(app, a, p, v)
                    SetUp.LOSSLESS -> LosslessStep(app, s, v, dismiss)
                }
            }
        }
    }
}

@Composable
private fun StepRow(step: SetUp, done: Boolean, now: Boolean, open: (() -> Unit)?) {
    val look = LocalLook.current
    val name = stringResource(when (step) { SetUp.FILE -> R.string.sol_s1; SetUp.KEY -> R.string.sol_s2; SetUp.CONNECT -> R.string.sol_s3; SetUp.LOSSLESS -> R.string.sol_s4 })
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(TAG_SETUP_STEP).semantics { selected = now }.pressable(Press.ROW, open).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).background(if (now || done) look.accent else look.chip, CircleShape), contentAlignment = Alignment.Center) {
            if (done) Icon(BIcon.CHECK, Color.White, Modifier.size(24.dp), size = 14f)
            else BasicText("${step.ordinal + 1}", style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (now) Color.White else look.text2))
        }
        BasicText(name, Modifier.padding(start = 14.dp), style = TextStyle(fontSize = 16.5.sp, fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal,
            color = if (now) look.text else if (done) look.text2 else look.text3))
    }
}

@Composable
private fun Note(text: String, top: Int = 0) = BasicText(text, Modifier.padding(top = top.dp), style = TextStyle(fontSize = 14.5.sp, lineHeight = 21.sp, color = LocalLook.current.text2))

/** What goes on now, or came of it. */
@Composable
private fun Told(text: String, wrong: Boolean = false) =
    BasicText(text, Modifier.padding(top = 10.dp), style = TextStyle(fontSize = 14.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = if (wrong) LocalLook.current.accent else LocalLook.current.text))

/** A step's button; [can] false: something is still being done. */
@Composable
private fun Act(icon: BIcon, label: String, main: Boolean, modifier: Modifier = Modifier, can: Boolean = true, onClick: () -> Unit) =
    PillButton(icon, label, main, modifier.alpha(if (can) 1f else 0.45f).height(44.dp)) { if (can) onClick() }

@Composable
private fun Buttons(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content)

@Composable
private fun ProgramStep(s: SpotifySoloist, v: SoloistView) {
    val look = LocalLook.current
    val going = s.job == Job.FETCH
    val wrong = s.refused?.first == Job.FILE || s.refused?.first == Job.FETCH
    Note(stringResource(R.string.sol_s1_note))
    if (going) Spacer(Modifier.padding(top = 14.dp).fillMaxWidth().height(4.dp).drawBehind {
        val r = CornerRadius(size.height / 2f)
        drawRoundRect(look.chip, cornerRadius = r)
        drawRoundRect(look.accent, size = Size(size.width * s.fetched, size.height), cornerRadius = r)
    })
    v.file?.let { Told(words(it), wrong) }
    Buttons {
        Act(if (going) BIcon.CLOSE else BIcon.DOWNLOAD, words(v.fetch), !going && !s.hasFile, Modifier.weight(1f), s.job == null || going) { if (going) s.stopFetching() else s.fetch() }
    }
}

@Composable
private fun KeyStep(s: SpotifySoloist, v: SoloistView) {
    val ctx = LocalContext.current
    var typing by remember { mutableStateOf(false) }
    var bad by remember { mutableStateOf(false) }
    val still = s.job == null
    Note(stringResource(R.string.sol_s2_note))
    if (bad) Told(stringResource(R.string.sol_key_bad), true) else v.key?.let { Told(words(it), s.refused?.first == Job.KEY) }
    Buttons {
        Act(BIcon.GLOBE, stringResource(R.string.sol_key_page), false, Modifier.weight(1f)) { openPage(ctx, SoloistView.KEY_PAGE) }
        // (the clipboard is looked at when this is pressed, and at no other time)
        Act(BIcon.KEY, stringResource(R.string.sol_key_paste), true, Modifier.weight(1f), still) { bad = !s.saveKey(copied(ctx)) }
    }
    if (typing) TypedKey(still) { k -> s.saveKey(k).also { bad = !it } }
    else BasicText(stringResource(R.string.sol_key_type), Modifier.padding(top = 6.dp).pressable(Press.BUTTON, { typing = true }).padding(vertical = 10.dp),
        style = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = LocalLook.current.accent))
    Note(stringResource(R.string.sol_key_note), 8)
}

/**
 * The key typed by hand: always dots, a password's keyboard (which learns nothing), and hidden from the autofill service. It is no
 * saved state: nowhere but here, and gone once it is handed over or the field is.
 */
@Composable
private fun TypedKey(still: Boolean, give: (String) -> Boolean) {
    val key = remember { TextFieldState() }
    val view = LocalView.current
    DisposableEffect(view) {
        // (Compose's own view always says that it is important: what is around it is asked too, and may say no for all in it)
        val around = view.parent as? View
        val was = around?.importantForAutofill
        around?.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        onDispose { if (was != null) around.importantForAutofill = was; wipe(key) }
    }
    // (the field itself draws dots but tells its letters to what reads the screen: a screen reader, content capture)
    fun dots() = AnnotatedString("•".repeat(key.text.length))
    fun done() { if (still && give(key.text.toString().trim())) wipe(key) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        SirenField(key, stringResource(R.string.sol_key_field), Modifier.weight(1f).testTag(TAG_SETUP_KEY).semantics { inputText = dots(); editableText = dots() }, secret = true, eye = false, onEnter = ::done)
        Act(BIcon.CHECK, stringResource(R.string.sol_key_save), false, Modifier.width(92.dp), still, ::done)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun wipe(key: TextFieldState) { key.clearText(); key.undoState.clearHistory() }

private fun copied(c: Context): String =
    runCatching { c.getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text }.getOrNull()?.toString()?.trim().orEmpty()

@Composable
private fun ConnectStep(app: SirenApp, a: BrowseActions, p: LosslessPlayer, v: SoloistView) {
    val s = p.soloist
    // (the switch was put off in between: nothing waits then)
    if (!s.on) { Buttons { Act(BIcon.LINK, stringResource(R.string.sol_s3), true, Modifier.weight(1f)) { p.use(true) } }; return }
    val stuck = v.stuck
    if (stuck != null) {
        Told(words(stuck), true)
        Buttons {
            when (s.step) {
                Step.SIGNED_OUT -> Act(BIcon.LINK, stringResource(R.string.connect_spotify), true, Modifier.weight(1f)) { a.login() }
                Step.NOT_LISTED -> Act(BIcon.LINK, stringResource(R.string.sol_pair_again), true, Modifier.weight(1f), s.job == null) { s.pair() }
                else -> Act(BIcon.REPEAT, stringResource(R.string.retry), true, Modifier.weight(1f), s.job == null) { s.tryAgain() }
            }
        }
        return
    }
    // (Android 17: without it nothing on the network, Spotify's app on this device neither, finds the player)
    var may by remember { mutableStateOf(app.link.permitted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it || app.link.permitted(); if (may) s.tryAgain() }
    if (!may) {
        Note(stringResource(R.string.sol_net_ask))
        Buttons { Act(BIcon.CHECK, stringResource(R.string.link_permission), true, Modifier.weight(1f)) { ask.launch(Link.PERMISSION) } }
        return
    }
    // (another account is asked for by a wait of its own, which can be given up; the first one by the player that runs)
    val other = s.job == Job.PAIR
    if (!other && s.step != Step.PAIRING) return Told(stringResource(R.string.sol_starting))
    Note(stringResource(R.string.sol_s3_note, v.name))
    Told(stringResource(R.string.sol_waiting))
    Buttons {
        if (other) Act(BIcon.CLOSE, stringResource(R.string.sol_stop_wait), false, Modifier.weight(1f)) { s.stopPairing() }
        SpotifyApp()
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SpotifyApp(wide: Float = 1f) {
    val ctx = LocalContext.current
    Act(BIcon.SPOTIFY, stringResource(R.string.open_spotify_app), true, Modifier.weight(wide)) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("spotify:")).setPackage("com.spotify.music")) }
    }
}

@Composable
private fun LosslessStep(app: SirenApp, s: SpotifySoloist, v: SoloistView, dismiss: () -> Unit) {
    if (s.quality?.lossless == true) {
        Told(stringResource(R.string.sol_done, v.figures))
        Buttons { Act(BIcon.CHECK, stringResource(R.string.close), true, Modifier.weight(1f), onClick = dismiss) }
        return
    }
    Note(stringResource(R.string.sol_s4_note, v.name))
    Note(stringResource(if (app.lossless.hint.due) R.string.sol_not_lossless else R.string.sol_s4_play), 8)
    Buttons {
        Act(BIcon.CLOCK, stringResource(R.string.upd_later), false, Modifier.weight(1f), onClick = dismiss)
        SpotifyApp(1.5f)
    }
}
