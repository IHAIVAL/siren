package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.oneuibook.siren.next.browse.Type
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.currentStateAsState
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.DeskSide
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.keysHome
import com.oneuibook.siren.next.browse.keysTo
import com.oneuibook.siren.next.ci.ciMark
import com.oneuibook.siren.next.look.Softs
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.look.glassSource
import com.oneuibook.siren.next.ci.Ci
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.ShownTrack
import com.oneuibook.siren.next.layout.BarSpot
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Ghost
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LyricsIn
import com.oneuibook.siren.next.layout.LyricsLook
import com.oneuibook.siren.next.layout.PlayerLayout
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.state.TrackId

/** What the player needs from around it: the pages beside it, the output picker, Aa. */
interface PlayerHost {
    fun output()
    fun lyricsMenu() {}
}

/**
 * The player (N6): every element placed by [Layout.compute] from the window and [motion]'s progress values, the pages
 * ([pages]) under it. Moving any value moves everything with it; nothing here animates a position by itself.
 *
 * Its …Part functions keep it under the size Android still compiles (3.15.0, the build's checkFastMethodSizes). They are
 * functions inside it, each called once right where it stands: what they read recomposes the whole screen, as if written in
 * place. Their bodies are not indented for them.
 */
@Composable
fun PlayerScreen(
    app: SirenApp,
    win: WindowSpec,
    motion: PlayerMotion,
    host: PlayerHost,
    actions: PlateauActions,
    /** The bottom bar is folded (scrolled down): the music bar the player grows out of is the small one between the buttons. */
    barFolded: () -> Boolean = { false },
    /** The window's own row the player grows out of; it is then never beside the pages but over them, the whole window (the PC's layout 3). */
    row: BarSpot? = null,
    /**
     * The pages stay made while the player stands open over all of the window, seen and touched by nobody, as a page under
     * another one does (docs/ALBUM_STUTTER_PLAN.md S6): thrown away there, the whole page was made again in the first frames
     * of every way down. They have to know it themselves ([com.oneuibook.siren.next.Pages]' `under`), and rest.
     */
    keepPages: Boolean = false,
    /** The browse pages in their box; the second value: how wide they are beside the open player, dp (0: no split here). */
    pages: @Composable (Modifier, PagesRoom) -> Unit,
) {
    val lives = rememberLives()
    androidx.compose.runtime.CompositionLocalProvider(LocalLives provides lives) {
        PlayerScreen(lives, app, win, motion, actions, barFolded, row, keepPages, pages)
    }
}

