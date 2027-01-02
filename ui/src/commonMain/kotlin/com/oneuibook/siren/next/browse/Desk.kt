package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusPropertiesModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.LocalMenus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * What a PC has beside a phone: a mouse and a keyboard (docs/PC_REBUILD_PLAN.md §3.5). The PC's window provides one; on the
 * phone [LocalDesk] is null, and everything here that asks for it leaves the screens there as they are.
 */
@Stable
abstract class Desk {
    /** The mouse was the last at the window (false: a finger, or nobody yet). What only a mouse uses comes and goes with it. */
    var mouse by mutableStateOf(false)
    /** The words beside the button the mouse rests on; the window draws them. */
    var tip by mutableStateOf<Tip?>(null)
        internal set

    /** [at]: the button, px in the window. [song]: shown in the words' stead, under them. [over]: they stand over it, wherever that is. */
    class Tip(val text: String, val at: Rect, val song: TipSong? = null, val over: Boolean = false)

    /** The song a button goes to: its cover, title and artist. */
    class TipSong(val word: String, val title: String, val artist: String, val art: String?)

    /** What the mouse carries (songs of a table on their way to another place); the window draws it beside the pointer. */
    var carried by mutableStateOf<Carried?>(null)
        internal set

    /** [count]: how many, where they are more than one. */
    class Carried(val text: String, val count: Int) {
        /** The pointer, px in the window. */
        var at by mutableStateOf(Offset.Zero)
    }

    /** The playing song's row is to come into view, as soon as the page that is open has it ([rememberTable]). */
    var toNow by mutableStateOf(false)

    /** The lists that take the keys no button or text field took ([TrackTable]); the page opened last has them. */
    private val lists = ArrayList<(KeyEvent) -> Boolean>()

    internal fun listen(list: (KeyEvent) -> Boolean) { lists += list }
    internal fun leave(list: (KeyEvent) -> Boolean) { lists -= list }

    /** A key for the list on the page. True: it did something with it. */
    fun key(e: KeyEvent): Boolean = lists.lastOrNull()?.invoke(e) ?: false

    /** How long what can be pressed takes to say what is at it. */
    abstract val takes: Takes

    /** [over], [left]: the mouse comes to it and goes; [down], [up]: it is pressed and let go; [ring]: the keyboard gets there or leaves. ms. */
    class Takes(val over: Int, val left: Int, val down: Int, val up: Int, val ring: Int)

    /** [ink]: the colour of what is written there. */
    @Composable abstract fun Bar(list: LazyListState, modifier: Modifier, ink: Color)
    @Composable abstract fun Bar(page: ScrollState, modifier: Modifier, ink: Color)

    /** The wheel over a page that goes up and down, as Windows' own pages have it. */
    abstract fun wheel(page: ScrollableState): Modifier

    /** What the phone asks in a sheet from below ([Sheet], [SheetRow]), as the PC's window does. */
    @Composable abstract fun Ask(key: String, title: String, subtitle: String, art: String?, onClose: () -> Unit, wide: Boolean, lines: Int, rows: @Composable ((dismiss: () -> Unit) -> Unit))
    @Composable abstract fun AskRow(title: String, icon: BIcon, art: String?, color: Color?, glyph: Glyph?, onClick: () -> Unit)
    /** What else stands in it: a part's name, a line to read, something found and a line on it. */
    @Composable abstract fun AskHead(text: String)
    @Composable abstract fun AskLine(text: String, modifier: Modifier, faint: Boolean)
    @Composable abstract fun AskFound(title: String, about: String, modifier: Modifier, onClick: () -> Unit)
    /** A field and the button at its side; [icon]: it is searched with. */
    @Composable abstract fun AskField(state: TextFieldState, label: String, action: String, modifier: Modifier, icon: BIcon?, hint: String, multi: Boolean, done: () -> Unit)
    /** A long text to write in; [done]: the keys that save it. */
    @Composable abstract fun AskText(state: TextFieldState, label: String, hint: String, modifier: Modifier, done: () -> Unit)
    /** Buttons beside each other: over a text what it is filled from, or ([foot]) at the window's end what is done with it. */
    @Composable abstract fun AskButtons(all: List<AskButton>, foot: Boolean)

    companion object {
        /** How long the mouse rests on a button before its words come. */
        const val TIP_MS = 500L
    }
}

/** One of [Desk.AskButtons]. [main]: the one the window is there for. */
class AskButton(val label: String, val icon: BIcon, val main: Boolean = false, val onClick: () -> Unit)

val LocalDesk = staticCompositionLocalOf<Desk?> { null }

