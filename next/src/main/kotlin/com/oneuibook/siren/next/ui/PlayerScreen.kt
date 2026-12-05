package com.oneuibook.siren.next.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ci.ciMark
import com.oneuibook.siren.next.ci.Ci
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.ShownTrack
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Ghost
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LyricsIn
import com.oneuibook.siren.next.layout.PlayerLayout
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.state.TrackId

/** What the player needs from around it: the pages beside it, the output picker, Aa. */
interface PlayerHost {
    fun output()
    fun lyricsMenu() {}
}

/**
 * The player (N6): every element placed by [Layout.compute] from the window and [motion]'s progress values, the pages
 * ([pages]) under it. Moving any value moves everything with it; nothing here animates a position by itself.
 */
@Composable
fun PlayerScreen(
    app: SirenApp,
    win: WindowSpec,
    motion: PlayerMotion,
    host: PlayerHost,
    actions: PlateauActions,
    pages: @Composable (Modifier) -> Unit,
) {
    val s by app.store.state.collectAsState()
    val ready by app.art.ready.collectAsState()
    val found by app.lyrics.lyrics.collectAsState()
    var shown by remember { mutableStateOf(ShownTrack.Shown(null, null)) }
    var since by remember { mutableLongStateOf(0L) }
    var lastId by remember { mutableStateOf<TrackId?>(null) }
    val now = android.os.SystemClock.elapsedRealtime()
    if (s.track?.id != lastId) { lastId = s.track?.id; since = now }
    shown = ShownTrack.pick(s.track, shown, ready, since, now)
    val kind = WindowKind.of(win)
    motion.lyricsMs = if (LyricsIn.wide(kind, motion.expand.targetValue > 0.5f)) LyricsIn.WIDE_MS else LyricsIn.MS
    // the tablet split's share the user dragged to, kept per window width (§3.5)
    val prefs = remember { app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE) }
    val shareKey = "split_share_${win.w.toInt()}"
    var picked by remember(shareKey) { mutableStateOf(prefs.getFloat(shareKey, -1f).takeIf { it > 0f }) }
    val share = SplitShare.resolve(kind, win.w, picked)
    val lay = Layout.compute(win, motion.progress, share, s.panels)
    val words = (s.track?.let { found[it.id] } as? LyricsFor.Found)?.lyrics?.takeIf { shown.track?.id == s.track?.id }
    val pos = { s.playback.positionAt(android.os.SystemClock.elapsedRealtime()) }
    val label = com.oneuibook.siren.next.outputLabel(app)
    val d = LocalDensity.current

    BackHandler(enabled = motion.open.targetValue > 0f) { motion.back(kind.split) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        lay.pages?.let { pages(Modifier.place(it)) }
        // (parked in the full window: the grip alone, no band; old user 12-03 "펼치면 핸들만 남아야지. 바는 왜남아")
        lay.band?.takeIf { motion.expand.value < 0.999f }?.let { Box(Modifier.place(it).background(Color.Black)) }

        // the player's pane: everything in it is clipped to it, the mirror included
        // the song info comes up by a swipe where the player is one column; elsewhere the strip brings it
        val swipeUp = !kind.split && kind != WindowKind.PHONE_SIDE && kind != WindowKind.SHORT_SIDE
        val drag = remember { VelocityTracker() }
        // a vertical drag anywhere on the player, the plateau and the strip included (old NowPlaying.onInterceptTouchEvent:
        // the player sees every drag its buttons leave; b30, user "곡 정보 안나온다고" swiped up from the plateau): down
        // closes it, the split's pane too (old closeDragAllowed, b30 "축소 안되고"; not the full window of a split);
        // up raises the song info; with the sheet up, down lowers it. A list or the seek bar that takes the drag keeps it.
        val playerDrag = Modifier.pointerInput(kind) {
            var target: androidx.compose.animation.core.Animatable<Float, *>? = null
            var sign = 1f
            // (the finger's own travel: this box moves with the player under it, so its local positions hardly
            // change and gave no speed; a flick down did not close the player, b25 behaviour check P2)
            var travel = 0f
            detectVerticalDragGestures(
                onDragStart = { target = null; travel = 0f; drag.resetTracking() },
                onDragEnd = {
                    val t = target ?: return@detectVerticalDragGestures
                    val vPx = drag.calculateVelocity().y
                    drag.resetTracking()
                    if (t === motion.open) {
                        // (old: let go past 16 % of the way, or flung down faster than 1400 px/s on a ~2.6 density screen)
                        val close = 1f - motion.open.value > CLOSE_SHARE || vPx > CLOSE_FLING_DP * density
                        motion.run(motion.open, if (close) 0f else 1f)
                    } else motion.release(t, vPx / size.height * sign)
                },
            ) { ch, dy ->
                travel += dy
                drag.addPosition(ch.uptimeMillis, androidx.compose.ui.geometry.Offset(0f, travel))
                if (target == null) {
                    val p = motion.progress
                    target = when {
                        p.sheet > 0f -> motion.sheet.also { sign = -1f }
                        // (swiped up out of the plateau or the strip: the song info under it, old U1 4.6 / user 12-03 21:38)
                        dy < 0 && p.lyrics == 0f && swipeUp -> motion.sheet.also { sign = -1f; motion.info = true }
                        dy > 0 && p.lyrics == 0f && (!kind.split || p.expand <= 0.001f) -> motion.open.also { sign = -1f }
                        else -> null
                    }
                }
                val t = target ?: return@detectVerticalDragGestures
                motion.drag(t, sign * dy / size.height)
            }
        }
        // (the emulator script's reset between its sections: everything shut, the player shut or open)
        Ci.reset = { o -> motion.info = false; motion.run(motion.sheet, 0f); motion.runLyrics(0f); motion.run(motion.expand, 0f); motion.run(motion.open, if (o) 1f else 0f) }
        Ci.state = { "kind=${kind.name} open=${motion.open.value} expand=${motion.expand.value} lyrics=${motion.lyrics.value} sheet=${motion.sheet.value} info=${motion.info} win=${win.w}x${win.h}dp density=${win.density}" }
        Box(Modifier.place(lay.pane).ciMark("pane").let { if (lay.paneR > 0.5f) it.clip(RoundedCornerShape(lay.paneR.dp)) else it.clipToBounds() }.background(Color.Black).then(playerDrag)) {
            val o = lay.pane
            fun Modifier.at(b: LBox) = this.place(b.offset(-o.l, -o.t))
            // the cover's colours under everything: the lyrics' background, and the outer part of a pane wider than the
            // mirror reaches (와이드 폴드 바깥 가로 4:6; §3.2 "바깥쪽 절반은 가사 배경 같은 그라데이션")
            Box(Modifier.fillMaxSize().background(backdrop(s.palette.corners, s.palette.base)))
            // (the cover and its mirror inside the stage: the left half on two columns, b30 "5대5")
            val st = lay.stage?.offset(-o.l, -o.t)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = lay.coverAlpha }.drawWithContent {
                if (st == null) drawContent() else clipRect(st.l.dp.toPx(), st.t.dp.toPx(), st.r.dp.toPx(), st.b.dp.toPx()) { this@drawWithContent.drawContent() }
            }) {
                CoverStage(shown.art, lay.cover.offset(-o.l, -o.t), if (o.t <= 0.5f) win.insets.top else 0f,
                    phone = kind == WindowKind.PHONE, mirror = lay.mirror,
                    pour = lay.pour, pourAt = lay.pourAt.offset(-o.l, -o.t), wash = lay.wash)
            }
            Box(Modifier.at(lay.cover).ciMark("cover"))
            for (g in lay.ghosts) when (g.part) {
                Ghost.Part.COVER -> Box(Modifier.fillMaxSize().graphicsLayer { alpha = g.alpha }) {
                    CoverStage(shown.art, g.box.offset(-o.l, -o.t), 0f, phone = false, coverOnly = true)
                }
                Ghost.Part.CHIPS -> Chips(Modifier.at(g.box).graphicsLayer { alpha = g.alpha }, words?.hasPron == true, s.singOn, false, {}, motion, app) {}
            }
            // the lyrics' own clock: the song's position less the user's shift (Aa > 가사 여기서 시작, 지금 시작)
            val off = s.track?.id?.let { app.lyricOffsets[it] } ?: 0L
            val lpos = { pos() - off }
            val version by app.browse.lyrics.version.collectAsState()
            val style = remember(version) { LyricsStyle.DEFAULT.scaled(app.browse.lyrics.scale()) }
            if (words != null) {
                val pre = remember(words) { LyricsTimeline.shown(words, sing = false, preview = true) }
                val page = remember(words, s.singOn) { LyricsTimeline.shown(words, s.singOn, preview = false) }
                // (old lyricsFade: the preview lifts and fades in the first third, the page comes in only once the cover
                // has mostly gone, rising into its lines; nothing of one shows behind the other)
                val out = LyricsIn.previewOut(maxOf(lay.lyricsAlpha, motion.progress.lyrics))
                if (lay.preview.h > 1f && out < 1f)
                    LyricsPreview(pre, lpos, Modifier.at(lay.preview).ciMark("preview").testTag(TAG_PREVIEW).graphicsLayer {
                        alpha = (1f - out) * (1f - motion.progress.sheet); translationY = -LyricsIn.PREVIEW_LIFT.dp.toPx() * out
                    }.tap { motion.toggleLyrics() }, style)
                val inK = LyricsIn.page(lay.lyricsAlpha)
                if (inK > 0f && lay.lyrics.h > 1f)
                    LyricsPage(page, lpos, { app.spotify.seek(it + off) }, Modifier.at(lay.lyrics).ciMark("lyrics").testTag(TAG_PAGE).graphicsLayer {
                        alpha = inK; translationY = LyricsIn.PAGE_RISE.dp.toPx() * (1f - inK)
                    }, anchor = (lay.lyrics.h * 0.3f).dp, style = style)
            }
            var menu by remember { mutableStateOf(false) }
            val startHere = {
                val t = s.track; val w = words
                if (t != null && w != null) w.lines.firstOrNull { !it.credit && it.startMs > 0 }?.let { app.lyricOffsets[t.id] = pos() - it.startMs }
            }
            if (lay.headerAlpha > 0f) Header(Modifier.at(lay.header).ciMark("header").graphicsLayer { alpha = lay.headerAlpha }, s.track?.title.orEmpty(), s.track?.artist.orEmpty(), actions) { motion.toggleLyrics() }
            if (lay.chipsAlpha > 0f) {
                // "지금 시작" only when the lyrics' recording and the song differ by more than 4.5 s (old rule)
                val dur = s.track?.durationMs ?: 0L
                val nowChip = words != null && words.synced && words.srcDurationMs > 0 && dur > 0 && kotlin.math.abs(words.srcDurationMs - dur) > START_NOW_MS && off == 0L
                Chips(Modifier.at(lay.chips).graphicsLayer { alpha = lay.chipsAlpha }, words?.hasPron == true, s.singOn, nowChip, startHere, motion, app) { menu = !menu }
            }
            if (menu && lay.chipsAlpha > 0.5f) LyricsMenu(Modifier.at(lay.chips.offset(0f, -LyricsMenuH)).padding(bottom = 6.dp), app, words?.synced == true, off != 0L,
                onStartHere = { startHere(); menu = false }, onReset = { s.track?.let { app.lyricOffsets.remove(it.id) }; menu = false })
            if (lay.queueAlpha > 0f) {
                // the phone: the strip grown into the sheet, one dark surface from the strip's top down, the list under it;
                // two columns: the list in the right column, as the lyrics (old panelRect)
                if (lay.wash > 0f) Box(Modifier.at(LBox(lay.pane.l, lay.strip.t, lay.pane.r, lay.pane.b)).graphicsLayer { alpha = lay.wash.coerceIn(0f, 1f) }
                    .background(Color(SHEET_FACE), RoundedCornerShape(topStart = SHEET_R.dp, topEnd = SHEET_R.dp)))
                if (motion.info) SongInfo(Modifier.at(lay.sheetPanel).graphicsLayer { alpha = lay.queueAlpha.coerceIn(0f, 1f) }, app, shown.track ?: s.track) {
                    // (old leaveForPage: the sheet down and the player out of the way of the page that opens)
                    motion.run(motion.sheet, 0f)
                    if (kind.split) motion.run(motion.expand, 0f) else motion.run(motion.open, 0f)
                }
                else Queue(Modifier.at(lay.sheetPanel).graphicsLayer { alpha = lay.queueAlpha.coerceIn(0f, 1f) }, s.upNext,
                    s.context.name.ifEmpty { s.track?.album.orEmpty() }, s.shuffle, s.repeat, actions,
                    toLyrics = if (lay.wash > 0f) null else ({ motion.toggleLyrics() }))
            }
            val line = words?.let { w -> w.lines.getOrNull(w.lineAt(lpos()))?.text }
            val dark = androidx.compose.foundation.isSystemInDarkTheme()
            // the strip under the plateau (old actionPill / wideStrip): where it plays from, and the output
            val shownTrack = shown.track ?: s.track
            val auto = s.context.kind == com.oneuibook.siren.next.state.ContextKind.AUTOPLAY
            val from = stringResource(if (auto) R.string.strip_next_autoplay else R.string.strip_playing_from)
            val outName = label.name.ifEmpty { stringResource(R.string.this_phone) }
            NowStrip(lay.strip.offset(-o.l, -o.t), lay.stripAlpha, lay.stripWide, motion.progress.sheet * lay.raise, shown.art?.cover,
                if (lay.stripWide >= 0.5f) from else "$from · $outName",
                if (auto) s.upNext.firstOrNull()?.let { "${it.title} · ${it.artist}" }.orEmpty() else s.context.name.ifEmpty { shownTrack?.album.orEmpty() },
                if (lay.stripWide >= 0.5f) label.copy(name = outName) else label, dark, { motion.toggleSheet(infoFirst = !swipeUp) }, actions::output)
            Plateau(s.copy(track = shownTrack), lay.plateau.offset(-o.l, -o.t), lay.plateauCompact, motion.progress.sheet * lay.raise, lay.form, label, actions, line,
                dark, lay.formTo, lay.formK, lay.plateauFold)
            // ⋮ at the player's top right (old placeMoreTop)
            if (lay.moreAlpha > 0.01f) Box(Modifier.at(lay.more).ciMark("more").graphicsLayer { alpha = lay.moreAlpha }.tap { actions.more() }, contentAlignment = Alignment.Center) {
                GlyphIcon(Glyph.MORE_V, Color.White, Modifier.size((lay.more.w * 0.5f).dp))
            }
        }
        lay.handle?.let { h ->
            Handle(Modifier.place(h).ciMark("handle"), win, motion, { SplitShare.resolve(kind, win.w, picked) }) { v -> picked = v; prefs.edit().putFloat(shareKey, v).apply() }
        }
    }
}

