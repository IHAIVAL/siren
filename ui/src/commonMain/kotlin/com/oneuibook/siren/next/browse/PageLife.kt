package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LongState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.collectLatest

/** What the parts of the page [me] may know of where it is now ([PageFlow]). Read as state. */
@Stable
internal class PageLife(private val flow: PageFlow, private val me: Shown) {
    /** It is the page shown, and neither a page nor the player over them is on its way: what turns, bounces or breathes on it by itself does so only now. */
    val stands: Boolean get() = flow.stands(me) && !flow.paused()
}

/** null outside the pages: always there. */
internal val LocalPageLife = staticCompositionLocalOf<PageLife?> { null }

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
