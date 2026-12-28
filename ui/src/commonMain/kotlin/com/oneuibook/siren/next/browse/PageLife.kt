package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import com.oneuibook.siren.next.look.Moving
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume

/**
 * What the parts of the page [me] may know of where it is now ([PageFlow]). Read as state. [covered] and [inSight] are
 * states of their own, told by [PageFlow], not computed from its: those change while the pane is composed, and Compose
 * 1.13.1 then takes a part that reads such a computed state for unchanged, though an answer came for it in that same frame
 * (GapComposer.insertIfMissing puts the computed state in place of "changed"): the songs never came on the screen.
 */
@Stable
internal class PageLife(internal val flow: PageFlow, val me: Shown) {
    /** Another page is on it, or the player over all of them; until it stands on top again, which is the end of the way back to it ([PageEffect]). */
    var covered by mutableStateOf(under())
        private set
    /** Something of it can be seen, as far as the pages go. */
    var inSight by mutableStateOf(sight())
        private set
    /** The page laid out, as if it were not moved or grown on its way. */
    var box: LayoutCoordinates? = null
    /** What the page reads, asks for and waits for. */
    val starts = PageStarts().also { it.look(covered, spread = false) }
    /** Its way beside the tablet's column ([PageTurn]); null: it has none of its own. */
    var turn by mutableStateOf<PageTurn.Of?>(null)
    /** The player was over it when it was last looked at. */
    private var beneath = false
    private fun under() = Snapshot.withoutReadObservation { flow.kept == me || flow.beneath }
    private fun sight() = Snapshot.withoutReadObservation { me in flow.seen }
    /** Where it is has changed. */
    fun look() {
        covered = under(); inSight = sight()
        starts.look(covered, spread = beneath && !flow.beneath); beneath = flow.beneath
    }
    /** Something of it is drawn: it can be seen, or is made ready to be. */
    val drawn: Boolean get() = inSight || flow.making == me
    /** A page is on its way, or made ready for it. */
    val moves: Boolean get() = flow.moving
    /** It is the page shown, and neither a page nor the player over them is on its way: what turns, bounces or breathes on it by itself does so only now. */
    val stands: Boolean get() = flow.stands(me) && !flow.paused()
}

/** null outside the pages: always there. */
internal val LocalPageLife = staticCompositionLocalOf<PageLife?> { null }

/**
 * What a page reads, asks for or waits for. As [LaunchedEffect]; but a page that stays made under another one
 * ([PageFlow.kept]) does none of it, and does it all once more when it stands on top again: just as when the page was
 * thrown away and made anew on the way back, so nothing more is asked of Spotify and what had to be brought up to date is.
 * When: [PageStarts]. [under]: done instead while the page is under another one. Neither composes anything as it goes.
 * A picture of a page ([LocalPicture]) does only what [asks] nothing of a service, and [under] in place of the rest.
 */
@Composable
internal fun PageEffect(vararg keys: Any?, under: (suspend () -> Unit)? = null, asks: Boolean = true, block: suspend CoroutineScope.() -> Unit) {
    if (asks && LocalPicture.current) { if (under != null) LaunchedEffect(*keys) { under() }; return }
    val life = LocalPageLife.current
    val now by rememberUpdatedState(block)
    val nowUnder by rememberUpdatedState(under)
    LaunchedEffect(life, *keys) {
        if (life == null) now() else life.starts.run(nowUnder) { withContext(OnPage(life.flow)) { now() } }
    }
}

/** This page is in the colour [c], which the bars over it go by; null: in none of its own. */
@Composable
internal fun PageColour(m: BrowseModel, c: androidx.compose.ui.graphics.Color?) {
    val me = LocalPageLife.current?.me ?: return
    if (c != null) DisposableEffect(m, me, c) {
        m.pageColours[me] = c
        onDispose { if (m.pageColours[me] == c) m.pageColours.remove(me) }
    }
}

/** Puts something on this page with [write]: now or, while a page is on its way, in the frame in which it comes to rest ([PageFlow.put], [soon] as there). */
internal fun PageLife?.land(soon: Boolean = true, write: () -> Unit) { if (this == null) write() else flow.put(soon, write) }

/** Whether what plays on this page by itself may be opened: once the page stands, and from then on. */
@Composable
internal fun rememberStood(): Boolean {
    val life = LocalPageLife.current ?: return true
    var stood by remember { mutableStateOf(!life.moves) }
    if (!stood) DisposableEffect(life) {
        val h = life.flow.put(soon = false, write = { stood = true })
        onDispose { if (h != null) life.flow.drop(h) }
    }
    return stood
}

