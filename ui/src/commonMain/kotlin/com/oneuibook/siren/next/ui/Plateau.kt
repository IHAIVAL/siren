package com.oneuibook.siren.next.ui

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.mark
import com.oneuibook.siren.next.browse.keyStep
import com.oneuibook.siren.next.ci.ciMark
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.layout.TitleFlow
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

/** What the plateau's buttons do. */
interface PlateauActions {
    fun toggle()
    fun next()
    fun previous()
    /** The song before, from anywhere in this one: a swipe on the cover ([previous], ⏮, goes to its start first). */
    fun previousSong() = previous()
    fun seek(ms: Long)
    fun shuffle()
    fun repeat()
    fun add()
    fun more()
    fun output()
    /** The quality line was tapped: the sound popover (old audioInfoSheet). */
    fun quality() {}
    /** The artist line was tapped: the artist's page (old goArtist; diff item 37); [none]: there is none ([com.oneuibook.siren.next.browse.SongPages]). */
    fun artist(none: () -> Unit) = none()
    /** The title was tapped: its album's page, or [none]. */
    fun album(none: () -> Unit) = none()
    /** The queue button left of ＋ (the 재생 중 strip off, now-playing bar §1): the queue. */
    fun queue() {}
    /** The one row's button of the panel beside the pages. */
    fun panel() {}
    /** The one row's lyrics button ([com.oneuibook.siren.next.layout.Classic.Form.LINE]). */
    fun lyrics() {}
    /** 3.6.4: the volume bar's level, 0–1, or -1 where there is none ([com.oneuibook.siren.next.playback.PlayerVolume]). */
    fun volume(): Float = -1f
    /** 3.6.4: the volume bar set to [v] (0–1); [done]: the finger let go. */
    fun setVolume(v: Float, done: Boolean) {}
}

/** The output's label on the compact plateau (§4: name and icon of where the sound is now). */
data class OutputLabel(val name: String, val glyph: Glyph)

/**
 * Where the plateau is and what form its rows have: read as they are laid out and drawn, so a movement composes nothing for them
 * (docs/STUTTER_ROUND3_PLAN.md U1). [box] is its place from the layout (dp, the parent's coordinates); [sheet] its form
 * (Progress.sheet).
 */
data class PlateauAt(
    val box: LBox, val sheet: Float = 0f, val form: PlateauRows.Form = PlateauRows.Form(),
    val formTo: PlateauRows.Form = form, val formK: Float = 0f, val fold: Float = 0f,
    /** 1: the small plateau (no title rows; PlayerLayout.plateauCompact, the tablet's panes). */
    val compact: Float = 0f,
    /** 1: that one in a column a phone wide, ＋ and ⏯ alone (PlayerLayout.plateauNarrow, the tablet's 1:1:1). */
    val narrow: Float = 0f,
    /** How much of the output's name is read beside the card, on the 재생 중 strip, 0 to 1 ([stripNamed]). */
    val named: Float = 0f,
) {
    /** How far the card is folded to the music bar's row. */
    val folded: Float get() = fold.coerceIn(0f, 1f)
    /** A number [of] the one row's form, between its two forms as far as it is from the one to the other. */
    fun line(of: (PlateauRows.Form) -> Float): Float = com.oneuibook.siren.next.layout.lerp(of(form), of(formTo), formK.coerceIn(0f, 1f))

    /** (3.6.0, user 12-20 "플래토 끄면 좌우폭 더 넓게": with no face the rows reach 16dp from the pane's edge; folded, the music bar's own) */
    fun rows(bare: Boolean): PlateauRows.Rows =
        PlateauRows.of(box.w, sheet, form, formTo, formK, fold, compact, narrow).let { if (!bare) it else PlateauRows.widen(it, box.w, 1f - folded) }
}

/** The plateau standing still. */
@Composable
fun Plateau(
    s: PlayerState, box: LBox, sheet: Float, form: PlateauRows.Form, output: OutputLabel, actions: PlateauActions, dark: Boolean = isSystemInDarkTheme(),
    compact: Float = 0f, narrow: Float = 0f,
    face: Boolean = true, glow: Boolean = true, accent: Color = Color(com.oneuibook.siren.next.settings.AppPrefs.ACCENT_DEFAULT), named: Float = 0f,
    ground: @Composable () -> Unit = {},
) = Plateau(s, { PlateauAt(box, sheet, form, compact = compact, narrow = narrow, named = named) }, output, actions, dark, face = face, glow = glow, accent = accent, ground = ground)

/**
 * The plateau (§3.1): one composable for the full and raised forms (b67: the lyrics page has the full one too). The rows inside
 * come from [PlateauRows], so every frame of a movement is drawn from the same function.
 */
