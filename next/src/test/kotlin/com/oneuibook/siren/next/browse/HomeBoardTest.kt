package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.settings.TAG_BOARD_CARD
import com.oneuibook.siren.next.settings.TAG_BOARD_MINI
import com.oneuibook.siren.next.settings.TAG_HOME_PREVIEW
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 설정 > 홈·탐색 화면's board (user 12-26 "ㅇㅇ" to its picture): home's rows as small pictures in home's own order, dragged by
 * their handles and hidden by their eyes, home itself beside them on a wide page; and none of it asks a service for
 * anything. Pictures: HOME_BOARD_SHOTS.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h2900dp-night-mdpi")
class HomeBoardTest {
    private var rig: UnifiedHomeRig? = null
    private var act: ComponentActivity? = null
    private var touches = 0
    @Before fun pace() { Frames.fresh(); Frames.pace(); Images.fetch = Fixtures::fakeImage; Images.dir = null }
    @After fun close() { gone(); rig?.close() }
    private fun gone() { act?.setContent {}; org.robolectric.shadows.ShadowLooper.idleMainLooper(); act?.finish() }

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { touches++ }
        override fun playUris(uris: List<String>, index: Int) { touches++ }
        override fun openPlayer() { touches++ }
        override fun login() { touches++ }
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun tree() = root(act!!.window.decorView)!!.also { it.measureAndLayoutForTest() }.semanticsOwner.unmergedRootSemanticsNode
    /** What can be read and touched: nothing in a picture. */
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun deep(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { deep(it) }
    private fun textsOf(l: List<SemanticsNode>) = l.flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun tagged(tag: String) = all(tree()).filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun cards() = all(tree()).filter { it.config.getOrNull(SemanticsProperties.TestTag).orEmpty().startsWith(TAG_BOARD_CARD) }.sortedBy { it.positionInRoot.y }
    private fun id(n: SemanticsNode) = n.config[SemanticsProperties.TestTag].removePrefix(TAG_BOARD_CARD)
    private fun ids() = cards().map(::id)
    private fun card(id: String) = cards().first { id(it) == id }
    private fun said(t: String) = all(tree()).firstOrNull { t in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
    private fun handle(name: String) = said("$name 끌어서 옮기기") ?: error("no handle of $name")
    /** The titles in home's own form ("n  name") among [l]. */
    private fun titlesOf(l: List<SemanticsNode>): List<String> = textsOf(l).let { t ->
        t.mapIndexedNotNull { i, s -> if (Regex("\\d+  ").matches(s)) s + t[i + 1] else s.takeIf { Regex("\\d+  .+").matches(it) } }
    }
    private fun minis() = cards().filter { c -> all(c).any { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BOARD_MINI } }

    private val pageW = androidx.compose.runtime.mutableFloatStateOf(411f)
    private fun show(m: BrowseModel, w: Float = 411f) {
        gone()
        pageW.floatValue = w
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act!!.setContent { CompositionLocalProvider(LocalPageW provides pageW.floatValue) { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(bottom = 80.dp)) } }
        settle()
    }
    private fun board(m: BrowseModel, w: Float = 411f) { m.select(Tab.SETTINGS); m.open(Route.Settings("look_home")); show(m, w); until("the cards") { cards().isNotEmpty() } }
    private fun settle() { repeat(3) { Frames.run(300); Frames.work(6) } }
    private fun until(what: String, ok: () -> Boolean) {
        repeat(60) { if (ok()) return; Frames.work(2) }
        throw AssertionError("never: $what\n${textsOf(deep(tree()))}")
    }
    private fun shot(name: String) {
        if (System.getenv("HOME_BOARD_SHOTS") == null) return
        val v = act!!.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        File("build/outputs/ui-screens").apply { mkdirs() }.resolve("home_board_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun touch(k: Int, p: Offset, t0: Long) { act!!.window.decorView.dispatchTouchEvent(MotionEvent.obtain(t0, SystemClock.uptimeMillis(), k, p.x, p.y, 0)) }
    /** A finger put on [from] and moved to [to] in ten steps; still down. */
    private fun hold(from: Offset, to: Offset): Long {
        val t0 = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, from, t0); Frames.run(16)
        for (i in 1..10) { touch(MotionEvent.ACTION_MOVE, from + (to - from) * (i / 10f), t0); Frames.run(16) }
        return t0
    }
    private fun drop(p: Offset, t0: Long) { Frames.run(100); touch(MotionEvent.ACTION_UP, p, t0); Frames.run(500); settle() }

    @Test fun theUnifiedBoardHasEveryRowInHomesOrderWithHomesNumbers() {
        val r = UnifiedHomeRig("hb_uni").also { rig = it }
        show(r.m)
        until("home") { titlesOf(all(tree())).size > 6 }
        settle()
        val home = titlesOf(all(tree()))
        board(r.m)
        assertEquals("all of them, the hidden ones in their places", UnifiedRow.entries.map { it.id }, ids())
        until("home's own rows") { titlesOf(deep(tree())).containsAll(home) }
        assertEquals("as home numbers them", home, titlesOf(deep(tree())))
        until("one is made for each card") { minis().size == UnifiedRow.entries.size }
        for (c in cards()) assertEquals(id(c), 100f, c.size.height.toFloat(), 1f)
        // (the hidden ones have a title without a number)
        val off = textsOf(deep(card("device_albums")))
        assertTrue(off.toString(), "내 기기 앨범" in off)
        shot("unified")
    }

    @Test fun spotifysBoardMovesAnyRowAndHomeFollows() {
        val r = UnifiedHomeRig("hb_sp").also { rig = it }
        r.m.pickSource(Source.SPOTIFY)
        board(r.m)
        assertEquals(HomePrefs.FIRST, ids())
        val from = handle("새로 나온 앨범").boundsInRoot.center
        val to = Offset(from.x, card("recent").boundsInRoot.center.y)
        val t0 = hold(from, to)
        // (it follows the finger, but for the little it takes to be a drag)
        assertEquals(to.y, card("newalbums").boundsInRoot.center.y, 20f)
        assertEquals("nothing is kept before it is let go", HomePrefs.FIRST, r.m.homePrefs.order())
        shot("held")
        val refresh = r.m.refresh
        drop(to, t0)
        val moved = listOf("newalbums") + (HomePrefs.FIRST - "newalbums")
        assertEquals(moved, r.m.homePrefs.order())
        assertEquals(moved, ids())
        assertTrue("home is made anew", r.m.refresh > refresh)
        val ys = cards().map { it.positionInRoot.y }
        assertTrue("each in its place: $ys", ys.zipWithNext().all { (a, b) -> kotlin.math.abs(b - a - 108f) < 1f })
        shot("spotify")
        r.m.select(Tab.HOME)
        show(r.m)
        until("home") { titlesOf(all(tree())).size > 5 }
        assertTrue(titlesOf(all(tree())).toString(), titlesOf(all(tree())).let { t -> t.none { it.endsWith("새로 나온 앨범") } || t.first() == "1  새로 나온 앨범" })
        // (back to the first order)
        board(r.m)
        all(tree()).filter { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && textsOf(all(n)).contains("기본 순서로 되돌리기") }.minBy { all(it).size }.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
        assertEquals(HomePrefs.FIRST, ids())
        assertEquals(HomePrefs.FIRST, r.m.homePrefs.order())
    }

    @Test fun theEyeHidesARowAndShowsItAgain() {
        val r = UnifiedHomeRig("hb_eye").also { rig = it }
        board(r.m)
        val before = ids()
        assertTrue(r.m.unifiedHome.on(UnifiedRow.HEARD))
        fun eye(t: String) { (said(t) ?: error("no eye: $t")).config[SemanticsActions.OnClick].action!!.invoke(); settle() }
        eye("최근·많이 들은 곡 숨기기")
        assertTrue(!r.m.unifiedHome.on(UnifiedRow.HEARD))
        assertEquals("its card stays where it was", before, ids())
        assertTrue("without a number", titlesOf(deep(card("heard"))).isEmpty())
        eye("최근·많이 들은 곡 보이기")
        assertTrue(r.m.unifiedHome.on(UnifiedRow.HEARD))
        eye("내 기기 앨범 보이기")
        assertTrue(r.m.unifiedHome.on(UnifiedRow.DEVICE_ALBUMS))
    }

    @Test fun aPictureTakesNoFingerAndTheHandleMovesByWordsToo() {
        val r = UnifiedHomeRig("hb_words").also { rig = it }
        board(r.m)
        val stack = r.m.stack().size
        for (id in listOf("recent", "today", "rankings")) {
            val p = card(id).boundsInRoot.let { Offset(it.left + 100f, it.center.y + 15f) }
            val t0 = SystemClock.uptimeMillis()
            touch(MotionEvent.ACTION_DOWN, p, t0); Frames.run(48); touch(MotionEvent.ACTION_UP, p, t0); Frames.run(300)
        }
        assertEquals("nothing opened", stack, r.m.stack().size)
        assertEquals("nothing played", 0, touches)
        fun act(name: String, label: String) = handle(name).config[SemanticsActions.CustomActions].firstOrNull { it.label == label }
        assertEquals("the first has no way up", null, act("최근 재생", "위로"))
        assertNotNull(act("오늘의 추천", "위로")!!.action!!.invoke())
        settle()
        val o = r.m.unifiedHome.order()
        assertEquals(o.indexOf(UnifiedRow.NEW_MUSIC), o.indexOf(UnifiedRow.TODAY) + 1)
        act("최근 재생", "아래로")!!.action!!.invoke()
        settle()
        assertEquals(1, r.m.unifiedHome.order().indexOf(UnifiedRow.RECENT))
    }

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-mdpi")
    @Test fun heldAtTheEdgeTheListGoesAlongAndTheCardStaysUnderTheFinger() {
        val r = UnifiedHomeRig("hb_edge").also { rig = it }
        board(r.m)
        val from = handle("최근 재생").boundsInRoot.center
        // (the list ends over the bar's 80dp and 24 more)
        val to = Offset(from.x, 891f - 104f - 14f)
        val t0 = hold(from, to)
        val top = card("today").positionInRoot.y
        repeat(40) { Frames.run(48); assertEquals("under the finger", to.y, card("recent").positionInRoot.y + 50f, 24f) }
        assertTrue("the list went along", card("today").positionInRoot.y < top - 300f)
        repeat(80) { Frames.run(48) }
        val y = card("recent").positionInRoot.y
        Frames.run(500)
        assertEquals("not past the last place", y, card("recent").positionInRoot.y, 1f)
        drop(to, t0)
        assertEquals("to the end", UnifiedRow.RECENT, r.m.unifiedHome.order().last())
    }

    @Config(sdk = [35], qualifiers = "ko-w900dp-h900dp-night-mdpi")
    @Test fun besideHomeItselfNothingIsAskedAndTheTouchedRowComesIntoSight() {
        val r = UnifiedHomeRig("hb_wide").also { rig = it }
        show(r.m, 900f)
        until("home") { titlesOf(all(tree())).size > 3 }
        settle(); settle()
        val sent = r.f.sent.toList(); val asked = r.asked.toList()
        board(r.m, 900f)
        assertEquals(1, tagged(TAG_HOME_PREVIEW).size)
        fun beside() = deep(tagged(TAG_HOME_PREVIEW).single())
        until("home's rows") { titlesOf(beside()).size > 2 }
        shot("wide")
        // (each picture has the columns of songs home has there)
        assertEquals(2, deep(card("heard")).count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_TRACK_COL })
        fun eye(t: String) { (said(t) ?: error("no eye: $t")).config[SemanticsActions.OnClick].action!!.invoke(); Frames.run(500); settle() }
        eye("내 기기 앨범 보이기")
        // (the row just switched on, the last of all, is what the home beside it shows now)
        until("the last row") { beside().any { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.endsWith("  내 기기 앨범") } && n.boundsInRoot.height > 0f } }
        eye("차트 보이기".takeIf { said(it) != null } ?: "나의 차트 보이기")
        eye("빠른 선곡 숨기기")
        until("without it") { titlesOf(beside()).none { it.endsWith("  빠른 선곡") } }
        val from = handle("최근 재생").boundsInRoot.center
        val to = from + Offset(0f, 330f)
        drop(to, hold(from, to))
        assertEquals(3, r.m.unifiedHome.order().indexOf(UnifiedRow.RECENT))
        settle(); settle()
        shot("wide_after")
        assertEquals("nothing more of Spotify", sent, r.f.sent.toList())
        assertEquals("nor of YouTube Music", asked, r.asked.toList())
    }

