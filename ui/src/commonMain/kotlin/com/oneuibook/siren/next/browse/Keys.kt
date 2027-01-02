package com.oneuibook.siren.next.browse

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusPropertiesModifierNode
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusRequesterModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.focus.requestFocus
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Remeasurement
import androidx.compose.ui.layout.RemeasurementModifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import com.oneuibook.siren.next.ui.LocalInk
import com.oneuibook.siren.next.ui.LocalMenus
import kotlinx.coroutines.launch

/**
 * A keyboard at a phone or a tablet (the user's spec of 2027-01-02, 33.2): what has the focus is ringed, as on the PC
 * ([Mark]), and what is not on the screen is passed over. None of it is made before the first key of one is pressed: a phone
 * without a keyboard does nothing for it. The PC has its own ([LocalDesk]).
 */
object Keys {
    /** A key that goes from button to button was pressed since the app started (MainActivity). */
    var here by mutableStateOf(false)

    /** Asked first as Esc is pressed: a search field with something in it is cleared. */
    var clears: (() -> Boolean)? = null

    /** Whether it is at anything ([keysRoot]). */
    internal var at = false
    internal val homes = ArrayList<KeysHome>()

    /** Asked before each key is handed on ([KeysSettle]). */
    internal var settle: (() -> Unit)? = null
    fun settle() { settle?.invoke() }

    /** What came up over the rest ([keysHome]) has the keyboard to itself while it is there: Tab goes round in it. */
    internal val over: KeysHome? get() = homes.lastOrNull { it.comes }

    /** To what is on top, where the keyboard is at nothing. */
    fun find(): Boolean = here && !at && goHome()

    /** To what is on top, and to what the keyboard was last at there. */
    fun goHome(): Boolean = homes.asReversed().toList().any { it.go() }
}

/** Whether this lies in [home]. */
private fun Modifier.Node.within(home: KeysHome): Boolean {
    var inIt = false
    traverseAncestors(KeysHome) { inIt = (it as KeysHomeNode).home === home; !inIt }
    return inIt
}

/** What [mark] is without a [LocalDesk]: the ring, and whether the keyboard gets there. */
internal class KeyMark(private val of: MarkNode) : Modifier.Node(), CompositionLocalConsumerModifierNode, DrawModifierNode, FocusEventModifierNode, FocusPropertiesModifierNode, FocusRequesterModifierNode, KeyInputModifierNode {
    private var focused = false

    override val shouldAutoInvalidate get() = false

    override fun onFocusEvent(focusState: FocusState) {
        if (focusState.isFocused == focused) return
        focused = focusState.isFocused
        invalidateDraw()
        if (focused) traverseAncestors(KeysHome) { (it as KeysHomeNode).home.last = this; true }
        // (a menu the keyboard opens here comes out of here)
        if (focused && currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard) currentValueOf(LocalMenus)?.lastDown = requireLayoutCoordinates().boundsInRoot().center
    }

    override fun applyFocusProperties(focusProperties: FocusProperties) {
        val over = Keys.over
        if (of.mark?.press == false || over != null && !within(over)) focusProperties.canFocus = false
        else traverseAncestors(KeysTo) { at ->
            val on = (at as KeysToNode).on()
            if (!on) focusProperties.canFocus = false
            on
        }
    }

    /** What a finger opens by staying on it: the menu key, or Shift+F10 on a keyboard without one. (Enter held does it too: Compose's own.) */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val menu = of.menu ?: return false
        if (event.key != Key.Menu && !(event.key == Key.F10 && event.isShiftPressed)) return false
        if (event.type == KeyEventType.KeyUp) menu()
        return true
    }

    override fun onPreKeyEvent(event: KeyEvent) = false

    /** The keyboard back to it. False: it is gone. */
    fun again(): Boolean = isAttached && requestFocus()

    override fun ContentDrawScope.draw() {
        drawContent()
        val mark = of.mark
        // (a finger on the screen takes the ring away again: it is the keyboard's)
        if (mark != null && mark.press && focused && currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard) ring(mark, currentValueOf(LocalLook), currentValueOf(LocalInk))
    }
}

/**
 * The keyboard gets to what is in here only while [on]: not to the player that lies shut under the screen's foot, nor to the
 * pages under one that is open. Asked as the focus moves, never as anything is drawn.
 */
fun Modifier.keysTo(on: () -> Boolean): Modifier = this then KeysToElement(on)

private object KeysTo

private data class KeysToElement(val on: () -> Boolean) : ModifierNodeElement<KeysToNode>() {
    override fun create() = KeysToNode(on)
    override fun update(node: KeysToNode) { node.on = on }
    override fun InspectorInfo.inspectableProperties() { name = "keysTo" }
}

private class KeysToNode(var on: () -> Boolean) : Modifier.Node(), TraversableNode {
    override val traverseKey: Any get() = KeysTo
}

/**
 * Where a keyboard goes when it is at nothing: to what it was last at in here, else to the first there is. [comes]: it goes
 * here by itself as this comes up, for what it was at lies under it (a menu, a sheet), and stays in here while this is there.
 */