@Composable
fun Plateau(
    s: PlayerState,
    at: () -> PlateauAt,
    output: OutputLabel,
    actions: PlateauActions,
    dark: Boolean = isSystemInDarkTheme(),
    /** The cover, tiny and blurred ([washOf]): the folded card's face, old FoldBar. */
    foldWash: androidx.compose.ui.graphics.ImageBitmap? = null,
    /** A tap on the folded card (0.0.7 feedback 16: it closes the lyrics, back to the player). */
    onFoldTap: (() -> Unit)? = null,
    /**
     * The card's surface (glass, cover glow, rim; now-playing bar §3, user's card 12-20 02:40 KST "가: 판만 끔"): off, the
     * rows stay where they are over the mirror, white with the lyric preview's letter shadow, in either theme.
     */
    face: Boolean = true,
    /** 3.6.3: the face's cover-colour lights ([glowFace]); off, the plain card (Looks.plateauGlow). */
    glow: Boolean = true,
    /** Drawn inside the card under its glow (old drawPlateauLyricsBg: the player's background and mirror at its place). */
    /** The played part, the wave, the thumb, ＋'s ✓ ([PlayerAccent], Settings > 화면 > 강조 색상). */
    accent: Color = Color(com.oneuibook.siren.next.settings.AppPrefs.ACCENT_DEFAULT),
    /** The rows stand on nothing of their own: white, with the preview's shadow. Not so on a glass the caller has drawn under them. */
    bare: Boolean = !face,
    /** The one row's small cover, drawn into its place, and which of its panels is open. */
    cover: (@Composable (Modifier) -> Unit)? = null,
    panel: com.oneuibook.siren.next.state.Panel? = null,
    /** The panel beside the pages is open, with that in it or the cover. */
    aside: Boolean = false,
    /** The song a slide of the cover is bringing in: the title and the artist's name turn to it as the slide starts. */
    lead: com.oneuibook.siren.next.state.Track? = null,
    /** The player it is in is on its way out of the music bar, or back ([pictureWhile]). */
    moves: () -> Boolean = { false },
    ground: @Composable () -> Unit = {},
) {
    val there by live { at().box.let { it.w > 1f && it.h > 1f } }
    if (!there) return
    val words = songWords(lead ?: s.track)
    // the light theme: the old ink colour for text and buttons, a light face (old Ui.INK, plateauSolid); folded to the
    // music bar on a phone on its side, white on its dark face in either theme (old FoldBar); no face: white
    val fk = { at().folded }
    val fg = { androidx.compose.ui.graphics.lerp(if (dark || bare) Color.White else Color(INK), Color.White, fk()) }
    // (the card moved alone has the same rows: they are not worked out for its place, nor asked for it)
    val shape by live { at().let { it.copy(box = LBox(0f, 0f, it.box.w, it.box.h), named = 0f) } }
    val rows by live { shape.rows(bare) }
    val playing = s.playback.playing
    // (0.0.15 frame report A, "plateau.face" redrawn and the plateau composed again every frame: the clock is read only
    // where it is drawn, the bar every frame in a layer of its own, the face's glow at about 30 frames a second in its
    // own layer; the composition reads the whole seconds alone)
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var glowNow by remember { mutableLongStateOf(now) }
    val unseen by androidx.compose.runtime.rememberUpdatedState(LocalUnseen.current)
    LaunchedEffect(playing) {
        now = SystemClock.elapsedRealtime(); glowNow = now
        fun tick() {
            now = SystemClock.elapsedRealtime()
            if (now - glowNow >= GLOW_FRAME_MS) glowNow = now
        }
        if (playing) androidx.compose.runtime.snapshotFlow { unseen() }.collectLatest { off ->
            // (nobody sees it: a look a second, so it is all but right already in the first frame that is seen again)
            while (off) { withFrameMillis { tick() }; kotlinx.coroutines.delay(UNSEEN_LOOK_MS) }
            while (true) withFrameMillis { tick() }
        }
    }
    val waveK by animateFloatAsState(if (playing) 1f else 0f, tween(260), label = "wave")
    // (2.8.0 plan §4: while a cover change runs, the glow's colours cross over in its time, in step with the stage;
    // else its own PAL_BLEND_MS)
    val blendMs = ArtChange.blendMs(PAL_BLEND_MS)
    val corners = s.palette.corners.map { animateColorAsState(Color(it), tween(blendMs, easing = PlayerMotion.EASE), label = "glow").value }
    val dur = s.track?.durationMs ?: 0L
    val durNow = androidx.compose.runtime.rememberUpdatedState(dur)
    var scrub by remember { mutableStateOf<Float?>(null) }
    val pos by remember(s.playback) { computedStateOf { s.playback.positionAt(now) / 1000L * 1000L } }
    // (read while drawing only)
    val frac = { scrub ?: if (dur > 0) (s.playback.positionAt(now).toFloat() / dur).coerceIn(0f, 1f) else 0f }
    val glowClock = remember { GlowClock() }
    val densityNow = density()
    val foldTap = androidx.compose.runtime.rememberUpdatedState(onFoldTap)
    // (one row: the output is its icon alone, and a tap beside the buttons is the row's, as the folded card's)
    val line by live { shape.form.kind == com.oneuibook.siren.next.layout.Classic.Form.LINE }
    val rowNow = androidx.compose.runtime.rememberUpdatedState({ fk() > 0.5f || line })
    // (the folded card is a small player: all of it brings the whole one back, its names too)
    val named = { act: (() -> Unit) -> Unit, none: () -> Unit -> if (fk() > 0.5f && !line) none() else act(none) }
    val beside = remember { { if (rowNow.value()) foldTap.value?.invoke(); Unit } }

    Box(
        Modifier.goes { at().box }.ciMark("plateau")
            // the plateau takes its touches (none reach the cover); folded, a tap is the folded card's
            .pointerInput(Unit) { stillTap { beside() } },
    ) {
        // (the card's face: the whole box, but for the raised block, where it starts under the lyric line: rows.face)
        val face0 = { rows.face.coerceIn(0f, shape.box.h - 1f) }
        val faceShape = remember(face0) { FaceShape(face0, PLATEAU_R) }
        // (§3: no surface, no ground of its own either: what is behind the card shows as it is)
        if (face) Box(Modifier.fillMaxSize().clip(faceShape)) { ground() }
        Canvas(Modifier.fillMaxSize().ciMark("plateau_face").testTag(TAG_FACE).semantics { set(FaceTop, face0()) }.clip(faceShape).graphicsLayer { }) {
          inset(0f, face0().dp.toPx(), 0f, 0f) {
            val fk = fk()
            val ft = com.oneuibook.siren.next.ci.FrameStats.begin("plateau.face")
            if (face) {
                val t = glowClock.at(glowNow, playing)
                glowFace(corners, t, dark, lights = glow)
                val r = PLATEAU_R.dp.toPx()
                drawRoundRect(Color(RIM).let { it.copy(alpha = it.alpha * (1f - fk)) }, cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()),
                    topLeft = Offset(0.5f.dp.toPx(), 0.5f.dp.toPx()), size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()))
            }
            // (old FoldBar.onDraw: the cover's wash, the middle band of it at the bar's shape, under 42 % of near black; no
            // cover: 1C1C1F; the time played tinted in the accent from the left, 18 % (22 in the dark theme))
            if (fk > 0.004f) {
                if (foldWash != null) {
                    val bandH = maxOf(1, (foldWash.width * size.height / maxOf(1f, size.width)).toInt())
                    val y0 = maxOf(0, (foldWash.height - bandH) / 2)
                    drawImage(foldWash, androidx.compose.ui.unit.IntOffset(0, y0),
                        androidx.compose.ui.unit.IntSize(foldWash.width, minOf(foldWash.height - y0, bandH)),
                        dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), alpha = fk)
                    drawRect(Color(0xFF101012).copy(alpha = 0.42f * fk))
                } else drawRect(Color(0xFF1C1C1F).copy(alpha = fk))
                val fr = frac()
                if (fr > 0.002f) drawRect(accent.copy(alpha = (if (dark) 0.22f else 0.18f) * fk), size = Size(size.width * fr, size.height))
            }
            com.oneuibook.siren.next.ci.FrameStats.end("plateau.face", ft)
          }
        }
        // (each of these as it is now, asked where it is laid out or drawn)
        val bar = { rows[Part.BAR] }
        // (§1, the strip off: the output at the artist's line's right end; the artist's name ends 8dp before it, "…")
        val deviceItem = { rows[Part.DEVICE] }
        val deviceName = output.name.ifEmpty { stringResource(R.string.this_phone) }
        val deviceMeasurer = rememberTextMeasurer()
        val deviceSp by live { deviceItem().let { if (it.sp <= 0f) 0f else it.textSp } }
        val deviceLayout = remember(deviceName, deviceSp, deviceMeasurer) {
            if (deviceSp <= 0f) null else deviceMeasurer.measure(deviceName, TextStyle(fontSize = deviceSp.sp), maxLines = 1)
        }
        val deviceW = {
            val d = deviceItem()
            if (d.alpha > 0.01f && deviceLayout != null) minOf(d.box.w, deviceLayout.size.width * d.scale / densityNow + OutputChipLook.iconOf(d.box.h) + OutputChipLook.GAP) else 0f
        }
        // (b68 item 4, user "그걸로 하고": the wave kept low under the artist's name only, WaveLift)
        val artistItem by live {
            val a = rows[Part.ARTIST]; val d = deviceItem(); val w = deviceW()
            if (w <= 0f || !OutputChipLook.sameRow(a.box, d.box)) a
            else a.copy(box = LBox(a.box.l, a.box.t, maxOf(a.box.l + 1f, minOf(a.box.r, d.box.r - w - OutputChipLook.ARTIST_GAP)), a.box.b))
        }
        val artistText = words.artist
        val nameMeasurer = rememberTextMeasurer()
        val nameSp by live { artistItem.let { if (it.sp <= 0f) 0f else it.textSp } }
        val nameWhole = remember(artistText, nameSp, nameMeasurer) {
            if (artistText.isEmpty() || nameSp <= 0f) null else nameMeasurer.measure(artistText, TextStyle(fontSize = nameSp.sp), maxLines = 1)
        }
        // (cut in its room only where it does not fit it: the room changes every frame of a movement)
        val nameLayout by live {
            val room = maxOf(1, (artistItem.box.w * densityNow / artistItem.scale).toInt())
            if (nameWhole == null || nameWhole.size.width <= room) nameWhole else nameMeasurer.measure(artistText, TextStyle(fontSize = nameSp.sp), maxLines = 1,
                overflow = TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = room))
        }
        // (now-playing bar §2: with the wave off there is nothing to keep low under the name)
        val waveOn = com.oneuibook.siren.next.settings.Looks.wave
        val nameLift by live {
            val artist = artistItem
            val lift = nameLayout?.takeIf { waveOn && artist.alpha > 0.01f }?.let { tl ->
                val d = densityNow / artist.scale
                val textW = if (tl.hasVisualOverflow) artist.box.w else minOf(artist.box.w, tl.size.width / d)
                val h = tl.size.height / d
                val base = tl.firstBaseline / d
                WaveLift.of(artist.box, textW, h, base, bar().box, densityNow)
            }
            // (§1: the wave kept low under the output's name on that line too)
            val dw = deviceW()
            val dl = deviceLayout?.takeIf { waveOn && dw > 0f }?.let { tl ->
                val device = deviceItem()
                val db = device.box
                val d = densityNow / device.scale
                WaveLift.of(LBox(db.r - dw, db.t, db.r, db.b), dw, tl.size.height / d, tl.firstBaseline / d, bar().box, densityNow)
            }
            listOfNotNull(lift, dl).reduceOrNull { a, b -> a.and(b) }
        }
        val seekName = stringResource(R.string.a11y_seek)
        // (how far it is for a screen reader: told now and then, and never read by what is drawn)
        var told by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(s.track?.id, dur) {
            while (true) {
                untilSeen { unseen() }
                withFrameMillis { told = Snapshot.withoutReadObservation { frac() } }
                kotlinx.coroutines.delay(TOLD_MS)
            }
        }
        @Composable fun SeekPart() = Canvas(Modifier.goes { bar().box }.ciMark("seek").semantics {
                contentDescription = seekName
                if (durNow.value > 0) {
                    progressBarRangeInfo = ProgressBarRangeInfo(told, 0f..1f, 19)
                    stateDescription = com.oneuibook.siren.next.browse.AlbumHead.length((told * durNow.value).toLong())
                    setProgress { x -> told = x.coerceIn(0f, 1f); actions.seek((told * durNow.value).toLong()); true }
                }
            }.keyStep(Mark.PLAYER_PILL) { way ->
                val all = durNow.value
                if (all > 0) actions.seek(((frac() * all).toLong() + way * KEY_SEEK_MS).coerceIn(0L, all.toLong()))
            }.graphicsLayer { alpha = bar().alpha }
            .pointerInput(dur) {
                if (dur <= 0) return@pointerInput
                detectTapGestures { o -> actions.seek((o.x / size.width * dur).toLong()) }
            }
            // (audit 12-25 PLAYER2-1: a finger's pull is the song's it began on. Another song ends it and the thumb is the
            // new one's; a length that comes later, or is put right, does not. Whatever ends it, no thumb is left behind:
            // it stood where the finger had been, over every song after)
            .pointerInput(s.track?.id) {
                try {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> if (durNow.value > 0) scrub = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { scrub?.let { actions.seek((it * durNow.value).toLong()) }; scrub = null },
                        onDragCancel = { scrub = null },
                    ) { ch, _ -> if (durNow.value > 0) scrub = (ch.position.x / size.width).coerceIn(0f, 1f) }
                } finally { scrub = null }
            }) {
            if (line) thickBar(frac(), PlateauRows.LINE_THICK, scrub != null, accent, if (!bare) Color(TRACK) else Color.White.copy(alpha = BareInk.TRACK), SeekWave.k(rows.wave, waveK, scrub != null, waveOn), now)
            else seekBar(frac(), SeekWave.k(rows.wave, waveK, scrub != null, waveOn), now, scrub != null, nameLift, accent,
                if (!bare) Color(TRACK) else Color.White.copy(alpha = BareInk.TRACK))
        }
        // (3.6.0 item 5: with the face off the letters are white over the cover in either theme: the dark theme's shadow,
        // the faint inks raised (BareInk), the rainbow on its dark-ground basis)
        val darkGround = dark || bare
        val shadow = if (darkGround) Shadow(Color(0x66000000), blurRadius = 5f * density()) else Shadow.None
        // (b83 item 1: the raised block has the quality on the artist's row, right after the name, dimmer; the name keeps
        // its room and the quality is shortened first, or left out when under QUALITY_MIN dp is left. 3.6.0: its own part,
        // QUALITY_NAME, that fades in there while the row's QUALITY fades out on its row: nothing crosses the name)
        val qualityItem = { rows[Part.QUALITY] }
        val elsewhere = s.output.elsewhere
        val artistShown by live {
            val a = artistItem; val name = nameLayout
            if (rows[Part.QUALITY_NAME].alpha <= 0.01f || name == null) a else {
                // (on a remote the name leaves the quality's mark its room)
                val most = if (!elsewhere) a.box.w
                    else a.box.w - PlateauRows.QUALITY_GAP - minOf(PlateauRows.QUALITY_REMOTE, a.box.w * PlateauRows.QUALITY_REMOTE_SHARE)
                val textW = if (name.hasVisualOverflow) most else minOf(most, name.size.width * a.scale / densityNow)
                a.copy(box = LBox(a.box.l, a.box.t, a.box.l + textW + 1f, a.box.b))
            }
        }
        // (old FoldBar: its second line, the time too, at 70 %)
        val small = { fg().copy(alpha = (if (!bare) 0.6f else BareInk.SMALL) + 0.1f * fk()) }
        // (2.0.1: on the light plateau the quality line is as dark as the artist line, it was as faint as the times)
        val qualityInk = { if (darkGround) small() else fg().copy(alpha = maxOf(small().alpha, 0.7f)) }
        val qualityNameShown by live {
            val q = rows[Part.QUALITY_NAME]; val a = artistItem
            val l = artistShown.box.r + PlateauRows.QUALITY_GAP
            if (q.alpha <= 0.01f || !elsewhere && a.box.r - l < PlateauRows.QUALITY_MIN) q.copy(alpha = 0f)
            else q.copy(box = LBox(l, a.box.t, a.box.r, a.box.b))
        }
        // (b105 item 10, user "재생처 표시 글자로 하지 말고 걍 로고로 하면 되잖아": where the song plays from is the
        // service's round mark at the line's head, its name only for TalkBack)
        val rainbow = com.oneuibook.siren.next.settings.Looks.rainbow; val hiRes = QualityLook.hiRes(Quality.of(s))
        val qualityLook = { QualityLine(rainbow, hiRes, fg().copy(alpha = 0.85f), if (darkGround) 0f else 1f - fk()) }
        val qualityFrom = playingFrom(s)
        // (another device plays and this one is its remote: its mark at the line's head, and the device's name where nothing
        // else on the player says it, user 12-25 "출력 디바이스 음질줄에 왜 또나오는거더라": the strip, or with the strip off
        // the artist's line, whose right end it is on the full card; one row has the output's icon alone)
        // (by the one name the whole player has for it, [output]'s: user 12-27 "저 상태에서는 기기 표시 이상하네", "메인에선 로갈리로 잘 나오는데")
        val playsAt = if (s.output.name.isBlank()) "" else output.name
        val qualityRemote = if (s.output.elsewhere) stringResource(R.string.quality_remote, playsAt) else null
        val byApp = stringResource(R.string.quality_by_app)
        val named = { at().named }
        // (one row: another device's name after the figures, a word of its own in the accent, [AwayName])
        val onCard = { if (line || shape.form.bare) 1f else named() }
        fun qualitySteps(here: Boolean) = if (s.output.remote) Quality.remoteLine(if (line) s.copy(bpm = null) else s, byApp, here, playsAt) else if (line) Quality.figures(s) else Quality.line(s)
        fun PlateauRows.Item.turned(elsewhereK: Float) = if (elsewhere) copy(alpha = alpha * NameOnce.alpha(elsewhereK)) else this
        val qualityBadge = if (QualityBadge.wired && !s.output.remote) stringResource(R.string.wired_lossless) else null
        @Composable fun QualityPart() {
        // (the two never show at once: one is gone in the first 40 % of a movement, the other comes in the last 40 %)
        val onRow by live { NameOnce.here(onCard()) }
        val away = line && qualityRemote != null && playsAt.isNotEmpty()
        val steps = qualitySteps(onRow)
        val split = if (!away) null else AwayName.split(rememberTextMeasurer(), steps, qualityItem().let { it.box.w to it.sp }, Quality.source(s) != null, densityNow)
        FitLabel(split?.steps ?: steps, { qualityItem().turned(onCard()) }, qualityInk, shadow, center = { if (line) 0f else 1f - shape.compact }, onClick = actions::quality,
            moving = rainbow || hiRes, look = qualityLook, logo = Quality.source(s), logoName = qualityFrom, remote = qualityRemote.takeIf { !away }, badge = qualityBadge)
        // (over the quality's own room for a finger)
        if (split != null) AwayName(playsAt, output.glyph, split.at, { qualityItem() }, { AwayName.ink(accent, darkGround) }, small, shadow, actions::output)
        // (it goes and comes with the name before it: its place is where that name ends)
        val byName by live { NameOnce.here(named()) }
        FitLabel(qualitySteps(byName), { qualityNameShown.turned(named()) }, { fg().copy(alpha = 0.5f) }, shadow, center = { 0f }, onClick = actions::quality,
            moving = rainbow || hiRes, look = qualityLook, logo = Quality.source(s), logoName = qualityFrom, remote = qualityRemote, badge = qualityBadge, words = words)
        }
        // (the bar, whose wave moves by itself, under the rows and not one of their picture)
        if (!bare) SeekPart()
        @Composable fun RowsPart() {
        val titleText = words.title
        // (to the page behind them, by their whole lines; on one row by the letters alone: beside those, and where there is no page, a tap is the row's)
        Label(titleText, { rows[Part.TITLE] }, fg, shadow, bold = true, mark = "title", flow = true, words = words, onTap = { named(actions::album, beside) }, goes = R.string.go_album, touch = { w -> NameTouch.title(rows, if (rowNow.value()) w else null) })
        val nameW = { nameLayout?.let { if (it.hasVisualOverflow) artistShown.box.w else it.size.width * artistShown.scale / densityNow } ?: 0f }
        Label(artistText, { artistShown }, { fg().copy(alpha = if (!bare) 0.7f else BareInk.ARTIST) }, shadow, mark = "artist", onTap = { named(actions::artist, beside) }, goes = R.string.go_artist, words = words, touch = { NameTouch.artist(rows, artistShown.box, if (rowNow.value()) nameW() else null) })
        // (old elapsed / remain: Ui.medium)
        // (one row with its short bar: both times against the bar's ends)
        val wide by live { line && shape.line { if (it.line == PlateauRows.Line.SHORT) 1f else 0f } >= 0.5f }
        Label(time(pos), { rows[Part.ELAPSED] }, small, shadow, align = if (wide) TextAlign.End else TextAlign.Start, weight = FontWeight.Medium)
        // (old FoldBar's time: Ui.regular)
        // (Settings > 재생 > 남은 시간 대신 전체 길이, old showTotal; the folded card keeps the time left, as old FoldBar)
        val asRow by live { fk() > 0.5f }
        val total = com.oneuibook.siren.next.settings.Looks.showTotal && !asRow
        // (one row: the whole length always, its middle under the speaker's)
        val end = com.oneuibook.siren.next.settings.Looks.endTime(dur, pos, ::time, total)
        Label(if (line) time(dur) else end, { rows[Part.REMAIN] }, small, shadow, align = if (wide) TextAlign.Start else if (line) TextAlign.Center else TextAlign.End, weight = if (asRow) FontWeight.Normal else FontWeight.Medium)
        if (!bare) QualityPart()
        val on = fg
        // (3.6.0, user 12-20 "제목줄이랑 위아래도 안맞지 않나?": ＋ and the queue button stand on the title's letters'
        // middle, not its line's: a title with Japanese or Korean in it is laid on that font's taller line and its letters
        // sit ~2dp under the line's middle at 24sp, where ＋ stood)
        val titleSp by live { rows[Part.TITLE].textSp }
        val titleMeasurer = rememberTextMeasurer()
        val dens = LocalDensity.current
        val inkDrop = remember(titleText, titleSp, dens, titleMeasurer) { TitleInk.drop(titleMeasurer, titleText, titleSp, dens) }
        fun onTitle(it: PlateauRows.Item): PlateauRows.Item {
            val b = it.box
            val title = rows[Part.TITLE]
            val t = title.box
            // (only a button on the title's own row: the raised block's ＋ stands on the row of ⏯ under the title's middle)
            // (nor in the wide row, where they stand level with the five; between the two as far as it is)
            val own = if (line) 1f - shape.line { f -> if (f.line == PlateauRows.Line.SHORT) 1f else 0f } else if (kotlin.math.abs(b.cy - t.cy) > t.h / 4) 0f else 1f
            return if (own <= 0f) it else it.copy(box = b.offset(0f, own * inkDrop * title.scale * title.alpha.coerceIn(0f, 1f)))
        }
        if (line) {
            fun ink(p: com.oneuibook.siren.next.state.Panel) = if (panel == p) ({ Color.White }) else fg
            if (cover != null) cover(Modifier.goes { rows[Part.COVER].box }.graphicsLayer { alpha = rows[Part.COVER].alpha })
            Button({ onTitle(rows[Part.MORE]) }, Glyph.MORE_V, fg, 1f, R.string.a11y_more, actions::more)
            Button({ onTitle(rows[Part.WORDS]) }, Glyph.LYRICS, ink(com.oneuibook.siren.next.state.Panel.LYRICS), 1f, R.string.set_lyrics, actions::lyrics,
                under = accent.takeIf { panel == com.oneuibook.siren.next.state.Panel.LYRICS }, isOn = panel == com.oneuibook.siren.next.state.Panel.LYRICS)
            Button({ onTitle(rows[Part.QUEUE]) }, Glyph.LIST, ink(com.oneuibook.siren.next.state.Panel.QUEUE), 1f, R.string.lyrics_queue, actions::queue,
                under = accent.takeIf { panel == com.oneuibook.siren.next.state.Panel.QUEUE }, isOn = panel == com.oneuibook.siren.next.state.Panel.QUEUE)
            // (lit while the panel is open, and the lyrics' or the queue's with it while that lies over the cover there: each says what it puts out)
            Button({ onTitle(rows[Part.PANEL]) }, if (aside) Glyph.PANEL_ON else Glyph.PANEL, if (aside) ({ Color.White }) else fg, 1f, R.string.a11y_side_panel, actions::panel,
                under = accent.takeIf { aside }, isOn = aside)
            Button({ onTitle(deviceItem()) }, output.glyph, fg, 1f, R.string.this_phone, actions::output, named = deviceName, at = "device")
        } else OutputChip(output, { deviceItem().let { it.copy(box = LBox(maxOf(it.box.l, it.box.r - deviceW()), it.box.t, it.box.r, it.box.b)) } },
            small, shadow, actions::output)
        Actions({ onTitle(rows[Part.ACTIONS]) }, s.track?.appLiked == true, fg, actions, accent)
        // (§1, the strip off: the queue button left of ＋, the lyrics page's queue button's glyph)
        if (!line) Button({ onTitle(rows[Part.QUEUE]) }, Glyph.LIST, fg, 1f, R.string.lyrics_queue, actions::queue)
        val off = { fg().copy(alpha = if (!bare) 0.38f else BareInk.OFF) }
        Button({ rows[Part.SHUFFLE] }, Glyph.SHUFFLE, if (s.shuffle) on else off, if (s.shuffle) PlateauRows.ON_SCALE else 1f, R.string.a11y_shuffle, actions::shuffle, isOn = s.shuffle)
        Button({ rows[Part.PREV] }, Glyph.PREV, on, 1f, R.string.a11y_previous, actions::previous)
        Button({ rows[Part.PLAY] }, if (playing) Glyph.PAUSE else Glyph.PLAY, on, 1f, if (playing) R.string.a11y_pause else R.string.a11y_play, actions::toggle)
        Button({ rows[Part.NEXT] }, Glyph.NEXT, on, 1f, R.string.a11y_next, actions::next)
        val rep = s.repeat != RepeatMode.OFF
        Button({ rows[Part.REPEAT] }, if (s.repeat == RepeatMode.ONE) Glyph.REPEAT_ONE else Glyph.REPEAT, if (rep) on else off,
            if (rep) PlateauRows.ON_SCALE else 1f, R.string.a11y_repeat, actions::repeat, state = stringResource(repeatName(s.repeat)))
        // (3.6.4: the volume bar under the buttons, the setting on)
        val volume by live { rows[Part.VOLUME].alpha > 0.01f }
        if (volume) VolumeBar({ rows[Part.VOLUME] }, actions, { fg().copy(alpha = if (!bare) 0.7f else BareInk.SMALL) }, accent,
            if (!bare) Color(TRACK) else Color.White.copy(alpha = BareInk.TRACK), fg, after = { if (line) PlateauRows.LINE_SPEAKER / 2f + shape.line(PlateauRows::volumeReach) else 0f }, up = { shape.line(PlateauRows::volumeUp) }, thick = { shape.line(PlateauRows::volumeThick) })
        }
        if (!bare) Box(Modifier.fillMaxSize().pictureWhile(com.oneuibook.siren.next.look.Without.PLATEAU_PICTURE, moves)) { RowsPart() }
        // (§3: the rows over the mirror with the lyric preview's letter shadow, round what moves by itself too: the bar's
        // wave and the quality's rainbow)
        // (asked anew each time, never a [live] value kept in something remembered: the name's own is made again as the name is
        // measured at another size, and the one let go of says for good what it said last. The band did not reach the quality
        // after the name in the 1:1:1's small card, 12-27, and its letters' upper half was not drawn)
        else Shaded({ MovingRows.reach(bar(), qualityItem(), qualityNameShown, words, densityNow) }, { SeekPart(); QualityPart() }) { RowsPart() }
    }
}

