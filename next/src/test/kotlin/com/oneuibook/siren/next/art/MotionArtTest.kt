package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import android.graphics.Color
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 * 3.7.2 (docs/CANVAS_ROUND_PLAN.md 3, user 12-21 "움직이는 커버도 전용 미러 필요", card 12-22 01:38 KST "플레이어 화면만"):
 * an Apple moving cover's own art is made from its first picture (cover, colours, mirror sheet), in a store of those
 * pictures only; a song with no moving cover gets none there (the album's art is the song's own store's); the player's
 * colours are that art's while the moving cover is the one shown.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MotionArtTest {
    private val a = TrackId.of(Source.SPOTIFY, "a")
    private val b = TrackId.of(Source.SPOTIFY, "b")

    private object Direct : AbstractExecutorService() {
        override fun execute(command: Runnable) = command.run()
        override fun shutdown() {}
        override fun shutdownNow() = mutableListOf<Runnable>()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }

    @Test fun theMovingCoversArtIsMadeFromItsFirstPictureOnly() {
        val dir = Files.createTempDirectory("motion_art").toFile()
        val green = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val fetched = ArrayList<String>()
        val store = TrackArtStore(dir, Direct) { fetched += it; null }
        store.ownOnly = true
        store.local = { green }
        store.artOf = { t -> if (t.id == a) "file:///cache/apple_motion/123.jpg?v=1" else null }
        val ta = Track(a, "Night Visions", "Imagine Dragons", "Night Visions", 200_000, "https://i.scdn.co/image/a")
        val tb = Track(b, "Demons", "Imagine Dragons", "Night Visions", 200_000, "https://i.scdn.co/image/b")
        store.follow(PlayerState(track = ta, upNext = listOf(tb)))
        val art = store.ready.value[a]
        assertNotNull(art)
        assertEquals(Color.GREEN, art!!.cover.getPixel(32, 32))
        // (its mirror sheet is of the first picture: green, nothing else)
        val sh = art.sheet!!.bitmap
        val px = (0 until 8).flatMap { i -> (0 until 8).map { j -> sh.getPixel(i * sh.width / 8, j * sh.height / 8) } }
        assertTrue(px.any { Color.green(it) > 0 })
        assertEquals(0, px.maxOf { Color.red(it) })
        // (no moving cover: no art in this store, and the album's cover was never fetched for it)
        assertNull(store.ready.value[b])
        assertTrue(fetched.isEmpty())
    }

    private fun clip(name: String, onCover: Boolean) = Clip(File(name), 100, if (onCover) 100 else 178, onCover = onCover)

    @Test fun theColoursAreTheMovingCoversWhileItIsTheOneShown() {
        val canvas = clip("canvas", false)
        val apple = clip("apple", true)
        // (only a moving cover: shown)
        assertTrue(ClipColors.motionShown(null, apple, canvasOn = true, motionOn = true, motionFirst = false, covered = false))
        // (a Canvas too: the Canvas first, unless the moving cover is put first or Canvas is off, for now or in Settings)
        assertFalse(ClipColors.motionShown(canvas, apple, canvasOn = true, motionOn = true, motionFirst = false, covered = false))
        assertTrue(ClipColors.motionShown(canvas, apple, canvasOn = true, motionOn = true, motionFirst = true, covered = false))
        assertTrue(ClipColors.motionShown(canvas, apple, canvasOn = false, motionOn = true, motionFirst = false, covered = false))
        // (moving covers off in Settings, or "커버 보기" chosen: the album's)
        assertFalse(ClipColors.motionShown(null, apple, canvasOn = true, motionOn = false, motionFirst = false, covered = false))
        assertFalse(ClipColors.motionShown(null, apple, canvasOn = true, motionOn = true, motionFirst = false, covered = true))
        assertFalse(ClipColors.motionShown(canvas, null, canvasOn = true, motionOn = true, motionFirst = false, covered = false))
    }

    /** The stage stands on the moving cover's own art past half its strength, on the album's before, and when it goes. */
    @Test fun theStageCrossesWithTheClip() {
        val px = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val album = Art(px, com.oneuibook.siren.next.state.Palette.DEFAULT)
        val own = Art(px, com.oneuibook.siren.next.state.Palette.DEFAULT)
        assertTrue(com.oneuibook.siren.next.ui.stageArt(album, own, 1f) === own)
        assertTrue(com.oneuibook.siren.next.ui.stageArt(album, own, 0.2f) === album)
        assertTrue(com.oneuibook.siren.next.ui.stageArt(album, null, 1f) === album)
    }
}
