package com.oneuibook.siren.next.desktop.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.desktop.design.Chevron
import com.oneuibook.siren.next.desktop.design.GlyphButton
import com.oneuibook.siren.next.desktop.design.HeartButton
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.LocalBeat
import com.oneuibook.siren.next.desktop.design.LocalGround
import com.oneuibook.siren.next.desktop.design.MiniButton
import com.oneuibook.siren.next.desktop.design.PlayPauseButton
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Slider
import com.oneuibook.siren.next.desktop.design.SwitchedButton
import com.oneuibook.siren.next.desktop.design.TAG_SIDE
import com.oneuibook.siren.next.desktop.design.Tag
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.canvasOf
import com.oneuibook.siren.next.desktop.design.clock
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.named
import com.oneuibook.siren.next.desktop.design.tagInk
import com.oneuibook.siren.next.desktop.design.turnCanvas
import com.oneuibook.siren.next.desktop.design.under
import com.oneuibook.siren.next.desktop.ffi.savingBattery
import com.oneuibook.siren.next.desktop.turnsVolume
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import com.oneuibook.siren.next.ui.QualityLook
import com.oneuibook.siren.next.ui.menuAnchor
import com.oneuibook.siren.next.ui.seekWave
import kotlinx.coroutines.delay

internal const val TAG_BAR = "pc_bar"
internal const val TAG_DEVICE = "pc_device"
internal const val TAG_MINI_BUTTON = "pc_mini_button"
internal const val TAG_VIDEO_CHIP = "pc_video_chip"
internal const val TAG_CANVAS_CHIP = "pc_canvas_chip"

/**
 * The playing song along the window's foot, always there (user 12-28 "cider 참고할것"): its cover, title and ♡ with its quality under them; the
 * buttons over the time; at the right where it plays, how loud, the small window and the whole one. The lyrics and the queue are the upper row's
 * ([PanelTabs]). The one plateau, as a line ([PlayCard] is it as a card). [window]: how wide the window is, whose ground is around the bar.
 */