    /** Unfolded, or the player beside it closed: it is the same board, and the row touched last is in sight. */
    @Config(sdk = [35], qualifiers = "ko-w900dp-h900dp-night-mdpi")
    @Test fun aPageThatGrowsWhileOpenHasOneBoardStill() {
        val r = UnifiedHomeRig("hb_grow").also { rig = it }
        show(r.m, 900f)
        until("home") { titlesOf(all(tree())).size > 3 }
        settle(); settle()
        board(r.m, 500f)
        assertEquals(0, tagged(TAG_HOME_PREVIEW).size)
        // (a row switched while the page is narrow is the one the home shows when there is room for it)
        said("내 기기 앨범 보이기")!!.config[SemanticsActions.OnClick].action!!.invoke(); Frames.run(500); settle()
        for (w in listOf(880f, 900f)) { pageW.floatValue = w; settle() }
        assertEquals(1, tagged(TAG_HOME_PREVIEW).size)
        until("the last row") { deep(tagged(TAG_HOME_PREVIEW).single()).any { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.endsWith("  내 기기 앨범") } && n.boundsInRoot.height > 0f } }
    }

    @Test fun theBoardOpenedFirstAsksNothingAtAll() {
        for (spotify in listOf(false, true)) {
            rig?.close()
            val r = UnifiedHomeRig("hb_cold$spotify").also { rig = it }
            if (spotify) r.m.pickSource(Source.SPOTIFY)
            board(r.m)
            settle(); settle()
            assertEquals(emptyList<String>(), r.f.sent.toList())
            assertEquals(emptyList<String>(), r.asked.toList())
            // (nothing is kept: a title over bare shapes in every card)
            val first = textsOf(deep(card(if (spotify) "liked" else "saved_albums")))
            assertTrue(first.toString(), first.any { it.endsWith("좋아요 표시한 곡") || it.endsWith("저장한 앨범") })
        }
    }

    @Config(sdk = [35], qualifiers = "ko-w891dp-h411dp-night-mdpi")
    @Test fun aPhoneOnItsSideHasTheCardsAlone() {
        val r = UnifiedHomeRig("hb_side").also { rig = it }
        board(r.m, 891f)
        assertEquals(0, tagged(TAG_HOME_PREVIEW).size)
        assertEquals(560f, cards().first().size.width.toFloat(), 1f)
        shot("side")
    }

    @Test fun aHomeThatIsNotTheUsersToSetSaysSo() {
        val r = UnifiedHomeRig("hb_ytm").also { rig = it }
        r.m.pickSource(Source.YTM)
        r.m.select(Tab.SETTINGS); r.m.open(Route.Settings("look_home")); show(r.m)
        assertEquals(0, cards().size)
        assertTrue("이 홈은 YouTube Music이 주는 그대로라 줄을 바꿀 수 없어요" in textsOf(all(tree())))
        assertTrue("the rest of the page is there", "앨범 색 배경" in textsOf(all(tree())) || textsOf(all(tree())).size > 5)
        r.m.pickSource(Source.LOCAL)
        show(r.m)
        assertEquals(0, cards().size)
        assertTrue("내 기기 음악의 홈은 줄을 바꿀 수 없어요" in textsOf(all(tree())))
    }
}