/** The player itself; what it works out from its movements is [lives]'. */
@Composable
private fun PlayerScreen(lives: Lives, app: SirenApp, win: WindowSpec, motion: PlayerMotion, actions: PlateauActions,
    barFolded: () -> Boolean, row: BarSpot?, keepPages: Boolean, pages: @Composable (Modifier, PagesRoom) -> Unit) {
    val s by app.store.state.collectAsState()
    // (read where the player is composed of the playing song alone: the next songs' covers and lyrics come in one by one, at
    // any moment, a movement's among them, and each made the whole player anew)
    val ready by app.art.ready.collectAsState()
    val found by app.lyrics.lyrics.collectAsState()
    val readyHere by live { s.track?.let { ready[it.id] } }
    val foundHere by live { s.track?.let { found[it.id] } }
    var shown by remember { mutableStateOf(ShownTrack.Shown(null, null)) }
    var since by remember { mutableLongStateOf(0L) }
    var lastId by remember { mutableStateOf<TrackId?>(null) }
    val now = android.os.SystemClock.elapsedRealtime()
    // (the song before this one, where this one came after it in the queue: what a pull to the right brings back. Old
    // Player.neighbor(−1) read the playing list; Next knows the songs ahead only.)
    // (b68 item 5 J3, user "캔버스 전환 프레임 튀는거 여전함": the songs gone through, up to [BACK_KEEP]: a song reached by
    // going forward puts the one before on the list, going back takes it off, so a second ⏮ still knows its song; it
    // knew one song only and the second back-skip came in as a dim square)
    val back = remember { BackList() }
    var before by remember { mutableStateOf<com.oneuibook.siren.next.state.Track?>(null) }
    var lastTrack by remember { mutableStateOf<com.oneuibook.siren.next.state.Track?>(null) }
    var lastNext by remember { mutableStateOf<TrackId?>(null) }
    if (s.track?.id != lastId) {
        before = back.step(s.track, lastTrack, lastNext)
        lastId = s.track?.id; since = now
    }
    lastTrack = s.track
    if (s.upNext.firstOrNull()?.id != s.track?.id) lastNext = s.upNext.firstOrNull()?.id
    // (a cover that does not come: the song is shown without it once the wait is over, whether anything else composes then or not)
    var waited by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(s.track?.id) { kotlinx.coroutines.delay(ShownTrack.WAIT_MS); if (shown.track?.id != s.track?.id) waited++ }
    waited
    shown = ShownTrack.pick(s.track, shown, s.track?.let { t -> readyHere?.let { mapOf(t.id to it) } }.orEmpty(), since, now)
    val kind = WindowKind.of(win)
    val alone = row != null
    /** The player has a place beside the pages. */
    val splits = kind.split && !alone
    // (3.6.1, user 12-20 "폴드 메인에선 3:4가, 커버에선 9:16이 더 잘받는데": a phone and the 폴드 울트라's cover screen show a
    // tall photo's narrow crop, every other window its main one, MyMotionStore.narrow)
    val narrowScreen = kind == WindowKind.PHONE || kind == WindowKind.PHONE_SIDE
    androidx.compose.runtime.SideEffect { app.myMotion.narrow = narrowScreen }
    motion.hz = androidx.compose.ui.platform.LocalView.current.display?.refreshRate?.takeIf { it >= 30f } ?: 60f
    // the tablet split's share the user dragged to, kept per window width (§3.5)
    val prefs = remember { app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE) }
    val shareKey = "split_share_${win.w.toInt()}"
    // (12-27: which lines the pane rests on is a matter of whether a panel is beside or over the player, SplitShare.snaps: one
    // is open or opening, or not gone yet)
    fun panelThere() = motion.openPanels > 0 || motion.lyrics.value > 0.001f || motion.sheet.value > 0.001f
    // (they are the window's: its height and its bars say how wide the player's own place is)
    val linesNow = SplitShare.lines(kind, win)
    // (a share left where it does not rest, by an earlier version or by a panel open as the app went, is put right as it is read)
    var picked by remember(shareKey, linesNow) {
        val kept = prefs.getFloat(shareKey, -1f).takeIf { it > 0f }
        val rest = kept?.let { SplitShare.rest(kind, win, it, androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { panelThere() }) }
        if (rest != null && rest != kept) prefs.edit().putFloat(shareKey, rest).apply()
        mutableStateOf(rest)
    }
    // (docs/STUTTER_ROUND3_PLAN.md U1, on the tablet: a panel widens the pane from one line to another, and the handle
    // takes it anywhere. Where the screen is composed the share of the moment is not read either, but [shareStood])
    // (12-27: while a panel has widened the pane the share is the panel's progress and nothing else, [PaneWiden])
    val widen = remember(shareKey, motion) { PaneWiden(motion) }
    fun shareNow() = widen.share() ?: SplitShare.resolve(kind, win, picked)
    // (the glide to a line: [to] that line; [from]: the one the player rested on alone, for the way back, where a panel that was
    // open already widens the pane)
    val shareGlide = remember(shareKey) { object { var job: kotlinx.coroutines.Job? = null; var to by mutableStateOf<Float?>(null); var from: Float? = null } }
    // (old: out of the full window the split comes back at the ratio it had before the handle was dragged there. The
    // drag to the full window goes through the largest share on its way, and that was what Next remembered and came
    // back to, pages 23 : player 77 on the tablet: Ally QA 12-06. The ratio from before the drag is put back once the
    // window is full, where it shows nothing.)
    val shareBack = remember(shareKey) { object { var on = false; var held = false; var value: Float? = null } }
    androidx.compose.runtime.LaunchedEffect(shareKey) {
        androidx.compose.runtime.snapshotFlow { motion.expand.value }.collect { e ->
            if (e >= 1f && shareBack.on) {
                shareBack.on = false; shareGlide.to = null
                val v = shareBack.value?.let { SplitShare.rest(kind, win, it, panelThere()) }
                picked = v
                prefs.edit().apply { if (v == null) remove(shareKey) else putFloat(shareKey, v) }.apply()
            } else if (e <= 0f && !shareBack.held && shareBack.on) {
                shareBack.on = false
                // (flicked to the full window and called back on the way: it settles from where it was let go)
                if (shareGlide.job?.isActive != true) shareGlide.to = null
            }
        }
    }
    // (b68 item 27: the tablet's handle settles on a line when let go, gliding there. The pane's form is where the
    // handle is, [Layout.compute]: nothing here holds one or sets it, 12-25)
    val shareScope = androidx.compose.runtime.rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    // (a tablet split with no lines, whose handle rests anywhere: its form stays while a finger has the handle, and goes over
    // to the one for where it was let go; null at rest)
    var wideHeld by remember(shareKey) { mutableStateOf<Float?>(null) }
    // (the share the pane stands at, and on its way the one it stood at last: turns once a way)
    var shareStood by remember(shareKey) { androidx.compose.runtime.mutableFloatStateOf(androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { shareNow() }) }
    androidx.compose.runtime.LaunchedEffect(shareKey, linesNow) {
        androidx.compose.runtime.snapshotFlow { shareNow().takeIf { if (linesNow.isNotEmpty()) it in linesNow else !dragging && wideHeld == null } }.collect { if (it != null) shareStood = it }
    }
    fun glide(from: Float, to: Float, each: (Float) -> Unit, done: () -> Unit) {
        shareGlide.job?.cancel()
        shareGlide.job = shareScope.launch {
            androidx.compose.animation.core.Animatable(from).animateTo(to, androidx.compose.animation.core.tween(SHARE_GLIDE_MS, easing = PlayerMotion.EASE)) { each(value) }
            done()
        }
    }
    fun glideShare(to: Float) {
        shareGlide.to = to
        glide(shareNow(), to, { picked = it }) { shareGlide.to = null; picked = to; prefs.edit().putFloat(shareKey, to).apply() }
    }
    fun keepShare(at: Float) { picked = at; prefs.edit().putFloat(shareKey, at).apply() }
    /** Where the pane stands, or is on its way to. */
    fun shareNext() = widen.next() ?: shareGlide.to ?: shareNow()
    fun aloneAt(share: Float) = SplitShare.snaps(kind, win, panel = false).any { kotlin.math.abs(it - share) < 0.02f }
    /** To 2/3, for a panel that is there already, from where the player rests alone. */
    fun widenNow() {
        shareGlide.from = SplitShare.rest(kind, win, shareNext(), panel = false)
        if (motion.open.value > 0f) return glideShare(linesNow.last())
        // (the player is down, and grows to that)
        shareGlide.job?.cancel(); shareGlide.to = null
        keepShare(linesNow.last())
    }
    /**
     * [a], the lyrics or the sheet, is about to open with the player in its own place, and the pane goes with it to 2/3
     * ([PaneWiden]; b68 item 27, user "탭 플레이어가 1/3인데 가사 누르면 자동으로 2/3 연장되면서 가사 나오게"). Any of them does, 12-27, with
     * "열 때 전체화면으로" off too: beside the player each has as much room as it. But where the user has put the handle back there
     * with one open, it is over the player, and the queue or the song info in its place or over it comes there as well.
     */
    fun opens(a: androidx.compose.animation.core.Animatable<Float, *>) {
        val at = shareNext()
        val over = motion.lyrics.value > 0.001f || motion.open.value > 0f && a.value >= 0.999f
        if (dragging || a !== motion.lyrics && !motion.growForPanel && widen.way == null && over && kotlin.math.abs(at - linesNow[0]) < 0.02f) return
        if (a.value >= 0.999f) return widenNow()
        val from = shareNow()
        shareGlide.job?.cancel(); shareGlide.to = null; shareGlide.from = null
        widen.take(a, from, linesNow.last(), home = SplitShare.rest(kind, win, at, panel = false))
    }
    fun holdForm(on: Boolean) {
        if (kind != WindowKind.TABLET_SPLIT || linesNow.isNotEmpty()) return
        val now = SplitShare.wide(kind, win, shareNow())
        val from = wideHeld ?: now
        if (on) wideHeld = from else if (from == now) wideHeld = null else glide(from, now, { wideHeld = it }) { wideHeld = null }
    }
    @Composable fun SharePart() {
    // (user 12-23 "1대2아닌데": beside the pages the share rests on a line whatever brought it there. A handle let go a
    // little way into the full window goes back to the split through no snap of its own: it stood at the largest share.
    // 12-27: and on those of what is open (SplitShare.snaps), one rule for all of it. A panel opened widens the pane to 2/3;
    // the last one closed, once it is gone, the player alone goes back to its own place)
    androidx.compose.runtime.LaunchedEffect(shareKey, linesNow) {
        if (linesNow.isEmpty()) return@LaunchedEffect
        fun due(): Float? {
            val at = shareNext(); val panel = panelThere(); val whole = motion.expand.value >= 1f
            // (over the pages it shows nowhere: a player left alone there is put right for its way back, else on that way)
            if (dragging || widen.way != null || motion.expand.targetValue > 0f && (panel || !whole || shareBack.on)) return null
            if (SplitShare.snaps(kind, win, panel).any { kotlin.math.abs(it - at) < 1e-4f }) return null
            return shareGlide.from?.takeIf { !panel } ?: SplitShare.rest(kind, win, at, panel)
        }
        androidx.compose.runtime.snapshotFlow { due() }.collect { to ->
            if (to == null) return@collect
            if (panelThere() && to == linesNow.last()) return@collect widenNow()
            shareGlide.from = null
            if (motion.expand.targetValue <= 0f) return@collect glideShare(to)
            shareGlide.job?.cancel(); shareGlide.to = null
            picked = to; prefs.edit().putFloat(shareKey, to).apply()
        }
    }
    // (a panel open at 2/3, whatever brought it there, has widened the pane: shut, it takes it along. Remembered where it ends)
    androidx.compose.runtime.LaunchedEffect(shareKey, linesNow) {
        if (linesNow.isEmpty()) return@LaunchedEffect
        val two = linesNow.last()
        fun stands() = if (widen.way != null) widen.arrived else !dragging && !shareBack.on && shareGlide.to == null && shareNow() == two && panelThere()
        androidx.compose.runtime.snapshotFlow { if (widen.left) 0 else if (stands()) 1 else null }.collect { end ->
            if (end == 1) {
                val home = widen.home ?: shareGlide.from ?: SplitShare.rest(kind, win, two, panel = false)
                shareGlide.from = null
                widen.stands(two, home); keepShare(two)
            } else if (end == 0) { val at = shareNow(); widen.drop(); keepShare(at) }
        }
    }
    // (a panel open already as the player comes beside the pages in its own place, out of the whole window or with the device
    // turned: at 2/3 there too. Under the whole window it is as wide as that from the start, so that way back is one movement)
    androidx.compose.runtime.LaunchedEffect(shareKey, linesNow) {
        if (linesNow.isEmpty()) return@LaunchedEffect
        // (null: a finger has the sheet, and says nothing until it lets go. One pulled down a little goes back to where it was, over the player)
        var was = false
        androidx.compose.runtime.snapshotFlow { (motion.open.targetValue > 0.5f && motion.expand.targetValue < 0.5f && (motion.lyrics.targetValue > 0.5f || motion.sheet.targetValue > 0.5f)).takeIf { !motion.has(motion.sheet) } }.collect { beside ->
            if (beside == null || beside == was) return@collect
            was = beside
            if (!beside || dragging || widen.way != null || kotlin.math.abs(shareNext() - linesNow[0]) >= 0.02f) return@collect
            if (motion.expand.value < 1f) return@collect widenNow()
            shareGlide.job?.cancel(); shareGlide.to = null; shareGlide.from = linesNow[0]
            keepShare(linesNow.last())
        }
    }
    motion.lines = remember(shareKey, linesNow) {
        if (linesNow.isEmpty()) null else PlayerMotion.Lines(atFirst = { if (widen.way != null) !widen.opens else aloneAt(shareNext()) }, toSecond = { opens(it) }, goes = { widen.goes(it) })
    }
    androidx.compose.runtime.LaunchedEffect(motion, shareKey) { motion.forgetGrown() }
    }
    SharePart()
    // (the song's own video in the cover's place, docs/VIDEO_PLAN.md: where it plays here, and never while saving power)
    val power = androidx.compose.ui.platform.LocalContext.current.let { c -> remember { c.getSystemService(android.os.PowerManager::class.java) } }
    val videoWide = remember(win) { Layout.wideStage(win) }
    // (a cover that is the middle of a wider picture stands whole on the unfolded screen, Layout.wholeCovers: the full cover alone,
    // not a record or a frame, and not where a clip has the song's place)
    var clipped by remember { mutableStateOf(emptySet<TrackId>()) }
    val wholeCovers = remember(win) { Layout.wholeCovers(win) } && com.oneuibook.siren.next.settings.Looks.coverLook == CoverLook.FULL
    val video = rememberVideoLook(app.videos, shown.track, kind, videoWide, playable = power?.isPowerSaveMode != true && !s.output.remote,
        art = shown.art, covers = if (wholeCovers) ({ it.id !in clipped }) else null)
    val videoAt = video.at
    // (docs/CIDER_MOTION_PLAN.md 6, stage 1, 3: the screen is composed from the player standing open. How far it is out of the
    // music bar is read where that is placed and drawn, [way], so opening and closing compose nothing but at [steps])
    val progress by live(remember(motion) { { motion.standing } })
    val spot = row ?: Dock.spot(win, barFolded())
    fun layoutAt(p: com.oneuibook.siren.next.state.Progress, share: Float, wide: Float?, at: com.oneuibook.siren.next.layout.VideoPlace.At? = videoAt, widened: SplitShare.Widened? = null) = Layout.compute(win, p, share, spot = spot, wide = wide, stripShow = com.oneuibook.siren.next.settings.Looks.strip,
                face = com.oneuibook.siren.next.settings.Looks.plateauFace, volume = com.oneuibook.siren.next.settings.Looks.volumeBar, alone = alone, video = at, widened = widened)
    // (docs/STUTTER_ROUND3_PLAN.md U1: how far the lyrics, the queue and the full window are is read in it, so where the screen
    // is composed nothing of [lay] may be read but through a [live] that turns once or twice on a way: a place or a strength
    // read there makes the whole player anew on every frame)
    val layLive = live(remember(motion, win, spot, alone, videoAt) { { layoutAt(progress, shareNow(), wideHeld, widened = widen.way) } })
    val lay by layLive
    androidx.compose.runtime.SideEffect { com.oneuibook.siren.next.browse.Composed.player++ }
    val way = live(remember(motion, layLive, win, spot, alone) { { Layout.opening(layLive.value, win, motion.open.value.coerceIn(0f, 1f), spot, alone) } })
    val steps = remember(way) { OpenSteps(way, { motion.open.value }, win, lives) { motion.ahead } }
    val onWay = remember(steps, motion) { { steps.moves || motion.pictured } }
    // (자가 진단: the player as it is drawn now, read when a run asks)
    val wayNow by androidx.compose.runtime.rememberUpdatedState(way)
    val winShown by androidx.compose.runtime.rememberUpdatedState(win)
    androidx.compose.runtime.DisposableEffect(motion) {
        val f = { com.oneuibook.siren.next.selftest.SelfTest.playerText(winShown, wayNow.value, motion.progress) }
        com.oneuibook.siren.next.selftest.SelfTest.playerNow = f
        onDispose { if (com.oneuibook.siren.next.selftest.SelfTest.playerNow === f) com.oneuibook.siren.next.selftest.SelfTest.playerNow = null }
    }
    // (no sheet's way in the layout: the queue and the song info are panes beside the cover, one at a time, old `wide`)
    // (nor while it is shut over a row of its own: what is open then has one place beside the pages)
    val shut = alone && steps.shut
    val noTravel by live { lay.sheetTravel <= 1f }
    Own { motion.onePane = noTravel || shut }
    // (the self test's own run keeps the split it is measuring: its steps are not a finger's wish to see more)
    motion.growForPanel = splits && com.oneuibook.siren.next.settings.Looks.panelExpand && !com.oneuibook.siren.next.selftest.SelfTest.running
    // (old tabletFull: the tablet on its side with the player on the whole window; there a second pane opens beside the
    // first. Leaving it, or the first pane closing by itself, takes the second along: old dropPane2Now / setPanel(0))
    val wholeWindow by live { motion.expand.value >= 0.999f }
    // (what turns as a movement starts, here and below, is read in a scope of its own, [Own]: the start does not compose the
    // player. The parts below have theirs where they are called, a function inside this one has none by itself)
    // (12-27: the second one comes and goes with the whole window, so the panes are there on that way too)
    Own {
        val panes by live { (WindowKind.whole(win) == WindowKind.TABLET_WIDE || kind == WindowKind.TABLET_SPLIT && motion.expand.value > 0f) && steps.near }
        motion.panes = panes
        val firstOpen by live { motion.lyrics.targetValue > 0.5f || motion.sheet.targetValue > 0.5f }
        androidx.compose.runtime.LaunchedEffect(panes, firstOpen) { if (!panes || !firstOpen) motion.dropSecond() }
    }
    val raw = (foundHere as? LyricsFor.Found)?.lyrics?.takeIf { shown.track?.id == s.track?.id }
    // (old Lyrics.forDisplay: another version's synced lyrics timed for this recording, under a note, LyricsBorrow)
    val marked = app.lyricOffsets.startOf(s.track?.id)
    val borrowNote = androidx.compose.ui.res.stringResource(R.string.lyr_other_version_timed)
    val words = remember(raw, marked, s.track?.durationMs, s.bpm) {
        com.oneuibook.siren.next.lyrics.LyricsBorrow.forTrack(raw, s.track?.title, s.track?.durationMs ?: 0L, marked, borrowNote, s.bpm ?: 0f)
    }
    // (b83 item 13: the lyrics of the song shown, while there are no lines: still looked for, or none found; else null)
    val waiting: LyricsFor? = if (words != null) null
        else s.track?.takeIf { shown.track?.id == it.id }?.let { foundHere }?.takeIf { it == LyricsFor.Looking || it == LyricsFor.None }
    // (b83 item 6: where the preview's line starts being drawn, px from its box's top; the album side ends over it)
    val previewTop = remember { androidx.compose.runtime.mutableFloatStateOf(Float.NaN) }
    val pos = { s.playback.positionAt(android.os.SystemClock.elapsedRealtime()) }
    // (b67 C2: the lyrics read the app's one lyric clock, which eases to each report instead of jumping; the bar keeps [pos])
    val lyricNow = { app.lyricClock.at(s.playback, s.track?.id, android.os.SystemClock.elapsedRealtime()) }
    val label = com.oneuibook.siren.next.outputLabel(app)
    val d = LocalDensity.current

    // (a menu or sheet open over the player closes first: diff item 21, old GlassMenu.dismissAny before the panels)
    val menus = LocalMenus.current

    // (the queue's list as it is now, and the one made ahead of the sheet's opening)
    val queueNow = queueList(app, s)
    val queueAhead = remember { QueueAhead() }
    val sheetThere by live { lay.queueAlpha > 0f }
    Own {
        val queueShown = sheetThere && !motion.info && !shut
        androidx.compose.runtime.LaunchedEffect(queueNow, queueShown) {
            // (standing open, or shut; on its way it stays as it is: let go as the player began to close, its rows went in that frame)
            androidx.compose.runtime.snapshotFlow { motion.open.value.let { if (it >= 1f) true else if (it <= 0f) false else null } }.collectLatest { open ->
                if (open != null || queueShown) queueAhead.make(queueNow, queueShown, open == true, { mainLater(it) }) {
                    androidx.compose.runtime.snapshotFlow { motion.sheet.value >= 1f }.first { it }
                }
            }
        }
    }

    // the lyrics page's controls (docs/LYRICS_CONTROLS_PLAN.md B1-B6, user 12-07 "영상처럼 띄웠다가 가사만"): the small
    // plateau and the buttons' row show when the lyrics open and at every touch, and leave 5 s after the last finger
    // lifts; paused, a menu or sheet open, TalkBack on, no lyrics: they stay. Only one column hides them (the layout).
    val controlsClock = remember(motion) { ControlsClock() }
    var controlsTick by remember(motion) { androidx.compose.runtime.mutableIntStateOf(0) }
    val clockNow = { android.os.SystemClock.uptimeMillis() }
    val lyricsOpen by live { motion.lyrics.targetValue > 0.5f && motion.open.targetValue > 0.5f }
    // (docs/VIDEO_PLAN.md 4.1: a video over the whole window has the same small plateau by the same clock)
    val videoOpen by live { video.big && motion.open.targetValue > 0.5f && motion.lyrics.targetValue <= 0.5f && motion.sheet.targetValue <= 0.5f && (!splits || motion.expand.targetValue > 0.5f) }
    // (as last composed, for the effects and the fingers that go on while the player's own values are made anew)
    var videoOpenNow by remember { mutableStateOf(false) }
    var floatingNow by remember { mutableStateOf(false) }
    val touchExplore = rememberTouchExploration()
    val controlsHeld by live { !s.playback.playing || menus?.open == true || motion.sheet.targetValue > 0f || touchExplore || words == null && !videoOpen }
    // (opened, and again after a turn, a fold or the split's expand: shown, the 5 s from then, B6)
    Own {
        val floating = lyricsOpen || videoOpen
        videoOpenNow = videoOpen; floatingNow = floating
        val whole by live { motion.expand.targetValue > 0.5f }
        androidx.compose.runtime.LaunchedEffect(motion, lyricsOpen, videoOpen, win.w, win.h, whole) {
            if (floating) { controlsClock.opened(clockNow()); motion.controls.snapTo(1f) }
            controlsTick++
        }
    }
    // (2.5.0 round LB1, user 12-09: the lyrics' buttons stay at the foot when the controls go, and a touch on them, or a
    // menu they open, does not bring the plateau back; chipsQuiet: the last touch was on them while the controls were gone)
    var chipsQuiet by remember(motion) { mutableStateOf(false) }
    @Composable fun ControlsPart() {
    androidx.compose.runtime.LaunchedEffect(motion, controlsHeld) { controlsClock.hold(controlsHeld, clockNow(), show = !chipsQuiet); controlsTick++ }
    androidx.compose.runtime.LaunchedEffect(motion, controlsTick) {
        if (!floatingNow) { if (motion.lyrics.value <= 0f) motion.runControls(1f); return@LaunchedEffect }
        while (true) {
            if (!controlsClock.shown(clockNow())) { motion.runControls(0f, videoOpenNow); break }
            motion.runControls(1f, videoOpenNow)
            val at = controlsClock.hideAt(clockNow()) ?: break
            mainLater(maxOf(1L, at - clockNow()))
        }
    }
    // (B2: back to shown whenever the lyrics are shut; while they close the plateau comes back with them, h = l × (1 − c))
    androidx.compose.runtime.LaunchedEffect(motion) {
        androidx.compose.runtime.snapshotFlow { motion.lyrics.value <= 0f }.collect { if (it) motion.controls.snapTo(1f) }
    }
    }
    Own { ControlsPart() }
    // (B3: every touch on the open lyrics page, seen first. Ally QA b65, 3/3: a tap with the controls gone brought them
    // back AND seeked to the line under the finger; now such a tap only brings them back: its lift is taken here, before
    // the lines see it. A drag still scrolls the lines, and with the controls shown a tap on a line seeks as before.)
    val controlsWatch = Modifier.pointerInput(motion) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val hidden0 = floatingNow && motion.controls.value < 0.5f
            // (LB1: on the buttons' row the touch is theirs alone; with the controls gone they stay gone)
            val lw = wayNow.value
            val x = down.position.x / density / maxOf(0.01f, lw.scale) + lw.content.l
            val y = down.position.y / density / maxOf(0.01f, lw.scale) + lw.content.t
            val onChips = lw.chipsAlpha > 0.01f && x >= lw.chips.l && x <= lw.chips.r && y >= lw.chips.t && y <= lw.chips.b
            chipsQuiet = onChips && hidden0
            val on = floatingNow && !onChips
            val hidden = on && motion.controls.value < 0.5f
            var moved = false
            if (on) { controlsClock.touchDown(clockNow()); controlsTick++ }
            do {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (hidden) {
                    if (e.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) moved = true
                    if (!moved) e.changes.forEach { if (!it.pressed && it.previousPressed) it.consume() }
                }
            } while (e.changes.any { it.pressed })
            if (on) { controlsClock.touchUp(clockNow()); controlsTick++ }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // (beside them there is nothing to wait for)
        if (keepPages && !splits) androidx.compose.runtime.LaunchedEffect(motion) { motion.keepPages() }
        Own {
            // (where they are goes with the full window's way: read as they are laid out)
            val there by live { steps.pages != null }
            if (there || keepPages && !com.oneuibook.siren.next.look.Without.PAGE_UNDER.now) {
                // (the pages' width once the player stands beside them: on its way open they move what would jump then, b42)
                fun widthAt(share: Float) = Layout.compute(win, com.oneuibook.siren.next.state.Progress(open = 1f), share).pages?.w ?: 0f
                val edge = { (steps.pages ?: win.box).r }
                val step = rememberPagesStep(widen.takeIf { linesNow.isNotEmpty() }, motion, d.density, edge) { widthAt(it) }
                val pagesBeside by live { if (splits) step?.width ?: widthAt(shareNow()) else 0f }
                val place = remember(steps, win, step) { Modifier.placed { step?.width?.let { LBox(0f, 0f, it, win.h) } ?: steps.pages ?: win.box } }
                // (told on in a scope of its own, with what else is composed for the frame: the page's place and its form are of one time)
                val besideW = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                Own { if (!motion.pagesWait.on) besideW.floatValue = pagesBeside }
                Box(Modifier.keysTo { motion.open.targetValue <= 0.5f || splits && motion.expand.targetValue <= 0.5f }.underWhole(there, motion.pagesWait) { motion.pagesKept }.asStepped(step, edge)) {
                    val at = motion.pagesWait.held(place to remember(besideW, steps, win, step) { PagesRoom({ besideW.floatValue }, { step?.width ?: (steps.pages ?: win.box).w }) })
                    pages(at.first, at.second)
                }
            }
        }
        // (3.8.1: how light the player is behind the status bar and ⋮, and the split view's veil for the light pane)
        val topLight = remember { TopLight() }
        var veilPages by remember { mutableStateOf(false) }
        Own {
            val there by live { steps.pages != null }
            if (there) BarVeil({ (steps.pages ?: win.box).let { LBox(it.l, 0f, it.r, win.insets.top + StatusInk.SPLIT_VEIL_BELOW) } }, StatusInk.SPLIT_VEIL_PAGES, veilPages)
        }

        // the player's pane: everything in it is clipped to it, the mirror included
        // the song info comes up by a swipe where the player is one column (the split's pane beside the pages too: old
        // fullBleed side, b30 "곡 정보 안나온다고", diff item 34); elsewhere the strip brings it
        val oneCol = WindowKind.oneColumn(win)
        val swipeUp = { oneCol || (kind.split && motion.expand.value <= 0.001f) }
        // (the app's theme, Settings > theme over the system's: old Ui.dark. The stage's background is made for it; Ally QA
        // 12-06, light theme: Next drew the dark one, browner and darker under the strip than old)
        val themeDark = com.oneuibook.siren.next.browse.LocalLook.current.dark
        // (how far a sheet that a finger pulls up over the tablet's player alone goes: its own layout there has none)
        val sheetOver = com.oneuibook.siren.next.settings.Looks.let { k -> remember(win, linesNow, alone, k.strip, k.plateauFace, k.volumeBar) {
            if (linesNow.isEmpty() || alone) null else layoutAt(com.oneuibook.siren.next.state.Progress(open = 1f, sheet = 1f), linesNow[0], null).sheetTravel } }
        val overNow by androidx.compose.runtime.rememberUpdatedState(sheetOver)
        val drag = remember { VelocityTracker() }
        val layRef = androidx.compose.runtime.rememberUpdatedState(layLive)
        val layNow by remember { object : androidx.compose.runtime.State<PlayerLayout> { override val value get() = layRef.value.value } }
        // (the list on the queue / info sheet, pulled down at its top, takes the sheet down)
        val pull = remember(motion, d) { PanelPull(motion, { layNow.sheetTravel * d.density }, PanelPull.SLACK_DP * d.density) }
        androidx.compose.runtime.DisposableEffect(pull, kind) { onDispose { pull.settle() } }
        // a vertical drag anywhere on the player, the plateau and the strip included (old NowPlaying.onInterceptTouchEvent:
        // the player sees every drag its buttons leave; b30, user "곡 정보 안나온다고" swiped up from the plateau): down
        // closes it, the split's pane too (old closeDragAllowed, b30 "축소 안되고"; not the full window of a split);
        // up raises the song info; with the sheet up, down lowers it. A list or the seek bar that takes the drag keeps it.
        // (b42, user "지금 재생중은 스크롤하면 애니메이션과 같이 그거만 열리게": a swipe up that began on the "재생 중"
        // strip raises the queue and nothing else; one that began on the plateau or the cover, the song info. Where the
        // finger came down, in this box's own px: the drag itself is first told of the finger a touch slop further up.)
        val downAt = remember { floatArrayOf(0f, 0f) }
        val playerDrag = Modifier.playerTouch(motion, downAt, beside = splits).pointerInput(kind) {
            var target: androidx.compose.animation.core.Animatable<Float, *>? = null
            var onStrip = false
            var onCard = false
            var sign = 1f
            // (the finger's own travel: this box moves with the player under it, so its local positions hardly
            // change and gave no speed; a flick down did not close the player, b25 behaviour check P2)
            var travel = 0f
            // (what a whole way of the dragged value is, px: the sheet's own travel, old sheetK = dy / travel, so the
            // finger keeps the sheet's head under it and half of that way up is enough to let go; the pane for the rest.
            // Ally QA 12-06: a swipe up of 45 % of the screen left the song info down)
            var span = 1f
            // (two columns: a swipe up of 72dp opens the song info beside the cover, old INFO_SWIPE_DP / showWideInfo)
            var infoDone = false
            // (a drag that is not let go, but taken: the system's home / recents swipe from the bottom edge over the
            // strip, or the window changing under the finger, which restarts this with a new kind. 와이드 폴드 self test
            // 12-20: the sheet rested at 0.10 and the plateau and strip sat 38dp too high. The value goes to its nearer
            // end, as a let-go without speed)
            fun settle() {
                val t = target ?: return
                target = null
                drag.resetTracking()
                motion.release(t, 0f)
            }
            try { detectVerticalDragGestures(
                onDragStart = {
                    target = null; travel = 0f; infoDone = false; span = size.height.toFloat(); drag.resetTracking()
                    val l = layNow
                    onStrip = l.queueFrom?.offset(-l.content.l, -l.content.t)?.let { b ->
                        downAt[0] / density in b.l..b.r && downAt[1] / density in b.t..b.b } == true
                    onCard = l.plateau.offset(-l.content.l, -l.content.t).let { b ->
                        downAt[0] / density in b.l..b.r && downAt[1] / density in b.t..b.b }
                },
                onDragCancel = { settle() },
                onDragEnd = {
                    val t = target ?: return@detectVerticalDragGestures
                    target = null
                    val vPx = drag.calculateVelocity().y
                    drag.resetTracking()
                    if (t === motion.open) {
                        // (old: let go past 16 % of the way, or flung down faster than 1400 px/s on a ~2.6 density screen)
                        val close = 1f - motion.at(motion.open) > CLOSE_SHARE || vPx > CLOSE_FLING_DP * density
                        motion.run(motion.open, if (close) 0f else 1f, vPx / span * sign)
                    } else motion.release(t, vPx / span * sign)
                },
            ) { ch, dy ->
                travel += dy
                drag.addPosition(ch.uptimeMillis, androidx.compose.ui.geometry.Offset(0f, travel))
                // (once a swipe opened the song info or the queue by itself, the rest of that drag is not taken up as
                // the sheet's own drag: it caught the sheet a little way up and a slow let-go sent it back down)
                if (target == null && !infoDone) {
                    val p = motion.progress
                    val sheetSpan = (layNow.sheetTravel.takeIf { it > 1f } ?: overNow.takeIf { p.sheet <= 0f && p.lyrics <= 0f && swipeUp() })?.let { it * density } ?: size.height.toFloat()
                    target = when {
                        // (two columns: the queue beside the cover is no sheet to pull up further; a swipe up there is the song info's)
                        p.sheet > 0f && (swipeUp() || dy > 0) -> motion.sheet.also { sign = -1f; span = sheetSpan }
                        // (swiped up out of the plateau or the strip: the song info under it, old U1 4.6 / user 12-03 21:38)
                        // (b42: out of the strip, the queue)
                        dy < 0 && p.lyrics == 0f && swipeUp() -> motion.sheet.also { sign = -1f; span = sheetSpan; motion.info = !onStrip }
                        dy > 0 && p.lyrics == 0f && (!splits || p.expand <= 0.001f) -> motion.open.also { sign = -1f }
                        else -> null
                    }
                }
                val t = target
                if (t == null) {
                    // (user 12-12, 폴드 울트라 split with the lyrics open: "스와이프 제스처(곡정보, 재생중) 안먹음": with the
                    // lyrics open on one column too, a swipe up of 72dp that began on the plateau opens the song info, on
                    // the strip the queue; a swipe on the lyrics themselves stays theirs)
                    val overLyrics = motion.progress.lyrics >= 0.999f && motion.progress.sheet <= 0.001f && (onStrip || onCard)
                    if (!infoDone && (!swipeUp() || overLyrics) && motion.open.value >= 0.95f && travel < -INFO_SWIPE_DP * density) {
                        infoDone = true
                        if (onStrip) motion.queueBySwipe() else motion.openInfo()
                    }
                    return@detectVerticalDragGestures
                }
                motion.drag(t, sign * dy / span)
            } } finally { settle() }
        }
        // the cover's own gestures (old U1 4.4 / 4.5; diff items 35-38): a sideways swipe changes the song, a long press
        // turns it over to the album, a tap beside the lyrics (two columns) opens or closes them
        val gScope = androidx.compose.runtime.rememberCoroutineScope()
        val moves = remember { CoverMoves(gScope) }
        // (Back, in a function of its own: 26.1229.5's PlayerScreen was 71 code units over what the phone compiles, CheckMethodSizes)
        PlayerBack(app, motion, moves, alone, splits, menus)
        val sNow by androidx.compose.runtime.rememberUpdatedState(s)
        val shownId = shown.track?.id
        val shownNow by androidx.compose.runtime.rememberUpdatedState(shownId)
        // Spotify Canvas (docs/CANVAS_PLAN.md 4): the shown song's clip in its cover's place, played while the player is
        // open, the app in front and the phone not saving power (P3, P4); off in Settings: none
        val canvasClips by app.canvas.ready.collectAsState()
        // (2.5.2 M5, user's card 12-08 "Canvas 먼저, 없으면 애플": Apple Music's moving cover where a song has no Canvas)
        val motionClips by app.motion.ready.collectAsState()
        // (b83 item 4: with Settings > 디버그 "Canvas 대신 움직이는 커버 우선" on, the moving cover wins where both are kept)
        val motionFirst = com.oneuibook.siren.next.settings.Looks.motionFirst
        // (2.9.5, user 12-14 "영상 끄면 그것도 꺼지는거야": the Canvas setting rules the Canvas clips, the moving covers'
        // own switch the moving covers. 3.7.2, docs/CANVAS_ROUND_PLAN.md 5, user card 12-22 01:39 KST "⋮ 한 줄은 Canvas만":
        // the ⋮ "Canvas 잠시 끄기" stills the Canvas clips only; a moving cover goes on playing, in the Canvas's place too)
        val canvasOn = com.oneuibook.siren.next.settings.CanvasLook.clipsOn()
        val motionOn = com.oneuibook.siren.next.settings.Looks.appleMotion
        // (3.2.0 C2, user card 12-19 19:21 KST "내 영상 먼저": the user's own moving cover before both, a song's own then its
        // album's (MyMotionStore.clipFor); the settings' switches are not theirs. 3.7.2: the ⋮ "Canvas 잠시 끄기" no longer
        // stills it, it is a moving cover)
        val myClips by app.myMotion.ready.collectAsState()
        val (canvasShown, motionShown, myShown) = com.oneuibook.siren.next.settings.CanvasLook.lists(canvasClips, motionClips, myClips, motionOn)
        // (3.3.0 E4: a song a photo of the user's stands for plays no Canvas or Apple clip over it)
        val myPhotos by app.myMotion.hides.collectAsState()
        val clips = remember(canvasShown, motionShown, motionFirst, myShown, myPhotos) {
            com.oneuibook.siren.next.art.ClipOrder.shown(canvasShown, motionShown, myShown, motionFirst, phoneSide = false, hide = myPhotos)
        }
        val coverPicked by app.canvas.covers.collectAsState()
        val clippedNow = if (power?.isPowerSaveMode == true) emptySet() else clips.keys - coverPicked
        androidx.compose.runtime.SideEffect { clipped = clippedNow }
        val clipShow = rememberClipShow(app.clips)
        // (b68 X1: the clip's picture taken at the long press, what leaves for the album side; null: the cover does)
        var flipFace by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
        val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
        val lifeState = life.lifecycle.currentStateAsState().value
        val ctxP = androidx.compose.ui.platform.LocalContext.current
        // (a video stops at once with the app off the screen, not at the next frame drawn: there may be none)
        androidx.compose.runtime.DisposableEffect(life, clipShow) {
            val ob = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) clipShow.left() }
            life.lifecycle.addObserver(ob)
            onDispose { life.lifecycle.removeObserver(ob) }
        }
        // (b65 user "폰 가로만!!": no Canvas on a phone or cover screen on its side; the 폴드 울트라 and the tablet on theirs
        // keep it. 2.9.1, user 12-14 "커버 가로화면에서는 애니메이션 커버 작동 안하네" and "ㅇㅇ" to "움직이는 커버만 가로에서도":
        // the moving cover plays there, on the cover. Was: no clip at all on its side)
        // (3.2.0 C2: a square one of the user's plays there too, on the cover; a tall one is a Canvas's place: not there)
        val clipsHere = if (kind == WindowKind.PHONE_SIDE) remember(motionShown, myShown, myPhotos) {
            com.oneuibook.siren.next.art.ClipOrder.shown(canvasShown, motionShown, myShown, motionFirst, phoneSide = true, hide = myPhotos)
        } else clips
        // (the 영상 button pressed where another clip stands for the song, or will: the one fades into the other, each in its
        // own place, no cover between; with the cover there the picture grows out of it and goes back into it, [VideoLook])
        val videoSeen = remember { object { var id: TrackId? = null; var on = false; var at: com.oneuibook.siren.next.layout.VideoPlace.At? = null } }
        val videoCross = shownId != null && shownId == videoSeen.id && video.wanted != videoSeen.on && steps.near &&
            clipsHere[shownId] != null && shownId !in coverPicked
        if (videoCross) video.jump()
        val shownVideo = video.clip
        val shownClip = shownVideo ?: shownId?.let { clipsHere[it] }
        // (asked only where there is a clip, or was: the opening composes nothing for a song without one)
        val clipOpen = (clipsHere.isNotEmpty() || shownVideo != null || clipShow.clip != null) && steps.begun && power?.isPowerSaveMode != true
        val front = lifeState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        // (a video's picture is not fetched where it does not show: the one-column lyrics page has the small cover)
        val poured by live { lay.pour >= 1f }
        val clipActive = clipOpen && front && (shownVideo == null || !poured)
        val clipCovered = if (shownVideo != null) !video.wanted else shownId != null && shownId in coverPicked
        val playingNow = s.playback.playing
        // (b67 N2/N3: the stills of the shown song's clip and its neighbours', read while the player is open)
        // (12-08: also off while the ⋮ "Canvas 잠시 끄기" stands; 3.7.2: the Canvas clips only)
        val clipsOn = canvasOn || motionOn || myShown.isNotEmpty()
        // (b68 J4: the song a slide brings in keeps its still while the slide stands, and the stills stay read while the
        // player is shut, so it opens again on the clip's first picture, not on the cover)
        val clipOf = { t: com.oneuibook.siren.next.state.Track -> if (video.wants(t)) app.videos.clip(t) else if (clipsOn) clipsHere[t.id] else null }
        // (a video the button is off for has its picture ready, so it stands on the cover the moment it is pressed)
        val offered = shown.track?.takeIf { shownVideo == null && app.videos.has(it) }?.let { app.videos.clip(it) }
        val nearSongs = (listOfNotNull(shown.track, before, moves.incoming) + s.upNext.take(2)).distinctBy { it.id }
        // (and what stands there again with the button off: the song's own Canvas or moving cover)
        val behind = shownVideo?.takeIf { clipsOn }?.let { clipsHere[it.id] }
        val nearClips = nearSongs.mapNotNull(clipOf) + listOfNotNull(shownVideo, offered, behind)
        // (b68 J4: the song before is made ready as the next ones are: its art, its mirror and its clip)
        androidx.compose.runtime.LaunchedEffect(before?.id) {
            before?.let { b -> app.art.want(b); app.canvas.keepBack(b.id); app.motion.keepBack(b.id) } ?: app.canvas.keepBack(null)
            app.myMotion.keepBack(before)
        }
        // (a video's still is its cover's own picture: there once that is)
        val nearStills by live { nearSongs.count { app.videos.has(it) && it.id in ready } }
        androidx.compose.runtime.LaunchedEffect(nearClips.map { it.file }, nearStills) { clipShow.prime(nearClips.distinctBy { it.file }) }
        // (b68 J1: the song came by a slide, its face already in its place: see ClipShow.set)
        val slidIn = moves.holdFor != null && shownId != moves.holdFor
        // (b68 D1–D7, user's card "저절로 넘어갈 때만": a change without a slide dissolves the leaving stage into the new
        // one; the pair is taken here, on the frame the song changes, and kept to the end)
        var dissolve by remember { mutableStateOf<Dissolve?>(null) }
        var seenShown by remember { mutableStateOf(ShownTrack.Shown(null, null)) }
        val record = remember { Turntable() }
        val animationsOn = remember { runCatching { android.provider.Settings.Global.getFloat(ctxP.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f }
        // (2.8.0 ArtChange: the song before the shown one, as it stood when that one came: a change to it goes back)
        var seenBefore by remember { mutableStateOf<TrackId?>(null) }
        // (2.8.0: the last ⏭ ⏮ press that did not slide, the cause of the next change; ArtChange.Press)
        val artPress = remember { ArtChange.Press() }
        @Composable fun ArtPart() {
        if (shownId != seenShown.track?.id) {
            val prev = seenShown
            // (as it is at this moment)
            val near = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { steps.near }
            val go = Dissolve.wanted(slidIn, prev.track != null && shownId != null, prev.art != null, shown.art != null, near, animationsOn)
            // (2.8.0 plan §3: the buttons' setting for a press, the auto setting for every other change; one rule for low spec)
            val pressDir = artPress.take(android.os.SystemClock.elapsedRealtime())
            val picked = ArtChange.pick(com.oneuibook.siren.next.settings.Looks.artChangeAuto, com.oneuibook.siren.next.settings.Looks.artChangeButton,
                byButton = pressDir != null, canSlide = slidIn)
            // (12-13 "랜덤모드": random takes one style of its pool, another than last time's)
            val style = ArtChange.resolve(picked, com.oneuibook.siren.next.settings.Looks.artChangePool, ArtChange.lastRandom)
            if (picked == ArtChange.Style.RANDOM && go) ArtChange.lastRandom = style
            val run = ArtChange.effective(style, android.os.Build.VERSION.SDK_INT, power?.isPowerSaveMode == true)
            val masked = run.style == ArtChange.Style.BLOTCH
            val dir = pressDir ?: if (shownId != null && shownId == seenBefore) -1 else 1
            val oldClip = clipShow.clip?.takeIf { clipShow.k > 0.5f }
            dissolve = if (go && run.style != ArtChange.Style.NONE)
                Dissolve(prev.art, oldClip?.let { clipShow.snapshot() }, oldClip, kotlin.random.Random.nextFloat() * 97f, masked, run.style, dir, run.ms, videoSeen.at, record.still()) else null
            ArtChange.runningMs = dissolve?.ms ?: 0
            com.oneuibook.siren.next.ui.ClipTrace.path(shownId?.local, when {
                slidIn -> "slide"
                go && run.style == ArtChange.Style.NONE -> "plain (none chosen)"
                go -> when (run.style) { ArtChange.Style.BLOTCH -> "dissolve"; ArtChange.Style.FADE -> if (style == ArtChange.Style.FADE) "fade" else "cross-fade"; else -> run.style.key } +
                    (if (pressDir != null) " (button)" else "")
                prev.track == null -> "plain (first song)"
                !near -> "plain (player shut)"
                !animationsOn -> "plain (animations off)"
                else -> "plain (no art)"
            })
            seenShown = shown
            seenBefore = before?.id
        } else if (shown.art !== seenShown.art) seenShown = shown
        if (videoCross && animationsOn && shown.art != null) {
            val oldClip = clipShow.clip?.takeIf { clipShow.k > 0.5f }
            dissolve = Dissolve(shown.art, oldClip?.let { clipShow.snapshot() }, oldClip, 0f, false, ArtChange.Style.FADE, 1, ClipShow.SWITCH_MS, videoSeen.at, record.still())
        }
        videoSeen.id = shownId; videoSeen.on = video.wanted; videoSeen.at = videoAt
        androidx.compose.runtime.LaunchedEffect(dissolve) {
            val dv = dissolve ?: return@LaunchedEffect
            // (2.0.1 D8: each dissolve has its own progress, 0 from the frame it is made; the one shared value stood at 1
            // from the last dissolve for a frame and showed the new stage whole)
            // (2.8.0: the length is the style's, ArtChange)
            dv.run()
            // (2.0.1 D11: what the dissolve did, for the self test)
            com.oneuibook.siren.next.ui.ClipTrace.dissolved(dv.line())
            if (dissolve === dv) { dissolve = null; ArtChange.runningMs = 0 }
        }
        }
        ArtPart()
        // (how large the video stands once the player is open and nothing is on its way: what is fetched for)
        @Composable fun VideoPart() {
            if (shownVideo == null) return
            val open = motion.expand.targetValue; val beside = motion.lyrics.targetValue
            val box = remember(win, shareStood, open, beside, video.big, shownVideo.shape, row) {
                Layout.compute(win, com.oneuibook.siren.next.state.Progress(open = 1f, expand = open, lyrics = beside), shareStood, alone = alone,
                    video = com.oneuibook.siren.next.layout.VideoPlace.At(1f, if (video.big) 1f else 0f, shownVideo.shape)).picture
            }
            androidx.compose.runtime.SideEffect { shownVideo.boxW = (box.w * win.density).toInt(); shownVideo.boxH = (box.h * win.density).toInt() }
        }
        Own { VideoPart() }
        val leavingMask = remember { LeavingMask() }
        androidx.compose.runtime.SideEffect {
            // (b65 G4: behind another app only, the clip waits paused, so it is there at once on the way back)
            // (b68 X2: paused while the album side shows, so it goes on from the picture that turned)
            // (b68 D6: under a dissolve the leaving clip is its picture in the dissolve, so nothing of it is held here)
            clipShow.set(shownClip, clipActive, playingNow && moves.flipTo <= 0f && !FlipFrame.turning(moves.flip.value), clipCovered, away = clipOpen && !front, slid = slidIn || dissolve != null)
        }
        // (b68 J2: the frame a slid-in song lands on, before the clip has changed (that is after the frame): what came in
        // is drawn, its clip's first picture or its cover, never the old clip for that frame)
        val clipPending = slidIn && clipShow.clip?.file != shownClip?.file
        val pendingStill = if (clipPending && clipActive && !clipCovered) clipShow.still(shownClip) else null
        if (clipPending) com.oneuibook.siren.next.ui.ClipTrace.drewOnChange(if (pendingStill != null) "still" else "cover")
        // (b65 G2: a turn of the cover takes the clip away, and back, over the clip's one switch time)
        // (b68 item 19, user "canvas 꾹 눌러서 앨범으로 전환될때 미러가 떴다 돌아가는거야": X2 the held press no longer takes
        // it away, the clip rises with the cover; X1 the clip's picture at the long press is what goes, and X3 the
        // clip is back the moment that picture has turned back in, paused there while the album side showed; X4 with no
        // picture, the old way: to the cover and its mirror, then the turn)
        // (2.0.1 b69 item 1 R1–R5: with the picture turning, nothing is taken away by an effect a frame late; the frame
        // works it out from the turn itself, FlipFrame)
        val clipAwayK = remember { androidx.compose.animation.core.Animatable(0f) }
        val faceTurn = flipFace != null
        val clipAwayNow = !faceTurn && (FlipFrame.turning(moves.flip.value) || moves.flipTo > 0f)
        androidx.compose.runtime.LaunchedEffect(clipAwayNow, faceTurn) {
            if (faceTurn) clipAwayK.snapTo(0f)
            else clipAwayK.animateTo(if (clipAwayNow) 1f else 0f, androidx.compose.animation.core.tween(ClipShow.SWITCH_MS, easing = PlayerMotion.EASE))
        }
        val turnDone = !FlipFrame.turning(moves.flip.value) && moves.flipTo <= 0f
        androidx.compose.runtime.LaunchedEffect(turnDone) { if (turnDone) flipFace = null }
        // (3.7.2, docs/CANVAS_ROUND_PLAN.md 3, card 12-22 01:38 KST "플레이어 화면만": an Apple moving cover shown in the cover's
        // place stands on its own art, made from its first picture: cover, mirror, background and the plateau's ground; the
        // album's art everywhere else. The user's own square ones are the song's art already (TrackArtStore.artOf))
        val motionArts by app.motionArt.ready.collectAsState()
        val ownArt = shownId?.let { id -> motionArts[id]?.takeIf { shownClip != null && shownClip.onCover && shownClip.file == motionClips[id]?.file } }
        // (docs/CIDER_MOTION_PLAN.md §7 step 3: the lyrics' blurred ground is made while nothing asks for it yet, for the
        // songs whose art is ready and at both ends of the split's way; a movement finds it there, look/Poured)
        val looks = com.oneuibook.siren.next.settings.Looks
        // (on the tablet's lines the page with that ground is the one over the player in its own place, wherever the pane rests)
        val restShare = linesNow.firstOrNull() ?: shareStood
        val shareMoves by live { if (linesNow.isNotEmpty()) shareNow() !in linesNow else shareNow() != shareStood || wideHeld != null }
        Own { androidx.compose.runtime.LaunchedEffect(ready, ownArt, win, restShare, alone, looks.strip, looks.plateauFace, looks.volumeBar) {
            val shownArt = shownId?.let { ready[it] }
            val covers = (listOfNotNull(ownArt) + ready.values).map { it.cover }
            // (docs/FULL_SPEC_PLAN.md 3.3: what the turned cover lies on, and below the ground that stands until the background is there)
            for (a in listOfNotNull(ownArt) + ready.values) for (b in listOfNotNull(a.cover, a.wide)) Softs.ahead(b, Softs.BED, Softs.SPILL, next = a !== ownArt && a !== shownArt)
            for (e in if (splits) listOf(0f, 1f) else listOf(0f)) {
                val at = Layout.compute(win, com.oneuibook.siren.next.state.Progress(open = 1f, expand = e, lyrics = 1f), restShare,
                    stripShow = looks.strip, face = looks.plateauFace, volume = looks.volumeBar, alone = alone)
                val p = at.content; val c = at.pourAt
                for (a in covers) Softs.ahead(a, Softs.ground(p.w * d.density, p.h * d.density, d.density), next = a !== ownArt?.cover && a !== shownArt?.cover)
                if (at.pour < 0.5f) continue
                for (a in covers) com.oneuibook.siren.next.look.Poured.ahead(a, android.graphics.RectF(p.l, p.t, p.r, p.b), android.graphics.RectF(c.l, c.t, c.r, c.b),
                    next = a !== ownArt?.cover && a !== shownArt?.cover)
            }
        } }
        // (docs/STUTTER_ROUND3_PLAN.md §9: the places the pane rests in beside the pages and over them. On the way from one to
        // the next the background is those two's, look/Stage.rests; the one not stood in is made while nothing moves)
        // (without lines the pane rests anywhere: between two such places it has a background for each shape, as before)
        val restShares by live { if (!splits || linesNow.isEmpty() && shareMoves && motion.expand.value <= 0f) emptyList() else linesNow.ifEmpty { listOf(shareNow()) } }
        // (as this was composed: the ground is drawn once more with these places after the handle has set out, and by then there are none)
        val shares = restShares
        val places = if (shares.isEmpty()) IntRange.EMPTY else 0..shares.size
        fun restAt(i: Int, p: com.oneuibook.siren.next.state.Progress) = layoutAt(p.copy(expand = if (i < shares.size) 0f else 1f), shares[minOf(i, shares.size - 1)], null)
        // (as the panels are: the same all along the handle's way, so worked out once for it)
        val panels by live { progress.copy(expand = 0f) }
        val restSides = live(remember(motion, win, shares, spot, alone, videoAt) { { places.map { i -> restAt(i, panels).let { l -> val c = if (l.shape != 1f) l.picture else l.cover; c.l - l.content.l to l.content.r - c.r } } } })
        val rests = remember(restSides, looks.strip, looks.plateauFace, looks.volumeBar) {
            PaneRests(places.map { restAt(it, com.oneuibook.siren.next.state.Progress(open = 1f)).content }) { restSides.value[it] }
        }
        val shownReady by live { shownId?.let { ready[it] } }
        androidx.compose.runtime.LaunchedEffect(shownReady, ownArt, rests, themeDark, d.density) {
            com.oneuibook.siren.next.look.Moving.rest()
            for (a in listOfNotNull(shownReady, ownArt)) for (r in rests.boxes)
                com.oneuibook.siren.next.look.MusicBackgroundEffect.request(null, a.cover, Math.round(r.w * d.density), Math.round(r.h * d.density), d.density, themeDark, {})
        }
        val pourMoves by live { shareMoves || motion.expand.value > 0f && motion.expand.value < 1f }
        // (3.7.2, docs/CANVAS_ROUND_PLAN.md 4: the album side's ground and the clip's picture are made while the long
        // press counts (the cover rising), not on the turn's first frame; that frame took 30–50 ms the first time and the
        // turn, timed, jumped a quarter of the way. The picture that turns is still read at the long press itself)
        // (the clip's picture has its own: both are drawn while one turns into the other, and each keeps one picture)
        val halves = remember { com.oneuibook.siren.next.look.Halves() }
        val clipHalves = remember { com.oneuibook.siren.next.look.Halves() }
        // (the album side's small cover, in the player's dp: where the picture shrinks to)
        var thumbAt by remember { mutableStateOf<LBox?>(null) }
        val paneAt = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
        val pressing = moves.lift.targetValue > 0.5f && moves.flipTo <= 0f
        androidx.compose.runtime.LaunchedEffect(pressing) {
            if (!pressing) return@LaunchedEffect
            for (a in listOfNotNull(shown.art, ownArt)) for (b in listOfNotNull(a.cover, a.wide)) Softs.ahead(b, Softs.BED, Softs.SPILL)
            shown.art?.let { a -> a.wide?.takeIf { lay.shape != 1f }?.let { halves.warm(it, (Flight.THUMB * d.density * a.shape).toInt()) } ?: halves.warm(a.cover, (Flight.THUMB * d.density).toInt()) }
            if (clipShow.clip != null && clipShow.k > 0.5f && !clipCovered) clipShow.snapshot()
        }
        // (b67, user "빼지 뭐": a tap on the clip does nothing; the small plateau of b65 G5 is gone. The cover and the clip
        // are chosen in ⋮ only)
        val clipTap by androidx.compose.runtime.rememberUpdatedState(clipShow.clip != null && shownId != null && !clipCovered)
        val stageBackdrop = dev.chrisbanes.haze.rememberHazeState()
        // (the window's width now: a turn keeps the kind on the unfolded 폴드 울트라, so the gesture's own copy would be stale)
        val winW by androidx.compose.runtime.rememberUpdatedState(win.w)
        androidx.compose.runtime.LaunchedEffect(shownId) { moves.shown(shownId); moves.flipBackNow(); com.oneuibook.siren.next.playback.SkipTrace.shown(shownId) }
        // (b83 item 6b, user 12-12: the queue opened over the album side showed it through the sheet, and the lyrics' preview
        // over its header. The queue, the song info or the lyrics coming turn the cover back at once; the side is not drawn
        // and takes no touch while they are there)
        val awayFromCover by live { motion.sheet.targetValue > 0f || motion.lyrics.targetValue > 0f }
        Own { androidx.compose.runtime.LaunchedEffect(awayFromCover) { if (awayFromCover) moves.flipBackNow() } }
        androidx.compose.runtime.LaunchedEffect(s.track?.id) { com.oneuibook.siren.next.playback.SkipTrace.state(s.track?.id) }
        val pageable = { motion.open.value >= 0.95f && motion.progress.lyrics <= 0.001f && motion.progress.sheet <= 0.001f && swipeUp() &&
            moves.flip.value <= 0.001f && moves.flipTo <= 0f }
        // (user 12-23: a swipe on the cover changes the song in the tablet's 1:1:1 as on the one-column player, its card having
        // had no ⏮ ⏭ until 12-28; the cover and its mirror slide inside their own column)
        val columnPaged = { motion.panes && motion.second != null && motion.pane2.value >= 0.999f && moves.flip.value <= 0.001f && moves.flipTo <= 0f }
        fun pageW(l: PlayerLayout) = if (columnPaged()) l.stage?.w ?: l.content.w else l.content.w
        val has = { d: Int -> !app.upNext.noNeighbor(d, sNow) }
        val beforeNow by androidx.compose.runtime.rememberUpdatedState(before)
        // (the song a pull brings in, asked for its art if it has none yet: its cover's picture is read at once)
        val neighbor = { d: Int -> (if (d > 0) sNow.upNext.firstOrNull() else beforeNow)?.also { app.art.want(it) } }
        // (b42, user "버튼으로 다음곡 하면 넘어가지 않고 탁탁 바뀜": old skipByButton. On the one-column player with nothing
        // open ⏭ and ⏮ slide the cover out and the next one in, 200 ms, then ask for the song; elsewhere, where ⏮ only
        // starts the song again (past 3 s), and where the song that way is not known, they act at once)
        val skipNow by androidx.compose.runtime.rememberUpdatedState<(Int) -> Unit> { d ->
            // (b65 G11 / skip latency K3: every press traced for the self-test, the song expected and the one that came)
            val expected = if (d > 0) sNow.upNext.firstOrNull()?.id else beforeNow?.id
            val art = expected?.let { ready[it] }
            val press = com.oneuibook.siren.next.playback.SkipTrace.press(d, sNow.track?.id, expected,
                when { art == null -> "none"; art.whole -> "whole"; art.sheet != null -> "quick mirror"; else -> "cover only" }, false)
            val go = { x: Int -> com.oneuibook.siren.next.playback.SkipTrace.asked(); if (x > 0) actions.next() else actions.previous() }
            val restarts = d < 0 && sNow.playback.positionAt(android.os.SystemClock.elapsedRealtime()) > 3000
            // (2.8.0 ArtChange: with the buttons on another style than the slide, no slide: the song is asked for at once
            // and the change takes that style wherever the player is)
            val slideChosen = com.oneuibook.siren.next.settings.Looks.artChangeButton == ArtChange.Style.SLIDE
            val slide = slideChosen && !restarts && pageable() && has(d) && neighbor(d) != null &&
                moves.byButton(d, layNow.content.w, neighbor, go, shownNow)
            press.slide = slide
            if (!slide) {
                if (!restarts) artPress.pressed(d, android.os.SystemClock.elapsedRealtime())
                go(d)
            }
        }
        val hapticView = androidx.compose.ui.platform.LocalView.current
        val slideActions = remember(actions) {
            object : PlateauActions by actions {
                override fun next() = skipNow(1)
                override fun previous() = skipNow(-1)
                // (§1, the strip off: the queue button left of ＋)
                override fun queue() = motion.openQueue()
            }
        }
        // the cover's region: from the top down to the live lyric line (old pager / flipRect)
        // (where a press or a tap goes to the album side and back: the whole top down to just above the live lyric line, and
        // all of the cover; old flipRect = max(nowLineTapTop − 4dp, cover's foot), nowLineTapTop 48dp over the line's foot)
        fun region(l: PlayerLayout) = maxOf(if (l.preview.h > 1f) l.preview.b - 52f else 0f, l.cover.b)
        // (b83 item 6: the album side's songs end BACK_CLEAR over the preview's drawn line: where it starts as it last
        // reported, else one line over the box's foot)
        fun albumEnd(l: PlayerLayout): Float {
            if (l.preview.h <= 1f || words == null || l.previewPill) return region(l)
            val t = previewTop.floatValue
            val top = if (t.isNaN()) l.preview.b - 22f * 1.3f else l.preview.t + t / d.density
            return minOf(region(l), top - BACK_CLEAR)
        }
        val coverMoves = Modifier.pointerInput(kind) {
            val vt = VelocityTracker()
            var on = false
            var travel = 0f
            try { detectHorizontalDragGestures(
                onDragStart = { o ->
                    val l = layNow
                    val wx = o.x / density + l.content.l
                    // (not from the system back-gesture zones at the window's edges, 24dp; old inBackZone)
                    val wy = o.y / density + l.content.t
                    on = (if (columnPaged()) l.stage?.let { wx < it.r } == true && wy < l.plateau.t else pageable() && wy < region(l)) &&
                        wx > BACK_ZONE && wx < winW - BACK_ZONE
                    if (on) { moves.grab(); travel = 0f; vt.resetTracking(); moves.press(false) }
                },
                onDragEnd = {
                    if (on) moves.release(vt.calculateVelocity().x / density, pageW(layNow), has,
                        { d -> Haptics.play(hapticView, Haptics.Kind.SKIP); if (d > 0) actions.next() else actions.previousSong() }, shownNow)
                    on = false
                },
                onDragCancel = { if (on) moves.cancel(); on = false },
            ) { ch, dx ->
                if (!on) return@detectHorizontalDragGestures
                travel += dx / density
                vt.addPosition(ch.uptimeMillis, androidx.compose.ui.geometry.Offset(travel, 0f))
                moves.drag(travel, pageW(layNow), has, neighbor)
                ch.consume()
            } } finally { moves.cancel() }
        }.pointerInput(kind) {
            fun inRegion(o: androidx.compose.ui.geometry.Offset): Boolean {
                val l = layNow
                val y = o.y / density + l.content.t
                return y < region(l) && y < l.plateau.t
            }
            fun onCover(o: androidx.compose.ui.geometry.Offset): Boolean {
                val l = layNow
                val x = o.x / density + l.content.l; val y = o.y / density + l.content.t
                val b = l.picture
                return x >= b.l && x <= b.r && y >= b.t && y <= b.b
            }
            // (two columns: a tap on the cover opens the lyrics beside it, and closes what is open there; old wide
            // setPanel(panel == 0 ? lyricsOrQueue() : 0))
            fun sideCoverTap(o: androidx.compose.ui.geometry.Offset): Boolean {
                // (over the whole window a tap on the picture only brings the controls, controlsWatch)
                if (swipeUp() || motion.open.value < 0.95f || videoOpenNow || !onCover(o)) return false
                if (motion.progress.sheet > 0.5f) motion.run(motion.sheet, 0f) else motion.toggleLyrics()
                return true
            }
            detectTapGestures(
                onPress = { o ->
                    // (held, the cover rises a little as the long press counts; a quick tap does not lift it)
                    if (pageable() && inRegion(o)) { moves.press(true); tryAwaitRelease(); moves.press(false) }
                },
                onLongPress = { o ->
                    // (two columns have no long press: the old cover there only knows taps, so a finger held on it and
                    // let go still opens the lyrics. Ally QA 12-06: the long hold did nothing in Next)
                    if (pageable() && inRegion(o)) {
                        // (b68 X1: the clip showing whole, its picture now is the face that turns)
                        flipFace = if (moves.flipTo <= 0f && clipShow.clip != null && clipShow.k > 0.5f && !clipCovered) clipShow.snapshot() else null
                        com.oneuibook.siren.next.ui.ClipTrace.flip(if (flipFace != null) "clip picture" else if (clipShow.clip != null) "cover (no picture)" else "cover")
                        moves.toggleFlip()
                    } else if (!pageable()) sideCoverTap(o)
                },
                onTap = { o ->
                    when {
                        // (turned over: a tap on what is left of the front turns it back; the back's own rows take theirs)
                        moves.flipTo > 0f && inRegion(o) -> moves.toggleFlip()
                        clipTap && pageable() && inRegion(o) -> {}
                        else -> sideCoverTap(o)
                    }
                },
            )
        }
        // (the self test's control set and the emulator script's reset between its sections, one set: 2.0.0 b68 S1)
        val drive = remember(motion) { PlayerDrive(motion) }
        drive.albumEnd = { wayNow.value.let { albumEnd(it) to (it.preview.t + previewTop.floatValue / d.density) } }
        drive.split = splits
        drive.pane = { wayNow.value.pane }
        drive.clipNow = { clipShow.clip?.let { c -> "clip ${c.w}x${c.h}, shown ${"%.2f".format(java.util.Locale.US, clipShow.k)}" + (if (clipCovered) ", cover chosen" else "") } }
        androidx.compose.runtime.DisposableEffect(drive) {
            com.oneuibook.siren.next.selftest.SelfTest.drive = drive
            onDispose { if (com.oneuibook.siren.next.selftest.SelfTest.drive === drive) com.oneuibook.siren.next.selftest.SelfTest.drive = null }
        }
        Ci.reset = { o -> drive.reset(o) }
        Ci.state = { "kind=${kind.name} open=${motion.open.value} expand=${motion.expand.value} lyrics=${motion.lyrics.value} sheet=${motion.sheet.value} info=${motion.info} pane2=${motion.second?.name ?: "-"} win=${win.w}x${win.h}dp density=${win.density} nav=${win.insets.bottom} gest=${win.insets.gesture} top=${win.insets.top}" }
        @Composable fun PanePart() {
        // (opening and closing: the pane is the part that shows, grown out of the music bar; its content is laid out
        // once, for the pane at rest, and only drawn smaller: nothing in it is measured again on the way, b32 item 2)
        Box(Modifier.keysTo { motion.open.targetValue > 0.5f }.keysHome().placed { way.value.pane }.ciMark("pane").graphicsLayer {
            val g = way.value
            // (3.15.0: shut, for the frames of PlayerMotion.ahead in its place)
            if (motion.ahead && motion.open.value <= 0f) { translationY = -(win.h + Layout.RISE_GAP).dp.toPx(); alpha = PlayerMotion.AHEAD_ALPHA } else alpha = g.paneAlpha
            // (drawn on each of them, open too: a value nothing shows of, for a layer that is not turned)
            if (motion.ahead) cameraDistance = androidx.compose.ui.graphics.DefaultCameraDistance + 0.01f * (motion.beat % 2)
        }.graphicsLayer {
            val g = way.value
            clip = true
            shape = if (maxOf(g.paneR, g.paneRL) > 0.5f) RoundedCornerShape(g.paneRL.dp, g.paneR.dp, g.paneR.dp, g.paneRL.dp) else androidx.compose.ui.graphics.RectangleShape
        }.pointerInput(motion) {
            // (nobody sees it there: a second tap on the music bar is not for what the player has in its place)
            awaitPointerEventScope { while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).let { e -> if (motion.ahead && motion.open.value <= 0f) e.changes.forEach { it.consume() } } }
        }.background(Color.Black)) {
          val o by live { lay.content }
          Box(Modifier.sized { o }
              .graphicsLayer { val k = way.value.scale; scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f) }
              .then(controlsWatch).then(playerDrag).then(coverMoves)) {
            @Composable fun Modifier.at(box: () -> LBox): Modifier = this.goes { box().offset(-o.l, -o.t) }
            // the album background under everything, the whole pane: the two-column player's right half (lyrics, queue)
            // and the outer part of a pane wider than the mirror reaches (old drawImmersiveBack over the whole player)
            // (the cover and its mirror inside the stage: the left half on two columns, b30 "5대5")
            val st by live { lay.stage?.offset(-o.l, -o.t) }
            val fk = moves.flip.value
            val flipBox by live { LBox(o.l, o.t, o.r, region(lay)) }
            // (the song asked for is the one shown: the stage is in its place from this frame, see CoverMoves.landed)
            val landed = moves.landed(shownId)
            val sw = if (landed) moves.landedAt else moves.swipe.value
            // (standing, and on its way from the music bar's picture)
            val cv by live { lay.cover.offset(-o.l, -o.t) }
            val cvNow = { way.value.let { it.cover.offset(-it.content.l, -it.content.t) } }
            // (the clip leaves where the cover changes or goes: the phone's lyrics page, a turn, a song's slide; under the
            // queue / info sheet it stays, docs/CIDER_MOTION_PLAN.md 4; there the cover's own transition shows as it is, one implementation each, 4.1)
            // (b65 G2: a turn and a held press take the clip away over the one switch time, never at once; on a pull it
            // slides with the stage as the cover does)
            val clipAway = if (flipFace != null) 0f else clipAwayK.value
            val clipHide by live { (1f - lay.pour).coerceIn(0f, 1f) * FlipFrame.clipK(fk, flipFace != null, clipAway) }
            // (the clip this composition lays: one put on after it is not on the stage before the next, and the cover stays till then)
            val clipHere = clipShow.face
            val clipK by live { if (clipHere == null || clipPending) 0f else clipShow.k * clipHide }
            // (the cover gives way to the clip, or on a landing frame to the incoming still, b68 J2)
            val faceK by live { if (pendingStill != null) clipHide else clipK }
            // (3.7.2: the moving cover's own art comes in with it, as one piece with the clip, CrossArt)
            val ownK by live { if (ownArt != null && (pendingStill != null || clipHere?.file == shownClip?.file)) faceK else 0f }
            // (2.0.1 R6: each frame of a long-press turn, for the self test; a layer of nothing, told anew as the clip's strength
            // changes: the player is not composed for it)
            Box(Modifier.graphicsLayer {
                com.oneuibook.siren.next.ui.ClipTrace.flipFrame(flipFace != null, FlipFrame.region(fk, flipFace != null, clipAway), clipK,
                    !FlipFrame.turning(fk) && moves.flipTo <= 0f, fk)
            })
            val paneBox by live { LBox(0f, 0f, o.w, o.h) }
            // (how far the phone's queue / info sheet is up; 0 where they open in a column. SheetLook: its shade stands in
            // for the veils behind the block as it comes)
            val sheetK by live { (progress.sheet * lay.raise).coerceIn(0f, 1f) }
            // (12-25: nobody sees the block of the shut player, [LocalUnseen])
            val unseen = remember(steps, motion) { { steps.shut && !motion.ahead } }
            Own { val hidden = poured; androidx.compose.runtime.SideEffect { clipShow.hide(hidden) } }
            val stageBox by live { st ?: LBox(0f, 0f, o.w, o.h) }
            // (b68 V1: the clip's own column, the stage without the cover's melt)
            val clipBox by live { lay.clipStage?.offset(-o.l, -o.t) ?: stageBox }
            // (b68 item 1 B2': on the main screens a clip with baked black bands shows its picture alone, fitted as its
            // picture; phones and the cover screen: CanvasFit.toTitleLine, 3.8.2; the 와이드 폴드 cover on its side: CanvasFit.fillsColumn)
            val cropBands = com.oneuibook.siren.next.layout.CanvasFit.cropsBands(kind)
            // (2.8.2, user 12-13 on b105 with a phone's screenshot "여기 앰비언트 캔버스 평균값 안들어감": the clip's glow, its
            // frames averaged into one still, is round the clip on every window. 2.5.0 round CA1 had left the
            // phone-shaped windows on the cover's mirror, so a clip stood on its cover's colours there)
            // (2.5.2 M4: an Apple moving cover is the cover itself moving: in its place and shape, the cover's mirror and
            // colours round it, no glow)
            val onCover = clipShow.face?.onCover == true
            val glowLive = !onCover
            // (the user's look, look/CoverLook: how much of it the cover stands in; a moving cover and a video have the cover's place as it always was)
            fun lookOf(over: Float = 0f): Float = com.oneuibook.siren.next.settings.Looks.coverLook.let { if (it == CoverLook.FULL) 0f else CoverLook.much(it, lay.mirror, motion.open.value, over, sheetK) }
            fun lookNow() = if (com.oneuibook.siren.next.settings.Looks.coverLook == CoverLook.FULL) 0f else lookOf(maxOf(if (onCover) faceK else 0f, videoAt?.on ?: 0f))
            Own { if (com.oneuibook.siren.next.settings.Looks.let { it.coverLook == CoverLook.LP && it.coverSpin }) {
                val seen by live { lookNow() * (1f - faceK) * lay.thumbK > 0.004f && !FlipFrame.turning(moves.flip.value) && moves.flipTo <= 0f }
                record.Turns(playingNow, seen && front && animationsOn && power?.isPowerSaveMode != true)
            } }
            // (2.0.3 K1: the clip stands where it rests; while the form changes, its places at either end mixed by the one
            // progress, each end's column and plateau laid out at rest (this frame's own layout where it is at rest); and so as the tablet's
            // handle goes from line to line, SplitShare.ends)
            val clipRests by live { com.oneuibook.siren.next.layout.ClipPlace.restsOf(progress, lay, splits,
                face = com.oneuibook.siren.next.settings.Looks.plateauFace, ends = { SplitShare.ends(kind, win, shareNow(), wideHeld) }, widened = widen.way) { q, at -> layoutAt(q, at.share, at.wide) } }
            // (2.0.1 b69 item 5 F1 / 2.0.3 G1, C3: the plateau in the clip's column sets its least width and a banded
            // picture's foot, CanvasFit.placed)
            // (2.5.0 V1/V2: the picture's place above the plateau, the user's setting for this kind of window)
            val clipPos = (if (cropBands) com.oneuibook.siren.next.settings.Looks.canvasPosMain else com.oneuibook.siren.next.settings.Looks.canvasPosCover) / 100f
            // (another layout than this frame's, a video's or none for a song on its way out or in, as it is now as well)
            fun nowOf(l: PlayerLayout) = if (l === lay) way.value else Layout.opening(l, win, motion.open.value.coerceIn(0f, 1f), spot, alone)
            fun coverOf(l: PlayerLayout) = l.cover.offset(-l.content.l, -l.content.t)
            // (what the cover's place is as wide as: a video's whole picture, a wide cover's; null: the cover alone)
            fun edgesOf(l: PlayerLayout) = if (l.shape != 1f) l.picture.offset(-l.content.l, -l.content.t) else null
            val miniAt by live { lay.mini.offset(-o.l, -o.t) }
            fun placeClip(c: com.oneuibook.siren.next.art.Clip, at: LBox = cv, l: PlayerLayout = lay) =
                if (c is com.oneuibook.siren.next.playback.VideoClip) VideoLook.placed(l, c)
                else if (c.onCover) com.oneuibook.siren.next.layout.CanvasFit.onCover(at)
                else com.oneuibook.siren.next.layout.ClipPlace.place(clipRests, c.w, c.h, c.cut?.top ?: 0, c.cut?.bottom ?: 0, cropBands, clipPos,
                    com.oneuibook.siren.next.layout.CanvasFit.splitZoom(kind), still = c.stillOnly, plateWide = com.oneuibook.siren.next.layout.CanvasFit.plateFloor(WindowKind.whole(win)),
                    toTitle = com.oneuibook.siren.next.layout.CanvasFit.toTitleLine(kind),
                    fillColumn = com.oneuibook.siren.next.layout.CanvasFit.fillsColumn(kind),
                    centreTall = com.oneuibook.siren.next.layout.CanvasFit.centresTall(kind)).let { if (sheetK > 0f) it.raised(sheetK, miniAt) else it }
            // (a moving cover's corners are the cover's)
            val coverRound by live { lay.coverRadius }
            fun placeNow(c: com.oneuibook.siren.next.art.Clip, l: PlayerLayout = lay) = if (c.onCover) nowOf(l).let { placeClip(c, coverOf(it), it) } else placeClip(c)
            // (2.0.1 b69 item 4, user "캔버스 켜지면 상단바 안보일때 있네": S1 the status bar's icons and ⋮ follow what is under
            // them: white over a shown clip and over the lyrics page; S2 a light veil at the top of a clip under the bar)
            val clipFit by live { clipShow.face?.let { placeClip(it) } }
            // (3.7.2, docs/CANVAS_ROUND_PLAN.md 1: with the plateau's face off, a dark veil behind the controls of a clip
            // that reaches under them, as strong as the clip shows. 3.7.3, 6-1, user 12-22 08:28 KST "캠버스 잘리는데 전환이 좀
            // 어색하고": over the clip's whole column down to its foot, not the clip's own box alone, so neither the clip's
            // foot nor its sides end in a step where the glow goes on unveiled. It goes wherever the clip's picture goes
            // (sliding in, landing, leaving, turning), so it never comes or goes in one frame)
            val veilPlateau by live { lay.plateau.offset(-o.l, -o.t) }
            val veiled by live { !com.oneuibook.siren.next.settings.Looks.plateauFace && com.oneuibook.siren.next.layout.CanvasFit.plateauIn(clipBox, veilPlateau) != null }
            @Composable fun Veil(c: com.oneuibook.siren.next.art.Clip, k: () -> Float) {
                if (!c.onCover && veiled) ClipVeil({ clipBox }, { veilPlateau.t }, { placeClip(c).pic.b }, { k() * (1f - sheetK) })
            }
            // (3.8.4: a picture whose fade begins in the bar counts, CanvasFit.Placed.top: 25dp down under a 24dp bar)
            val clipUnderBar by live { clipFit.let { f -> f != null && !onCover && clipK > 0.001f && f.pic.t + way.value.pane.t < maxOf(win.insets.top, f.top) } }
            val moreL by live { lay.more.offset(-o.l, -o.t) }
            val moreOverClip by live { clipFit != null && clipK >= 0.5f && moreL.cx in clipBox.l..clipBox.r && moreL.cy in clipBox.t..clipBox.b }
            // (2.0.1 b69 item 6, user "캔버스일땐 가사색블러로": on two columns a shown clip melts out at its own column's edge,
            // the band past it the lyrics pane's still colours; no clip glow past the column, no glow band at its right edge)
            val twoColClip by live { st != null && lay.clipStage != null && lay.stageMelt > 0.5f && !onCover }
            fun meltAt(k: Float) = CanvasSeam.meltRight(st?.r ?: o.w, lay.stageMelt, if (twoColClip) k else 0f)
            val stageMeltR by live { meltAt(clipK) }
            val clipEdgeStage by live { if (twoColClip) CanvasSeam.bandStage(stageBox, clipBox) else stageBox }
            // (3.8.1, user 12-22 with a 폴드 울트라 split view: black icons and a black ⋮ on a deep purple player. They followed
            // the app's theme wherever no clip and no lyrics were under them; now what is behind them is looked at,
            // [TopLight], again for each song and once a movement has settled. The album side's bed is always dark)
            val clipOn by live { clipHere?.takeIf { !onCover && clipK >= 0.5f } }
            // (the song shown is picked as this is composed: given to it, not read in it, [Lives])
            val songArt = shown.art
            val sceneArt by live { stageArt(songArt, ownArt, ownK) }
            val clipStill by live { clipOn?.let { f -> clipShow.still(f) ?: clipShow.held?.takeIf { clipShow.heldClip?.file == f.file } } }
            val clipGlow by live { if (clipOn != null) clipShow.glow else null }
            val statusTop by live { maxOf(0f, win.insets.top - o.t) }
            val scene by live { sceneArt?.let { a ->
                TopLight.Scene(a, paneBox, cv, lay.sheetTravel > 1f, lay.mirror, themeDark, lay.pour, lay.pourAt.offset(-o.l, -o.t), lay.coverAlpha, st, look = if (a === songArt) lookNow() else 0f, inset = statusTop, foot = lay.coverFoot, edges = edgesOf(lay),
                    clip = clipStill?.asAndroidBitmap(), clipFile = if (clipOn != null) clipFit?.file else null, clipPic = if (clipOn != null) clipFit?.pic else null,
                    glow = clipGlow?.let { g -> { c: android.graphics.Canvas, r: android.graphics.RectF -> paintGlow(c, g, r, 1f) } }, rests = rests)
            } }
            // (standing: on its way in it is looked at as it will stand)
            val beside by live { OpenSteps.standsBeside(lay) }
            // (beside the pages the icons are at the bar's right end; across the window at both)
            val barSpot by live { LBox(if (beside) o.w * 0.4f else 0f, 0f, o.w, win.insets.top.coerceAtLeast(8f)) }
            val moreSpot by live { LBox(moreL.cx - moreL.w * 0.2f, moreL.cy - moreL.h * 0.25f, moreL.cx + moreL.w * 0.2f, moreL.cy + moreL.h * 0.25f) }
            // (where the raised block will stand, for the shade behind it, SheetLook)
            val blockSpot by live { if (lay.sheetTravel > 1f) LBox(0f, minOf(lay.mini.t, maxOf(lay.mini.t + com.oneuibook.siren.next.layout.PlateauRows.MINI_LYRIC - lay.preview.h, maxOf(lay.content.t, win.insets.top))) - o.t, o.w, lay.mini.b - o.t) else null }
            // (where the cover stands with the sheet down; a video's middle square has its middle there)
            fun coverDown() = (if (lay.shape == 1f) lay.pourAt else LBox.square(lay.pourAt.cx - lay.cover.h / 2f, lay.pourAt.cy - lay.cover.h / 2f, lay.cover.h)).offset(-o.l, -o.t)
            // (looked at again as any of these is another; the last: a clip whose still is not read, not known, the old rule)
            val lookFor = live { listOf(sceneArt, scene?.clip, clipGlow == null, scene?.places(), blockSpot, themeDark, beside, topLight.tick, clipOn != null && clipStill == null) }
            androidx.compose.runtime.LaunchedEffect(lookFor) {
                androidx.compose.runtime.snapshotFlow { lookFor.value }.collectLatest { asked ->
                    val at = scene
                    if (at == null || asked.last() == true) { topLight.clear(); return@collectLatest }
                    // (a fade from song to song: with its middle; the same picture moving: once it stands)
                    if (!topLight.newPicture(at)) repeat(TopLight.SETTLE_FRAMES) { androidx.compose.runtime.withFrameNanos { } }
                    else dissolve?.let { dv -> androidx.compose.runtime.snapshotFlow { dissolve !== dv || dv.k.value >= 0.5f }.first { it } }
                    // (behind the block the picture is as it stands with the sheet up, so the shade is right from the start and stays)
                    topLight.look(at, barSpot, moreSpot, d.density, blockSpot, at.raised(Layout.sheetLift(coverDown(), 0f, miniAt) * (1f - lay.pour) - lay.coverLift,
                        // (what a clip on its way has left to go: none where it stands)
                        at.clipPic?.let { Layout.sheetLift(it, 0f, miniAt) } ?: 0f))
                }
            }
            val turned = fk >= 0.5f
            fun barLight() = if (turned) false else topLight.bar
            val lyricsUp by live { lay.lyricsAlpha >= 0.5f }
            val playerInk by live { StatusInk.playerSays(steps.fullTop, clipUnderBar && clipK >= 0.5f, lyricsUp, barLight(), steps.beside, pagesLight = !themeDark,
                // (a tablet's pages stand under it as they are, no black over them)
                gap = !kind.split && kind != WindowKind.TABLET_WIDE && steps.gap) }
            Own {
                val ink = playerInk
                val veil = win.statusBar && StatusInk.veil(steps.beside, ink, !themeDark)
                androidx.compose.runtime.SideEffect { StatusInk.player = ink; veilPages = veil }
                androidx.compose.runtime.DisposableEffect(Unit) { onDispose { StatusInk.player = null } }
            }
            // (the background, the cover and its mirror are recorded: the strip's glass blurs them, old bgNode)
            // (what a long press sends to the album side, laid out as it stands in the player: the clip's picture with its
            // glow and veils (b68 X1, 2.0.1 R3/R4, StillFace), a moving cover's picture, or the cover)
            val flipWhole = flipFace != null && clipShow.face?.onCover == false
            val flying = flipFace != null && clipShow.face != null || shown.art != null
            // (old setTopInset: 24dp under the status bar, 52 in the pane beside the pages. Ally QA 12-06: Next's back
            // began 12dp higher, so the same tap fell on another row)
            val backTop by live { statusTop + if (splits && motion.expand.value < 0.5f) 52f else 24f }
            // (the small cover's place as laid out, its name on one line or two; before that is known nothing has moved yet)
            // (turned, the player opening or closing: the album side has the cover, the picture as it stands; only one under way goes with it)
            fun flightLay() = if (fk > 0f && fk < 1f) way.value else lay
            fun flightNow(): Flight { val l = flightLay(); val at = coverOf(l)
                return Flight(flipWhole, if (flipWhole) stageBox else if (flipFace != null || shown.art?.wide != null) edgesOf(l) ?: at else at, at, thumbAt ?: LBox.square(24f, backTop + 5f, Flight.THUMB), lay.coverRadius) }
            drive.flight = { moves.flip.value to flightNow() }
            // (2.0.1 S2: the veil under the status bar, and under ⋮ where ⋮ is on the clip, as strong as the clip shows)
            // (3.8.1: not over a clip light enough for dark icons)
            @Composable fun BarShade() = Own {
                if (clipUnderBar && topLight.bar != true) Box(Modifier.goes { paneBox }.drawBehind {
                    val veilB = maxOf(win.insets.top - way.value.pane.t + StatusInk.VEIL_BELOW, if (moreOverClip) moreL.b else 0f).dp.toPx()
                    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = StatusInk.VEIL * clipK.coerceIn(0f, 1f)), Color.Transparent), endY = veilB), size = size.copy(height = veilB))
                })
            }
            val shownAs = { flightNow().scale(FlipFrame.shrink(moves.flip.value)) }
            val flownPicture: @Composable () -> Unit = {
                val fc = clipShow.face
                val face = flipFace
                if (face != null && fc != null) {
                    if (flipWhole) StageBack(sceneArt, dark = themeDark, rests = rests)
                    StillFace(clipShow, fc, face, placeClip(fc, flightNow().cover, flightLay()), paneBox, clipEdgeStage, { 1f }, glow = flipWhole,
                        round = if (fc.onCover) 0f else -1f, live = true, halves = clipHalves, shown = shownAs)
                    if (flipWhole) { Veil(fc, { 1f }); BarShade() }
                    // (it lands as the album's own cover, user 12-23 20:48 KST "맨 위는 앨범을 보여줘야지": that fills the frame
                    // as it goes, over the clip's whole picture, so nothing behind shows through and the two never lie side by side)
                    val m = FlipFrame.shrink(fk)
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = FlipFrame.coverK(m) }) {
                        CoverStage(shown.art, { flightNow().frameInside(m) }, coverOnly = true, halves = halves, shown = shownAs)
                    }
                } else CoverStage(shown.art, { flightNow().cover }, { flightNow().stands(FlipFrame.shrink(moves.flip.value), lookNow(), statusTop, lay.coverFoot) },
                    coverOnly = true, edges = { flightNow().run { frameInside(FlipFrame.shrink(moves.flip.value)).takeIf { from != cover } } }, halves = halves, shown = shownAs, turn = { record.angle })
            }
            // (one picture, on its way or landed: it is not made again as it lands)
            val flown = remember { androidx.compose.runtime.movableContentOf<@Composable () -> Unit> { it() } }
            @Composable fun StagePart() {
            Box(Modifier.fillMaxSize().onGloballyPositioned { paneAt[0] = it }.glassSource(stageBackdrop)) {
                // (b84 T1: while the cover's layer fades its poured cover is under it too, so the lyrics page's blur
                // neither drops out at the movement's start nor jumps in at its end)
                CrossArt(shown.art, ownArt, { ownK }) { a -> StageBack(a, dark = themeDark, rests = rests) {
                    if (lay.coverAlpha < 0.999f && lay.pour > 0.004f) StageNow(pour = lay.pour, pourAt = lay.pourAt.offset(-o.l, -o.t), pourMoves = pourMoves) else StageNow()
                } }
                // (2.5.0 S1–S4, user "분할 블러 가사만인것도 이상하네. 반반": on two columns the clip's slow glow runs over its
                // column's edge under the stage, half the clip's colours and half the lyrics' on the line, CanvasSeam.band)
                if (glowLive && clipShow.face != null) Own { if (twoColClip) {
                    // (3.7.3: under the same veil as the column it runs out of, else it stands as a bright stripe beside it)
                    val band by live { CanvasSeam.band(clipBox, lay.stageMelt) }
                    CanvasSeamBand(clipShow, band, paneBox, { clipK * lay.coverAlpha },
                        veil = if (veiled) ({ top -> clipFit?.let { f -> paintVeil(veilPlateau.t, clipBox.b, f.pic.b, 1f, top, androidx.compose.ui.graphics.BlendMode.SrcAtop) } }) else null)
                } }
                // (b68 N1, user "ㅇㅇ" to the lyrics pane on the cover's colours: the clip's glow stays in its own column, the
                // stage below; the other column keeps the cover's background, whatever the clip shows. b65 G7's glow over the
                // whole pane is gone)
                // (a long press: the picture shrinks into the album side's small cover over that side's ground, CoverFlight)
                val turning = FlipFrame.turning(fk)
                // (the clip's picture goes whole, or the square art alone, its mirror staying; a moving cover in the cover's
                // place is the art itself)
                val whole = flipWhole
                // (2.8.0 ArtChange: the new stage's own move while a change runs: push's way in, zoom's settling; as one
                // layer with its mirror, its clip and the leaving face on it)
                val change = dissolve
                fun changeT() = change?.k?.value ?: 1f
                fun stageDxDp() = change?.let { ArtChange.stageDx(it.style, changeT(), it.dir) * stageBox.w } ?: 0f
                fun stageZoom() = change?.let { ArtChange.stageScale(it.style, changeT()) } ?: 1f
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = lay.coverAlpha
                    translationX = (sw + stageDxDp()).dp.toPx()
                    val lk = (1f + CoverMoves.LIFT_GROW * moves.lift.value) * stageZoom()
                    scaleX = lk; scaleY = lk
                    transformOrigin = cvNow().let { androidx.compose.ui.graphics.TransformOrigin((it.cx / o.w).coerceIn(0f, 1f), (it.cy / o.h).coerceIn(0f, 1f)) }
                }.drawWithContent {
                    // (the clip's whole picture on its way, or landed: it stands for all of this, over the album side's ground)
                    val top = if (turning && whole) size.height else 0f
                    val st = st
                    if (st == null) clipRect(top = top) { this@drawWithContent.drawContent() }
                    else {
                        // (the stage's edges stay where they are on the screen: the layer's move and the change's zoom
                        // taken back out of them; with neither it is the old `- sw`)
                        val tx = (sw + stageDxDp()).dp.toPx(); val z = stageZoom()
                        // (read only while it zooms: else the stage is not drawn again for the cover's own way)
                        val c = if (z == 1f) cv else cvNow()
                        val ox = c.cx.dp.toPx(); val oy = c.cy.dp.toPx()
                        fun lx(x: Float) = ox + (x - tx - ox) / z
                        fun ly(y: Float) = oy + (y - oy) / z
                        clipRect(lx(st.l.dp.toPx()), maxOf(ly(st.t.dp.toPx()), ly(top)), lx(st.r.dp.toPx()), ly(st.b.dp.toPx())) {
                            meltRight(lx(stageMeltR.dp.toPx()), lay.stageMelt.dp.toPx() / z) { this@drawWithContent.drawContent() }
                        }
                    }
                }) {
                    CrossArt(shown.art, ownArt, { ownK }) { a -> CoverStage(a, cvNow, { StageNow(statusTop,
                        phone = lay.sheetTravel > 1f, mirror = lay.mirror * (if (glowLive) 1f - faceK else clipShow.sheetK),
                        pour = lay.pour, pourAt = lay.pourAt.offset(-o.l, -o.t), pourMoves = pourMoves, radius = lay.coverRadius,
                        coverK = (1f - faceK) * lay.thumbK, lift = lay.coverLift, left = if (turning && flying) FlipFrame.leftK(FlipFrame.shrink(fk)) else -1f,
                        look = if (a === shown.art) lookNow() else 0f, foot = lay.coverFoot) },
                        dark = themeDark, edges = { edgesOf(way.value) }, rests = rests, turns = record) }
                    // (3.6.0 item 4: the landing frame's still stands as its clip will, StillFace)
                    if (pendingStill != null && shownClip != null)
                        StillFace(clipShow, shownClip, pendingStill, placeNow(shownClip), paneBox, clipEdgeStage, { clipHide },
                            glow = !shownClip.onCover, round = if (shownClip.onCover) coverRound else -1f)
                    if (pendingStill != null && shownClip != null) Veil(shownClip, { clipHide })
                    // (a scope of its own: a moving cover goes with the cover's place on its way, and only it is composed for that)
                    Own { clipShow.face?.let { c -> val pc by live { placeNow(c) }
                        CanvasAmbient(clipShow, paneBox, pc.pic, { if (glowLive) clipK else 0f }, crop = pc)
                        // (b68 B3: a picture's foot in the open, above the plateau, gets the wider soft band, CanvasFit.placed)
                        CanvasClip(clipShow, pc.pic, { if (turning && flipFace != null) 0f else clipK }, clipEdgeStage, paneBox, file = pc.file, soft = pc.soft, foot = pc.foot, top = pc.top, glow = glowLive,
                            round = if (c.onCover) coverRound else -1f,
                            // (its mirror moves with it, a video's or a moving cover's; it stays as the picture leaves for the album side)
                            under = clipMirror(clipShow, c, { pc.file }, { coverOf(way.value) }, { stageBox }, { paneBox }, { lay.sheetTravel > 1f }, { lay.coverLift },
                                k = { clipK * if (turning && flipFace != null) 1f - FlipFrame.leftK(FlipFrame.shrink(fk)) else 1f }, film = { videoAt?.on ?: 0f }, mirror = { lay.mirror })) } }
                    clipShow.face?.let { c -> if (!clipPending) Veil(c, { clipK }) }
                    // (docs/VIDEO_PLAN.md 6: a video being watched keeps the screen on; paused, off, hidden or half under the queue's
                    // sheet, the phone's own time counts again)
                    val watched by live { clipShow.filmOn && clipK > 0.5f && lay.raise * progress.sheet < 0.5f }
                    if (watched && playingNow) Box(Modifier.keepScreenOn())
                    BarShade()
                    // (b68 D1–D7: the leaving stage over the new one, swept away by the noise mask, or faded)
                    // (2.8.0 ArtChange: the other styles fade, push, grow, or wipe this same face with a gradient mask;
                    // it stays one piece with its background and mirror, and keeps to its own stage's box)
                    dissolve?.let { dv ->
                        Box(Modifier.fillMaxSize().graphicsLayer {
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                            val t = dv.k.value
                            alpha = leavingMask.alpha(dv.style, t)
                            // (the parent layer carries the new stage's move and zoom: this face's own is taken relative to it)
                            val z = ArtChange.stageScale(dv.style, t)
                            val sc = ArtChange.leavingScale(dv.style, t) / z
                            scaleX = sc; scaleY = sc
                            val parentScale = (1f + CoverMoves.LIFT_GROW * moves.lift.value) * z
                            translationX = ((ArtChange.leavingDx(dv.style, t, dv.dir) - ArtChange.stageDx(dv.style, t, dv.dir)) * stageBox.w).dp.toPx() / parentScale
                            transformOrigin = cvNow().let { androidx.compose.ui.graphics.TransformOrigin((it.cx / o.w).coerceIn(0f, 1f), (it.cy / o.h).coerceIn(0f, 1f)) }
                        }.drawWithContent {
                            if (dv.firstK < 0f) dv.firstK = dv.k.value
                            clipRect(stageBox.l.dp.toPx(), stageBox.t.dp.toPx(), stageBox.r.dp.toPx(), stageBox.b.dp.toPx()) { this@drawWithContent.drawContent() }
                            val cv = cvNow()
                            with(leavingMask) {
                                wipe(dv, dv.k.value, androidx.compose.ui.geometry.Rect(stageBox.l.dp.toPx(), stageBox.t.dp.toPx(), stageBox.r.dp.toPx(), stageBox.b.dp.toPx()),
                                    androidx.compose.ui.geometry.Offset(cv.cx.dp.toPx(), cv.cy.dp.toPx()), cv.w.dp.toPx())
                            }
                        }) {
                            StageBack(dv.leaving, dark = themeDark, rests = rests)
                            val pic = dv.picture
                            val oc = dv.clip
                            // (the leaving song's own video stands as it stood, its mirror round it, whatever the new song is)
                            val dl by live { if (dv.at == videoAt) lay else layoutAt(progress, shareNow(), wideHeld, dv.at) }
                            @Composable fun Leaving(coverK: () -> Float) = CoverStage(dv.leaving, { coverOf(nowOf(dl)) }, { StageNow(statusTop,
                                phone = lay.sheetTravel > 1f, mirror = lay.mirror, pour = lay.pour, pourAt = lay.pourAt.offset(-o.l, -o.t), pourMoves = pourMoves,
                                radius = lay.coverRadius, coverK = coverK(), lift = dl.coverLift, look = lookOf(dv.at?.on ?: 0f), foot = lay.coverFoot) }, dark = themeDark, edges = { edgesOf(nowOf(dl)) }, rests = rests,
                                turn = { dv.turn })
                            // (3.6.0 item 4: the leaving clip's picture stands as it stood, its glow and soft edges, StillFace)
                            if (pic != null && oc != null) {
                                if (oc is com.oneuibook.siren.next.playback.VideoClip) Leaving { 0f }
                                val stands by live { placeNow(oc, dl) }
                                StillFace(clipShow, oc, pic, stands, paneBox, clipEdgeStage, { 1f },
                                    glow = !oc.onCover, round = if (oc.onCover) coverRound else -1f)
                                Veil(oc, { 1f })
                            } else Leaving { lay.thumbK }
                        }
                    }
                }
                if (turning) {
                    val m = FlipFrame.shrink(fk)
                    // (the ground of the whole album side: bared by the clip's picture as it leaves; over the mirror that stays it
                    // comes in, with the art's own blur where it stood, so neither a hole nor a second picture shows there)
                    FlipBed(sceneArt, Modifier.fillMaxSize().graphicsLayer { alpha = if (whole) 1f else FlipFrame.bedK(m) })
                    // (2.0.1 R2: the clip's glow crosses to the cover's bed on the way, never in one frame)
                    val bedFit = clipShow.face?.takeIf { whole }?.let { placeClip(it) }
                    if (bedFit != null) {
                        CanvasAmbient(clipShow, paneBox, bedFit.pic, { FlipFrame.bedGlow(fk, true) * clipShow.k }, owns = false)
                        clipShow.face?.let { Veil(it, { 1f }) }
                    }
                    if (flying && fk < 1f) CoverFlight(flightNow(), m, paneBox,
                        // (a clip whose picture could not be read fades out under it: it comes in as that goes, not in one frame)
                        alpha = lay.coverAlpha * (if (flipFace == null) 1f - clipK else 1f), lift = { moves.lift.value },
                        cut = flipFace != null || lookNow() <= 0f) { flown(flownPicture) }
                }
            }
            }
            Own { StagePart() }
            @Composable fun IncomingPart() {
            // the song coming in beside it (old incoming: its prebuilt cover and mirror, or a dim square)
            // (b42: the song taken when the pull began, its whole art where it is made, its cover's picture where only
            // that is read yet; the dim square only where nothing of it is there)
            if (!landed && moves.dir != 0 && (sw != 0f || moves.holdFor != null)) {
                val inArt by live { moves.incoming?.let { ready[it.id] } }
                // (in the 1:1:1's column: beside the cover there, inside the column and melting out at its edge as the cover does)
                val column = st?.takeIf { columnPaged() }
                val dx = sw + (column?.w ?: o.w) * (if (moves.dir > 0) 1f else -1f)
                // (b67 N3: a song with a clip comes in as its clip's first picture, where its clip will play)
                val inClip = moves.incoming?.takeIf { clipOpen && front && (video.wants(it) || it.id !in coverPicked) }?.let(clipOf)
                // (a video stands in its own place, a song without one on the whole cover, whatever the song beside it does)
                val inAt = video.of(moves.incoming, inArt)
                val inLay by live { if (inAt == videoAt) lay else layoutAt(progress, shareNow(), wideHeld, inAt) }
                val inStill = clipShow.still(inClip)
                val inK by live { if (inStill != null) clipHide else 0f }
                Box(Modifier.fillMaxSize().then(if (column == null) Modifier else Modifier.drawWithContent {
                    clipRect(column.l.dp.toPx(), column.t.dp.toPx(), column.r.dp.toPx(), column.b.dp.toPx()) {
                        meltRight(stageMeltR.dp.toPx(), lay.stageMelt.dp.toPx()) { this@drawWithContent.drawContent() }
                    }
                }).graphicsLayer { translationX = dx.dp.toPx() }) {
                    if (inArt != null) CoverStage(inArt, { coverOf(nowOf(inLay)) }, { StageNow(statusTop, phone = lay.sheetTravel > 1f,
                        mirror = lay.mirror * (if ((inAt?.on ?: 0f) > 0f) 1f else 1f - inK), coverK = 1f - inK, lift = inLay.coverLift,
                        look = lookOf(maxOf(inAt?.on ?: 0f, if (inClip?.onCover == true) inK else 0f)), foot = lay.coverFoot) }, dark = themeDark, edges = { edgesOf(nowOf(inLay)) }, rests = rests, turns = record)
                    // (b68 J5: a song not known at all comes in as the stage's own ground, the album's colours, not a flat
                    // grey square)
                    else StageBack(shown.art, dark = themeDark, rests = rests)
                    // (3.6.0 item 4, user 12-20 "플래토 껐을때 전환효과 이상": the incoming still stands as it will once landed,
                    // its glow under it and its soft foot, StillFace; it was the picture clipped square over the album's
                    // flat ground, which the card had hidden)
                    if (inStill != null && inClip != null) {
                        StillFace(clipShow, inClip, inStill, placeNow(inClip, inLay), paneBox, clipEdgeStage, { inK },
                            glow = !inClip.onCover, round = if (inClip.onCover) coverRound else -1f)
                        Veil(inClip, { inK })
                    }
                }
            }
            }
            Own { IncomingPart() }
            @Composable fun AlbumPart() {
            // the album side (old AlbumBack), its songs coming in where the picture has left
            if (FlipFrame.turning(fk) && !awayFromCover) Box(Modifier.goes { flipBox.offset(-o.l, -o.t) }.graphicsLayer {
                alpha = FlipFrame.listK(FlipFrame.shrink(fk))
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
            }.drawWithContent {
                // (b83 item 6, user 12-12: the album's songs ran on under the preview's line, drawn over the 10th row.
                // They end BACK_CLEAR over where the line's drawing starts, the last BACK_FADE fading out)
                val end = (albumEnd(layNow) - flipBox.t).dp.toPx()
                if (end >= size.height) drawContent()
                else clipRect(0f, 0f, size.width, end) {
                    this@drawWithContent.drawContent()
                    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent,
                        startY = end - BACK_FADE.dp.toPx(), endY = end), size = androidx.compose.ui.geometry.Size(size.width, end),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                }
                if (flying && fk < 1f) cutFlight(flightNow(), FlipFrame.shrink(fk), moves.lift.value)
            }.pointerInput(Unit) {
                // (on its way back to the cover it takes no touch: a tap there sent it out again, or played a song)
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (moves.flipTo <= 0f) e.changes.forEach { it.consume() }
                    }
                }
            }) {
                AlbumBack(app, s.track, backTop,
                    thumb = if (!flying) null else ({ if (fk >= 1f) LandedCover(cv, paneBox) { flown(flownPicture) } }),
                    onThumb = { c -> paneAt[0]?.takeIf { it.isAttached }?.localBoundingBoxOf(c, clipBounds = false)?.let { b ->
                        thumbAt = LBox(b.left / d.density, b.top / d.density, b.right / d.density, b.bottom / d.density) } },
                    onMenu = moves::albumMenu, back = { if (moves.flipTo > 0f) moves.toggleFlip() }, leave = { moves.flipBackNow(); leave(motion, splits) })
            }
            Box(Modifier.placed(cvNow).ciMark("cover"))
            val ghosts by live { lay.ghosts.map { it.part } }
            ghosts.forEachIndexed { i, part ->
                // (gone in the layout before it is here: nothing of it for that moment)
                val g = { lay.ghosts.getOrNull(i) }
                val faint: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = { alpha = g()?.alpha ?: 0f }
                when (part) {
                    Ghost.Part.COVER -> Box(Modifier.fillMaxSize().graphicsLayer(faint)) {
                        CoverStage(shown.art, { (g()?.box ?: LBox(0f, 0f, 0f, 0f)).offset(-o.l, -o.t) }, coverOnly = true)
                    }
                    Ghost.Part.CHIPS -> Chips(Modifier.at { g()?.box ?: LBox(0f, 0f, 0f, 0f) }.graphicsLayer(faint), words?.hasPron == true, s.singOn, false, {}, motion, app) {}
                }
            }
            }
            Own { AlbumPart() }
            // the lyrics' own clock: the song's position less the user's shift (Aa > 가사 여기서 시작, 지금 시작)
            val off = app.lyricOffsets.shiftOf(s.track?.id)
            val lpos = { lyricNow() - off }
            // (the same for the lyrics page's whole life)
            val lposNow by androidx.compose.runtime.rememberUpdatedState(lpos)
            val offNow by androidx.compose.runtime.rememberUpdatedState(off)
            val lyricsPos = remember { { lposNow() } }
            val lyricsSeek = remember { { ms: Long -> app.play.seek(ms + offNow) } }
            val shareNow by androidx.compose.runtime.rememberUpdatedState({ page: List<LyricsTimeline.Shown>, i: Int -> shareLine(app, s.track, words, page, i) })
            val lyricsShare = remember { if (com.oneuibook.siren.next.browse.SHARE_PICTURES) { page: List<LyricsTimeline.Shown>, i: Int -> shareNow(page, i) } else null }
            val lyricsKeep = remember { LyricsKeep() }
            if (words == null) lyricsKeep.drop()
            val sizes by app.browse.lyrics.sizes.collectAsState()
            // (old setBig: 26sp lines 22dp apart, or the big look beside the cover / in the unfolded split; diff item 27)
            // (0.0.7 feedback 7 and 13: the preview and the page each have their size on the cover screen and on the main
            // screen; the main screen's preview starts at 32sp, the cover screen's at 26)
            // (0.0.9 feedback 3: in the 폴드 split the cover screen's sizes; the page's changed only once the expand has come to
            // rest, so its lines stay still while the player grows, 0.0.10 b49 item 2; the preview's go with it, [previewEnds])
            var expandedAtRest by remember { mutableStateOf(motion.expand.value >= 1f) }
            androidx.compose.runtime.LaunchedEffect(motion) {
                androidx.compose.runtime.snapshotFlow { motion.expand.value }.collect { v ->
                    if (v >= 1f) expandedAtRest = true else if (v <= 0f) expandedAtRest = false
                }
            }
            fun mainScreenAt(full: Boolean) = com.oneuibook.siren.next.settings.LyricsPrefs.mainSizes(win.w, win.h, kind == WindowKind.FOLD_SPLIT, full)
            fun previewStyleOf(main: Boolean) = LyricsStyle.ofSp(app.browse.lyrics.sp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.of(main, page = false)))
            val mainScreen = mainScreenAt(expandedAtRest)
            val pageSize = com.oneuibook.siren.next.settings.LyricsPrefs.Size.of(mainScreen, page = true)
            // (0.0.8 b49 feedback 3: each is the size set, in sp; no width rule or base under it any more)
            val style = remember(sizes, mainScreen) { LyricsStyle.ofSp(app.browse.lyrics.sp(pageSize)) }
            // (user 12-25, "전환시 가사 깜빡임, 크기 전환 어색함": where the player has a place beside the pages, the preview is
            // each end's own line, laid out for the place it stands in there, and grows from the one to the other with the way.
            // Was: one line, its width the pane's of the moment, its letters switched once the way had ended)
            @Composable fun previewEnd(full: Boolean, share: Float, wide: Float?) = remember(sizes, win, share, wide, videoAt, com.oneuibook.siren.next.settings.Looks.strip,
                com.oneuibook.siren.next.settings.Looks.plateauFace, com.oneuibook.siren.next.settings.Looks.volumeBar) {
                layoutAt(com.oneuibook.siren.next.state.Progress(open = 1f, expand = if (full) 1f else 0f), share, wide)
                    .takeIf { it.preview.h > 1f && !it.previewPill }?.let { PreviewEnds.End(it.preview.w, previewStyleOf(mainScreenAt(full)), it.previewRoom, it.raise) }
            }
            @Composable fun previewEndsOf(atPane: PreviewEnds.End?, atFull: PreviewEnds.End?) = remember(atPane, atFull, motion) {
                if (atPane == null || atFull == null) null else PreviewEnds(atPane, atFull, { motion.expand.value }) { motion.progress.sheet }
            }
            // (where the pane stands; while it goes to another share only the line itself is composed for it, below)
            val atPane = if (splits) previewEnd(full = false, shareStood, null) else null
            val atFull = if (splits) previewEnd(full = true, shareStood, null) else null
            val previewEnds = previewEndsOf(atPane, atFull)
            val paneMoves by live { if (linesNow.isNotEmpty()) shareNow() !in linesNow else wideHeld != null }
            // (no such way, or a preview at one end of it only: the one line's)
            val previewStyle = (atPane ?: atFull)?.style ?: remember(sizes, mainScreen) { previewStyleOf(mainScreen) }
            // (2.10.3: the phone-on-its-side pill's own size, Settings > 가사 > 가로 화면 미리보기)
            val pillStyle = remember(sizes) { LyricsStyle.ofSp(app.browse.lyrics.sp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.SIDE_PREVIEW)) }
            val sheetOn by live { sheetThere && !shut }
            // (made with the shade, and the panel's own after it: both are composed as the sheet comes and as it is gone)
            val sheetFace = remember { arrayOfNulls<androidx.compose.runtime.State<Color>>(1) }
            val sheetUp by live { sheetK > 0f }
            // (SheetLook: a shade of the sheet's colour behind the block, the lyric line that comes up with it over the shade)
            Own { if (sheetOn && sheetUp) {
                val blend = androidx.compose.animation.core.tween<Color>(ArtChange.blendMs(PAL_BLEND_MS), easing = PlayerMotion.EASE)
                val faceTo = SheetLook.face(s.palette)
                val face = androidx.compose.animation.animateColorAsState(Color(faceTo), blend, label = "sheetFace")
                Own {
                val shade by androidx.compose.animation.core.animateFloatAsState(SheetLook.shade(topLight.block, clipOn != null, faceTo),
                    androidx.compose.animation.core.tween(ArtChange.blendMs(PAL_BLEND_MS), easing = PlayerMotion.EASE), label = "sheetShade")
                // (behind the lyric line as it is drawn now, one row or four; a song without lyrics leaves the cover its light)
                val tall by live { previewTop.floatValue.let { drawn ->
                    if (words != null && !drawn.isNaN()) lay.preview.h - drawn / d.density else if (words != null || waiting == LyricsFor.Looking) (previewEnds?.near?.style ?: previewStyle).lineSp * 1.3f else 0f } }
                val lyric by androidx.compose.animation.core.animateFloatAsState(tall,
                    androidx.compose.animation.core.tween(SHADE_MS, easing = PlayerMotion.EASE), label = "sheetLyric")
                val lies by live { SheetLook.shadeAt(lay.strip.t, maxOf(lay.content.t, win.insets.top), lyric) }
                SheetShade(Modifier.at { lies.let { (from, _, foot) -> LBox(lay.content.l, from, lay.content.r, foot) } }.ciMark("sheet_shade"), { face.value },
                    { lies.let { (from, whole, foot) -> (whole - from) / (foot - from) } }, { shade * sheetK })
                }
                sheetFace[0] = face
            } }
            @Composable fun LyricsPart() {
            if (words == null) FramePage(null, { progress }, steps)
            if (words != null) {
                val pre = stillSame(remember(words) { LyricsTimeline.shown(words, sing = false, preview = true) })
                val korean = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "ko"
                val page = stillSame(remember(words, s.singOn, korean) { LyricsTimeline.shown(words, s.singOn, preview = false, koreanCredits = korean) })
                // (old drawSourceLine / drawEndSource: "가사 X · 번역 Y" over the first line and under the last; a tap opens
                // the source sheet. 0.0.9 feedback, "가사 맨위 맨 아래에 출처 표기 하는거 없음")
                val ctxL = androidx.compose.ui.platform.LocalContext.current
                val source = remember(words) { sourceOf(ctxL, words) }
                val openSource = { s.track?.let { app.lyricsInfo = it }; Unit }
                val header: (@Composable () -> Unit)? = source?.let { t -> { LyricsSourceLine(t, top = true, onTap = openSource) } }
                val footer: (@Composable () -> Unit)? = source?.let { t -> { LyricsSourceLine(t, top = false, onTap = openSource) } }
                // (old lyricsFade: the preview lifts and fades in the first third, the page comes in only once the cover
                // has mostly gone, rising into its lines; nothing of one shows behind the other)
                // (user 12-23 "이라믄 가사 작아질필요 없지 않나": the sheet takes it up over the player's block as it is,
                // from the lyrics page it comes in with it; was: it faded, a smaller copy of the line in the block. On two
                // columns it goes with the queue coming beside it)
                val out by live { previewOut(lay, progress) }
                val rise = remember(layLive) { LineRise({ layLive.value.previewRoom }) { progress.sheet * layLive.value.raise } }
                // (user 12-23, recording "가사 복귀 야니메이션 어색": taken away under the open page and made again on the way
                // back, the line came in only once its picture was made, whole and at once, the player long there. It stays,
                // hidden as the page is, and fades in from its first frame)
                val previewed by live { lay.preview.h > 1f }
                if (previewed) Own {
                    val gone by live { out >= 1f }
                    val pill by live { lay.previewPill }
                    val at = if (gone) Modifier.sized { lay.preview }.placedWhen(false)
                        else Modifier.keysTo { (1f - out) * previewBeside(lay, progress) > 0.5f }.at { lay.preview }.ciMark("preview").testTag(TAG_PREVIEW).placedWhen(true).graphicsLayer {
                            alpha = (1f - out) * previewBeside(lay, progress); translationY = -LyricsIn.PREVIEW_LIFT.dp.toPx() * out
                            // (b65 G9: the fade without a layer of its own, which cut the line that reaches above the box)
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        }.tap(Mark.PLAYER, stringResource(R.string.lyrics_pill_open)) { motion.toggleLyrics() }
                    // (hidden under the lyrics page it keeps its lines until the pane stands again: a tablet's widens as the lyrics
                    // open, and they were made for one width after another that nobody sees. So it does fading out under the page coming in, 12-26)
                    // (12-27: widened by a panel it is the line of the player alone, there and back)
                    val pane by live { widen.way.let { if (it != null && it.straight) it.from to null else if (paneMoves && (gone || motion.lyrics.value > 0f)) null else shareNow() to wideHeld } }
                    val paneKept = remember(win, splits) { arrayOf<Pair<Float, Float?>>(shareStood to null) }
                    pane?.let { paneKept[0] = it }
                    val ends = if (!splits) null else paneKept[0].let { (share, wide) -> previewEndsOf(previewEnd(full = false, share, wide), previewEnd(full = true, share, wide)) }
                    // (b83 item 1: a phone on its side shows the raised block's one-line pill over the full card instead)
                    if (pill) LyricPill(pre, lpos, at, pillStyle, androidx.compose.ui.res.stringResource(R.string.lyrics_pill_open), resting = gone || steps.shut)
                    else LyricsPreview(pre, lpos, at, previewStyle, onTop = { previewTop.floatValue = it }, rise = rise, resting = gone || steps.shut, ends = ends)
                }
                // (old setPanel(2) from the lyrics: the queue takes the lyrics' place, nothing of the lines under it; b30
                // "가사창 계속 재생창 위 버튼 전부 겹쳐짐", diff item 24)
                val inKNow = live { if (shut) 0f else lay.lyricsSlide ?: (LyricsIn.page(lay.lyricsAlpha) * (1f - progress.sheet).coerceIn(0f, 1f)) }
                val inK by inKNow
                // (b68 item 13 K1/K4: the frames while the lyrics fill their page, on their own line of the frame record)
                val framePage by live { if (inK < 0.99f || lay.lyrics.h <= 1f) null else if (lay.lyricsFoot != null) "lyrics page" else "lyrics beside" }
                FramePage(framePage, { progress }, steps)
                // (one lambda for the page's life, read at draw time: the foot moves with the controls every frame)
                val pageStrength = remember(inKNow) { { if (com.oneuibook.siren.next.look.Trial.PAGE_LAYER.now || com.oneuibook.siren.next.look.Trial.PAGE_AT_ONCE.now) 1f else inKNow.value } }
                val lyricsFootEdge = remember { { val l = layNow; val v = l.lyricsView ?: l.lyrics; (minOf(l.lyrics.b, l.lyricsFoot ?: l.lyrics.b) - v.t).dp } }
                // (docs/CIDER_MOTION_PLAN.md §7 step 1: once opened the page stays, hidden, [LyricsKeep]; it is there from the
                // movement's first frame, before anything of it shows. The box round it takes the movement, so its lines are
                // not gone through again on every frame)
                val room by live { lay.lyrics.h > 1f }
                val coming by live { !shut && room && lay.lyricsAlpha > 0f && progress.sheet < 1f }
                val seen by live { inK > 0.004f && room }
                // (and the player shut with the lyrics open in it: nobody sees them)
                val pageRests by live { !coming || steps.shut }
                // (closing, it is put away once the player stands, not in the middle of the movement)
                val pageUnseen by live { !seen && !(coming && motion.lyrics.targetValue < 0.5f) || steps.shut }
                // (feedback 2: laid out in the steady view, the part shown clipped out of it)
                val view by live { lay.lyricsView ?: lay.lyrics }
                // (what it is composed with is its width alone: its place goes with the player on every frame, 12-27)
                val pageW by live { Math.round(view.w * 32f) / 32f }
                val footed by live { lay.lyricsFoot != null }
                // (hidden, its sung line stays where it stood when last shown)
                val shownWay by androidx.compose.runtime.rememberUpdatedState(coming)
                val anchorNow = remember { floatArrayOf(Float.NaN).let { stood -> { if (shownWay || stood[0].isNaN()) stood[0] = layNow.lyricsAnchor; stood[0] } } }
                // (and before the first opening of a song: its page is made at a rest while the player stands open, or it came in
                // empty, its lines one by one once they were laid out)
                val readyFor = LyricsKeep.For(page, style, s.track?.id, win)
                // (told anew at every such rest; that the player starts to close is nothing the lyrics are composed again for)
                var ahead by remember { mutableStateOf<LyricsKeep.For?>(null, androidx.compose.runtime.neverEqualPolicy()) }
                val stands = { !shut && motion.open.targetValue > 0.5f }
                Own {
                    val standing by live { stands() }
                    androidx.compose.runtime.LaunchedEffect(readyFor, standing) {
                        if (standing) { com.oneuibook.siren.next.look.Moving.rest(); ahead = readyFor }
                    }
                }
                // (hidden, how large it would be now is asked only as it is made ahead, at a rest: under a pane on its way it is another size on every frame)
                if (coming) pageW
                val pageAt = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { view }
                lyricsKeep.page(LyricsKeep.Page(page, pageAt, anchorNow, style, footed, header, footer), coming, s.track?.id, win,
                    ahead = room && ahead == readyFor && androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { stands() })?.let { p ->
                    androidx.compose.runtime.key(lyricsKeep.made) {
                    // (hidden it is as large as it was when last shown)
                    val stood = remember { arrayOfNulls<LBox>(1) }
                    val m = if (!seen) Modifier.sized { stood[0] ?: p.view }.placedWhen(false)
                        else Modifier.at { view.also { stood[0] = it } }.ciMark("lyrics").testTag(TAG_PAGE).placedWhen(true).graphicsLayer {
                            translationY = if (lay.lyricsSlide != null) 0f else LyricsIn.PAGE_RISE.dp.toPx() * (1f - inK)
                            // (its strength is that of the one layer its lines are in anyway, docs/STUTTER_ROUND5_PLAN.md
                            // §10-4: another round that one held nothing else)
                            if (!p.inOneLayer || com.oneuibook.siren.next.look.Trial.PAGE_LAYER.now) alpha = if (com.oneuibook.siren.next.look.Trial.PAGE_AT_ONCE.now) 1f else inK
                        }.drawWithContent {
                            val t0 = com.oneuibook.siren.next.ci.FrameStats.begin("lyrics.page")
                            val clip = lay.lyrics
                            if (lay.lyricsView == null) drawContent()
                            else clipRect(0f, (clip.t - view.t).dp.toPx(), size.width, (clip.b - view.t).dp.toPx()) { this@drawWithContent.drawContent() }
                            com.oneuibook.siren.next.ci.FrameStats.end("lyrics.page", t0)
                        }
                        Box(m) {
                            LyricsPage(p.lines, lyricsPos, lyricsSeek, Modifier.fillMaxSize(), anchorNow = p.anchor, style = p.style, header = p.header, footer = p.footer,
                                // (plan C4: the lines down to the foot, fading out over the last 24dp, so nothing of them shows
                                // through the floating plateau; b68 K3: inside the library's one layer, no second layer of ours)
                                footEdge = if (p.foot) lyricsFootEdge else null, strength = pageStrength.takeIf { p.inOneLayer }, resting = pageRests,
                                unseen = pageUnseen, onShare = lyricsShare)
                        }
                    }
                }
                // (old placePaneViews: the lyrics in the second pane, their lines BIG_PAD in; top and sung line as in the first)
                val a2 = { lay.pane2Alpha * motion.swap.value }
                val two by live { a2() > 0.004f }
                if (motion.second == Panel.LYRICS && two) {
                    val style2 = style
                    LyricsPage(page, lpos, { app.play.seek(it + off) }, Modifier.at { lay.pane2Lyrics.let { b -> LBox(b.l + LyricsLook.BIG_PAD, b.t, b.r - LyricsLook.BIG_PAD, b.b) } }
                        .ciMark("pane2").testTag(TAG_PANE2).graphicsLayer { alpha = a2() },
                        anchorNow = { lay.pane2Anchor }, style = style2, header = header, footer = footer, onShare = lyricsShare, resting = steps.shut)
                }
            } else if (waiting != null) {
                // (b83 item 13, user 12-12 "가사 아직 로딩 안될땐 눌러도 가사창으로 이동이 안됨": with no lines yet the
                // preview's place was empty, nothing to tap. While they are looked for it says so there, dim, and a tap
                // opens the page; the page opens in every state, saying what there is: still looking (the lines come in
                // as they are found), or none found, with the way to link lyrics yourself)
                val out by live { previewOut(lay, progress) }
                val previewed by live { lay.preview.h > 1f && out < 1f }
                val pill by live { lay.previewPill }
                if (waiting == LyricsFor.Looking && previewed)
                    LyricsWord(androidx.compose.ui.res.stringResource(R.string.lyrics_looking),
                        Modifier.at { lay.preview }.ciMark("preview").testTag(TAG_PREVIEW).graphicsLayer {
                            alpha = (1f - out) * previewBeside(lay, progress); translationY = -LyricsIn.PREVIEW_LIFT.dp.toPx() * out
                        }.tap { motion.toggleLyrics() }, if (pill) pillStyle else previewStyle, ends = if (pill) null else previewEnds)
                val inK by live { if (shut) 0f else lay.lyricsSlide ?: (LyricsIn.page(lay.lyricsAlpha) * (1f - progress.sheet).coerceIn(0f, 1f)) }
                val seen by live { inK > 0.004f && lay.lyrics.h > 1f }
                if (seen) {
                    androidx.compose.foundation.layout.Column(Modifier.at { lay.lyrics.let { b -> LBox(b.l, b.t, b.r, minOf(b.b, lay.lyricsFoot ?: b.b)) } }.ciMark("lyrics").testTag(TAG_PAGE_WAIT).graphicsLayer {
                        alpha = inK; translationY = if (lay.lyricsSlide != null) 0f else LyricsIn.PAGE_RISE.dp.toPx() * (1f - inK)
                    }, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        NoLines(app, s.track, none = waiting == LyricsFor.None)
                    }
                }
            }
            }
            Own { LyricsPart() }
            // (old startHere: the first sung line to this moment, a little before for the reaction; another version's lyrics
            // keep that start, this recording's own get the shift that puts their first sung line here)
            val startHere = { startLyricsHere(app, s.track, raw, pos()) }
            Own {
                val headed by live { lay.headerAlpha > 0f }
                if (headed) Header(Modifier.at { lay.header }.ciMark("header").graphicsLayer { alpha = lay.headerAlpha }, s.track?.title.orEmpty(), s.track?.artist.orEmpty(), actions) { motion.toggleLyrics() }
            }
            // (how wide the lyrics' buttons are, dp: the video's stand left of them on ⋮'s row)
            val chipsWide = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
            // (plan B3: leaving, the controls take no touch once they are half gone; the touch only brings them back)
            val controlsAway by live { lay.plateauAlpha <= 0.5f }
            @Composable fun PanelsPart() {
            val chipsA by live { lay.chipsAlpha * (1f - progress.sheet).coerceIn(0f, 1f) }
            val chipsOn by live { chipsA > 0.004f }
            if (chipsOn) {
                // "지금 시작" only when the lyrics' recording and the song differ by more than 4.5 s (old rule)
                val nowChip = startsElsewhere(words, s.track, off, marked)
                val ctx = androidx.compose.ui.platform.LocalContext.current
                // (LB1: the buttons stay and take their touches with the controls gone; only the plateau swallows then)
                Chips(Modifier.at { lay.chips }.graphicsLayer { alpha = chipsA }, words?.hasPron == true, s.singOn, nowChip, startHere, motion, app, wide = { chipsWide.floatValue = it }) {
                    menus?.pop(aaEntries(ctx, app, s.track?.id, words, startHere, pageSize) { leave(motion, splits) },
                        heading = ctx.getString(R.string.set_lyrics), anchor = menus.anchor("chip_Aa"))
                }
            }
            // the phone: the strip grown into the sheet, one opaque surface from the strip's top down, the list under it;
            // two columns: the list in the right column, as the lyrics (old panelRect)
            // (SheetLook: a calm colour of the cover's, whole from the first part of the way)
            sheetFace[0]?.takeIf { sheetOn && sheetUp }?.let { face ->
                Box(Modifier.at { LBox(lay.content.l, lay.strip.t, lay.content.r, lay.content.b) }.ciMark("sheet_face").graphicsLayer {
                    alpha = SheetLook.faceK(sheetK); clip = true; shape = SHEET_SHAPE
                }.drawBehind { drawRect(face.value) })
            }
            if (sheetOn && motion.info) {
                // (beside the cover the song info starts under ⋮, old infoPaneTop; the phone's sheet has it under its head)
                SongInfo(Modifier.at { if (lay.sheetTravel > 1f) lay.sheetPanel
                    else lay.sheetPanel.copy(t = Layout.infoTop(maxOf(lay.content.t, win.insets.top), lay.panelAt, lay.more)) }.graphicsLayer { alpha = lay.queueAlpha.coerceIn(0f, 1f) }.panelPull(pull), app, shown.track ?: s.track) {
                    // (old leaveForPage: the sheet down and the player out of the way of the page that opens)
                    motion.run(motion.sheet, 0f)
                    if (splits) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
                }
            }
            // (docs/CIDER_MOTION_PLAN.md 6, stage 1: the list is made while nothing moves and stands ready, not placed, so the
            // sheet's first frame has only to place it: made there, whole, it held the sheet still on its way up. The box
            // around it takes the movement, so the list itself is not gone through again on every frame)
            val queueOn = sheetOn && !motion.info
            val asSheet by live { lay.sheetTravel > 1f }
            val queueEnd by live { if (asSheet) PANEL_SIDE else Layout.queueEnd(lay.panelAt, lay.more) }
            // (on the tablet the row starts on the line of what is under it, clear of the player's part: user 12-28 "랜범버튼이
            // 침범중이네". As far as the panel stands beside the cover, so that it goes along with the handle)
            val queueIn = remember(win) { if (WindowKind.whole(win).tablet) ({ Layout.QUEUE_LETTERS * lay.stripWide }) else ({ 0f }) }
            queueAhead.list(queueOn, queueNow)?.let { q ->
                Box(Modifier.at { lay.sheetPanel }.placedWhen(queueOn).graphicsLayer { alpha = lay.queueAlpha.coerceIn(0f, 1f) }.panelPull(pull)) {
                    Queue(app, q, queueAhead.rows(queueOn), queueAhead.scroll, actions, top = if (asSheet) 4f else 0f,
                        end = { queueEnd }, head = { lay.panelHead }, start = queueIn,
                        toLyrics = if (asSheet) null else ({ motion.toggleLyrics() })) {
                        // (old leaveForPage, as the song info's)
                        motion.run(motion.sheet, 0f)
                        if (splits) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
                    }
                }
            }
            // (the tablet's second pane, old pane2Host / wideInfo: the queue or the song info a third of the window wide; the
            // lyrics' own buttons on ⋮'s row when they are the second, as when they are the first)
            val a2 = { lay.pane2Alpha * motion.swap.value }
            val two by live { a2() > 0.004f }
            if (two) when (motion.second) {
                Panel.LYRICS -> {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    Chips(Modifier.at { lay.pane2Chips }.graphicsLayer { alpha = lay.pane2Alpha * lay.pane2Head * motion.swap.value },
                        words?.hasPron == true, s.singOn, false, startHere, motion, app, wide = { chipsWide.floatValue = it }) {
                        menus?.pop(aaEntries(ctx, app, s.track?.id, words, startHere, pageSize) { leave(motion, splits) },
                            heading = ctx.getString(R.string.set_lyrics), anchor = menus.anchor("chip_Aa"))
                    }
                }
                Panel.INFO -> SongInfo(Modifier.at { lay.pane2.copy(t = Layout.infoTop(maxOf(lay.content.t, win.insets.top), lay.pane2At, lay.more)) }.ciMark("pane2").testTag(TAG_PANE2).graphicsLayer { alpha = a2() }, app, shown.track ?: s.track) {
                    motion.run(motion.sheet, 0f); if (splits) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
                }
                Panel.QUEUE -> Box(Modifier.at { lay.pane2.copy(t = Layout.queueTop(lay.more)) }.ciMark("pane2").testTag(TAG_PANE2).graphicsLayer { alpha = a2() }) {
                    val end by live { Layout.queueEnd(lay.pane2At, lay.more) }
                    Queue(app, queueNow, Int.MAX_VALUE, rememberLazyListState(), actions, top = 0f, end = { end }, head = { lay.pane2Head }, start = queueIn, toLyrics = { motion.toggleLyrics() }) {
                        motion.run(motion.sheet, 0f); if (splits) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
                    }
                }
                null -> {}
            }
            }
            Own { PanelsPart() }
            val dark = themeDark
            @Composable fun BlockPart() {
            // the strip under the plateau (old actionPill / wideStrip): where it plays from, and the output
            val shownTrack = shown.track ?: s.track
            val auto = s.context.kind == com.oneuibook.siren.next.state.ContextKind.AUTOPLAY
            val from = stringResource(if (auto) R.string.strip_next_autoplay else R.string.strip_playing_from)
            val outName = label.name.ifEmpty { stringResource(R.string.this_phone) }
            val playsFrom = if (auto) s.upNext.firstOrNull()?.let { "${it.title} · ${it.artist}" }.orEmpty() else s.context.name.ifEmpty { shownTrack?.album.orEmpty() }
            NowStrip({ StripAt(lay.strip.offset(-o.l, -o.t), lay.stripAlpha, lay.stripWide, sheetK, lay.stripContent) }, shown.art?.cover,
                from, playsFrom,
                label.copy(name = outName), dark, back = stageBackdrop, wash = if (com.oneuibook.siren.next.settings.Looks.plateauGlow) s.palette.glow.take(2) else null, count = s.context.count, onTap = { motion.toggleSheet() }, onOutput = actions::output, onPill = { if (swipeUp()) motion.sheetUpOrDown() else motion.toggleSheet() },
                face = com.oneuibook.siren.next.settings.Looks.plateauFace, moves = onWay)
            // (old drawPlateauLyricsBg: the card's ground is the player's background and, on one column, the mirror, at the
            // card's place, never the cover: where the card reaches over the cover it does not show through)
            val pl by live { lay.plateau }
            // (a clip showing: the card's ground is its glow where the mirror was, as much as the card lies over the clip's
            // column, b68 N5; none for a moving cover, which is the cover itself)
            val cardK by live { if (glowLive) clipK * cardOverClip(pl, lay.clipStage) else 0f }
            val cardGlow by live { cardK > 0.004f }
            val foldWash = remember(shown.art) { shown.art?.cover?.let { washOf(it) } }
            // (plan B3: the lyrics page's small plateau fades and drops as it leaves, takes no touch once half gone, and is
            // not drawn at all once gone, its seek bar's wave stopped)
            val plOn by live { lay.plateauAlpha > 0.004f }
            // (3.6.0 item 5: the face off, a soft dark under the rows on a bright cover only, BareShade; it turns with the
            // cover change, as the glow does)
            val shadeTo by androidx.compose.animation.core.animateFloatAsState(
                if (com.oneuibook.siren.next.settings.Looks.plateauFace) 0f else BareShade.of(s.palette),
                androidx.compose.animation.core.tween(ArtChange.blendMs(PAL_BLEND_MS), easing = PlayerMotion.EASE), label = "bareShade")
            val shadeK by live { shadeTo * lay.plateauAlpha * (1f - lay.plateauFold.coerceIn(0f, 1f)) * (1f - sheetK) }
            val shaded by live { shadeK > 0.004f }
            if (shaded) {
                val sb by live { BareShade.box(pl, o) }
                val sideL by live { sb.l > o.l + 0.5f }; val sideR by live { sb.r < o.r - 0.5f }
                androidx.compose.foundation.Canvas(Modifier.at { sb }.ciMark("bare_shade").graphicsLayer {
                    if (sideL || sideR) compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                }) {
                    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = shadeK)))
                    if (sideL || sideR) {
                        val e = (BareShade.SIDE.dp.toPx() / size.width).coerceIn(0f, 0.5f)
                        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(
                            0f to (if (sideL) Color.Transparent else Color.Black), e to Color.Black, 1f - e to Color.Black,
                            1f to (if (sideR) Color.Transparent else Color.Black)), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                    }
                }
            }
            if (plOn) Box(Modifier.at { pl }.graphicsLayer { alpha = lay.plateauAlpha }.then(if (controlsAway) Swallow else Modifier)) {
            androidx.compose.runtime.CompositionLocalProvider(LocalUnseen provides unseen) {
            val folds by live { lay.plateauFold > 0f }
            val named = stripNamed(playsFrom, outName) { lay }
            Plateau(s.copy(track = shownTrack), { PlateauAt(LBox(0f, 0f, pl.w, pl.h), sheetK, lay.form, lay.formTo, lay.formK, lay.plateauFold, lay.plateauCompact, lay.plateauNarrow, named()) },
                label, slideActions, dark, foldWash = if (folds) foldWash else null,
                // (0.0.7 feedback 16, "커버 가로에서 하단바 눌렀는데 가사 전체 종료가 아니라 탐색으로 가짐": the folded card
                // under the cover is the lyrics' way back to the player)
                onFoldTap = { if (motion.lyrics.targetValue > 0.5f) motion.toggleLyrics() }, face = com.oneuibook.siren.next.settings.Looks.plateauFace,
                glow = com.oneuibook.siren.next.settings.Looks.plateauGlow,
                accent = PlayerAccent.animated(app.browse.app, com.oneuibook.siren.next.settings.Looks.plateauFace, themeDark, s.palette.corners.firstOrNull() ?: 0),
                // (a slide under way, the song shown still the one it began on: the title goes with the cover)
                lead = moves.incoming?.takeIf { moves.holdFor != null && moves.holdFor == shownTrack?.id }, moves = onWay) {
                CrossArt(shown.art, ownArt, { ownK }) { a -> StageGround(a, { LBox(o.l - pl.l, o.t - pl.t - lay.coverLift, o.r - pl.l, o.b - pl.t - lay.coverLift) }, { cvNow().offset(o.l - pl.l, o.t - pl.t) }, themeDark,
                    edges = { edgesOf(way.value)?.offset(o.l - pl.l, o.t - pl.t) }, rests = rests) {
                    StageNow(phone = lay.sheetTravel > 1f, mirror = lay.mirror * (1f - cardK), pour = lay.pour, pourAt = lay.pourAt.offset(-pl.l, -pl.t - lay.coverLift), pourMoves = pourMoves, look = if (a === shown.art) lookNow() else 0f)
                } }
                // (a clip showing: the card's ground is its glow where the mirror was; the clip's foot behind the card
                // does not show through, as the cover's does not, 4.1)
                // (b68 N5: only as much as the card lies over the clip's column; a card in the other column, on two columns,
                // is on the cover's colours, as the background there)
                if (cardGlow) {
                    val gr = remember { android.graphics.RectF() }
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val b = paneBox.offset(o.l - pl.l, o.t - pl.t)
                        gr.set(b.l * density, b.t * density, b.r * density, b.b * density)
                        drawAmbient(clipShow, gr, cardK)
                    }
                }
            }
            }
            }
            }
            Own { BlockPart() }
            // (3.8.1: beside dark pages the icons stay light; a light cover under them gets the veil the pages would)
            Own { if (steps.beside) {
                BarVeil({ LBox(0f, 0f, o.w, win.insets.top + StatusInk.SPLIT_VEIL_BELOW) }, StatusInk.SPLIT_VEIL_COVER, win.statusBar && StatusInk.veil(true, playerInk, barLight() == true && !lyricsUp))
            } }
            // ⋮ at the player's top right (old placeMoreTop)
            // (feedback 6: where the lyric buttons come up to ⋮'s dots on its row, ⋮'s touch area starts where they end, so
            // a tap on Sing is never taken by ⋮; the dots stay where they are)
            // (the buttons over ⋮'s pane: the second pane's when the lyrics are there)
            @Composable fun MorePart() {
            val inTwo = motion.second == Panel.LYRICS
            fun byMore() = if (inTwo) lay.pane2Chips else lay.chips
            fun chipEnd() = byMore().r - Layout.CHIP_END
            fun inRow() = byMore().let { it.b > lay.more.t && it.t < lay.more.b }
            val moreTouch by live { if ((if (inTwo) lay.pane2Alpha * lay.pane2Head else lay.chipsAlpha) > 0.01f && inRow() && chipEnd() > lay.more.l && chipEnd() < lay.more.cx)
                lay.more.copy(l = chipEnd()) else lay.more }
            // (none while the album side's own stands under it, [CoverMoves.moreK]; gone it takes no touch)
            val moreOn by live { lay.moreAlpha * moves.moreK() > 0.01f }
            if (moreOn) Box(Modifier.at { moreTouch }.ciMark("more").menuAnchor("more").testTag(TAG_PLAYER_MORE).graphicsLayer { alpha = lay.moreAlpha * moves.moreK() }.tap(Mark.PLAYER, stringResource(R.string.a11y_more)) { actions.more() }, contentAlignment = Alignment.Center) {
                // (old applyInk: in the light theme ⋮ takes the plateau's dark ink with the card, white on the lyrics;
                // diff item 7. It turns at once half way, never a grey ⋮ that reads as fading out: b27 L1)
                // (2.0.1 S1: white over a shown clip too)
                // (3.8.1: by what is behind the dots, [TopLight])
                val k by live { StatusInk.moreInk(dark, lyricsUp, moreOverClip, if (turned) false else topLight.more) }
                GlyphIcon(Glyph.MORE_V, { androidx.compose.ui.graphics.lerp(Color.White, Color(0xFF1C1C1E), k) },
                    Modifier.off({ lay.more.cx - moreTouch.cx }, { 0f }).sized { LBox.square(0f, 0f, lay.more.w * 0.5f) })
            }
            // (docs/VIDEO_PLAN.md 4.1: the video's buttons left of ⋮; the lyrics' own on that row, beside the cover, have them on their left)
            if (!s.output.remote) {
                fun k() = if (inRow()) (if (inTwo) lay.pane2Alpha * lay.pane2Head else lay.chipsAlpha).coerceIn(0f, 1f) else 0f
                val room by live { videoWide && (!splits || motion.expand.value > 0.5f) }
                VideoChips(app, video, room, { val rest = lay.more.l + VIDEO_CHIP_IN; com.oneuibook.siren.next.layout.lerp(rest, minOf(rest, chipEnd() - chipsWide.floatValue - 8f), k()) - o.l },
                    { com.oneuibook.siren.next.layout.lerp(lay.more.cy, byMore().b - Layout.CHIP_FOOT - CHIP_H / 2f, k()) - o.t },
                    k = { lay.moreAlpha * (1f - lay.pour) * (1f - progress.sheet.coerceIn(0f, 1f)) * (1f - (if (inTwo) 0f else lay.pane2Alpha)) * (1f - moves.flip.value.coerceIn(0f, 1f)) },
                    light = if (lyricsUp || topLight.more != true) 0f else 1f)
            }
            }
            Own { MorePart() }
          }
          // (old drawBarTextFading: the music bar's title and artist stay where they were and fade out over the first
          // part of the way, white on the growing player)
          val song = s.track
          Own { if (steps.text && song != null) {
              val measurer = androidx.compose.ui.text.rememberTextMeasurer()
              val tablet = com.oneuibook.siren.next.layout.Classic.tabletDock(win.w, win.h)
              Box(Modifier.fillMaxSize().drawBehind {
                  val g = way.value
                  val bar = g.bar ?: return@drawBehind
                  val x = bar.art.r + bar.gap - g.pane.l
                  val cy = bar.bar.cy - bar.lift - g.pane.t
                  val room = (bar.names ?: (bar.bar.r - 96f)) - bar.art.r - bar.gap
                  if (room >= 20f) {
                      text(measurer, song.title, x, cy - (if (tablet) 3f else 2.5f), room, bar.title ?: if (tablet) 14.5f else 14f, Color.White.copy(alpha = g.barText), FontWeight.SemiBold)
                      text(measurer, song.artist, x, cy + 13.5f + bar.apart, room, if (tablet) 12.5f else 12f, Color(0xB3FFFFFF).copy(alpha = 0.7f * g.barText))
                  }
              })
          } }
        }
        }
        Own { PanePart() }
        // (parked in the full window: the grip alone, no band; old user 12-03 "펼치면 핸들만 남아야지. 바는 왜남아")
        Own {
            val banded by live { lay.band != null }
            if (banded && !wholeWindow && steps.band) SplitBand(app.browse.cards, win) { way.value }
        }
        Own { val handled by live { lay.handle != null }; if (handled && steps.band) {
            Handle(Modifier.placed { way.value.handle ?: LBox(0f, 0f, 0f, 0f) }.ciMark("handle").graphicsLayer { alpha = way.value.bandAlpha }, win, motion, { shareNow() }, light = app.browse.cards.light,
                touch = steps.touch,
                onGrab = { shareBack.held = true; dragging = true; shareGlide.job?.cancel(); shareGlide.to = null; shareGlide.from = null; picked = shareNow().takeIf { widen.way != null } ?: picked; widen.drop(); holdForm(true); motion.forgetGrown()
                    if (motion.expand.value <= 0f) { shareBack.on = true; shareBack.value = picked } },
                onDrop = { shareBack.held = false; dragging = false; holdForm(false); if (motion.expand.value <= 0f) shareBack.on = false },
                onRelease = { vx ->
                    // (b68 item 27: let go beside the pages, it glides to a line)
                    val now = shareNow()
                    val beside = motion.expand.value <= 0f && motion.expand.targetValue <= 0f
                    val to = if (beside) SplitShare.snap(kind, win, now, vx, panelThere()) else null
                    if (to != null) Haptics.play(hapticView, Haptics.Kind.SNAP)
                    // (flicked on from its own place it takes the whole window, at the finger's pace; the share stays where it was let go
                    // on that way, as a drag there leaves it, and is put back once the window is full)
                    if (to != null && SplitShare.flicksWhole(kind, win, shareBack.value ?: now, now, vx, panelThere())) {
                        shareGlide.to = to; shareBack.on = true
                        motion.run(motion.expand, 1f, velocity = -vx / ((win.w - SplitShare.BAND) * (1f - now)))
                    } else if (to != null) glideShare(to)
                },
            ) { v -> picked = v; prefs.edit().putFloat(shareKey, v).apply() }
        } }
    }
}