/**
 * 3.6.4 (user 12-20 "플레이어에 음량바 넣을수 있는 옵션"): the quiet speaker, the line, the loud speaker (old PlayerVolume);
 * drag or tap anywhere on it. It reads the level every [VOLUME_POLL_MS] while it shows (the volume keys, the Connect
 * device), not while a finger is on it; with no level ([PlateauActions.volume] −1) the line shows dim and takes no touch.
 */
@Composable
private fun VolumeBar(item: () -> PlateauRows.Item, actions: PlateauActions, icon: () -> Color, accent: Color, track: Color, thumb: () -> Color,
                      /** The one row's ([thickBar]): from the bar's end to the speaker's, which stands after it there; 0: the thin line between two speakers. */ after: () -> Float,
                      /** That row's: how much over its box's middle it is, and how thick, dp. */ up: () -> Float, thick: () -> Float) {
    var level by remember { mutableFloatStateOf(actions.volume()) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val unseen by androidx.compose.runtime.rememberUpdatedState(LocalUnseen.current)
    LaunchedEffect(actions) {
        while (true) {
            // (nobody sees it, or the app is off the screen, where no frame comes: nothing is asked)
            untilSeen { unseen() }
            withFrameMillis { }
            if (drag == null) level = actions.volume()
            kotlinx.coroutines.delay(VOLUME_POLL_MS)
        }
    }
    val known = level >= 0f
    val afterNow by androidx.compose.runtime.rememberUpdatedState(after)
    fun ends(d: Float, w: Float): Pair<Float, Float> = afterNow().let { if (it > 0f) 0f to w - it * d else VOLUME_LINE_IN * d to w - VOLUME_LINE_IN * d }
    val name = stringResource(R.string.sig_volume)
    Canvas(Modifier.goes { item().box }.ciMark("volume").testTag(TAG_VOLUME).semantics {
            contentDescription = name
            if (level >= 0f) {
                progressBarRangeInfo = ProgressBarRangeInfo(level.coerceIn(0f, 1f), 0f..1f, 19)
                setProgress { x -> val v = x.coerceIn(0f, 1f); level = v; actions.setVolume(v, true); true }
            } else disabled()
        }.keyStep(Mark.PLAYER_PILL) { way -> if (level >= 0f) { val v = (level + way / 20f).coerceIn(0f, 1f); level = v; actions.setVolume(v, true) } }.graphicsLayer { alpha = item().alpha }
        .pointerInput(actions) {
            fun at(x: Float): Float { val (l, r) = ends(density, size.width.toFloat()); return ((x - l) / maxOf(1f, r - l)).coerceIn(0f, 1f) }
            // (asked as it is tapped: the output may be another one since [level] was read. With nothing to set the tap is not
            // the row's under it either, which opens the player)
            detectTapGestures { o -> if (actions.volume() >= 0f) { val v = at(o.x); level = v; actions.setVolume(v, true) } }
        }
        .pointerInput(actions, known) {
            if (!known) return@pointerInput
            fun at(x: Float): Float { val (l, r) = ends(density, size.width.toFloat()); return ((x - l) / maxOf(1f, r - l)).coerceIn(0f, 1f) }
            detectHorizontalDragGestures(
                onDragStart = { o -> val v = at(o.x); drag = v; actions.setVolume(v, false) },
                onDragEnd = { drag?.let { level = it; actions.setVolume(it, true) }; drag = null },
                onDragCancel = { drag?.let { level = it; actions.setVolume(it, true) }; drag = null },
            ) { ch, _ -> val v = at(ch.position.x); drag = v; actions.setVolume(v, false) }
        }) {
        val cy = size.height / 2f
        val ink = icon().let { if (known) it else it.copy(alpha = it.alpha * 0.5f) }
        val (l, r) = ends(density, size.width)
        if (afterNow() > 0f) {
            val over = up().dp.toPx()
            val g = PlateauRows.LINE_SPEAKER.dp.toPx()
            drawGlyph(Glyph.VOLUME_LOW, size.width - g / 2f + g * SPEAKER_OFF, cy - over, g, ink)
            inset(l, 0f, size.width - r, 2f * over) { thickBar(if (known) drag ?: level else null, thick(), drag != null, accent, track) }
            return@Canvas
        }
        drawGlyph(Glyph.VOLUME_LOW, 9.dp.toPx(), cy, 18.dp.toPx(), ink)
        drawGlyph(Glyph.VOLUME, size.width - 10.dp.toPx(), cy, 20.dp.toPx(), ink)
        val th = (if (drag != null) 6f else 4f).dp.toPx()
        drawRoundRect(track, Offset(l, cy - th / 2f), Size(maxOf(0f, r - l), th), CornerRadius(th / 2f))
        if (!known) return@Canvas
        val x = l + (r - l) * (drag ?: level)
        drawRoundRect(accent, Offset(l, cy - th / 2f), Size(maxOf(0f, x - l), th), CornerRadius(th / 2f))
        drawCircle(thumb(), (if (drag != null) 8f else 6f).dp.toPx(), Offset(x, cy))
    }
}

/** 3.6.4: how often the volume bar reads the level (ms), and where its line starts and ends inside it (dp). */
internal const val VOLUME_POLL_MS = 300L
internal const val VOLUME_LINE_IN = 30f
/** How far left of its box's middle the quiet speaker's ink stands, of its size (3 to 17.5 of 24, [Glyphs]). */
private const val SPEAKER_OFF = 1.75f / 24f

/** Corner radius of a w×h element under the squircle rule of the collapsed bottom bar (old Ui.shapeR, dp). */
fun squircleRadius(w: Float, h: Float): Float {
    val m = min(w, h)
    if (m <= 0f) return 0f
    if (kotlin.math.abs(w - h) < m * 0.2f) return m / 2f
    return min(20f, m * 0.34f)
}

/** The bar's empty track on the card's face. */
private const val TRACK = 0x608E9695

/**
 * 3.6.0 item 5 (user 12-20 "꺼진 플래토를 더 다듬어서 기본 설정으로"): with the card's face off the rows stand on the cover
 * itself, so the faint inks come up: the artist line, the times and quality, shuffle / repeat off, the bar's empty track
 * white. One place, to tune on the devices.
 */
internal object BareInk {
    const val ARTIST = 0.85f
    const val SMALL = 0.8f
    const val OFF = 0.55f
    const val TRACK = 0.35f
}

/**
 * 3.6.0 item 5: with the card's face off, on a bright cover only, a soft dark under the rows: from nothing at the plateau's
 * top to [MAX] at the window's foot, no edge (not a card). Its strength from the cover's lower corners' brightness ([of]):
 * none at or under [FROM], whole from [TO]. One place, to tune on the devices.
 */
internal object BareShade {
    const val MAX = 0.25f
    const val FROM = 0.35
    const val TO = 0.7
    /** Its side fade where it is narrower than the window (the plateau's column), dp. */
    const val SIDE = 24f

    fun of(p: com.oneuibook.siren.next.state.Palette): Float {
        val c = p.corners
        if (c.size < 4) return 0f
        val l = (com.oneuibook.siren.next.browse.AlbumWash.lum(c[2]) + com.oneuibook.siren.next.browse.AlbumWash.lum(c[3])) / 2
        return (((l - FROM) / (TO - FROM)).coerceIn(0.0, 1.0) * MAX).toFloat()
    }

    /** Where it lies: under the plateau [pl] to the foot of [content]; the whole width where the plateau nearly is. */
    fun box(pl: LBox, content: LBox): LBox =
        if (pl.w >= content.w - 2f * com.oneuibook.siren.next.layout.Layout.FLOAT - 1f) LBox(content.l, pl.t, content.r, content.b)
        else LBox(maxOf(content.l, pl.l - SIDE), pl.t, minOf(content.r, pl.r + SIDE), content.b)
}

/** b67 N4: the card's ground turns with the cover, the clip and the glow, over the one switch time and ease. */
const val PAL_BLEND_MS = ClipShow.SWITCH_MS
/** The face glow's frame step: about 30 a second (frame report A). */
private const val GLOW_FRAME_MS = 33L
/** How often the clock of a player nobody sees is looked at. */
private const val UNSEEN_LOOK_MS = 1000L
internal const val RIM = 0x5CFFFFFF
/** The old info card's corner (GlassChip card: 22dp). */
internal const val PLATEAU_R = 22f
private const val INK = 0xFF1C1C1E
private const val GLOW_ALPHA = 0.8f
private const val SOLID_TINT = 0.12f
private const val GLOW_DRIFT = 0.22f
private val GLOW_SPEED = doubleArrayOf(0.31, 0.23, 0.27, 0.19)
private val GLOW_AT = arrayOf(floatArrayOf(0.05f, 0.1f), floatArrayOf(0.95f, 0f), floatArrayOf(0.1f, 1f), floatArrayOf(0.9f, 0.95f))

/** The glow's lights drift while a song plays and rest where they were when it paused (old glowPausedAt). */
private class GlowClock {
    private var shown = 0.0
    private var last = -1L
    fun at(now: Long, playing: Boolean): Double {
        if (playing && last >= 0) shown += (now - last) / 1000.0
        last = now
        return shown
    }
}

/**
 * The plateau's face (user 12-03, approved v2): One UI's dark card with a little of the cover's colour, then the four
 * corner colours as soft lights drifting slowly (Samsung Music's player background), the whole [GLOW_ALPHA] opaque over
 * the mirror; no blur over the mirror.
 */
internal fun DrawScope.glowFace(corners: List<Color>, t: Double, dark: Boolean, lights: Boolean = true) {
    val mean = Color(corners.sumOf { it.red.toDouble() }.toFloat() / 4, corners.sumOf { it.green.toDouble() }.toFloat() / 4,
        corners.sumOf { it.blue.toDouble() }.toFloat() / 4)
    // (old drawPlateauLyricsBg: the face drawn whole in a layer that is GLOW_ALPHA opaque over the mirror)
    drawIntoCanvas { it.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), androidx.compose.ui.graphics.Paint().apply { alpha = GLOW_ALPHA }) }
    drawRect(mix(Color(if (dark) 0xFF1C1C1E else 0xFFF4F2F6), mean, SOLID_TINT))
    // (3.6.3: the glow off, the plain card alone)
    if (!lights) { drawIntoCanvas { it.restore() }; return }
    val w = size.width
    val h = size.height
    val rad = max(w, h) * 0.62f
    for (i in 0 until 4) {
        val col = glowColor(corners[i], dark)
        val ph = i * 1.7
        val sp = GLOW_SPEED[i]
        val fx = GLOW_AT[i][0] + GLOW_DRIFT * sin(t * sp + ph).toFloat() * (if (GLOW_AT[i][0] < 0.5f) 1f else -1f)
        val fy = GLOW_AT[i][1] + GLOW_DRIFT * 1.4f * cos(t * sp * 0.8 + ph * 1.3).toFloat() * (if (GLOW_AT[i][1] < 0.5f) 1f else -1f)
        val rr = rad * (1f + 0.12f * sin(t * sp * 0.6 + ph * 0.7).toFloat())
        drawRect(Brush.radialGradient(0f to col, 0.45f to col.copy(alpha = 0.55f), 1f to col.copy(alpha = 0f),
            center = Offset(w * fx, h * fy), radius = rr))
    }
    drawIntoCanvas { it.restore() }
}

