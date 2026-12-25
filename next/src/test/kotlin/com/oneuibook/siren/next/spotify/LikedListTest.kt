package com.oneuibook.siren.next.spotify

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * 2.0.0 b68 item 9 (first Spotify connect used up the API and the app stuttered), F3: the liked list is read in one place,
 * the pages 1.5 s apart from the web player and 30 s apart when only the developer API answers; the kept list is taken
 * while its first page matches; a wait stops the read.
 */
@RunWith(RobolectricTestRunner::class)
class LikedListTest {
    private var clock = 1_000_000_000L
    private val slept = ArrayList<Long>()
    private val webAsked = ArrayList<Int>()
    private val devAsked = ArrayList<Pair<Long, Int>>()
    private var liked = (1..120).map { "s$it" }
    /** Pages the web player answers (null: every page; empty: none). */
    private var webAnswers: Set<Int>? = null
    private var wait = 0L

    private fun page(offset: Int): JSONObject {
        val a = JSONArray()
        liked.drop(offset).take(50).forEach { a.put(JSONObject().put("track", JSONObject().put("id", it).put("name", "Song $it"))) }
        return JSONObject().put("items", a).put("total", liked.size).put("next", if (offset + 50 < liked.size) "more" else JSONObject.NULL)
    }

    private fun list(file: File?) = LikedList(file,
        { o -> webAsked += o; if (webAnswers?.contains(o) != false) page(o) else null },
        { o -> devAsked += clock to o; page(o) },
        { wait }, { ms -> slept += ms; clock += ms }, { clock })

    private fun tmp() = File(java.nio.file.Files.createTempDirectory("liked").toFile(), "liked_list.json")

    @Test fun theWebPlayersPagesComeOneAndAHalfSecondsApart() {
        val l = list(null)
        val r = l.read()!!
        assertTrue(r.whole)
        assertEquals(liked, r.ids())
        assertEquals(listOf(0, 50, 100), webAsked)
        assertTrue("the developer API not asked", devAsked.isEmpty())
        assertEquals(listOf(LikedList.WEB_GAP_MS, LikedList.WEB_GAP_MS), slept)
    }

    /** Just connected with a page of likes or less: there is no rest to wait a minute for (통합's likes came in that late). */
    @Test fun aListOfOnePageIsThereAtOnceTheFirstTime() {
        liked = (1..6).map { "s$it" }
        val r = list(tmp()).read(restAfterMs = 60_000L)!!
        assertTrue(r.whole)
        assertEquals(liked, r.ids())
        assertTrue(slept.isEmpty())
    }

    @Test fun onlyTheDeveloperApiThenAPageEveryThirtySeconds() {
        webAnswers = emptySet()
        liked = (1..220).map { "s$it" }
        val pages = ArrayList<Int>()
        val l = list(null)
        val r = l.read(onPage = { pages += it.size })!!
        assertTrue(r.whole)
        assertEquals(220, r.ids().size)
        // (F6: the self test's line counts the pages by where they came from)
        assertTrue(l.line(), l.line().contains("pages web 0 / developer API 5"))
        assertEquals(listOf(0, 50, 100, 150, 200), devAsked.map { it.second })
        val gaps = devAsked.zipWithNext { a, b -> b.first - a.first }
        assertTrue("30 s between the developer API's pages: $gaps", gaps.all { it >= LikedList.DEV_GAP_MS })
        assertEquals("the ✓ fill in page by page", listOf(50, 50, 50, 50, 20), pages)
    }

    @Test fun theKeptListIsTakenWhileItsFirstPageMatches() {
        val f = tmp()
        list(f).read()
        webAsked.clear()
        // (a restart: a new reader over the same file)
        val again = list(f).read()!!
        assertTrue(again.unchanged)
        assertEquals("only the first page", listOf(0), webAsked)
        assertEquals(120, again.ids().size)
        // a new like on top: read whole again
        webAsked.clear()
        liked = listOf("new") + liked
        val changed = list(f).read()!!
        assertFalse(changed.unchanged)
        assertEquals(listOf(0, 50, 100), webAsked)
        assertEquals("new", changed.ids().first())
        // the same list a week later: read whole once more
        webAsked.clear()
        clock += LikedList.KEEP_MS + 1
        assertFalse(list(f).read()!!.unchanged)
        assertEquals(listOf(0, 50, 100), webAsked)
    }

    @Test fun aWaitStopsTheReadAndNothingIsTakenAsUnliked() {
        val f = tmp()
        list(f).read()
        liked = listOf("new") + liked
        webAsked.clear()
        val l = LikedList(f, { o -> webAsked += o; if (o > 0) { wait = 60_000L }; page(o) }, { null }, { wait }, { clock += it }, { clock })
        val r = l.read()!!
        assertFalse(r.whole)
        assertEquals("stopped after the page that brought the wait", listOf(0, 50), webAsked)
        assertTrue("the rest from the kept list", r.ids().containsAll(liked))
        assertEquals(1, l.shortReads.get())
        // while Spotify asks to wait nothing is asked
        webAsked.clear()
        assertNull(l.read())
        assertTrue(webAsked.isEmpty())
    }

    @Test fun oneReaderForTheTicksAndTheSongsMadeAhead() {
        val l = list(tmp())
        l.read()
        webAsked.clear()
        // (Pregen after the ✓: the same reader, only its first page)
        assertTrue(l.read()!!.unchanged)
        assertEquals(listOf(0), webAsked)
        assertEquals(1, l.wholeReads.get())
    }

    /** Audit SRCA-2: a page may be short of songs with more after it. The web player leaves out a song it can't show, */
    @Test fun aPageShortOfASongIsNotTheEnd() {
        val l = LikedList(null, { o -> webAsked += o; page(o).apply {
            if (o == 0) getJSONArray("items").remove(10)
            put("next", if (o + 50 < liked.size) "https://api.spotify.com/v1/me/tracks?offset=${o + 50}&limit=50" else JSONObject.NULL)
        } }, { null }, { wait }, { clock += it }, { clock })
        val r = l.read()!!
        assertTrue(r.whole)
        assertEquals(liked - "s11", r.ids())
        assertTrue("$webAsked", webAsked.size <= 4)
    }

    /** and the first page kept here is short of the song whose like was just taken back: the 51st has moved up to be the 50th. */
    @Test fun aPageAfterALikeTakenBackMissesNoSong() {
        liked = (1..120).map { "s$it" }
        val kept = page(0).apply { getJSONArray("items").remove(3); put("total", 119) }
        liked = liked - "s4"
        val l = LikedList(null, { o -> webAsked += o; if (o == 0) kept else page(o) }, { null }, { wait }, { clock += it }, { clock })
        val r = l.read()!!
        assertTrue(r.whole)
        assertEquals("all of them, none twice", liked, r.ids())
    }

    /** A list that was cut so before and kept as whole is read again. */
    @Test fun aCutListKeptBeforeIsReadAgain() {
        val f = tmp()
        val cut = JSONArray().apply { liked.take(49).forEach { put(JSONObject().put("id", it).put("name", "Song $it")) } }
        f.writeText(JSONObject().put("at", clock).put("total", 120).put("head", "s1").put("whole", true).put("tracks", cut).toString())
        val r = list(f).read()!!
        assertTrue(r.whole)
        assertEquals(liked, r.ids())
        // (once: the next start takes what is kept)
        webAsked.clear()
        assertTrue(list(f).read()!!.unchanged)
        assertEquals(listOf(0), webAsked)
    }
}
