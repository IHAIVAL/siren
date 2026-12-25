package com.oneuibook.siren.next.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.skiko.MainUIDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import kotlin.math.abs
import kotlin.math.sin

/**
 * 3.17.1 (the user's recording of 3.17.0 with the face off, docs/PLAYER_STUTTER_PLAN.md §11, L1): the plateau's rows and their
 * shadow were drawn anew on every frame for the bar's wave alone. The rows now stay a picture while the wave moves, and what is
 * seen is what one layer with the shadow round both showed.
 */
class ShadedTest {
    private val w = 420; private val h = 240; private val d = 2f
    private var wave by mutableFloatStateOf(0f)
    /** Where the bar stands, dp down. */
    private var at by mutableFloatStateOf(52f)
    private var title by mutableStateOf("Shooting Star 별빛")
    private var overDraws = 0; private var underDraws = 0

    /** The bar: a line across, over it a wave [tall] dp high that is another one with each [wave]. */
    @Composable private fun Under() = Canvas(Modifier.offset(8.dp, (at - 16f).dp).requiredSize(194.dp, 32.dp).graphicsLayer { }) {
        underDraws++
        val y = size.height / 2f
        for (i in 0..96) {
            val x = size.width * i / 97f
            val up = (sin(i * 0.3f + wave) * 0.5f + 0.5f) * 23.dp.toPx()
            drawRect(Color(0xFFE92D44).copy(alpha = 0.6f), Offset(x, y - up), Size(size.width / 97f, up))
        }
        drawRect(Color.White.copy(alpha = 0.3f), Offset(0f, y - 2f), Size(size.width, 4f))
    }
    /** Rows above, on and under the bar, some of them half see-through. */
    @Composable private fun Over() = Box(Modifier.fillMaxSize().drawBehind { overDraws++ }) {
        BasicText(title, Modifier.offset(8.dp, 4.dp), style = TextStyle(Color.White, 16.sp))
        BasicText("Some Artist", Modifier.offset(8.dp, 28.dp), style = TextStyle(Color.White.copy(alpha = 0.74f), 12.sp))
        BasicText("1:01", Modifier.offset(8.dp, 60.dp), style = TextStyle(Color.White.copy(alpha = 0.6f), 11.sp))
        Box(Modifier.offset(90.dp, 78.dp).requiredSize(30.dp).background(Color.White))
        // (one that ends at the box's very foot)
        Box(Modifier.offset(150.dp, 108.dp).requiredSize(30.dp, 12.dp).background(Color.White.copy(alpha = 0.8f)))
    }

    @Composable private fun Ground(content: @Composable () -> Unit) =
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFD0E0F0), Color(0xFF806040))))) { content() }
    @Composable private fun InOneLayer() = Ground { Box(Modifier.fillMaxSize().graphicsLayer { renderEffect = previewShadow(d) }) { Under(); Over() } }
    @Composable private fun InTwo() = Ground { Shaded({ (at - 24f) * d..(at + 3f) * d }, { Under() }) { Over() } }

    private fun <T> onWindow(f: () -> T): T {
        var r: Result<T>? = null
        EventQueue.invokeAndWait { r = runCatching(f) }
        return r!!.getOrThrow()
    }
    private var ns = 0L
    private fun ImageComposeScene.shot(): org.jetbrains.skia.Bitmap = onWindow {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        ns += 16_000_000L
        val img = render(ns)
        org.jetbrains.skia.Bitmap().apply { allocPixels(img.imageInfo); img.readPixels(this) }
    }
    private fun scene(content: @Composable () -> Unit) = onWindow { ImageComposeScene(w, h, Density(d), coroutineContext = MainUIDispatcher) { content() } }

    /** The largest difference of one colour channel, and how many pixels differ at all. */
    private fun apart(a: org.jetbrains.skia.Bitmap, b: org.jetbrains.skia.Bitmap): Pair<Int, Int> {
        var most = 0; var n = 0
        for (y in 0 until h) for (x in 0 until w) {
            val p = a.getColor(x, y); val q = b.getColor(x, y)
            val m = listOf(16, 8, 0).maxOf { abs((p shr it and 255) - (q shr it and 255)) }
            if (m > 0) n++; if (m > most) most = m
        }
        return most to n
    }

    @Test fun itIsTheOneLayersPicture() {
        val one = scene { InOneLayer() }; val two = scene { InTwo() }
        try {
            // (the bar in the middle, at the box's top and foot, where the band ends on the box's edge, and wholly outside)
            for (y in listOf(52f, 10f, 0f, 100f, 118f, 300f)) for (p in listOf(0f, 1f, 2.5f)) {
                at = y; wave = p
                val (most, n) = apart(one.shot(), two.shot())
                assertTrue("bar $y dp down, wave $p: at most $most of 255 apart, in $n pixels", most <= 1)
            }
            // (and the shadow is there: without it the picture is another one)
            at = 52f
            val bare = scene { Ground { Under(); Over() } }
            try { assertTrue(apart(one.shot(), bare.shot()).first > 60) } finally { onWindow { bare.close() } }
        } finally { onWindow { one.close(); two.close() } }
    }

    /**
     * The rows' own picture does not hold the wave, or each step of it would have that whole picture and its shadow made anew:
     * told a reach far from the bar, nothing of the bar is seen (as it was, one layer round both, it is).
     */
    @Test fun theRowsPictureDoesNotHoldTheWave() {
        val far = scene { Ground { Shaded({ 0f..2f }, { Under() }) { Over() } } }
        val rows = scene { Ground { Shaded({ null }, { }) { Over() } } }
        val one = scene { InOneLayer() }
        try {
            wave = 1f
            assertEquals("the rows alone", 0, apart(far.shot(), rows.shot()).first)
            assertTrue("the bar beside them in one layer", apart(one.shot(), rows.shot()).first > 60)
        } finally { onWindow { far.close(); rows.close(); one.close() } }
    }

    @Test fun theRowsStayAPictureWhileTheWaveMoves() {
        val s = scene { InTwo() }
        try {
            s.shot(); s.shot()
            val rows = overDraws; val waves = underDraws
            for (i in 1..20) { wave = i * 0.1f; s.shot() }
            assertEquals("the wave drawn on every frame", 20, underDraws - waves)
            assertEquals("the rows not once", 0, overDraws - rows)
            // (a row that changes is seen, on the bar's band too)
            val one = scene { InOneLayer() }
            try {
                title = "Another title"
                val (most, n) = apart(one.shot(), s.shot())
                assertTrue("a new title: at most $most of 255 apart, in $n pixels", most <= 1)
            } finally { onWindow { one.close() } }
        } finally { onWindow { s.close() } }
    }
}