/** A corner colour as a light: more saturated; brightness 0.35–0.6 (dark theme) or at least 0.85, a little paler (light). */
private fun glowColor(c: Color, dark: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt(), hsv)
    hsv[1] = min(1f, hsv[1] * 1.5f + 0.1f)
    hsv[2] = if (dark) hsv[2].coerceIn(0.35f, 0.6f) else max(hsv[2], 0.85f)
    val col = Color(android.graphics.Color.HSVToColor(hsv))
    return if (dark) col else mix(col, Color(0xFFF8F6FA), 0.2f)
}

internal fun mix(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k)


/**
 * The progress bar (old G-style seek bar): a thin track, the played part in the accent with three wave layers over it
 * while playing ([wave] 0 = flat: compact plateau, raised block, scrubbing), the thumb a white disc with an accent core
 * and soft rings. The line runs through the middle of this canvas; the waves rise above it.
 */
private fun DrawScope.seekBar(frac: Float, wave: Float, now: Long, thick: Boolean, lift: WaveLift? = null, accent: Color, trackInk: Color = Color(TRACK)) {
    val y = size.height / 2
    val span = size.width
    val len = span * frac.coerceIn(0f, 1f)
    val track = 1.6f.dp.toPx()
    drawRoundRect(trackInk, Offset(0f, y - track), Size(span, track * 2), CornerRadius(track))
    seekWave(len, y, SeekWave.HEIGHT.dp.toPx(), wave, now, accent, lift)
    if (len > 0f) {
        val played = 1.8f.dp.toPx()
        drawRoundRect(accent, Offset(0f, y - played), Size(len, played * 2), CornerRadius(played))
    }
    val grow = if (thick) 1.25f else 1f
    for (i in 0 until 3) drawCircle(accent.copy(alpha = (if (i == 0) 15 else if (i == 1) 36 else 64) / 255f), (10 - i * 2).dp.toPx() * grow, Offset(len, y))
    drawCircle(Color.White, 6.dp.toPx() * grow, Offset(len, y))
    drawCircle(accent, 4.4f.dp.toPx() * grow, Offset(len, y))
}

