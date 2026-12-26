package com.oneuibook.siren.next.desktop.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Slider
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.clock
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.pane
import com.oneuibook.siren.next.desktop.design.twice
import com.oneuibook.siren.next.desktop.frame.kept
import com.oneuibook.siren.next.layout.LyricsLook
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality

internal const val TAG_MINI = "pc_mini"
internal const val TAG_MINI_COVER = "pc_mini_cover"

/** What the small window looks like: its size alone says it, and the user draws that at its edges. */
internal enum class MiniForm {
    /** The play bar in little. */
    BAR,
    /** The cover, with everything over it. */
    SQUARE,
    /** The same, and a few lines of the lyrics under it. */
    TALL;

    companion object {
        /** dp. */
        const val LOW = 124f
        const val LONG = 1.25f
        /** The bar has the ♡ from this width on. */
        const val HEART = 380f

        fun of(w: Float, h: Float) = when {
            h < LOW -> BAR
            h >= w * LONG -> TALL
            else -> SQUARE
        }
    }
}

/**
 * The app's window made small and kept over the others (docs/DESIGN.md 14), [w] by [h] dp: the playing song alone, in the play bar's
 * own parts. Its buttons are always there, as a finger has no way to call them. All of the rest moves the window, and pressed
 * twice makes it large again; Windows does both by itself where the window's frame is the app's.
 */
@Composable
internal fun MiniWindow(p: Player, s: PlayerState, time: PlayTime, w: Float, h: Float) = Box(Modifier.fillMaxSize().testTag(TAG_MINI)) {
    // (under the buttons: two quick presses of one of them are not for it)
    Box(Modifier.fillMaxSize().twice { p.shell.mini(false) })
    when (MiniForm.of(w, h)) {
        MiniForm.BAR -> MiniBar(p, s, time, w, h)
        MiniForm.SQUARE -> MiniCover(p, s, time, minOf(w, h), Modifier.align(Alignment.Center))
        MiniForm.TALL -> Column(Modifier.fillMaxSize().pane(RectangleShape, rim = false)) {
            MiniCover(p, s, time, w)
            // (the lines keep a margin of their own, a little wider than the cover's words have)
            LyricsSide(p, s, Modifier.weight(1f).requiredWidth((w + 2 * (LyricsLook.LINE_IN - SIDE)).dp), few = true) { SongFacts(s, w) }
        }
    }
}

/** The cover [side] dp wide and high, whole, with the song's name and its buttons on its foot and the window's in its corner. */
@Composable
private fun MiniCover(p: Player, s: PlayerState, time: PlayTime, side: Float, modifier: Modifier = Modifier) = Box(modifier.size(side.dp).testTag(TAG_MINI_COVER)) {
    val t = s.track
    val white = Color.White
    // (in a very low window the song's line has no room between its names and the buttons)
    val small = side < SMALL
    Art(t?.artUrl, Modifier.fillMaxSize(), RectangleShape, px = 640, keep = true)
    Box(Modifier.fillMaxSize().background(if (small) SHADE_SMALL else SHADE))
    Row(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 5.dp).kept()) {
        val plate = Modifier.drawBehind { drawCircle(Color.Black.copy(alpha = 0.38f), 13.dp.toPx()) }
        Larger(p, white, plate)
        Shut(p, white, plate)
    }
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = (if (small) 10f else SIDE).dp, end = (if (small) 6 else 10).dp, bottom = (if (small) 6 else 12).dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(t?.title ?: stringResource(R.string.pc_nothing), ink(15f, white, STRONG, line = 1.25f))
                if (t != null) Words(t.artist, ink(Sizes.SMALL, white.copy(alpha = 0.72f), line = 1.25f))
            }
            if (t != null) Heart(p, s, white, white, Modifier.kept())
        }
        if (!small) Line(p, s, time, white, white.copy(alpha = 0.28f), Modifier.padding(top = 2.dp, end = 4.dp))
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = if (small) 0.dp else 1.dp).kept(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Controls(p, s, white, white, white, white, Color.Black, 38, 22, all = false)
        }
    }
}