/** A scroll bar beside [list], for a mouse alone: a finger drags the list itself. */
@Composable
internal fun DeskBar(list: LazyListState, modifier: Modifier = Modifier, ink: Color = LocalLook.current.text) { LocalDesk.current?.let { if (it.mouse) it.Bar(list, modifier, ink) } }

@Composable
internal fun DeskBar(page: ScrollState, modifier: Modifier = Modifier, ink: Color = LocalLook.current.text) { LocalDesk.current?.let { if (it.mouse) it.Bar(page, modifier, ink) } }

/** [DeskBar] at the right end of the box that [page] scrolls in, laid over it: the player's pages, which are dark in either theme. */
@Composable
internal fun DeskSide(page: ScrollState, modifier: Modifier = Modifier) {
    if (LocalDesk.current != null) Box(modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) { DeskBar(page, Modifier.fillMaxHeight(), Color.White) }
}

@Composable
internal fun DeskSide(list: LazyListState, modifier: Modifier = Modifier) {
    if (LocalDesk.current != null) Box(modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) { DeskBar(list, Modifier.fillMaxHeight(), Color.White) }
}

/**
 * How something that can be pressed shows the mouse over it and the keyboard at it: [shape] is lit, [inset] in from its
 * sides; without a shape the thing itself is, as far as it is drawn (a cover, a pill). [ink]: the light's colour where the
 * theme's text is not the one to go by (the player is dark in either theme). [most]: how large the light gets.
 */
class Mark private constructor(internal val shape: Shape?, internal val inset: Dp = 0.dp, internal val ink: Color? = null, internal val press: Boolean = true,
                               internal val most: Dp = Dp.Infinity) {
    companion object {
        val ICON = Mark(SquircleShape)
        val ROUND = Mark(CircleShape)
        val BUTTON = Mark(null)
        val PILL = Mark(RoundedCornerShape(50))
        val ROW = Mark(RoundedCornerShape(12.dp), inset = 4.dp)
        /** A row of a [TrackTable]. */
        val TABLE = Mark(RoundedCornerShape(10.dp))
        /** The player's: its chips' corners, and its rows'. */
        val PLAYER = Mark(CHIP, ink = Color.White)
        /** (a button of the plateau's reaches over its foot, where nothing is drawn) */
        val PLAYER_ICON = Mark(SquircleShape, ink = Color.White, most = 52.dp)
        val PLAYER_PILL = Mark(RoundedCornerShape(50), ink = Color.White)
        /** Pressed, but no button: a sheet's surroundings, a whole page. Neither lit nor in the keyboard's way. */
        val NONE = Mark(null, press = false)

        internal fun of(scale: Float): Mark = when (scale) { Press.ICON -> ICON; Press.ROW -> ROW; else -> BUTTON }

        /** The light over a thing under the mouse, of its ink, and while it is pressed. */
        internal const val LIGHT = 0.08f
        internal const val PRESSED = 0.14f
        /** A button that gives way under a press is drawn this large ([pressed]). */
        internal const val GIVES = 0.96f
        internal val RING = 2.dp
    }
}

/** Corners of 0.32 of the short side (the player's chips), at most 14dp. */
private val CHIP = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        RoundedCornerShape(minOf(size.minDimension * 0.32f, with(density) { 14.dp.toPx() })).createOutline(size, layoutDirection, density)
}

/**
 * In front of a clickable: the mouse over it, the keyboard's focus at it, [tip] once the mouse has rested on it, and [menu]
 * at a press of the mouse's right button, [middle] at one of its middle button. [song]: asked as the words come, for a song to be shown
 * in their stead. Without a [LocalDesk] nothing of it but the keyboard's focus, once there is a keyboard ([Keys.here]).
 */
internal fun Modifier.mark(mark: Mark?, tip: String? = null, menu: (() -> Unit)? = null, middle: (() -> Unit)? = null, song: (() -> Desk.TipSong?)? = null): Modifier =
    this then MarkElement(mark, tip, menu, middle, song, Keys.here)

/**
 * Behind the clickable of what has a [mark] before it: while it is held down there, and by nothing that lies in it, the light over it is
 * stronger. [gives]: it is drawn a little smaller too, in the room it has. Only pictures: nothing is laid out anew.
 */
internal fun Modifier.pressed(gives: Boolean = false): Modifier = this then PressedElement(gives)

private data class PressedElement(val gives: Boolean) : ModifierNodeElement<PressedNode>() {
    override fun create() = PressedNode(gives)
    override fun update(node: PressedNode) { node.gives = gives }
    override fun InspectorInfo.inspectableProperties() { name = "pressed" }
}

