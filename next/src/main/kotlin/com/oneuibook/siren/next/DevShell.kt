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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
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

/**
 * N2–N4 test screen: Client ID, sign-in, the cover with the plateau, the output picker. Not the app's design; the player
 * (N3–N7) and home (N8) replace it, and this file is deleted then.
 */
@Composable
fun DevShell(app: SirenApp, loggedIn: Boolean, error: String?, onLogin: () -> Unit, onSaveClient: (String) -> Unit, onPlayLiked: () -> Unit,
             modifier: Modifier = Modifier.fillMaxSize(), onOpenPlayer: () -> Unit = {}) {
    val s by app.store.state.collectAsState()
    var client by remember { mutableStateOf(app.auth.clientId) }
    val fg = Color.White
    val text = TextStyle(color = fg, fontSize = 16.sp)
    Box(modifier.background(Color.Black)) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp).verticalScroll(rememberScrollState()),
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
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip(stringResource(R.string.dev_play_liked), onPlayLiked)
            Chip(stringResource(R.string.dev_open_player), onOpenPlayer)
            val ctx = LocalContext.current
            if (!com.oneuibook.siren.next.spotify.SpotifyAppSession.allowed(ctx))
                Chip(stringResource(R.string.dev_session_access)) { ctx.startActivity(com.oneuibook.siren.next.spotify.SpotifyAppSession.settingsIntent(ctx)) }
        }
    }
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    Box(Modifier.background(Color(0xFF2A2A2A), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)) {
        BasicText(label, style = TextStyle(color = Color.White, fontSize = 15.sp))
    }
}
