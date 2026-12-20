package com.oneuibook.siren.next.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.ci.LocalCiQuiet
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Progress
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.CoverStage
import com.oneuibook.siren.next.ui.NowStrip
import com.oneuibook.siren.next.ui.Plateau
import com.oneuibook.siren.next.ui.PlateauActions
import com.oneuibook.siren.next.ui.PlayerAccent
import com.oneuibook.siren.next.ui.StageBack
import com.oneuibook.siren.next.ui.StageGround
import com.oneuibook.siren.next.ui.place
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * What the settings' player preview needs from the shell: the app's window, as the player is laid out for it, and
 * whether the real player stands beside the pages now (a split), where the preview is not shown: the player itself
 * changes there (docs/SETTINGS_REGROUP_PLAN.md §5).
 */
class PreviewHost(val win: WindowSpec, val beside: Boolean)

val LocalPreviewHost = androidx.compose.runtime.compositionLocalOf<PreviewHost?> { null }

object PlayerPreviewSize {
    /** The preview above the list: at most this share of the page's height … */
    const val SHARE = 0.4f
    /** … and at most this tall, dp. */
    const val MAX_H = 320f
    /** A page at least this wide has the preview at its left and the list at its right, dp. */
    const val WIDE_PAGE = 600f
    /** The preview's column on a wide page: this share of the page's width. */
    const val WIDE_SHARE = 0.42f
    /** Room around the picture, dp. */
    const val PAD = 12f

    /** The preview's band above the list on a page [pageW] × [pageH] dp (0: none, the page is wide). */
    fun band(pageW: Float, pageH: Float): Float = if (pageW >= WIDE_PAGE) 0f else minOf(pageH * SHARE, MAX_H)

    /** The preview's column at the left of a page [pageW] dp wide (0: none, the page is narrow). */
    fun column(pageW: Float): Float = if (pageW >= WIDE_PAGE) pageW * WIDE_SHARE else 0f

    /** How much a pane [w] × [h] dp is drawn smaller to fit [boxW] × [boxH] dp less [PAD] around. */
    fun scale(w: Float, h: Float, boxW: Float, boxH: Float): Float =
        if (w <= 0f || h <= 0f) 0f else minOf((boxW - 2 * PAD) / w, (boxH - 2 * PAD) / h).coerceAtLeast(0f)
}

/** The preview's root (tests find it; nothing inside it carries a tag or a meaning of its own). */
const val TAG_PLAYER_PREVIEW = "player_preview"

/**
 * Settings > 화면 꾸미기 > 플레이어 화면's picture of the player (3.7.0 S4, user 12-20 "플래토, 음량바, 재생중 바같은거
 * 선택할때 미리보기 추가"): the player as it opens in this window, drawn smaller into the box it is given, by the
 * player's own parts ([Layout.compute], [StageBack]/[CoverStage], [Plateau], [NowStrip]); the [Looks] switches below it
 * change it as they are turned, since it reads the same values the player does. Not [PlayerScreen] a second time: that
 * one has the app's side effects (the narrow crop's screen, the split's share, the lyrics' clock, Canvas).
 *
 * The playing song (or the last one) at a third of its length, playing (the wave moves), its place held still; a
 * stand-in song with no cover when there is none. Touches go nowhere and it says nothing to TalkBack.
 */