/** How far down from the rows' top the ones that move by themselves draw: the bar and the quality line ([Shaded]). */
internal object MovingRows {
    /** Round the quality line's box, dp: letters taller than it, and their own soft shadow. */
    const val LETTERS = 8f

    /** The first and the last px of those that show; null: none does. Read while drawing (the song's line moves there). */
    fun reach(bar: PlateauRows.Item, quality: PlateauRows.Item, byName: PlateauRows.Item, words: SongWords, density: Float): ClosedFloatingPointRange<Float>? {
        var from = Float.MAX_VALUE; var to = -Float.MAX_VALUE
        fun add(t: Float, b: Float) { from = minOf(from, t); to = maxOf(to, b) }
        // (a pixel more for soft edges)
        if (bar.alpha > 0f) add(bar.box.cy - SeekWave.HEIGHT - 1f / density, bar.box.cy + SeekWave.HEIGHT + 1f / density)
        if (quality.alpha > 0.01f) add(quality.box.t - LETTERS, quality.box.b + LETTERS)
        if (byName.alpha > 0.01f) { val off = words.off; add(byName.box.t - LETTERS + off, byName.box.b + LETTERS + off) }
        return if (from > to) null else from * density..to * density
    }
}

/** The one row's times as wide as they get in a song [ms] long. */
internal fun widestTime(ms: Long): String = time(ms)

