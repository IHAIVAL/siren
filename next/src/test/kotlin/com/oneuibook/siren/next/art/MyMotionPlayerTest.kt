package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import android.graphics.Color
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit

/**
 * 3.2.0 C2 (docs/CUSTOM_MOTION_PLAN.md 5): the user's own clip comes before Canvas and Apple's (user card 12-19 19:21 KST
 * "내 영상 먼저"); a phone on its side shows only the square ones; a square clip's first picture is the player's cover
 * and its mirror sheet is made from it, while the widget keeps the song's own cover (user card 12-19 20:27 KST).
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MyMotionPlayerTest {
    private val a = TrackId.of(Source.SPOTIFY, "a")
    private val b = TrackId.of(Source.SPOTIFY, "b")
    private fun clip(name: String, onCover: Boolean) = Clip(File(name), 100, if (onCover) 100 else 178, onCover = onCover)

    @Test fun mineComesBeforeCanvasAndApple() {
        val canvas = mapOf(a to clip("canvas_a", false), b to clip("canvas_b", false))
        val apple = mapOf(a to clip("apple_a", true), b to clip("apple_b", true))
        val mine = mapOf(a to clip("mine_a", true))
        val shown = ClipOrder.shown(canvas, apple, mine, appleFirst = false, phoneSide = false)
        assertEquals("mine_a", shown[a]!!.file.name)
        assertEquals("canvas_b", shown[b]!!.file.name)
        assertEquals("mine_a", ClipOrder.shown(canvas, apple, mine, appleFirst = true, phoneSide = false)[a]!!.file.name)
        // (taken off: back to Canvas)
        assertEquals("canvas_a", ClipOrder.shown(canvas, apple, emptyMap(), appleFirst = false, phoneSide = false)[a]!!.file.name)
    }

    @Test fun aPhoneOnItsSideShowsOnlyTheSquareOnes() {
        val canvas = mapOf(a to clip("canvas_a", false))
        val tall = ClipOrder.shown(canvas, emptyMap(), mapOf(a to clip("mine_tall", false)), appleFirst = false, phoneSide = true)
        assertNull(tall[a])
        val square = ClipOrder.shown(canvas, mapOf(a to clip("apple_a", true)), mapOf(a to clip("mine_sq", true)), appleFirst = false, phoneSide = true)
        assertEquals("mine_sq", square[a]!!.file.name)
    }

    private object Direct : AbstractExecutorService() {
        override fun execute(command: Runnable) = command.run()
        override fun shutdown() {}
        override fun shutdownNow() = mutableListOf<Runnable>()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }

    private fun png(c: Int): ByteArray = java.io.ByteArrayOutputStream().also {
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }.compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    // (3.3.0 E5, user card 12-20 01:54 KST "재생 표시 전부 + 앨범 목록": the widget shows the user's cover too, so the song's
    // own cover is no longer kept apart for it; was ...TheWidgetKeepsTheSongs with Art.plain checked)
    @Test fun theClipsFirstPictureIsTheCoverAndItsMirror() {
        val dir = Files.createTempDirectory("mm_art").toFile()
        val red = png(Color.RED)
        val blue = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val store = TrackArtStore(dir, Direct) { red }
        val asked = ArrayList<String>()
        store.local = { k -> asked += k; blue }
        val t = Track(a, "Lemon", "米津玄師", "STRAY SHEEP", 255_000, "https://i.scdn.co/image/a")
        var key: String? = "file:///data/covers/mm_0123.jpg?v=0123"
        store.artOf = { if (it.id == a) key else null }
        store.follow(PlayerState(track = t))
        val art = store.ready.value.getValue(a)
        assertTrue(art.whole)
        assertEquals(Color.BLUE, art.cover.getPixel(32, 32))
        assertNotNull(art.sheet)
        // (the mirror sheet is made from the clip's picture: blue, nothing of the song's red cover)
        val sh = art.sheet!!.bitmap
        val px = (0 until 16).flatMap { i -> (0 until 16).map { j -> sh.getPixel(i * sh.width / 16, j * sh.height / 16) } }
        assertEquals(0, px.maxOf { Color.red(it) })
        assertTrue(px.any { Color.blue(it) > 0 })
        assertEquals(listOf("file:///data/covers/mm_0123.jpg?v=0123"), asked)
        // (taken off: the song's own cover again)
        key = null
        store.remake(t)
        val back = store.ready.value.getValue(a)
        assertEquals(Color.RED, back.cover.getPixel(32, 32))
        assertSame(back, store.ready.value[a])
    }
}