@Composable
internal fun PlayerPreview(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as? SirenApp ?: return
    val host = LocalPreviewHost.current
    if (host?.beside == true) return
    val d = LocalDensity.current
    val conf = LocalConfiguration.current
    val win = host?.win ?: WindowSpec(conf.screenWidthDp.toFloat(), conf.screenHeightDp.toFloat(), density = d.density)
    val kind = WindowKind.of(win)
    // (a split window shows the player over the whole window when it is not beside the pages: the full player)
    val lay = Layout.compute(win, if (kind.split) Progress(open = 1f, expand = 1f) else Progress(open = 1f),
        stripShow = Looks.strip, face = Looks.plateauFace, volume = Looks.volumeBar)
    val s0 by app.store.state.collectAsState()
    val ready by app.art.ready.collectAsState()
    val standIn = stringResource(R.string.app_name)
    val track = s0.track ?: remember(standIn) { Track(TrackId.of(Source.LOCAL, "preview"), standIn, "", durationMs = STAND_IN_MS) }
    val art = ready[track.id]
    val dur = track.durationMs.takeIf { it > 0 } ?: STAND_IN_MS
    // (speed 0: playing, so the wave moves, but the place stays where it is)
    val s: PlayerState = s0.copy(track = track, playback = s0.playback.copy(playing = true, positionMs = dur / 3, speed = 0f, durationMs = dur))
    val label = com.oneuibook.siren.next.outputLabel(app)
    val dark = LocalLook.current.dark
    val o = lay.content
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.testTag(TAG_PLAYER_PREVIEW).clearAndSetSemantics { }
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center) {
        val k = PlayerPreviewSize.scale(o.w, o.h, maxWidth.value, maxHeight.value)
        if (k <= 0f) return@BoxWithConstraints
        // the picture: the pane's own box, k as large; inside it every dp is k dp (the layout's lengths unchanged)
        // (the player's pane is black under its background, as in PlayerScreen; a song with no cover yet shows that)
        Box(Modifier.requiredSize((o.w * k).dp, (o.h * k).dp).clip(RoundedCornerShape(PREVIEW_RADIUS.dp)).background(Color.Black)) {
            CompositionLocalProvider(LocalDensity provides Density(d.density * k, d.fontScale), LocalCiQuiet provides true) {
                Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(o.w.dp, o.h.dp)) {
                    fun Modifier.at(b: LBox) = this.place(b.offset(-o.l, -o.t))
                    // (the strip's glass blurs what is behind it here, the preview's own background and cover)
                    val back = rememberHazeState()
                    Box(Modifier.fillMaxSize().hazeSource(back)) {
                        StageBack(art, dark = dark)
                        CoverStage(art, lay.cover.offset(-o.l, -o.t), if (o.t <= 0.5f) win.insets.top else 0f,
                            phone = lay.sheetTravel > 1f, mirror = lay.mirror, wash = lay.wash, dark = dark, radius = lay.coverRadius)
                    }
                    val from = stringResource(R.string.strip_playing_from)
                    NowStrip(lay.strip.offset(-o.l, -o.t), lay.stripAlpha, lay.stripWide, 0f, art?.cover, from,
                        s.context.name.ifEmpty { track.album }, label, dark, onTap = {}, onOutput = {}, back = back,
                        wash = if (Looks.plateauGlow) s.palette.glow.take(2) else null, count = s.context.count,
                        content = lay.stripContent, face = Looks.plateauFace)
                    val pl = lay.plateau
                    Box(Modifier.at(pl)) {
                        Plateau(s, LBox(0f, 0f, pl.w, pl.h), 0f, lay.form, label, Still, dark = dark, face = Looks.plateauFace,
                            glow = Looks.plateauGlow,
                            accent = PlayerAccent.animated(app.browse.app, Looks.plateauFace, dark, s.palette.corners.firstOrNull() ?: 0)) {
                            StageGround(art, LBox(o.l - pl.l, o.t - pl.t, o.r - pl.l, o.b - pl.t), lay.cover.offset(-pl.l, -pl.t),
                                phone = lay.sheetTravel > 1f, mirror = lay.mirror, dark = dark)
                        }
                    }
                }
            }
        }
    }
}

/** The stand-in song's length, ms (no song played yet). */
private const val STAND_IN_MS = 210_000L
/** The picture's corners, dp of the picture (the player's own lengths are drawn smaller inside it). */
private const val PREVIEW_RADIUS = 14f

/** The preview's buttons: none does anything; the volume bar shows half full. */
private object Still : PlateauActions {
    override fun toggle() {}
    override fun next() {}
    override fun previous() {}
    override fun seek(ms: Long) {}
    override fun shuffle() {}
    override fun repeat() {}
    override fun add() {}
    override fun more() {}
    override fun output() {}
    override fun volume(): Float = 0.5f
}
