package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.ui.PlayerMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/** The row of pictures under the finger (docs/SHARE_POPUP_PLAN.md 3): pictures of any width, one a flick, no bounce. */
class ShareStripTest {
    private val row = StripRow(listOf(160f, 303f, 240f))

    @Test fun aPlaceAndTheWayToItAreOne() {
        assertEquals(0f, row.way(0f), 0f)
        assertEquals(80f + StripRow.GAP + 151.5f, row.way(1f), 0.001f)
        assertEquals(row.way(1f) + 151.5f + StripRow.GAP + 120f, row.way(2f), 0.001f)
        var p = -0.5f
        while (p <= 2.5f) { assertEquals(p, row.place(row.way(p)), 0.0001f); p += 0.05f }
        // the one in the middle has the middle; its neighbours are a gap away whatever their widths
        for (i in 0..2) assertEquals(-row.widths[i] / 2, row.left(i, i.toFloat()), 0.001f)
        assertEquals(row.left(1, 1f) + 303f + StripRow.GAP, row.left(2, 1f), 0.001f)
        assertEquals(row.left(1, 1f) - StripRow.GAP - 160f, row.left(0, 1f), 0.001f)
    }

    @Test fun theEndsGiveHalfAPictureAtMost() {
        val end = row.way(2f)
        assertEquals(100f, row.give(100f), 0f)
        assertTrue(row.give(-20f) in -20f..-15f); assertTrue(row.give(-5_000f) >= -80f)
        assertTrue(row.give(end + 20f) in end + 15f..end + 20f); assertTrue(row.give(end + 5_000f) <= end + 120f)
        // taken again on its way back it does not jump
        for (x in listOf(-90f, -10f, 0f, 200f, end, end + 70f)) assertEquals(x, row.taken(row.give(x)), 0.05f)
    }

    @Test fun aPictureFitsItsRoom() {
        assertEquals("as wide as leaves the neighbours their 44", 411f - 88f, StripRow.width(411f, 340f, ShareCard.W / 2), 0.001f)
        assertEquals("as high as there is", 340f * ShareCard.W / 1920f, StripRow.width(411f, 340f, 1920), 0.001f)
    }

    /** The copy the screen draws ([Seen]) is as wide as its place in the row, to a pixel: no blur, and nothing to spare. */
    @Test fun aCopyIsAsWideAsItsPlace() {
        val d = 2.475f
        for (room in listOf(170f, 391f, 411f, 640f)) for (tall in listOf(180f, 250f, 340f)) for (h in listOf(540, 970, 1350, 1920, ShareCard.CARD_MAX))
            assertEquals("$room x $tall, $h", (StripRow.width(room, tall, h) * d).coerceAtMost(ShareCard.W.toFloat()), Seen(((room - 2 * StripRow.PEEK) * d).toInt(), (tall * d).toInt()).wide(h).toFloat(), 1.5f)
    }

    /** A clock that does not run: what is asked here is where it goes. */
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job() + object : androidx.compose.runtime.MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = kotlinx.coroutines.awaitCancellation()
    })
    private fun let(at: Int, dx: Float, v: Float?): Int { var to = -1; StripSlide(at).apply { row = this@ShareStripTest.row; grab(); drag(dx); land(scope, v) { to = it } }; return to }

    @Test fun whereItComesToRest() {
        assertEquals("not half way", 1, let(1, 100f, 0f)); assertEquals("past half", 0, let(1, 140f, 0f)); assertEquals(2, let(1, -160f, 100f))
        assertEquals("a flick on", 2, let(1, -30f, -600f)); assertEquals("and back", 0, let(1, 30f, 600f))
        assertEquals("one a flick, however far", 1, let(0, -500f, -6_000f)); assertEquals(1, let(2, 600f, 6_000f))
        assertEquals("a flick against the way it went", 1, let(1, 60f, -600f))
        assertEquals("there is no more", 2, let(2, -60f, -900f)); assertEquals(0, let(0, 60f, 900f))
        assertEquals("the touch taken away", 1, let(1, -200f, null))
        assertEquals("taken with nothing there", 0, StripSlide(0).run { var to = -1; grab(); drag(10f); land(scope, 0f) { to = it }; to })
    }

    /** The spring is without a bounce, and it starts no faster than it can take: thrown at any speed it stays short of its place. */
    @Test fun itNeverGoesPast() {
        assertEquals(1f, PlayerMotion.PANEL_SPRING.dampingRatio, 0f)
        val w = sqrt(PlayerMotion.PANEL_SPRING.stiffness)
        for ((p, to) in listOf(0.2f to 1, 0.9f to 1, 1.4f to 1, 1.8f to 2)) for (v in listOf(-9_000f, -400f, 0f, 400f, 9_000f)) {
            val v0 = StripSlide.startSpeed(row, p, to, v)
            assertTrue("$p $to $v: never away from it", v0 * (to - p) >= 0f)
            var last = abs(to - p)
            for (i in 1..400) {
                val s = i / 400f
                val x = to + ((p - to) + (v0 + w * (p - to)) * s) * exp(-w * s)
                assertTrue("$p $to $v at $s: $x", (to - x) * (to - p) >= -0.0001f && abs(to - x) <= last + 0.0001f)
                last = abs(to - x)
            }
        }
        assertEquals(0f, StripSlide.startSpeed(row, 1f, 1, 900f), 0f)
    }
}
