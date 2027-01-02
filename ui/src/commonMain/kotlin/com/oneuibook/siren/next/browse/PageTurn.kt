package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * One page into another beside the tablet's column (user 12-28 "태블릿 설정여는거 이상한데"; docs/DESIGN.md §11): every page
 * stays where it is. The upper one of the two comes over the lower, or leaves it, whole with its ground, and the lower
 * one is there in full all along: what is between them is never anything but the two grounds, and goes straight from the one to
 * the other. What is on the page that leaves goes first, and what is on the one that comes after it, so the letters of
 * the two are never seen through each other.
 *
 * A page as wide as the window came in from the side by a quarter of it, both of them half there, and the window's black was
 * seen under the column's glass and through both.
 */
internal object PageTurn {
    /** The ground's way, ms. */
    const val GROUND_MS = 260
    /** What was on the page is gone by then; what is on the other one begins, and is there [IN_MS] after. */
    const val OUT_MS = 90
    const val IN_MS = 200
    private val EASE = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** [me] lies over [other] while the pane goes from the one to the other: the deeper page of a tab, and of two tabs the one that comes ([PageFlow.height]). */
    fun over(me: Shown, other: Shown, flow: PageFlow): Boolean =
        if (me.tab == other.tab && me.depth != other.depth) me.depth > other.depth else flow.height(me) > flow.height(other)

    /** How much there is of a page as a whole ([ground]) and of what is on it ([words]), 0 .. 1; read as they are drawn. */
    class Of(val ground: State<Float>, val words: State<Float>)

    @Composable
    fun of(pages: Transition<Shown>, flow: PageFlow, me: Shown): Of {
        val ground = pages.animateFloat({ tween(GROUND_MS, easing = EASE) }, "ground") { s -> if (s == me || !over(me, s, flow)) 1f else 0f }
        val words = pages.animateFloat({ if (targetState == me) tween(IN_MS, OUT_MS, LinearOutSlowInEasing) else tween(OUT_MS, easing = LinearEasing) }, "words") { s -> if (s == me) 1f else 0f }
        return remember(ground, words) { Of(ground, words) }
    }
}

/** What is on a page, over its ground: beside the tablet's column it goes and comes by itself ([PageTurn]). */
@Composable
internal fun Modifier.pageWords(): Modifier {
    val life = LocalPageLife.current ?: return this
    if (!life.flow.beside || LocalPicture.current) return this
    return graphicsLayer {
        val k = life.turn?.words?.value ?: 1f
        // (its picture is made in the wait before its way, whole)
        compositingStrategy = life.flow.picture(life.me)
        if (life.me in life.flow.seen && life.flow.turns) alpha = k
    }
}
