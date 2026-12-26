package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the preview feed's parts stand (docs/PREVIEW_FEED_PLAN.md 2.2), on every window the app is used in. */
class PreviewPlacesTest {
    private fun inside(why: String, b: Box, p: PreviewPlaces) = assertTrue("$why: $b in ${p.w} x ${p.h}", b.l >= -0.5f && b.t >= -0.5f && b.r <= p.w + 0.5f && b.b <= p.h + 0.5f && b.w > 0 && b.h > 0)

    @Test fun oneColumnUnderSixHundred() {
        for ((w, h) in listOf(369f to 905f, 411f to 891f, 350f to 823f, 360f to 640f, 560f to 900f)) for (type in listOf(1f, 1.3f)) {
            val p = PreviewPlaces(w, h, 24f, 82f, type = type)
            val at = "$w x $h, letters $type"
            assertFalse(at, p.wide); assertNull(at, p.next(9)); inside(at, p.words, p)
            assertEquals("the buttons stand 16 over the bar", h - 82f - 16f, p.words.b, 0.01f)
            assertEquals("a clip is as wide as the page", w, p.picture.w, 0f)
            assertTrue("$at: its foot lies between the artist and the line", p.picture.b > p.words.t && p.picture.b < p.words.b - PreviewPlaces.BUTTON - 28f)
            assertTrue("$at: the cover stands clear of the page's line and the words", p.cover().t >= 24f + 62f - 0.5f && p.cover().b <= p.words.t)
            assertTrue(at, p.tap.b < p.words.t)
        }
    }

    @Test fun twoColumnsFromSixHundredAndOnItsSide() {
        for ((w, h) in listOf(707f to 823f, 823f to 707f, 600f to 960f, 1280f to 800f, 960f to 391f, 905f to 369f)) {
            val p = PreviewPlaces(w, h, 24f, 82f)
            val at = "$w x $h"
            assertTrue(at, p.wide); inside(at, p.words, p); inside(at, p.picture, p)
            assertTrue("$at: the words stand beside the picture", p.words.l >= p.picture.r)
            assertTrue("$at: over the bar", p.words.b <= h - 82f && p.picture.b <= h - 82f)
            assertTrue("$at: the cover in the picture's column", p.cover().l >= p.picture.l && p.cover().r <= p.picture.r)
            p.next(9)?.let { (b, n) ->
                assertTrue("$at: $b, $n", n in 1..9 && b.b <= h - 82f && b.r <= w)
                assertTrue("$at: not over the words", b.t >= p.words.b || b.l >= p.words.r)
            }
        }
    }

    @Test fun theNextSongsAreAsManyAsThereAre() {
        val p = PreviewPlaces(707f, 823f, 24f, 82f)
        assertEquals(4, p.next(9)!!.second)
        assertEquals(2, p.next(2)!!.second)
        assertNull(p.next(0))
    }

    @Test fun aPcsSheetHasTheGroupInItsMiddle() {
        for ((w, h) in listOf(900f to 640f, 1000f to 720f, 1500f to 900f)) {
            val p = PreviewPlaces(w, h, 0f, 0f, desk = true)
            val at = "$w x $h"
            assertTrue(at, p.desk); inside(at, p.picture, p); inside(at, p.words, p)
            assertEquals("$at: 24 over and under the card", 24f, p.picture.t, 0f)
            assertEquals(at, h - 24f, p.picture.b, 0.01f)
            val right = p.next(20)?.first?.r ?: p.words.r
            assertEquals("$at: as much room at either side", p.picture.l, w - maxOf(right, p.words.r), 1f)
            assertTrue("$at: a cover under a clip looks out nowhere", p.cover(under = true).w < p.picture.w)
        }
    }
}
