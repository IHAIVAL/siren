@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)

package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The app's queue on screen (UNIFIED_MODE_PLAN §4.3): where a song is from, put elsewhere by its grip or held, swept out. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-mdpi")
class QueueRowsTest {
    private fun song(s: Source, id: String, title: String) = Track(TrackId.of(s, id), title, "가수", "", 200_000)
    private val first = listOf(song(Source.SPOTIFY, "a", "하나"), song(Source.YTM, "bbbbbbbbbbb", "둘"), song(Source.LOCAL, "3", "셋"), song(Source.SPOTIFY, "d", "넷"))
    private var rows by mutableStateOf(first)
    private var mine by mutableStateOf(4)
    private var there by mutableStateOf(false)
    private val log = ArrayList<String>()
    private lateinit var act: ComponentActivity
    private val list = LazyListState()

    @Before fun pace() { Frames.pace(); Frames.fresh() }

    private fun open() {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF26262C))) {
                QueueRows(rows, null, QueueEdit(mine,
                    remove = { i, t -> log += "remove $i ${t.title}"; rows = rows - t },
                    move = { i, t, to -> log += "move $i ${t.title} $to"; rows = (rows - t).toMutableList().apply { add(to, t) } }), there, list) { log += "play $it" }
            }
        }
        settle()
    }
    /** (each frame laid out as the device's is, which makes the rows of a list: Robolectric's own pass does not come after another test's) */
    private fun settle(ms: Long = 400) = repeat(maxOf(1, (ms / 16).toInt())) { Frames.run(16); root(act.window.decorView)?.measureAndLayoutForTest() }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    private fun titled(t: String) = nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == t } }.boundsInRoot.center
    private fun said(t: String) = nodes().filter { t in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
    private fun titles() = nodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text }.filter { t -> first.any { it.title == t } }

    /** A finger from [from] by [d], held [hold] ms first. */
    private fun drag(from: Offset, d: Offset, hold: Long = 0, up: Boolean = true) {
        val v = act.window.decorView
        val t0 = SystemClock.uptimeMillis()
        fun at(k: Int, p: Offset) = v.dispatchTouchEvent(MotionEvent.obtain(t0, SystemClock.uptimeMillis(), k, p.x, p.y, 0))
        at(MotionEvent.ACTION_DOWN, from)
        settle(16)
        // (the long press waits by the real clock)
        repeat((hold / 50).toInt()) { Thread.sleep(50); settle(16) }
        for (i in 1..10) { at(MotionEvent.ACTION_MOVE, from + d * (i / 10f)); settle(16) }
        if (up) { at(MotionEvent.ACTION_UP, from + d); settle() }
    }

    private fun picture(name: String) {
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(b))
        File("build/outputs/queue-rows").apply { mkdirs() }.resolve("$name.png").outputStream().use { Bitmap.createBitmap(b, 0, 0, v.width, 290).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun rowsSayWhereTheyAreFromOnceTheyAreNotAllFromOnePlace() {
        open()
        picture("mixed")
        assertEquals(2, said(act.getString(R.string.nav_source_spotify)).size)
        assertEquals(1, said(act.getString(R.string.nav_source_ytm)).size)
        assertEquals(1, said(act.getString(R.string.source_local)).size)
        rows = listOf(first[0], first[3])
        settle()
        assertEquals(0, said(act.getString(R.string.nav_source_spotify)).size)
    }

    @Test fun theGripPutsASongInAnotherPlace() {
        open()
        val grip = said(act.getString(R.string.lyrics_order_drag, "하나")).single().boundsInRoot.center
        val row = titled("둘").y - titled("하나").y
        drag(grip, Offset(0f, row * 2.1f), up = false)
        picture("held")
        assertEquals("nothing is moved before it is let go", emptyList<String>(), log)
        act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(0, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, grip.x, grip.y + row * 2.1f, 0))
        settle()
        assertEquals(listOf("move 0 하나 2"), log)
        assertEquals(listOf("둘", "셋", "하나", "넷"), titles())
        val y = titles().map { titled(it).y }
        assertEquals("each row stands in its own place", y.sorted(), y)
        assertEquals(row, y[1] - y[0], 0.6f)
    }

    @Test fun aRowHeldAnywhereMovesAndATapStillPlays() {
        open()
        val row = titled("둘").y - titled("하나").y
        drag(titled("넷"), Offset(0f, -row * 3.4f), hold = 700)
        assertEquals(listOf("move 3 넷 0"), log)
        log.clear()
        drag(titled("둘"), Offset.Zero)
        assertEquals(listOf("play 2"), log)
        log.clear()
        // (held and let go where it was: nothing)
        drag(titled("둘"), Offset.Zero, hold = 700)
        assertEquals(emptyList<String>(), log)
    }

    @Test fun sweptToTheLeftARowGoesOut() {
        open()
        drag(titled("둘"), Offset(-90f, 0f))
        assertEquals("not far enough", emptyList<String>(), log)
        drag(titled("셋") + Offset(180f, 0f), Offset(-200f, 0f))
        assertEquals(listOf("remove 2 셋"), log)
        assertEquals(listOf("하나", "둘", "넷"), titles())
    }

    /** What a sweep and the grip do, for who has no finger on the row (the user's spec of 2027-01-02, 33.1). */
    @Test fun aScreenReaderIsOfferedTheSame() {
        open()
        fun offers() = nodes().mapNotNull { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.CustomActions) }.filter { it.isNotEmpty() }
        fun act(row: Int, name: Int) { offers()[row].first { it.label == act.getString(name) }.action(); settle() }
        assertEquals(4, offers().size)
        assertEquals("the first cannot go up", 2, offers().first().size); assertEquals("nor the last down", 2, offers().last().size)
        act(1, R.string.nav_move_up); act(0, R.string.nav_move_down); act(2, R.string.nav_remove_tab)
        assertEquals(listOf("move 1 둘 0", "move 0 둘 1", "remove 2 셋"), log)
    }

    /** A key of a keyboard; Robolectric has no one to take the window out of its touch mode. */
    private fun key(code: Int, meta: Int = 0) {
        val root = View::class.java.getMethod("getViewRootImpl").invoke(act.window.decorView)!!
        root.javaClass.getDeclaredMethod("ensureTouchModeLocally", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(root, false)
        for (a in 0..1) act.dispatchKeyEvent(android.view.KeyEvent(0, SystemClock.uptimeMillis(), a, code, 0, meta, 7, 0, 0, android.view.InputDevice.SOURCE_KEYBOARD))
        settle()
    }
    private val alt = android.view.KeyEvent.META_ALT_ON or android.view.KeyEvent.META_ALT_LEFT_ON
    private fun focus(n: SemanticsNode) { key(android.view.KeyEvent.KEYCODE_SHIFT_LEFT); n.config[androidx.compose.ui.semantics.SemanticsActions.RequestFocus].action!!.invoke(); settle() }
    private fun focused(words: List<String>) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }?.let { n -> all(n).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }.firstOrNull { it in words } }

    /** Alt with Up or Down: the song goes a place, the keyboard with it; not out of the list, and not another player's. */
    @Test fun aKeyMovesASong() {
        com.oneuibook.siren.next.browse.Keys.here = true
        try {
            open()
            val titles = first.map { it.title }
            val down = android.view.KeyEvent.KEYCODE_DPAD_DOWN; val up = android.view.KeyEvent.KEYCODE_DPAD_UP
            fun row(t: String) = nodes().last { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.RequestFocus) != null && all(n).any { c -> c.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == t } } }
            focus(row("둘")); assertEquals("둘", focused(titles))
            key(down, alt); key(down, alt)
            assertEquals(listOf("하나", "셋", "넷", "둘"), titles()); assertEquals("둘", focused(titles))
            key(down, alt); assertEquals("the last stays", 2, log.size)
            key(up, alt); assertEquals(listOf("하나", "셋", "둘", "넷"), titles()); assertEquals("둘", focused(titles))
            mine = 0; settle(); key(up, alt); assertEquals("another player's", 3, log.size)
        } finally { com.oneuibook.siren.next.browse.Keys.here = false }
    }

    @Test fun anotherPlayersListIsNotEdited() {
        mine = 0
        open()
        assertEquals(0, said(act.getString(R.string.lyrics_order_drag, "하나")).size)
        drag(titled("둘") + Offset(180f, 0f), Offset(-220f, 0f))
        drag(titled("넷"), Offset(0f, -150f), hold = 700)
        assertTrue(log.toString(), log.none { it.startsWith("remove") || it.startsWith("move") })
    }

    @Test fun songsAnotherDeviceDoesNotHaveAreFaint() {
        there = true
        open()
        picture("there")
        val b = BitmapOf(act.window.decorView)
        // (the writing's brightest point: white on the rows that play there, faint on those passed over)
        fun bright(t: String): Int { val c = titled(t); return (-10..10).flatMap { x -> (-8..8).map { y -> b.getPixel((c.x + x).toInt(), (c.y + y).toInt()) and 0xFF } }.max() }
        assertTrue("${bright("하나")} ${bright("둘")} ${bright("셋")}", bright("하나") > bright("둘") + 60 && bright("넷") > bright("셋") + 60)
    }

    private fun BitmapOf(v: View): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }

    private fun many(n: Int) { rows = List(n) { song(Source.SPOTIFY, "m$it", "곡 $it") }; mine = n; there = false }
    private fun songs() = nodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text }.filter { it.startsWith("곡 ") }.map { it.substring(2).toInt() }

    /** Of a long queue only the rows in sight are there, the last ones too once it is scrolled there (audit PERF-1). */
    @Test fun ofALongQueueOnlyTheRowsInSightAreMade() {
        many(500)
        open()
        val seen = songs()
        assertTrue("$seen", seen.size in 10..20 && seen == seen.indices.toList())
        list.requestScrollToItem(500)
        settle()
        assertEquals("the end of it", 499, songs().last())
        assertTrue("${songs()}", songs().size in 10..20)
    }

    /** Held at the list's lower edge, a row goes on down with the list, past where it stood, and is put where the finger is. */
    @Test fun aRowHeldAtTheEdgeGoesFarDownTheList() {
        many(200)
        open()
        val grip = said(act.getString(R.string.lyrics_order_drag, "곡 2")).single().boundsInRoot.center
        val row = titled("곡 1").y - titled("곡 0").y
        val h = act.window.decorView.height.toFloat()
        drag(grip, Offset(0f, h - 20f - grip.y), up = false)
        settle(3_000)
        assertTrue("its own row is far out of sight: ${songs()}", songs().first { it != 2 } > 10)
        assertEquals("nothing is moved before it is let go", emptyList<String>(), log)
        // (off the edge, to a row in the middle: the one under the finger makes room)
        val y = h / 2f
        fun at(k: Int) = act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(0, SystemClock.uptimeMillis(), k, grip.x, y, 0))
        at(MotionEvent.ACTION_MOVE); settle(300)
        val top = list.firstVisibleItemIndex - 1 + list.firstVisibleItemScrollOffset / row
        at(MotionEvent.ACTION_UP); settle()
        val to = log.single().substringAfterLast(' ').toInt()
        assertTrue(log.single(), log.single().startsWith("move 2 곡 2 "))
        assertEquals("the place under the finger", (y - row / 2f) / row + top, to.toFloat(), 1f)
        assertEquals("and it stands there", y, titled("곡 2").y, row)
    }

    /** Let go of without a change it goes back to its place, and the list is as it was. */
    @Test fun aRowPutBackWhereItWasLeavesTheListAsItWas() {
        open()
        val was = titles().map { titled(it).y }
        val grip = said(act.getString(R.string.lyrics_order_drag, "둘")).single().boundsInRoot.center
        drag(grip, Offset(0f, 26f))
        assertEquals(emptyList<String>(), log)
        assertEquals(was, titles().map { titled(it).y })
        val b = BitmapOf(act.window.decorView)
        val c = titled("둘")
        assertTrue("it is drawn again", (-10..10).any { x -> (-8..8).any { y -> b.getPixel((c.x + x).toInt(), (c.y + y).toInt()) and 0xFF > 200 } })
    }

    /** The finger moves a row: the others stand where they are or make room, and none is gone through again for it (audit PERF-1). */
    @Test fun aRowOnItsWayCostsNothingButItself() {
        many(200)
        open()
        val grip = said(act.getString(R.string.lyrics_order_drag, "곡 2")).single().boundsInRoot.center
        val row = titled("곡 1").y - titled("곡 0").y
        drag(grip, Offset(0f, 20f), up = false)
        var made = 0; var on = true
        androidx.compose.runtime.Composer.setTracer(object : androidx.compose.runtime.CompositionTracer {
            override fun isTraceInProgress() = on
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { if (info.substringBefore(" (").endsWith(".stringResource")) made++ }
            override fun traceEventEnd() {}
        })
        val moves = 40
        var ms = 0.0
        for (i in 1..moves) {
            val t = System.nanoTime()
            act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(0, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, grip.x, grip.y + 20f + row * 4f * i / moves, 0))
            settle(16)
            ms += (System.nanoTime() - t) / 1e6
        }
        on = false
        act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(0, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, grip.x, grip.y + 20f + row * 4f, 0))
        settle()
        println("MEASURE PERF-1 a row dragged over 4 others in a queue of 200: rows gone through $made in $moves moves, %.1f ms a move".format(ms / moves))
        assertEquals(listOf("move 2 곡 2 6"), log)
        assertTrue("$made rows for $moves moves", made <= moves)
    }
}