/**
 * [block] with its last [w] px before [right] melting out (old edgeFade over the stage's layer: 1 − smoothstep in 9
 * stops, nothing left one pixel before the edge).
 */
/**
 * The player's Back (old MainActivity.onBackPressed: a menu, then np.backStep (song info, queue, the turned cover, the second
 * pane, the lyrics), then the pages' own Back, then the player closes). The pages' handler is the later one, so it asks here
 * first: BrowseModel.backFirst. [alone]: what is open in the player is open beside the pages too while it is shut; and what
 * stands beside them with it down ([SidePane]).
 */
@Composable
private fun PlayerBack(app: SirenApp, motion: PlayerMotion, moves: CoverMoves, alone: Boolean, splits: Boolean, menus: MenuHost?) {
    val held = { motion.asideFirst || (motion.open.targetValue > 0f || alone) && (motion.inner || moves.flipTo > 0f) }
    val inner = {
        if (motion.asideFirst) { motion.asideBack(); true }
        else if (!held()) false
        else { if (motion.sheet.targetValue <= 0f && moves.flipTo > 0f) moves.toggleFlip() else motion.backStep(); true }
    }
    androidx.compose.runtime.DisposableEffect(motion, moves) {
        app.browse.backFirst = inner
        app.browse.backHeld = held
        onDispose { app.browse.backFirst = null; app.browse.backHeld = null }
    }
    Own { BackHandler(enabled = (motion.open.targetValue > 0f || motion.asideFirst || alone && motion.inner) && menus?.open != true) { if (!inner()) motion.back(splits) } }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.meltRight(right: Float, w: Float, block: () -> Unit) {
    if (w < 1f) { block(); return }
    val end = right - 1f
    // (2.0.1 L3, b69 item 2: the stage drawn once a frame, in one layer whose band is melted; it was drawn twice, the
    // part before the band and again in the band's own layer)
    drawIntoCanvas { c ->
        c.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, right + 1f, size.height), androidx.compose.ui.graphics.Paint())
        clipRect(right = right + 1f) { block() }
        drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(*MELT_STOPS, startX = end - w, endX = end),
            // (3.7.3: well past the layer's own edge: at a fraction of a pixel (375dp = 937.5px on the 폴드 울트라) the layer's
            // last column of pixels stayed unmelted, a light line down the seam)
            topLeft = androidx.compose.ui.geometry.Offset(end - w, 0f), size = androidx.compose.ui.geometry.Size(w + 4f, size.height),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        c.restore()
    }
}

