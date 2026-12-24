package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LongState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import com.oneuibook.siren.next.look.Moving
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * What the parts of the page [me] may know of where it is now ([PageFlow]). Read as state. [covered] and [inSight] are
 * states of their own, told by [PageFlow], not computed from its: those change while the pane is composed, and Compose
 * 1.13.1 then takes a part that reads such a computed state for unchanged, though an answer came for it in that same frame
 * (GapComposer.insertIfMissing puts the computed state in place of "changed"): the songs never came on the screen.
 */
@Stable
internal class PageLife(private val flow: PageFlow, val me: Shown) {
    /** Another page is on it; until it stands on top again, which is the end of the way back to it ([PageEffect]). */
    var covered by mutableStateOf(under())
        private set
    /** Something of it can be seen. */
    var inSight by mutableStateOf(sight())
        private set
    private fun under() = Snapshot.withoutReadObservation { flow.kept == me }
    private fun sight() = Snapshot.withoutReadObservation { me in flow.seen }
    /** Where it is has changed. */
    fun look() { covered = under(); inSight = sight() }
    /** Something of it is drawn: it can be seen, or is made ready to be. */
    val drawn: Boolean get() = inSight || flow.making == me
    /** It is the page shown, and neither a page nor the player over them is on its way: what turns, bounces or breathes on it by itself does so only now. */
    val stands: Boolean get() = flow.stands(me) && !flow.paused()
}

/** null outside the pages: always there. */
internal val LocalPageLife = staticCompositionLocalOf<PageLife?> { null }

/**
 * What a page reads, asks for or waits for. As [LaunchedEffect]; but a page that stays made under another one
 * ([PageFlow.kept]) does none of it, and does it all once more when it stands on top again: just as when the page was
 * thrown away and made anew on the way back, so nothing more is asked of Spotify and what had to be brought up to date is.
 */
@Composable
internal fun PageEffect(vararg keys: Any?, block: suspend CoroutineScope.() -> Unit) {
    if (LocalPageLife.current?.covered != true) LaunchedEffect(*keys, block = block)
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
    Box(modifier.onFocusEvent { has[0] = it.hasFocus }, propagateMinConstraints = true) {
        CompositionLocalProvider(LocalPageLife provides life, LocalInputModeManager provides remember(input, life) { PageInput(input, life) }) { content() }
    }
}

/**
 * Frame times (ms) for what moves on a page by itself while [on]: the bars of the song playing, the light over stand-ins,
 * a turning arc. The clock holds while its page is on its way or under another one, so that the page then is a picture
 * that needs no drawing (docs/ALBUM_STUTTER_PLAN.md S2), and goes on from there. 0 before the first frame.
 */
@Composable
internal fun rememberPageClock(on: Boolean = true): LongState {
    val life = LocalPageLife.current
    val now = remember { mutableLongStateOf(0L) }
    if (on) LaunchedEffect(life) {
        // (the time it held, left out)
        var held = 0L
        snapshotFlow { life?.stands != false }.collectLatest { stands ->
            if (!stands) return@collectLatest
            var first = true
            while (true) withInfiniteAnimationFrameMillis { t ->
                if (first && now.longValue != 0L) held = (t - now.longValue - FRAME_MS).coerceAtLeast(0L)
                first = false
                now.longValue = t - held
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
