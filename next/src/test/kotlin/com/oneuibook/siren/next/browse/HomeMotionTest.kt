package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.LocalLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** 2.5.1 A-1 (home's glow breath) and A-4 (the scale of the three cover rails). */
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

    @Test fun railCardIsFullInTheMiddleAndSmallestAtTheEnds() {
        assertEquals(1f, RailScale.of(500f, 500f, 500f, true), e)
        assertEquals(RailScale.MIN, RailScale.of(0f, 500f, 500f, true), e)
        assertEquals(RailScale.MIN, RailScale.of(1000f, 500f, 500f, true), e)
        assertEquals("past the end it stays at the end's size", RailScale.MIN, RailScale.of(1400f, 500f, 500f, true), e)
        assertEquals("halfway", 1f + (RailScale.MIN - 1f) / 2, RailScale.of(250f, 500f, 500f, true), e)
        assertEquals("both sides alike", RailScale.of(300f, 500f, 500f, true), RailScale.of(700f, 500f, 500f, true), e)
    }

    @Test fun railScaleOffOrWithNoWidthStaysSafe() {
        assertEquals(1f, RailScale.of(0f, 500f, 500f, false), e)
        val v = RailScale.of(10f, 0f, 0f, true)
        assertTrue("an empty rail gives a finite size: $v", v.isFinite() && v in RailScale.MIN..1f)
    }

    @Test fun onlyAlbumAndPlaylistRowsScale() {
        fun item(type: String) = BrowseItem(type, "x", "$type:x", "Name")
        assertTrue(RailScale.holdsCovers(listOf(item("album"), item("album"))))
        assertTrue(RailScale.holdsCovers(listOf(item("playlist"))))
        assertTrue(RailScale.holdsCovers(listOf(item(LocalLibrary.TYPE_ALBUM))))
        assertFalse("songs", RailScale.holdsCovers(listOf(item("track"))))
        assertFalse("artists", RailScale.holdsCovers(listOf(item("artist"))))
        assertFalse("the device's artists", RailScale.holdsCovers(listOf(item(LocalLibrary.TYPE_ARTIST))))
        assertFalse("a mixed row", RailScale.holdsCovers(listOf(item("album"), item("artist"))))
        assertFalse("nothing", RailScale.holdsCovers(emptyList()))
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