/** The pane whose page an effect is of ([PageEffect]). */
private class OnPage(val flow: PageFlow) : AbstractCoroutineContextElement(OnPage) { companion object Key : CoroutineContext.Key<OnPage> }

/**
 * Within a [PageEffect]: puts what has come for the page on the screen with [write], now or, while a page is on its way,
 * in the frame in which it comes to rest ([PageFlow.put]); goes on once it is there. Outside of one: now.
 */
internal suspend fun whenLanded(write: () -> Unit) {
    val flow = currentCoroutineContext()[OnPage]?.flow ?: return write()
    suspendCancellableCoroutine { c ->
        val h = flow.put(write = write, done = { c.resume(Unit) })
        if (h != null) c.invokeOnCancellation { flow.drop(h) }
    }
}

/**
 * [v] for a page, which takes it as it comes while it can be seen. A page under another one takes it once it has stopped
 * changing and nothing moves: the colours after a new song go over in a hundred steps, none of them seen there.
 */
@Composable
internal fun <T> whileSeen(v: T): T {
    val life = LocalPageLife.current
    var held by remember { mutableStateOf(v) }
    if (life?.inSight != false) { held = v; return v }
    if (held != v) LaunchedEffect(v) { delay(Moving.REST_MS); Moving.rest(); held = v }
    return held
}

/**
 * This state for what is drawn only while it is [seen]: under the player open over all of it the last value stays, and a new
 * one is taken once it has stopped changing and nothing moves, so that a song's change composes nothing there, and neither
 * does the player's way down.
 */
@Composable
internal fun <T> StateFlow<T>.collectWhileSeen(seen: () -> Boolean): State<T> {
    val out = remember(this) { mutableStateOf(value) }
    LaunchedEffect(this, seen) {
        snapshotFlow(seen).collectLatest { on ->
            if (on) collect { out.value = it }
            else collectLatest { v -> if (out.value != v) { delay(Moving.REST_MS); Moving.rest(); out.value = v } }
        }
    }
    return out
}

/** The keys and the mouse as the page [life] is told of them: under another page it takes no focus, as under a finger. */
private class PageInput(private val real: InputModeManager, private val life: PageLife) : InputModeManager by real {
    override val inputMode: InputMode get() = if (life.covered) InputMode.Touch else real.inputMode
}

/** The page [life]: [content] knows of it, and takes and holds the focus only while no other page is on it. */
@Composable
internal fun Living(life: PageLife, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val input = LocalInputModeManager.current
    val focus = LocalFocusManager.current
    val has = remember { booleanArrayOf(false) }
    LaunchedEffect(life.covered) { if (life.covered && has[0]) focus.clearFocus(force = true) }
    LaunchedEffect(life) { life.starts.tend() }
    Box(modifier.onFocusEvent { has[0] = it.hasFocus }, propagateMinConstraints = true) {
        CompositionLocalProvider(LocalPageLife provides life, LocalInputModeManager provides remember(input, life) { PageInput(input, life) }) { content() }
    }
}

/**
 * Frame times (ms) for what moves on a page by itself while [on]: the bars of the song playing, the light over stand-ins,
 * a turning arc. The clock holds while its page is on its way or under another one, so that the page then is a picture
 * that needs no drawing (docs/ALBUM_STUTTER_PLAN.md S2), and goes on from there. 0 before the first frame. [step]: ms
 * between two of them (0: each frame the screen has).
 */
@Composable
internal fun rememberPageClock(on: Boolean = true, step: Long = 0): LongState {
    val life = LocalPageLife.current
    val now = remember { mutableLongStateOf(0L) }
    if (on) LaunchedEffect(life, step) {
        // (the time it held, left out)
        var held = 0L
        snapshotFlow { life?.stands != false }.collectLatest { stands ->
            if (!stands) return@collectLatest
            var first = true
            while (true) {
                if (step > 0) kotlinx.coroutines.delay(step)
                withInfiniteAnimationFrameMillis { t ->
                    if (first && now.longValue != 0L) held = (t - now.longValue - FRAME_MS).coerceAtLeast(0L)
                    first = false
                    now.longValue = t - held
                }
            }
        }
    }
    return now
}

private const val FRAME_MS = 8L

/** How far through a turn of [ms] the clock is, 0..1, from its first frame on. */
internal class Turn(private val clock: LongState, private val ms: Int) : androidx.compose.runtime.State<Float> {
    private var from = 0L
    override val value: Float get() {
        val t = clock.longValue
        if (t == 0L) return 0f
        if (from == 0L) from = t
        return ((t - from) % ms) / ms.toFloat()
    }
}
