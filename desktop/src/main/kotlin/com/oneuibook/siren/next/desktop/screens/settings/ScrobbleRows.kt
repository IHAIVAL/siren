package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import kotlinx.coroutines.delay

/** Last.fm and ListenBrainz (the phone's ScrobbleSettings): the songs heard on this PC are told to them once one is connected. */
internal fun scrobbleRows(app: PcApp): List<Settings> {
    val s = app.browse.scrobbler
    return listOf(Settings(R.string.scrobble,
        Setting.Own(R.string.lastfm_connect, R.string.scrobble_disconnect) {
            Service(app, "Last.fm", "https://www.last.fm/api/account/create", R.string.lastfm_help, s::lastfmOn, s::lastfmUser, s::disconnectLastfm,
                listOf(Asked(R.string.api_key), Asked(R.string.api_secret), Asked(R.string.username, secret = false), Asked(R.string.password, trim = false))) { (key, secret, user, password), done -> s.connectLastfm(key, secret, user, password, done) }
        },
        Setting.Own(R.string.lb_connect, R.string.scrobble_disconnect) {
            Service(app, "ListenBrainz", "https://listenbrainz.org/settings/", R.string.lb_help, s::listenBrainzOn, s::listenBrainzUser, s::disconnectListenBrainz,
                listOf(Asked(R.string.lb_token))) { (token), done -> s.connectListenBrainz(token, done) }
        },
        Setting.Turn(R.string.scrobble_spotify, R.string.scrobble_note, s::includeSpotify, s::setIncludeSpotify),
        Setting.Own(R.string.pc_scrobble_waiting) { Waiting(app) }))
}

/** One field of a service's form. */
private class Asked(val name: Int, val secret: Boolean = true, val trim: Boolean = true)

/** A service: who is connected, or the form for it under its row. What is typed is held only while the form is open. */
@Composable
private fun Service(app: PcApp, name: String, page: String, help: Int, on: () -> Boolean, user: () -> String, leave: () -> Unit, asks: List<Asked>, connect: (List<String>, (String?) -> Unit) -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val connected = tick >= 0 && on()
    SettingRow(name, if (connected) stringResource(R.string.scrobble_connected, user()) else null, line = !open) {
        if (connected) WordButton(stringResource(R.string.scrobble_disconnect)) { leave(); tick++ }
        else WordButton(stringResource(if (open) R.string.cancel else R.string.connect), enabled = !busy) { open = !open }
    }
    if (!open || connected) return
    val fields = remember { asks.map { TextFieldState() } }
    fun go() {
        val said = fields.zip(asks) { f, a -> f.text.toString().let { if (a.trim) it.trim() else it } }
        if (busy || said.any { it.isEmpty() }) return
        busy = true
        connect(said) { wrong ->
            app.main.post {
                busy = false
                if (wrong == null) open = false else app.say(app.getString(R.string.scrobble_failed, wrong))
                tick++
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Note(stringResource(help), lines = 12)
        for ((f, a) in fields.zip(asks)) Field(f, stringResource(a.name), Modifier.padding(top = 8.dp).widthIn(max = 340.dp).fillMaxWidth(), enter = ::go, secret = a.secret)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            WordButton(stringResource(if (busy) R.string.pc_scrobble_asking else R.string.connect), main = true, enabled = !busy) { go() }
            WordLink(stringResource(R.string.pc_scrobble_page, name), Modifier.padding(start = 8.dp)) { app.web(page) }
        }
    }
}

/** The listens no service took yet; there only while there are any. */
@Composable
private fun Waiting(app: PcApp) {
    val s = app.browse.scrobbler
    var n by remember { mutableIntStateOf(s.pendingCount()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); n = s.pendingCount() } }
    if (n > 0) SettingRow(stringResource(R.string.scrobble_pending, n)) { WordButton(stringResource(R.string.pc_scrobble_send)) { s.flush() } }
}