private val MELT_STOPS = Array(9) { i -> val t = i / 8f; t to Color.Black.copy(alpha = 1f - t * t * (3f - 2f * t)) }

/**
 * How much of the plateau card [card] lies over the clip's column [col] (window dp; null: one column, all of it): 0 … 1,
 * so a card moving between the columns takes the clip's glow in and out as it goes (b68 N5).
 */
internal fun cardOverClip(card: LBox, col: LBox?): Float {
    if (col == null) return 1f
    if (card.w <= 0f) return 0f
    return ((minOf(card.r, col.r) - maxOf(card.l, col.l)) / card.w).coerceIn(0f, 1f)
}

/** A box in dp from the layout as a modifier: offset and size, in the parent's coordinates. */
fun Modifier.place(b: LBox): Modifier = this.offset(b.l.dp, b.t.dp).requiredSize(b.w.coerceAtLeast(0f).dp, b.h.coerceAtLeast(0f).dp)

/**
 * [place] for a box that may reach past its parent's foot (a Canvas clip taller than its stage, b68 C2): laid from [b]'s
 * own top, so only its foot is cut. ([place]'s requiredSize centres a child larger than the room it is given, and cut a
 * tall clip equally at top and foot, 2.0.0 b68 item 1, 1-3.)
 */
fun Modifier.placeTop(b: LBox): Modifier = this.offset(b.l.dp, b.t.dp).wrapContentSize(Alignment.TopStart, unbounded = true)
    .requiredSize(b.w.coerceAtLeast(0f).dp, b.h.coerceAtLeast(0f).dp)

