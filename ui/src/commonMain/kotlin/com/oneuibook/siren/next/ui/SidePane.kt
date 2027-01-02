package com.oneuibook.siren.next.ui

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPagesCovered
import com.oneuibook.siren.next.browse.collectWhileSeen
import com.oneuibook.siren.next.browse.pageLine
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Cards
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LyricsLook
import com.oneuibook.siren.next.layout.PaneStops
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.look.TintConfig
import com.oneuibook.siren.next.lyrics.LyricsBorrow
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.state.PlayerState
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

/**
 * What plays, beside a tablet's page, as the PC's panel has it: the cover with its mirror or the song's Canvas ([SideNow]), and over it,
 * one at a time, its lyrics, the queue or the song's info, each rising over the cover and going down from it again (user 2026-12-28 15:59 KST "아니지 이제 플레이어를 펼 필요가 없지..?", 16:00
 * "거기에 캔버스랑 앨범, 곡정보 볼수 있는 패널을 pc처럼"; until then the player stood there, alone or as one of three). The picture is a card as the
 * page is; the rest lies on the ground the column and the row that plays are on ([com.oneuibook.siren.next.browse.CardsGround]), in the
 * theme's ink. That row opens and shuts it, puts the lyrics and the queue on and off ([PlayBar], [PlayerMotion.toggleAside]) and says what is open: no tabs, no names over it (17:01 "위에
 * 지금재생 가사 대기열 넘어가는 UI는 필요가 없어"). The player comes over the whole window, from the picture or by a pull on that row.
 */
internal object SidePane {
    const val TAG = "side_pane"
    const val TAG_NOW = "side_pane_now"
    const val TAG_LINES = "side_pane_lines"
    const val TAG_QUEUE = "side_pane_queue"
    const val TAG_INFO = "side_pane_info"
    /** The room at its sides, dp, and over what is written on it. */
    const val PAD = 12f
    private const val INFO_H = 36f
    /** The lyrics in the queue's place or the other way round: a fade, nothing moves ([PlayerMotion.swap]'s). Over the cover each rises ([PlayerMotion.asideLayerUp]). */
    private const val SWAP_MS = 260
    private const val PREF_OPEN = "side_panel"
    private const val PREF_TAB = "side_panel_tab"
    private val PREF_SHARES = listOf("side_panel_share_fold", "side_panel_share_tablet")

    /**
     * What it takes of the window's right, dp: a third, over which the page keeps more than half of what the column leaves. On a foldable's, where the
     * column is its rail for it, [FOLD_SHARE] of what that and the ground leave the two cards, which is the [most] anywhere (user 12-29 10:35 KST
     * "핸들은 최대를 50퍼로 하면 되는거지", 12:56 "분할을 그러고 남는거에서 5대5"). So it is until the user has made it another one ([Grip]).
     */
    fun first(win: WindowSpec): Float = if (!com.oneuibook.siren.next.layout.LibraryColumn.leaves(win)) (win.w - SplitShare.BAND) / 3f
        else most(win)
    private fun most(win: WindowSpec): Float = Cards.side(win).let { (win.w - SplitShare.BAND - it - (if (com.oneuibook.siren.next.layout.LibraryColumn.leaves(win)) com.oneuibook.siren.next.layout.LibraryColumn.RAIL_W else it)) * FOLD_SHARE + SplitShare.BAND + it }
    private fun least(win: WindowSpec): Float = minOf(LEAST + SplitShare.BAND + Cards.side(win), first(win))
    /** The narrowest it gets, dp: a phone's lyrics still read well there. */
    private const val LEAST = 300f

    /** The shape of the tall clip the picture shows now ([SideNow]); NaN: none. The narrow stop is there then, the panel itself does not move for it. */
    internal var clip by mutableFloatStateOf(Float.NaN)
    /** What it takes at each width its edge catches on ([PaneStops]), dp: the picture's, and the gap and the room at its sides. */
    fun stops(win: WindowSpec): List<Float> = (SplitShare.BAND + Cards.side(win)).let { round -> PaneStops.of(least(win) - round, most(win) - round, box(win).h, clip).map { it + round } }

    /** What the user made of it, a share of the window's width, on foldables and on tablets; NaN: nothing, [first]. */
    private val shares = arrayOf(mutableFloatStateOf(Float.NaN), mutableFloatStateOf(Float.NaN))
    private fun share(win: WindowSpec) = shares[if (com.oneuibook.siren.next.layout.LibraryColumn.leaves(win)) 0 else 1]
    /** How much wider than [room] the finger has it now, dp; the pages go with it, the lyrics are laid out for another width once it is let go. */
    private var drawn by mutableFloatStateOf(0f)
    private var held by mutableStateOf(false)

