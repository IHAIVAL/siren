package com.oneuibook.siren.next.desktop.shell

import android.graphics.RectF
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.desktop.design.AtHand
import com.oneuibook.siren.next.desktop.design.Chevron
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.KeyName
import com.oneuibook.siren.next.desktop.design.MovingCover
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.rememberCoverClip
import com.oneuibook.siren.next.desktop.frame.kept
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ui.StageBack
import com.oneuibook.siren.next.ui.menuAnchor

internal const val TAG_WHOLE = "pc_whole"
internal const val TAG_WHOLE_CLOSE = "pc_whole_close"
internal const val TAG_CARD_PLAYER = "pc_play_card"

/** Where the parts of the whole window's player stand, dp (docs/PC_FOUNDATION_PLAN.md 4.6). */
internal class WholeSpot(w: Float, h: Float, side: Boolean) {
    private val room = h - Sizes.TOP
    /** The cover is always all there, whatever the window's shape. */
    val cover = minOf(w * 0.38f, room - Sizes.TOP - GAP - CARD).coerceAtLeast(120f)
    /** The card is as wide as the cover, but for its buttons' sake never under [CARD_MIN]. */
    val card = maxOf(cover, CARD_MIN)
    val left = if (side) (w * 0.06f).coerceAtLeast(56f) + (card - cover) / 2f else (w - cover) / 2f
    val cardLeft = left - (card - cover) / 2f
    val top = Sizes.TOP + (room - cover - GAP - CARD) / 2f - 6f
    /** What stands at the right of it: from here to the window's side. */
    val words = left + cover + maxOf((w * 0.06f), 48f, (card - cover) / 2f + 32f)
    val wordsW = w - words - 56f

    companion object {
        const val GAP = 16f
        const val CARD = 170f
        const val CARD_MIN = 340f
    }
}

/**
 * The playing song over the whole window: at the left its cover, whole, with its mirror on four sides, and under it the one plateau as a
 * card with everything the play bar has; at the right the lyrics or the queue, from under the upper row to the window's foot. Nothing
 * lies along the foot (user 12-24: "전체화면 아래에 깔지말고 왼쪽으로 보내야"), and the way out comes where the mouse nears it ([AtHand]).
 */