/** "가사 여기서 시작" / "지금 시작": [w]'s first sung line goes to the song's place [now], a little before for the reaction. */
internal fun startLyricsHere(app: SirenApp, t: com.oneuibook.siren.next.state.Track?, w: com.oneuibook.siren.next.lyrics.Lyrics?, now: Long) {
    val at = maxOf(0L, now - com.oneuibook.siren.next.lyrics.LyricsBorrow.REACTION_MS)
    if (t == null || w == null) return
    if (com.oneuibook.siren.next.lyrics.LyricsBorrow.applies(w, t.durationMs)) app.lyricOffsets.setStart(t.id, at)
    else w.lines.firstOrNull { !it.credit && it.startMs > 0 }?.let { app.lyricOffsets.setShift(t.id, at - it.startMs) }
}

/** The queue as it is now, for [Queue]. */
@Composable
internal fun queueList(app: SirenApp, s: com.oneuibook.siren.next.state.PlayerState): QueueList {
    val left = app.queueLeft()
    val autoplay = app.browse.prefs.getBoolean(AUTOPLAY, true)
    return remember(s.track, s.upNext, s.context, s.shuffle, s.repeat, s.output.kind, left, autoplay) {
        QueueList(s.track, s.upNext, s.context, s.shuffle, s.repeat, s.output.kind == com.oneuibook.siren.next.state.OutputDevice.Kind.CONNECT, left, autoplay) }
}

