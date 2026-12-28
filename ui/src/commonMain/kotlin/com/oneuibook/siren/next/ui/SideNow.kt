package com.oneuibook.siren.next.ui

import android.os.PowerManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.ClipOrder
import com.oneuibook.siren.next.browse.AlbumMotion
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.KeptImage
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SourceMarks
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind

/**
 * The song that plays, as the PC's panel has it ([SidePane]): its Canvas as tall as there is room for, or its cover, whole; what it is
 * called, whose it is and what it sounds like; and the next three songs. The large one opens the player over the whole window.
 */
@Composable
internal fun SideNow(app: SirenApp, s: PlayerState, motion: PlayerMotion, actions: PlateauActions, modifier: Modifier) = BoxWithConstraints(modifier) {
    val t = s.track ?: return@BoxWithConstraints
    val wide = maxWidth.value - 2 * SidePane.PAD
    val font = LocalDensity.current.fontScale
    // (the next songs have their place under a cover; under a tall clip the names have theirs, a title of two lines too, and what
    // comes after them starts at the panel's foot)
    val cover = minOf(wide, maxHeight.value - (NAMES_ONE + NEXT) * font).coerceAtLeast(LEAST)
    val most = (maxHeight.value - NAMES * font).coerceAtLeast(LEAST)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = SidePane.PAD.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Face(app, s, t, wide, cover, most) { motion.run(motion.open, 1f) }
        Names(app, s, t, motion, actions, if (cover < wide && songClip(app, t).let { it != null && it.tall }) NAMES * font else 0f)
        Next(app, s, motion)
    }
}

/** The clip [id] shows in the player ([ClipOrder], [CanvasLook]); null: its cover. */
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
 * The cover [cover] dp large, or a tall clip as [wide] as the panel and no higher than [most]: what is too much of it goes at its head and
 * foot alike, down to [CUT] of its height in width, and from there on it grows narrower.
 */
@Composable
private fun Face(app: SirenApp, s: PlayerState, t: Track, wide: Float, cover: Float, most: Float, open: () -> Unit) {
    val look = LocalLook.current
    val clip = songClip(app, t)
    val shape = clip?.shape ?: 1f
    val tall = clip?.tall == true
    val h = if (tall) minOf(wide / shape, most) else cover
    val w = if (tall) minOf(wide, h * maxOf(shape, CUT)) else cover
    val form = RoundedCornerShape(ROUND.dp)
    val name = stringResource(R.string.side_whole)
    Box(Modifier.size(w.dp, h.dp).testTag(TAG_SIDE_FACE).clip(form).tap(open).semantics { contentDescription = name }) {
        Crossfade(t.artUrl, animationSpec = tween(FACE_MS), label = "sideCover") { url -> Art(url, Modifier.fillMaxSize(), form, px = 960) }
        // (the clip whole in width, or in height where that is short of the place, over the cover once a picture of it is there)
        if (clip != null) Crossfade(clip, animationSpec = tween(FACE_MS), label = "sideClip") { c ->
            val pw = maxOf(w, h * shape); val ph = pw / shape
            val file = ph * c.h / c.picH.coerceAtLeast(1)
            val up = (h - ph) / 2f - file * (c.cut?.top ?: 0) / c.h.coerceAtLeast(1)
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset(((w - pw) / 2f).dp, up.dp).requiredSize(pw.dp, file.dp)) {
                c.still?.let { KeptImage(it, Modifier.fillMaxSize(), ContentScale.FillBounds, Alignment.Center, 1280) }
                if (!c.stillOnly) AlbumMotion.Layer(c, Modifier.fillMaxSize(), plays = s.playback.playing)
            }
        }
        Box(Modifier.fillMaxSize().border(0.7.dp, look.coverRim, form))
    }
}

