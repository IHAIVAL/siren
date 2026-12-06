package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.state.Source
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The pages' account button: the chosen source's picture with its badge; opens the account popup. */
@Composable
fun AccountButton(m: BrowseModel) {
    val profile by m.profile.collectAsState()
    Avatar(if (m.source == Source.SPOTIFY) profile else null, m.source) { m.accountOpen = true }
}

/** The popup's sizes (old SourceToggle / AccountPanel, user 12-03 approved mock-up v4; one card since 12-05). */
object AccountSizes {
    const val WIDTH_DP = 296
    const val TOGGLE_H_DP = 94
    const val BTN_DP = 42
    const val PAD_DP = 12
    const val GAP_DP = 8
    const val CARD_H_DP = 132
    const val TILE_H_DP = 66
    const val AVATAR_DP = 58
    const val R_DP = 20
    const val POP_R_DP = 26
}

private fun names(s: Source, local: String) = when (s) {
    Source.LOCAL -> local; Source.SPOTIFY -> "Spotify"; Source.APPLE -> "Apple Music"; Source.YTM -> "YouTube Music"
}

private fun icon(s: Source) = when (s) {
    Source.LOCAL -> BIcon.PRISM; Source.SPOTIFY -> BIcon.SPOTIFY; Source.APPLE -> BIcon.SOURCE_APPLE; Source.YTM -> BIcon.PLAY_SMALL
}

/**
 * The account popup, out of the account button at the top right (old GlassMenu popover): the Buds-style source toggle,
 * ONE profile card for the chosen source (user 12-05: it changes with the toggle; swiping it left or right switches the
 * source; it does not expand), then three thick tiles: sleep timer | check for updates | settings. No sign-out and no
 * device switching here. Drawn inside the browse pane, so in split view it stays in the left pane.
 */
@Composable
fun AccountPopup(m: BrowseModel, a: BrowseActions) {
    if (!m.accountOpen) return
    val look = LocalLook.current
    val k = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    LaunchedEffect(Unit) { k.animateTo(1f, tween(300, easing = ease)) }
    fun close(then: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch { k.animateTo(0f, tween(180)); m.accountOpen = false; then() }
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // (old glass popover F5/F8 over a blur; without the blur drawn solid so the page does not show through)
    val pop = if (look.dark) Color(0xFF161618) else Color(0xFFFAFAFC)
    val rim = if (look.dark) Color(0x33FFFFFF) else Color(0x24000000)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { close() })
        val w = minOf(AccountSizes.WIDTH_DP.dp, maxWidth - 32.dp)
        Column(Modifier.align(Alignment.TopEnd).padding(top = top + 14.dp, end = 16.dp).width(w)
            .graphicsLayer {
                val s = 0.6f + 0.4f * k.value
                scaleX = s; scaleY = s; alpha = k.value
                transformOrigin = TransformOrigin(1f, 0f)
            }
            .background(pop, RoundedCornerShape(AccountSizes.POP_R_DP.dp)).border(1.dp, rim, RoundedCornerShape(AccountSizes.POP_R_DP.dp))
            .clickable(remember { MutableInteractionSource() }, null) {}) {
            SourceToggle(m.sources, m.sources.indexOf(m.source)) { m.pickSource(m.sources[it]) }
            ProfileCard(m, a) { close(it) }
            Row(Modifier.padding(start = AccountSizes.PAD_DP.dp, end = AccountSizes.PAD_DP.dp, top = AccountSizes.GAP_DP.dp, bottom = AccountSizes.PAD_DP.dp),
                horizontalArrangement = Arrangement.spacedBy(AccountSizes.GAP_DP.dp)) {
                val st = a.sleepStatus()
                Tile(BIcon.CLOCK, st ?: stringResource(R.string.sleep_timer), if (st != null) look.accent else null, false, Modifier.weight(1f)) { close { a.sleepTimer() } }
                Tile(BIcon.DOWNLOAD, stringResource(R.string.upd_check), null, a.updateKnown(), Modifier.weight(1f)) { a.checkUpdate() }
                Tile(BIcon.SETTINGS, stringResource(R.string.tab_settings), null, false, Modifier.weight(1f)) { close { m.open(Route.Settings("main")) } }
            }
        }
    }
}

/**
 * The Buds noise-control style toggle (old SourceToggle; user 12-03 "조금 작아도 됨"): a round button per source on one
 * track, the chosen one filled with the accent and the fill gliding to the one tapped, each source's name under it.
 */