    /** What it takes, dp, standing still. */
    fun room(win: WindowSpec): Float = share(win).floatValue.let { if (it.isNaN()) first(win) else (it * win.w).coerceIn(least(win), most(win)) }
    /** And under the finger. */
    fun now(win: WindowSpec): Float = room(win) + drawn
    /** It is to take [to] dp; at [first] it is the window's own again. */
    fun make(win: WindowSpec, to: Float) { share(win).floatValue = if (abs(to - first(win)) < 0.5f) Float.NaN else to.coerceIn(least(win), most(win)) / win.w }
    /** Where the finger at [to] has it, which took it from the stop [from] (NaN: from none of them). */
    fun caught(win: WindowSpec, to: Float, from: Float = Float.NaN): Float = PaneStops.edge(stops(win), to, from).coerceIn(least(win), most(win))
    /** Let go, its edge goes on by this, dp, to the stop it is near. */
    private var on by mutableFloatStateOf(0f)
    const val FOLD_SHARE = 0.5f
    fun box(win: WindowSpec): LBox = LBox(win.w - room(win) + SplitShare.BAND, Cards.top(win), win.w - Cards.side(win), PlayBar.box(win).t)

    /**
     * How the pages make room for it, as they do for a player beside them: they are laid out narrower once it stands there, and on its
     * way what is on them goes along to where that will have it ([ColumnWay.aside], [com.oneuibook.siren.next.browse.SplitMove]; user 12-29 12:56 KST "커버 열때 메인화면이 유동적으로
     * 움직이지 않는점": the one look gave way to the other in a fade). Their ground goes on under it.
     */
    class Way internal constructor(stands: Boolean, /** How much of the window's right it has now, dp. */ internal val takes: () -> Float) {
        /** They are laid out beside it. */
        var narrow by mutableStateOf(stands)
            internal set
    }

    /**
     * Null, and nothing opens there, in a window without the row ([fits]). [song]: there is one, or it is away. [kept]: whether it was
     * open the last time, and at what.
     */
    @Composable
    fun way(motion: PlayerMotion, kept: SharedPreferences, win: WindowSpec, fits: Boolean, song: Boolean): Way? {
        remember(motion) {
            motion.asideWas(kept.getBoolean(PREF_OPEN, false), SideTab.entries.firstOrNull { it.name == kept.getString(PREF_TAB, null) } ?: SideTab.NOW)
            for ((i, s) in shares.withIndex()) s.floatValue = kept.getFloat(PREF_SHARES[i], Float.NaN)
            drawn = 0f; held = false; on = 0f
            motion.asideKept = { open, tab -> kept.edit().putBoolean(PREF_OPEN, open).putString(PREF_TAB, tab.name).apply() }
        }
        SideEffect { motion.asideFits = fits }
        val began = remember(motion) { SystemClock.uptimeMillis() }
        // (as the app comes up with the last song it stands there with it)
        LaunchedEffect(motion, song, fits) { motion.asideStands(song && fits, atOnce = !fits || SystemClock.uptimeMillis() - began < BEGINS_MS) }
        if (!fits) return null
        val way = remember(motion, win) { Way(Snapshot.withoutReadObservation { motion.aside.value >= 1f }) { now(win) * motion.aside.value } }
        LaunchedEffect(way) { snapshotFlow { motion.aside.let { it.value >= 1f && it.targetValue >= 1f } }.collect { way.narrow = it } }
        LaunchedEffect(way) {
            // (let go: its edge stays where the finger left it, or goes on to the stop it is near)
            on = 0f
            snapshotFlow { held }.collectLatest { held ->
                if (held) return@collectLatest
                if (abs(on) > 0.5f) animate(drawn, drawn + on, animationSpec = tween(REST_MS)) { v, _ -> drawn = v } else drawn += on
                on = 0f
                if (drawn == 0f) return@collectLatest
                Snapshot.withMutableSnapshot { make(win, room(win) + drawn); drawn = 0f }
                kept.edit().let { e -> for ((i, s) in shares.withIndex()) if (s.floatValue.isNaN()) e.remove(PREF_SHARES[i]) else e.putFloat(PREF_SHARES[i], s.floatValue); e }.apply()
            }
        }
        return way
    }
    private const val BEGINS_MS = 3000L
    private const val REST_MS = 120
    private const val STILL_MS = 60L