/** Measured, and placed only when [on]: what is made ready ahead is not drawn, takes no touch and is not read out. */
private fun Modifier.placedWhen(on: Boolean): Modifier =
    this.layout { m, c -> val p = m.measure(c); layout(p.width, p.height) { if (on) p.place(0, 0) } }.then(if (on) Modifier else Modifier.clearAndSetSemantics { })

/**
 * The pages, [there] for the eye or under the player standing open over all of them. There they are only made ([placedWhen]);
 * [kept], they are drawn too, with nothing of it let through: the picture they are on the player's way ([pictureWhile]) is
 * made then, stays while it is drawn at all, and nothing of it is put on the screen. As the window becomes another they are
 * neither laid out nor drawn until it stands still ([wait]).
 */
private fun Modifier.underWhole(there: Boolean, wait: PagesWait, kept: () -> Boolean): Modifier =
    this.layout { m, c -> val p = m.measure(wait.roomOf(c)); layout(c.constrainWidth(p.width), c.constrainHeight(p.height)) { if (there || kept() && !wait.on) p.place(0, 0) } }
        .then(if (there) Modifier else Modifier.clearAndSetSemantics { }.drawWithContent { clipRect(0f, 0f, 0f, 0f) { this@drawWithContent.drawContent() } })

/** The lyrics page's title row beside the cover's thumbnail: title, artist, ＋ (⋮ is the player's own); those two go to their pages, a tap beside them closes the lyrics. */
@Composable
private fun Header(m: Modifier, title: String, artist: String, actions: PlateauActions, onTap: () -> Unit) {
    Row(m.tap(Mark.PLAYER, stringResource(R.string.close), onTap), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // (old: the cover page's title and artist at 0.75: 24 → 18sp, 16.5 → 12.4sp)
            // (HEADER_TOUCH more room for a finger over the one and under the other: their middle stays)
            val album = stringResource(R.string.go_album); val by = stringResource(R.string.go_artist)
            BasicText(title, Modifier.semantics { onClick(album) { actions.album(onTap); true } }.tap { actions.album(onTap) }.padding(top = HEADER_TOUCH.dp, end = HEADER_TOUCH.dp), style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(artist, Modifier.semantics { onClick(by) { actions.artist(onTap); true } }.tap { actions.artist(onTap) }.padding(bottom = HEADER_TOUCH.dp, end = HEADER_TOUCH.dp), style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 12.4.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // (＋ only: the player's one ⋮ has come down beside it, see PlayerLayout.oneColumn)
        GlyphIcon(Glyph.PLUS, Color.White, Modifier.size(40.dp).menuAnchor("plus_h").tap(Mark.PLAYER, stringResource(R.string.a11y_add)) { actions.add() }.padding(10.dp))
    }
}

private const val HEADER_TOUCH = 10f

/** queue · (지금 시작) · Aa · Sing above the compact plateau (Sing only on a song with a pronunciation line). */
@Composable
internal fun Chips(m: Modifier, hasPron: Boolean, singOn: Boolean, startNow: Boolean, onStartNow: () -> Unit, motion: PlayerMotion, app: SirenApp,
                   /** The queue's button too: not on the PC's panel, whose head has it. */
                   queue: Boolean = true,
                   /** Told how wide the buttons are together, dp. */
                   wide: (Float) -> Unit = {}, onAa: () -> Unit) {
    // the old lyrics page's buttons (drawSing0): 30dp squircles on the lines' right margin, white 20%, from the right
    // Sing | Aa | 지금 시작 | ☰ (the queue), 8dp apart, just above the small plateau
    Box(m, contentAlignment = Alignment.BottomEnd) {
        val d = LocalDensity.current.density
        val lit = if (LocalInk.current.dark) 1f else 0f
        Row(Modifier.padding(end = Layout.CHIP_END.dp, bottom = Layout.CHIP_FOOT.dp).onSizeChanged { wide(it.width / d) }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (queue) IconChip(Glyph.LIST, stringResource(R.string.lyrics_queue), "queue_btn") { motion.lyricsQueue() }
            if (startNow) Chip(stringResource(R.string.lyrics_start_now), false, light = lit, onClick = onStartNow)
            Chip("Aa", false, square = true, light = lit, onClick = onAa)
            if (hasPron) Chip("Sing", singOn, light = lit) { app.toggleSing() }
        }
    }
}

/** Old LYRICS_CHIP_H_DP and its corner (h × 0.32); the row ends 12dp from the pane's edge (old r = w − 12). */
private const val CHIP_H = Layout.CHIP_H
private const val CHIP_R = CHIP_H * 0.32f

internal const val START_NOW_MS = 4500L

/** The lyrics' recording and the song [t] differ by more than that, and the user has not moved them: "지금 시작" shows (old rule). */
internal fun startsElsewhere(words: com.oneuibook.siren.next.lyrics.Lyrics?, t: com.oneuibook.siren.next.state.Track?, off: Long, marked: Long): Boolean {
    val dur = t?.durationMs ?: 0L
    return words != null && words.synced && words.srcDurationMs > 0 && dur > 0 && kotlin.math.abs(words.srcDurationMs - dur) > START_NOW_MS && off == 0L && marked < 0
}

/** "가사 X · 번역 Y", or null. */
internal fun sourceOf(c: android.content.Context, words: com.oneuibook.siren.next.lyrics.Lyrics): String? =
    com.oneuibook.siren.next.lyrics.LyricsInfo.sourceLine(words, { c.getString(R.string.lyrics_top_lyrics, it) }, { c.getString(R.string.lyrics_top_trans, it) })

/** In the place of a lyrics page's lines: they are looked for, or there are [none], with the way to link some to the song [t] yourself. */
@Composable
internal fun NoLines(app: SirenApp, t: com.oneuibook.siren.next.state.Track?, none: Boolean) {
    LyricsWord(stringResource(if (none) R.string.lyrics_not_found else R.string.lyrics_looking), Modifier, LyricsStyle.ofSp(WAIT_SP), center = true)
    if (none && t != null) BasicText(stringResource(R.string.lyrics_hook),
        Modifier.padding(top = 18.dp).clip(RoundedCornerShape(50)).background(LocalInk.current.copy(alpha = 0.14f)).testTag(TAG_LINK_LYRICS)
            .tap(Mark.PLAYER_PILL) { app.linking = t }.padding(horizontal = 18.dp, vertical = 10.dp),
        style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = LocalInk.current))
}
/** The player's ⋮ (tests find it). */
const val TAG_PLAYER_MORE = "player_more"
/** The video's buttons end this far inside ⋮'s touch box: its dots stand in its middle. */
private const val VIDEO_CHIP_IN = 2f
/** The shade behind the raised lyric line follows its height from line to line over this. */
private const val SHADE_MS = 300
private val SHEET_SHAPE = RoundedCornerShape(topStart = SheetLook.R.dp, topEnd = SheetLook.R.dp)

/**
 * Tells the frame record which screen its frames are of: [page], or else the player standing open, with its face and without
 * (docs/PLAYER_STUTTER_PLAN.md §11.3: what it costs when nothing of it moves). A scope of its own: the way's ends compose it.
 */
@Composable
private fun FramePage(page: String?, progress: () -> com.oneuibook.siren.next.state.Progress, steps: OpenSteps) {
    val beneath by live { progress().let { it.lyrics > 0f || it.sheet > 0f } }
    val now = page ?: when {
        beneath || steps.shut || steps.moves -> null
        com.oneuibook.siren.next.settings.Looks.plateauFace -> "player standing, face on"
        else -> "player standing, face off"
    }
    androidx.compose.runtime.SideEffect { com.oneuibook.siren.next.ci.FrameStats.page(now) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.oneuibook.siren.next.ci.FrameStats.page(null) } }
}