@Composable
fun SourceToggle(sources: List<Source>, chosen: Int, pick: (Int) -> Unit) {
    val look = LocalLook.current
    val at = remember { Animatable(chosen.toFloat()) }
    LaunchedEffect(chosen) { at.animateTo(chosen.toFloat(), tween(280, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
    val local = stringResource(R.string.source_local)
    val ink = if (look.dark) Color.White else Color(0xFF0A0A0C)
    val grey = Color(0xFF8E8C94)
    val dens = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(AccountSizes.TOGGLE_H_DP.dp).semantics { contentDescription = names(sources[chosen], local) }
        .pointerInput(sources) {
            detectTapGestureUp { x ->
                val w = size.width.toFloat()
                val pad = with(dens) { (26 + AccountSizes.BTN_DP / 2f).dp.toPx() }
                val i = sources.indices.minBy { abs(x - (pad + it * (w - 2 * pad) / (sources.size - 1))) }
                if (i != chosen) pick(i)
            }
        }) {
        val w = maxWidth
        val pad = (26 + AccountSizes.BTN_DP / 2f).dp
        fun cx(i: Float) = pad + (w - pad * 2) * (i / (sources.size - 1))
        val cy = 10.dp + (AccountSizes.BTN_DP / 2f).dp
        val r = (AccountSizes.BTN_DP / 2f).dp
        val track = if (look.dark) Color(0x1FFFFFFF) else Color(0x14000000)
        val base = if (look.dark) Color(0xFF2C2C30) else Color(0xFFE9E7EB)
        Canvas(Modifier.fillMaxSize()) {
            val th = 13.dp.toPx()
            drawRoundRect(track, Offset(cx(0f).toPx(), cy.toPx() - th / 2), Size((cx(sources.size - 1f) - cx(0f)).toPx(), th), CornerRadius(th / 2))
            for (i in sources.indices) drawCircle(base, r.toPx(), Offset(cx(i.toFloat()).toPx(), cy.toPx()))
            drawCircle(look.accent, r.toPx(), Offset(cx(at.value).toPx(), cy.toPx()))
        }
        sources.forEachIndexed { i, s ->
            val on = (1f - abs(at.value - i)).coerceIn(0f, 1f)
            Icon(icon(s), lerp(grey, Color.White, on), Modifier.offset(cx(i.toFloat()) - 10.dp, cy - 10.dp).size(20.dp))
            // (four sources since 12-05: a label gets the room between two buttons and wraps to two lines, "YouTube / Music")
            val room = (w - pad * 2) / (sources.size - 1) + 2.dp
            Box(Modifier.offset(cx(i.toFloat()) - room / 2, cy + r + 5.dp).width(room), contentAlignment = Alignment.TopCenter) {
                BasicText(names(s, local), style = TextStyle(fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, color = lerp(ink, look.accent, on),
                    textAlign = TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private suspend fun PointerInputScope.detectTapGestureUp(onUp: (Float) -> Unit) = detectTapGestures(onTap = { onUp(it.x) })

/** The chosen source's profile card; a left or right swipe switches the source (the toggle follows). */
@Composable
private fun ProfileCard(m: BrowseModel, a: BrowseActions, close: (() -> Unit) -> Unit) {
    val look = LocalLook.current
    val profile by m.profile.collectAsState()
    val dx = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dens = LocalDensity.current
    val s = m.source
    val i = m.sources.indexOf(s)
    val signedIn = s == Source.SPOTIFY && m.loggedIn()
    val local = stringResource(R.string.source_local)
    val localState = m.local?.state?.collectAsState()?.value
    val appleIn = com.oneuibook.siren.next.apple.AppleMusic.status.collectAsState().value.auth
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val (title, sub) = when (s) {
        Source.SPOTIFY -> if (signedIn) (profile?.name?.ifEmpty { null } ?: stringResource(R.string.connected)) to "Spotify" else stringResource(R.string.connect_spotify) to null
        // (old AccountPanel: signed in, "Apple Music" and "connected")
        Source.APPLE -> if (appleIn) "Apple Music" to stringResource(R.string.connected) else stringResource(R.string.apple_signin) to null
        Source.YTM -> stringResource(R.string.ytm_signin) to null
        // (the songs on this device, or the way to the permission: old account card of 내 기기 음악)
        Source.LOCAL -> local to (localState?.let { if (!it.permitted) stringResource(R.string.allow) else if (it.loaded) stringResource(R.string.n_tracks, it.songs.size) else null })
    }
    val fill = if (look.dark) Color(0x1AFFFFFF) else Color(0x0D000000)
    val stroke = if (look.dark) Color(0x14FFFFFF) else Color(0x0F000000)
    val shape = RoundedCornerShape(AccountSizes.R_DP.dp)
    Box(Modifier.padding(horizontal = AccountSizes.PAD_DP.dp).padding(top = (AccountSizes.PAD_DP - 2).dp)
        .fillMaxWidth().height(AccountSizes.CARD_H_DP.dp).background(fill, shape).border(1.dp, stroke, shape)
        .pointerInput(s) {
            val step = with(dens) { 48.dp.toPx() }
            detectHorizontalDragGestures(onDragEnd = {
                val to = when { dx.value <= -step -> i + 1; dx.value >= step -> i - 1; else -> i }
                scope.launch {
                    if (to != i && to in m.sources.indices) {
                        dx.animateTo(if (to > i) -size.width.toFloat() else size.width.toFloat(), tween(160))
                        m.pickSource(m.sources[to])
                        dx.snapTo(if (to > i) size.width * 0.4f else -size.width * 0.4f)
                    }
                    dx.animateTo(0f, tween(220, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
                }
            }) { _, d -> scope.launch { dx.snapTo(dx.value + d) } }
        }
        .pressable(Press.ROW, {
            when {
                s == Source.SPOTIFY && signedIn -> close { m.open(Route.Settings("account")) }
                s == Source.SPOTIFY -> close { a.login() }
                s == Source.LOCAL -> if (localState?.permitted == false) close { a.askLocalPermission() }
                // (signed in: old appleAccountMenu, one entry "Apple Music 로그아웃"; here a small dialog with it)
                s == Source.APPLE && appleIn -> close {
                    (ctx as? android.app.Activity)?.let { act ->
                        android.app.AlertDialog.Builder(act).setTitle("Apple Music")
                            .setPositiveButton(R.string.apple_signout) { _, _ -> com.oneuibook.siren.next.apple.AppleMusic.signOut() }
                            .setNegativeButton(R.string.cancel, null).show()
                    }
                }
                else -> close { a.signIn(s) }
            }
        }), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.graphicsLayer { translationX = dx.value; alpha = 1f - (abs(dx.value) / maxOf(1f, size.width)).coerceIn(0f, 0.8f) },
            horizontalAlignment = Alignment.CenterHorizontally) {
            val av = AccountSizes.AVATAR_DP.dp
            Box(Modifier.padding(top = 14.dp).size(av)) {
                if (signedIn && profile?.image != null) Art(profile?.image, Modifier.fillMaxSize(), CircleShape, px = 160, glyph = BIcon.PROFILE)
                else Box(Modifier.fillMaxSize().background(if (look.dark) Color(0xFF2C2C30) else Color(0xFFE9E7EB), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon(s), Color(0xFF8E8C94), Modifier.size(26.dp))
                }
                SourceBadge(s, Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).size(av * 0.38f))
            }
            BasicText(title, Modifier.padding(top = if (sub == null) 12.dp else 8.dp, start = 8.dp, end = 8.dp),
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (look.dark) Color.White else Color(0xFF0A0A0C), textAlign = TextAlign.Center),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) BasicText(sub, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = look.accent),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A thick tile: icon on top, label at the bottom; [dot] marks news (an update). */
@Composable
private fun Tile(icon: BIcon, label: String, tint: Color?, dot: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    val ink = tint ?: if (look.dark) Color.White else Color(0xFF0A0A0C)
    val fill = if (look.dark) Color(0x1AFFFFFF) else Color(0x0D000000)
    val stroke = if (look.dark) Color(0x14FFFFFF) else Color(0x0F000000)
    val shape = RoundedCornerShape(AccountSizes.R_DP.dp)
    Box(modifier.height(AccountSizes.TILE_H_DP.dp).pressable(Press.BUTTON, onClick).background(fill, shape).border(1.dp, stroke, shape)) {
        Box(Modifier.align(Alignment.TopCenter).padding(top = 11.dp).size(22.dp)) {
            Icon(icon, ink, Modifier.fillMaxSize())
            if (dot) Box(Modifier.offset(x = 22.dp, y = (-3).dp).size(8.dp).background(look.accent, CircleShape))
        }
        BasicText(label, Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp, start = 5.dp, end = 5.dp),
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ink, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
