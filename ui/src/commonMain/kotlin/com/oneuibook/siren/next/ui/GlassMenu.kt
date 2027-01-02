package com.oneuibook.siren.next.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import com.oneuibook.siren.next.browse.DeskBar
import com.oneuibook.siren.next.browse.LocalDesk
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.Type
import com.oneuibook.siren.next.browse.rightPress
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.look.glass
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.keysHome
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.Sheet
import com.oneuibook.siren.next.browse.SheetRow
import com.oneuibook.siren.next.ci.ciMark
import com.oneuibook.siren.next.look.softEdges
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * One row of a menu (old GlassMenu.Entry): its title, an icon (a player [glyph] or a browse [icon]), a check
 * ([checked]; [checkable] keeps the check column), and what a tap does. [stays]: a tap runs it and leaves the menu open,
 * its title read again from [retitle] (fine steps: the lyrics' size and sync).
 */
class MenuEntry(
    val title: String,
    val icon: BIcon? = null,
    val glyph: Glyph? = null,
    val checked: Boolean = false,
    val checkable: Boolean = false,
    val stays: Boolean = false,
    val retitle: (() -> String)? = null,
    /** Drawn faint (a device that cannot be controlled from here; N4). */
    val dim: Boolean = false,
    /** A small line under the title, cut off where it ends (the PC's menus draw it). */
    val under: String? = null,
    val kind: Kind = Kind.ROW,
    val run: () -> Unit = {},
) {
    /** A row to press; or words that are not: what the rows under them are ([HEAD]), or something said ([NOTE]). */
    enum class Kind { ROW, HEAD, NOTE }
}

/**
 * The app's one menu (docs/NEXT_FIX_PLAN.md 17–23; old GlassMenu.java): a glass popover that grows out of the button
 * that opened it, or a sheet from the bottom with the song on top. One at a time; Back closes it before anything else.
 * Buttons that open one mark themselves with [menuAnchor]; the popover grows from the marked button the finger last went
 * down on (old anchorOf(v)).
 */
class MenuHost {
    sealed interface Shown
    /** [pointed]: [anchor] is a PC's pointer, which the card stands right of wherever there is room. */
    class Pop(val anchor: Rect, val heading: String?, val entries: List<MenuEntry>, val minWDp: Float = 0f, val pointed: Boolean = false) : Shown
    class BottomSheet(val title: String, val subtitle: String, val art: String?, val entries: List<MenuEntry>) : Shown

    var shown by mutableStateOf<Shown?>(null)
        private set
    /** Closing: the shown popover plays its way out, then [shown] goes. */
    var closing by mutableStateOf(false)
        private set
    private var serial = 0
    var key by mutableStateOf(0)
        private set

    /** Marked buttons (root px), and where the last touch went down. */
    internal val anchors = HashMap<String, Rect>()
    internal var lastDown = Offset.Unspecified

    /** How many bottom sheets stand over the app: each counts itself and takes Back itself ([Sheet]). */
    internal var sheets by mutableIntStateOf(0)
    /** What else stands over the app with a Back of its own (the cover editor). */
    var others: () -> Boolean = { false }

    /** Something stands over the app: a Back is not for the pages or the player under it. */
    val open: Boolean get() = shown != null || sheets > 0 || others()

    /** The marked button under the last touch, else a point there (old anchorOf(v)). */
    fun anchor(prefer: String? = null): Rect {
        val p = lastDown
        if (p.isSpecified) anchors.values.firstOrNull { it.contains(p) }?.let { return it }
        prefer?.let { anchors[it] }?.let { return it }
        return if (p.isSpecified) Rect(p, p) else Rect.Zero
    }

    /** A popover at the pointer: where the last press went down, whatever button is there (a PC's menus). */
    internal fun point(entries: List<MenuEntry>) = show(Pop(if (lastDown.isSpecified) Rect(lastDown, lastDown) else Rect.Zero, null, entries, pointed = true))

    /** A popover from [anchor] (old GlassMenu.show / sheet: [heading] makes it the player's titled popover). */
    fun pop(entries: List<MenuEntry>, heading: String? = null, anchor: Rect = anchor(), minWDp: Float = 0f) = show(Pop(anchor, heading, entries, minWDp))

    /** A sheet from the bottom with [title] / [subtitle] / [art] on top (old GlassMenu.bottomSheet). */
    fun sheet(title: String, subtitle: String, art: String?, entries: List<MenuEntry>) = show(BottomSheet(title, subtitle, art, entries))

    /** The open popover's rows replaced in place, with no new opening (a list read again while it is open; N4). */
    fun update(entries: List<MenuEntry>) {
        val s = shown as? Pop ?: return
        if (closing) return
        shown = Pop(s.anchor, s.heading, entries, s.minWDp, s.pointed)
    }

    private fun show(s: Shown) {
        // (the same button again while its popover leaves: that one comes back from where it is, its rows as they are now)
        val was = shown
        if (!(closing && was is Pop && s is Pop && was.anchor == s.anchor && was.heading == s.heading)) key = ++serial
        closing = false; shown = s
    }

    /** The shown popover plays its way out. */
    fun dismiss() { if (shown is Pop) closing = true }

    internal fun gone(k: Int) { if (k == key) { shown = null; closing = false } }
}

val LocalMenus = staticCompositionLocalOf<MenuHost?> { null }

/** Whose buttons these are where the same ones are in two places of the window ([PlayBar], and the player shut under its foot): the places are kept apart. */
internal val LocalAnchorsOf = staticCompositionLocalOf { "" }

/** Marks a button a menu grows out of (its bounds in the window, kept current). */
fun Modifier.menuAnchor(key: String): Modifier = composed {
    val h = LocalMenus.current
    val name = LocalAnchorsOf.current + key
    if (h == null) this else onGloballyPositioned { h.anchors[name] = it.boundsInRoot() }
}

/** On the app's root: where each touch goes down, before anything under it takes it (for [MenuHost.anchor]). */
fun Modifier.menuTouches(host: MenuHost): Modifier = pointerInput(host) {
    awaitEachGesture {
        val d = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        host.lastDown = d.position
    }
}

/** Old GlassMenu metrics (dp): row height, the gap to the safe area's top and bottom, the side margins. */
private const val ROW_DP = 48f
private const val EDGE_V_DP = 8f
private const val EDGE_H_DP = 16f
private const val EDGE_H_WIDE_DP = 24f
private const val RADIUS_DP = 26f

/** The popover's way in, and out: how long, how much smaller (docs/SMALL_MOTION_PLAN.md 2). */
private val POP_IN = spring<Float>(dampingRatio = 1f, stiffness = 520f)
private const val POP_OUT_MS = 150
private const val POP_OUT_SHRINK = 0.01f

// (old popTint / popText / popStroke at the default glass level: dense enough for the text over any cover, either theme)
private fun popTint(dark: Boolean) = Color(if (dark) 0xE6161618 else 0xEBFAFAFC)
private fun popText(dark: Boolean) = Color(if (dark) 0xFFFFFFFF else 0xFF0A0A0C)
private fun popText2(dark: Boolean) = Color(if (dark) 0x99FFFFFF else 0x99000000)
private fun popStroke(dark: Boolean) = Color(if (dark) 0x33FFFFFF else 0x24000000)
// (3.6.0: checked rows in the app's accent, Settings > 화면 > 강조 색상; was red always)
private val ACCENT: Color @Composable get() = com.oneuibook.siren.next.browse.LocalLook.current.accent

/**
 * The menu layer over the whole app: draws the shown menu. Compose it last, over the player; the app's root carries
 * [menuTouches].
 */
@Composable
fun MenuLayer(host: MenuHost, dark: Boolean, modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier) {
        BackHandler(enabled = host.shown is MenuHost.Pop) { host.dismiss() }
        when (val s = host.shown) {
            is MenuHost.Pop -> Popover(host, s, host.key, dark)
            is MenuHost.BottomSheet -> {
                val k = host.key
                // (one opened from another's row stands by itself: the first, closed as it leaves, closed the second too)
                androidx.compose.runtime.key(k) {
                    var tick by remember(k) { mutableStateOf(0) }
                    Sheet(key = "menu$k", title = s.title, subtitle = s.subtitle, art = s.art, onClose = { host.gone(k) }) { dismiss ->
                        s.entries.forEach { e ->
                            val title = remember(e, tick) { if (tick == 0) e.title else e.retitle?.invoke() ?: e.title }
                            SheetRow(title, e.icon ?: BIcon.NOTE, color = if (e.checked) ACCENT else null) {
                                if (e.stays) { e.run(); tick++ } else { dismiss(); e.run() }
                            }
                        }
                    }
                }
            }
            null -> {}
        }
    }
}

