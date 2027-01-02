package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.keysFromAbove
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.ArtPicture
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.collectWhileSeen
import com.oneuibook.siren.next.layout.BarSpot
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.ShellForm
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.outputLabel
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.YtmItem

/**
 * What plays, along the foot of a tablet or an unfolded foldable on its side while the player is down (user card 2026-12-27 10:32 KST): the one
 * plateau in its one-row form, as wide as the window, where every other window has the music's bar beside the tabs. It has a place
 * of its own there, on the ground the column stands on, and the page's card ends over it (user 12-28 "아래 재생바도 플로팅이 아니라
 * 분리하고"; until then a glass card over the page). The player grows out of it ([spot]).
 */
internal object PlayBar {
    const val TAG = "play_bar"
    /** The room at its sides, dp, as much as its cover leaves over and under it, and the corners the player grows out of it with. */
    const val SIDE = 8f
    const val ROUND = 26f
    /** How long it takes to come with the first song. */
    const val COMES_MS = 280
    /** The row in its three forms, with [times] dp for each of its times. */
    private fun forms(times: Float) = PlateauRows.Line.entries.map { PlateauRows.Form(Classic.Form.LINE, PlateauRows.LINE_H, times = times, line = it) }
    private val FORMS = forms(PlateauRows.LINE_TIMES)
    /** The one the window [win] has: as the shell has decided ([WindowSpec.line]), else as its width says. */
    fun form(win: WindowSpec): PlateauRows.Form = FORMS[(win.line ?: PlateauRows.lineOf(win.w)).ordinal]
    /** The buttons of the row, which do their work here; anywhere else a press opens [SidePane] at what plays, and a pull up the player. */
    private val STAYS = listOf(PlateauRows.Part.WORDS, PlateauRows.Part.QUEUE, PlateauRows.Part.PANEL, PlateauRows.Part.ACTIONS, PlateauRows.Part.MORE, PlateauRows.Part.SHUFFLE, PlateauRows.Part.PREV, PlateauRows.Part.PLAY,
        PlateauRows.Part.NEXT, PlateauRows.Part.REPEAT, PlateauRows.Part.BAR, PlateauRows.Part.VOLUME, PlateauRows.Part.QUALITY, PlateauRows.Part.DEVICE)

    /** The windows that have it: those with the library's column. */
    fun on(win: WindowSpec): Boolean = ShellForm.menu(win) != ShellForm.Menu.NONE

    /** How far over the window's foot it ends: its cover stands as far from that as from the page's card over it, clear of the gestures' line (user 12-29 "플레이어 위아래 간격이랑"). */
    fun foot(win: WindowSpec): Float = maxOf(win.insets.bottom - UNDER, 0f)
    /** What of the room under its cover may lie over the system's own strip. */
    private const val UNDER = 4f
    fun box(win: WindowSpec): LBox = (win.h - foot(win)).let { LBox(SIDE, it - PlateauRows.LINE_H, win.w - SIDE, it) }
    /** Its place at the window's foot, over which the page ends. */
    fun room(win: WindowSpec): Float = win.h - box(win).t

    /** Where the player grows out of. */
    fun spot(win: WindowSpec): BarSpot = box(win).let { b -> val f = form(win); PlateauRows.of(b.w, 0f, f).let { r ->
        BarSpot(b, r[PlateauRows.Part.COVER].box.offset(b.l, b.t), names = b.l + r[PlateauRows.Part.TITLE].box.r, round = ROUND, lift = PlateauRows.lineLift(f), apart = PlateauRows.LINE_APART_NAMES, title = PlateauRows.LINE_TITLE, gap = PlateauRows.LINE_COVER_GAP) } }

    /** How much of it there is with the player [open] so far: it goes as its names do on the player growing out of it. */
    fun shows(open: Float): Float = 1f - Layout.smooth((open / Layout.BAR_TEXT_GONE).coerceIn(0f, 1f))

    /**
     * How much of its place it has under the page's card with the player [open] so far: the card goes down over it as the player
     * comes to rest, its names long gone by then.
     */
    fun stands(open: Float): Float = 1f - Layout.smooth(((open - BAR_LEFT) / (1f - BAR_LEFT)).coerceIn(0f, 1f))
    private const val BAR_LEFT = 0.3f