private class PressedNode(var gives: Boolean) : Modifier.Node(), PointerInputModifierNode {
    /** What shows it, while it is held. */
    private var held: LiveMark? = null

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        val all = pointerEvent.changes
        // (what lies in it has had the press before; its own clickable takes it after this)
        if (pass == PointerEventPass.Main && pointerEvent.type == PointerEventType.Press) {
            if (held != null || all.any { it.isConsumed } || !(pointerEvent.buttons.isPrimaryPressed || all.none { it.type == PointerType.Mouse })) return
            held = (findNearestAncestor(LiveMark.Key) as? LiveMark)?.also { it.press(true, gives) }
        }
        // (let go, gone from it, or something around it is drawn along by it: no click comes of it any more)
        else if (pass == PointerEventPass.Final && held != null && pointerEvent.type != PointerEventType.Press &&
            all.any { !it.pressed || it.isConsumed || it.isOutOfBounds(bounds, Size.Zero) }) up()
    }

    override fun onCancelPointerInput() = up()
    override fun onDetach() = up()

    private fun up() { held?.press(false, gives); held = null }
}

/** The words of a button that has none on it. */
fun Modifier.tip(text: String): Modifier = mark(null, tip = text)

private data class MarkElement(val mark: Mark?, val tip: String?, val menu: (() -> Unit)?, val middle: (() -> Unit)?, val song: (() -> Desk.TipSong?)?, val keys: Boolean) : ModifierNodeElement<MarkNode>() {
    override fun create() = MarkNode(mark, tip, menu, middle, song, keys)
    override fun update(node: MarkNode) = node.take(mark, tip, menu, middle, song, keys)
    override fun InspectorInfo.inspectableProperties() { name = "mark" }
}

/** Empty on the phone until it has a keyboard ([KeyMark]): what works is made only where there is a desk. */
internal class MarkNode(var mark: Mark?, var tip: String?, var menu: (() -> Unit)?, var middle: (() -> Unit)?, var song: (() -> Desk.TipSong?)?, private var keys: Boolean) : DelegatingNode(), CompositionLocalConsumerModifierNode {
    private var live: LiveMark? = null
    private var key: KeyMark? = null

    // (with a new [menu] or [tip] nothing is drawn or focused anew. And Compose, asked to look at the focus again, passes over
    // a node that is another's delegate: the ring of a row that is drawn anew as the keyboard gets there would go at once)
    override val shouldAutoInvalidate get() = false

    fun take(mark: Mark?, tip: String?, menu: (() -> Unit)?, middle: (() -> Unit)?, song: (() -> Desk.TipSong?)?, keys: Boolean) {
        val new = mark !== this.mark
        this.mark = mark; this.tip = tip; this.menu = menu; this.middle = middle; this.song = song
        if (new) { live?.invalidateDraw(); key?.invalidateDraw() }
        if (keys && !this.keys) { this.keys = true; if (isAttached) byKeys() }
    }

    override fun onAttach() { currentValueOf(LocalDesk)?.let { live = delegate(LiveMark(it, this)) }; if (keys) byKeys() }
    private fun byKeys() { if (live == null && key == null) key = delegate(KeyMark(this)) }
    // (a new one each time: a list's next row starts unlit)
    override fun onDetach() { live?.let(::undelegate); live = null; key?.let(::undelegate); key = null }
}

