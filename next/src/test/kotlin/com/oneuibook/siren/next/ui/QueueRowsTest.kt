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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

    @Before fun pace() { Frames.pace(); Frames.fresh() }

    private fun open() {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            val scroll = rememberScrollState()
            Column(Modifier.fillMaxSize().background(Color(0xFF26262C)).verticalScroll(scroll)) {
                QueueRows(rows, null, QueueEdit(mine,
                    remove = { i, t -> log += "remove $i ${t.title}"; rows = rows - t },
                    move = { i, t, to -> log += "move $i ${t.title} $to"; rows = (rows - t).toMutableList().apply { add(to, t) } }), there, scroll) { log += "play $it" }
            }
        }
        settle()
    }
    private fun settle(ms: Long = 400) = Frames.run(ms)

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
}