    /** Whether a finger that comes down at ([x], [y]) of the row of the window [win] may open the player. */
    fun opens(win: WindowSpec, x: Float, y: Float): Boolean {
        val rows = PlateauRows.of(box(win).w, 0f, form(win))
        fun on(p: PlateauRows.Part) = rows[p].let { it.alpha > 0f && x in it.box.l..it.box.r && y in it.box.t..it.box.b }
        return STAYS.none(::on)
    }

    /**
     * The row. It stays made under the player standing open, out of its place and with
     * nothing done for it; on the player's way it is a layer that goes out. [actions]: the player's own buttons, on whose row
     * the cover and where it is free open what plays beside the pages, the title its album's page and the artist theirs, the lyrics and the queue those ([SidePane]). [lift], [letGo]: a finger's way up from it, dp and dp a second.
     */
    @Composable
    operator fun invoke(app: SirenApp, win: WindowSpec, motion: PlayerMotion, actions: PlateauActions, lift: (Float) -> Unit, letGo: (Float) -> Unit,
                        /** How far it has risen from under the window's foot, 0 .. 1 ([ShellWay]). */ risen: () -> Float = { 1f },
                        /** It is on its way out of a window that has it no more, whatever the player does there. */ goes: Boolean = false,
                        /** The window is the one it was, made another size at most ([ShellWay.window]), and things move: its other form comes as a way. */ glides: Boolean = false) {
        val way = form(win).line.let { line -> remember { LineWay(line) }.also { it.to(line, glides) } }
        way.Runs()
        val open = remember(motion, goes) { if (goes) ({ 0f }) else ({ motion.open.value }) }
        val down = remember(open) { { open() < Layout.BAR_TEXT_GONE } }
        val near = remember(open) { { open() < 1f } }
        val s by app.store.state.collectWhileSeen(near)
        val opening = app.browse.opening
        val song = s.track != null || opening != null
        val comes = animateFloatAsState(if (song) 1f else 0f, tween(COMES_MS), label = "playBar")
        if (!song) return
        val look = LocalLook.current
        val b = remember(win) { box(win) }
        val up by rememberUpdatedState(lift)
        val end by rememberUpdatedState(letGo)
        val does = remember(actions, motion) {
            object : PlateauActions by actions {
                // (a song on its way is shown before it is the player's: no page yet)
                override fun artist(none: () -> Unit) = if (app.browse.opening != null) none() else actions.artist(none)
                override fun album(none: () -> Unit) = if (app.browse.opening != null) none() else actions.album(none)
                override fun lyrics() = motion.toggleAside(SideTab.LYRICS)
                override fun queue() = motion.toggleAside(SideTab.QUEUE)
                // (the PC's panel button, user 2027-01-02 17:42 KST "그 PC에서 쓰는 분할버튼이면 충분한거 아닌가": opens it at the cover, shuts whatever is there)
                override fun panel() = if (motion.asideOpen != null) motion.shutAside() else motion.openAside(SideTab.NOW)
            }
        }
        val shown = if (opening != null) s.comes(opening) else s
        val picture = songPicture(app, s.track?.id, opening)
        val place = Modifier.layout { m, c ->
            val p = m.measure(Constraints.fixed(b.w.dp.roundToPx(), b.h.dp.roundToPx()))
            layout(c.maxWidth, c.maxHeight) { p.place(b.l.dp.roundToPx(), (b.t + (win.h - b.t) * (1f - risen())).dp.roundToPx()) }
        }
        val out = outputLabel(app)
        val dens = LocalDensity.current
        val measurer = rememberTextMeasurer()
        // (as wide as they get in this song, so that nothing moves as they go: every digit is as wide as the others)
        val ends = widestTime(shown.playback.durationMs)
        val times = remember(ends, dens, measurer) {
            maxOf(PlateauRows.LINE_TIMES, measurer.measure(ends, TextStyle(fontSize = PlateauRows.LINE_TIMES_SP.sp, fontWeight = FontWeight.Medium), maxLines = 1).size.width / dens.density + 2f)
        }
        val forms = remember(times) { forms(times) }
        val hand = Modifier.pointerInput(win) {
            awaitEachGesture {
                val at = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
                if (!opens(win, at.x / density, at.y / density)) return@awaitEachGesture
                motion.drawAhead()
                // (told after the tap and the drag have been)
                try { while (awaitPointerEvent(PointerEventPass.Final).changes.any { it.pressed }) { } } finally { motion.touchOver() }
            }
        }.pointerInput(Unit) {
            val v = VelocityTracker()
            var y = 0f
            detectVerticalDragGestures(onDragStart = { v.resetTracking(); y = 0f }, onDragEnd = { end(v.calculateVelocity().y / density) }, onDragCancel = { end(0f) }) { ch, d ->
                y += d
                v.addPosition(ch.uptimeMillis, Offset(0f, y))
                up(d / density)
            }
        }
        val fades = Modifier.graphicsLayer { alpha = comes.value * shows(open()) }
        // (the pages go on under its place: no finger beside the row is theirs. Under the player it is not in the way)
        WhileSeen(down, Modifier.layout { m, c ->
            val h = room(win).dp.roundToPx()
            val p = m.measure(Constraints.fixed(c.maxWidth, h))
            layout(c.maxWidth, c.maxHeight) { p.place(0, c.maxHeight - h) }
        }) { Box(Modifier.fillMaxSize().pointerInput(Unit) { }) }
        // (in its place all the way, for the finger that pulls the player up; what is seen of it goes as it has gone out)
        WhileSeen(near, place) {
            Box(Modifier.testTag(TAG).keysFromAbove().then(hand)) {
                WhileSeen(down, Modifier.fillMaxSize()) {
                    Box(fades) {
                        CompositionLocalProvider(LocalUnseen provides { !down() }, LocalAnchorsOf provides TAG, LocalInk provides look.text) {
                            Plateau(shown, { PlateauAt(LBox(0f, 0f, b.w, b.h), form = forms[way.from.ordinal], formTo = forms[way.line.ordinal], formK = way.k()) }, out, does, look.dark, onFoldTap = { motion.toggleAside(SideTab.NOW) },
                                panel = motion.asideOpen?.panel, aside = motion.asideOpen != null, face = false, bare = false, accent = PlayerAccent.animated(app.browse.app, true, look.dark, s.palette.corners.firstOrNull() ?: 0),
                                cover = { m -> ArtPicture(picture, m, RoundedCornerShape(12.dp), rim = true) })
                            // (the row is pressed by where it is free; its cover stands for that)
                            val art = remember(win) { spot(win).art.offset(-b.l, -b.t) }
                            Box(Modifier.place(art).part(stringResource(R.string.a11y_open_player)) { motion.toggleAside(SideTab.NOW) })
                        }
                    }
                }
            }
        }
    }