/** How far the lyrics page has taken the preview away; the sheet up brings it back, over the player's block. */
private fun previewOut(lay: PlayerLayout, p: com.oneuibook.siren.next.state.Progress): Float =
    LyricsIn.previewOut(maxOf(lay.lyricsAlpha, p.lyrics)) * (1f - (p.sheet * lay.raise).coerceIn(0f, 1f))

/** The preview's strength while the queue comes in beside it (two columns); under the phone's sheet it stays. */
private fun previewBeside(lay: PlayerLayout, p: com.oneuibook.siren.next.state.Progress): Float = (1f - p.sheet * (1f - lay.raise)).coerceIn(0f, 1f)
/** The album side's songs end this far over the preview's drawn line, fading out over the last [BACK_FADE] (b83 item 6). */
private const val BACK_CLEAR = 8f
private const val BACK_FADE = 24f
/** The lyrics page's word while there are no lines (b83 item 13). */
internal const val WAIT_SP = 20f
internal const val TAG_PAGE_WAIT = "lyrics_wait"
internal const val TAG_LINK_LYRICS = "lyrics_link"
/** The player out of the way of a page that opens (old leaveForPage / close()). */
private fun leave(motion: PlayerMotion, splits: Boolean) {
    motion.run(motion.sheet, 0f)
    if (splits) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
}

/** A long press on line [i] of the lyrics [page]: the lines for a picture to share are chosen, that one already. */
internal fun shareLine(app: SirenApp, t: com.oneuibook.siren.next.state.Track?, words: com.oneuibook.siren.next.lyrics.Lyrics?, page: List<LyricsTimeline.Shown>, i: Int) {
    if (t == null || words == null) return
    val at = com.oneuibook.siren.next.browse.ShareJob.rowOf(com.oneuibook.siren.next.browse.ShareJob.rows(words), page, i)
    if (at >= 0) app.sharing = lyricsJob(app, t, words, at)
}

/** [t]'s lyrics to share, at the times the song has them (the user's shift, [com.oneuibook.siren.next.lyrics.LyricOffsets]), and the file it is if it is the user's own. */
private fun lyricsJob(app: SirenApp, t: com.oneuibook.siren.next.state.Track, words: com.oneuibook.siren.next.lyrics.Lyrics, at: Int) =
    com.oneuibook.siren.next.browse.ShareJob.lyrics(t, words, at, late = app.lyricOffsets.shiftOf(t.id), file = app.library.song(t.id.value))

/**
 * Aa (old lyricsQuickMenu): the lyrics' size −/+ and the sync ±0.25 s (both stay open, their value in the title), the
 * Korean translation, "가사 여기서 시작" for synced lyrics, back to the guessed start once moved, and the lyrics settings.
 * "가사 직접 연결" opens the link sheet, "가사 출처" the source sheet. (Share and edit come with those features: docs/NEXT_FIX_PLAN.md 22.)
 */
internal fun aaEntries(c: android.content.Context, app: SirenApp, id: TrackId?, words: com.oneuibook.siren.next.lyrics.Lyrics?,
                      startHere: () -> Unit, sz: com.oneuibook.siren.next.settings.LyricsPrefs.Size, leave: () -> Unit): List<MenuEntry> {
    val lp = app.browse.lyrics
    val e = ArrayList<MenuEntry>()
    // (0.0.7 feedback 13: the size of the lyrics shown, this screen's page)
    // (0.0.8 b49 feedback 3: in sp, 1sp a step, the same number as Settings > Lyrics shows)
    val size = { " (" + Math.round(lp.sp(sz)) + "sp)" }
    for (d in intArrayOf(-1, 1)) {
        val name = c.getString(R.string.lyrics_size) + if (d < 0) " −" else " +"
        e += MenuEntry(name + size(), com.oneuibook.siren.next.browse.BIcon.LYRICS, stays = true, retitle = { name + size() }) {
            lp.setSp(sz, lp.sp(sz) + d)
        }
    }
    if (java.util.Locale.getDefault().language == "ko") {
        val on = lp.koTrans()
        e += MenuEntry(c.getString(R.string.lyrics_ko_trans), com.oneuibook.siren.next.browse.BIcon.GLOBE, checked = on, checkable = true) {
            lp.setKoTrans(!on); app.lyrics.reset(app.store.value, true)
        }
    }
    if (id != null) {
        // (old offset: + = the lyrics earlier; here the lyrics' clock is the song's less the shift, so it goes the other way)
        val cur = { " (" + String.format(java.util.Locale.US, "%+.2fs", -app.lyricOffsets.shiftOf(id) / 1000f) + ")" }
        for (d in intArrayOf(-1, 1)) {
            val name = c.getString(R.string.lyrics_sync_offset) + if (d < 0) " -0.25s" else " +0.25s"
            e += MenuEntry(name + cur(), com.oneuibook.siren.next.browse.BIcon.CLOCK, stays = true, retitle = { name + cur() }) {
                app.lyricOffsets.setShift(id, app.lyricOffsets.shiftOf(id) - d * 250L)
            }
        }
        if (words != null && words.synced && words.lines.any { !it.credit && it.startMs > 0 })
            e += MenuEntry(c.getString(R.string.lyrics_start_here), com.oneuibook.siren.next.browse.BIcon.CLOCK) { startHere() }
        if (app.lyricOffsets.shift[id] != null)
            e += MenuEntry(c.getString(R.string.lyrics_offset_reset), com.oneuibook.siren.next.browse.BIcon.CLOCK) { app.lyricOffsets.setShift(id, 0L) }
        // (old "가사 시작 추정값으로 되돌리기": another version's lyrics back to the guessed start)
        if (words?.lines?.firstOrNull()?.note == true && app.lyricOffsets.startOf(id) >= 0)
            e += MenuEntry(c.getString(R.string.lyrics_start_guess), com.oneuibook.siren.next.browse.BIcon.CLOCK) { app.lyricOffsets.clearStart(id) }
    }
    // (old lyricsQuickMenu's "가사 직접 연결": the song's lyrics picked by hand, b32 item 8)
    app.store.value.track?.takeIf { it.id == id }?.let { t ->
        // (old F1, docs/LYRICS_SHARE_PLAN.md: a picture of a few lyric lines; the one sung now chosen, on the lyrics' own clock)
        val rows = words?.let { com.oneuibook.siren.next.browse.ShareJob.rows(it) }.orEmpty()
        if (words != null && rows.isNotEmpty())
            e += MenuEntry(c.getString(R.string.lyrics_share), com.oneuibook.siren.next.browse.BIcon.LINK) {
                val now = app.store.value.let { st -> app.lyricClock.at(st.playback, st.track?.id, android.os.SystemClock.elapsedRealtime()) } - app.lyricOffsets.shiftOf(id)
                app.sharing = lyricsJob(app, t, words, com.oneuibook.siren.next.browse.ShareJob.sung(rows, now))
            }
        e += MenuEntry(c.getString(R.string.lyrics_hook), com.oneuibook.siren.next.browse.BIcon.LINK) { app.linking = t }
        // (old Prism 9.5 A1A6: write or edit this song's lyrics; saved lyrics win over every online source)
        val mine = words?.source == c.getString(R.string.lyrics_local_label)
        e += MenuEntry(c.getString(if (mine) R.string.lyrics_edit_saved_entry else R.string.lyrics_edit), com.oneuibook.siren.next.browse.BIcon.LYRICS) { app.editing = t }
        // (old "가사 출처": where the lyrics and the translation came from; b42 feedback 14)
        if (words != null) e += MenuEntry(c.getString(R.string.lyrics_info), com.oneuibook.siren.next.browse.BIcon.INFO) { app.lyricsInfo = t }
    }
    e += MenuEntry(c.getString(R.string.set_lyrics), com.oneuibook.siren.next.browse.BIcon.LYRICS) {
        leave(); app.browse.open(com.oneuibook.siren.next.browse.Route.Settings("lyrics"))
    }
    return e
}