private fun time(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun density(): Float = androidx.compose.ui.platform.LocalDensity.current.density


@Composable
private fun Label(text: String, item: () -> PlateauRows.Item, color: () -> Color, shadow: Shadow, bold: Boolean = false, align: TextAlign = TextAlign.Start, mark: String = "",
                  weight: FontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, onTap: (() -> Unit)? = null,
                  /** A line too long for its row flows ([TitleFlow]: the title); else it ends in "…". */
                  flow: Boolean = false,
                  /** The song's own lines: they move with its change. */
                  words: SongWords? = null,
                  /** What [onTap] does, for a screen reader, and where a finger does it, the text so many dp wide ([NameTouch]); 0: the text itself takes it. */
                  goes: Int = 0, touch: (Float) -> LBox = { item().box }) {
    val there by live { item().alpha > 0.01f }
    if (!there || text.isEmpty()) return
    // (old Ui.text: no font padding, the line centred up and down in its row. Compose trims a set line height off a single
    // line and leaves it at the row's top, which sat the title 3dp and the times 1dp higher than the old player and the
    // times above the quality between them: the line is laid at its own height and centred. Ally QA 12-06)
    val takes by live { onTap != null && item().alpha > 0.5f }
    val at = Modifier.goes { item().box }.then(if (mark.isEmpty()) Modifier else Modifier.ciMark(mark)).graphicsLayer {
        alpha = item().alpha * (words?.seen ?: 1f)
        translationY = (words?.off ?: 0f) * density
    }
        .then(if (onTap != null && takes && goes == 0) Modifier.tap(onTap) else Modifier)
        .wrapContentHeight(Alignment.CenterVertically, unbounded = true)
        .then(if (onTap != null && takes && goes != 0) stringResource(goes).let { said -> Modifier.semantics { onClick(said) { onTap(); true } }.keyed(onTap) } else Modifier)
    val sp by live { item().textSp }
    val style = TextStyle(fontSize = sp.sp, fontWeight = weight, shadow = shadow, textAlign = align)
    // (a finger's alone: a screen reader and the keyboard have the text itself)
    @Composable fun Touch(textW: () -> Float) { if (onTap != null && takes && goes != 0) { val go by androidx.compose.runtime.rememberUpdatedState(onTap); Box(Modifier.goes { touch(textW()) }.pointerInput(Unit) { stillTap { go() } }) } }
    if (flow) {
        // (user 12-13 "제목 길때 스크롤이 없네": the line's whole width against its row's; one that fits is drawn as before)
        val d = density()
        val measurer = rememberTextMeasurer()
        val whole = remember(text, sp, weight, d, measurer) {
            measurer.measure(text, TextStyle(fontSize = sp.sp, fontWeight = weight), maxLines = 1, softWrap = false).size.width / d
        }
        val textW = { whole * item().scale }
        val rowW = { item().box.w }
        val flows by live { TitleFlow.flows(textW(), rowW()) }
        if (flows) {
            // (frames are asked only while the title moves; its rest is one timer on the main looper)
            var since by remember(text) { mutableLongStateOf(0L) }
            val unseen by androidx.compose.runtime.rememberUpdatedState(LocalUnseen.current)
            LaunchedEffect(text, textW, rowW) {
                // (another length or room: from its first letter)
                androidx.compose.runtime.snapshotFlow { textW() to rowW() }.collectLatest { (w, _) ->
                    val pass = TitleFlow.passMs(w)
                    while (TitleFlow.testMs < 0L) {
                        since = 0L
                        untilSeen { unseen() }
                        rest(TitleFlow.HOLD_MS)
                        val t0 = withFrameMillis { it } - TitleFlow.HOLD_MS
                        // (out of sight it stops where it is, and starts anew from its first letter once it is seen)
                        while (!unseen()) { val t = withFrameMillis { it } - t0; if (t >= pass) break; since = t }
                    }
                }
            }
            BasicText(text, at.flowing(textW, rowW) { if (TitleFlow.testMs >= 0L) TitleFlow.testMs else since }.scaled(item, align),
                style = style.copy(textAlign = TextAlign.Start), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, color = color)
            Touch(textW)
            return
        }
        BasicText(text, at.scaled(item, align), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, color = color)
        Touch(textW)
        return
    }
    BasicText(text, at.scaled(item, align), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, color = color)
    Touch { item().box.w }
}

/** A press let go where it was: a finger that slid is none, however far its place goes on beside it (a swipe along the play bar). */
private suspend fun PointerInputScope.stillTap(act: () -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    down.consume()
    while (true) {
        val e = awaitPointerEvent()
        val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
        if (c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
        if (!c.pressed) { c.consume(); act(); return@awaitEachGesture }
    }
}

/** A keyboard's alone, where a finger has another place for it: Enter and Space do [act]. */
private fun Modifier.keyed(act: () -> Unit): Modifier = if (!com.oneuibook.siren.next.browse.Keys.here) this else onKeyEvent { e ->
    (e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.Spacebar || e.key == Key.DirectionCenter).also { if (it && e.type == KeyEventType.KeyUp) act() }
}.mark(Mark.PLAYER).focusable()

/**
 * Where a finger on the title and on the artist's name is theirs: their lines with what room there is over and under them, and, on one row, whose empty places open
 * what plays, no wider than their letters need; never over what has a tap of its own (the cover before them, the quality under them).
 */
internal object NameTouch {
    const val ROUND = 8f
    const val LEAST = 48f

    private fun wide(b: LBox, w: Float?) = if (w == null) b.r else minOf(b.r, b.l + maxOf(w + ROUND, LEAST))
    /** Between the two: where the title's letters end, its line being higher than they are. */
    private fun between(rows: PlateauRows.Rows): Float {
        val letters = rows[Part.TITLE].let { minOf(it.box.b, it.box.cy + 0.46f * it.sp) }
        return maxOf(letters, (letters + rows[Part.ARTIST].box.t) / 2f)
    }
    private fun under(rows: PlateauRows.Rows): Float {
        val a = rows[Part.ARTIST].box
        val next = listOf(Part.BAR, Part.QUALITY).map { rows[it] }.filter { it.alpha > 0.01f && it.box.t > a.cy }.minOfOrNull { it.box.t } ?: a.b
        return next.coerceIn(a.b, a.b + ROUND)
    }

    /** [w]: how wide the letters are, where no more than those is theirs. */
    fun title(rows: PlateauRows.Rows, w: Float?): LBox = rows[Part.TITLE].box.let { b ->
        LBox(b.l, minOf(b.t, maxOf(rows.face, b.cy - LEAST / 2f)), wide(b, w), if (rows[Part.ARTIST].alpha > 0.5f) between(rows) else b.b) }
    /** [box]: as far as the name may go (the output or the quality after it). */
    fun artist(rows: PlateauRows.Rows, box: LBox, w: Float?): LBox = LBox(box.l, if (rows[Part.TITLE].alpha > 0.5f) between(rows) else box.t, wide(box, w), under(rows))
}

/**
 * A line between two forms ([PlateauRows.Item.laid]): laid out at the nearer one's size, as wide as its letters while they
 * fit (the same every frame; else cut in the room there is), and drawn at the size it has now. At rest it is not touched.
 */
private fun Modifier.scaled(itemNow: () -> PlateauRows.Item, align: TextAlign): Modifier = layout { m, c ->
    val item = itemNow()
    if (item.laid <= 0f) { val p = m.measure(c); return@layout layout(p.width, p.height) { p.place(0, 0) } }
    val k = item.scale
    val room = if (c.hasBoundedWidth) (c.maxWidth / k).toInt() else androidx.compose.ui.unit.Constraints.Infinity
    val p = m.measure(androidx.compose.ui.unit.Constraints(maxWidth = minOf(room, m.maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity))))
    val w = c.constrainWidth(kotlin.math.ceil(p.width * k).toInt())
    layout(w, kotlin.math.round(p.height * k).toInt()) {
        p.placeWithLayer(if (align == TextAlign.End) (w - p.width * k).toInt() else 0, 0) {
            scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
        }
    }
}

/** 3.6.0: where a title's letters stand in its line, for the buttons on its row. */
internal object TitleInk {
    /**
     * How far (dp) the middle of [text]'s capitals / kana at [sp], bold, lies under the middle of its one line as laid:
     * the line's baseline less half a capital's height, against half the line's height. 0 for no text.
     */
    fun drop(m: androidx.compose.ui.text.TextMeasurer, text: String, sp: Float, d: androidx.compose.ui.unit.Density): Float {
        if (text.isEmpty() || sp <= 0f) return 0f
        val r = m.measure(text, TextStyle(fontSize = sp.sp, fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
        val px = with(d) { sp.sp.toPx() }
        val p = android.graphics.Paint().apply { textSize = px; typeface = com.oneuibook.siren.next.settings.Fonts.made?.bold ?: android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD) }
        val cap = android.graphics.Rect().also { p.getTextBounds("H", 0, 1, it) }.height().toFloat()
        return (r.firstBaseline - cap / 2f - r.size.height / 2f) / d.density
    }
}

/** Waits [ms] on the main looper's own clock (the phone's uptime; a test's clock in a test). */
private suspend fun rest(ms: Long) = kotlinx.coroutines.suspendCancellableCoroutine<Unit> { c ->
    val h = android.os.Handler(android.os.Looper.getMainLooper())
    val r = Runnable { if (c.isActive) c.resumeWith(Result.success(Unit)) }
    h.postDelayed(r, ms)
    c.invokeOnCancellation { h.removeCallbacks(r) }
}

/**
 * A line [textNow] dp wide flowing in its row [rowNow] dp wide ([TitleFlow]): laid at its whole width, drawn [ms] into its
 * flow with its next copy behind it, and faded where it runs out of the row (the left end only once it has left it).
 */
private fun Modifier.flowing(textNow: () -> Float, rowNow: () -> Float, ms: () -> Long): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        val d = density
        val textW = textNow()
        val shift = TitleFlow.shift(ms(), textW, rowNow()) * d
        val next = (textW + TitleFlow.GAP) * d
        val content = this
        clipRect {
            translate(left = -shift) { content.drawContent() }
            if (shift > 0f && next - shift < size.width) translate(left = next - shift) { content.drawContent() }
        }
        val fade = (TitleFlow.FADE * d / size.width).coerceIn(0f, 0.5f)
        val left = 1f - (shift / (TitleFlow.FADE * d)).coerceIn(0f, 1f)
        drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = left), fade to Color.Black, 1f - fade to Color.Black, 1f to Color.Transparent),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
    .layout { m, c ->
        val p = m.measure(c.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
        layout(c.constrainWidth(p.width), p.height) { p.place(0, 0) }
    }

/** The card's face: the box from [top] dp down, asked each time it is drawn, its corners [r] dp. */
private class FaceShape(val top: () -> Float, val r: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val t = top() * density.density
        val c = CornerRadius(r * density.density)
        return androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(0f, t, size.width, size.height, c, c, c, c))
    }
}

internal const val TAG_VOLUME = "plateau_volume"
internal const val TAG_FACE = "plateau_face"
/** The output on the plateau (§1, the strip off), for the checks. */
internal const val TAG_DEVICE = "plateau_device"
/** Where the card's face starts under the plateau's top, dp (for the checks). */
internal val FaceTop = androidx.compose.ui.semantics.SemanticsPropertyKey<Float>("FaceTop")

/**
 * The one row's bars, the song's and the volume's (user 2027-01-02 "바 두께 증량, 사운드 바도 이스타일로"): [thick] dp high with round ends, the part up to
 * [frac] in the accent, the rest [track], an upright thumb a little taller between them with a gap on either side; null: no level, the track alone.
 * [wave] of the way the played part is water (user's pick "1번 좋고"): the bar's own shape stays straight and pale, and in it the accent's upper edge goes up
 * and down with [now]; at 0 (paused, under a finger, the setting off) it is full.
 */
private fun DrawScope.thickBar(frac: Float?, thick: Float, held: Boolean, accent: Color, track: Color, wave: Float = 0f, now: Long = 0L) {
    val h = thick.dp.toPx(); val t = size.height / 2f - h / 2f
    val end = CornerRadius(h / 2f); val cut = CornerRadius(1.5f.dp.toPx())
    fun part(l: Float, r: Float, round: Boolean) = androidx.compose.ui.graphics.Path().apply {
        // (its outer end round, the one by the thumb all but square)
        addRoundRect(androidx.compose.ui.geometry.RoundRect(l, t, r, t + h, if (round) end else cut, if (round) cut else end, if (round) cut else end, if (round) end else cut))
    }
    if (frac == null) return drawRoundRect(track, Offset(0f, t), Size(size.width, h), end)
    val half = (ThickBar.THUMB / 2f).dp.toPx()
    val x = (size.width * frac.coerceIn(0f, 1f)).coerceIn(half, maxOf(half, size.width - half))
    val gap = half + ThickBar.GAP.dp.toPx()
    if (size.width - x - gap > 0f) drawPath(part(x + gap, size.width, round = false), track)
    val len = x - gap
    if (len > 0f) {
        val body = part(0f, len, round = true)
        if (wave <= 0.001f) drawPath(body, accent) else {
            drawPath(body, accent.copy(alpha = accent.alpha * ThickBar.PALE))
            val water = androidx.compose.ui.graphics.Path().apply {
                val step = 3.dp.toPx(); var at = 0f
                moveTo(0f, t + h)
                while (true) { lineTo(at, t + ThickBar.edge(at / density, now, wave).dp.toPx()); if (at >= len) break; at = minOf(len, at + step) }
                lineTo(len, t + h); close()
            }
            clipPath(body) { drawPath(water, accent) }
        }
    }
    val tall = h / 2f + (if (held) 2f * ThickBar.OVER else ThickBar.OVER).dp.toPx()
    drawRoundRect(accent, Offset(x - half, size.height / 2f - tall), Size(2f * half, 2f * tall), CornerRadius(half))
}