    /**
     * The row's way from one of its forms to another, as its window is made another size over the border between them ([PlateauRows.lineOf]): a quarter of a second, in
     * which every part goes from its place in the one to that in the other. Folded, unfolded or turned, it is there at once.
     */
    private class LineWay(first: PlateauRows.Line) {
        /** The form it has or is going to, and the one it comes [from]. */
        var line by mutableStateOf(first)
            private set
        var from by mutableStateOf(first)
            private set
        private var at by mutableStateOf(Animatable(1f))
        private var count by mutableIntStateOf(0)
        fun k(): Float = at.value.coerceIn(0f, 1f)
        fun to(now: PlateauRows.Line, glides: Boolean) = Snapshot.withoutReadObservation {
            if (now == line) { if (!glides && at.value < 1f) at = Animatable(1f) }
            else {
                // (turned round on its way: from where it is. To the third one it goes from the one it is nearer)
                val k = k(); val back = now == from
                from = if (back || k >= 0.5f) line else from
                line = now; at = Animatable(if (!glides) 1f else if (back) 1f - k else 0f); count++
            }
        }
        @Composable
        fun Runs() { LaunchedEffect(count) { if (at.value < 1f) at.animateTo(1f, ColumnFold.WAY) } }
    }

    /** A tapped YouTube Music song still being opened shows at once, over the one that plays on, as on the music's bar. */
    private fun PlayerState.comes(it: YtmItem): PlayerState = copy(track = Track(TrackId.of(Source.YTM, it.id), it.title, it.artist, it.album, it.durationMs, it.thumb.ifEmpty { null }),
        playback = Playback(playing = false, durationMs = it.durationMs))
}
