package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The lyrics and the queue over the cover of the panel beside the pages, every frame of their way (user 2027-01-02 20:43 KST "사이드 패널 동작
 * 일관성 좀 넣자", 20:46 "가사랑 재생중 추가 클릭으로 켜지는거지", "패널 끄면 같이 꺼지고"): as the song's info they rise over it and go down from it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionSideLayerTest : SideGripRig() {
    private fun users() {
        tablet(); resize(1244f, 779f); device("tablet", 1244f, 779f); at(0f)
        app.store.update { it.copy(upNext = (1..40).map { i -> Track(TrackId("local:$i"), "다음 $i", "가수", durationMs = 180_000L) }) }; settle(900)
    }
    private fun box(tag: String): LBox? = boxes(tag).lastOrNull()
    private fun face() = box(TAG_SIDE_FACE)
    private class Seen(val face: LBox?, val lines: LBox?, val queue: LBox?, val card: LBox?, val end: Float)
    private fun watch(n: Int = 70) = List(n) { frame(); Seen(face(), box(SidePane.TAG_LINES), box(SidePane.TAG_QUEUE), card(), pageEnd()) }

    /** Each comes up over the cover, which stands still, and goes down from it again, one way; the panel and the page beside it do not move. */
    @Test fun eachRisesOverTheCover() {
        users(); open(SideTab.NOW); val c = card()!!; val end = pageEnd(); val cover = face()!!
        for (p in listOf(SideTab.LYRICS, SideTab.QUEUE)) for (up in listOf(true, false)) {
            fun Seen.it() = if (p == SideTab.LYRICS) lines else queue
            val rest = if (up) null else watch(1).single().it()!!.t
            motion.toggleAside(p); val seen = watch(); val what = "$p, ${if (up) "up" else "down"}"
            assertTrue("$what: the panel stands", seen.all { it.card == c && abs(it.end - end) < 0.5f })
            assertTrue("$what: the cover stands under it", seen.mapNotNull { it.face }.let { f -> f.size >= 5 && f.all { it == cover } })
            val tops = seen.mapNotNull { it.it()?.t }
            assertTrue("$what: one way: $tops", tops.zipWithNext().all { (x, y) -> if (up) y <= x + 0.5f else y >= x - 0.5f } && tops.map { it.toInt() }.distinct().size >= 6)
            assertTrue("$what: over all of the way: $tops, ${c.b}", (if (up) tops.first() else tops.last()) > c.t + c.h * 0.8f && (if (up) tops.last() else tops.first()) < c.t + (rest?.let { it - c.t + 90f } ?: 40f))
            // (the lyrics kept under the cover are at no strength from the first of these, and gone with the third)
            assertTrue("$what: and not the other", seen.drop(3).all { (if (p == SideTab.LYRICS) it.queue else it.lines) == null })
            settle(600)
            assertEquals(what, if (up) p else SideTab.NOW, motion.asideOpen); assertEquals("$what: the cover", !up, face() != null)
        }
        done()
    }

    /** One in the other's place: nothing moves. Under the song's info it is there already as that goes. */
    @Test fun theOtherComesInItsPlace() {
        users(); open(SideTab.LYRICS); val c = card()!!; val at = box(SidePane.TAG_LINES)!!
        motion.toggleAside(SideTab.QUEUE); val seen = watch()
        assertTrue("it stays up", motion.asideLayerUp.value == 1f && seen.all { it.face == null && it.card == c }); val q = seen.last().queue!!
        assertTrue("neither moves", seen.all { (it.lines == null || it.lines == at) && (it.queue == null || it.queue == q) } && seen.last().lines == null)
        open(SideTab.NOW); motion.showAsideInfo(true); settle(900)
        motion.toggleAside(SideTab.QUEUE); val from = watch()
        assertTrue("the info goes from over it", from.all { it.face == null && (it.queue == null || it.queue == q) } && from.last().queue == q); assertEquals(0f, motion.asideInfoUp.value, 0f)
        done()
    }

    /** Asked for while the panel is shut they come in with it, up already; shut, they go out with it, and the next time the cover comes alone. */
    @Test fun theyComeAndGoWithThePanel() {
        users()
        motion.toggleAside(SideTab.QUEUE); val came = watch(); settle(600); val rest = box(SidePane.TAG_QUEUE)!!; val c = card()!!
        assertTrue("with it, level", came.mapNotNull { it.queue }.let { q -> q.size >= 5 && q.all { abs(it.t - rest.t) < 0.5f } && q.any { it.l > rest.l + 8f } }); assertTrue("no cover on the way", came.all { it.face == null })
        motion.toggleSide(); val went = watch(); assertEquals(null, motion.asideOpen)
        assertTrue("out with it, level", went.mapNotNull { it.queue }.let { q -> q.size >= 4 && q.all { abs(it.t - rest.t) < 0.5f } }); assertTrue("no cover on the way", went.all { it.face == null })
        settle(600); assertEquals(null, card()); assertEquals(0f, motion.asideLayerUp.value, 0f)
        motion.toggleSide(); val next = watch(); assertEquals(SideTab.NOW, motion.asideOpen)
        assertTrue("the cover alone", next.all { it.queue == null && it.lines == null } && next.last().face!!.t == c.t)
        // (asked for again on its way out it comes back as the cover's, and what lay over that goes down)
        motion.toggleAside(SideTab.LYRICS); settle(900); motion.toggleSide(); frame(6); assertTrue("${motion.aside.value}", motion.aside.value in 0.05f..0.95f)
        motion.toggleSide(); val back = watch(); assertEquals(SideTab.NOW, motion.asideOpen)
        val ls = back.mapNotNull { it.card?.l }
        // (on a little by its own speed, then back, one way)
        assertTrue("no jump: $ls", ls.size == back.size && ls.zipWithNext().all { (x, y) -> abs(x - y) < 90f } && ls.drop(ls.indices.maxBy { ls[it] }).zipWithNext().all { (x, y) -> y <= x + 0.5f }); settle(600); assertEquals(null, box(SidePane.TAG_LINES)); assertEquals(c, card()!!)
        done()
    }

    /** What is under it ends where it begins: the cover is not seen through the queue, which lies bare on the ground, and above it is as it was. */
    @Test fun theCoverIsNotSeenThroughIt() {
        users(); open(SideTab.QUEUE); val c = card()!!; val q = box(SidePane.TAG_QUEUE)!!
        val ground = look(whole).let { p -> (1..9).map { p.at(c.l + 3f, c.t + c.h * it / 10f) } }
        open(SideTab.NOW); val cover = look(whole).let { p -> (1..9).map { p.at(c.l + 30f, c.t + c.h * it / 10f) } }
        assertTrue("the cover is another colour than the ground", ground.zip(cover).count { (a, b) -> apart(a, b) > 24 } >= 6)
        open(SideTab.QUEUE)
        down(c.cx to q.t + 60f); frame(2); move(0f, c.h * 0.5f, 24); frame(3); val k = motion.asideLayerUp.value; assertTrue("half down: $k", k in 0.35f..0.65f)
        val now = look(whole); val top = c.t + (1f - k) * c.h
        for (i in 1..9) { val y = c.t + c.h * i / 10f
            if (y > top + 12f) assertTrue("the ground at $y, it begins at $top", apart(now.at(c.l + 3f, y), ground[i - 1]) <= 24)
            if (y < top - 12f) assertTrue("the cover at $y, it begins at $top", apart(now.at(c.l + 30f, y), cover[i - 1]) <= 12) }
        up(); settle(900)
        done()
    }

    /** One pull is one step: the lyrics off the cover by the row at their foot, which is no list, however far; then the panel. */
    @Test fun onePullIsOneStep() {
        users(); open(SideTab.LYRICS); val c = card()!!
        down(c.cx to c.b - 20f); frame(2); move(0f, 30f, 6); move(0f, c.h * 0.9f, 30); frame(2); assertTrue("${motion.asideLayerUp.value}", motion.asideLayerUp.value < 0.2f); assertEquals("the panel stays", 1f, motion.asideUp.value, 0f)
        up(); settle(1200); assertEquals(SideTab.NOW, motion.asideOpen); assertEquals(false to "NOW", !m.prefs.getBoolean("side_panel", false) to m.prefs.getString("side_panel_tab", null))
        down(c.cx to c.t + 100f); frame(2); move(0f, c.h * 0.7f, 24); up(); settle(1200); assertEquals(null, motion.asideOpen); assertEquals(null, card())
        // (not far enough: back up)
        open(SideTab.LYRICS); down(c.cx to c.b - 20f); frame(2); move(0f, c.h * 0.3f, 24); frame(20); up(); settle(1200); assertEquals(SideTab.LYRICS, motion.asideOpen); assertEquals(1f, motion.asideLayerUp.value, 0f)
        done()
    }
}
