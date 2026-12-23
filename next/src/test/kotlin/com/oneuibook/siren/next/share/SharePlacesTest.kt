package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.layout.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the finished pictures stand in the share picker: whole, apart, and as large as the room lets all of them be. */
class SharePlacesTest {
    private val cards = listOf(1.65f, 0.86f, 0.96f)
    private val stories = List(3) { 16f / 9f }

    private fun inside(l: SharePlaces.Laid, w: Float) = l.at.all { it.l >= -0.01f && it.r <= w + 0.01f && it.t >= 0f }
    private fun apart(l: SharePlaces.Laid) = l.at.indices.all { i -> (0 until i).all { j -> val a = l.at[i]; val b = l.at[j]
        a.r + SharePlaces.GAP <= b.l + 0.01f || b.r + SharePlaces.GAP <= a.l + 0.01f || a.b + SharePlaces.GAP <= b.t + 0.01f || b.b + SharePlaces.GAP <= a.t + 0.01f } }
    private fun shaped(l: SharePlaces.Laid, tall: List<Float>) = l.at.indices.all { kotlin.math.abs(l.at[it].h / l.at[it].w - tall[it]) < 0.01f }

    @Test fun everyRoomShowsWholePicturesInTheirOwnShape() {
        for (tall in listOf(cards, stories, cards.drop(1), listOf(0.5f, 1.3f, 2.1f)))
            for ((w, h) in listOf(371f to 650f, 351f to 690f, 667f to 620f, 515f to 355f, 1165f to 560f, 320f to 300f)) {
                val l = SharePlaces.of(w, h, tall)
                assertTrue("$w x $h $tall ${l.at}", inside(l, w) && apart(l) && shaped(l, tall))
                assertEquals("one width", 1, l.at.map { (it.w * 10).toInt() }.distinct().size)
                assertTrue(l.at.first().w <= SharePlaces.MAX)
            }
    }

    /** On a phone two columns, the first picture left and the others under each other; on a wide window all in a row. */
    @Test fun twoColumnsOnAPhoneARowOnATablet() {
        val phone = SharePlaces.of(371f, 660f, cards)
        assertTrue(phone.at[1].l > phone.at[0].r && phone.at[2].l == phone.at[1].l && phone.at[2].t > phone.at[1].b)
        assertEquals((371f - SharePlaces.GAP) / 2f, phone.at[0].w, 0.01f)
        val tablet = SharePlaces.of(1165f, 560f, stories)
        assertEquals(1, tablet.at.map { it.t }.distinct().size)
        assertTrue(tablet.at[0].r < tablet.at[1].l && tablet.at[1].r < tablet.at[2].l)
    }

    /** All in sight wherever pictures of a readable width fit; a room too small for that scrolls instead. */
    @Test fun allInSightElseItScrolls() {
        for ((w, h) in listOf(371f to 660f, 667f to 620f, 1165f to 560f)) for (tall in listOf(cards, stories)) {
            val l = SharePlaces.of(w, h, tall)
            assertTrue("$w x $h: ${l.h}", l.h <= h + 0.01f && l.at.maxOf(Box::b) <= h + 0.01f && l.at[0].w >= SharePlaces.MIN)
        }
        val small = SharePlaces.of(320f, 260f, stories)
        assertTrue(small.h > 260f && small.at.minOf(Box::t) == 0f)
        assertEquals(small.h, small.at.maxOf(Box::b), 0.01f)
    }
}