private class LiveMark(private val desk: Desk, private val of: MarkNode) : Modifier.Node(), CompositionLocalConsumerModifierNode, PointerInputModifierNode,
    DrawModifierNode, FocusEventModifierNode, FocusPropertiesModifierNode, TraversableNode, ObserverModifierNode {
    private val light = Animatable(0f)
    /** How far it is pressed, and whether it is drawn smaller for it. */
    private val down = Animatable(0f)
    private var gives = false
    private var presses: Job? = null
    private val ring = Animatable(0f)
    private var ringed = false
    private var over = false
    private var focused = false
    private var waits: Job? = null
    private var shown: Desk.Tip? = null

    override val shouldAutoInvalidate get() = false

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass != PointerEventPass.Main) return
        when (pointerEvent.type) {
            PointerEventType.Enter -> if (pointerEvent.changes.any { it.type == PointerType.Mouse }) under(true)
            PointerEventType.Exit -> under(false)
            PointerEventType.Press -> {
                quiet()
                val menu = of.menu
                if (menu != null && pointerEvent.buttons.isSecondaryPressed && pointerEvent.changes.none { it.isConsumed }) {
                    pointerEvent.changes.forEach { it.consume() }
                    currentValueOf(LocalMenus)?.lastDown = requireLayoutCoordinates().localToRoot(pointerEvent.changes.first().position)
                    menu()
                }
                val middle = of.middle
                if (middle != null && pointerEvent.buttons.isTertiaryPressed && pointerEvent.changes.none { it.isConsumed }) {
                    pointerEvent.changes.forEach { it.consume() }
                    middle()
                }
            }
        }
    }

    override fun onCancelPointerInput() = under(false)

    private fun under(on: Boolean) {
        if (over == on) return
        over = on
        if (of.mark?.press == true) coroutineScope.launch { light.animateTo(if (on) 1f else 0f, tween(desk.takes.run { if (on) over else left })) }
        if (!on) quiet()
        else if (of.tip != null) waits = coroutineScope.launch {
            delay(Desk.TIP_MS)
            val words = of.tip ?: return@launch
            shown = Desk.Tip(words, requireLayoutCoordinates().boundsInRoot(), of.song?.invoke()).also { desk.tip = it }
        }
    }

    /** Held down, or let go: a press as short as a click's is seen to its end before it goes back. */
    fun press(on: Boolean, gives: Boolean) {
        if (!isAttached || of.mark?.press != true) return
        val before = presses
        if (on) {
            this.gives = gives
            before?.cancel()
            presses = coroutineScope.launch { down.animateTo(1f, tween(desk.takes.down)) }
        } else presses = coroutineScope.launch { before?.join(); down.animateTo(0f, tween(desk.takes.up)) }
    }

    /** Its words go: pressed, left, or no longer there. */
    private fun quiet() {
        waits?.cancel(); waits = null
        if (shown != null && desk.tip === shown) desk.tip = null
        shown = null
    }

    override fun onDetach() = quiet()

    override fun onFocusEvent(focusState: FocusState) {
        if (focusState.isFocused == focused) return
        focused = focusState.isFocused
        ring()
        // (a menu the keyboard opens here comes out of here)
        if (focused && currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard) currentValueOf(LocalMenus)?.lastDown = requireLayoutCoordinates().boundsInRoot().center
    }

    override fun onObservedReadsChanged() = ring()

    /** The ring comes and goes with the keyboard at it: a press of the mouse takes it away again. */
    private fun ring() {
        var on = false
        if (focused) observeReads { on = currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard }
        if (on == ringed) return
        ringed = on
        if (of.mark?.press == true) coroutineScope.launch { ring.animateTo(if (on) 1f else 0f, tween(desk.takes.ring)) }
    }

    override fun applyFocusProperties(focusProperties: FocusProperties) { if (of.mark?.press == false) focusProperties.canFocus = false }

    override fun ContentDrawScope.draw() {
        val k = down.value
        if (k > 0f && gives) scale(1f - (1f - Mark.GIVES) * k) { this@draw.lit(k) } else lit(k)
    }

    /** [k]: how far it is pressed. */
    private fun ContentDrawScope.lit(k: Float) {
        val mark = of.mark
        val a = (Mark.LIGHT * light.value).let { it + (Mark.PRESSED - it) * k }
        if (mark == null || !mark.press || a <= 0f) drawContent()
        else {
            val c = (mark.ink ?: currentValueOf(LocalLook).text).copy(alpha = a)
            val shape = mark.shape
            if (shape == null) {
                // (what it draws a little outside itself, a shadow, is in the layer too)
                val r = 24.dp.toPx()
                val all = Rect(-r, -r, size.width + r, size.height + r)
                drawContext.canvas.saveLayer(all, Paint())
                drawContent()
                drawRect(c, all.topLeft, all.size, blendMode = BlendMode.SrcAtop)
                drawContext.canvas.restore()
            } else {
                drawContent()
                fill(shape, mark.inset.toPx(), c)
            }
        }
        if (mark != null && mark.press && ring.value > 0f) ring(mark, currentValueOf(LocalLook), part = ring.value)
    }

    private fun ContentDrawScope.fill(shape: Shape, inset: Float, c: Color) {
        val s = within(of.mark, inset)
        translate((size.width - s.width) / 2, (size.height - s.height) / 2) { drawOutline(shape.createOutline(s, layoutDirection, this), c) }
    }

    override val traverseKey: Any get() = Key
    companion object Key
}

