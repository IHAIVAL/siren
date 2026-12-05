package com.oneuibook.siren.next

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.spotify.Device
import kotlinx.coroutines.delay

/**
 * N2 test screen: Client ID, sign-in, what plays where, ⏮ ⏯ ⏭, the Connect list. Not the app's design; the player
 * (N3–N7) and home (N8) replace it, and this file is deleted then.
 */
@Composable
fun DevShell(app: SirenApp, loggedIn: Boolean, error: String?, onLogin: () -> Unit, onSaveClient: (String) -> Unit, onPlayLiked: () -> Unit) {
    val s by app.store.state.collectAsState()
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = android.os.SystemClock.elapsedRealtime(); delay(250) } }
    var client by remember { mutableStateOf(app.auth.clientId) }
    var devices by remember { mutableStateOf<List<Device>?>(null) }
    val fg = Color.White
    val text = TextStyle(color = fg, fontSize = 16.sp)
    Column(
        Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(stringResource(R.string.dev_shell_note), style = text.copy(color = Color.Gray, fontSize = 12.sp))
        if (!loggedIn) {
            BasicText(stringResource(R.string.dev_client_id), style = text)
            BasicTextField(client, { client = it.trim() }, textStyle = text, cursorBrush = SolidColor(fg), singleLine = true,
                modifier = Modifier.fillMaxWidth().background(Color(0xFF222222), RoundedCornerShape(12.dp)).padding(12.dp))
            Chip(stringResource(R.string.dev_save)) { onSaveClient(client) }
            if (app.auth.configured) Chip(stringResource(R.string.dev_login), onLogin)
            error?.let { BasicText(stringResource(R.string.dev_login_failed, it), style = text.copy(color = Color(0xFFFF8080))) }
            return@Column
        }
        CoverPreview(app)
        val t = s.track
        BasicText(t?.title ?: stringResource(R.string.dev_nothing), style = text.copy(fontSize = 22.sp))
        if (t != null) {
            BasicText(t.artist, style = text.copy(color = Color.LightGray))
            val pos = s.playback.positionAt(now) / 1000
            BasicText("%d:%02d / %d:%02d".format(pos / 60, pos % 60, t.durationMs / 60000, t.durationMs / 1000 % 60), style = text)
        }
        BasicText(s.output.name.ifEmpty { stringResource(R.string.dev_this_phone) }, style = text.copy(color = Color.Gray))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("⏮") { app.spotify.previous() }
            Chip(if (s.playback.playing) "⏸" else "▶") { app.spotify.toggle() }
            Chip("⏭") { app.spotify.next() }
            Chip(if (s.shuffle) "🔀✓" else "🔀") { app.spotify.toggleShuffle() }
            Chip("🔁 ${s.repeat.name.lowercase()}") { app.spotify.cycleRepeat() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip(stringResource(R.string.dev_play_liked), onPlayLiked)
            Chip(stringResource(R.string.dev_devices)) { app.spotify.devices({ l -> app.main.post { devices = l } }, { app.main.post { devices = emptyList() } }) }
        }
        devices?.forEach { d -> Chip("${d.name} · ${d.type}${if (d.active) " ●" else ""}") { app.spotify.transfer(d); devices = null } }
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    Box(Modifier.background(Color(0xFF2A2A2A), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)) {
        BasicText(label, style = TextStyle(color = Color.White, fontSize = 15.sp))
    }
}

/** N3 check: the shown song's cover and four-side mirror, laid out by the layout function for a phone-wide box. */
@Composable
private fun CoverPreview(app: SirenApp) {
    val s by app.store.state.collectAsState()
    val ready by app.art.ready.collectAsState()
    var shown by remember { mutableStateOf(com.oneuibook.siren.next.art.ShownTrack.Shown(null, null)) }
    var since by remember { mutableLongStateOf(0L) }
    var lastId by remember { mutableStateOf<com.oneuibook.siren.next.state.TrackId?>(null) }
    val now = android.os.SystemClock.elapsedRealtime()
    if (s.track?.id != lastId) { lastId = s.track?.id; since = now }
    shown = com.oneuibook.siren.next.art.ShownTrack.pick(s.track, shown, ready, since, now)
    val w = 300f
    val win = com.oneuibook.siren.next.layout.WindowSpec(w, w * 1.3f)
    val lay = com.oneuibook.siren.next.layout.Layout.compute(win, com.oneuibook.siren.next.state.Progress(open = 1f))
    Box(Modifier.size(w.dp, (w * 1.3f).dp).clipToBounds()) {
        com.oneuibook.siren.next.ui.CoverSheet(shown.art, lay.cover, lay.sheet)
    }
}
