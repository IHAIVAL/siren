package com.oneuibook.siren.next.settings

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.ui.SirenField

/**
 * Settings > Playback > Scrobble (old ScrobblePage): Last.fm and ListenBrainz, each connected (who, disconnect) or with
 * its connect form opened in place (the old dialogs' fields and help); Spotify songs too; listens waiting to be sent.
 */
@Composable
internal fun ScrobbleSettings(m: BrowseModel) {
    val ctx = LocalContext.current
    val s = m.scrobbler
    var tick by remember { mutableIntStateOf(0) }
    var form by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val main = remember { Handler(Looper.getMainLooper()) }
    fun finished(err: String?) = main.post {
        busy = false
        if (err != null) Toast.makeText(ctx, ctx.getString(R.string.scrobble_failed, err), Toast.LENGTH_LONG).show() else form = null
        tick++
    }
    androidx.compose.runtime.key(tick) {
        Group("Last.fm") {
            if (s.lastfmOn()) {
                GroupRow(stringResource(R.string.scrobble_connected, s.lastfmUser()), BIcon.CHECK)
                GroupRow(stringResource(R.string.scrobble_disconnect), BIcon.LOGOUT, onClick = { s.disconnectLastfm(); tick++ })
            } else if (form != "lf") GroupRow(stringResource(R.string.lastfm_connect), BIcon.LINK, onClick = { form = "lf" })
            else {
                val key = remember { TextFieldState() }; val secret = remember { TextFieldState() }
                val user = remember { TextFieldState() }; val pass = remember { TextFieldState() }
                Help(stringResource(R.string.lastfm_help))
                Input(key, stringResource(R.string.api_key), secret = true)
                Input(secret, stringResource(R.string.api_secret), secret = true)
                Input(user, stringResource(R.string.username))
                Input(pass, stringResource(R.string.password), secret = true)
                Buttons(busy, { form = null }) {
                    val (k, sec, u) = listOf(key, secret, user).map { it.text.trim().toString() }
                    val p = pass.text.toString()
                    if (k.isNotEmpty() && sec.isNotEmpty() && u.isNotEmpty() && p.isNotEmpty()) {
                        busy = true
                        s.connectLastfm(k, sec, u, p, ::finished)
                    }
                }
            }
        }
        Group("ListenBrainz") {
            if (s.listenBrainzOn()) {
                GroupRow(stringResource(R.string.scrobble_connected, s.listenBrainzUser()), BIcon.CHECK)
                GroupRow(stringResource(R.string.scrobble_disconnect), BIcon.LOGOUT, onClick = { s.disconnectListenBrainz(); tick++ })
            } else if (form != "lb") GroupRow(stringResource(R.string.lb_connect), BIcon.LINK, onClick = { form = "lb" })
            else {
                val token = remember { TextFieldState() }
                Help(stringResource(R.string.lb_help))
                Input(token, stringResource(R.string.lb_token), secret = true)
                Buttons(busy, { form = null }) {
                    val t = token.text.trim().toString()
                    if (t.isNotEmpty()) { busy = true; s.connectListenBrainz(t, ::finished) }
                }
            }
        }
        Group(null) {
            var sp by remember { mutableStateOf(s.includeSpotify()) }
            Toggle(BIcon.SPOTIFY, stringResource(R.string.scrobble_spotify), sp) { sp = it; s.setIncludeSpotify(it) }
            val n = s.pendingCount()
            if (n > 0) GroupRow(stringResource(R.string.scrobble_pending, n), BIcon.CLOCK, onClick = { s.flush() })
        }
    }
    Caption(stringResource(R.string.scrobble_note))
}

@Composable
private fun Help(text: String) {
    BasicText(text, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp),
        style = TextStyle(fontSize = 13.5.sp, color = LocalLook.current.text2))
}

@Composable
private fun Input(state: TextFieldState, label: String, secret: Boolean = false) =
    SirenField(state, label, Modifier.padding(horizontal = 16.dp, vertical = 5.dp), secret = secret, keyboard = KeyboardOptions(autoCorrectEnabled = false))

@Composable
private fun Buttons(busy: Boolean, cancel: () -> Unit, connect: () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 6.dp)) {
        Column(Modifier.weight(1f)) {}
        BasicText(stringResource(R.string.cancel), Modifier.pressable(Press.BUTTON, cancel).padding(12.dp),
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
        BasicText(stringResource(R.string.connect), Modifier.pressable(Press.BUTTON, if (busy) null else connect).padding(12.dp),
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (busy) look.text3 else look.accent))
    }
}