@Composable
internal fun Modifier.keysHome(comes: Boolean = false): Modifier {
    if (!Keys.here) return this
    val home = remember { KeysHome(comes) }
    val input = LocalInputModeManager.current
    DisposableEffect(home) {
        Keys.homes += home
        onDispose { Keys.homes -= home }
    }
    LaunchedEffect(home) { if (comes && input.inputMode == InputMode.Keyboard) { withFrameNanos { }; home.go() } }
    return this then KeysHomeElement(home) then Modifier.focusRequester(home.into).focusGroup()
}

/** A place of [keysHome]: what the keyboard was last at there. */
internal class KeysHome(val comes: Boolean) {
    val into = FocusRequester()
    var last: KeyMark? = null
    fun go(): Boolean = last?.again() == true || into.goes(FocusDirection.Enter)
    companion object
}

private data class KeysHomeElement(val home: KeysHome) : ModifierNodeElement<KeysHomeNode>() {
    override fun create() = KeysHomeNode(home)
    override fun update(node: KeysHomeNode) { node.home = home }
    override fun InspectorInfo.inspectableProperties() { name = "keysHome" }
}

private class KeysHomeNode(var home: KeysHome) : Modifier.Node(), TraversableNode {
    override val traverseKey: Any get() = KeysHome
}

/**
 * The page [me]: the keyboard gets to what is on it while it stands on top, and goes there by itself as a page is opened or
 * left, for what it was at is gone. Not as another tab is chosen: there it stays at the tabs.
 */
@Composable
internal fun Modifier.keysInto(flow: PageFlow, me: Shown): Modifier {
    if (!Keys.here) return this
    val stands = flow.stands(me)
    val input = LocalInputModeManager.current
    LaunchedEffect(stands) {
        if (!stands) return@LaunchedEffect
        val was = flow.keysAt
        flow.keysAt = me
        // (the first key of all finds nothing of this made yet, and is at the first thing in the window)
        val goes = if (was == null) me.tab != Tab.SEARCH || me.depth > 0 else was.tab == me.tab && was.depth != me.depth
        if (goes && input.inputMode == InputMode.Keyboard) { withFrameNanos { }; Keys.goHome() }
    }
    // (the bars at its foot lie neither left nor right of it, whatever corner of theirs does; the library's column lies left)
    return keysTo { flow.stands(me) }.focusProperties { onExit = {
        if (requestedFocusDirection == FocusDirection.Right || requestedFocusDirection == FocusDirection.Left && !flow.beside) cancelFocusChange()
    } }.keysHome()
}

/**
 * What the keyboard gets to on a page is brought clear of the page's head ([top] px from its top) and of the bars at its foot
 * ([foot]), which lie over its list. Its rows of cards, as wide as the list, go by what Compose does.
 */
@OptIn(ExperimentalFoundationApi::class) // (so to the PC's Compose, no longer to the phone's)
@Composable
internal fun KeysClear(state: LazyListState, top: () -> Float, foot: () -> Float, content: @Composable () -> Unit) {
    if (!Keys.here) return content()
    val usual = LocalBringIntoViewSpec.current
    val a = rememberUpdatedState(top); val b = rememberUpdatedState(foot)
    val clear = remember(state, usual) { object : BringIntoViewSpec {
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
            if (containerSize != state.layoutInfo.viewportSize.height.toFloat()) return usual.calculateScrollDistance(offset, size, containerSize)
            val t = a.value(); val f = containerSize - b.value()
            return when {
                offset < t || size > f - t && offset > t -> (offset - t).let { if (state.firstVisibleItemIndex == 0) it.coerceAtLeast(-state.firstVisibleItemScrollOffset.toFloat()) else it }
                offset + size > f -> offset + size - f
                else -> 0f
            }
        }
    } }
    CompositionLocalProvider(LocalBringIntoViewSpec provides clear, content = content)
}

/** A page's [head] and the [list] that goes on under it: to Compose neither lies over the other, so Up and Down between the two are done here. */
internal class KeysHead {
    val head = FocusRequester()
    val list = FocusRequester()
}

internal fun Modifier.keysHead(k: KeysHead): Modifier = if (!Keys.here) this else focusRequester(k.head).onKeyEvent {
    it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown && k.list.goes(FocusDirection.Down)
}.keysFromAbove()

@Composable
internal fun Modifier.keysList(k: KeysHead): Modifier {
    if (!Keys.here) return this
    val focus = LocalFocusManager.current
    return focusRequester(k.list).onKeyEvent {
        it.type == KeyEventType.KeyDown && it.key == Key.DirectionUp && (focus.moveFocus(FocusDirection.Up) || k.head.goes(FocusDirection.Up))
    }.focusGroup()
}

private fun FocusRequester.goes(way: FocusDirection) = runCatching { requestFocus(way) }.getOrDefault(false)

/** Right at the end of a row of cards stays there: what is beside it up or down the page is not meant. */
internal fun Modifier.keysRail(): Modifier = if (!Keys.here) this else
    focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() } }.focusGroup()