/**
 * The popover (old GlassMenu onMeasure / onProgress / onClosing): down from its button when it fits, else up, else the
 * side with more room; inside the safe area with 8dp above and below and 16dp (24dp from 600dp) at the sides; never the
 * whole height (one row stays free); start edge on the button's start, or end on its end for a button on the end half,
 * centred on a centred button. It grows from that corner: scale 0.9 → 1 on a critically damped spring (stiffness 520),
 * the glass in over the first 70 %, the rows from 15 %. It leaves from how it stands, whole, in 150 ms and one hundredth
 * smaller (docs/SMALL_MOTION_PLAN.md 2, user 12-23 on the film), and what is under it takes touches from that moment on,
 * under the card itself too: it lies over the button it came from.
 */
@Composable
private fun Popover(host: MenuHost, s: MenuHost.Pop, key: Int, dark: Boolean) {
    val v = remember(key) { Animatable(0f) }
    // (how much of it is still there: 1 but while it leaves, or comes back before it had left)
    val stay = remember(key) { Animatable(1f) }
    LaunchedEffect(key, host.closing) {
        val m = FrameStats.besideBegan(if (host.closing) "menu close" else "menu open")
        try {
            if (host.closing) { stay.animateTo(0f, tween(POP_OUT_MS, easing = PlayerMotion.OUT)); host.gone(key) }
            else {
                launch { stay.animateTo(1f, POP_IN) }
                v.animateTo(1f, POP_IN)
            }
        } finally { FrameStats.moveEnded(m) }
    }
    val dens = LocalDensity.current
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val anyCheck = s.entries.any { it.checked || it.checkable }
    val textStart = if (anyCheck) 12f + 22f + 8f else 18f
    val fg = popText(dark)
    var target by remember(key) { mutableStateOf(Rect.Zero) }
    var down by remember(key) { mutableStateOf(true) }
    val glass = com.oneuibook.siren.next.look.LocalGlassBack.current
    // a tap outside the card closes it (and goes no further)
    if (!host.closing) Box(Modifier.fillMaxSize().pointerInput(key) {
        awaitEachGesture {
            val d = awaitFirstDown(requireUnconsumed = false)
            if (!target.contains(d.position)) { d.consume(); host.dismiss() }
        }
    }.rightPress { if (!target.contains(it)) host.dismiss() })
    Layout(content = {
        val shape = RoundedCornerShape(RADIUS_DP.dp)
        Box(Modifier.ciMark("menu").graphicsLayer {
            val k = v.value.coerceIn(0f, 1f)
            val sc = 0.9f + 0.1f * k - POP_OUT_SHRINK * (1f - stay.value)
            scaleX = sc; scaleY = sc
            val px = pivot(s, target, host)
            transformOrigin = TransformOrigin(
                if (target.width > 0f) ((px - target.left) / target.width).coerceIn(0f, 1f) else 0f,
                if (down) 0f else 1f)
            alpha = (k * 1.4f).coerceIn(0f, 1f) * stay.value.coerceIn(0f, 1f)
        }.then(if (glass == null) Modifier.shadow(14.dp, shape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.22f))
                .background(popTint(dark), shape)
            else Modifier).border(androidx.compose.ui.unit.Dp.Hairline, popStroke(dark), shape)) {
            // (old GlassMenu: the pop tint as given over the app blurred 6dp, the cover's wash. It is placed again as the
            // card grows, so the blur knows where the card is over the app)
            if (glass != null) Box(Modifier.matchParentSize().offset { v.value; stay.value; androidx.compose.ui.unit.IntOffset.Zero }
                .glass(glass.back, shape, popTint(dark), dark, blurDp = 6f, wash = glass.wash, shadow = 0.22f, rawTint = true))
            val scroll = rememberScrollState()
            Column(Modifier.graphicsLayer {
                val k = v.value.coerceIn(0f, 1f)
                alpha = ((k - 0.15f) / 0.65f).coerceIn(0f, 1f)
            }.padding(top = if (s.heading != null) 6.dp else 0.dp)) {
                s.heading?.let {
                    Box(Modifier.fillMaxWidth().height(36.dp).padding(start = textStart.dp, end = 18.dp), contentAlignment = Alignment.CenterStart) {
                        BasicText(it, style = TextStyle(color = popText2(dark), fontSize = 13.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(Modifier.keysHome(comes = true).softEdges(scroll).then(if (host.closing) Modifier.scrolledAsIs(scroll) else Modifier.verticalScroll(scroll)).padding(top = if (s.heading != null) 0.dp else 6.dp, bottom = 6.dp)) {
                    // (b52 QA: a step on one row (size −) changes what its pair (size +) says too: every row reads its title again)
                    var tick by remember(key) { mutableStateOf(0) }
                    s.entries.forEach { e -> if (e.kind != MenuEntry.Kind.ROW) PopWords(e, textStart, popText2(dark)) else PopRow(e, anyCheck, fg, tick, taps = !host.closing) { if (e.stays) { e.run(); tick++ } else { host.dismiss(); e.run() } } }
                }
            }
            if (LocalDesk.current != null) Box(Modifier.matchParentSize().padding(top = if (s.heading != null) 36.dp else 14.dp, bottom = 14.dp), contentAlignment = Alignment.CenterEnd) {
                DeskBar(scroll, Modifier.fillMaxHeight(), fg)
            }
        }
    }) { ms, c ->
        val W = c.maxWidth.toFloat(); val H = c.maxHeight.toFloat()
        val dp = density
        val l = insets.getLeft(this, layoutDirection).toFloat(); val t = insets.getTop(this).toFloat()
        val r = insets.getRight(this, layoutDirection).toFloat(); val b = insets.getBottom(this).toFloat()
        val edgeH = (if (W >= 600f * dp) EDGE_H_WIDE_DP else EDGE_H_DP) * dp
        val edgeV = EDGE_V_DP * dp
        val minX = l + edgeH; val maxX = W - r - edgeH
        val minY = t + edgeV; val maxY = H - b - edgeV
        val a = s.anchor
        val titled = s.heading != null
        val maxW = max(112f * dp, min(max(s.minWDp, if (titled) 340f else 280f) * dp, maxX - minX))
        val m = ms.first()
        val cw = min(maxW, max(max(s.minWDp, if (titled) 248f else 200f) * dp, m.maxIntrinsicWidth(Constraints.Infinity).toFloat())).toInt()
        val natural = m.maxIntrinsicHeight(cw).toFloat()
        val aTop = a.top.coerceIn(minY, maxY); val aBottom = a.bottom.coerceIn(minY, maxY)
        val below = maxY - aTop; val above = aBottom - minY
        val openDown = when { natural <= below -> true; natural <= above -> false; else -> below >= above }
        val cap = min(if (openDown) below else above, (maxY - minY) - ROW_DP * dp)
        val ch = max(min(natural, cap), min(natural, ROW_DP * dp * 2f)).toInt()
        val p = m.measure(Constraints.fixed(cw, ch))
        var top = if (openDown) aTop else aBottom - ch
        top = top.coerceIn(minY, max(minY, maxY - ch))
        val regionMid = W / 2f
        var left = if (if (s.pointed) a.left + cw > maxX else a.center.x > regionMid) a.right - cw else a.left
        if (titled && abs(a.center.x - W / 2f) < W / 6f) left = a.center.x - cw / 2f
        left = left.coerceIn(minX, max(minX, maxX - cw))
        val tr = Rect(left, top, left + cw, top + ch)
        if (tr != target) target = tr
        if (openDown != down) down = openDown
        layout(c.maxWidth, c.maxHeight) { p.place(left.toInt(), top.toInt()) }
    }
}

/** The side the card grows from: the button's middle for a titled popover, else the corner on the button's side. */
private fun pivot(s: MenuHost.Pop, target: Rect, host: MenuHost): Float {
    if (s.heading != null) return s.anchor.center.x.coerceIn(target.left, max(target.left, target.right))
    return if (s.anchor.center.x > (target.left + target.right) / 2f) target.right else target.left
}

/** Rows standing where [scroll] has them, as verticalScroll draws them, but no longer for a finger. */
private fun Modifier.scrolledAsIs(scroll: ScrollState): Modifier = clipToBounds().layout { m, c ->
    val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    layout(p.width, p.height.coerceIn(c.minHeight, c.maxHeight)) { p.place(0, -scroll.value) }
}

/** Words among a popover's rows, small and faint, from where the rows' titles begin; a touch on them does nothing. */
@Composable
private fun PopWords(e: MenuEntry, start: Float, color: Color) {
    val head = e.kind == MenuEntry.Kind.HEAD
    BasicText(e.title, Modifier.fillMaxWidth().padding(start = start.dp, end = 18.dp, top = if (head) 10.dp else 6.dp, bottom = if (head) 4.dp else 10.dp),
        style = TextStyle(color = color, fontSize = 13.sp, fontWeight = if (head) FontWeight.SemiBold else null), maxLines = if (head) 1 else 3, overflow = TextOverflow.Ellipsis)
}

/**
 * A popover row (old GlassMenu row): 46dp; the check column when the menu has checks; 16sp; the icon at the end. Without
 * [taps] a touch goes through it.
 */
@Composable
private fun PopRow(e: MenuEntry, anyCheck: Boolean, fg: Color, tick: Int, taps: Boolean, onTap: () -> Unit) {
    val title = remember(e, tick) { if (tick == 0) e.title else e.retitle?.invoke() ?: e.title }
    Row(Modifier.fillMaxWidth().height(46.dp).graphicsLayer { alpha = if (e.dim) 0.4f else 1f }.then(if (taps) Modifier.tap(Mark.ROW) { onTap() } else Modifier)
        .padding(start = (if (anyCheck) 12 else 18).dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (anyCheck) Box(Modifier.padding(end = 8.dp).size(22.dp), contentAlignment = Alignment.Center) {
            if (e.checked) GlyphIcon(Glyph.CHECK, ACCENT, Modifier.size(17.dp))
        }
        BasicText(title, Modifier.weight(1f), style = TextStyle(color = fg, fontSize = Type.LINE), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (e.glyph != null || e.icon != null) Box(Modifier.padding(start = 14.dp).size(22.dp), contentAlignment = Alignment.Center) {
            e.glyph?.let { GlyphIcon(it, fg, Modifier.size(19.dp)) }
            e.icon?.let { Icon(it, fg, Modifier.size(19.dp), size = 19f) }
        }
    }
}
