package com.oneuibook.siren.next.desktop.screens.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.SpotifyPc
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.shell.PcActions
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.ytm.YtmAuth
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection

private val CLIENT_ID = Regex("(?<![0-9A-Fa-f])[0-9A-Fa-f]{32}(?![0-9A-Fa-f])")

/** A Client ID in what was copied (words or an address around it are fine), or null. */
internal fun clientIdIn(text: String): String? = CLIENT_ID.find(text)?.value?.lowercase()

internal fun copy(text: String) = Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)

/** What the user copied last, asked for by a button only. */
internal fun copied(): String = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String }.getOrNull().orEmpty().trim()

internal fun PcApp.web(page: String) { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) } }

/** How the player for Spotify's songs stands. */
@Composable
private fun state(app: PcApp): String = if (app.device.hifi) stringResource(if (app.soloist.step == SpotifySoloist.Step.READY) R.string.pc_spotify_state_ready else R.string.pc_spotify_state_connecting)
else stringResource(when (app.spotify.step) {
    SpotifyPc.Step.NO_ENGINE -> R.string.pc_no_webview
    SpotifyPc.Step.STARTING, SpotifyPc.Step.CONNECTING -> R.string.pc_spotify_state_connecting
    SpotifyPc.Step.SIGNED_OUT -> if (app.auth.loggedIn) R.string.pc_spotify_state_connecting else R.string.pc_spotify_state_none
    SpotifyPc.Step.SIGNING_IN -> R.string.pc_spotify_state_signing
    SpotifyPc.Step.READY, SpotifyPc.Step.RESTING -> R.string.pc_spotify_state_ready
})

/** Who is signed in to Spotify here, and the first setup under it: open until there is a Client ID, and where it was asked for ([guide]). */
@Composable
internal fun SpotifyAccount(app: PcApp, guide: Boolean) {
    val m = app.browse
    val actions = remember { PcActions(app, {}) {} }
    val profile by m.profile.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(guide || !app.auth.configured) }
    val signed = tick + m.refresh >= 0 && m.loggedIn()
    val name = if (signed) profile?.name?.ifEmpty { null } ?: stringResource(R.string.connected) else stringResource(R.string.not_connected)
    val plan = when (profile?.product) { "premium" -> "Premium"; null, "" -> null; else -> "Free" }
    SettingRow(name, if (signed) listOfNotNull(plan, state(app)).joinToString(" · ") else if (app.spotify.step == SpotifyPc.Step.NO_ENGINE || app.spotify.step == SpotifyPc.Step.SIGNING_IN) state(app) else null, icon = BIcon.SPOTIFY, line = false) {
        if (signed) {
            WordButton(stringResource(R.string.reconnect)) { actions.login() }
            WordButton(stringResource(R.string.logout), Modifier.padding(start = 8.dp)) { m.logout(actions); tick++ }
        } else WordButton(stringResource(R.string.connect_spotify), main = app.auth.configured) { if (app.auth.configured) actions.login() else { open = true; app.say(app.getString(R.string.guide_need_id)) } }
    }
    WordLink(stringResource(if (open) R.string.pc_set_guide_hide else R.string.pc_set_guide), Modifier.padding(start = 25.dp)) { open = !open }
    if (open) FirstSetup(app, actions) { tick++ }
}

/** The phone's first setup (SetupGuidePage) without its web player's sign-in, which nothing but the Canvases needs here ([spotifyWebRows]). */
@Composable
private fun FirstSetup(app: PcApp, actions: PcActions, changed: () -> Unit) {
    val m = app.browse
    var tick by remember { mutableIntStateOf(0) }
    var typing by remember { mutableStateOf(false) }
    fun say(id: Int) = Toast.makeText(app, id, Toast.LENGTH_LONG).show()
    fun dashboard() = app.web("https://developer.spotify.com/dashboard")
    /** The Client ID in [text] is the one from now on; false: there is none in it. */
    fun take(text: String): Boolean {
        val id = clientIdIn(text) ?: run { say(R.string.guide_id_invalid); return false }
        if (app.auth.switchClient(id)) m.logout(actions)
        say(R.string.guide_id_saved)
        tick++; changed()
        return true
    }
    Column(Modifier.fillMaxWidth().padding(start = 32.dp, top = 4.dp)) {
        Note(stringResource(R.string.guide_intro), lines = 12)
        Spacer(Modifier.height(6.dp))
        SettingRow(stringResource(R.string.guide_step1), stringResource(R.string.guide_step1_note)) { WordButton(stringResource(R.string.pc_set_open)) { dashboard() } }
        SettingRow(stringResource(R.string.guide_step2), stringResource(R.string.guide_step2_note, SpotifyAuth.REDIRECT)) { WordButton(stringResource(R.string.pc_set_copy)) { copy(SpotifyAuth.REDIRECT); say(R.string.copied) } }
        val id = if (tick >= 0) app.auth.clientId else ""
        SettingRow(stringResource(R.string.guide_step3), (if (id.isEmpty()) "" else "Client ID · " + (if (id.length <= 8) id else id.take(4) + "…" + id.takeLast(4)) + "\n") + stringResource(R.string.guide_step3_note), line = !typing) {
            WordLink(stringResource(R.string.guide_type), Modifier.padding(end = 6.dp)) { typing = !typing }
            WordButton(stringResource(R.string.pc_set_paste), main = id.isEmpty()) { copied().let { if (it.isEmpty()) say(R.string.guide_clip_empty) else take(it) } }
        }
        if (typing) {
            val text = rememberTextFieldState()
            fun done() { if (text.text.isBlank() || take(text.text.toString())) typing = false }
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(text, "Client ID", Modifier.width(340.dp), enter = ::done)
                WordButton(stringResource(R.string.save), Modifier.padding(start = 8.dp), onClick = ::done)
            }
        }
        SettingRow(stringResource(R.string.guide_step4), stringResource(R.string.guide_step4_note)) {
            if (tick + m.refresh >= 0 && m.loggedIn()) Note(stringResource(R.string.connected))
            else WordButton(stringResource(R.string.connect_spotify), main = id.isNotEmpty()) { if (id.isEmpty()) say(R.string.guide_need_id) else actions.login() }
        }
        SettingRow(stringResource(R.string.guide_trouble), stringResource(R.string.guide_trouble_note, SpotifyAuth.REDIRECT), line = false)
    }
}

/** The YouTube Music account. Within the [tour] its buttons stand under it, plain, and the pages do not go over to it once it is signed in to. */
@Composable
internal fun YtmAccount(app: PcApp, tour: Boolean = false) {
    val account by YtmAuth.account.collectAsState()
    val signed = account
    val name = if (signed != null) signed.name.ifEmpty { null } ?: stringResource(R.string.connected) else stringResource(R.string.not_connected)
    val over = signed != null && app.google.over
    SettingRow(name, if (over) stringResource(R.string.pc_ytm_over) else stringResource(R.string.ytm_account_note), icon = if (tour) null else BIcon.NOTE, line = false) { if (!tour) YtmButtons(app, signed != null, over) }
    if (tour) Row(Modifier.padding(top = 6.dp)) { YtmButtons(app, signed != null, over, tour = true) }
}

@Composable
private fun YtmButtons(app: PcApp, signed: Boolean, over: Boolean, tour: Boolean = false) {
    if (!signed || over) WordButton(stringResource(R.string.ytm_signin), main = !tour) { app.google.signIn(show = !tour) }
    if (signed) WordButton(stringResource(R.string.logout), Modifier.padding(start = if (tour && !over) 0.dp else 8.dp)) { app.google.signOut() }
}