@Composable
internal fun PlayBar(p: Player, s: PlayerState, time: PlayTime, window: Float) {
    val look = LocalLook.current
    val w = window - 2 * Sizes.GAP
    val t = s.track
    val volume = if (window < 760f) 40 else if (window < 1024f) 56 else if (com.oneuibook.siren.next.desktop.design.Zn.on) 112 else 84
    // (the right end but for the device's name: the insides of its button, the loudness, the two windows' buttons, the bar's own end)
    val end = DEVICE_SIDES + Sizes.CONTROL + volume + 6f + 2 * Sizes.CONTROL + 12f + 14f
    val said = rememberTextMeasurer().measure(p.app.output().name, ink(13f, look.text, STRONG), maxLines = 1).size.width
    val name = minOf(with(LocalDensity.current) { said.toDp().value } + 1f, NAME_MOST)
    // (where the time's line would be a short one beside it the device is its picture alone, user 12-28 "로갈리 재생바 너무 짧은데")
    val named = w - 2f * (end + name) >= NAMED_FROM
    val mid = (w - 2f * (end + if (named) name else -NAME_SIDES)).coerceAtMost(w - 2f * TITLE_LEAST).coerceIn(BUTTONS, 520f)
    val soft = look.text2
    val rail = look.text.copy(alpha = if (LocalGround.current?.covered == true) 0.24f else 0.14f)
    // (what a double click's first press shut or opened is as it was, under the whole window)
    var was by remember { mutableStateOf<PanelTab?>(null) }
    Box(Modifier.fillMaxWidth().height(Sizes.BAR.dp).testTag(TAG_BAR).turnsVolume(p.app, p.app.wheels)) {
        Row(Modifier.align(Alignment.CenterStart).padding(start = 12.dp).width(((w - mid) / 2f - 28f).dp), verticalAlignment = Alignment.CenterVertically) {
            Art(t?.artUrl, Modifier.size(if (com.oneuibook.siren.next.desktop.design.Zn.on) 80.dp else 52.dp).onGloballyPositioned { p.shell.barCover = it.boundsInRoot() }.then(if (t == null) Modifier else Modifier.hit({ was = p.shell.panel; p.shell.open(PanelTab.NOW) }, mark = Mark.BUTTON, twice = { p.shell.open(was); p.shell.whole(true) }).named(stringResource(R.string.pc_now))),
                RoundedCornerShape(8.dp), px = 320, rim = true)
            if (t == null) Words(stringResource(R.string.pc_nothing), ink(13f, soft), Modifier.padding(start = 12.dp))
            else Column(Modifier.padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f, fill = false)) {
                        Words(t.title, ink(if (com.oneuibook.siren.next.desktop.design.Zn.on) 17f else Sizes.BODY, look.text, STRONG), Modifier.hit(p::album, mark = Mark.BUTTON))
                        Words(t.artist, ink(if (com.oneuibook.siren.next.desktop.design.Zn.on) 13.5f else Sizes.SMALL, soft), Modifier.hit(p::artist, mark = Mark.BUTTON))
                    }
                    Heart(p, s, look.text, look.accent, Modifier.padding(start = 8.dp))
                }
                val known = Quality.of(s) != null || Quality.spotifyApp(s)
                // (often it is known a moment after its song: the title does not jump down and up again meanwhile)
                var line by remember { mutableStateOf(known) }
                LaunchedEffect(t.id, known) { if (!known) delay(QUALITY_COMES); line = known }
                if (known || line) Box(Modifier.padding(top = 2.dp).height(TAG_HIGH * lettersUp())) { QualityTag(p, s, soft) }
            }
        }
        Column(Modifier.align(Alignment.Center).width(mid.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Controls(p, s, look.text, soft, look.accent, look.text, look.bg, if (com.oneuibook.siren.next.desktop.design.Zn.on) 50 else 36, if (com.oneuibook.siren.next.desktop.design.Zn.on) 29 else 22, box = if (com.oneuibook.siren.next.desktop.design.Zn.on) 44 else Sizes.CONTROL) }
            // (under the buttons: user 12-28 "난 재생바가 아래인게 더 좋아")
            SeekRow(p, s, time, look.accent, rail, soft, 10f, Modifier.padding(top = if (com.oneuibook.siren.next.desktop.design.Zn.on) 4.dp else 2.dp))
        }
        Row(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Tail(p, s, look.text, soft, look.accent, rail, volume, tabs = false, name = if (named) name else 0f)
            MiniButton(stringResource(R.string.pc_mini), Modifier.padding(start = 6.dp).testTag(TAG_MINI_BUTTON)) { p.shell.mini(true) }
            IconButton(BIcon.EXPAND, stringResource(R.string.pc_whole), ink = look.text, size = 16) { if (t != null) p.shell.whole(true) }
        }
    }
}

/** ⇄ ⏮ ▶ ⏭ ↻ on the bar, dp: the middle is never narrower. */
private const val BUTTONS = 4f * (Sizes.CONTROL + 6f) + 36f
/** What the device's button has beside its name, and the most the name takes, dp. */
private const val DEVICE_SIDES = 4f + 9f + 18f + 6f + 3f + 12f + 8f + 4f
private const val NAME_MOST = 110f
private const val NAME_SIDES = 6f + 3f
/** From this width of the middle on, dp, there is room for the device's name beside it. */
private const val NAMED_FROM = 320f
/** What the middle leaves at an end: the cover, ♡, the gaps, and 110 of the title. */
private const val TITLE_LEAST = 12f + 52f + 12f + 110f + 8f + 32f + 16f
/** A line with the quality's [Tag] in it, at Windows' own size of letters. */
internal val TAG_HIGH = 18.5.dp
/** How long the quality's line is kept free for a song whose quality is not known yet, ms. */
private const val QUALITY_COMES = 4000L

@Composable
internal fun Heart(p: Player, s: PlayerState, ink: Color, on: Color, modifier: Modifier = Modifier) {
    val liked = s.track?.let { it.liked || it.appLiked } == true
    HeartButton(s.track?.id, liked, stringResource(if (liked) R.string.pc_unlike else R.string.pc_like), modifier, ink, on) { p.like() }
}

/** 영상, left of the heart: only on a song that is a video, and while it plays here. */
@Composable
internal fun VideoChip(p: Player, s: PlayerState, modifier: Modifier = Modifier) {
    val videos = p.app.videos
    val t = s.track
    if (t == null || s.output.remote || !videos.has(t)) return
    val on = videos.wanted(t)
    Small(stringResource(R.string.video_chip), on, modifier.testTag(TAG_VIDEO_CHIP)) { videos.press(t, on, !savingBattery()) }
}