@Composable
private fun Names(app: SirenApp, s: PlayerState, t: Track, motion: PlayerMotion, actions: PlateauActions, /** At least as high, dp. */ least: Float) {
    val ink = LocalInk.current
    val soft = ink.copy(alpha = 0.62f)
    Column(Modifier.fillMaxWidth().heightIn(min = least.dp).padding(start = 4.dp, top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(t.title, style = TextStyle(color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 2.dp)) {
                    val style = TextStyle(color = soft, fontSize = 14.sp)
                    BasicText(t.artist, Modifier.weight(1f, fill = false).tap { actions.artist() }, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (t.album.isNotEmpty()) {
                        BasicText(" · ", style = style)
                        BasicText(t.album, Modifier.weight(1f, fill = false).tap { openAlbum(app, t) }, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            val liked = t.liked || t.appLiked
            SideButton(if (liked) BIcon.HEART_FILL else BIcon.HEART, stringResource(if (liked) R.string.unlike else R.string.a11y_like), 21f, ink = if (liked) LocalLook.current.accent else ink) { AppLike.toggle(app) }
            SideButton(BIcon.INFO, stringResource(R.string.side_info), 20f) { motion.showAsideInfo(true) }
            SideButton(BIcon.MORE_V, stringResource(R.string.a11y_more), 19f, Modifier.menuAnchor("more")) { actions.more() }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Quality.source(s)?.let { SourceMarks(listOf(it), 15.dp) }
            Quality.line(s).firstOrNull()?.let {
                BasicText(it, Modifier.weight(1f, fill = false).menuAnchor("quality").tap { actions.quality() }, style = TextStyle(color = soft, fontSize = 12.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.weight(0.01f))
            val light = if (ink.dark) 1f else 0f
            // (a film stands larger than here: its button opens the player with it)
            if (!s.output.remote && app.videos.has(t)) {
                val awake = !savesPower()
                Chip(stringResource(R.string.video_chip), false, light = light, mark = "side_video") { if (!app.videos.wanted(t)) app.videos.press(t, false, awake); motion.run(motion.open, 1f) }
            }
            val canvas by app.canvas.ready.collectAsState()
            val covers by app.canvas.covers.collectAsState()
            if (canvas[t.id] != null && Looks.canvas != CanvasStore.Mode.OFF) {
                val on = !CanvasLook.offForNow && t.id !in covers
                Chip("Canvas", on, light = light, mark = "side_canvas") { if (!on) CanvasLook.offForNow = false; app.canvas.showCover(t.id, on) }
            }
        }
    }
}

@Composable
private fun Next(app: SirenApp, s: PlayerState, motion: PlayerMotion) {
    if (s.upNext.isEmpty()) return
    val ink = LocalInk.current
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(stringResource(R.string.side_next), Modifier.weight(1f), style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold))
        BasicText(stringResource(R.string.side_queue_open), Modifier.tap { motion.openAside(SideTab.QUEUE) }.padding(6.dp), style = TextStyle(color = ink.copy(alpha = 0.62f), fontSize = 12.5.sp, fontWeight = FontWeight.Medium))
    }
    s.upNext.take(3).forEachIndexed { i, n ->
        Row(Modifier.fillMaxWidth().tap { app.playFromQueue(i) }.padding(start = 4.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Art(n.artUrl, Modifier.size(40.dp), RoundedCornerShape(6.dp), px = 132)
            Column(Modifier.weight(1f).padding(start = 11.dp, end = 8.dp)) {
                BasicText(n.title, style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(n.artist, style = TextStyle(color = ink.copy(alpha = 0.62f), fontSize = 12.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Box(Modifier.height(10.dp))
}

/** The page of the album [t] is on, where the song says which. */
private fun openAlbum(app: SirenApp, t: Track) {
    val m = app.browse
    when (t.id.source) {
        Source.LOCAL -> app.library.byId()[t.id.value]?.let { f -> m.open(Route.Detail(LocalLibrary.groupItem(f.albumKey, listOf(f), true))) }
        Source.YTM -> if (t.albumId.isNotEmpty()) m.openItem(Ytm.item(YtmItem(YtmKind.ALBUM, t.albumId, t.album)).copy(image = t.artUrl), null)
        Source.SPOTIFY -> if (t.albumId.isNotEmpty()) m.open(Route.Detail(BrowseItem("album", t.albumId, "spotify:album:${t.albumId}", t.album, image = t.artUrl)))
        else -> {}
    }
}

/** Its picture's width over its height, and whether it stands taller than a cover. */
private val Clip.shape: Float get() = w.toFloat() / picH.coerceAtLeast(1)
private val Clip.tall: Boolean get() = !onCover && shape < 0.95f

internal const val TAG_SIDE_FACE = "side_pane_face"
/** The height of the names with a title of two lines and of one, and of the next songs, dp. */
private const val NAMES = 122f
private const val NAMES_ONE = 88f
private const val NEXT = 200f
/** The widest a tall clip is cut to, and the smallest a cover or a clip gets, dp. */
private const val CUT = 4f / 5f
private const val LEAST = 120f
private const val ROUND = 14f
private const val FACE_MS = 320
