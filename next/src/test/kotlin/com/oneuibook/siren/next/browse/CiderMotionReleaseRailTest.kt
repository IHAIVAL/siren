package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.ui.Frames
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * An artist's releases (title and year under the cover, a wider gap than home's) driven by a finger, as [RailWidthDragTest]
 * drives Spotify home's albums: in every frame of a slow drag, a fast one and the fling the cards keep their gap, none
 * lies over another, and a tap opens the card under it (a JVM of its own too).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class CiderMotionReleaseRailTest {
    @Before fun pace() = Frames.pace()

    @Test fun releasesFoldFollowTheFingerAndTheFlingWithoutOverlapAndStillOpen() = RailRig(releases = true).driveDragAndFling(local = false)
}
