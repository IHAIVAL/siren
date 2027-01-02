package com.oneuibook.siren.next.desktop.design

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Desk
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.browse.mark
import com.oneuibook.siren.next.browse.pressed
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import com.oneuibook.siren.next.ui.PlayPauseIcon

/**
 * Something to press: lit under the mouse, ringed at the keyboard, [tip] once the mouse rests on it. [menu]: at the mouse's right
 * button and under a finger that stays. Held down it is lit stronger; [gives]: and drawn a little smaller, as buttons that are an icon
 * are. Rows, tiles and words keep their size, unlike the phone's. [twice]: at a double click's second
 * press. The first does what it does at once: waiting whether another comes would hold every single press up. [middle]: at the mouse's
 * middle button. [song]: the one it goes to, shown in the [tip]'s stead while it is known.
 */
internal fun Modifier.hit(onClick: () -> Unit, tip: String? = null, mark: Mark = Mark.ICON, menu: (() -> Unit)? = null, twice: (() -> Unit)? = null, on: Boolean = true,
                          middle: (() -> Unit)? = null, song: (() -> Desk.TipSong?)? = null, gives: Boolean = false): Modifier =
    if (!on) this else mark(mark, tip, menu, middle, song).then(if (twice == null) Modifier.press(menu, onClick) else Modifier.composed {
        val t = remember { Twice() }
        Modifier.pointerInput(t) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).let { if (it.type == PointerEventType.Press) t.down = it.changes.first().uptimeMillis } } }
            .press(menu) { if (t.second()) twice() else onClick() }
    }).pressed(gives)

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.press(menu: (() -> Unit)?, onClick: () -> Unit): Modifier =
    combinedClickable(interactionSource = null, indication = null, role = Role.Button, onLongClick = menu, onClick = onClick)

/** Whether a press is the second of a double click. */
internal class Twice {
    /** When the pointer went down last, ms; the keyboard's presses have none. */
    var down = NONE
    private var before = NONE

    fun second(): Boolean {
        val t = down
        down = NONE
        val yes = t != NONE && before != NONE && t - before <= WITHIN_MS
        before = if (yes) NONE else t
        return yes
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
        /** Windows' own, unless the user changed it. */
        const val WITHIN_MS = 500L
    }
}

/** The name of a button that has none written on it. */
internal fun Modifier.named(name: String): Modifier = semantics { contentDescription = name }

/** An icon to press, 32 by 32. */
@Composable
internal fun IconButton(icon: BIcon, name: String, modifier: Modifier = Modifier, ink: Color = LocalLook.current.text, size: Int = Sizes.ICON, box: Int = Sizes.CONTROL, ground: Color = Color.Transparent,
                        enabled: Boolean = true, flip: Boolean = false, mark: Mark = Mark.ICON, onClick: () -> Unit) =
    Box(modifier.size(box.dp).hit(onClick, name, mark, on = enabled, gives = true).named(name).background(ground, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, if (enabled) ink else LocalLook.current.text3, Modifier.size(size.dp).graphicsLayer { scaleX = if (flip) -1f else 1f })
    }

/** The same with one of the player's glyphs. */
@Composable
internal fun GlyphButton(glyph: Glyph, name: String, modifier: Modifier = Modifier, ink: Color = LocalLook.current.text, size: Int = 19, box: Int = Sizes.CONTROL, ground: Color = Color.Transparent,
                         enabled: Boolean = true, mark: Mark = Mark.ICON, song: (() -> Desk.TipSong?)? = null, onClick: () -> Unit) =
    Box(modifier.size(box.dp).hit(onClick, name, mark, on = enabled, song = song, gives = true).named(name).background(ground, CircleShape), contentAlignment = Alignment.Center) {
        GlyphIcon(glyph, if (enabled) ink else ink.copy(alpha = ink.alpha * 0.4f), Modifier.size(size.dp))
    }

