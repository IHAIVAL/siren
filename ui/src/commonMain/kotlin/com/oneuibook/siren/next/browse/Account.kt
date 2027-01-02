package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.CoverMoves
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.fingerDrag
import com.oneuibook.siren.next.ui.tap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * The account picture's swipe, one for the picture at a page's top right and the popup's card (user 12-23 "메뉴 안열어도
 * 계정 스와이프 되게", "옆에서 나타나지도 않고 박스 밖으로 사라짐"): [count] places stand side by side, [now] the chosen one, the
 * finger moves the row, and letting go brings the next one in or the same one back. The popup's toggle moves the same row
 * (user 12-23, docs/SMALL_MOTION_PLAN.md 1): its fill stands where the card does, on every frame. [pick] is called once,
 * when the row has come to rest on another place: looking at the next account asks nothing, and a place only passed is
 * never made. Kept by the model, because picking replaces the page with the picture on it.
 */
@Stable
class AccountSwipe(private val count: () -> Int, private val now: () -> Int, private val pick: (Int) -> Unit) {
    /** Where the row stands, in places; null: at rest on the chosen one. */
    private var pos by mutableStateOf<Float?>(null)
    private var goal by mutableStateOf<Int?>(null)
    private var from = 0
    private var raw = 0f
    private var raw0 = 0f
    private var job: Job? = null

    val at: Float get() = pos ?: to.toFloat()
    /** The place the row rests on or is going to. */
    val to: Int get() = goal ?: now()

    /** A finger starts to move the row; one still on its way goes on from there, to the place after the one it was going to. */
    internal fun start() {
        job?.also { job = null }?.cancel()
        if (goal == null) from = now()
        val base = to
        raw = at - base
        raw0 = raw
        goal = base
        pos = at
    }

    /** [by] in widths of the picture or card, rightwards positive. At most one place a swipe; past either end it gives a little. */
    internal fun drag(by: Float) {
        val base = goal ?: return
        // (caught on a longer way of the toggle's, it goes on from there)
        raw = (raw - by).coerceIn(minOf(-1f, raw0), maxOf(1f, raw0))
        pos = base + if (raw != 0f && base + sign(raw).toInt() !in 0 until count()) CoverMoves.rubber(raw, 1f) else raw
    }

    /** The finger is gone: [step] of a width or a flick the same way ([speed], dp a second) goes on; null speed: called off. */
    internal fun release(scope: CoroutineScope, step: Float, speed: Float?) {
        val base = goal ?: return
        val moved = raw - raw0
        val way = sign(moved).toInt()
        val flick = if (speed != null && abs(speed) >= FLICK_DP_S) -sign(speed).toInt() else 0
        val next = base + way
        val goes = speed != null && way != 0 && next in 0 until count() && (flick == way || (flick == 0 && abs(moved) >= step))
        settle(scope, if (goes) next else base, SETTLE_MS, SETTLE)
    }

    /** The toggle's [end] was tapped: the row goes there from where it stands, on its way to another place or at rest. */
    internal fun go(scope: CoroutineScope, end: Int) {
        if (end == to) return
        start()
        settle(scope, end, GLIDE_MS, PlayerMotion.OUT)
    }

    /** A finger on the toggle has the fill ([start] before it): [by] in places, no further than the last one either way. */
    internal fun slide(by: Float) {
        val base = goal ?: return
        raw += by
        pos = (base + raw).coerceIn(0f, count() - 1f)
    }

    /** It let the fill go: to the nearest place, or after a flick ([speed], places a second) the next one its way; null: called off. */
    internal fun land(scope: CoroutineScope, speed: Float?) {
        val base = goal ?: return
        val end = when {
            speed == null -> base
            abs(speed) < FLICK_PLACES_S -> at.roundToInt()
            speed > 0f -> ceil(at).toInt()
            else -> floor(at).toInt()
        }
        settle(scope, end, GLIDE_MS, PlayerMotion.OUT)
    }

    private fun settle(scope: CoroutineScope, end: Int, ms: Int, ease: Easing) {
        goal = end
        // (undispatched: a page or popup going away with the finger down still ends its swipe)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val me = coroutineContext[Job]
            job = me
            try {
                animate(at, end.toFloat(), animationSpec = tween(ms, easing = ease)) { v, _ -> if (job === me) pos = v }
            } finally {
                if (job === me) { if (now() == from && end != from) pick(end); drop() }
            }
        }
    }

    /** The row is at rest on the chosen place. */
    private fun drop() {
        job?.also { job = null }?.cancel()
        pos = null
        goal = null
    }

    companion object {
        const val SETTLE_MS = 200
        private val SETTLE = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        /** The toggle's own glide, tapped or let go: quick at first, no way past the end. */
        const val GLIDE_MS = 250
        /** Places a second. */
        const val FLICK_PLACES_S = 1.5f
        const val FLICK_DP_S = 300f
        /** How far a slow swipe goes to count, or half the picture if that is less. */
        const val STEP_DP = 48f
    }
}

