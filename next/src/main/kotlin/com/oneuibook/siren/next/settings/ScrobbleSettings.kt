package com.oneuibook.siren.next.settings

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
                var key by remember { mutableStateOf("") }; var secret by remember { mutableStateOf("") }
                var user by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }
                Help(stringResource(R.string.lastfm_help))
                Input(key, { key = it }, stringResource(R.string.api_key), secret = true)
                Input(secret, { secret = it }, stringResource(R.string.api_secret), secret = true)
                Input(user, { user = it }, stringResource(R.string.username))
                Input(pass, { pass = it }, stringResource(R.string.password), secret = true)
                Buttons(busy, { form = null }) {
                    if (key.isNotBlank() && secret.isNotBlank() && user.isNotBlank() && pass.isNotEmpty()) {
                        busy = true
                        s.connectLastfm(key.trim(), secret.trim(), user.trim(), pass, ::finished)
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
                var token by remember { mutableStateOf("") }
                Help(stringResource(R.string.lb_help))
                Input(token, { token = it }, stringResource(R.string.lb_token), secret = true)
                Buttons(busy, { form = null }) {
                    if (token.isNotBlank()) { busy = true; s.connectListenBrainz(token.trim(), ::finished) }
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

/** A field in the card (the Client ID field's look); [secret]: dots, no suggestions. */
@Composable
private fun Input(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false) {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).background(look.chip, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp)) {
        if (value.isEmpty()) BasicText(hint, style = TextStyle(fontSize = 15.sp, color = look.text3))
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(fontSize = 15.sp, color = look.text),
            cursorBrush = SolidColor(look.accent),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text))
    }
}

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
