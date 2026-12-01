package com.example.foldable

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.foldable.fold.FoldableLayoutInfo
import com.example.foldable.fold.FoldableLayoutResolver
import com.example.foldable.fold.HingeInfo
import com.example.foldable.fold.HingeOcclusion
import com.example.foldable.fold.HingeOrientation
import com.example.foldable.fold.HingeState
import com.example.foldable.layout.LayoutGeometry
import com.example.foldable.layout.PlayerLayouts
import com.example.foldable.player.DemoTracks
import com.example.foldable.player.PlayerUiState
import com.example.foldable.player.PlayerViewModel
import com.example.foldable.transition.FoldMotion
import com.example.foldable.transition.FoldTransitionManager
import com.example.foldable.transition.LayoutMorphTransition
import com.example.foldable.transition.NavTab
import com.example.foldable.transition.SceneTiming
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the real player screen in each layout, and frames in the middle of fold/unfold morphs, to PNG files
 * (build/outputs/fold-screens). It checks that the screens render and that the layouts resolve as expected; the
 * pictures are for looking at, they are not compared.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1300dp-h1300dp-mdpi")
class FoldScreensTest {

    @get:Rule
    val rule = createComposeRule()

    private val out = File(System.getProperty("fold.output") ?: "build/outputs/fold-screens").apply { mkdirs() }
    private val motion = FoldMotion(SceneTiming.EXPAND_DEFAULT, SceneTiming.COLLAPSE_DEFAULT, reduceMotion = false, lowEnd = false)

    /** A window: size in dp and an optional fold (dp, in window coordinates). */
    private data class Win(val name: String, val w: Float, val h: Float, val hinge: HingeInfo? = null, val displaySmallest: Float = 750f)

    private val cover = Win("cover", 391f, 860f, displaySmallest = 391f)
    private val inner = Win("inner", 750f, 860f, vHinge(375f, 860f, HingeState.FLAT))
    private val book = Win("book", 750f, 860f, vHinge(375f, 860f, HingeState.HALF_OPENED))
    private val landscape = Win("inner_landscape", 860f, 750f, hHinge(375f, 860f, HingeState.FLAT))
    private val tabletop = Win("tabletop", 860f, 750f, hHinge(375f, 860f, HingeState.HALF_OPENED))
    private val tablet = Win("tablet", 1280f, 800f, displaySmallest = 800f)

    private fun vHinge(x: Float, h: Float, s: HingeState) =
        HingeInfo(Rect(x, 0f, x, h), HingeOrientation.VERTICAL, s, s == HingeState.HALF_OPENED, HingeOcclusion.NONE)

    private fun hHinge(y: Float, w: Float, s: HingeState) =
        HingeInfo(Rect(0f, y, w, y), HingeOrientation.HORIZONTAL, s, s == HingeState.HALF_OPENED, HingeOcclusion.NONE)

    // mdpi: 1dp = 1px, so the dp values above are the px values the layouts get.
    private fun geometry(win: Win) = LayoutGeometry(win.w, win.h, 1f, Rect(0f, 24f + 30f, win.w, win.h - 24f), win.hinge)

    private fun mode(win: Win) = FoldableLayoutResolver.resolve(
        FoldableLayoutInfo(win.w.toInt(), win.h.toInt(), 1f, win.hinge, deviceHasHinge = true, displaySmallestDp = win.displaySmallest),
    ).layoutMode

    private var current by mutableStateOf(cover)
    private var tab by mutableStateOf(NavTab.NOW_PLAYING)

    private fun start(first: Win) {
        current = first
        val art = PlayerViewModel.paintArtwork(DemoTracks.all[0])
        val ui = PlayerUiState(DemoTracks.all, index = 0, isPlaying = true, positionMs = 81_000)
        val player = PlayerViewModel()
        val manager = FoldTransitionManager(mode(first))
        rule.setContent {
            val win = current
            val m = mode(win)
            manager.onTarget(m)
            val spec = PlayerLayouts.spec(m, geometry(win), sidePanel = tab != NavTab.NOW_PLAYING)
            Box(Modifier.size(win.w.dp, win.h.dp).testTag("screen")) {
                LayoutMorphTransition(
                    spec, manager, motion, startFrom = null, onTargetChanged = {}, window = { Size(win.w, win.h) },
                    artwork = art, ui = ui, player = player, tab = tab, onTab = { tab = it },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        val bmp = rule.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun everyLayout() {
        start(cover)
        for (win in listOf(cover, inner, landscape, book, tabletop, tablet)) {
            current = win
            rule.mainClock.advanceTimeBy(1_000)
            rule.waitForIdle()
            shot("layout_${win.name}_${mode(win).name.lowercase()}")
        }
        assertEquals("BOOK", mode(book).name)
        assertEquals("TABLETOP", mode(tabletop).name)
        assertEquals("MEDIUM", mode(inner).name)
        assertEquals("COMPACT", mode(cover).name)
    }

    @Test
    fun compactQueuePanel() {
        start(cover)
        tab = NavTab.QUEUE
        rule.mainClock.advanceTimeBy(1_000)
        shot("layout_cover_queue")
    }

    /** Frames 0, 100, 200, 300 ms and settled, for unfold, fold, and unfold-then-book. */
    @Test
    fun morphFrames() {
        start(cover)
        rule.mainClock.autoAdvance = false
        for ((name, from, to) in listOf(Triple("unfold", cover, inner), Triple("fold", inner, cover), Triple("book", inner, book), Triple("tabletop", landscape, tabletop))) {
            current = from
            rule.mainClock.advanceTimeBy(1_000)
            current = to
            for (t in listOf(0L, 100L, 200L, 300L, 600L)) {
                if (t > 0) rule.mainClock.advanceTimeBy(if (t == 600L) 300L else 100L)
                shot("morph_${name}_${t}ms")
            }
        }
    }
}
