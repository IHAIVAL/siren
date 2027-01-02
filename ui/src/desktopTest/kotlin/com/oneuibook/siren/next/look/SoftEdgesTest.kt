package com.oneuibook.siren.next.look

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skiko.MainUIDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import kotlin.math.abs

/** What is scrolled goes out of focus and away at its ends instead of being cut there (user 2027-01-02): [softEdges]. */
class SoftEdgesTest {
    private fun <T> onWindow(f: () -> T): T { var r: Result<T>? = null; EventQueue.invokeAndWait { r = runCatching(f) }; return r!!.getOrThrow() }

    /** [what] in a small window over a ground that is another colour at each place, as the album's are. */
    private inner class Window(what: @Composable () -> Unit) : AutoCloseable {
        private var ns = 0L
        private val scene = onWindow { ImageComposeScene(W, H, Density(1f), coroutineContext = MainUIDispatcher) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF204080), Color(0xFFC06030))))) { what() }
        } }
        fun frame(): Bitmap = onWindow { Snapshot.sendApplyNotifications(); ns += 16_000_000L; scene.render(ns).let { i -> Bitmap().apply { allocPixels(i.imageInfo); i.readPixels(this) } } }
        fun after(ms: Long): Bitmap { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { frame(); Thread.sleep(20) }; return frame() }
        override fun close() = onWindow { scene.close() }
    }
    private fun apart(a: Int, b: Int) = (0..2).maxOf { abs((a shr 8 * it and 255) - (b shr 8 * it and 255)) }
    private fun worst(a: Bitmap, b: Bitmap, y: IntRange = 0 until H) = y.maxOf { v -> (0 until W).maxOf { x -> apart(a.getColor(x, v), b.getColor(x, v)) } }
    private fun ground() = Window { }.use { it.frame() }

    private val colours = listOf(Color.White, Color.Black, Color(0xFF20E060))
    @Composable private fun Rows(list: LazyListState, mod: Modifier, n: Int = 30, first: () -> Color = { Color.White }) = LazyColumn(mod.fillMaxSize(), list, PaddingValues(bottom = 10.dp)) {
        items(n) { i -> Box(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 30.dp).drawBehind { drawRect(if (i == 9) first() else colours[i % 3]) }) }
    }

    @Test fun aCutRowGoesAwayIntoWhatIsBehindIt() {
        val bare = ground()
        val list = LazyListState(5, 13)
        val plain = Window { Rows(LazyListState(5, 13), Modifier) }.use { it.frame() }
        Window { Rows(list, Modifier.softEdges(list)) }.use { w ->
            val p = w.frame()
            assertTrue("it is cut without", worst(plain, bare, H - 1 until H) > 60)
            assertTrue("nothing of it at the foot: ${worst(p, bare, H - 1 until H)}", worst(p, bare, H - 1 until H) <= 6)
            assertTrue("nor at the head: ${worst(p, bare, 0 until 1)}", worst(p, bare, 0 until 1) <= 6)
            assertEquals("between them as it was", 0, worst(p, plain, 28 until H - 56))
            // (no line across it where the strip begins)
            for (y in listOf(28, H - 56)) assertTrue("at $y", (y - 1..y + 1).maxOf { worst(p, plain, it..it) } <= 12)
            // (out of focus, not only fainter: beside a row there is something of it)
            assertTrue("blurred", (H - 40 until H - 15).any { y -> apart(p.getColor(27, y), bare.getColor(27, y)) > 12 })
        }
    }

    @Test fun theLastRowIsAsClearAsAny() {
        val list = LazyListState(); val plainList = LazyListState()
        Window { Rows(list, Modifier.softEdges(list)) }.use { a -> Window { Rows(plainList, Modifier) }.use { b ->
            a.frame(); b.frame()
            onWindow { list.requestScrollToItem(29); plainList.requestScrollToItem(29) }
            a.frame(); b.frame()
            assertEquals(0, worst(a.frame(), b.frame(), 30 until H))
        } }
    }

    @Test fun whatFitsIsLeftAlone() {
        val list = LazyListState(); val before = SoftEdges.blurred
        val plain = Window { Rows(LazyListState(), Modifier, n = 5) }.use { it.frame() }
        Window { Rows(list, Modifier.softEdges(list), n = 5) }.use { w -> assertEquals(0, worst(w.frame(), plain)) }
        assertEquals("no blur made", before, SoftEdges.blurred)
    }

    @Test fun aColumnThatScrollsToo() {
        val bare = ground(); val s = ScrollState(0)
        @Composable fun Long(m: Modifier) = Column(m) { repeat(20) { Box(Modifier.fillMaxWidth().height(40.dp).background(colours[it % 3])) } }
        val plain = Window { Long(Modifier.verticalScroll(ScrollState(0))) }.use { it.frame() }
        Window { Long(Modifier.softEdges(s).verticalScroll(s)) }.use { w ->
            val p = w.frame()
            assertTrue(worst(p, bare, H - 1 until H) <= 6)
            assertEquals("its head is not cut", 0, worst(p, plain, 0 until H - 56))
            onWindow { runBlocking { s.scrollTo(s.maxValue) } }
            assertTrue("its end is clear", apart(w.frame().getColor(100, H - 1), plain.getColor(100, 50)) < 40 || s.value == s.maxValue)
            val end = w.frame(); assertEquals("to the edge", end.getColor(100, H - 20), end.getColor(100, H - 1))
        }
    }

    @Test fun underSomethingItsEndIsWhereThatBegins() {
        val bare = ground(); val list = LazyListState(5, 13)
        Window { Rows(list, Modifier.softEdges(list, under = { 60f }, covered = { 50f })) }.use { w -> val p = w.frame()
            assertTrue(worst(p, bare, H - 51 until H - 50) <= 6); assertTrue(worst(p, bare, 60 until 61) <= 6) }
    }

    /** What it costs, by what is made: two small pictures as it scrolls, none as it stands or is moved as a whole. */
    @Test fun noBlurIsMadeForAListThatStandsOrIsMovedAsAWhole() {
        val list = LazyListState(5, 13); val at = mutableStateOf(0)
        Window { Box(Modifier.offset { IntOffset(0, at.value) }) { Rows(list, Modifier.softEdges(list)) } }.use { w ->
            w.after(900)
            var n = SoftEdges.blurred
            repeat(10) { onWindow { runBlocking { list.scrollBy(3f) } }; w.frame() }
            assertEquals("its head and its foot, a step", 20, SoftEdges.blurred - n)
            w.after(1500)
            n = SoftEdges.blurred
            repeat(20) { w.frame() }
            assertEquals("it stands", n, SoftEdges.blurred)
            repeat(10) { onWindow { at.value += 4 }; w.frame() }
            assertEquals("it is moved", n, SoftEdges.blurred)
            w.after(5_000)
            assertTrue("once more at most, for what may have changed: ${SoftEdges.blurred - n}", SoftEdges.blurred - n <= 4)
        }
    }

    @Test fun aCoverThatComesIsSeenInItToo() {
        val list = LazyListState(0, 13); val colour = mutableStateOf(Color.White); val bare = ground()
        Window { Rows(list, Modifier.softEdges(list), first = { colour.value }) }.use { w ->
            val was = w.after(600)
            onWindow { colour.value = Color.Red }
            val now = w.after(1_600)
            // (row 9 at 347 .. 387: in the strip's blurred half)
            assertTrue("${Integer.toHexString(was.getColor(100, 375))} ${Integer.toHexString(now.getColor(100, 375))} on ${Integer.toHexString(bare.getColor(100, 375))}", apart(was.getColor(100, 375), now.getColor(100, 375)) > 40)
        }
    }

    private companion object { const val W = 200; const val H = 400 }
}
private suspend fun LazyListState.scrollBy(px: Float) { scroll { scrollBy(px) } }