/** ⏯ on its round [ground], [size] across: one shape that changes, as the phone's does. */
@Composable
internal fun PlayPauseButton(playing: Boolean, name: String, modifier: Modifier, ink: Color, ground: Color, size: Int, onClick: () -> Unit) =
    Box(modifier.size(size.dp).hit(onClick, name, gives = true).named(name).background(if (Zn.a) Color.Transparent else ground, CircleShape), contentAlignment = Alignment.Center) {
        PlayPauseIcon(playing, if (Zn.a) ground else ink, Modifier.size((if (Zn.a) size * 3 / 4 else size / 2).dp))
    }

/** A button that is on or off: its colour goes over from [off] to [on]. */
@Composable
internal fun SwitchedButton(glyph: Glyph, name: String, now: Boolean, on: Color, off: Color, size: Int, box: Int, onClick: () -> Unit) {
    val k = rememberGoing(if (now) 1f else 0f, tween(Times.HOVER), "switched")
    Box(Modifier.size(box.dp).hit(onClick, name, gives = true).named(name), contentAlignment = Alignment.Center) { GlyphIcon(glyph, { lerp(off, on, k()) }, Modifier.size(size.dp)) }
}

/** ♡, which fills as its song is liked, growing into its own size. [of]: the song; another one's is as it is at once. */
@Composable
internal fun HeartButton(of: Any?, liked: Boolean, name: String, modifier: Modifier, ink: Color, on: Color, onClick: () -> Unit) =
    Box(modifier.size(Sizes.CONTROL.dp).hit(onClick, name, gives = true).named(name), contentAlignment = Alignment.Center) {
        val k = key(of) { rememberGoing(if (liked) 1f else 0f, tween(Times.LIKE, easing = Curves.ARRIVE), "like") }
        Icon(BIcon.HEART, ink, Modifier.size(16.dp).graphicsLayer { alpha = 1f - k() })
        Icon(BIcon.HEART_FILL, on, Modifier.size(16.dp).graphicsLayer { val a = k(); alpha = a; scaleX = 0.8f + 0.2f * a; scaleY = scaleX })
    }

/** What comes with the mouse [over] something, and stays for as long as it takes to fade; [content] is told how much of it is seen. */
@Composable
internal fun Comes(over: Boolean, content: @Composable (seen: () -> Float) -> Unit) {
    val seen = rememberGoing(if (over) 1f else 0f, tween(Times.HOVER), "over")
    val left by remember { computedStateOf { seen() > 0f } }
    if (over || left) content(seen)
}

/** It rises into its place as it is [seen]. */
internal fun Modifier.rises(seen: () -> Float): Modifier = graphicsLayer { alpha = seen(); translationY = (1f - alpha) * 4.dp.toPx() }

/** A button with a word on it. [main]: the one the place is there for. */
@Composable
internal fun WordButton(label: String, modifier: Modifier = Modifier, icon: BIcon? = null, main: Boolean = false, enabled: Boolean = true, ground: Color? = null, rim: Color? = null, onClick: () -> Unit) {
    val look = LocalLook.current
    val fill = ground ?: if (main) look.accent else look.soft
    val ink = if (main) Color.White else look.text
    Row(modifier.alpha(if (enabled) 1f else 0.4f).height(Sizes.CONTROL.dp).hit(onClick, mark = Mark.BUTTON, on = enabled).background(fill, SquircleShape).then(if (rim != null) Modifier.border(1.dp, rim, SquircleShape) else Modifier)
        .padding(start = if (icon != null) 11.dp else 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, ink, Modifier.size(15.dp))
        Words(label, ink(13.5f, ink, STRONG), Modifier.padding(start = if (icon != null) 6.dp else 0.dp))
    }
}

/** A word to press that has no ground of its own: "모두 보기". [on]: what it opens is there. */
@Composable
internal fun WordLink(label: String, modifier: Modifier = Modifier, ink: Color = LocalLook.current.text2, size: Float = 12.5f, weight: FontWeight = PLAIN, on: Boolean = false, onClick: () -> Unit) =
    Box(modifier.height(26.dp).hit(onClick, mark = Mark.TABLE).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) { Words(label, ink(size, if (on) LocalLook.current.accent else ink, if (on) STRONG else weight)) }

