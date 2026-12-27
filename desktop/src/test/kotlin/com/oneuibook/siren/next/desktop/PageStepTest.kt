package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.desktop.design.Motion
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.shell.PageStep
import com.oneuibook.siren.next.desktop.shell.pageStep
import java.awt.EventQueue
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pages while the sheet they lie in grows or shrinks beside a pane (desktop/.../shell/PageStep.kt). */
@OptIn(ExperimentalComposeUiApi::class)
class PageStepTest {
    private var sheet by mutableFloatStateOf(200f)
    private var wide by mutableStateOf(200)
    private var out by mutableStateOf(false)
    private var ink by mutableStateOf(Color.Red)
    private var measured = 0
    private val step = PageStep()
    private var clock = 0L

    // (left: always the same; the rest: [ink])
    private val scene = ImageComposeScene(200, 100, Density(1f), coroutineContext = Dispatchers.Main + Motion) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.layout { m, c -> val p = m.measure(c.copy(minWidth = sheet.toInt(), maxWidth = sheet.toInt())); layout(p.width, p.height) { p.place(0, 0) } }.fillMaxHeight()) {
                Box(Modifier.pageStep(step, out, wide)) {
                    Box(Modifier.layout { m, c -> measured++; val p = m.measure(c); layout(p.width, p.height) { p.place(0, 0) } }.fillMaxSize().background(ink)) {
                        Box(Modifier.width(20.dp).fillMaxHeight().background(Color.White))
                    }
                }
            }
        }
    }

    private fun frame(ms: Int = 16, before: () -> Unit = {}): Bitmap {
        var b: Bitmap? = null
        EventQueue.invokeAndWait { before(); clock += ms * 1_000_000L; scene.render(clock).let { i -> b = Bitmap.makeFromImage(i); i.close() } }
        return b!!
    }

    private fun Bitmap.at(x: Int) = getColor(x, 50).let { c -> Triple(c shr 16 and 255, c shr 8 and 255, c and 255) }

    @After fun close() { EventQueue.invokeAndWait { scene.close() }; Motion.on = true }

    @Test fun `laid out once a step, the old look going over into the new`() {
        frame(); frame()
        assertEquals(Triple(255, 0, 0), frame().at(100))
        measured = 0
        // (the pane is told to come: the page is laid out for what it leaves, and the first picture is still the old one)
        val first = frame { out = true; wide = 120; ink = Color.Blue }
        assertEquals(Triple(255, 0, 0), first.at(100))
        assertEquals(Triple(255, 0, 0), first.at(150))
        assertEquals(Triple(255, 255, 255), first.at(10))
        val way = (1..12).map { i -> frame { sheet = maxOf(120f, 200f - 8f * i) } }
        assertEquals(1, measured)
        // (what is the same in both does not change by anything)
        for (b in way) assertEquals(Triple(255, 255, 255), b.at(10))
        val blue = way.map { it.at(100).third }
        assertTrue("$blue", blue.zipWithNext().all { (a, b) -> b >= a } && blue.count { it in 1..254 } >= 4)
        for (b in way) b.at(100).let { (r, _, bl) -> assertEquals("nothing shines through in between", 255f, (r + bl).toFloat(), 2f) }
        assertEquals(Triple(0, 0, 255), way.last().at(100))
        // (the sheet ends there)
        assertEquals(Triple(0, 0, 0), way.last().at(150))
        assertNull(step.old)
    }

    @Test fun `turned round in the middle nothing jumps`() {
        repeat(3) { frame() }
        frame { out = true; wide = 120; ink = Color.Blue }
        val there = (1..3).map { frame() }.last().at(100)
        // (no time goes by in it)
        val turned = frame(0) { out = false; wide = 200; ink = Color.Red }.at(100)
        assertEquals(there.first.toFloat(), turned.first.toFloat(), 2f)
        assertEquals(there.third.toFloat(), turned.third.toFloat(), 2f)
        repeat(Times.PAGE / 16 + 3) { frame() }
        assertEquals(Triple(255, 0, 0), frame().at(100))
        assertNull(step.old)
    }

    @Test fun `a width that changes by hand, or with nothing to move, is followed at once`() {
        repeat(3) { frame() }
        assertEquals(Triple(0, 0, 255), frame { wide = 150; ink = Color.Blue }.at(100))
        assertNull(step.old)
        Motion.on = false
        assertEquals(Triple(255, 0, 0), frame { out = true; wide = 120; ink = Color.Red }.at(100))
        assertNull(step.old)
    }
}
