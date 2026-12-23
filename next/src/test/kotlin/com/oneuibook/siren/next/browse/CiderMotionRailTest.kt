package com.oneuibook.siren.next.browse

import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The home rails come to rest with a card on the page margin (user 12-23 "가로 스크롤 시 자동 정지(역보정)",
 * docs/CIDER_MOTION_PLAN.md 8-1), driven by a finger and watched frame by frame, the folding rail and the plain one: flung
 * hard, flung a little, let go slowly either way, and flung into the end. After the finger lifts the rail only ever goes
 * one way (never past its stop and back), and the end keeps the last card whole.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class CiderMotionRailTest {
    @Before fun pace() = Frames.pace()

    private val d = 2f
    private val cardDp = 150f
    private val pitch = (cardDp + 12f) * d
    private val margin = PAGE_MARGIN * d
    private val count = 14
    private lateinit var act: ComponentActivity
    private lateinit var rootT: RootForTest
    private var folding by mutableStateOf(true)
    private var round by mutableStateOf(0)
    private var size by mutableStateOf(cardDp)

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    /** The rail's scroll (px), read off a card's own left edge; and the last card's right edge, null while it is not there. */
    private fun scroll(): Pair<Float, Float?> {
        Frames.run(0)
        rootT.measureAndLayoutForTest()
        val cards = all(rootT.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }.mapNotNull { n ->
            val t = n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.substringBefore(',') ?: return@mapNotNull null
            if (t.startsWith("Album ")) t.removePrefix("Album ").toInt() to n else null
        }.filter { (_, n) -> n.positionInRoot.x + n.size.width > 0f && n.positionInRoot.x < 822f }
        val (i, first) = cards.minBy { it.first }
        return margin + (i - 1) * (size + 12f) * d - first.positionInRoot.x to
            cards.firstOrNull { it.first == count }?.second?.let { it.positionInRoot.x + it.size.width }
    }

    private fun send(action: Int, down: Long, x: Float) {
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, 120f, 0)
        e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        act.window.decorView.dispatchTouchEvent(e)
    }

    /** A finger going [step] px a frame for [frames] frames from [x0], [rest] frames still, then lifted; the scroll of every frame after. */
    private fun move(x0: Float, step: Float, frames: Int, rest: Int = 0): List<Float> {
        val t = SystemClock.uptimeMillis()
        var x = x0
        send(MotionEvent.ACTION_DOWN, t, x)
        repeat(frames) { Frames.run(16); x += step; send(MotionEvent.ACTION_MOVE, t, x) }
        repeat(rest) { Frames.run(16); send(MotionEvent.ACTION_MOVE, t, x) }
        send(MotionEvent.ACTION_UP, t, x)
        val out = ArrayList<Float>()
        out += scroll().first
        repeat(220) { Frames.run(16); out += scroll().first }
        return out
    }

    private fun onACard(what: String, s: Float) {
        val off = abs(s / pitch - Math.round(s / pitch)) * pitch
        assertTrue("$what: rests with a card on the margin ($s, off by $off px)", off <= 1f)
    }

    private fun oneWay(what: String, way: List<Float>) {
        val dir = if (way.last() >= way.first()) 1f else -1f
        for (k in 1 until way.size) assertTrue("$what: frame $k goes back: ${way[k - 1]} -> ${way[k]} (to ${way.last()})", (way[k] - way[k - 1]) * dir >= -1f)
    }

    private fun check(name: String) {
        // a fling: on for several cards, one way, to a card
        val hard = move(780f, -80f, 7)
        oneWay("$name, hard", hard); onACard("$name, hard", hard.last())
        assertTrue("$name: a hard fling goes on (${hard.first()} to ${hard.last()})", hard.last() - hard.first() > 2 * pitch)
        // back again, lightly
        val back = move(200f, 22f, 6)
        oneWay("$name, light back", back); onACard("$name, light back", back.last())
        assertTrue("$name: a light fling back goes back", back.last() < back.first())
        // let go standing still, a little and most of a card along: back to the card, on to the next
        val from = back.last()
        val near = move(700f, -12f, 10, rest = 20)
        oneWay("$name, slow near", near); assertEquals("$name: a third of a card: back to the card", from, near.last(), 1f)
        val far = move(700f, -20f, 12, rest = 20)
        oneWay("$name, slow far", far); assertEquals("$name: most of a card: on to the next", from + pitch, far.last(), 1f)
        // the end: it holds, the last card whole
        repeat(3) { move(790f, -60f, 10) }
        val (end, last) = scroll()
        val max = margin + count * pitch - 12f * d + maxOf(4f, PAGE_MARGIN - 8f - 4f) * d - 822f
        assertEquals("$name: the end", max, end, 1f)
        assertTrue("$name: the last card whole ($last)", last != null && last <= 822f)
        val held = move(400f, -14f, 12, rest = 20)
        assertEquals("$name: let go at the end it stays there", max, held.last(), 1f)
        val out = move(200f, 30f, 6)
        oneWay("$name, out of the end", out); onACard("$name, out of the end", out.last())
    }

    @Test fun aRailRestsWithACardOnTheMargin() {
        val items = (1..count).map { i -> BrowseItem("album", "a$i", "spotify:album:a$i", "Album $i", "Artist $i") }
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Column(Modifier.fillMaxWidth()) { key(folding, round) { Rail(items, size.dp, key = { it.uri }, scaled = folding) { _, it -> CoverCard(it, size.dp) {} } } }
        }
        Frames.run(200)
        rootT = root(act.window.decorView)!!
        check("folding")
        // (the cards another size, as a fold or the split makes them: the one on the margin stays there)
        val at = Math.round(scroll().first / pitch)
        size = 120f; Frames.run(100)
        assertEquals("folding: resized, the same card on the margin", at * (120f + 12f) * d, scroll().first, 1f)
        size = cardDp; folding = false; Frames.run(200)
        check("plain")
        // the system's animations off: no fold, still a card on the margin
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        try {
            folding = true; round = 1; Frames.run(200)
            onACard("animations off", move(700f, -40f, 8).last())
        } finally { Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
    }
}
