package com.oneuibook.siren.next.ui

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.collectWhileSeen
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LyricsLook
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.lyrics.LyricsBorrow
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.PlayerState

/**
 * What the lyrics' or the queue's button of the row along a tablet's foot ([PlayBar]) opens: that alone, at the pages' right,
 * over the row and as the PC's right panel (user 2026-12-28 11:29 KST "두개가 동시에 열리는데 이거이제그만해야하지 않나", 11:33
 * "누른 것만 열기"; it opened the player with it, and left the pages a third of the window). The lines, the queue and the ground
 * under them are the player's own parts. The player comes up over it with the same panel open in the same place
 * ([PlayerMotion.asideOpen]).
 */
internal object SidePane {
    const val TAG = "side_pane"
    const val TAG_LINES = "side_pane_lines"
    const val TAG_QUEUE = "side_pane_queue"
    /** The room round its card, dp: over it, and to the page. As the library's column has them. */
    private const val TOP = 8f
    private const val GAP = 6f
    /** Its lines, and the queue's capsules, start this far under its top. */
    private const val HEAD = 14f
    /** One panel over the other's place: a fade, nothing moves ([PlayerMotion.swap]'s). */
    private const val SWAP_MS = 260

    /** What it takes of the window's right, dp: as much as the lyrics have beside the player ([SplitShare.lines]), so that they stay where they are as that comes up. */
    fun room(win: WindowSpec): Float = (win.w - SplitShare.BAND) / 3f
    fun box(win: WindowSpec): LBox = LBox(win.w - room(win) + SplitShare.BAND, com.oneuibook.siren.next.layout.Cards.top(win), win.w - com.oneuibook.siren.next.layout.Cards.side(win), PlayBar.box(win).t)
    /** MOCK 12-28: the lyrics lie on the ground itself. */
    @JvmField var bare = System.getenv("LYR") == "ground"

    /**
     * How the pages make room for it: what is on them is laid out once, in the first frame, for the width it has at the end, and
     * what they looked like gives way to that as the pane goes ([PagesStep]); their ground goes on under it.
     */
    class Way internal constructor(stands: Boolean, internal val pages: Modifier, /** How much of the window's right it has now, dp. */ internal val takes: () -> Float) {
        /** They are laid out beside it. */
        var narrow by mutableStateOf(stands)
            internal set
    }

    /** Null, and nothing opens there, in a window without the row ([fits]). [song]: there is one, or it is shut. */
    @Composable
    fun way(motion: PlayerMotion, win: WindowSpec, fits: Boolean, song: Boolean): Way? {
        SideEffect { motion.asideFits = fits }
        LaunchedEffect(motion) { motion.keepAside() }
        LaunchedEffect(motion, song) { if (!song && motion.asideOpen != null) motion.shutAside() }
        if (!fits) return null
        val density = LocalDensity.current.density
        val layer = rememberGraphicsLayer()
        val step = remember(layer, density) { PagesStep(layer, density, under = true) }
        val way = remember(step, motion, win.w) {
            Way(Snapshot.withoutReadObservation { motion.aside.value >= 1f }, Modifier.asStepped(step) { win.w - room(win) * motion.aside.value }) { room(win) * motion.aside.value }
        }
        LaunchedEffect(way) {
            // (null: on its way. Turned round, it goes back to the picture, and they are laid out anew under that once it is there)
            snapshotFlow { motion.aside.let { if (it.value != it.targetValue) null else it.value >= 1f } }.collect { stands ->
                if (stands == null) {
                    val opens = motion.aside.targetValue > 0.5f
                    val beside = win.w - room(win)
                    step.begin(if (opens) win.w else beside, if (opens) beside else win.w)
                    way.narrow = opens
                } else { way.narrow = stands; step.end() }
            }
        }
        return way
    }

    @Composable
    operator fun invoke(app: SirenApp, win: WindowSpec, motion: PlayerMotion, actions: PlateauActions) {
        // (made from the frame it is asked for, before anything of it shows, until it is out)
        val there by live(remember(motion) { { motion.aside.value > 0f || motion.aside.targetValue > 0f } })
        val ahead = madeAhead(motion, there)
        if (there || ahead) Card(app, win, motion, actions, there)
    }

    /**
     * Shut, its lyrics stand made with the player down, once nothing moves: their letters are pictures made on other threads, and
     * for the first moments of its way in there were only captions. As the player's own page is made ahead ([LyricsKeep]), and as
     * with that, what the system took back is not made again before it is opened.
     */
    @Composable
    private fun madeAhead(motion: PlayerMotion, there: Boolean): Boolean {
        var ahead by remember { mutableStateOf(false) }
        var asked by remember { mutableIntStateOf(LyricsMemory.asked) }
        val wanted by live(remember(motion, there) { { motion.open.targetValue <= 0f && !(there && motion.asideHas != Panel.LYRICS) } })
        LaunchedEffect(wanted) { Moving.rest(); ahead = wanted }
        LaunchedEffect(there) { if (there) asked = LyricsMemory.asked }
        return ahead && asked == LyricsMemory.asked
    }

