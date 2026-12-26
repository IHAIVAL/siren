package com.oneuibook.siren.next.ui

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/STUTTER_ROUND4_PLAN.md V1 (3.19.0's frame record: the player's own way took twice the main thread's time it did in
 * 3.18.0): on every way what the screen works out is gone through once a frame, and by nobody again. [CiderMotionComposedCoverTest]
 * and its like count what is composed; these count what is not composed and still asked again.
 */
abstract class WorkRig : PlayerRig() {
    private var on = false
    /** Values of Compose's own kind worked out again, and how often all that one hangs on was told to who reads it. */
    private var again = 0; private var notices = 0

    /** Compose's own ear for them (androidx.compose.runtime.snapshots.IndirectStateObserver, not open to Kotlin). */
    private fun listen() {
        val of = Class.forName("androidx.compose.runtime.snapshots.IndirectStateObserver")
        val calculation = Class.forName("androidx.compose.runtime.DerivedSnapshotState").getDeclaredField("calculation").apply { isAccessible = true }
        val heard = java.util.IdentityHashMap<Any, Unit>()
        val ear = java.lang.reflect.Proxy.newProxyInstance(of.classLoader, arrayOf(of)) { me, m, a ->
            when (m.name) {
                "start" -> {
                    if (on) notices++
                    val d = a[0]
                    if (d.javaClass == calculation.declaringClass && d !in heard) {
                        heard[d] = Unit
                        @Suppress("UNCHECKED_CAST") val was = calculation.get(d) as () -> Any?
                        calculation.set(d, { -> if (on) again++; was() })
                    }
                    null
                }
                "equals" -> me === a[0]
                "hashCode" -> 1
                "toString" -> "WorkRig's ear"
                else -> null
            }
        }
        val ears = Class.forName("androidx.compose.runtime.snapshots.IndirectStateKt").getMethod("indirectStateObservers").invoke(null)!!
        ears.javaClass.getMethod("add", Any::class.java).invoke(ears, ear)
    }

    /** Each way there and back: in the middle of its frames at most [AGAIN] and [NOTICES], and [OWN] ([OPEN]) of the screen's own values ([Lives]). */
    protected fun ways(vararg ways: Pair<String, () -> Unit>) {
        listen(); rest()
        ways.forEach { (_, run) -> run(); settle(60) }
        val over = ArrayList<String>(); val still = ArrayList<Int>()
        ways.forEach { (name, run) ->
            rest(); run()
            val a = ArrayList<Int>(); val n = ArrayList<Int>(); val w = ArrayList<Int>()
            repeat(23) {
                again = 0; notices = 0; val from = Lives.worked
                on = true; step(); on = false
                a += again; n += notices; w += (Lives.worked - from).toInt()
            }
            fun List<Int>.mid() = sorted()[size / 2]
            val line = "$name: ${a.mid()} derived values worked out again a frame, ${n.mid()} notices, ${w.mid()} of the screen's own"
            println(line)
            if (a.mid() > AGAIN || n.mid() > NOTICES || w.mid() > if (name.startsWith("player")) OPEN else OWN) over += line
            still += w.max()
            settle(60)
        }
        if (over.isNotEmpty()) fail(over.joinToString("\n"))
        assertTrue("each of them is a way: $still", still.all { it > 0 })
    }

    protected fun song(w: Float, h: Float, density: Float = 2.5f) = open(40, w, h, density, at = 20 * 60_000L + 2_000, ms = 40 * 60_000L)

    protected fun everyWay(): Array<Pair<String, () -> Unit>> = arrayOf(
        "player close" to { motion.run(motion.open, 0f) }, "player open" to { motion.run(motion.open, 1f) },
        "lyrics open" to { motion.toggleLyrics() }, "lyrics close" to { motion.toggleLyrics() },
        "sheet up" to { motion.toggleSheet() }, "sheet down" to { motion.toggleSheet() })

    /** 3.18.0's player on its way open: 9 worked out again and 63 to 96 notices a frame. */
    private companion object { const val AGAIN = 9; const val NOTICES = 63
        /** The layout's places and strengths, each once; on the player's own way they stand ([OpenSteps] moves them). */
        const val OWN = 140; const val OPEN = 20 }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionWorkCoverTest : WorkRig() {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun everyWayOnce() { drawn = false; song(391f, 960f); ways(*everyWay()) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionWorkSplitTest : WorkRig() {
    @Config(sdk = [35], qualifiers = "ko-w800dp-h900dp-400dpi")
    @Test fun besideThePagesAndOverTheWholeWindow() { drawn = false; song(800f, 900f)
        ways(*everyWay(), "to the full window" to { motion.run(motion.expand, 1f) }, "back beside the pages" to { motion.run(motion.expand, 0f) }) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionWorkTabletTest : WorkRig() {
    @Config(sdk = [35], qualifiers = "ko-w1280dp-h800dp-land-320dpi")
    @Test fun thePaneGrowing() { drawn = false; song(1280f, 800f, 2f)
        ways(*everyWay(), "to the full window" to { motion.run(motion.expand, 1f) }, "back beside the pages" to { motion.run(motion.expand, 0f) }) }
}