/** Swiping this left or right moves [s]; a drag that is more up or down than sideways is left alone. */
private fun Modifier.accountSwipe(s: AccountSwipe): Modifier = composed {
    val scope = rememberCoroutineScope()
    // (another page has come over its own, which stays made: the swipe ends as it does when the page goes)
    val under = LocalPageLife.current?.covered == true
    pointerInput(s, under) {
        fingerDrag(Orientation.Horizontal, strict = true, grab = s::start, move = { s.drag(it / maxOf(1f, size.width.toFloat())) },
            letGo = { v -> s.release(scope, minOf(AccountSwipe.STEP_DP.dp.toPx() / maxOf(1f, size.width.toFloat()), 0.5f), v?.let { it / density }) })
    }
}

/** The [page]s of the places side by side where [s] has them; whoever draws this clips it. Only what is in sight is there. */
@Composable
private fun AccountPages(count: Int, s: AccountSwipe, modifier: Modifier, page: @Composable (Int) -> Unit) {
    val seen by remember(s, count) { derivedStateOf { (0 until count).filter { abs(it - s.at) < 1f } } }
    Box(modifier) {
        for (i in seen) key(i) { Box(Modifier.matchParentSize().graphicsLayer { translationX = (i - s.at) * size.width }) { page(i) } }
    }
}

/**
 * The pages' account button: the chosen place's picture with its badge (every source as one: the picture of the first
 * account signed in, in the play order); a tap opens the account popup, a swipe left or right goes to the next place without it ([AccountSwipe]). The phone's back gesture leaves the picture itself alone.
 */
