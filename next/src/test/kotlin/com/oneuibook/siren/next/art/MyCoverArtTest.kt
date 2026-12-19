package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import android.graphics.Color
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.nio.file.Files
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit

/**
 * 3.3.0 E4 (docs/COVER_EDIT_PLAN.md 3, user card 12-20 01:41 KST "B. 모양 그대로도"): the user's wide cover photo: the
 * player's cover is its middle square and its mirror sheet is made from the whole picture (its own sides beside the
 * cover, as a video's); a square or tall one's sheet is made from the cover alone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MyCoverArtTest {
    private val a = TrackId.of(Source.SPOTIFY, "a")

    private object Direct : AbstractExecutorService() {
        override fun execute(command: Runnable) = command.run()
        override fun shutdown() {}
        override fun shutdownNow() = mutableListOf<Runnable>()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }

    @Test fun aWidePhotosSheetIsMadeFromItsWholePicture() {
        val dir = Files.createTempDirectory("mc_art").toFile()
        val square = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val wide = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val built = ArrayList<String>()
        val store = TrackArtStore(dir, Direct, build = { b, c -> built += "cover ${b.width}x${b.height}"; MirrorCanvas.build(b, c) },
            buildWide = { b, c -> built += "wide ${b.width}x${b.height}"; MirrorCanvas.buildWide(b, c) }) { null }
        store.local = { square }
        val wideKey = "file:///data/covers/my_0123_sq.jpg?v=0123"
        store.artOf = { wideKey }
        store.wideOf = { k -> if (k == wideKey) wide else null }
        store.follow(PlayerState(track = Track(a, "Lemon", "米津玄師", "STRAY SHEEP", 255_000, "https://i.scdn.co/image/a")))
        val art = store.ready.value.getValue(a)
        assertEquals(Color.BLUE, art.cover.getPixel(32, 32))
        assertTrue(built.toString(), built.isNotEmpty() && built.all { it == "wide 160x90" })
        // (a square or tall one's: the cover; each crop has an address of its own, so no sheet of another is read)
        built.clear()
        store.artOf = { "file:///data/covers/my_4567.jpg?v=4567" }
        store.wideOf = { null }
        store.remake(Track(a, "Lemon", "米津玄師", "STRAY SHEEP", 255_000, "https://i.scdn.co/image/a"))
        assertTrue(built.toString(), built.isNotEmpty() && built.all { it == "cover 64x64" })
    }
}