internal object ThickBar {
    /** The thumb's width, how far it stands over the bar at either edge, and the gap beside it, dp. */
    const val THUMB = 3.5f
    const val OVER = 2f
    const val GAP = 2.5f
    /** The played part over the water. */
    const val PALE = 0.45f
    /** The water's edge: its middle under the bar's upper edge, how far it goes up and down, and from crest to crest, dp. */
    const val DOWN = 4.6f
    const val SWING = 2.1f
    const val LENGTH = 72f
    /** How far under the bar's upper edge the water stands [x] dp along it at [now] (ms), dp, with [wave] of it. */
    fun edge(x: Float, now: Long, wave: Float): Float =
        wave * (DOWN + SWING * sin(2.0 * kotlin.math.PI * x / LENGTH - (now % 3_600_000L) / 1000.0 * SPEED).toFloat())
    private const val SPEED = 2.7
}

/**
 * The name of the device that plays, when that is another one, after the one row's quality (user 2027-01-02 "원격 재생할때 디바이스 이름 어디 나옴?", "ㅇㅇ" to
 * the picture): a dot, the device's small icon and its name in the accent, "…" before the five buttons; a tap opens the outputs.
 */
internal object AwayName {
    /** What the quality says beside the name, and where the name's part begins, dp from the line's left. */
    class Split(val steps: List<String>, val at: Float)
    /** The dot's room; the icon's size and the gap after it; the least of a name worth reading. */
    private const val DOT = 13f
    private const val ICON = 13f
    private const val GAP = 3f
    private const val LEAST = 34f

    /** The quality keeps its room first; only where no name would be left at all it says a shorter step. */
    fun split(m: androidx.compose.ui.text.TextMeasurer, steps: List<String>, line: Pair<Float, Float>, mark: Boolean, density: Float): Split {
        val (w, sp) = line
        val head = if (mark) QualityLogo.size(sp) else 0f
        if (steps.isEmpty()) return Split(steps, if (mark) head + DOT else 0f)
        fun wide(t: String) = head + (if (mark) QualityLogo.GAP else 0f) + m.measure(t, TextStyle(fontSize = sp.sp), maxLines = 1).size.width / density
        val all = steps.map { it to wide(it) }
        val (said, at) = all.firstOrNull { it.second + DOT + ICON + GAP + LEAST <= w } ?: all.minBy { it.second }
        return Split(listOf(said), at + DOT)
    }

    /** The accent, darker on a light ground and lighter on a dark one until it is read there as the other letters are (4.5 : 1 on grounds as far in as covers make them). */
    fun ink(accent: Color, darkGround: Boolean): Color {
        val ground = if (darkGround) 0xFF3C3C40.toInt() else 0xFFD6D2DC.toInt()
        val to = if (darkGround) Color.White else Color(INK)
        for (i in 0..20) mix(accent, to, i / 20f).let { if (com.oneuibook.siren.next.look.Backdrops.contrast(it.toArgb(), ground) >= 4.5) return it }
        return to
    }

    @Composable
    operator fun invoke(name: String, glyph: Glyph, at: Float, line: () -> PlateauRows.Item, ink: () -> Color, dot: () -> Color, shadow: Shadow, onTap: () -> Unit) {
        fun box(l: Float, r: Float = line().box.r, tall: Float = line().box.h) = line().box.let { LBox(minOf(it.l + l, r), it.cy - tall / 2f, r, it.cy + tall / 2f) }
        // (a finger's room over and under the letters)
        Box(Modifier.goes { box(at, tall = 32f) }.testTag(TAG_AWAY).tap(Mark.PLAYER_ICON, name, onTap))
        Canvas(Modifier.goes { line().box }) {
            val cy = size.height / 2f
            if (at > 0f) drawCircle(dot(), 1.4f.dp.toPx(), Offset((at - DOT / 2f).dp.toPx(), cy))
            drawGlyph(glyph, (at + ICON / 2f).dp.toPx(), cy, ICON.dp.toPx(), ink())
        }
        Label(name, { line().copy(box = box(at + ICON + GAP), sp = PlateauRows.LINE_QUALITY_SP) }, ink, shadow, weight = FontWeight.Medium, onTap = onTap)
    }
}
/** How often the bar tells a screen reader how far the song is. */
private const val TOLD_MS = 5_000L
/** What an arrow key moves the song by, as on the PC (PcKeys). */
private const val KEY_SEEK_MS = 5_000L
internal const val TAG_AWAY = "play_bar_away"

/** The quality line: the longest of its texts that fits; centred on the full plateau, left on the compact one. */
/**
 * The name of where the song plays from, at the head of the quality line (user 12-12 "현재 재생중인 곡 재생소스 확인법
 * 필요함"): Spotify, YouTube Music (a fallback's stand-in says so), this device. Null on a remote device's song.
 */
@Composable
internal fun playingFrom(s: com.oneuibook.siren.next.state.PlayerState): String? = when (Quality.source(s)) {
    com.oneuibook.siren.next.state.Source.SPOTIFY -> stringResource(R.string.nav_source_spotify)
    com.oneuibook.siren.next.state.Source.YTM ->
        if (com.oneuibook.siren.next.ytm.YtmFallback.isStandIn(s.track?.id?.local.orEmpty())) stringResource(R.string.playing_from_fallback)
        else stringResource(R.string.nav_source_ytm)
    com.oneuibook.siren.next.state.Source.LOCAL -> stringResource(R.string.nav_source_local)
    null -> null
}

/**
 * The playing device's name on a remote's quality line ([Quality.remoteLine]) by how much of it is read elsewhere on the
 * player, 0 to 1: there or not, the line's words change while the line is not seen.
 */
internal object NameOnce {
    fun here(elsewhere: Float): Boolean = elsewhere < 0.5f
    fun alpha(elsewhere: Float): Float = kotlin.math.abs(2f * elsewhere - 1f).coerceIn(0f, 1f)
}

/** What the quality line can say, the longest first, for the checks (it is drawn, not a text of its own). */
internal val QualitySteps = androidx.compose.ui.semantics.SemanticsPropertyKey<List<String>>("QualitySteps")

