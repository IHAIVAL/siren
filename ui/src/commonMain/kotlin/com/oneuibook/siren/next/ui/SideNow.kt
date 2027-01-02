package com.oneuibook.siren.next.ui

import android.graphics.RectF
import android.os.PowerManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.ClipOrder
import com.oneuibook.siren.next.browse.AlbumMotion
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.pageLine
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.CanvasFit
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track

/**
 * What plays, over the whole panel beside a tablet's page ([SidePane]): the cover as wide as that, uncut, and its mirror ([MirrorCanvas])
 * over and under it, as on the player (user 2026-12-28 17:01 KST "제목도 필요가 없지", "지금처럼 앨범을 보여주는게 아니라 미러까지 보여줘"); what it is
 * called stands on the row along the window's foot. A tall Canvas has all of it. It is a card as the page beside it is, and opens the
 * player over the whole window; pulled up, the song's info comes over it ([SidePane]), which the line at its foot tells of.
 */
@Composable
internal fun SideNow(app: SirenApp, s: PlayerState, win: WindowSpec, motion: PlayerMotion, modifier: Modifier) {
    val look = LocalLook.current
    val form = RoundedCornerShape(Layout.splitR(win).dp)
    val name = stringResource(R.string.side_whole)
    BoxWithConstraints(modifier.clip(form)) {
        val t = s.track ?: return@BoxWithConstraints
        val w = maxWidth.value; val h = maxHeight.value
        Box(Modifier.fillMaxSize().testTag(TAG_SIDE_FACE).tap { motion.run(motion.open, 1f) }.semantics { contentDescription = name }) {
            val arts by app.art.ready.collectAsState()
            LaunchedEffect(t.id) { app.art.want(t) }
            val art = remember { arrayOfNulls<Art>(1) }.let { held -> arts[t.id]?.also { held[0] = it } ?: held[0] }
            // (the next song's comes over the last one's, which stays whole under it; a coarse mirror gives way to the fine one of the same cover without a fade)
            if (art != null) AnimatedContent(art, transitionSpec = { fadeIn(tween(FACE_MS)) togetherWith fadeOut(snap(FACE_MS)) }, contentKey = { it.cover }, label = "sideCover") { Cover(it, w, h) }
            // (over the cover, once a picture of it is there)
            val clip = songClip(app, t)
            DisposableEffect(clip) { SidePane.clip = clip?.takeIf { !it.onCover }?.let { it.w.toFloat() / it.picH.coerceAtLeast(1) } ?: Float.NaN; onDispose { SidePane.clip = Float.NaN } }
            Crossfade(clip, animationSpec = tween(FACE_MS), label = "sideClip") { c -> if (c != null) Moving(app, c, w, h, s.playback.playing) }
        }
        Box(Modifier.fillMaxSize().border(1.dp, pageLine(look.dark), form))
        val info = stringResource(R.string.side_info)
        // (a tap does it too, and it is what a screen reader finds)
        Box(Modifier.align(Alignment.BottomCenter).size(LINE_W.dp, LINE_H.dp).tap(Mark.PLAYER_ICON, info) { motion.showAsideInfo(true) }.semantics { contentDescription = info; role = Role.Button }, contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.padding(bottom = 7.dp).size(39.dp, 8.dp).background(Color.Black.copy(alpha = 0.3f), CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 5.dp).background(Color.White.copy(alpha = 0.85f), CircleShape))
            }
        }
    }
}

