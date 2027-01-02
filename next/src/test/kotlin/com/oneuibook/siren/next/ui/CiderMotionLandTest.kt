package com.oneuibook.siren.next.ui

import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_ALBUM_ROW
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * docs/ALBUM_STUTTER_PLAN.md S4 (user 12-24, the frame record: 56 % of the frames of the half second after an album opened
 * were slow, and its list and colours came in on its way): what comes for a page while it is on its way goes on the screen
 * in the frame in which the way ends, all at once; its colours change after that.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionLandTest : SmallMotionRig() {
    private val wide = 390.8f
    private val m get() = app.browse
    private val flow get() = m.flow!!
    private val asked = CountDownLatch(1)
    private val comes = CountDownLatch(1)
    @After fun letGo() { comes.countDown(); Moving.clearForTest() }

    private fun rows() = nodes().count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_ALBUM_ROW }
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
    private fun tiles() = nodes().filter { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { ", " in it } &&
        n.boundsInRoot.let { it.width / dd in 120f..260f && it.left >= 0f && it.right / dd <= wide && it.top / dd > 200f && it.bottom / dd < 780f } }
        .map { n -> n.boundsInRoot.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) } }

    @Test fun whatComesOnTheWayWaitsForItsEnd() {
        start(); Moving.clock = { SystemClock.uptimeMillis() }; settle(1500)
        grown(); songs(); later(); colours()
    }

    /** Frames until the way has begun; then [half] a dozen more. */
    private fun halfWay() { var n = 0; while (flow.still) { frame(); nodes(); assertTrue("it never starts", n++ < 60) }; repeat(6) { frame(); nodes() }; assertFalse(flow.still) }

    /** The songs come now, on the way: none of them is there until its last frame, and then all are. */
    private fun toItsEnd(come: CountDownLatch) {
        assertEquals(0, rows())
        val made = Composed.pages
        come.countDown()
        var n = 0; while (m.spotify.pageLoads.get() > 0 && n++ < 400) Thread.sleep(5)
        assertEquals(0, m.spotify.pageLoads.get())
        n = 0
        while (true) {
            frame()
            if (flow.still) break
            assertEquals("frame $n: songs on the way", 0, rows()); assertEquals("frame $n: pages made on the way", made, Composed.pages)
            assertTrue(n++ < 120)
        }
        assertTrue("it came with the way still going: $n frames before its end", n > 5)
        val now = rows()
        assertTrue("the songs are there as it ends: $now", now >= 5)
        frame(3); assertEquals("all of them", now, rows())
    }

    // as above, for a page that grows out of its tile
    private fun grown() {
        val go = CountDownLatch(1)
        // (b1: the first tile since a card that the rows above have is on home once, 01-02)
        for ((n, id) in ((1..20).map { "al_t$it" } + "b1").withIndex()) {
            val tracks = JSONArray((1..12).map { t -> Fixtures.track("${id}_$t", "Song $t of $n", "Somebody", id).put("track_number", t) })
            val answer = Fixtures.album(id, "Album $n", "Somebody").put("tracks", JSONObject().put("items", tracks).put("total", 12)).toString()
            f.answers["/albums/$id"] = { go.await(20, TimeUnit.SECONDS); HttpResponse(200, answer) }
        }
        val from = tiles().first()
        press(from.cx to from.cy)
        assertEquals(1, m.stack().size)
        halfWay()
        assertTrue("out of its tile", m.grow.move != null)
        toItsEnd(go)
        settle(600); m.back(); settle(1200); assertEquals(0, m.stack().size)
    }

    // an album's songs come half way
    private fun songs() {
        val tile = tiles().first()
        val it = Items.item(Fixtures.album("late1", "Late", "Somebody"))!!
        val tracks = JSONArray((1..12).map { n -> Fixtures.track("late_t$n", "Late song $n", "Somebody", "late1").put("track_number", n) })
        val whole = Fixtures.album("late1", "Late", "Somebody").put("tracks", JSONObject().put("items", tracks).put("total", 12))
        for (p in listOf("/albums/late1", "/albums/late1/tracks?limit=50")) f.answers[p] = {
            asked.countDown(); comes.await(20, TimeUnit.SECONDS)
            HttpResponse(200, (if (p.endsWith("50")) JSONObject().put("items", tracks).put("total", 12) else whole).toString())
        }
        Moving.clearForTest(); Moving.clock = { SystemClock.uptimeMillis() }
        assertTrue(Moving.resting)
        m.openItem(it, null)
        halfWay()
        assertTrue("asked at once", asked.await(5, TimeUnit.SECONDS))
        assertFalse("other work waits", Moving.resting)
        val t = System.nanoTime(); Moving.awaitStill(); assertTrue("what somebody waits for does not", System.nanoTime() - t < 40_000_000L)
        toItsEnd(comes)
        assertTrue(texts().any { it == "Late song 1" })
        assertFalse("and the rest is half a second off", Moving.resting)
        settle(600); assertTrue(Moving.resting)
        m.back(); settle(1200); assertEquals(0, m.stack().size); assertTrue(tile.w > 0)
    }

    // songs that come long after, the page at rest with the one under it kept: at once
    private fun later() {
        val go = CountDownLatch(1)
        val tracks = JSONArray((1..12).map { n -> Fixtures.track("last_t$n", "Last song $n", "Somebody", "last1").put("track_number", n) })
        f.answers["/albums/last1"] = { go.await(20, TimeUnit.SECONDS); HttpResponse(200, Fixtures.album("last1", "Last", "Somebody").put("tracks", JSONObject().put("items", tracks).put("total", 12)).toString()) }
        m.openItem(Items.item(Fixtures.album("last1", "Last", "Somebody"))!!, null)
        settle(3000)
        assertEquals(0, rows()); assertEquals(2, flow.here.size)
        go.countDown()
        var n = 0; while (m.spotify.pageLoads.get() > 0 && n++ < 400) Thread.sleep(5)
        frame(3)
        assertTrue("the songs are there: ${rows()}", rows() >= 6)
        m.back(); settle(1200)
    }

    // the page of a playlist whose picture was never seen: its colours stay off until it stands
    private fun colours() {
        f.ok("/playlists/new1", Fixtures.playlist("new1", "New").toString())
        f.ok("/playlists/new1/items?limit=50", Fixtures.page(JSONObject().put("item", Fixtures.track("n1", "One", "Somebody"))))
        m.openItem(Items.item(Fixtures.playlist("new1", "New"))!!, null)
        halfWay()
        // (its picture has come by now)
        Thread.sleep(300); frame()
        fun ground() = look(LBox(4f, 860f, 14f, 870f)).at(8f, 865f)
        val made = Composed.pages
        var n = 0; var last = 0
        while (true) { frame(); if (flow.still) break; assertEquals("frame $n", made, Composed.pages); last = ground(); assertTrue(n++ < 120) }
        assertTrue("it came with the way still going", n > 5)
        assertTrue("as it ends: ${ground().toUInt().toString(16)} after ${last.toUInt().toString(16)}", apart(ground(), last) <= 6)
        settle(1500)
        assertTrue("then they come: ${ground().toUInt().toString(16)}", apart(ground(), last) > 12)
        assertEquals(listOf<Route>(Route.Detail(Items.item(Fixtures.playlist("new1", "New"))!!)), m.stack())
        m.back(); settle(1200)
    }
}
