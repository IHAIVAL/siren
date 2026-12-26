package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.desktop.frame.LostCard
import com.oneuibook.siren.next.desktop.frame.SkikoInside
import org.jetbrains.skiko.SkiaLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A graphics card that goes away under the running app (Windows itself is asked by SelfCheck). */
class LostCardTest {
    private var lost: String? = null
    private val made = ArrayList<Boolean>()
    private val waiting = ArrayList<() -> Unit>()
    private var at = 0L
    private val card = LostCard({ lost }, { made += it; lost = null }, { waiting += it }, { at })
    private fun after() { waiting.toList().also { waiting.clear() }.forEach { it() } }

    @Test fun `a lost card is made anew once, after the frame that found it`() {
        card.look()
        assertNull(card.says())
        lost = "hung"
        card.look(); card.look()
        assertEquals(emptyList<Boolean>(), made)
        after(); card.look(); after()
        assertEquals(listOf(true), made)
        assertEquals("the card was lost 1 times: hung", card.says())
    }

    @Test fun `lost again and again, the next way draws`() {
        repeat(3) { lost = "hung"; card.look(); after() }
        assertEquals(listOf(true, true, false), made)
        // (much later it is a new story)
        at += 61_000_000_000L
        lost = "removed"; card.look(); after()
        assertEquals(true, made.last())
        assertEquals("the card was lost 4 times: hung, removed", card.says())
    }

    @Test fun `where Skiko looks different inside, it is said once and the app goes on`() {
        var asked = 0
        val blind = LostCard({ asked++; throw NoSuchFieldException("device") }, { error("not to be made") })
        blind.look(); blind.look()
        assertEquals(1, asked)
        assertTrue(blind.says()!!.startsWith("a lost card is not seen: "))
    }

    @Test fun `the names inside Skiko are there`() = assertNull(SkikoInside.device(SkiaLayer()))
}
