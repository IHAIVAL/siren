package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.ui.Frames
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The unified home's rows (user 12-24 "앨범 스크롤할때 늘어나는 그게 없음"): cards of all three sources with their marks driven
 * by a finger, as [RailWidthDragTest] drives Spotify home's. In every frame of a slow drag, a fast one and the fling the
 * cards keep their gap and none lies over another, and each card's mark stays at its corner (a JVM of its own too).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class CiderMotionMarkedRailTest {
    @Before fun pace() = Frames.pace()

    @Test fun cardsWithMarksFoldFollowTheFingerAndTheFlingWithoutOverlapAndStillOpen() = RailRig(marked = true).driveDragAndFling(local = false)
}
