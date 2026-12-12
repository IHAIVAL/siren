package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.LocalLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** 2.5.1 A-1 (home's glow breath) and A-4 (the three cover rails that move; widths since 2.8.x). */
class HomeMotionTest {
    private val e = 1e-4f

    @Test fun breathStartsAndEndsFullAndIsDimmestHalfway() {
        assertEquals(1f, WashBreath.at(0), e)
        assertEquals(1f - WashBreath.DEPTH, WashBreath.at(WashBreath.PERIOD_MS / 2), e)
        assertEquals(1f, WashBreath.at(WashBreath.PERIOD_MS), e)
        assertEquals("one breath after another, the same", WashBreath.at(1234), WashBreath.at(1234 + 3 * WashBreath.PERIOD_MS), e)
    }

    @Test fun breathStaysWithinItsDepthAndNeverJumps() {
        var last = WashBreath.at(0)
        for (ms in 0L..2 * WashBreath.PERIOD_MS step 16) {
            val v = WashBreath.at(ms)
            assertTrue("$ms: $v", v in (1f - WashBreath.DEPTH - e)..(1f + e))
            // a frame's step is far under one 8-bit alpha step: no visible change from one frame to the next
            assertTrue("$ms: ${abs(v - last)}", abs(v - last) < WashBreath.STEP)
            last = v
        }
    }

    @Test fun theCardsBlurTheBreathsMiddle() {
        // (2.5.2 R4: the still wash under the glass cards stands halfway between the breath's ends)
        val mid = (WashBreath.at(0) + WashBreath.at(WashBreath.PERIOD_MS / 2)) / 2f
        assertEquals(mid, WashBreath.STILL, 1e-4f)
        assertEquals(WashBreath.STILL, WashBreath.STILL_FN(), 0f)
    }

    @Test fun onlyAVisibleChangeIsDrawn() {
        assertFalse(WashBreath.worthDrawing(1f, 1f - WashBreath.STEP / 2))
        assertTrue(WashBreath.worthDrawing(1f, 1f - WashBreath.STEP))
        assertTrue(WashBreath.worthDrawing(0.9f, 0.95f))
    }

    // (2.8.x: RailScale's drawn-smaller scale became RailWidth's laid-out width; the same checks on the new function,
    // the halfway value now the smoothstep's, RailGeometryTest and RailWidthTest cover the laid-out rail)
    @Test fun railCardIsFullInTheMiddleAndSmallestAtTheEnds() {
        assertEquals(1f, RailWidth.grow(500f, 500f, 500f), e)
        assertEquals(0f, RailWidth.grow(0f, 500f, 500f), e)
        assertEquals(0f, RailWidth.grow(1000f, 500f, 500f), e)
        assertEquals("past the end it stays at the end's size", 0f, RailWidth.grow(1400f, 500f, 500f), e)
        assertEquals("halfway (smoothstep)", 0.5f, RailWidth.grow(250f, 500f, 500f), e)
        assertEquals("both sides alike", RailWidth.grow(300f, 500f, 500f), RailWidth.grow(700f, 500f, 500f), e)
        assertEquals("calm in the middle: a tenth of the way out loses under 3 %", true, RailWidth.grow(450f, 500f, 500f) > 0.97f)
    }

    @Test fun railWidthWithNoWidthStaysSafe() {
        val v = RailWidth.grow(10f, 0f, 0f)
        assertTrue("an empty rail gives a finite size: $v", v.isFinite() && v in 0f..1f)
        assertEquals("the narrowest card", 339, RailWidth.slotPx(394))
        assertTrue(RailWidth.slotPx(0) >= 1)
        assertEquals(RailWidth.MIN, RailWidth.slotPx(1000) / 1000f, 1e-3f)
    }

    @Test fun onlyAlbumAndPlaylistRowsScale() {
        fun item(type: String) = BrowseItem(type, "x", "$type:x", "Name")
        assertTrue(RailWidth.holdsCovers(listOf(item("album"), item("album"))))
        assertTrue(RailWidth.holdsCovers(listOf(item("playlist"))))
        assertTrue(RailWidth.holdsCovers(listOf(item(LocalLibrary.TYPE_ALBUM))))
        assertFalse("songs", RailWidth.holdsCovers(listOf(item("track"))))
        assertFalse("artists", RailWidth.holdsCovers(listOf(item("artist"))))
        assertFalse("the device's artists", RailWidth.holdsCovers(listOf(item(LocalLibrary.TYPE_ARTIST))))
        assertFalse("a mixed row", RailWidth.holdsCovers(listOf(item("album"), item("artist"))))
        assertFalse("nothing", RailWidth.holdsCovers(emptyList()))
    }

    /** The rails that scale are the three asked for and no others: Spotify home's album and playlist rows, local albums. */
    @Test fun scaledRailsAreOnlyTheThreeAskedFor() {
        val main = File("src/main/kotlin")
        val uses = main.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line -> if (Regex("""\bscaled\s*=""").containsMatchIn(line)) "${f.name}:${i + 1}" else null }
        }.map { it.substringBefore(':') }.toList()
        assertEquals(listOf("Home.kt", "Home.kt", "LocalPages.kt"), uses.sorted())
        val home = File(main, "com/oneuibook/siren/next/browse/Home.kt").readText()
        assertTrue(home.contains("\"/me/top/artists?limit=15&time_range=medium_term\", sq, refresh, scale = false)"))
        assertTrue(home.contains("\"/me/playlists?limit=50\", sq, refresh, scale = true)"))
    }
}