private fun ContentDrawScope.within(mark: Mark?, inset: Float): Size {
    val most = (mark?.most ?: Dp.Infinity).toPx()
    return Size((minOf(size.width, most) - inset * 2).coerceAtLeast(0f), (minOf(size.height, most) - inset.coerceAtMost(2.dp.toPx()) * 2).coerceAtLeast(0f))
}

/** The keyboard's focus at it. */
internal fun ContentDrawScope.ring(mark: Mark, look: Look, /** In the stead of the mark's own ink. */ ink: Color? = null, /** How much of it is there. */ part: Float = 1f) {
    val w = Mark.RING.toPx()
    val shape = mark.shape ?: RoundedCornerShape(minOf(size.minDimension * 0.34f, 16.dp.toPx()))
    val c = mark.ink?.let { ink ?: it } ?: look.accent
    val s = within(mark, mark.inset.toPx() + w / 2)
    translate((size.width - s.width) / 2, (size.height - s.height) / 2) { drawOutline(shape.createOutline(s, layoutDirection, this), c.copy(alpha = c.alpha * part), style = Stroke(w)) }
}

/** A press of the mouse's right button here that nothing under it took, where. Nothing without a [LocalDesk]. */
internal fun Modifier.rightPress(on: (Offset) -> Unit): Modifier = composed {
    if (LocalDesk.current == null) return@composed Modifier
    val latest by rememberUpdatedState(on)
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.type != PointerEventType.Press || !e.buttons.isSecondaryPressed || e.changes.any { it.isConsumed }) continue
                e.changes.forEach { it.consume() }
                latest(e.changes.first().position)
            }
        }
    }
}

/**
 * The ground of what the PC says over the foot of the page, which is as white as it. Its shadow is not [androidx.compose.ui.draw.shadow]'s:
 * low in a tall window that one is thrown further down than it is filled, and a white edge stood under the box.
 */
internal fun Modifier.noteGround(dark: Boolean): Modifier = NOTE.let { shape ->
    dropShadow(shape, Shadow(radius = 16.dp, color = Color.Black.copy(alpha = if (dark) 0.5f else 0.22f), offset = DpOffset(0.dp, 5.dp)))
        .background(if (dark) Color(0xFF2C2C2E) else Color.White, shape)
}
private val NOTE = RoundedCornerShape(20.dp)

/**
 * The mouse over something, for the buttons that come there with it ([overWith]). What was there when the pointer went down stays until
 * it is up again: a finger ends the mouse's being there before it presses, and so does a mouse that drags the lists as one, and the
 * button would be gone from under the press (user 12-26: "팝업으로 나오는 재생버튼은 싹 다 구라네, 안눌림").
 */
@Stable
internal class MouseOver {
    internal val src = MutableInteractionSource()
    internal var held by mutableStateOf(false)
    /** What was drawn last: the mouse has gone already when the press comes. */
    internal var drawn = false
}

/** Whether the mouse is over what [o] is put on, or has pressed what came there with it. */
@Composable
internal fun isOver(o: MouseOver): Boolean {
    val over by o.src.collectIsHoveredAsState()
    val now = over || o.held
    SideEffect { o.drawn = now }
    return now
}

internal fun Modifier.overWith(o: MouseOver): Modifier = hoverable(o.src).pointerInput(o) {
    try {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type == PointerEventType.Press && o.drawn) o.held = true
                if (e.changes.none { it.pressed }) o.held = false
            }
        }
    } finally { o.held = false }
}

/**
 * A rail under a mouse: pressed and drawn aside it follows, as it does under a finger (Compose lets no list follow a mouse).
 * The wheel with Shift moves it too. [fling]: how it comes to rest.
 */
internal fun Modifier.mouseRail(state: ScrollableState, fling: FlingBehavior? = null): Modifier = composed {
    if (LocalDesk.current == null) return@composed Modifier
    val rest = fling ?: ScrollableDefaults.flingBehavior()
    val scope = rememberCoroutineScope()
    pointerInput(state, rest) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Mouse) return@awaitEachGesture
            val speed = VelocityTracker()
            var gone = 0f
            var drawn = false
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) { if (drawn) c.consume(); break }
                // (a button or a bar under the mouse has it)
                if (c.isConsumed && !drawn) break
                val dx = c.positionChange().x
                gone += dx
                speed.addPosition(c.uptimeMillis, Offset(gone, 0f))
                if (!drawn && abs(gone) > viewConfiguration.touchSlop / 2) drawn = true
                if (drawn) { c.consume(); state.dispatchRawDelta(-dx) }
            }
            if (drawn) scope.launch { state.scroll { with(rest) { performFling(-speed.calculateVelocity().x) } } }
        }
    }
}