@Composable
private fun FitLabel(steps: List<String>, itemNow: () -> PlateauRows.Item, ink: () -> Color, shadow: Shadow, center: () -> Float, onClick: () -> Unit,
                     /** The rainbow or the shine is on: the line is drawn again by itself. */
                     moving: Boolean, look: () -> QualityLine, logo: com.oneuibook.siren.next.state.Source? = null, logoName: String? = null,
                     /** Another device plays: what its mark at the line's head is called (TalkBack), else null. */
                     remote: String? = null,
                     /** A small capsule after the words, in the line's own colour ([QualityBadge]). */
                     badge: String? = null,
                     /** The song's own line it stands on: it moves with that line's change. */
                     words: SongWords? = null) {
    val there by live { itemNow().alpha > 0.01f }
    if (!there || (steps.isEmpty() && logo == null && remote == null)) return
    val measurer = rememberTextMeasurer()
    // (old PlayerBadge: the rainbow and the shine move 20 frames a second while the line is drawn)
    var tick by remember { mutableLongStateOf(0L) }
    val unseen by androidx.compose.runtime.rememberUpdatedState(LocalUnseen.current)
    LaunchedEffect(moving) {
        while (moving) { untilSeen { unseen() }; withFrameMillis { tick = it }; kotlinx.coroutines.delay(QualityLook.FRAME_MS) }
    }
    // (old audioBadge: a tap opens the sound popover from it, diff item 17)
    val mark = logo?.let { com.oneuibook.siren.next.browse.SourceMark.of(it) }
    Canvas(Modifier.goes { itemNow().box }.ciMark("quality").menuAnchor("quality").graphicsLayer { alpha = itemNow().alpha * (words?.seen ?: 1f); translationY = (words?.off ?: 0f) * density }
        .tap(onClick)
        .then(listOfNotNull(remote, logoName, badge).joinToString(", ").let { n -> Modifier.semantics { set(QualitySteps, steps); if (n.isNotEmpty()) contentDescription = n } })) {
        tick
        val item = itemNow(); val color = ink(); val look = look()
        // (between two forms the line is laid out at the nearer one's size and the drawing scaled: PlateauRows.Item.laid)
        val style = TextStyle(color = color, fontSize = item.textSp.sp, shadow = shadow)
        val k = item.scale
        val size = Size(this.size.width / k, this.size.height / k)
        scale(k, Offset.Zero) {
        // (the mark as tall as the letters' line, a small gap, then the longest text that fits beside it; the two centred
        // together. 2.8.0 had the source's name as the line's first words)
        val size1 = QualityLogo.size(item.textSp) * density
        val space = QualityLogo.GAP * density
        // (the remote mark is before all and always there: where no words fit beside both marks the service's goes, then
        // the words)
        val rw = if (remote == null) 0f else size1
        fun fits(before: Float) = steps.firstOrNull { measurer.measure(it, style).size.width <= size.width - before }
        // (the capsule takes the words' room, and is left out where not even the shortest of them fits beside it)
        val bm = badge?.let { measurer.measure(it, TextStyle(color = color, fontSize = (item.textSp * QualityBadge.TEXT).sp, fontWeight = FontWeight.SemiBold), maxLines = 1) }
            ?.takeIf { fits((if (mark != null) size1 + space else 0f) + it.size.width + QualityBadge.ROOM * density) != null }
        val bw = if (bm == null) 0f else bm.size.width + QualityBadge.ROOM * density
        val withMark = fits(rw + (if (remote != null) space else 0f) + (if (mark != null) size1 + space else 0f) + bw)
        val showMark = mark != null && (remote == null || withMark != null || steps.isEmpty())
        val fit = withMark ?: if (remote == null) steps.lastOrNull() ?: "" else fits(rw + space) ?: ""
        val d = if (showMark) size1 else 0f
        val gap = if (!showMark || fit.isEmpty()) 0f else space
        val rg = if (remote == null || (!showMark && fit.isEmpty())) 0f else space
        val m = measurer.measure(fit, style, maxLines = 1)
        val textW = if (fit.isEmpty()) 0 else m.size.width
        val xr = (size.width - rw - rg - d - gap - textW - bw).coerceAtLeast(0f) / 2 * center()
        val x0 = xr + rw + rg
        if (remote != null) drawGlyph(Glyph.REMOTE, xr + rw / 2, size.height / 2, rw * QualityLogo.REMOTE, look.base)
        if (mark != null && showMark) {
            val cy = size.height / 2
            drawCircle(mark.bg, d / 2, Offset(x0 + d / 2, cy))
            drawIntoCanvas { com.oneuibook.siren.next.browse.BIcons.draw(it.androidCanvas, mark.icon, x0 + d / 2, cy,
                d * com.oneuibook.siren.next.browse.SourceMark.GLYPH, mark.ink.toArgb()) }
        }
        if (fit.isEmpty()) return@scale
        val x = x0 + d + gap
        val at = Offset(x, (size.height - m.size.height) / 2)
        if (bm != null) {
            val box = Size(bm.size.width + QualityBadge.PAD * 2 * density, bm.size.height + QualityBadge.TALLER * density)
            val left = Offset(x + textW + QualityBadge.GAP * density, (size.height - box.height) / 2)
            drawRoundRect(color.copy(alpha = color.alpha * QualityBadge.EDGE), left, box, androidx.compose.ui.geometry.CornerRadius(box.height / 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(QualityBadge.STROKE * density))
            drawText(bm, topLeft = Offset(left.x + QualityBadge.PAD * density, (size.height - bm.size.height) / 2), alpha = QualityBadge.INK)
        }
        val w = size.width
        val base = look.base.toArgb()
        when {
            look.rainbow -> {
                drawText(m, QualityLook.brush(w, base, look.ink, x), at, alpha = 1f)
            }
            look.hiRes -> {
                val lightInk = look.ink > 0.5f
                val lit = Color(if (lightInk) QualityLook.LIT_ON_LIGHT else QualityLook.LIT)
                val b = look.base
                val period = maxOf(1f, w * 2f)
                val off = QualityLook.shift(QualityLook.now(), w, period, 0.25) - x
                drawText(m, Brush.horizontalGradient(0f to b, 0.38f to b, 0.5f to lit, 0.62f to b, 1f to b, startX = off, endX = off + period,
                    tileMode = androidx.compose.ui.graphics.TileMode.Repeated), at, alpha = 1f,
                    shadow = if (lightInk) Shadow.None else Shadow(Color(QualityLook.GLOW), blurRadius = 5.dp.toPx()))
            }
            else -> drawText(m, topLeft = at)
        }
        }
    }
}

/** The source mark at the quality line's head (b105 item 10). */
internal object QualityLogo {
    /** Its width in dp for the line's letters at [sp]: about their line's height. */
    fun size(sp: Float): Float = sp * 1.1f
    /** dp between it and the words. */
    const val GAP = 5f
    /** The remote mark's glyph against the service's round mark. */
    const val REMOTE = 1.2f
}

/**
 * The capsule after the quality line's words (docs/DESIGN.md): 유선 무손실, only for what was measured of the song playing
 * on this phone (next/…/output/WiredLossless.kt sets it). Not part of the player's state: a remote never shows it.
 */
internal object QualityBadge {
    var wired by mutableStateOf(false)
    /** Its letters against the line's, dp around them and before it, and how strong its letters and its edge are. */
    const val TEXT = 0.8f
    const val PAD = 5.5f
    const val GAP = 7f
    const val ROOM = PAD * 2 + GAP
    const val TALLER = 2.2f
    const val STROKE = 0.9f
    const val INK = 0.86f
    const val EDGE = 0.42f
}

/** How the quality line looks: the rainbow setting, a high-resolution file's shine, the letters' own colour, the ink (0 dark … 1 light plateau). */
internal data class QualityLine(val rainbow: Boolean = false, val hiRes: Boolean = false, val base: Color = Color.White, val ink: Float = 0f)

/** The output's label on the plateau: its icon's size for a row [h] dp high, the gap before it, the artist's room before it. */
internal object OutputChipLook {
    fun iconOf(h: Float): Float = h * 0.8f
    const val GAP = 4f
    const val ARTIST_GAP = 8f
    /** Two boxes on one line (the artist's and the output's, §1). */
    fun sameRow(a: LBox, b: LBox): Boolean = kotlin.math.abs(a.cy - b.cy) < 1f
}

@Composable
private fun OutputChip(o: OutputLabel, item: () -> PlateauRows.Item, color: () -> Color, shadow: Shadow, onClick: () -> Unit) {
    val there by live { item().alpha > 0.01f }
    if (!there) return
    val name = o.name.ifEmpty { stringResource(R.string.this_phone) }
    val sp by live { item().textSp }
    Box(Modifier.goes { item().box.let { b -> LBox(b.l, b.t - 10f, b.r, b.b + 10f) } }.ciMark("device").menuAnchor("device").testTag(TAG_DEVICE).graphicsLayer { alpha = item().alpha }
        .tap(onClick)
        .semantics { contentDescription = name }, contentAlignment = Alignment.CenterEnd) {
        val icon = { OutputChipLook.iconOf(item().box.h) }
        BasicText(name, Modifier.endRoom { icon() + OutputChipLook.GAP }.scaled(item, TextAlign.End),
            style = TextStyle(fontSize = sp.sp, shadow = shadow, textAlign = TextAlign.End),
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = color)
        GlyphIcon(o.glyph, color, Modifier.sized { LBox.square(0f, 0f, icon()) })
    }
}

/** [room] dp left free at its end, as a padding there. */
private fun Modifier.endRoom(room: () -> Float): Modifier = layout { m, c ->
    val end = room().dp.roundToPx()
    val p = m.measure(androidx.compose.ui.unit.Constraints(0, if (c.hasBoundedWidth) (c.maxWidth - end).coerceAtLeast(0) else c.maxWidth, c.minHeight, c.maxHeight))
    layout(c.constrainWidth(p.width + end), p.height) { p.placeRelative(0, 0) }
}

@Composable
private fun Actions(item: () -> PlateauRows.Item, liked: Boolean, fg: () -> Color, a: PlateauActions, accent: Color) {
    val there by live { item().alpha > 0.01f }
    if (!there) return
    val fit by live { item().box.let { kotlin.math.round(it.w / it.h).toInt() } }
    // (old plateau: ＋ alone; the box holds as many buttons as fit, ＋ first)
    val list = listOf(
        // (old plusTap / likeChanged, user card 12-12 "＋를 예전처럼": ＋ likes in the app at once and turns into the accent
        // ✓, then the playlist sheet; there is no ♡ of its own)
        Triple(if (liked) Glyph.CHECK else Glyph.PLUS, R.string.a11y_add, a::add),
        Triple(Glyph.MORE_V, R.string.a11y_more, a::more),
    ).take(fit.coerceIn(1, 3))
    list.forEachIndexed { i, (g, label, f) ->
        Button({ item().let { PlateauRows.Item(LBox(it.box.l + i * it.box.h, it.box.t, it.box.l + (i + 1) * it.box.h, it.box.b), it.alpha, it.sp) } }, g,
            if (g == Glyph.HEART_FILL || g == Glyph.CHECK) ({ accent }) else fg, 1f, label, f)
    }
}

/** How the repeat button is, for a screen reader. */
internal fun repeatName(r: RepeatMode): Int = when (r) { RepeatMode.OFF -> R.string.repeat_off; RepeatMode.ALL -> R.string.repeat_all; RepeatMode.ONE -> R.string.repeat_one }

/** The light under a button whose panel is open, dp across: clear of what is over the row (user 12-29; it was as large as the finger's 48dp place). */
internal const val UNDER = 34f

@Composable
private fun Button(item: () -> PlateauRows.Item, g: Glyph, color: () -> Color, glyph: Float, label: Int, onClick: () -> Unit,
                   /** A round light under it: what it opens is open. [named] in place of [label], [at] its menu's place. */
                   under: Color? = null, named: String? = null, at: String? = null, /** Said of one that is on or off, or of how it is. */ isOn: Boolean? = null, state: String? = null) {
    val there by live { item().alpha > 0.01f }
    if (!there) return
    val desc = named ?: stringResource(label)
    val mark = at ?: when (g) { Glyph.LIST -> "queue_p"; Glyph.PLAY, Glyph.PAUSE -> "play"; Glyph.NEXT -> "next"; Glyph.PREV -> "prev"; Glyph.SHUFFLE -> "shuffle"
        Glyph.REPEAT, Glyph.REPEAT_ONE -> "repeat"; Glyph.PLUS, Glyph.CHECK -> "plus"; Glyph.HEART, Glyph.HEART_FILL -> "like"; Glyph.MORE_V -> "more_p"; else -> "" }
    // (BitChord study 12-12: a short haptic by meaning for play/pause, skip and a like)
    val haptic = when (g) { Glyph.PLAY, Glyph.PAUSE -> Haptics.Kind.PLAY; Glyph.NEXT, Glyph.PREV -> Haptics.Kind.SKIP
        Glyph.PLUS, Glyph.HEART -> Haptics.Kind.LIKE; else -> null }
    val view = androidx.compose.ui.platform.LocalView.current
    Box(Modifier.goes { item().box }.then(if (mark.isEmpty()) Modifier else Modifier.ciMark(mark).menuAnchor(mark)).graphicsLayer { alpha = item().alpha }
        .tap(Mark.PLAYER_ICON, desc) { haptic?.let { Haptics.play(view, it) }; onClick() }
        .semantics { if (isOn != null) selected = isOn; if (state != null) stateDescription = state }, contentAlignment = Alignment.Center) {
        if (under != null) Box(Modifier.size(UNDER.dp).background(under, androidx.compose.foundation.shape.CircleShape))
        // (the glyph at its own size, old IconView.sizeDp, not its box's share)
        val icon = Modifier.sized { LBox.square(0f, 0f, item().sp * glyph) }
        if (g == Glyph.PLAY || g == Glyph.PAUSE) PlayPauseIcon(g == Glyph.PAUSE, color, icon) else GlyphIcon(g, color, icon)
    }
}