/** The cover [a] in the middle of a place [w] × [h] dp, whole, and round it its mirror. */
@Composable
private fun Cover(a: Art, w: Float, h: Float) {
    val side = minOf(w, h)
    val at = LBox.ltwh((w - side) / 2f, (h - side) / 2f, side, side)
    val cover = remember(a) { a.cover.asImageBitmap() }
    Box(Modifier.fillMaxSize()) {
        Mirrored(a.sheet, at)
        Image(cover, null, Modifier.offset(at.l.dp, at.t.dp).size(side.dp), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    }
}

@Composable
private fun Mirrored(sheet: MirrorCanvas.Sheet?, at: LBox) {
    val pen = remember { MirrorCanvas.Pen() }
    Canvas(Modifier.fillMaxSize()) {
        if (sheet != null) drawIntoCanvas { MirrorCanvas.draw(it.androidCanvas, sheet, RectF(at.l * density, at.t * density, at.r * density, at.b * density), 1f, pen) }
    }
}

/** The clip [t] shows in the player ([ClipOrder], [CanvasLook]); null: its cover. */
@Composable
private fun songClip(app: SirenApp, t: Track): Clip? {
    val canvas by app.canvas.ready.collectAsState()
    val moving by app.motion.ready.collectAsState()
    val own by app.myMotion.ready.collectAsState()
    val hides by app.myMotion.hides.collectAsState()
    val covers by app.canvas.covers.collectAsState()
    if (t.id in covers || savesPower()) return null
    val (a, b, c) = CanvasLook.lists(canvas, moving, own)
    return remember(a, b, c, hides, Looks.motionFirst) { ClipOrder.shown(a, b, c, Looks.motionFirst, phoneSide = false, hide = hides) }[t.id]
}

@Composable
private fun savesPower(): Boolean = LocalContext.current.let { c -> remember(c) { c.getSystemService(PowerManager::class.java) } }?.isPowerSaveMode == true

/**
 * [c] in a place [w] × [h] dp: a tall one over all of it, what is too much of it cut at both ends alike; a wider one as wide as it, in the
 * middle of its own glow and melting into it as in the player over the whole window ([StillFace]; user 12-29 13:14 KST "그 폰에서 쓰는 미러 그대로
 * 보여주면 되는거야..!"; until then it stood hard-edged on a mirror of its own); a moving cover in the cover's place, on the cover's mirror.
 */
@Composable
private fun Moving(app: SirenApp, c: Clip, w: Float, h: Float, plays: Boolean) {
    val shape = c.w.toFloat() / c.picH.coerceAtLeast(1)
    val side = minOf(w, h)
    val soft = CanvasFit.OPEN_SOFT * w
    val at = when {
        c.onCover -> LBox.ltwh((w - side) / 2f, (h - side) / 2f, side, side)
        // (no room over and under it for the two to melt into each other: it has all of it)
        (h - w / shape) / 2f < soft -> LBox(0f, 0f, w, h)
        else -> (w / shape).let { LBox.ltwh(0f, (h - it) / 2f, w, it) }
    }
    val pw = maxOf(at.w, at.h * shape); val ph = pw / shape
    val file = ph * c.h / c.picH.coerceAtLeast(1)
    val whole = LBox.ltwh(at.l + (at.w - pw) / 2f, at.t + (at.h - ph) / 2f - file * (c.cut?.top ?: 0) / c.h.coerceAtLeast(1), pw, file)
    val scope = rememberCoroutineScope()
    val show = remember { ClipShow(scope, app.clips) }
    LaunchedEffect(c.file) { show.prime(listOf(c)) }
    val pic = show.still(c) ?: return
    val stage = LBox(0f, 0f, w, h)
    Box(Modifier.fillMaxSize()) {
        StillFace(show, c, pic, CanvasFit.Placed(at, whole, soft, soft, soft), stage, stage, { 1f }, glow = !c.onCover, round = if (c.onCover) 0f else -1f) { m ->
            if (!c.stillOnly) AlbumMotion.Layer(c, m, plays = plays)
        }
    }
}

internal const val TAG_SIDE_FACE = "side_pane_face"
/** The finger's place round the line at the card's foot, dp; the line is as the music bar's grabber ([Strip]). */
private const val LINE_W = 88f
private const val LINE_H = 32f
private const val FACE_MS = 320