@Composable
internal fun WholePlayer(p: Player, s: PlayerState, time: PlayTime, art: Art?) {
    val dark = LocalLook.current.let { remember(it.accent) { Look(true, it.accent, second = Color.White.copy(alpha = 0.68f)) } }
    CompositionLocalProvider(LocalLook provides dark) {
        BoxWithConstraints(Modifier.fillMaxSize().background(GROUND).hit({}, mark = Mark.NONE).testTag(TAG_WHOLE)) {
            val w = maxWidth.value
            val h = maxHeight.value
            val side = p.shell.wholeTab
            val at = remember(w, h, side != null) { WholeSpot(w, h, side != null) }
            val clip = rememberCoverClip(p.app, s.track?.id)
            val own by p.app.motionArt.ready.collectAsState()
            val moving by p.app.motion.ready.collectAsState()
            // (Apple's moving cover stands on its own first picture, its mirror and ground too, as on the phone)
            val shown = s.track?.id?.let { id -> own[id]?.takeIf { clip != null && clip === moving[id] } } ?: art
            Crossfade(shown, Modifier.fillMaxSize(), tween(260), label = "whole") { a -> if (a != null) Ground(a, at) }
            MovingCover(p.app.clips, clip, s.playback.playing, Modifier.offset(at.left.dp, at.top.dp).size(at.cover.dp))
            Box(Modifier.offset(at.left.dp, at.top.dp).size(at.cover.dp).hit({}, stringResource(R.string.pc_whole_leave_twice), Mark.NONE, twice = { p.shell.whole(false) }))
            PlayCard(p, s, time, at.card, Modifier.offset(at.cardLeft.dp, (at.top + at.cover + WholeSpot.GAP).dp))
            if (side != null) Box(Modifier.offset(at.words.dp, Sizes.TOP.dp).size(at.wordsW.dp, (h - Sizes.TOP).dp)) {
                if (side == PanelTab.QUEUE) QueueView(p, s, Modifier.padding(bottom = 12.dp), now = false)
                else LyricsSide(p, s, whole = true)
            }
            AtHand(Alignment.TopStart, PaddingValues(start = 12.dp, top = 6.dp, end = 64.dp, bottom = 64.dp), Modifier.kept()) {
                Row(Modifier.height(Sizes.CONTROL.dp).testTag(TAG_WHOLE_CLOSE).hit({ p.shell.whole(false) }, mark = Mark.BUTTON).background(PLATE, SquircleShape).border(1.dp, Color.White.copy(alpha = 0.12f), SquircleShape)
                    .padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chevron(Color.White, box = 14)
                    Words(stringResource(R.string.close), ink(13.5f, Color.White, STRONG), Modifier.padding(start = 6.dp))
                    KeyName("Esc", Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.14f), Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

/** The album's ground, the cover's mirror melting sideways into it before the lyrics begin, and the cover. */
@Composable
private fun Ground(a: Art, at: WholeSpot) = Box(Modifier.fillMaxSize()) {
    StageBack(a, dark = true)
    val pen = remember { MirrorCanvas.Pen() }
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val l = at.left.dp.toPx()
        val c = at.cover.dp.toPx()
        val x = size.width
        drawRect(Brush.horizontalGradient(0f to Color.Black, (l + c * 1.01f) / x to Color.Black, ((l + c * 1.34f) / x).coerceAtMost(0.999f) to Color.Transparent, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }) {
        val sheet = a.sheet ?: return@Canvas
        val l = at.left.dp.toPx()
        val t = at.top.dp.toPx()
        val c = at.cover.dp.toPx()
        drawIntoCanvas { MirrorCanvas.draw(it.androidCanvas, sheet, RectF(l, t, l + c, t + c), 1f, pen) }
    }
    Image(remember(a) { a.cover.asImageBitmap() }, null, Modifier.offset(at.left.dp, at.top.dp).size(at.cover.dp), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
}

/** The one plateau as a card. */
@Composable
private fun PlayCard(p: Player, s: PlayerState, time: PlayTime, w: Float, modifier: Modifier) {
    val white = Color.White
    val soft = white.copy(alpha = 0.68f)
    val card = RoundedCornerShape(20.dp)
    val rail = white.copy(alpha = 0.24f)
    Column(modifier.width(w.dp).height(WholeSpot.CARD.dp).testTag(TAG_CARD_PLAYER).background(PLATE, card).border(1.dp, white.copy(alpha = 0.12f), card)
        .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(s.track?.title.orEmpty(), ink(Sizes.SECTION, white, STRONG, -0.01f, 1.25f))
                Words(listOfNotNull(s.track?.artist, s.track?.album?.ifEmpty { null }).joinToString(" · "), ink(13f, soft), Modifier.padding(top = 1.dp).hit(p::artist, mark = Mark.BUTTON))
            }
            Heart(p, s, white, white)
            IconButton(BIcon.MORE, stringResource(R.string.pc_more), Modifier.menuAnchor("more"), ink = white, onClick = p.menus::more)
        }
        SeekRow(p, s, time, white, rail, soft, Modifier.padding(top = 8.dp, end = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Controls(p, s, white, soft, white, white, Color.Black, 42, 25, box = 36)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (w >= 380f) QualityTag(p, s, soft)
            Spacer(Modifier.weight(1f))
            Tail(p, s, white, soft, white, rail, if (w >= 420f) 84 else 56, lit = white.copy(alpha = 0.18f))
        }
    }
}

private val GROUND = Color(0xFF0B0B0D)
/** What lies under white words over the cover: they are to be read over a white cover too. */
private val PLATE = Color(0xFF0C0C10).copy(alpha = 0.46f)
