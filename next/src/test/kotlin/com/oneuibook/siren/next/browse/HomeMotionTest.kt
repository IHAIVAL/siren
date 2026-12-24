package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.ytm.Ytm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 2.5.1 A-1 (home's glow breath) and A-4 (the cover rails that move; widths since 2.8.x, the unified home's too since 12-24). */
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

    // (2.8.x: RailScale's drawn-smaller scale became the Cider fold at the right edge, user 12-13; RailGeometryTest and
    // RailWidthTest cover the laid-out rail)
    @Test fun aCardFoldsAsCidersDoNearTheRightEdge() {
        // the widths measured in the user's Cider recording: 227 px cards in a 1080 px window, left edge → width
        val measured = listOf(760f to 225f, 770f to 220f, 790f to 207f, 847f to 173f, 960f to 103f)
        for ((left, w) in measured) assertEquals("left edge at $left", w, 227f * RailWidth.share(1080f - left, 227f), 4f)
        assertEquals("full width from 1.42 cards out", 1f, RailWidth.share(1.42f * 227f, 227f), e)
        assertEquals(1f, RailWidth.share(900f, 227f), e)
        assertEquals("at the edge", RailWidth.AT_EDGE, RailWidth.share(0f, 227f), e)
        assertEquals("past the edge it goes on down, never below 0", 0f, RailWidth.share(-500f, 227f), e)
        var last = 2f
        for (x in 0..400) { val v = RailWidth.share(400f - x, 227f); assertTrue("narrower the closer to the edge", v <= last + 1e-6f); last = v }
    }

    @Test fun railWidthWithNoWidthStaysSafe() {
        val v = RailWidth.share(10f, 0f)
        assertTrue("a card of no width gives a finite share: $v", v.isFinite() && v in 0f..1f)
    }

    @Test fun onlyAlbumAndPlaylistRowsScale() {
        fun item(type: String) = BrowseItem(type, "x", "$type:x", "Name")
        assertTrue(RailWidth.holdsCovers(listOf(item("album"), item("album"))))
        assertTrue(RailWidth.holdsCovers(listOf(item("playlist"))))
        assertTrue(RailWidth.holdsCovers(listOf(item(LocalLibrary.TYPE_ALBUM))))
        // (every source's, 12-24: the unified home's rows hold them together)
        assertTrue(RailWidth.holdsCovers(listOf(item(Ytm.TYPE_ALBUM), item("album"), item(LocalLibrary.TYPE_ALBUM), item(Ytm.TYPE_PLAYLIST))))
        assertFalse("YouTube Music's artists", RailWidth.holdsCovers(listOf(item(Ytm.TYPE_ARTIST))))
        assertFalse("its songs and videos", RailWidth.holdsCovers(listOf(item(Ytm.TYPE_ALBUM), item(Ytm.TYPE_SONG))) || RailWidth.holdsCovers(listOf(item(Ytm.TYPE_VIDEO))))
        assertFalse("songs", RailWidth.holdsCovers(listOf(item("track"))))
        assertFalse("artists", RailWidth.holdsCovers(listOf(item("artist"))))
        assertFalse("the device's artists", RailWidth.holdsCovers(listOf(item(LocalLibrary.TYPE_ARTIST))))
        assertFalse("a mixed row", RailWidth.holdsCovers(listOf(item("album"), item("artist"))))
        assertFalse("nothing", RailWidth.holdsCovers(emptyList()))
    }

    /**
     * The rails that scale are the ones asked for and no others: Spotify home's album and playlist rows, local albums (user
     * 12-13), and the unified home's rows of covers (user 12-24 "앨범 스크롤할때 늘어나는 그게 없음"; as laid out:
     * UnifiedHomePageTest.everyRowOfCoversFoldsAtItsRightEdge).
     */
    @Test fun scaledRailsAreOnlyTheOnesAskedFor() {
        val uses = com.oneuibook.siren.next.Sources.all().flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line -> if (Regex("""\bscaled\s*=""").containsMatchIn(line)) "${f.name}:${i + 1}" else null }
        }.map { it.substringBefore(':') }.toList()
        // (of the unified home: a row and its stand-ins each, for its albums on the phone, its rows of several sources and its mixes)
        val unified = List(2) { "UnifiedHome.kt" } + List(4) { "UnifiedPickRows.kt" }
        assertEquals(listOf("Home.kt", "Home.kt", "LocalPages.kt") + unified + "YtmHome.kt", uses.sorted())
        // (YouTube Music's shelves only where the unified home shows them)
        val folding = com.oneuibook.siren.next.Sources.all().flatMap { f -> f.readLines().filter { Regex("""\bfold\s*=\s*true""").containsMatchIn(it) }.map { f.name } }.toList()
        assertEquals(listOf("UnifiedHome.kt"), folding)
        val home = com.oneuibook.siren.next.Sources.file("browse/Home.kt").readText()
        assertTrue(home.contains("\"/me/top/artists?limit=15&time_range=medium_term\", sq, refresh, scale = false)"))
        assertTrue(home.contains("\"/me/playlists?limit=50\", sq, refresh, scale = true)"))
    }
}
