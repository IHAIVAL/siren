package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.Box
import com.oneuibook.siren.next.selftest.Drive
import com.oneuibook.siren.next.selftest.DriveState

/**
 * The self test's control set over [motion] (plan S1, [Drive]): each way in is the one the player's own button or
 * gesture takes, so what the run records is what a finger gets. The screen keeps [split], [pane] and [clipNow] up to
 * date while it is composed. Also the emulator script's reset ([com.oneuibook.siren.next.ci.Ci.reset]).
 */
class PlayerDrive(private val motion: PlayerMotion) : Drive {
    /** The window is a split (the player beside the pages); set by the screen. */
    @Volatile var split = false
    /** The pane as laid out now (dp); set by the screen. */
    @Volatile var pane: () -> Box? = { null }
    /** The Canvas clip on the stage now, as one line; set by the screen. */
    @Volatile var clipNow: () -> String? = { null }
    /** b83 item 6: the album side's songs' end and the preview's drawn top, dp in the window (tests). */
    @Volatile var albumEnd: () -> Pair<Float, Float> = { Float.NaN to Float.NaN }
    /** How far a long press's picture is on its way to the album side (CoverMoves.flip), and that way (tests). */
    @Volatile var flight: () -> Pair<Float, Flight>? = { null }

    override fun state(): DriveState {
        val m = motion
        val moving = m.open.isRunning || m.expand.isRunning || m.lyrics.isRunning || m.sheet.isRunning || m.pane2.isRunning
        return DriveState(m.open.value, m.expand.value, m.lyrics.value, m.sheet.value, m.info, split, !moving, m.controls.value, pane())
    }

    // (the music bar's tap and drag let go open: ShellActions / Pages → motion.run(open, 1f); shut: Back's last step)
    override fun open(on: Boolean) { motion.run(motion.open, if (on) 1f else 0f) }

    // (the lyrics' button and the cover's tap: toggleLyrics, only when it changes something)
    override fun lyrics(on: Boolean) { if ((motion.lyrics.targetValue > 0.5f) != on) motion.toggleLyrics() }

    // (the strip's text: toggleSheet up with the queue; with the song info up, over to the queue; down as sheetUpOrDown)
    override fun queue(on: Boolean) {
        val up = motion.sheet.targetValue > 0.5f
        if (on) { if (!up || motion.info) motion.toggleSheet() } else if (up && !motion.info) motion.sheetUpOrDown()
    }

    // (the swipe up: openInfo; down as the sheet's own way down)
    override fun info(on: Boolean) {
        val up = motion.sheet.targetValue > 0.5f && motion.info
        if (on) { if (!up) motion.openInfo() } else if (up) motion.run(motion.sheet, 0f)
    }

    // (the handle let go: release → run(expand, end))
    override fun expand(on: Boolean) { motion.run(motion.expand, if (on) 1f else 0f) }

    override fun reset(open: Boolean) {
        if (motion.asideOpen != null) motion.shutAside()
        motion.dropSecond(); motion.info = false; motion.run(motion.sheet, 0f); motion.runLyrics(0f); motion.run(motion.expand, 0f)
        motion.run(motion.open, if (open) 1f else 0f)
    }

    override fun clip(): String? = clipNow()
}