/** Canvas, in the same place: the settings' own switch for every song, on a song that has one or, while it is off, may have one ([canvasOf]). */
@Composable
internal fun CanvasChip(p: Player, s: PlayerState, modifier: Modifier = Modifier) {
    val t = s.track ?: return
    val app = p.app
    // (its video stands there instead)
    if (!s.output.remote && app.videos.has(t) && app.videos.wanted(t)) return
    val on = canvasOf(app, t.id) ?: return
    Small("Canvas", on, modifier.testTag(TAG_CANVAS_CHIP)) { if (!on) app.canvas.showCover(t.id, false); app.turnCanvas(!on) }
}

/** ⇄ ⏮ ▶ ⏭ ↻; [ground] and [glyph]: the round button's, [play] dp wide. [all]: with the two at the ends. */
@Composable
internal fun RowScope.Controls(p: Player, s: PlayerState, ink: Color, soft: Color, on: Color, ground: Color, glyph: Color, play: Int, skip: Int, box: Int = Sizes.CONTROL, all: Boolean = true) {
    val playing = s.playback.playing
    if (all) SwitchedButton(Glyph.SHUFFLE, stringResource(R.string.shuffle), s.shuffle, on, soft, 18, box, p::shuffle)
    GlyphButton(Glyph.PREV, stringResource(R.string.pc_previous), ink = ink, size = skip, box = box, song = p::songBefore, onClick = p::previous)
    PlayPauseButton(playing, stringResource(if (playing) R.string.pc_pause else R.string.play), Modifier.testTag("pc_play"), glyph, ground, play, p::toggle)
    GlyphButton(Glyph.NEXT, stringResource(R.string.pc_next), ink = ink, size = skip, box = box, song = p::nextSong, onClick = p::next)
    if (all) SwitchedButton(if (s.repeat == RepeatMode.ONE) Glyph.REPEAT_ONE else Glyph.REPEAT, stringResource(R.string.pc_repeat), s.repeat != RepeatMode.OFF, on, soft, 18, box, p::repeat)
}

/** The time, the bar it is moved by, the song's length or what is left. [wave]: how high the phone's wave rises on it while it plays, dp. */
@Composable
internal fun SeekRow(p: Player, s: PlayerState, time: PlayTime, ink: Color, rail: Color, soft: Color, wave: Float, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val beat = LocalBeat.current
    Now(time, soft)
    Slider({ time.part }, stringResource(R.string.pc_seek), Modifier.weight(1f).padding(horizontal = 8.dp), ink, rail, enabled = s.track != null, over = { to, y, held ->
        beat.wave(held).let { if (it > 0f) seekWave(to, y, wave.dp.toPx(), it, beat.ms, ink) }
    }, tip = if (time.length > 0) { k -> clock((k * time.length).toLong()) } else null) { k ->
        val to = (k * time.length).toLong()
        time.ms = to
        p.seek(to)
    }
    Ends(time, soft)
}

/** How much larger than Windows has them the letters are, 1 at least: what is as wide as its words grows by it. */
@Composable
internal fun lettersUp() = LocalDensity.current.fontScale.coerceAtLeast(1f)

/** The song's length, or what is left of it. As wide as its longest, for the bar not to move with the seconds. */
@Composable
private fun Ends(time: PlayTime, soft: Color) {
    val total = Looks.showTotal
    val longest = clock(time.length).length + if (total) 0 else 1
    Words(if (time.length > 0) Looks.endTime(time.length, if (total) 0 else time.second, ::clock, total) else "–:––", ink(11.5f, soft), Modifier.width((if (longest <= 5) 36.dp else (longest * 7).dp) * lettersUp()))
}

/** (alone, for nothing else to be drawn anew with each second) */
@Composable
private fun Now(time: PlayTime, soft: Color) = Words(if (time.length > 0) clock(time.second) else "–:––", ink(11.5f, soft).copy(textAlign = TextAlign.End), Modifier.width(36.dp * lettersUp()))

