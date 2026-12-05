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
fun DevShell(app: SirenApp, loggedIn: Boolean, error: String?, onLogin: () -> Unit, onSaveClient: (String) -> Unit, onPlayLiked: () -> Unit) {
    val s by app.store.state.collectAsState()
    var client by remember { mutableStateOf(app.auth.clientId) }
    val fg = Color.White
    val text = TextStyle(color = fg, fontSize = 16.sp)
    var picker by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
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
        PlayerPreview(app) { picker = true }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip(stringResource(R.string.dev_play_liked), onPlayLiked)
            val ctx = LocalContext.current
            if (!com.oneuibook.siren.next.spotify.SpotifyAppSession.allowed(ctx))
                Chip(stringResource(R.string.dev_session_access)) { ctx.startActivity(com.oneuibook.siren.next.spotify.SpotifyAppSession.settingsIntent(ctx)) }
        }
    }
    if (picker) OutputPickerHost(app, LocalContext.current as android.app.Activity) { picker = false }
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    Box(Modifier.background(Color(0xFF2A2A2A), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)) {
        BasicText(label, style = TextStyle(color = Color.White, fontSize = 15.sp))
    }
}

/**
 * N3–N4 check: the shown song's cover and four-side mirror with the plateau, laid out by the layout function for a
 * phone-wide box; the chips switch the plateau's forms (compact = lyrics page, raised = sheet up).
 */
@Composable
private fun PlayerPreview(app: SirenApp, onOutput: () -> Unit) {
    val s by app.store.state.collectAsState()
    val ready by app.art.ready.collectAsState()
    var shown by remember { mutableStateOf(com.oneuibook.siren.next.art.ShownTrack.Shown(null, null)) }
    var since by remember { mutableLongStateOf(0L) }
    var lastId by remember { mutableStateOf<com.oneuibook.siren.next.state.TrackId?>(null) }
    var lyrics by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    val l by animateFloatAsState(if (lyrics) 1f else 0f, tween(450), label = "lyrics")
    val sh by animateFloatAsState(if (sheet) 1f else 0f, tween(450), label = "sheet")
    val now = android.os.SystemClock.elapsedRealtime()
    if (s.track?.id != lastId) { lastId = s.track?.id; since = now }
    shown = com.oneuibook.siren.next.art.ShownTrack.pick(s.track, shown, ready, since, now)
    val w = 360f
    val h = 720f
    val win = com.oneuibook.siren.next.layout.WindowSpec(w, h)
    val lay = com.oneuibook.siren.next.layout.Layout.compute(win, com.oneuibook.siren.next.state.Progress(open = 1f, lyrics = l, sheet = sh))
    val label = outputLabel(app)
    val actions = remember {
        object : com.oneuibook.siren.next.ui.PlateauActions {
            override fun toggle() = app.spotify.toggle()
            override fun next() = app.spotify.next()
            override fun previous() = app.spotify.previous()
            override fun seek(ms: Long) = app.spotify.seek(ms)
            override fun shuffle() = app.spotify.toggleShuffle()
            override fun repeat() = app.spotify.cycleRepeat()
            override fun like() {}
            override fun add() {}
            override fun more() {}
            override fun output() = onOutput()
        }
    }
    Box(Modifier.size(w.dp, h.dp).clipToBounds()) {
        com.oneuibook.siren.next.ui.CoverSheet(shown.art, lay.cover, lay.sheet)
        val found by app.lyrics.lyrics.collectAsState()
        val words = (s.track?.let { found[it.id] } as? com.oneuibook.siren.next.lyrics.LyricsFor.Found)?.lyrics
        val pos = { s.playback.positionAt(android.os.SystemClock.elapsedRealtime()) }
        if (words != null && shown.track?.id == s.track?.id) {
            val lt = com.oneuibook.siren.next.lyrics.LyricsTimeline
            val page = remember(words, s.singOn) { lt.shown(words, s.singOn, preview = false) }
            val pre = remember(words) { lt.shown(words, sing = false, preview = true) }
            val pv = lay.preview
            if (pv.h > 1f && lay.lyricsAlpha < 1f) com.oneuibook.siren.next.ui.LyricsPreview(pre, pos,
                Modifier.offset(pv.l.dp, pv.t.dp).size(pv.w.dp, pv.h.dp).graphicsLayer { alpha = 1f - lay.lyricsAlpha })
            val lp = lay.lyrics
            if (lay.lyricsAlpha > 0f && lp.h > 1f) com.oneuibook.siren.next.ui.LyricsPage(page, pos, { app.spotify.seek(it) },
                Modifier.offset(lp.l.dp, lp.t.dp).size(lp.w.dp, lp.h.dp).graphicsLayer { alpha = lay.lyricsAlpha }, anchor = (lp.h * 0.3f).dp)
        }
        com.oneuibook.siren.next.ui.Plateau(s.copy(track = shown.track ?: s.track), lay.plateau, lay.plateauCompact, sh, lay.plateauShort, label, actions)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Chip(if (lyrics) "−lyrics" else "+lyrics") { lyrics = !lyrics }
        Chip(if (sheet) "−sheet" else "+sheet") { sheet = !sheet }
        Chip(stringResource(R.string.output_title), onOutput)
        // Sing only on a song whose lyrics have a pronunciation line
        val found by app.lyrics.lyrics.collectAsState()
        val hasPron = (s.track?.let { found[it.id] } as? com.oneuibook.siren.next.lyrics.LyricsFor.Found)?.lyrics?.hasPron == true
        if (hasPron) Chip(if (s.singOn) "Sing ✓" else "Sing") { app.toggleSing() }
    }
}
