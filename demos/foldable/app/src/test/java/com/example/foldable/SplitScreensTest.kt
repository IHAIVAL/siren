package com.example.foldable

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.player.DemoTracks
import com.example.foldable.player.PlayerUiState
import com.example.foldable.player.PlayerViewModel
import com.example.foldable.split.PanelEntry
import com.example.foldable.split.PanelState
import com.example.foldable.split.ShellController
import com.example.foldable.split.ShellGeometry
import com.example.foldable.split.SplitMotion
import com.example.foldable.split.SplitShell
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the shell (closed / split / full on unfolded, tablet and cover sizes) and frames in the middle of opening
 * the panel with each entry style, to PNG files in build/outputs/fold-screens. Pictures for looking at, not compared.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1300dp-h1300dp-mdpi")
class SplitScreensTest {

    @get:Rule
    val rule = createComposeRule()

    private val out = File(System.getProperty("fold.output") ?: "build/outputs/fold-screens").apply { mkdirs() }

    private data class Win(val name: String, val w: Float, val h: Float, val mode: PlayerLayoutMode)

    private val cover = Win("cover", 391f, 860f, PlayerLayoutMode.COMPACT)
    private val fold = Win("fold", 750f, 860f, PlayerLayoutMode.MEDIUM)
    private val tablet = Win("tablet", 1280f, 800f, PlayerLayoutMode.EXPANDED)

    private var win by mutableStateOf(fold)
    private val controller = ShellController()

    private fun start(first: Win) {
        win = first
        val art = PlayerViewModel.paintArtwork(DemoTracks.all[0])
        val ui = PlayerUiState(DemoTracks.all, index = 0, isPlaying = true, positionMs = 81_000)
        val player = PlayerViewModel()
        rule.setContent {
            val w = win
            // mdpi: 1dp = 1px
            val g = ShellGeometry(w.w, w.h, 1f, Rect(0f, 24f, w.w, w.h - 24f), w.mode)
            Box(Modifier.size(w.w.dp, w.h.dp).testTag("screen")) {
                SplitShell(g, controller, player, ui, art, SplitMotion.DEFAULT, "${w.mode} · ${controller.target}")
            }
        }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        val bmp = rule.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun settle() {
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    @Test
    fun states() {
        start(fold)
        for (w in listOf(fold, tablet, cover)) {
            win = w
            for (s in listOf(PanelState.CLOSED, PanelState.SPLIT, PanelState.FULL)) {
                if (w.mode == PlayerLayoutMode.COMPACT && s == PanelState.SPLIT) continue
                controller.target = s
                settle()
                shot("state_${w.name}_${s.name.lowercase()}")
            }
            controller.target = PanelState.CLOSED
            settle()
        }
    }

    @Test
    fun openingFrames() {
        start(fold)
        rule.mainClock.autoAdvance = false
        for (w in listOf(fold, tablet)) {
            win = w
            for (e in PanelEntry.entries) {
                controller.entry = e
                controller.target = PanelState.CLOSED
                rule.mainClock.advanceTimeBy(1_000)
                controller.target = PanelState.SPLIT
                for (t in listOf(0L, 100L, 200L, 300L)) {
                    if (t > 0) rule.mainClock.advanceTimeBy(100L)
                    shot("open_${w.name}_${e.name.lowercase()}_${t}ms")
                }
            }
        }
    }
}