/** What is known of the sound, never a guess: as much of [Quality.short] as there is room for, or with [all] of every figure. The mouse resting on it has them all. */
@Composable
internal fun QualityTag(p: Player, s: PlayerState, ink: Color, modifier: Modifier = Modifier, all: Boolean = false) {
    val quality = Quality.of(s)
    val steps = quality?.steps() ?: if (Quality.spotifyApp(s)) listOf(stringResource(R.string.quality_by_app)) else return
    val tip = stringResource(R.string.pc_quality) + if (quality == null) "" else " · ${steps.first()}"
    val said = if (all || quality == null) steps else steps.dropWhile { it != quality.short() }
    val measurer = rememberTextMeasurer()
    val style = tagInk(ink)
    BoxWithConstraints(modifier) {
        val room = constraints.maxWidth - with(LocalDensity.current) { (TAG_SIDE * 2).roundToPx() }
        QualityWords(p, said.firstOrNull { measurer.measure(it, style, maxLines = 1).size.width <= room } ?: said.last(), tip, ink)
    }
}

@Composable
private fun QualityWords(p: Player, text: String, tip: String, ink: Color) {
    val beat = LocalBeat.current
    val dark = LocalLook.current.dark
    // (the letters as they are, and their colours over them)
    val letters = if (!Looks.rainbow) Modifier else Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        beat.ms
        drawContent()
        drawRect(QualityLook.brush(size.width, ink.toArgb(), if (dark) 0f else 1f), blendMode = BlendMode.SrcIn)
    }
    Tag(text, if (Looks.rainbow) ink.copy(alpha = 1f) else ink, Modifier.menuAnchor("quality"), rim = ink.copy(alpha = 0.45f), onClick = p.menus::sound, tip = tip, letters = letters)
}

/** The lyrics' button and the queue's, [on] while what they open is there: in the window's upper row and on the whole player's card. */
@Composable
internal fun PanelTabs(shell: ShellState, ink: Color, on: Color, modifier: Modifier = Modifier, lit: Color = Color.Transparent) {
    val tab = if (shell.whole) shell.wholeTab else shell.panel
    @Composable fun toggle(g: Glyph, name: String, t: PanelTab, go: () -> Unit) =
        GlyphButton(g, name, modifier, ink = if (tab == t) on else ink, ground = if (tab == t) lit else Color.Transparent, onClick = go)
    toggle(Glyph.LYRICS, stringResource(R.string.set_lyrics), PanelTab.LYRICS, shell::lyrics)
    toggle(Glyph.LIST, stringResource(R.string.pc_queue), PanelTab.QUEUE, shell::queue)
}

/** The lyrics and the queue with [tabs], where it plays, how loud. [name]: the most the device's name takes, dp; 0: it is its picture alone, and says its name as the mouse rests on it. */
@Composable
internal fun RowScope.Tail(p: Player, s: PlayerState, ink: Color, soft: Color, on: Color, rail: Color, volume: Int, lit: Color = Color.Transparent, tabs: Boolean = true, name: Float = NAME_MOST) {
    if (tabs) PanelTabs(p.shell, ink, on, lit = lit)
    val out = p.app.output()
    val away = s.output.elsewhere
    val bare = name <= 0f
    Row(Modifier.padding(horizontal = 4.dp).height(Sizes.CONTROL.dp).menuAnchor("device").testTag(TAG_DEVICE).background(if (lit != Color.Transparent) lit else LocalLook.current.under, SquircleShape)
        .hit(p.menus::output, if (bare) out.name else stringResource(R.string.pc_devices)).then(if (bare) Modifier.named(out.name) else Modifier).padding(start = 9.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(out.glyph, if (away) on else ink, Modifier.size(18.dp))
        if (!bare) Words(out.name, ink(13f, if (away) on else ink, STRONG), Modifier.padding(start = 6.dp, end = 3.dp).widthIn(max = name.dp))
        Chevron(if (away) on else soft, up = true)
    }
    val app = p.app
    val level = app.loud.shown
    GlyphButton(if (level in 0f..0.001f) Glyph.VOLUME_LOW else Glyph.VOLUME, stringResource(R.string.pc_mute), ink = if (level < 0f) soft else ink, onClick = p::mute)
    Slider({ app.loud.shown.coerceAtLeast(0f) }, stringResource(R.string.pc_volume), Modifier.width(volume.dp), ink, rail, enabled = level >= 0f, turn = 0.05f, moves = { app.loud.set(it, false) }) { app.loud.set(it, true) }
}

