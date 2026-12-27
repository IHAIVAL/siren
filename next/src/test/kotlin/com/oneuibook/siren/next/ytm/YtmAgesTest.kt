package com.oneuibook.siren.next.ytm

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** 12-26: how long what YouTube Music said of a list or a page stands ([YtmAges]). */
class YtmAgesTest {
    private var now = -YtmAges.AGAIN_MS
    private val was = YtmAges.clock
    init { YtmAges.clock = { now }; settled(); now = 1_000L }
    @After fun back() { now = -YtmAges.AGAIN_MS; settled(); YtmAges.clock = was }
    /** (a change that is still settling is not carried over to another test's clock) */
    private fun settled() { YtmAges.changed(); YtmAges.clear() }

    private fun ask(key: String = "a", during: () -> Unit = {}) = YtmAges.ask(key) { during(); key }

    @Test fun itStandsForHalfAnHourFromWhenItWasAskedFor() {
        assertFalse(YtmAges.fresh("a"))
        ask { now += 5_000 }
        assertTrue(YtmAges.fresh("a")); assertFalse("another", YtmAges.fresh("b"))
        now = 1_000L + YtmAges.AGAIN_MS - 1; assertTrue(YtmAges.fresh("a"))
        now++; assertFalse(YtmAges.fresh("a"))
        assertTrue("a longer time of its own", YtmAges.fresh("a", 2 * YtmAges.AGAIN_MS))
        assertFalse("none at all", YtmAges.fresh("a", 0L))
    }

    @Test fun whatDidNotComeOrIsNotAllOfItDoesNotStand() {
        ask()
        try { YtmAges.ask("b") { throw YtmError(500, "") }; fail() } catch (_: YtmError) {}
        assertFalse(YtmAges.fresh("b"))
        YtmAges.ask("a", { false }) { "half" }
        assertFalse("the newer one is what is kept", YtmAges.fresh("a"))
    }

    /** Pulled down, or another account: also what was still on its way. */
    @Test fun clearedItIsAskedForAtOnce() {
        ask(); YtmAges.clear(); assertFalse(YtmAges.fresh("a"))
        ask { YtmAges.clear() }; assertFalse(YtmAges.fresh("a"))
        ask(); assertTrue(YtmAges.fresh("a"))
    }

    @Test fun aChangeOfTheUsersEndsAllThatIsTheAccounts() {
        ask(); ask("b")
        YtmAges.change {
            assertFalse("while it is on its way", YtmAges.fresh("a"))
            ask(); assertFalse("read before it was done", YtmAges.fresh("a"))
            now += 300
        }
        assertFalse(YtmAges.fresh("a")); assertFalse(YtmAges.fresh("b"))
        assertTrue("a feed that does not mind", YtmAges.fresh("a", minds = false))
        // (YouTube Music may still say as before)
        ask(); assertFalse("just after it", YtmAges.fresh("a"))
        now += 60_000; ask(); assertTrue(YtmAges.fresh("a"))
        try { YtmAges.change { throw YtmError(500, "") }; fail() } catch (_: YtmError) {}
        assertFalse("it may have been done all the same", YtmAges.fresh("a"))
    }

    @Test fun everyChangeToTheAccountIsOne() {
        val cat = YtmCatalog({ _, _, _, _ -> com.oneuibook.siren.next.spotify.HttpResponse(200, """{"playlistId":"PLnew","status":"STATUS_SUCCEEDED"}""") }, "ko", "KR", auth = { mapOf("Cookie" to "x") })
        val all = mapOf<String, () -> Unit>("subscribe" to { cat.subscribe("UC1", true) }, "like" to { cat.like("aaaaaaaaaaa", true) }, "dislike" to { cat.dislike("aaaaaaaaaaa") },
            "add" to { cat.addToPlaylist("PL1", "aaaaaaaaaaa") }, "album" to { cat.saveAlbum("OLAK5uy_1", true) }, "playlist" to { cat.createPlaylist("밤", listOf("aaaaaaaaaaa")) })
        val left = all.filter { (_, does) -> now += 120_000; ask(); check(YtmAges.fresh("a")); does(); YtmAges.fresh("a") }.keys
        assertEquals(emptySet<String>(), left)
    }
}