/**
 * A rail's cards with the keyboard. Only those on the screen are made, and in a folding rail one at its edge is as narrow as is
 * seen of it: the rail goes on by a card first, and then that one, whole, has the focus.
 */
internal class RailKeys(private val range: RailPlace, private val scroll: ScrollableState) {
    private val cards = HashMap<Int, FocusRequester>()
    private var count = 0
    private var fit: () -> Int = { 1 }
    /** The card the keyboard is at, and the one it is on its way to. */
    private var at = -1
    private var to: Int? = null

    /** How many cards there are, and how many of them stand whole beside each other. */
    fun holds(count: Int, fit: () -> Int) { this.count = count; this.fit = fit }

    fun card(i: Int): Modifier {
        val r = cards.getOrPut(i) { FocusRequester() }
        return Modifier.onFocusEvent { if (it.hasFocus) at = i else if (at == i && to == null) at = -1 }.focusRequester(r).focusGroup()
    }

    @Composable
    fun rail(): Modifier {
        val scope = rememberCoroutineScope()
        return Modifier.onKeyEvent { e ->
            val way = when (e.key) {
                Key.DirectionRight -> 1
                Key.DirectionLeft -> -1
                Key.Tab -> if (e.isShiftPressed) -1 else 1
                else -> return@onKeyEvent false
            }
            val next = (to ?: at) + way
            if (e.type != KeyEventType.KeyDown || at < 0 || next !in 0 until count) return@onKeyEvent false
            val going = to != null
            to = next
            if (!going) scope.launch { try { go() } finally { to = null } }
            true
        }.keysRail()
    }

    private suspend fun go() {
        while (true) {
            val i = to ?: return
            val now = range.scroll
            val first = i * range.pitch.toFloat()
            val goal = (if (now > first) first else maxOf(now, first - (fit().coerceAtLeast(1) - 1) * range.pitch)).coerceIn(0f, range.max)
            if (goal != now) scroll.animateScrollBy(goal - now)
            withFrameNanos { }
            cards[i]?.goes(FocusDirection.Enter)
            at = i
            if (to == i) return
        }
    }
}

/** On the app's root: whether the keyboard is at anything. */
fun Modifier.keysRoot(): Modifier = if (!Keys.here) this else onFocusEvent { Keys.at = it.hasFocus }

/**
 * Cards that a list takes in or lets go as it scrolls leave Compose's focus waiting for the next change to what is composed, and
 * until that comes it throws every key away: on a page where nothing else moves, the keyboard stood still after a row had gone
 * on. Nothing to be seen is composed anew here as a key is pressed ([Keys.settle]), and the wait is over.
 */
@Composable
fun KeysSettle() {
    if (!Keys.here) return
    val again = remember { object : RemeasurementModifier {
        var of: Remeasurement? = null
        var turn = 0
        override fun onRemeasurementAvailable(remeasurement: Remeasurement) { of = remeasurement }
    } }
    DisposableEffect(again) {
        val mine = { again.turn++; again.of?.forceRemeasure(); Unit }
        Keys.settle = mine
        onDispose { if (Keys.settle === mine) Keys.settle = null }
    }
    SubcomposeLayout(again) {
        val turn = again.turn
        subcompose(Unit) { key(turn) { Spacer(Modifier) } }
        layout(0, 0) { }
    }
}

/** What lies beside, over or under what is on a page: Left and Right within those do not end up in it, Tab, Up and Down do. */
internal fun Modifier.keysFromAbove(): Modifier = if (!Keys.here) this else
    focusProperties { onEnter = { if (requestedFocusDirection == FocusDirection.Left || requestedFocusDirection == FocusDirection.Right) cancelFocusChange() } }.focusGroup()

/** Something that is pressed by where it is drawn, or by a finger's own way, pressed with the keyboard: Enter or Space. */
internal fun Modifier.keyPress(mark: Mark, press: () -> Unit): Modifier = if (!Keys.here) this else mark(mark).onKeyEvent { e ->
    val mine = e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.Spacebar || e.key == Key.DirectionCenter
    if (mine && e.type == KeyEventType.KeyUp) press()
    mine
}.focusable()

/** A row that can go to another place in its list, moved with the keyboard: Alt with Up (-1) or Down (1), a place each. */
internal fun Modifier.keyMoves(by: (Int) -> Unit): Modifier = if (!Keys.here) this else onKeyEvent { e ->
    val way = when (e.key) { Key.DirectionUp -> -1; Key.DirectionDown -> 1; else -> return@onKeyEvent false }
    if (!e.isAltPressed) return@onKeyEvent false
    if (e.type == KeyEventType.KeyDown) by(way)
    true
}

/** Something that is pulled from side to side, moved with the keyboard: [by] a step to the left (-1) or the right (1). */
internal fun Modifier.keyStep(mark: Mark, by: (Int) -> Unit): Modifier = if (!Keys.here) this else mark(mark).onKeyEvent { e ->
    val way = when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> return@onKeyEvent false }
    if (e.type == KeyEventType.KeyDown) by(way)
    true
}.focusable()