@Composable
fun AccountButton(m: BrowseModel) {
    val profile by m.profile.collectAsState()
    val ytm by com.oneuibook.siren.next.ytm.YtmAuth.account.collectAsState()
    val s = m.accountSwipe
    val near by remember(s) { derivedStateOf { m.modes[s.at.roundToInt().coerceIn(m.modes.indices)] } }
    Avatar(near, Modifier.systemGestureExclusion().accountSwipe(s), onClick = { m.accountOpen = true }) {
        fun face(p: Source?): Profile? = when (p) {
            Source.SPOTIFY -> profile
            Source.YTM -> ytm?.let { y -> Profile(y.name, y.photo.ifEmpty { null }) }
            else -> null
        }
        AccountPages(m.modes.size, s, Modifier.fillMaxSize()) {
            val mode = m.modes[it]
            AvatarFace(if (mode == BrowseMode.UNIFIED) com.oneuibook.siren.next.playback.PlayOrder.of(m.prefs).firstNotNullOfOrNull(::face) else face(mode.source))
        }
    }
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

private fun names(s: Source?, local: String, all: String) = when (s) {
    null -> all; Source.LOCAL -> local; Source.SPOTIFY -> "Spotify"; Source.YTM -> "YouTube Music"
}

private fun icon(s: Source?) = when (s) {
    null -> BIcon.UNIFIED; Source.LOCAL -> BIcon.PRISM; Source.SPOTIFY -> BIcon.SPOTIFY; Source.YTM -> BIcon.PLAY_SMALL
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
    // (under the account's picture, where the page has it: beside the bar standing at the right)
    val end = LocalPageHead.current.let { if (it.avatar) it.end.coerceAtLeast(0.dp) else 0.dp }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().tap(Mark.NONE, stringResource(R.string.close)) { close() })
        val w = minOf(AccountSizes.WIDTH_DP.dp, maxWidth - 32.dp)
        Column(Modifier.keysHome(comes = true).align(Alignment.TopEnd).padding(top = top + LocalPageHead.current.room.coerceAtLeast(14.dp), end = 16.dp + end).width(w)
            .graphicsLayer {
                val s = 0.6f + 0.4f * k.value
                scaleX = s; scaleY = s; alpha = k.value
                transformOrigin = TransformOrigin(1f, 0f)
            }
            .background(pop, RoundedCornerShape(AccountSizes.POP_R_DP.dp)).border(1.dp, rim, RoundedCornerShape(AccountSizes.POP_R_DP.dp))
            .pointerInput(Unit) { detectTapGestures { } }) {
            SourceToggle(m.modes, m.accountSwipe)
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
 * The Buds noise-control style toggle (old SourceToggle; user 12-03 "조금 작아도 됨"): a round button per place (every source
 * as one, then each source) on one track, the chosen one filled with the accent, each source's name under it. The fill
 * stands where the row of cards does ([AccountSwipe]): a tap sends both to that place, a finger on the toggle or on the
 * card takes both with it.
 */
@Composable
fun SourceToggle(places: List<BrowseMode>, s: AccountSwipe) {
    val sources = places.map { it.source }
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    val local = stringResource(R.string.source_local)
    val all = stringResource(R.string.nav_source_all)
    val ink = if (look.dark) Color.White else Color(0xFF0A0A0C)
    val grey = Color(0xFF8E8C94)
    BoxWithConstraints(Modifier.fillMaxWidth().height(AccountSizes.TOGGLE_H_DP.dp).testTag(TAG_SOURCE_TOGGLE).semantics { contentDescription = names(sources[s.to], local, all) }
        .pointerInput(s, sources.size) {
            val pad = (26 + AccountSizes.BTN_DP / 2f).dp.toPx()
            fun step() = maxOf(1f, (size.width - 2 * pad) / (sources.size - 1))
            fingerDrag(Orientation.Horizontal, grab = s::start, move = { s.slide(it / step()) }, letGo = { v -> s.land(scope, v?.let { it / step() }) },
                tap = { o -> s.go(scope, sources.indices.minBy { abs(o.x - (pad + it * step())) }) })
        }) {
        val w = maxWidth
        val pad = (26 + AccountSizes.BTN_DP / 2f).dp
        fun cx(i: Float) = pad + (w - pad * 2) * (i / (sources.size - 1))
        val cy = 10.dp + (AccountSizes.BTN_DP / 2f).dp
        val r = (AccountSizes.BTN_DP / 2f).dp
        val track = if (look.dark) Color(0x1FFFFFFF) else Color(0x14000000)
        val base = if (look.dark) Color(0xFF2C2C30) else Color(0xFFE9E7EB)
        // (the card gives a little past either end; the fill stays on the track)
        fun at() = s.at.coerceIn(0f, sources.size - 1f)
        Canvas(Modifier.fillMaxSize()) {
            val th = 13.dp.toPx()
            drawRoundRect(track, Offset(cx(0f).toPx(), cy.toPx() - th / 2), Size((cx(sources.size - 1f) - cx(0f)).toPx(), th), CornerRadius(th / 2))
            for (i in sources.indices) drawCircle(base, r.toPx(), Offset(cx(i.toFloat()).toPx(), cy.toPx()))
            drawCircle(look.accent, r.toPx(), Offset(cx(at()).toPx(), cy.toPx()))
        }
        sources.forEachIndexed { i, src ->
            val on = (1f - abs(at() - i)).coerceIn(0f, 1f)
            // (the three rings are finer than the sources' glyphs: a little larger)
            val g = if (src == null) 11.dp else 10.dp
            Icon(icon(src), lerp(grey, Color.White, on), Modifier.offset(cx(i.toFloat()) - g, cy - g).size(g * 2))
            // (four sources since 12-05: a label gets the room between two buttons and wraps to two lines, "YouTube / Music")
            val room = (w - pad * 2) / (sources.size - 1) + 2.dp
            Box(Modifier.offset(cx(i.toFloat()) - room / 2, cy + r + 5.dp).width(room)
                .semantics(mergeDescendants = true) { role = Role.Tab; selected = i == s.to; onClick { s.go(scope, i); true } }, contentAlignment = Alignment.TopCenter) {
                BasicText(names(src, local, all), style = TextStyle(fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, color = lerp(ink, look.accent, on),
                    textAlign = TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The chosen place's profile card; a left or right swipe brings the next place's in from the side, inside the card's box. */
@Composable
private fun ProfileCard(m: BrowseModel, a: BrowseActions, close: (() -> Unit) -> Unit) {
    val look = LocalLook.current
    val swipe = m.accountSwipe
    fun open(s: Source) {
        val signedIn = signedIn(m, s)
        when {
            s == Source.SPOTIFY && signedIn -> close { m.open(Route.Settings("account")) }
            s == Source.SPOTIFY -> close { a.login() }
            s == Source.YTM && signedIn -> close { m.open(Route.Settings("ytm_account")) }
            s == Source.LOCAL -> if (m.local?.state?.value?.permitted == false) close { a.askLocalPermission() }
            else -> close { a.signIn(s) }
        }
    }
    val fill = if (look.dark) Color(0x1AFFFFFF) else Color(0x0D000000)
    val stroke = if (look.dark) Color(0x14FFFFFF) else Color(0x0F000000)
    val shape = RoundedCornerShape(AccountSizes.R_DP.dp)
    Box(Modifier.padding(horizontal = AccountSizes.PAD_DP.dp).padding(top = (AccountSizes.PAD_DP - 2).dp)
        .fillMaxWidth().height(AccountSizes.CARD_H_DP.dp).testTag(TAG_ACCOUNT_CARD).background(fill, shape).border(1.dp, stroke, shape).clip(shape)
        .accountSwipe(swipe)
        // (every source as one: each account's line is its own button)
        .pressable(Press.ROW, m.modes[swipe.to].source?.let { s -> { open(s) } })) {
        AccountPages(m.modes.size, swipe, Modifier.fillMaxSize()) { i ->
            val s = m.modes[i].source
            if (s != null) ProfileFace(m, s) else AllFace(m, ::open)
        }
    }
}

internal const val TAG_ACCOUNT_CARD = "account_card"
internal const val TAG_SOURCE_TOGGLE = "source_toggle"

private fun signedIn(m: BrowseModel, s: Source) = (s == Source.SPOTIFY && m.loggedIn()) || (s == Source.YTM && com.oneuibook.siren.next.ytm.YtmAuth.account.value != null)

/** What an account card or line says of a source: its picture, its name (or the way in) and what it is. */
private class Account(val signedIn: Boolean, val image: String?, val title: String, val sub: String?)

@Composable
private fun account(m: BrowseModel, s: Source): Account {
    val profile by m.profile.collectAsState()
    val ytm by com.oneuibook.siren.next.ytm.YtmAuth.account.collectAsState()
    val signedIn = signedIn(m, s)
    val image = if (s == Source.YTM) ytm?.photo?.ifEmpty { null } else profile?.image
    val local = stringResource(R.string.source_local)
    val localState = m.local?.state?.collectAsState()?.value
    val (title, sub) = when (s) {
        Source.SPOTIFY -> if (signedIn) (profile?.name?.ifEmpty { null } ?: stringResource(R.string.connected)) to "Spotify" else stringResource(R.string.connect_spotify) to null
        Source.YTM -> if (signedIn) (ytm?.name?.ifEmpty { null } ?: stringResource(R.string.connected)) to "YouTube Music" else stringResource(R.string.ytm_signin) to null
        // (the songs on this device, or the way to the permission: old account card of 내 기기 음악)
        Source.LOCAL -> local to (localState?.let { if (!it.permitted) stringResource(R.string.allow) else if (it.loaded) stringResource(R.string.n_tracks, it.songs.size) else null })
    }
    return Account(signedIn, image, title, sub)
}

/** [s]'s picture, [size] across, with its badge [out] past its edge. */
@Composable
private fun AccountPicture(s: Source, of: Account, size: Dp, glyph: Dp, badge: Dp, out: Dp, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Box(modifier.size(size)) {
        if (of.signedIn && of.image != null) Art(of.image, Modifier.fillMaxSize(), CircleShape, px = 160, glyph = BIcon.PROFILE)
        else Box(Modifier.fillMaxSize().background(if (look.dark) Color(0xFF2C2C30) else Color(0xFFE9E7EB), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon(s), Color(0xFF8E8C94), Modifier.size(glyph))
        }
        SourceBadge(s, Modifier.align(Alignment.BottomEnd).offset(x = out, y = out).size(badge))
    }
}

/** The card of every source as one: each on a line of its own, tapped as its card is. */
@Composable
private fun AllFace(m: BrowseModel, open: (Source) -> Unit) {
    val look = LocalLook.current
    Column(Modifier.fillMaxSize().padding(vertical = 6.dp)) {
        for (s in listOf(Source.SPOTIFY, Source.YTM, Source.LOCAL)) {
            val of = account(m, s)
            Row(Modifier.fillMaxWidth().weight(1f).pressable(Press.ROW, { open(s) }).padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                AccountPicture(s, of, 30.dp, 15.dp, 14.dp, 3.dp)
                BasicText(of.title, Modifier.weight(1f).padding(start = 12.dp, end = 8.dp),
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (look.dark) Color.White else Color(0xFF0A0A0C)),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (of.sub != null) BasicText(of.sub, style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = look.accent), maxLines = 1)
            }
        }
    }
}

/** The card of [s]: its picture, name and service. */
@Composable
private fun ProfileFace(m: BrowseModel, s: Source) {
    val look = LocalLook.current
    val of = account(m, s)
    val title = of.title
    val sub = of.sub
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val av = AccountSizes.AVATAR_DP.dp
        AccountPicture(s, of, av, 26.dp, av * 0.38f, 2.dp, Modifier.padding(top = 14.dp))
        BasicText(title, Modifier.padding(top = if (sub == null) 12.dp else 8.dp, start = 8.dp, end = 8.dp),
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (look.dark) Color.White else Color(0xFF0A0A0C), textAlign = TextAlign.Center),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) BasicText(sub, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = look.accent),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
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