/** One row over a taskbar or under a browser's tabs. */
@Composable
private fun MiniBar(p: Player, s: PlayerState, time: PlayTime, w: Float, h: Float) = Box(Modifier.fillMaxSize().pane(RectangleShape, rim = false)) {
    val look = LocalLook.current
    val t = s.track
    Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(t?.artUrl, Modifier.size(minOf(h - 24f, w / 5f).dp).testTag(TAG_MINI_COVER), RoundedCornerShape(9.dp), px = 320, rim = true, keep = true)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
            Words(t?.title ?: stringResource(R.string.pc_nothing), ink(Sizes.BODY, look.text, STRONG, line = 1.25f))
            if (t != null) Words(t.artist, ink(Sizes.SMALL, look.text2, line = 1.25f))
            Line(p, s, time, look.accent, look.text.copy(alpha = 0.22f), Modifier.padding(top = 2.dp))
        }
        if (t != null && w >= MiniForm.HEART) Heart(p, s, look.text, look.accent, Modifier.kept())
        Row(Modifier.kept(), Arrangement.spacedBy(if (w >= MiniForm.HEART) 4.dp else 0.dp), Alignment.CenterVertically) {
            Controls(p, s, look.text, look.text2, look.accent, look.text, look.bg, 36, 20, all = false)
        }
        Column(Modifier.padding(start = 2.dp).kept()) {
            Shut(p, look.text2)
            Larger(p, look.text2)
        }
    }
}

/** The song's line without its times, which are said over it. */
@Composable
private fun Line(p: Player, s: PlayerState, time: PlayTime, ink: Color, rail: Color, modifier: Modifier) =
    Slider({ time.part }, stringResource(R.string.pc_seek), modifier.kept().fillMaxWidth(), ink, rail, enabled = s.track != null, tip = if (time.length > 0) { k -> clock((k * time.length).toLong()) } else null) { k ->
        val to = (k * time.length).toLong()
        time.ms = to
        p.seek(to)
    }

@Composable
private fun Larger(p: Player, ink: Color, modifier: Modifier = Modifier) = IconButton(BIcon.EXPAND, stringResource(R.string.pc_mini_leave), modifier, ink = ink, size = 13) { p.shell.mini(false) }

@Composable
private fun Shut(p: Player, ink: Color, modifier: Modifier = Modifier) = IconButton(BIcon.CLOSE, stringResource(R.string.close), modifier, ink = ink, size = 10) { p.shell.shut() }

/** What stands under the cover of a song without timed words: its album, and what it sounds like. */
@Composable
private fun SongFacts(s: PlayerState, w: Float) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val look = LocalLook.current
    val t = s.track
    Column(Modifier.requiredWidth((w - 2 * SIDE).dp)) {
        if (t != null && t.album.isNotBlank()) Words(t.album, ink(Sizes.BODY, look.text, STRONG), lines = 2)
        Quality.of(s)?.steps()?.firstOrNull()?.let { Words(it, ink(Sizes.SMALL, look.text2), Modifier.padding(top = 3.dp)) }
    }
}

/** How far the words stand from the cover's edge, dp, and how narrow a cover is for them. */
private const val SIDE = 14f
private const val SMALL = 150f
/** (dark enough under the names for a white cover too) */
private val SHADE = shade(0f to 0.30f, 0.22f to 0f, 0.42f to 0f, 0.70f to 0.52f, 1f to 0.78f)
private val SHADE_SMALL = shade(0f to 0.34f, 0.36f to 0.52f, 1f to 0.78f)
private fun shade(vararg at: Pair<Float, Float>) = Brush.verticalGradient(*Array(at.size) { at[it].first to Color.Black.copy(alpha = at[it].second) })
