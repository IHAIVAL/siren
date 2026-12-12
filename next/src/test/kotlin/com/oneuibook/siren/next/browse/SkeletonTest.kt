package com.oneuibook.siren.next.browse

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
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

/**
 * The loading stand-ins (BitChord study 12-12, user "ㄱㄱ"): a page that shows them is as tall as with its real rows, so
 * nothing moves when the content arrives. Each stand-in against the rows it stands for, in light and dark.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class SkeletonTest {
    @Before fun pace() = Frames.pace()

    private fun song(i: Int) = BrowseItem("track", "t$i", "spotify:track:t$i", "Made up song number $i", "Made up artist")
    private fun list(i: Int) = BrowseItem("playlist", "p$i", "spotify:playlist:p$i", "Made up list $i", "Someone", count = 12)

    /** [content]'s height in px, laid out in a 411dp-wide column, with a song menu as the app has one. */
    private fun height(dark: Boolean = false, content: @Composable () -> Unit): Int {
        var h = -1
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalLook provides Look(dark = dark), LocalItemMenu provides { _ -> }) {
                Column(Modifier.width(411.dp).onSizeChanged { h = it.height }) { content() }
            }
        }
        Frames.run()
        return h
    }

    @Test fun songRowsStandInAtTheirHeight() {
        for (dark in listOf(false, true)) {
            val real = height(dark) { repeat(6) { TrackRow(song(it), it % 2 == 0, {}) } }
            assertTrue(real > 0)
            assertEquals("dark=$dark", real, height(dark) { Skeleton.TrackRows(6) })
            val numbered = height(dark) { repeat(6) { TrackRow(song(it), false, {}, number = it + 1) } }
            assertEquals(numbered, height(dark) { Skeleton.TrackRows(6, numbered = true) })
        }
    }

    @Test fun libraryCardAndListRowsStandInAtTheirHeight() {
        assertEquals(height { TrackCard((0 until 5).map(::song), emptySet()) {} }, height { Skeleton.TrackCard(5) })
        assertEquals(height { repeat(4) { EntityRow(list(it)) {} } }, height { Skeleton.EntityRows(4) })
    }

    @Test fun albumRowsStandInAtTheirHeight() {
        for (wide in listOf(false, true)) {
            val real = height { repeat(7) { AlbumHead.Song(song(it), it + 1, false, "Made up artist", wide) {} } }
            assertEquals("wide=$wide", real, height { Skeleton.AlbumRows(7, wide) })
        }
    }

    @Test fun releasesStandInAtTheirHeight() {
        val size = 150.dp
        assertEquals(height { ReleaseCard(BrowseItem("album", "a", "spotify:album:a", "Made up album", releaseDate = "2024-01-01"), size) {} },
            height { Skeleton.ReleaseRail(size) })
    }

    @Test fun recentTilesStandInAtTheirHeight() {
        val tiles = (0 until 8).map { BrowseItem("playlist", "r$it", "spotify:playlist:r$it", "Made up place $it") }
        assertEquals(height { RecentTileGrid(tiles) {} }, height { Skeleton.RecentTiles(8) })
    }

}