    @Composable
    private fun Card(app: SirenApp, win: WindowSpec, motion: PlayerMotion, actions: PlateauActions, there: Boolean) {
        val b = remember(win) { box(win) }
        val out = room(win)
        // (under the player standing open it stays made, for the way back)
        val seen = remember(motion) { { motion.open.value < 1f && (motion.aside.value > 0f || motion.aside.targetValue > 0f) } }
        val s by app.store.state.collectWhileSeen(seen)
        val place = Modifier.layout { m, c ->
            val p = m.measure(Constraints.fixed(b.w.dp.roundToPx(), b.h.dp.roundToPx()))
            layout(c.maxWidth, c.maxHeight) { p.placeWithLayer(b.l.dp.roundToPx(), b.t.dp.roundToPx()) { translationX = (1f - motion.aside.value) * out * density } }
        }
        CompositionLocalProvider(LocalAnchorsOf provides TAG, LocalLyricsInk provides if (bare) LocalLook.current.text else Color.White) {
            // (a finger on it is not the page's under it)
            WhileSeen(seen, place) {
                val shape = remember(win) { RoundedCornerShape(Layout.splitR(win).dp) }
                Box(Modifier.testTag(TAG).then(if (bare) Modifier else Modifier.clip(shape).background(Color(GROUND))).pointerInput(Unit) { }) {
                    if (there && !bare) Ground(app, s)
                    // (what is there before anything of it shows is there at once)
                    val unseen = Snapshot.withoutReadObservation { motion.aside.value <= 0f }
                    Crossfade(if (there) motion.asideHas else Panel.LYRICS, animationSpec = if (unseen) snap() else tween(SWAP_MS), label = "sidePane") { p ->
                        when (p) {
                            Panel.LYRICS -> Lines(app, win, s, motion, seen)
                            Panel.QUEUE -> Box(Modifier.fillMaxSize().padding(top = HEAD.dp).testTag(TAG_QUEUE)) {
                                Queue(app, queueList(app, s), Int.MAX_VALUE, rememberLazyListState(), actions, top = 0f, end = { PANEL_SIDE }, head = { 1f }, toLyrics = null) { }
                            }
                            // (come up in the player over it, and that gone down)
                            Panel.INFO -> SongInfo(Modifier.fillMaxSize().padding(top = HEAD.dp), app, s.track) { }
                            null -> {}
                        }
                    }
                }
            }
        }
    }

    /** The player's ground, the playing cover's; another song's comes in over the last one's once it is there. */
    @Composable
    private fun Ground(app: SirenApp, s: PlayerState) {
        val ready by app.art.ready.collectAsState()
        val id = s.track?.id
        val art by remember(id) { androidx.compose.runtime.derivedStateOf { id?.let { ready[it] } } }
        var last by remember { mutableStateOf(art) }
        art?.let { if (it !== last) last = it }
        val dark = LocalLook.current.dark
        Crossfade(last, animationSpec = tween(ArtChange.blendMs(PAL_BLEND_MS), easing = PlayerMotion.EASE), label = "sidePaneGround") { StageBack(it, dark = dark) }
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
        // (as large as beside the player)
        val size = LyricsPrefs.Size.of(LyricsPrefs.mainSizes(win.w, win.h, foldSplit = false, expanded = false), page = true)
        val sizes by app.browse.lyrics.sizes.collectAsState()
        val style = remember(sizes, size) { LyricsStyle.ofSp(app.browse.lyrics.sp(size)) }
        val now by rememberUpdatedState({ app.lyricClock.at(s.playback, t?.id, SystemClock.elapsedRealtime()) - off })
        val rests by live(remember(seen) { { !seen() } })
        val top = HEAD + Layout.CHIP_H + 6f
        // (shut, another song's lines are made at a rest too)
        var made by remember { mutableStateOf<Any?>(null) }
        LaunchedEffect(lines, rests) { if (rests) Moving.rest(); made = lines }
        Box(Modifier.fillMaxSize()) {
            if (!rests || made === lines) LyricsPage(lines, { now() }, { app.play.seek(it + off) },
                Modifier.fillMaxSize().padding(start = LyricsLook.BIG_PAD.dp, top = top.dp, end = LyricsLook.BIG_PAD.dp).testTag(TAG_LINES),
                anchor = (box(win).h * LyricsLook.BIG_ANCHOR - top).dp, style = style, header = line(true), footer = line(false), resting = rests,
                onShare = if (com.oneuibook.siren.next.browse.SHARE_PICTURES) { { page, i -> shareLine(app, t, words, page, i) } } else null)
            val menus = LocalMenus.current
            val here = { startLyricsHere(app, t, raw, s.playback.positionAt(SystemClock.elapsedRealtime())) }
            Chips(Modifier.fillMaxWidth().padding(end = (HEAD - Layout.CHIP_END).dp).height((HEAD + Layout.CHIP_H + Layout.CHIP_FOOT).dp), words.hasPron, s.singOn,
                startsElsewhere(words, t, off, marked), here, motion, app, queue = false) {
                menus?.pop(aaEntries(c, app, t?.id, words, here, size) { }, heading = c.getString(R.string.set_lyrics), anchor = menus.anchor(TAG + "chip_Aa"))
            }
        }
    }

    /** Until the first cover is there. */
    private const val GROUND = 0xFF1C1C1E
}