/** A box in dp from the layout as a modifier: offset and size, in the parent's coordinates. */
fun Modifier.place(b: LBox): Modifier = this.offset(b.l.dp, b.t.dp).requiredSize(b.w.coerceAtLeast(0f).dp, b.h.coerceAtLeast(0f).dp)

/** The lyrics' background: the cover's corner colours over its darkest wash (old lyrics gradient). */
private fun backdrop(corners: List<Int>, base: Int): Brush {
    val c = corners.ifEmpty { listOf(base) }.map { Color(it).copy(alpha = 1f) }
    val dark = Color(base).copy(alpha = 1f)
    return Brush.verticalGradient(listOf(mix(c.first(), dark, 0.45f), mix(c.getOrElse(2) { c.first() }, dark, 0.6f), dark))
}

private fun mix(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k)

/** The lyrics page's title row beside the cover's thumbnail: title, artist, ＋ (⋮ is the player's own); a tap closes the lyrics. */
@Composable
private fun Header(m: Modifier, title: String, artist: String, actions: PlateauActions, onTap: () -> Unit) {
    Row(m.tap(onTap), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // (old: the cover page's title and artist at 0.75: 24 → 18sp, 16.5 → 12.4sp)
            BasicText(title, style = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(artist, style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 12.4.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // (＋ only: the player's one ⋮ has come down beside it, see PlayerLayout.oneColumn)
        GlyphIcon(Glyph.PLUS, Color.White, Modifier.size(40.dp).tap { actions.add() }.padding(10.dp))
    }
}

/** queue · (지금 시작) · Aa · Sing above the compact plateau (Sing only on a song with a pronunciation line). */
@Composable
private fun Chips(m: Modifier, hasPron: Boolean, singOn: Boolean, startNow: Boolean, onStartNow: () -> Unit, motion: PlayerMotion, app: SirenApp, onAa: () -> Unit) {
    // the old lyrics page's buttons (drawSing0): 30dp squircles on the lines' right margin, white 20%, from the right
    // Sing | Aa | 지금 시작 | ☰ (the queue), 8dp apart, just above the small plateau
    Box(m, contentAlignment = Alignment.BottomEnd) {
        Row(Modifier.padding(end = CHIP_END.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconChip(Glyph.LIST, "queue_btn") { motion.openQueue() }
            if (startNow) Chip(stringResource(R.string.lyrics_start_now), false, onClick = onStartNow)
            Chip("Aa", false, square = true, onClick = onAa)
            if (hasPron) Chip("Sing", singOn) { app.toggleSing() }
        }
    }
}

/** Old LYRICS_CHIP_H_DP and its corner (h × 0.32); the row ends 12dp from the pane's edge (old r = w − 12). */
private const val CHIP_H = 30f
private const val CHIP_R = CHIP_H * 0.32f
private const val CHIP_END = 4f

private const val START_NOW_MS = 4500L
private const val LyricsMenuH = 112f

/** Aa: the lyrics' size (Settings > Lyrics, the same value), "가사 여기서 시작" for synced lyrics, and undoing a shift. */
@Composable
private fun LyricsMenu(m: Modifier, app: SirenApp, synced: Boolean, shifted: Boolean, onStartHere: () -> Unit, onReset: () -> Unit) {
    val lp = app.browse.lyrics
    val version by lp.version.collectAsState()
    val scale = remember(version) { lp.scale() }
    Column(m.background(Color(0xF0202024), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicText(stringResource(R.string.lyrics_size), style = TextStyle(color = Color.White, fontSize = 14.sp))
            Chip("A−", false) { lp.setScale(scale - 0.05f) }
            BasicText("${(scale * 100).toInt()}%", style = TextStyle(color = Color.White, fontSize = 14.sp))
            Chip("A+", false) { lp.setScale(scale + 0.05f) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (synced) Chip(stringResource(R.string.lyrics_start_here), false, onClick = onStartHere)
            if (shifted) Chip(stringResource(R.string.lyrics_offset_reset), false, onClick = onReset)
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, square: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(CHIP_R.dp)
    Box(
        Modifier.height(CHIP_H.dp).then(if (square) Modifier.width(CHIP_H.dp) else Modifier).ciMark("chip_" + label)
            .background(if (on) Color(0xEBFFFFFF) else Color(0x33FFFFFF), shape).tap(onClick)
            .then(if (square) Modifier else Modifier.padding(horizontal = 14.dp)),
        contentAlignment = Alignment.Center,
    ) { BasicText(label, style = TextStyle(color = if (on) Color(0xFF1C1C1E) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)) }
}

@Composable
private fun IconChip(g: Glyph, mark: String = "", onClick: () -> Unit) {
    Box(Modifier.size(CHIP_H.dp).then(if (mark.isEmpty()) Modifier else Modifier.ciMark(mark)).background(Color(0x33FFFFFF), RoundedCornerShape(CHIP_R.dp)).tap(onClick), contentAlignment = Alignment.Center) {
        GlyphIcon(g, Color.White, Modifier.size(18.dp))
    }
}

/** The old phone sheet's surface (the strip's dark face, grown) and its top corners. */
private const val SHEET_FACE = 0x6B101014
private const val SHEET_R = 24f

/**
 * The queue under the strip, as the old queueList: "계속 재생" with where it plays from (24dp in), then the songs, each
 * 44dp art (radius 7), title 15sp medium, artist 13sp at 60%, rows 14dp in and 16dp from the sheet's sides.
 */
@Composable
private fun Queue(
    m: Modifier, rows: List<com.oneuibook.siren.next.state.Track>, from: String, shuffle: Boolean,
    repeat: com.oneuibook.siren.next.state.RepeatMode, actions: PlateauActions, toLyrics: (() -> Unit)?,
) {
    Column(m.verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 16.dp)) {
        // (old loadQueue: a row of wide capsules, shuffle and repeat, and beside the cover the way over to the lyrics)
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val one = repeat == com.oneuibook.siren.next.state.RepeatMode.ONE
            Toggle(Glyph.SHUFFLE, shuffle, Modifier.weight(1f)) { actions.shuffle() }
            Toggle(if (one) Glyph.REPEAT_ONE else Glyph.REPEAT, repeat != com.oneuibook.siren.next.state.RepeatMode.OFF, Modifier.weight(1f)) { actions.repeat() }
            if (toLyrics != null) Toggle(Glyph.LYRICS, false, Modifier.weight(1f), onClick = toLyrics)
        }
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, top = 2.dp, end = 20.dp, bottom = 10.dp)) {
            BasicText(stringResource(R.string.continue_playing), style = TextStyle(color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Bold))
            if (from.isNotEmpty()) BasicText(from, style = TextStyle(color = Color(0x99FFFFFF), fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (rows.isEmpty()) BasicText(stringResource(R.string.queue_empty), Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            style = TextStyle(color = Color(0x99FFFFFF), fontSize = 14.sp))
        for (t in rows) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            com.oneuibook.siren.next.browse.Art(t.artUrl, Modifier.size(44.dp), RoundedCornerShape(7.dp), px = 132)
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                BasicText(t.title, style = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(t.artist, style = TextStyle(color = Color(0x99FFFFFF), fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Old queue toggle: a 36dp capsule, white 16 % (on: white 90 % with dark ink), a 20dp glyph. */
@Composable
private fun Toggle(g: Glyph, on: Boolean, m: Modifier, onClick: () -> Unit) {
    Box(m.height(36.dp).background(if (on) Color(0xE6FFFFFF) else Color(0x29FFFFFF), RoundedCornerShape(50)).tap(onClick),
        contentAlignment = Alignment.Center) { GlyphIcon(g, if (on) Color(0xFF1C1C1E) else Color.White, Modifier.size(20.dp)) }
}

/**
 * The grip on the split's band: dragged left the player covers the pages (Progress.expand), let go it settles. On a
 * tablet the band first moves the split (remembered), and covers the pages past the largest share (§3.5).
 */
@Composable
private fun Handle(m: Modifier, win: WindowSpec, motion: PlayerMotion, share: () -> Float, onShare: (Float) -> Unit) {
    val v = remember { VelocityTracker() }
    // the grip swells under a finger and settles back (old SplitHandle.press, "클로드 안드앱 핸들 움직임")
    var held by remember { mutableStateOf(false) }
    val k by androidx.compose.animation.core.animateFloatAsState(if (held) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f), label = "grip")
    val parked = motion.expand.value >= 0.999f
    Box(
        m.then(if (parked) Modifier.systemGestureExclusion() else Modifier)
        .pointerInput(win) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                held = true
                do { val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial) } while (e.changes.any { it.pressed })
                held = false
            }
        }
        .pointerInput(win) {
            // (the finger's own travel: the handle moves with the band under it)
            var travel = 0f
            detectHorizontalDragGestures(
                onDragStart = { travel = 0f; v.resetTracking() },
                onDragEnd = {
                    val vx = v.calculateVelocity().x / density
                    if (motion.expand.value > 0f) motion.release(motion.expand, -vx / win.w)
                    // (b19 item 6, old app: dragged to the right end the player leaves; the pages take the whole window and
                    // the music bar comes back)
                    else if (motion.open.value < 1f) motion.release(motion.open, -vx / (win.w * SplitShare.closeSpan(share())))
                    v.resetTracking()
                },
            ) { ch, dx ->
                travel += dx
                v.addPosition(ch.uptimeMillis, androidx.compose.ui.geometry.Offset(travel, 0f))
                val kind = WindowKind.of(win)
                val d = dx / density
                // past the smallest share (the 폴드 울트라: at once, it keeps 5:5) a drag to the right closes the player
                if (motion.expand.value <= 0f && (motion.open.value < 1f || (d > 0f && SplitShare.atMin(kind, win.w, share())))) {
                    motion.drag(motion.open, -d / (win.w * SplitShare.closeSpan(share())))
                    return@detectHorizontalDragGestures
                }
                // the band travels from its place to the window's left edge over the whole expand
                val lay = Layout.compute(win, motion.progress.copy(expand = 0f), share())
                val span = lay.band?.l ?: (win.w / 2f)
                val (next, de) = SplitShare.drag(kind, win.w, share(), motion.expand.value, d, span)
                if (next != share()) onShare(next)
                if (de != 0f) motion.drag(motion.expand, de)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        // resting on the band a 4 x 24dp pill at half white; parked over the player (no band under it) 5 x 36 at 0.85
        // with a dark rim so a light cover does not hide it (old user 12-03 "있는데 눈에 안보이는듯"); held 6 x 48, nearly white
        val kk = k.coerceIn(0f, 1.2f)
        val len = (if (parked) 36f else 24f) + 24f * kk
        val gw = (if (parked) 5f else 4f) + 2f * kk
        val rest = if (parked) 0.85f else 0.5f
        val a = rest + (0.9f - rest).coerceAtLeast(0f) * kk.coerceIn(0f, 1f)
        if (parked) Box(Modifier.size((gw + 3f).dp, (len + 3f).dp).background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(((gw + 3f) / 2f).dp)))
        Box(Modifier.size(gw.dp, len.dp).background(Color.White.copy(alpha = a), RoundedCornerShape((gw / 2f).dp)))
    }
}

/** The lyrics preview's and page's tags (the behaviour check reads which is on screen while the lyrics open). */
internal const val TAG_PREVIEW = "lyrics_preview"
internal const val TAG_PAGE = "lyrics_page"

/** Old close by dragging down: past this share of the way, or flung down faster than this (dp/s; old 1400 px/s at ~2.6). */
private const val CLOSE_SHARE = 0.16f
private const val CLOSE_FLING_DP = 540f