@Composable
internal fun Chip(label: String, on: Boolean, square: Boolean = false,
                  /** 0..1: how light it is behind it; the lyrics page is always dark. */
                  light: Float = 0f, mark: String = "chip_$label", onClick: () -> Unit) {
    val shape = RoundedCornerShape(CHIP_R.dp)
    Box(
        Modifier.height(CHIP_H.dp).then(if (square) Modifier.width(CHIP_H.dp) else Modifier).ciMark(mark).menuAnchor(mark)
            .background(if (on) Color(0xEBFFFFFF) else androidx.compose.ui.graphics.lerp(Color(0x33FFFFFF), Color(0x24000000), light), shape).tap(onClick)
            .then(if (square) Modifier else Modifier.padding(horizontal = 14.dp)),
        contentAlignment = Alignment.Center,
    ) { BasicText(label, style = TextStyle(color = if (on) Color(0xFF1C1C1E) else androidx.compose.ui.graphics.lerp(Color.White, Color(0xFF1C1C1E), light), fontSize = Type.CHIP, fontWeight = FontWeight.SemiBold)) }
}

@Composable
private fun IconChip(g: Glyph, name: String, mark: String = "", onClick: () -> Unit) {
    Box(Modifier.size(CHIP_H.dp).then(if (mark.isEmpty()) Modifier else Modifier.ciMark(mark)).background(Color(0x33FFFFFF), RoundedCornerShape(CHIP_R.dp)).tap(Mark.PLAYER, name, onClick), contentAlignment = Alignment.Center) {
        GlyphIcon(g, Color.White, Modifier.size(18.dp))
    }
}


/**
 * The queue under the strip, as the old queueList: "계속 재생" with where it plays from (24dp in), then the songs, each
 * 44dp art (radius 7), title 15sp medium, artist 13sp at 60%, rows 14dp in and 16dp from the sheet's sides. The first
 * [made] rows are there ([QueueAhead]).
 */
@Composable
internal fun Queue(
    app: SirenApp, s: QueueList, made: Int, list: androidx.compose.foundation.lazy.LazyListState, actions: PlateauActions, top: Float,
    /** The capsules' room at their right, dp: read as they are laid out, it goes with the player. */
    end: () -> Float,
    /** How much of the capsules is there, read as they are drawn. */
    head: () -> Float,
    /** How far in from the panel's side they start over the rows', dp: read as [end] is. */
    start: () -> Float = { 0f },
    toLyrics: (() -> Unit)?, leave: () -> Unit,
) {
    val rows = s.rows
    val from = s.context.name.ifEmpty { s.track?.album.orEmpty() }
    val fromUri = s.context.uri
    var auto by remember(s) { mutableStateOf(s.autoplay) }
    // (old placeQueue: 4dp over the list in the phone's sheet, none beside the cover)
    QueueRows(rows, s.track, remember(s) { QueueEdit(minOf(s.left, rows.size), app::queueRemove, app::queueMove) }, s.there, list, Modifier.fillMaxSize(), made,
        PaddingValues(top = top.dp, bottom = 16.dp), head = { Column {
        // (old loadQueue: a row of wide capsules, shuffle, repeat and autoplay ∞, and beside the cover the way over to the
        // lyrics; diff item 30)
        // (b42, user "다음 재생도!": the queue stands as far from the sides as the plateau, as the song info's cards do:
        // its capsules and its rows' faces 8dp in (were 24 and 16), the writing 14 inside them)
        Row(Modifier.fillMaxWidth().padding(start = PANEL_SIDE.dp, bottom = 14.dp).endRoom(end, start).graphicsLayer { alpha = head() }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val one = s.repeat == com.oneuibook.siren.next.state.RepeatMode.ONE
            Toggle(Glyph.SHUFFLE, stringResource(R.string.a11y_shuffle), s.shuffle, Modifier.weight(1f)) { actions.shuffle() }
            Toggle(if (one) Glyph.REPEAT_ONE else Glyph.REPEAT, stringResource(R.string.a11y_repeat), s.repeat != com.oneuibook.siren.next.state.RepeatMode.OFF, Modifier.weight(1f), stringResource(repeatName(s.repeat))) { actions.repeat() }
            Toggle(Glyph.INFINITY, stringResource(R.string.queue_autoplay), auto, Modifier.weight(1f).ciMark("queue_autoplay")) {
                auto = !auto
                app.browse.prefs.edit().putBoolean(AUTOPLAY, auto).apply()
            }
            if (toLyrics != null) Toggle(Glyph.LYRICS, stringResource(R.string.set_lyrics), null, Modifier.weight(1f).ciMark("queue_lyrics").testTag(TAG_QUEUE_LYRICS), onClick = toLyrics)
        }
        // "계속 재생" with where it plays from, and at its right the way to that playlist / album (old goBtn; diff item 31)
        Row(Modifier.fillMaxWidth().padding(start = (PANEL_SIDE + 14f).dp, top = 2.dp, end = (PANEL_SIDE + 4f).dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(stringResource(R.string.continue_playing), style = TextStyle(color = LocalInk.current, fontSize = 16.sp, fontWeight = FontWeight.Bold))
                if (from.isNotEmpty()) BasicText(from, style = TextStyle(color = LocalInk.current.copy(alpha = 0.6f), fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val p = fromUri?.split(":")
            val type = p?.getOrNull(1)?.takeIf { p.size == 3 && (it == "playlist" || it == "album") }
            if (type != null) Row(
                Modifier.background(LocalInk.current.copy(alpha = 0.18f), RoundedCornerShape(50)).ciMark("queue_go").tap(Mark.PLAYER_PILL) {
                    leave()
                    // (b83 item 7: the playing song's album takes its cover along; the page drew the grey note until it had one)
                    val art = app.store.value.track?.takeIf { type == "album" && it.albumId == p[2] }?.artUrl
                    app.browse.open(com.oneuibook.siren.next.browse.Route.Detail(com.oneuibook.siren.next.browse.BrowseItem(type, p[2], fromUri, from, image = art)))
                }.padding(start = 11.dp, top = 6.dp, end = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(Glyph.PLAYLIST_GO, LocalInk.current, Modifier.size(16.dp))
                BasicText(stringResource(if (type == "playlist") R.string.go_current_playlist else R.string.go_current_album), Modifier.padding(start = 5.dp),
                    style = TextStyle(color = LocalInk.current, fontSize = 12.sp, fontWeight = FontWeight.SemiBold))
            }
        }
        if (rows.isEmpty()) BasicText(stringResource(R.string.queue_empty), Modifier.padding(horizontal = (PANEL_SIDE + 14f).dp, vertical = 10.dp),
            style = TextStyle(color = LocalInk.current.copy(alpha = 0.6f), fontSize = 14.sp))
    } }) { app.playFromQueue(it) }
    DeskSide(list)
}

/** [w] dp of room at the right, and [start] at the left, read as it is laid out. */
private fun Modifier.endRoom(w: () -> Float, start: () -> Float): Modifier = this.layout { m, c ->
    val r = w().dp.roundToPx()
    val l = start().dp.roundToPx()
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixedWidth(maxOf(0, c.maxWidth - r - l)))
    layout(c.maxWidth, p.height) { p.placeRelative(l, 0) }
}

/** Old inBackZone: a swipe from this close to the window's left or right edge is the system's back. */
private const val BACK_ZONE = 24f

/** Old pref "autoplay" (the queue's ∞ capsule). */
private const val AUTOPLAY = "autoplay"

/** Old queue toggle: a 36dp capsule, white 16 % (on: white 90 % with dark ink), a 20dp glyph. */
@Composable
private fun Toggle(g: Glyph, name: String, /** null: it opens something, and is neither on nor off. */ isOn: Boolean?, m: Modifier, state: String? = null, onClick: () -> Unit) {
    val on = isOn == true
    Box(m.height(36.dp).background(if (on) LocalInk.current.copy(alpha = 0.9f) else LocalInk.current.copy(alpha = 0.16f), RoundedCornerShape(50)).tap(Mark.PLAYER_PILL, onClick = onClick)
        .semantics { contentDescription = name; if (state != null) stateDescription = state else if (isOn != null) selected = isOn },
        contentAlignment = Alignment.Center) { GlyphIcon(g, if (on) LocalInk.current.on else LocalInk.current, Modifier.size(20.dp)) }
}

/**
 * The band between the pages and the player, over both, in the colours of what the two lie on ([ground]) where they are cards, else in one that no song changes ([CardsGround.plain]): at its head and foot it opens into the panes' round corners
 * (3.8.0, [PlayerLayout.bandR]). Drawn over the panes, not cut out of them: whatever a pane shows there, a clip's
 * TextureView, the mirror, the glow, the bottom bar, a sheet, ends on the one curve, and no pane needs a clip for it.
 */
@Composable
private fun SplitBand(ground: com.oneuibook.siren.next.browse.CardsGround, win: WindowSpec, now: () -> PlayerLayout) {
    val path = remember { androidx.compose.ui.graphics.Path() }
    Box(Modifier.fillMaxSize().drawBehind {
        val lay = now()
        val b = lay.band ?: return@drawBehind
        // (on whole pixels, as the panes beside it are placed)
        fun px(v: Float) = kotlin.math.round(v * density)
        val p = Rect(px(lay.pane.l), px(lay.pane.t), px(lay.pane.r), px(lay.pane.b))
        val l = px(b.l)
        fun DrawScope.on(path: androidx.compose.ui.graphics.Path) = if (com.oneuibook.siren.next.layout.Cards.on(win)) clipPath(path) { with(ground) { fill(win.w * density, win.h * density) } } else drawPath(path, ground.plain)
        path.rewind(); path.gap(l, p, lay.bandRL * density); on(path)
        // (the line round the page's card has its end there with the gap; once the player stands the pages have it themselves, [CardsFrame])
        if (!lay.handleTouch && lay.cardR > 0f && lay.bandAlpha > 0f) {
            path.rewind(); path.pageEnd(l, p.top, p.bottom, lay.bandRL * density, density / 2f)
            drawPath(path, com.oneuibook.siren.next.browse.pageLine(!ground.light), alpha = lay.bandAlpha, style = androidx.compose.ui.graphics.drawscope.Stroke(density))
        }
        // (what is round the player's card: with it there, over whatever the pages show there still)
        val k = lay.bandCorner
        if (k <= 0.004f) return@drawBehind
        path.rewind(); path.round(p, lay.bandR * density, lay.cardR * density)
        // (the pages stand beside it now, and have none of the ground over it)
        if (lay.handleTouch && com.oneuibook.siren.next.layout.Cards.on(win)) path.over(l, p, size)
        if (k >= 1f) on(path) else drawIntoCanvas { c ->
            c.saveLayer(p, androidx.compose.ui.graphics.Paint().apply { alpha = k }); on(path); c.restore()
        }
    })
}

/**
 * The grip on the split's band: dragged left the player covers the pages (Progress.expand), let go it settles. On a
 * tablet the band first moves the split (remembered), and covers the pages past the largest share (§3.5).
 */
@Composable
private fun Handle(m: Modifier, win: WindowSpec, motion: PlayerMotion, share: () -> Float, light: Boolean, touch: Boolean = true, onGrab: () -> Unit, onDrop: () -> Unit,
                   onRelease: (Float) -> Unit = {}, onShare: (Float) -> Unit) {
    val grab by androidx.compose.runtime.rememberUpdatedState(onGrab)
    val drop by androidx.compose.runtime.rememberUpdatedState(onDrop)
    val release by androidx.compose.runtime.rememberUpdatedState(onRelease)
    val view = androidx.compose.ui.platform.LocalView.current
    val v = remember { VelocityTracker() }
    // the grip swells under a finger and settles back (old SplitHandle.press, "클로드 안드앱 핸들 움직임")
    var held by remember { mutableStateOf(false) }
    val k by androidx.compose.animation.core.animateFloatAsState(if (held) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f), label = "grip")
    val parked by live { motion.expand.value >= 0.999f }
    // (item E: on its way in with the pane the grip is drawn and takes no touch)
    // (when the finger last did anything, its lifting too, and when it last moved, by the touches' own clock)
    val times = remember { LongArray(2) }
    val gestures = if (!touch) Modifier else Modifier
        .pointerInput(win) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                held = true
                do {
                    val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    e.changes.firstOrNull()?.let { times[0] = it.uptimeMillis }
                } while (e.changes.any { it.pressed })
                held = false
            }
        }
        .pointerInput(win) {
            // (the finger's own travel: the handle moves with the band under it)
            var travel = 0f
            detectHorizontalDragGestures(
                onDragStart = { travel = 0f; v.resetTracking(); grab() },
                onDragCancel = { drop() },
                onDragEnd = {
                    drop()
                    // (12-27: a finger that has stood still is no flick, though the tracker has nothing newer than its last move)
                    val vx = if (times[0] - times[1] > STILL_MS) 0f else v.calculateVelocity().x / density
                    // (BitChord study 12-12: a short haptic as the handle settles into the full window or back)
                    if (motion.at(motion.expand) > 0f) { Haptics.play(view, Haptics.Kind.SNAP); motion.release(motion.expand, -vx / win.w) }
                    release(vx)
                    v.resetTracking()
                },
            ) { ch, dx ->
                travel += dx
                times[1] = ch.uptimeMillis
                v.addPosition(ch.uptimeMillis, androidx.compose.ui.geometry.Offset(travel, 0f))
                val kind = WindowKind.of(win)
                val d = dx / density
                // (b32, user "핸들잡고 플레이어 하단바까지 치워지는데 이거 반반 보려는거에 불편함 / 핸들은 딱 반까지만": the
                // handle goes between the full window and the split, and stops there, the tablet's at its smallest share;
                // the player closes by a drag down or Back. Replaces b19 item 6, where a drag on to the right closed it)
                // the band travels from its place to the window's left edge over the whole expand
                val lay = Layout.compute(win, motion.progress.copy(expand = 0f), share(), stripShow = com.oneuibook.siren.next.settings.Looks.strip,
                face = com.oneuibook.siren.next.settings.Looks.plateauFace, volume = com.oneuibook.siren.next.settings.Looks.volumeBar)
                val span = lay.band?.l ?: (win.w / 2f)
                val (next, de) = SplitShare.drag(kind, win.w, share(), motion.expand.value, d, span)
                if (next != share()) onShare(next)
                if (de != 0f) motion.drag(motion.expand, de)
            }
        }
    Box(
        m.then(if (parked) Modifier.systemGestureExclusion() else Modifier).then(gestures),
        contentAlignment = Alignment.Center,
    ) {
        GripPill({ k }, parked, light)
    }
}

/** The grip as it is seen, [k] held; also the one of the panel beside the pages ([SidePane]). */
@Composable
internal fun GripPill(held: () -> Float, parked: Boolean, light: Boolean) {
    Box(contentAlignment = Alignment.Center) {
        // resting on the band a 4 x 24dp pill at half white; parked over the player (no band under it) 5 x 36 at 0.85
        // with a dark rim so a light cover does not hide it (old user 12-03 "있는데 눈에 안보이는듯"); held 6 x 48, nearly white.
        // On a [light] band it is dark
        val kk = held().coerceIn(0f, 1.2f)
        val len = (if (parked) 36f else 24f) + 24f * kk
        val gw = (if (parked) 5f else 4f) + 2f * kk
        val rest = if (parked) 0.85f else 0.5f
        val a = rest + (0.9f - rest).coerceAtLeast(0f) * kk.coerceIn(0f, 1f)
        if (parked) Box(Modifier.size((gw + 3f).dp, (len + 3f).dp).background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(((gw + 3f) / 2f).dp)))
        Box(Modifier.size(gw.dp, len.dp).background(if (light && !parked) Color.Black.copy(alpha = 0.7f * a) else Color.White.copy(alpha = a), RoundedCornerShape((gw / 2f).dp)))
    }
}

/** The lyrics preview's and page's tags (the behaviour check reads which is on screen while the lyrics open). */
internal const val TAG_PREVIEW = "lyrics_preview"
internal const val TAG_PAGE = "lyrics_page"
internal const val TAG_PANE2 = "pane2"
internal const val TAG_QUEUE_LYRICS = "queue_lyrics"

/** The handle let go this long after the finger's last move is let go standing still. */
private const val STILL_MS = 60L

/** The tablet's handle gliding to a line (b68 item 27). */
private const val SHARE_GLIDE_MS = 320

/** b68 J3: how many songs gone through are remembered for ⏮ and a pull to the right. */
internal const val BACK_KEEP = 10

/**
 * b68 J3: the songs gone through, newest last. A song reached going forward (it was the one after the last song) puts
 * the last song on; a song that is the newest on it (going back) takes it off; any other change (a song picked) starts
 * afresh, as nothing before it is known.
 */
internal class BackList {
    private val songs = ArrayDeque<com.oneuibook.siren.next.state.Track>()

    /** The song is now [t], after [last] whose next was [lastNext]: the song before [t], or null. */
    fun step(t: com.oneuibook.siren.next.state.Track?, last: com.oneuibook.siren.next.state.Track?, lastNext: TrackId?): com.oneuibook.siren.next.state.Track? {
        when {
            t == null -> {}
            last != null && t.id == lastNext -> { songs.addLast(last); while (songs.size > BACK_KEEP) songs.removeFirst() }
            songs.lastOrNull()?.id == t.id -> songs.removeLast()
            else -> songs.clear()
        }
        return songs.lastOrNull()
    }
}

/** Old close by dragging down: past this share of the way, or flung down faster than this (dp/s; old 1400 px/s at ~2.6). */
private const val CLOSE_SHARE = 0.16f
/** How far up a swipe goes before it opens the song info beside the cover (old INFO_SWIPE_DP). */
private const val INFO_SWIPE_DP = 72f
private const val CLOSE_FLING_DP = 540f

/** Takes every touch inside it before what is in it sees one (the lyrics page's controls on their way out, plan B3). */
private val Swallow = Modifier.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** TalkBack's touch exploration on (the lyrics page's controls then stay, plan B1). */
@Composable
private fun rememberTouchExploration(): Boolean {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val am = remember(ctx) { ctx.getSystemService(android.view.accessibility.AccessibilityManager::class.java) }
    var on by remember(am) { mutableStateOf(am?.isTouchExplorationEnabled == true) }
    androidx.compose.runtime.DisposableEffect(am) {
        val l = android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        am?.addTouchExplorationStateChangeListener(l)
        onDispose { am?.removeTouchExplorationStateChangeListener(l) }
    }
    return on
}

/**
 * Waits [ms] on the main thread's own clock (SystemClock.uptimeMillis, the one [ControlsClock] is given): a Handler post,
 * not kotlinx's delay, whose timer runs on another thread outside the main looper's time.
 */
private suspend fun mainLater(ms: Long) = kotlinx.coroutines.suspendCancellableCoroutine<Unit> { c ->
    val h = android.os.Handler(android.os.Looper.getMainLooper())
    val r = Runnable { c.resumeWith(Result.success(Unit)) }
    h.postDelayed(r, ms)
    c.invokeOnCancellation { h.removeCallbacks(r) }
}

/** 3.7.2 (docs/CANVAS_ROUND_PLAN.md 1): the dark veil behind the controls over a clip, its strength and how far above the plateau it starts (dp). */
private const val CLIP_VEIL = 0.62f
private const val CLIP_VEIL_ABOVE = 72f

/**
 * 3.7.3 (docs/CANVAS_ROUND_PLAN.md 6-1): the dark veil over the clip's whole column [col], from [CLIP_VEIL_ABOVE] above the
 * plateau's top [top] to the column's foot, [k] strong; [foot]: the clip's own foot ([paintVeil]).
 */
@Composable
private fun ClipVeil(col: () -> LBox, top: () -> Float, foot: () -> Float, k: () -> Float) {
    val there by live { col().b > top() - CLIP_VEIL_ABOVE + 1f }
    if (!there) return
    Box(Modifier.goes { col().let { LBox(it.l, top() - CLIP_VEIL_ABOVE, it.r, it.b) } }.drawBehind { paintVeil(top(), col().b, foot(), k(), top() - CLIP_VEIL_ABOVE) })
}

/**
 * The veil on this canvas, whose top is at [at] (dp, as [top], [colB] the column's foot and [foot] are). None for a clip
 * whose [foot] is at or above the plateau's top; it comes in over the next [CLIP_VEIL_ABOVE] below it (every divider line
 * under the plateau's top is past that), so a clip growing or shrinking past it never makes the column jump.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.paintVeil(top: Float, colB: Float, foot: Float, k: Float, at: Float,
        mode: androidx.compose.ui.graphics.BlendMode = androidx.compose.ui.graphics.BlendMode.SrcOver) {
    val t = top - CLIP_VEIL_ABOVE
    val a = CLIP_VEIL * ((foot - top) / CLIP_VEIL_ABOVE).coerceIn(0f, 1f) * k.coerceIn(0f, 1f)
    if (a <= 0.001f || colB <= t + 1f) return
    val s = (CLIP_VEIL_ABOVE / (colB - t)).coerceIn(0.05f, 0.9f)
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, s to Color.Black.copy(alpha = a * 0.55f),
        minOf(0.97f, s + 0.25f) to Color.Black.copy(alpha = a), 1f to Color.Black.copy(alpha = a),
        startY = (t - at) * density, endY = (colB - at) * density), blendMode = mode)
}

/**
 * 3.8.1: the split view's veil over a light pane ([at], dp) under light status bar icons: [strong] at its top, out along
 * a smooth ease with no edge at its foot. It comes and goes over a quarter of a second.
 */
@Composable
private fun BarVeil(at: () -> LBox, strong: Float, on: Boolean) {
    val k by androidx.compose.animation.core.animateFloatAsState(if (on) strong else 0f, androidx.compose.animation.core.tween(250), label = "barVeil")
    val there by live { k > 0.004f }
    if (!there) return
    Box(Modifier.goes(at).drawBehind {
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*Array(MELT_STOPS.size) { i -> MELT_STOPS[i].let { (t, c) -> t to c.copy(alpha = c.alpha * k) } }))
    })
}