    @Composable
    operator fun invoke(app: SirenApp, win: WindowSpec, motion: PlayerMotion, actions: PlateauActions) {
        // (made from the frame it is asked for, before anything of it shows, until it is out)
        val there by live(remember(motion) { { motion.aside.value > 0f || motion.aside.targetValue > 0f } })
        val ahead = madeAhead(motion, there)
        if (there || ahead) Panel(app, win, motion, actions, there, ahead)
        if (there) Grip(win, motion, app.browse.cards.light)
    }

    /**
     * The split's grip on the gap between the pages and this (user 12-29 10:34 KST "커버랑 최근재생, 가사 이런건 크기조절 돌려줘도 되지 않을까?"): it makes
     * this wider or narrower, the same for all it holds, and never the player's whole window.
     */
    @Composable
    private fun Grip(win: WindowSpec, motion: PlayerMotion, light: Boolean) {
        val b = box(win)
        val view = LocalView.current
        val k by animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "sideGrip")
        DisposableEffect(win) { onDispose { held = false } }
        Box(Modifier.layout { m, c ->
            val p = m.measure(Constraints.fixed(Layout.HANDLE_W.dp.roundToPx(), GRIP_H.dp.roundToPx()))
            layout(c.maxWidth, c.maxHeight) { p.placeWithLayer(((win.w - now(win) + (SplitShare.BAND - Layout.HANDLE_W) / 2f) * density).roundToInt(), ((b.cy - GRIP_H / 2f) * density).roundToInt()) {
                alpha = motion.aside.value.coerceIn(0f, 1f) * motion.asideUp.value; translationX = (1f - motion.aside.value) * now(win) * density } }
        }.testTag(TAG_GRIP).pointerInput(win) {
            var at = 0f; var from = Float.NaN
            fun end() { on = PaneStops.rest(stops(win), at)?.let { it - now(win) } ?: 0f; held = false }
            detectHorizontalDragGestures(onDragStart = { at = now(win); on = 0f; from = stops(win).firstOrNull { abs(it - at) < 0.5f } ?: Float.NaN; held = true }, onDragEnd = ::end, onDragCancel = ::end) { ch, d ->
                ch.consume()
                at -= d / density
                val stops = stops(win)
                if (!from.isNaN() && PaneStops.away(stops, from, at)) from = Float.NaN
                val to = caught(win, at, from)
                if (abs(now(win) - to) > 0.01f && stops.any { abs(it - to) < 0.01f }) Haptics.play(view, Haptics.Kind.STOP)
                drawn = to - room(win)
            }
        }, contentAlignment = Alignment.Center) { GripPill({ k }, parked = false, light = light) }
    }
    const val TAG_GRIP = "side_pane_grip"
    private const val GRIP_H = 120f

    /**
     * Shut, its lyrics stand made with the player down, once nothing moves: their letters are pictures made on other threads, and
     * for the first moments of its way in there were only captions. As the player's own page is made ahead ([LyricsKeep]), and as
     * with that, what the system took back is not made again before it is opened.
     */
    @Composable
    private fun madeAhead(motion: PlayerMotion, there: Boolean): Boolean {
        var ahead by remember { mutableStateOf(false) }
        var asked by remember { mutableIntStateOf(LyricsMemory.asked) }
        val wanted by live(remember(motion, there) { { motion.open.targetValue <= 0f && !(there && motion.asideLayer == SideTab.QUEUE && motion.layered()) } })
        LaunchedEffect(wanted) { Moving.rest(); ahead = wanted }
        LaunchedEffect(there) { if (there) asked = LyricsMemory.asked }
        return ahead && asked == LyricsMemory.asked
    }

    @Composable
    private fun Panel(app: SirenApp, win: WindowSpec, motion: PlayerMotion, actions: PlateauActions, there: Boolean, ahead: Boolean) {
        val b = box(win)
        // (under the player standing open it stays made, for the way back)
        val seen = remember(motion) { { motion.open.value < 1f && (motion.aside.value > 0f || motion.aside.targetValue > 0f) } }
        val s by app.store.state.collectWhileSeen(seen)
        // (its width and what the finger adds to it are read at one place: as it is let go the one takes the other over, and told a frame apart it was for that frame as wide as before the pull)
        val place = Modifier.layout { m, c ->
            val on = box(win)
            val p = m.measure(Constraints.fixed((on.w + drawn).dp.roundToPx(), on.h.dp.roundToPx()))
            layout(c.maxWidth, c.maxHeight) { p.placeWithLayer((on.l - drawn).dp.roundToPx(), on.t.dp.roundToPx()) { if (!motion.asideFalls) translationX = (1f - motion.aside.value) * now(win) * density } }
        }
        // (a clip there rests under the player, whose own one plays then)
        val covered = remember(motion) { { motion.open.value > 0f || motion.open.targetValue > 0f } }
        CompositionLocalProvider(LocalAnchorsOf provides TAG, LocalInk provides LocalLook.current.text, LocalPagesCovered provides covered) {
            // (a finger on it is not the page's under it)
            WhileSeen(seen, place) {
                Box(Modifier.testTag(TAG).clipToBounds().pointerInput(Unit) { }.pull(motion)) {
                    val info = motion.asideInfoUp; val up = motion.asideUp
                    val dens = LocalDensity.current.density
                    val over by live(remember(motion) { { info.value > 0f } })
                    val all by live(remember(motion) { { info.value >= 1f } })
                    val layer = motion.asideLayerUp
                    val layered by live(remember(motion) { { motion.layered() } })
                    val whole by live(remember(motion) { { layer.value >= 1f } })
                    val shows = remember(motion, seen) { { seen() && motion.layered() && info.value < 1f } }
                    // (the layers lie on the ground itself: what one comes over ends where it begins)
                    // (pulled down it goes under the row that plays, and let go so the page comes over what is left of it)
                    Box(Modifier.fillMaxSize().graphicsLayer { translationY = (1f - up.value) * size.height }
                        .drawWithContent { clipRect(left = if (motion.asideFalls) (1f - motion.aside.value) * now(win) * density else 0f) { this@drawWithContent.drawContent() } }) {
                        if (there && !whole && !all) Box(Modifier.fillMaxSize().under { maxOf(layer.value, info.value) }) { SideNow(app, s, win, motion, Modifier.fillMaxSize().testTag(TAG_NOW)) }
                        // (the lyrics stand made under the cover too, at their rest, for the press that brings them up)
                        if (layered || ahead) WhileSeen(shows, Modifier.fillMaxSize().under { info.value }.graphicsLayer { translationY = (1f - layer.value) * size.height }) {
                            // (what is there before anything of it shows is there at once: as it sets out it is not the lyrics kept under the cover)
                            val was = remember { booleanArrayOf(false) }
                            val unseen = Snapshot.withoutReadObservation { !was[0] || motion.aside.value <= 0f || info.value >= 1f }
                            SideEffect { was[0] = layered }
                            Crossfade(if (there && layered) motion.asideLayer else SideTab.LYRICS, Modifier.fillMaxSize().panelPull(pulled(motion, layer, b.h * dens)), animationSpec = if (unseen) snap() else tween(SWAP_MS), label = "sidePane") { p ->
                                when (p) {
                                    SideTab.LYRICS -> OnAlbum(app, s, win) { Lines(app, win, s, motion, shows) }
                                    else -> Box(Modifier.fillMaxSize().padding(start = (PAD - PANEL_SIDE).dp, top = PAD.dp, end = (PAD - PANEL_SIDE).dp).testTag(TAG_QUEUE)) {
                                        Queue(app, queueList(app, s), Int.MAX_VALUE, rememberLazyListState(), actions, top = 0f, end = { PANEL_SIDE }, head = { 1f }, toLyrics = null) { }
                                    }
                                }
                            }
                        }
                    }
                    if (there && over) Column(Modifier.fillMaxSize().testTag(TAG_INFO).graphicsLayer { translationY = (1f - info.value) * size.height }.pointerInput(Unit) { }) {
                        val pull = pulled(motion, info, b.h * dens)
                        Row(Modifier.fillMaxWidth().padding(start = (PAD + 10f).dp, top = PAD.dp, end = PAD.dp, bottom = 6.dp).height(INFO_H.dp), verticalAlignment = Alignment.CenterVertically) {
                            BasicText(stringResource(R.string.side_info), Modifier.weight(1f), style = TextStyle(color = LocalInk.current, fontSize = 17.sp, fontWeight = FontWeight.Bold))
                            SideButton(BIcon.CLOSE, stringResource(R.string.close), 15f) { motion.showAsideInfo(false) }
                        }
                        SongInfo(Modifier.fillMaxSize().panelPull(pull).padding(horizontal = (PAD - PANEL_SIDE).dp), app, s.track) { motion.showAsideInfo(false) }
                    }
                }
            }
        }
    }

    /** The lyrics or the queue lie over the cover, or are on their way. */
    private fun PlayerMotion.layered() = asideLayerUp.value > 0f || asideLayerUp.targetValue > 0f
    /** Of what this is only what is over the foot of it that [by], 0 .. 1 of it, something has come over. */
    private fun Modifier.under(by: () -> Float): Modifier = drawWithContent { clipRect(bottom = size.height * (1f - by())) { this@drawWithContent.drawContent() } }

    /** What a list there moves, [h] px high, pulled down while it is at its top ([PanelPull]): what it is in, off the cover. */
    @Composable
    private fun pulled(motion: PlayerMotion, what: Animatable<Float, *>, h: Float): PanelPull {
        val slack = PanelPull.SLACK_DP * LocalDensity.current.density
        val pull = remember(motion, what, h) { PanelPull(motion, { h }, slack, what) }
        // (gone from under the finger that pulled it down)
        DisposableEffect(pull) { onDispose { pull.settle() } }
        return pull
    }

    /**
     * Pulled up over the cover the song's info comes with the finger, and pulled down by its head it goes (user 12-29 14:16 KST "곡정보
     * 버튼 못생겼어 이것도 슬라이드식으로 바꾸고"). Here and not on either of the two: each is gone once the other has all of the panel. Down is one
     * step at a time, as Back is ([PlayerMotion.asideBack]): the info goes, then the lyrics or the queue, and from the cover a pull takes
     * the panel itself along, and far or fast enough it is shut (user 2027-01-02 17:35 KST "슬라이드로 내여서 끌수도 있게"). One pull moves one of
     * them, the one it began with. What scrolls there has its own pulls, from its top ([pulled]).
     */
    private fun Modifier.pull(motion: PlayerMotion): Modifier = pointerInput(motion) {
        val info = motion.asideInfoUp
        val v = VelocityTracker()
        var began = false; var has: Animatable<Float, *>? = null; var last = 0L
        // (held still before it is let go it has no speed: no move comes then to say so)
        fun end(speed: Float) { has?.let { has = null; motion.release(it, if (SystemClock.uptimeMillis() - last > STILL_MS) 0f else speed) } }
        detectVerticalDragGestures(onDragStart = { v.resetTracking(); began = true; has = null },
            onDragEnd = { end(-v.calculateVelocity().y / size.height) }, onDragCancel = { end(0f) }) { ch, d ->
            if (began && d != 0f) {
                began = false
                has = when {
                    motion.at(info) > 0f -> info
                    motion.at(motion.asideLayerUp) > 0f -> motion.asideLayerUp
                    d < 0f -> info
                    else -> motion.asideUp.takeIf { motion.asideOpen != null }
                }
            }
            val a = has ?: return@detectVerticalDragGestures
            ch.consume()
            last = ch.uptimeMillis
            v.addPosition(last, ch.position)
            motion.drag(a, -d / size.height)
        }
    }

    /** The lyrics on a card of the album's colours, the player's own ground and its white letters (user 12-29 07:49 KST "가사 배경 그냥 도로 앨범색으로"); bare on the window's ground until then. */
    @Composable
    private fun OnAlbum(app: SirenApp, s: PlayerState, win: WindowSpec, lines: @Composable () -> Unit) {
        val dark = LocalLook.current.dark
        val form = RoundedCornerShape(Layout.splitR(win).dp)
        val arts by app.art.ready.collectAsState()
        val t = s.track
        LaunchedEffect(t?.id) { t?.let { app.art.want(it) } }
        // (the last song's stays until the next one's is there)
        val art = remember { arrayOfNulls<Art>(1) }.let { held -> arts[t?.id]?.also { held[0] = it } ?: held[0] }
        Box(Modifier.fillMaxSize().clip(form).background(Color(TintConfig.DEFAULT.color))) {
            StageBack(art, dark = dark)
            // (under the finger they stay as they are broken, in its middle and dimmed, and are broken anew once it is let go)
            val moves by live(remember { { held || on != 0f } })
            val dim by animateFloatAsState(if (moves) 0.35f else 1f, tween(SWAP_MS / 2), label = "sideDim")
            CompositionLocalProvider(LocalInk provides Color.White) {
                Box(Modifier.layout { m, c ->
                    val p = m.measure(Constraints.fixed(box(win).w.dp.roundToPx(), c.maxHeight))
                    layout(c.maxWidth, c.maxHeight) { p.place((c.maxWidth - p.width) / 2, 0) }
                }.graphicsLayer { alpha = dim }) { lines() }
            }
            Box(Modifier.fillMaxSize().border(1.dp, pageLine(dark), form))
        }
    }

    @Composable
    private fun Lines(app: SirenApp, win: WindowSpec, s: PlayerState, motion: PlayerMotion, seen: () -> Boolean) {
        val c = LocalContext.current
        val t = s.track
        val found by app.lyrics.lyrics.collectAsState()
        val state by remember(t?.id) { androidx.compose.runtime.derivedStateOf { t?.id?.let { found[it] } } }
        val raw = (state as? LyricsFor.Found)?.lyrics
        val marked = app.lyricOffsets.startOf(t?.id)
        val note = stringResource(R.string.lyr_other_version_timed)
        val words = remember(raw, marked, t?.durationMs, s.bpm) { LyricsBorrow.forTrack(raw, t?.title, t?.durationMs ?: 0L, marked, note, s.bpm ?: 0f) }
        if (words == null) {
            Column(Modifier.fillMaxSize().testTag(TAG_PAGE_WAIT), Arrangement.Center, Alignment.CenterHorizontally) { NoLines(app, t, none = state == LyricsFor.None) }
            return
        }
        val off = app.lyricOffsets.shiftOf(t?.id)
        val korean = LocalConfiguration.current.locales[0].language == "ko"
        val lines = stillSame(remember(words, s.singOn, korean) { LyricsTimeline.shown(words, s.singOn, preview = false, koreanCredits = korean) })
        val source = remember(words) { sourceOf(c, words) }
        fun line(top: Boolean): (@Composable () -> Unit)? = source?.let { l -> { LyricsSourceLine(l, top) { t?.let { app.lyricsInfo = it } } } }
        // (as large as in the player)
        val size = LyricsPrefs.Size.of(LyricsPrefs.mainSizes(win.w, win.h, foldSplit = false, expanded = false), page = true)
        val sizes by app.browse.lyrics.sizes.collectAsState()
        val style = remember(sizes, size) { LyricsStyle.ofSp(app.browse.lyrics.sp(size)) }
        val now by rememberUpdatedState({ app.lyricClock.at(s.playback, t?.id, SystemClock.elapsedRealtime()) - off })
        val rests by live(remember(seen) { { !seen() } })
        val foot = Layout.CHIP_H + Layout.CHIP_FOOT
        // (shut, another song's lines are made at a rest too)
        var made by remember { mutableStateOf<Any?>(null) }
        LaunchedEffect(lines, rests) { if (rests) Moving.rest(); made = lines }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!rests || made === lines) LyricsPage(lines, { now() }, { app.play.seek(it + off) },
                    Modifier.fillMaxSize().padding(horizontal = SIDE_LINES.dp).testTag(TAG_LINES),
                    anchor = ((box(win).h - foot) * LyricsLook.BIG_ANCHOR).dp, style = style, header = line(true), footer = line(false), resting = rests,
                    onShare = if (com.oneuibook.siren.next.browse.SHARE_PICTURES) { { page, i -> shareLine(app, t, words, page, i) } } else null)
            }
            val menus = LocalMenus.current
            val here = { startLyricsHere(app, t, raw, s.playback.positionAt(SystemClock.elapsedRealtime())) }
            Chips(Modifier.fillMaxWidth().padding(end = (PAD - Layout.CHIP_END).coerceAtLeast(0f).dp).height(foot.dp), words.hasPron, s.singOn,
                startsElsewhere(words, t, off, marked), here, motion, app, queue = false) {
                menus?.pop(aaEntries(c, app, t?.id, words, here, size) { }, heading = c.getString(R.string.set_lyrics), anchor = menus.anchor(TAG + "chip_Aa"))
            }
        }
    }
    /** The lines keep their own 16dp within this (the lyrics library's): with it they start where the tabs' and the cover's sides do. */
    private const val SIDE_LINES = 4f
}

/** A button of the panel's, [size] dp large in a finger's room. */
@Composable
internal fun SideButton(icon: BIcon, name: String, size: Float = 20f, modifier: Modifier = Modifier, ink: androidx.compose.ui.graphics.Color = LocalInk.current, onClick: () -> Unit) =
    Box(modifier.size(38.dp).tap(onClick).semantics { contentDescription = name }, contentAlignment = Alignment.Center) { Icon(icon, ink, Modifier.size(size.dp)) }