/** A small word in a thin frame: the sound's figures. [letters]: how they are drawn, without the frame. */
@Composable
internal fun Tag(text: String, ink: Color, modifier: Modifier = Modifier, rim: Color = ink.copy(alpha = 0.45f), onClick: (() -> Unit)? = null, tip: String? = null, letters: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Words(text, tagInk(ink), modifier.then(if (onClick != null) Modifier.hit(onClick, tip, Mark.BUTTON) else Modifier).border(1.dp, rim, shape).padding(horizontal = TAG_SIDE, vertical = 2.dp).then(letters))
}

/** The letters of a [Tag], and what is left of them and right. */
internal fun tagInk(ink: Color) = ink(11f, ink, STRONG)
internal val TAG_SIDE = 6.dp

/** ⌄, or ⌃, in the icons' stroke. */
@Composable
internal fun Chevron(ink: Color, modifier: Modifier = Modifier, up: Boolean = false, box: Int = 12) = Canvas(modifier.size(box.dp)) {
    val u = size.width / 12f
    val a = if (up) 7.6f else 4.4f
    val b = if (up) 4.4f else 7.6f
    drawPath(Path().apply { moveTo(2.6f * u, a * u); lineTo(6f * u, b * u); lineTo(9.4f * u, a * u) }, ink, style = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** ☰ in the icons' stroke. */
@Composable
internal fun MenuButton(name: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ink = LocalLook.current.text
    Canvas(modifier.size(Sizes.CONTROL.dp).hit(onClick, name, gives = true).named(name)) {
        val u = 18.dp.toPx() / 24f
        val o = Offset((size.width - 24f * u) / 2f, (size.height - 24f * u) / 2f)
        for (y in listOf(6.5f, 12f, 17.5f)) drawLine(ink, o + Offset(4f * u, y * u), o + Offset(20f * u, y * u), 1.9f * u, StrokeCap.Round)
    }
}

/** The right panel's switch: a window with its right part marked, filled while the panel is there. */
@Composable
internal fun PanelButton(on: Boolean, name: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    val ink = if (on) look.accent else look.text
    Canvas(modifier.size(Sizes.CONTROL.dp).hit(onClick, name, gives = true).named(name)) {
        val u = 18.dp.toPx() / 24f
        val o = Offset((size.width - 24f * u) / 2f, (size.height - 24f * u) / 2f)
        drawRoundRect(ink, o + Offset(3.2f * u, 4.6f * u), Size(17.6f * u, 14.8f * u), CornerRadius(3.4f * u), style = Stroke(1.8f * u))
        if (on) drawRoundRect(ink, o + Offset(14.4f * u, 7.2f * u), Size(3.8f * u, 9.6f * u), CornerRadius(1.2f * u))
        else drawLine(ink, o + Offset(14.6f * u, 5f * u), o + Offset(14.6f * u, 19f * u), 1.8f * u)
    }
}

/** The way to the small window: a window with a small one in its corner. */
@Composable
internal fun MiniButton(name: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ink = LocalLook.current.text
    Canvas(modifier.size(Sizes.CONTROL.dp).hit(onClick, name, gives = true).named(name)) {
        val u = 17.dp.toPx() / 24f
        val o = Offset((size.width - 24f * u) / 2f, (size.height - 24f * u) / 2f)
        drawRoundRect(ink, o + Offset(2.9f * u, 4.4f * u), Size(18.2f * u, 15.2f * u), CornerRadius(3.4f * u), style = Stroke(1.9f * u))
        drawRoundRect(ink, o + Offset(11.6f * u, 11.4f * u), Size(7f * u, 5.8f * u), CornerRadius(1.5f * u))
    }
}

/** [on] at a double click here, wherever a drag has not begun. */
internal fun Modifier.twice(on: () -> Unit): Modifier = composed {
    val t = remember { Twice() }
    val go by rememberUpdatedState(on)
    pointerInput(t) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (waitForUpOrCancellation() == null) return@awaitEachGesture
            t.down = down.uptimeMillis
            if (t.second()) go()
        }
    }
}
